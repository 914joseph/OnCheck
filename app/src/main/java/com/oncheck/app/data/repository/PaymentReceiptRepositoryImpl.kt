package com.oncheck.app.data.repository

import com.oncheck.app.data.local.FamilyDao
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.PaymentDao
import com.oncheck.app.data.local.SharedExpenseCycleDao
import com.oncheck.app.data.sync.toRemoteWrite
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.PaymentReceipt
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteStorageDataSource
import com.oncheck.app.domain.repository.PaymentReceiptRepository
import com.oncheck.app.domain.repository.PaymentReceiptStore
import com.oncheck.app.domain.repository.ReceiptImage
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

class PaymentReceiptRepositoryImpl
    @Inject
    constructor(
        private val store: PaymentReceiptStore,
        private val storage: RemoteStorageDataSource,
        private val remote: RemoteDataSource,
        private val familyDao: FamilyDao,
        private val memberDao: FamilyMemberDao,
        private val cycleDao: SharedExpenseCycleDao,
        private val paymentDao: PaymentDao,
    ) : PaymentReceiptRepository {
        override suspend fun saveLocal(
            sourceUri: String,
            paymentId: String,
        ): String = store.save(sourceUri, paymentId)

        override suspend fun deleteLocal(paymentId: String) {
            store.delete(paymentId)
        }

        override suspend fun upload(
            familyId: String,
            paymentId: String,
            actorUserId: String,
        ): String {
            require(familyId.isNotBlank()) { "Família não encontrada." }
            require(paymentId.isNotBlank()) { "Informe o pagamento." }
            require(actorUserId.isNotBlank()) { "Informe o usuário do membro." }
            val bytes = store.read(paymentId) ?: throw IllegalArgumentException(MISSING)
            require(bytes.size <= PaymentReceipt.MAX_BYTES) { TOO_LARGE }
            ensureFamilyAccess(familyId, actorUserId)
            val path = PaymentReceipt.objectPath(familyId, paymentId)
            try {
                storage.upload(
                    bucket = PaymentReceipt.BUCKET,
                    path = path,
                    data = bytes,
                    upsert = false,
                    mimeType = PaymentReceipt.JPEG_MIME,
                )
            } catch (exception: RemoteException) {
                if (exception.error != RemoteError.CONFLICT) throw exception
            }
            return path
        }

        override suspend fun resolveImage(
            familyId: String,
            paymentId: String,
            storedPath: String,
            actorUserId: String,
        ): ReceiptImage {
            if (store.exists(paymentId)) {
                return ReceiptImage(localPath = store.localPath(paymentId), signedUrl = signedUrlOrNull(storedPath))
            }
            if (!PaymentReceipt.isObjectPath(storedPath)) {
                return ReceiptImage(localPath = storedPath.takeIf { PaymentReceipt.isLocalPath(it) }, signedUrl = null)
            }
            ensureFamilyAccess(familyId, actorUserId)
            val signed = storage.createSignedUrl(PaymentReceipt.BUCKET, storedPath, PaymentReceipt.SIGNED_URL_SECONDS)
            val bytes =
                try {
                    storage.download(PaymentReceipt.BUCKET, storedPath)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (ignored: Exception) {
                    null
                }
            if (bytes != null && bytes.size <= PaymentReceipt.MAX_BYTES) {
                store.write(paymentId, bytes)
                return ReceiptImage(localPath = store.localPath(paymentId), signedUrl = signed)
            }
            return ReceiptImage(localPath = null, signedUrl = signed)
        }

        override suspend fun retryUpload(
            familyId: String,
            paymentId: String,
            storedPath: String?,
            actorUserId: String,
        ): String? {
            if (storedPath == null || PaymentReceipt.isObjectPath(storedPath)) return storedPath
            if (!store.exists(paymentId)) return storedPath
            return try {
                upload(familyId, paymentId, actorUserId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (ignored: Exception) {
                storedPath
            }
        }

        override suspend fun deleteForExpense(
            expenseId: String,
            familyId: String,
            actorUserId: String,
        ) {
            val payments =
                cycleDao.findByExpense(expenseId).flatMap { cycle -> paymentDao.findByCycle(cycle.id) }
            val remotePaths = mutableListOf<String>()
            payments.forEach { payment ->
                store.delete(payment.id)
                val stored = payment.receiptPhotoPath
                when {
                    stored != null && PaymentReceipt.isObjectPath(stored) -> remotePaths += stored
                    stored != null -> remotePaths += PaymentReceipt.objectPath(familyId, payment.id)
                }
            }
            if (remotePaths.isEmpty()) return
            try {
                ensureFamilyAccess(familyId, actorUserId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (ignored: Exception) {
                // A família já publicada continua autorizando o delete.
            }
            try {
                storage.delete(PaymentReceipt.BUCKET, remotePaths.distinct())
            } catch (exception: CancellationException) {
                throw exception
            } catch (ignored: Exception) {
                // A despesa já saiu da lista. Órfão remoto não desfaz a exclusão.
            }
        }

        private suspend fun signedUrlOrNull(storedPath: String): String? {
            if (!PaymentReceipt.isObjectPath(storedPath)) return null
            return try {
                storage.createSignedUrl(PaymentReceipt.BUCKET, storedPath, PaymentReceipt.SIGNED_URL_SECONDS)
            } catch (exception: CancellationException) {
                throw exception
            } catch (ignored: Exception) {
                null
            }
        }

        private suspend fun ensureFamilyAccess(
            familyId: String,
            actorUserId: String,
        ) {
            val family = familyDao.findById(familyId) ?: return
            if (family.deletedAt != null) return
            val members = memberDao.findByFamily(familyId).filter { it.status == MemberStatus.ACTIVE }
            val actor = members.find { it.userId == actorUserId } ?: return
            if (family.creatorId == actorUserId) {
                remote.upsertFamilies(listOf(family.toRemoteWrite()))
                val owner = members.filter { it.userId == actorUserId }
                remote.upsertFamilyMembers(owner.map { it.toRemoteWrite() })
                remote.upsertFamilyMembers(members.filter { it.userId != actorUserId }.map { it.toRemoteWrite() })
            } else if (actor.role == FamilyRole.OWNER || actor.role == FamilyRole.ADMIN) {
                remote.upsertFamilyMembers(members.filter { it.userId != actorUserId }.map { it.toRemoteWrite() })
            }
        }

        private companion object {
            const val MISSING = "Não foi possível guardar o comprovante."
            const val TOO_LARGE = "O comprovante ficou grande demais para enviar."
        }
    }
