package com.oncheck.app.data.repository

import com.oncheck.app.data.local.CategoryDao
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ExpenseShareLinkDao
import com.oncheck.app.data.local.ExpenseShareLinkEntity
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.data.sync.parseSyncTimestamp
import com.oncheck.app.data.sync.toRemoteWrite
import com.oncheck.app.domain.model.ActiveExpenseShare
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseShareClosedReason
import com.oncheck.app.domain.model.ExpenseShareItem
import com.oncheck.app.domain.model.ExpenseShareLookup
import com.oncheck.app.domain.model.ExpenseShareRules
import com.oncheck.app.domain.model.ExpenseShareSnapshot
import com.oncheck.app.domain.model.ExpenseSource
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteExpenseShareItem
import com.oncheck.app.domain.remote.RemoteExpenseShareSnapshot
import com.oncheck.app.domain.remote.RemoteStorageDataSource
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.ExpenseShareRepository
import com.oncheck.app.domain.repository.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom
import javax.inject.Inject

class ExpenseShareRepositoryImpl
    @Inject
    constructor(
        private val expenseDao: ExpenseDao,
        private val categoryDao: CategoryDao,
        private val shareDao: ExpenseShareLinkDao,
        private val sessionManager: SessionManager,
        private val remote: RemoteDataSource,
        private val storage: RemoteStorageDataSource,
        private val expenses: ExpenseRepository,
        private val receiptPhotoStore: ReceiptPhotoStore,
    ) : ExpenseShareRepository {
        private val random = SecureRandom()

        override suspend fun currentShare(expenseId: String): ActiveExpenseShare? {
            val userId = sessionManager.currentUserId() ?: return null
            requireOwner(expenseId, userId, allowUnowned = true)
            val entity = expenseDao.findById(expenseId)
            val local = shareDao.findByExpense(expenseId)
            if (local != null && ExpenseShareRules.isExpired(local.expiresAt, System.currentTimeMillis())) {
                shareDao.deleteByExpense(expenseId)
            }
            // Sem a linha no servidor, current_expense_share responde como se a nota não fosse do dono.
            if (entity?.ownerId != userId || entity.syncStatus != SyncStatus.SYNCED) {
                val cached = shareDao.findByExpense(expenseId) ?: return null
                return if (ExpenseShareRules.isExpired(cached.expiresAt, System.currentTimeMillis())) {
                    shareDao.deleteByExpense(expenseId)
                    null
                } else {
                    cached.toDomain()
                }
            }
            return try {
                val remoteShare = remote.currentExpenseShare(expenseId)
                val token = remoteShare?.token
                val expiresAt = remoteShare?.expiresAt
                if (token.isNullOrBlank() || expiresAt.isNullOrBlank()) {
                    shareDao.deleteByExpense(expenseId)
                    null
                } else {
                    val active =
                        ExpenseShareLinkEntity(
                            expenseId = expenseId,
                            token = token,
                            expiresAt = parseSyncTimestamp(expiresAt),
                            createdAt =
                                remoteShare.createdAt?.let(::parseSyncTimestamp)
                                    ?: System.currentTimeMillis(),
                        )
                    shareDao.upsert(active)
                    active.toDomain()
                }
            } catch (exception: RemoteException) {
                val cached = shareDao.findByExpense(expenseId) ?: throw exception
                if (ExpenseShareRules.isExpired(cached.expiresAt, System.currentTimeMillis())) {
                    shareDao.deleteByExpense(expenseId)
                    throw exception
                }
                cached.toDomain()
            }
        }

        override suspend fun createShare(expenseId: String): ActiveExpenseShare {
            val userId =
                sessionManager.currentUserId()
                    ?: throw IllegalArgumentException("Entre para compartilhar esta nota.")
            val entity =
                expenseDao.findById(expenseId)
                    ?: throw IllegalArgumentException("A despesa não existe mais.")
            require(entity.deletedAt == null) { "A despesa não existe mais." }
            requireOwner(expenseId, userId, allowUnowned = true)
            try {
                ensureRemoteExpense(expenseId, userId)
            } catch (exception: RemoteException) {
                throw IllegalStateException("Não foi possível criar o link.", exception)
            }
            val expense =
                expenses.getExpense(expenseId)
                    ?: throw IllegalArgumentException("A despesa não existe mais.")
            val photoBytes = readLocalPhoto(entity.receiptPhotoPath)
            repeat(ExpenseShareRules.TOKEN_ATTEMPTS) {
                val token = ExpenseShareRules.generateToken { bytes -> random.nextBytes(bytes) }
                var uploaded = false
                try {
                    if (photoBytes != null) {
                        storage.upload(
                            bucket = ExpenseShareRules.PHOTO_BUCKET,
                            path = ExpenseShareRules.photoPath(token),
                            data = photoBytes,
                            mimeType = "image/jpeg",
                        )
                        uploaded = true
                    }
                    val snapshot = ExpenseShareSnapshot.fromExpense(expense, hasPhoto = photoBytes != null)
                    val created = remote.createExpenseShare(expenseId, token, snapshot.toRemote())
                    val active =
                        ExpenseShareLinkEntity(
                            expenseId = expenseId,
                            token = created.token,
                            expiresAt = parseSyncTimestamp(created.expiresAt),
                            createdAt = parseSyncTimestamp(created.createdAt),
                        )
                    shareDao.upsert(active)
                    return active.toDomain()
                } catch (exception: RemoteException) {
                    if (uploaded) {
                        runCatching {
                            storage.delete(
                                ExpenseShareRules.PHOTO_BUCKET,
                                listOf(ExpenseShareRules.photoPath(token)),
                            )
                        }
                    }
                    if (exception.error != RemoteError.CONFLICT) {
                        throw IllegalStateException("Não foi possível criar o link.", exception)
                    }
                }
            }
            throw IllegalStateException("Não foi possível criar o link.")
        }

        override suspend fun revokeShare(expenseId: String) {
            val userId =
                sessionManager.currentUserId()
                    ?: throw IllegalArgumentException("Entre para compartilhar esta nota.")
            requireOwner(expenseId, userId, allowUnowned = false)
            val token = remote.revokeExpenseShare(expenseId) ?: shareDao.findByExpense(expenseId)?.token
            shareDao.deleteByExpense(expenseId)
            if (!token.isNullOrBlank()) {
                runCatching {
                    storage.delete(
                        ExpenseShareRules.PHOTO_BUCKET,
                        listOf(ExpenseShareRules.photoPath(token)),
                    )
                }
            }
        }

        override suspend fun resolveShare(token: String): ExpenseShareLookup {
            if (!ExpenseShareRules.isValidToken(token)) {
                return ExpenseShareLookup.Closed(ExpenseShareClosedReason.NOT_FOUND)
            }
            val resolved = remote.resolveExpenseShare(token)
            return when (resolved.outcome) {
                "OPEN" -> {
                    val snapshot = resolved.snapshot?.toDomain()
                    val expiresAt = resolved.expiresAt?.let(::parseSyncTimestamp)
                    if (snapshot == null || expiresAt == null) {
                        ExpenseShareLookup.Closed(ExpenseShareClosedReason.NOT_FOUND)
                    } else {
                        ExpenseShareLookup.Open(snapshot, token, expiresAt)
                    }
                }
                "EXPIRED" -> ExpenseShareLookup.Closed(ExpenseShareClosedReason.EXPIRED)
                "REVOKED" -> ExpenseShareLookup.Closed(ExpenseShareClosedReason.REVOKED)
                else -> ExpenseShareLookup.Closed(ExpenseShareClosedReason.NOT_FOUND)
            }
        }

        override suspend fun downloadSharedPhoto(token: String): ByteArray {
            require(ExpenseShareRules.isValidToken(token)) { "Este link não é válido." }
            return storage.downloadPublic(
                ExpenseShareRules.PHOTO_BUCKET,
                ExpenseShareRules.photoPath(token),
            )
        }

        override suspend fun importShare(token: String): String {
            sessionManager.currentUserId()
                ?: throw IllegalArgumentException("Entre para importar esta nota.")
            val lookup = resolveShare(token)
            val open =
                lookup as? ExpenseShareLookup.Open
                    ?: throw IllegalArgumentException(closedMessage(lookup))
            val category = resolveCategory(open.snapshot.categoryLabel)
            val copy =
                Expense(
                    merchantName = open.snapshot.merchantName,
                    amountCents = open.snapshot.amountCents,
                    date = open.snapshot.date,
                    category = category,
                    notes = open.snapshot.notes,
                    source = ExpenseSource.MANUAL,
                    items = open.snapshot.toExpenseItems(),
                    location = open.snapshot.toLocation(),
                )
            expenses.saveExpense(copy)
            if (open.snapshot.hasPhoto) {
                val bytes = downloadSharedPhoto(token)
                val path = saveImportedPhoto(copy.id, bytes)
                expenses.updateReceiptPhoto(copy.id, path)
            }
            return copy.id
        }

        private suspend fun requireOwner(
            expenseId: String,
            userId: String,
            allowUnowned: Boolean,
        ) {
            val entity =
                expenseDao.findById(expenseId)
                    ?: throw IllegalArgumentException("A despesa não existe mais.")
            val ownerId = entity.ownerId
            if (ownerId == null) {
                require(allowUnowned) { "Só o dono pode compartilhar esta nota." }
                return
            }
            require(ownerId == userId) { "Só o dono pode compartilhar esta nota." }
        }

        private suspend fun ensureRemoteExpense(
            expenseId: String,
            userId: String,
        ) {
            val entity = expenseDao.findById(expenseId) ?: return
            if (entity.syncStatus == SyncStatus.SYNCED && entity.ownerId == userId) return
            val returned = remote.upsertExpenses(listOf(entity.toRemoteWrite(userId))).firstOrNull()
            val updatedAt =
                returned?.updatedAt?.let { raw ->
                    runCatching { parseSyncTimestamp(raw) }.getOrNull()
                } ?: entity.updatedAt
            expenseDao.markSynced(expenseId, userId, updatedAt)
        }

        private suspend fun readLocalPhoto(path: String?): ByteArray? {
            if (path.isNullOrBlank()) return null
            return withContext(Dispatchers.IO) {
                val file = File(path)
                if (!file.isFile) null else file.readBytes()
            }
        }

        private suspend fun resolveCategory(label: String): ExpenseCategory {
            val match = categoryDao.findByLabel(label)?.toDomain()
            if (match != null) return match
            return ExpenseCategory.OUTROS
        }

        private suspend fun saveImportedPhoto(
            expenseId: String,
            bytes: ByteArray,
        ): String =
            withContext(Dispatchers.IO) {
                val temp = File.createTempFile("share-", ".jpg")
                try {
                    temp.writeBytes(bytes)
                    receiptPhotoStore.save(temp.path, expenseId)
                } finally {
                    temp.delete()
                }
            }

        private fun closedMessage(lookup: ExpenseShareLookup): String =
            when ((lookup as? ExpenseShareLookup.Closed)?.reason) {
                ExpenseShareClosedReason.EXPIRED -> "Este link expirou."
                ExpenseShareClosedReason.REVOKED -> "Este link foi revogado."
                else -> "Este link não é válido."
            }

        private fun ExpenseShareSnapshot.toRemote() =
            RemoteExpenseShareSnapshot(
                merchantName = merchantName,
                amountCents = amountCents,
                date = date,
                categoryLabel = categoryLabel,
                notes = notes,
                items =
                    items.map {
                        RemoteExpenseShareItem(
                            name = it.name,
                            quantity = it.quantity,
                            unitPriceCents = it.unitPriceCents,
                        )
                    },
                locationAddress = locationAddress,
                locationLatitude = locationLatitude,
                locationLongitude = locationLongitude,
                hasPhoto = hasPhoto,
            )

        private fun RemoteExpenseShareSnapshot.toDomain() =
            ExpenseShareSnapshot(
                merchantName = merchantName,
                amountCents = amountCents,
                date = date,
                categoryLabel = categoryLabel,
                notes = notes,
                items =
                    items.map {
                        ExpenseShareItem(
                            name = it.name,
                            quantity = it.quantity,
                            unitPriceCents = it.unitPriceCents,
                        )
                    },
                locationAddress = locationAddress,
                locationLatitude = locationLatitude,
                locationLongitude = locationLongitude,
                hasPhoto = hasPhoto,
            )
    }
