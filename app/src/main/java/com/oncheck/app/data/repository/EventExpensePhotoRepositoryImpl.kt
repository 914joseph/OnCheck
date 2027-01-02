package com.oncheck.app.data.repository

import com.oncheck.app.data.local.EventLinkDao
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.data.sync.parseSyncTimestamp
import com.oncheck.app.domain.model.EventExpensePhoto
import com.oncheck.app.domain.model.EventExpenseSnapshot
import com.oncheck.app.domain.model.EventLink
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteEventExpensePhoto
import com.oncheck.app.domain.remote.RemoteEventExpensePhotoWrite
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteStorageDataSource
import com.oncheck.app.domain.repository.EventExpensePhotoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Foto do recibo incluído no evento da família. A ordem nunca muda: primeiro a linha do
 * instantâneo, que é o que a policy do bucket exige, depois o objeto. O contrário também é
 * nessa ordem: o objeto sai antes da linha, senão ninguém mais consegue apagá-lo.
 *
 * Os instantâneos dos outros membros ficam só em memória: este branch não sobe a versão do
 * Room. Eles voltam na sincronização que o evento faz ao abrir.
 */
class EventExpensePhotoRepositoryImpl
    @Inject
    constructor(
        private val store: ReceiptPhotoStore,
        private val storage: RemoteStorageDataSource,
        private val remote: RemoteDataSource,
        private val expenseDao: ExpenseDao,
        private val linkDao: EventLinkDao,
    ) : EventExpensePhotoRepository {
        private val foreignRows = MutableStateFlow<Map<String, List<RemoteEventExpensePhoto>>>(emptyMap())

        override suspend fun publish(
            link: EventLink,
            expense: Expense,
            familyId: String,
            actorUserId: String,
        ) {
            try {
                upload(link, expense, familyId, actorUserId, localPhoto(expense))
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RemoteException) {
                // Sem rede ou recusado: o vínculo fica, e a sincronização tenta de novo.
            }
        }

        override suspend fun retract(
            expenseId: String,
            familyId: String,
        ) {
            try {
                deleteRemote(expenseId, familyId, null)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RemoteException) {
                // Fica para a sincronização, que reconhece a linha sem vínculo ativo.
            }
        }

        override suspend fun sync(
            familyId: String,
            actorUserId: String,
        ) {
            val rows = remote.fetchEventExpensePhotos(familyId)
            val links = linkDao.findByFamily(familyId)
            val activeIds = links.map { it.expenseId }.toSet()
            val objects = listObjects(familyId)

            val kept = mutableListOf<RemoteEventExpensePhoto>()
            for (row in rows) {
                // Linha desfeita é foto de quem saiu: qualquer membro apaga. A minha sem vínculo
                // ativo é desligamento que a rede não deixou terminar. Duas contas no mesmo
                // aparelho compartilham o Room: a nota do outro membro também está aqui, e não
                // pode ser tratada como minha.
                val mine = row.ownerUserId == actorUserId
                val undone = row.deletedAt != null || (mine && row.expenseId !in activeIds)
                val deleted = undone && deleteRemote(row.expenseId, familyId, row.photoPath)
                if (!deleted) kept += row
            }

            for (link in links) {
                val expense = expenseDao.findById(link.expenseId) ?: continue
                if (expense.deletedAt != null) continue
                // Só o dono publica a própria nota. Sem dono registrado, conta como deste aparelho.
                if (expense.ownerId != null && expense.ownerId != actorUserId) continue
                val row = kept.firstOrNull { it.expenseId == link.expenseId }
                val objectMissing = objects != null && row?.photoPath != null && row.photoPath !in objects
                // A linha sem foto só volta a subir se este aparelho tiver agora uma foto que caiba.
                if (row == null || objectMissing || row.photoPath == null) {
                    val domain = expense.toDomain(ExpenseCategory.fromValue(expense.categoryId))
                    val bytes = localPhoto(domain)?.takeIf { EventExpensePhoto.canSend(true, it.size) }
                    if (row == null || objectMissing || bytes != null) {
                        try {
                            upload(link.toDomain(), domain, familyId, actorUserId, bytes)
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (_: RemoteException) {
                            // Fica para a próxima sincronização.
                        }
                    }
                }
            }

            val active = kept.filter { it.deletedAt == null }
            val previous = foreignRows.value[familyId].orEmpty()
            val foreign = active.filter { expenseDao.findById(it.expenseId) == null }
            val foreignIds = foreign.map { it.expenseId }.toSet()
            previous.filter { it.expenseId !in foreignIds }.forEach { store.deleteEventReceipt(it.expenseId) }
            foreignRows.value = foreignRows.value + (familyId to foreign)
        }

        override suspend fun foreignCents(editionId: String): List<Long> =
            observeForeign(editionId).first().map { it.amountCents }

        override fun observeForeign(editionId: String): Flow<List<EventExpenseSnapshot>> =
            foreignRows.map { byFamily ->
                byFamily.values
                    .flatten()
                    .filter { it.editionId == editionId }
                    .map { it.toSnapshot() }
            }

        override suspend fun cachedPhotoPath(snapshot: EventExpenseSnapshot): String? =
            withContext(Dispatchers.IO) { store.eventReceiptPath(snapshot.expenseId) }

        override suspend fun downloadPhoto(snapshot: EventExpenseSnapshot): String? {
            cachedPhotoPath(snapshot)?.let { return it }
            val path = snapshot.photoPath ?: return null
            return try {
                val bytes = storage.download(EventExpensePhoto.BUCKET, path)
                if (bytes.isEmpty() || bytes.size > EventExpensePhoto.MAX_BYTES) {
                    null
                } else {
                    store.writeEventReceipt(snapshot.expenseId, bytes)
                    store.eventReceiptPath(snapshot.expenseId)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Sem rede ou sem permissão: o instantâneo aparece sem a foto por enquanto.
                null
            }
        }

        /** Bytes da foto do recibo que está neste aparelho, ou null. Falha de leitura conta como ausente. */
        private suspend fun localPhoto(expense: Expense): ByteArray? =
            expense.receiptPhotoPath?.let { path ->
                try {
                    store.read(path)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    null
                }
            }

        private suspend fun upload(
            link: EventLink,
            expense: Expense,
            familyId: String,
            actorUserId: String,
            bytes: ByteArray?,
        ) {
            val path = EventExpensePhoto.objectPath(familyId, expense.id)
            val photoPath = path.takeIf { bytes != null && EventExpensePhoto.canSend(true, bytes.size) }
            remote.upsertEventExpensePhotos(
                listOf(
                    RemoteEventExpensePhotoWrite(
                        expenseId = expense.id,
                        familyId = familyId,
                        editionId = link.editionId,
                        ownerUserId = actorUserId,
                        photoPath = photoPath,
                        merchantName = expense.merchantName,
                        amountCents = expense.amountCents,
                        date = formatSyncTimestamp(expense.date),
                    ),
                ),
            )
            if (photoPath != null && bytes != null) uploadObject(photoPath, bytes)
        }

        /** O bucket não tem policy de update: objeto antigo no caminho sai antes de subir de novo. */
        private suspend fun uploadObject(
            path: String,
            bytes: ByteArray,
        ) {
            try {
                send(path, bytes)
            } catch (exception: RemoteException) {
                if (exception.error != RemoteError.CONFLICT) throw exception
                storage.delete(EventExpensePhoto.BUCKET, listOf(path))
                send(path, bytes)
            }
        }

        private suspend fun send(
            path: String,
            bytes: ByteArray,
        ) {
            storage.upload(
                bucket = EventExpensePhoto.BUCKET,
                path = path,
                data = bytes,
                upsert = false,
                mimeType = EventExpensePhoto.JPEG_MIME,
            )
        }

        /**
         * Objeto primeiro, linha depois. Sem rede para apagar o objeto, a linha fica: é ela que
         * continua autorizando a próxima tentativa. Devolve se a linha saiu.
         */
        private suspend fun deleteRemote(
            expenseId: String,
            familyId: String,
            knownPath: String?,
        ): Boolean {
            val path =
                knownPath ?: runCatching { EventExpensePhoto.objectPath(familyId, expenseId) }.getOrNull()
            if (path != null) {
                try {
                    storage.delete(EventExpensePhoto.BUCKET, listOf(path))
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: RemoteException) {
                    return false
                }
            }
            remote.deleteEventExpensePhoto(expenseId)
            return true
        }

        /** Caminhos dos objetos desta família, ou null se a listagem falhou. */
        private suspend fun listObjects(familyId: String): Set<String>? =
            try {
                storage.listPaths(EventExpensePhoto.BUCKET, familyId).toSet()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RemoteException) {
                null
            }

        private fun RemoteEventExpensePhoto.toSnapshot() =
            EventExpenseSnapshot(
                expenseId = expenseId,
                editionId = editionId,
                merchantName = merchantName,
                amountCents = amountCents,
                date = parseSyncTimestamp(date),
                photoPath = photoPath,
            )
    }
