package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.CategoryDao
import com.oncheck.app.data.local.CategoryEntity
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.data.local.SyncPreferences
import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.data.sync.mergeInto
import com.oncheck.app.data.sync.parseSyncTimestamp
import com.oncheck.app.data.sync.toEntity
import com.oncheck.app.data.sync.toRemoteWrite
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.remote.RemoteCategoryWrite
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SyncRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class SyncRepositoryImpl
    @Inject
    constructor(
        private val remote: RemoteDataSource,
        private val sessionManager: SessionManager,
        private val database: AppDatabase,
        private val expenseDao: ExpenseDao,
        private val categoryDao: CategoryDao,
        private val preferences: SyncPreferences,
        private val receiptPhotoStore: ReceiptPhotoStore,
    ) : SyncRepository {
        override suspend fun syncNow() =
            withContext(Dispatchers.IO) {
                val userId =
                    sessionManager.currentUserId()
                        ?: throw IllegalStateException("Entre na sua conta para sincronizar.")
                val previouslySynced = preferences.syncedCategoryIds()
                val localCategoryIds = categoryDao.getAll().map { it.id }.toSet()
                val deletedLocally = previouslySynced - localCategoryIds
                markCategoriesDeleted(userId, deletedLocally)
                pushCategories(userId)
                pullCategories(deletedLocally)
                pushExpenses(userId)
                pullExpenses()
                preferences.setSyncedCategoryIds(categoryDao.getAll().map { it.id }.toSet())
                preferences.setLastSyncAt(System.currentTimeMillis())
            }

        override suspend fun clearLocalData() =
            withContext(Dispatchers.IO) {
                database.clearAllTables()
                receiptPhotoStore.deleteAll()
                categoryDao.insertAll(
                    ExpenseCategory.DEFAULT_CATEGORIES.map {
                        CategoryEntity(id = it.id, label = it.label, isDefault = true)
                    },
                )
                preferences.clear()
            }

        override suspend fun keepLocalData() =
            withContext(Dispatchers.IO) {
                database.withTransaction {
                    expenseDao.deleteItemsOfDeletedAccountExpenses()
                    expenseDao.deleteDeletedAccountExpenses()
                    expenseDao.detachFromAccount()
                }
                // O que já foi sincronizado era da conta que saiu; a próxima começa do zero.
                preferences.clear()
            }

        override fun lastSyncAt(): Long? = preferences.lastSyncAt()

        private suspend fun markCategoriesDeleted(
            userId: String,
            ids: Set<String>,
        ) {
            if (ids.isEmpty()) return
            val now = formatSyncTimestamp(System.currentTimeMillis())
            ids.forEach { id -> remote.markCategoryDeleted(userId, id, now) }
        }

        private suspend fun pushCategories(userId: String) {
            val payload =
                categoryDao.getAll().map {
                    RemoteCategoryWrite(
                        ownerId = userId,
                        id = it.id,
                        label = it.label,
                        isDefault = it.isDefault,
                    )
                }
            remote.upsertCategories(payload)
        }

        private suspend fun pullCategories(deletedLocally: Set<String>) {
            val remoteRows = remote.fetchCategories()
            val localIds = categoryDao.getAll().mapTo(mutableSetOf()) { it.id }
            val missing =
                remoteRows
                    .asSequence()
                    .filter { it.deletedAt == null && it.id !in localIds && it.id !in deletedLocally }
                    .map { CategoryEntity(id = it.id, label = it.label, isDefault = it.isDefault) }
                    .toList()
            if (missing.isNotEmpty()) categoryDao.insertAll(missing)
        }

        private suspend fun pushExpenses(userId: String) {
            val pending = expenseDao.getPendingForSync()
            if (pending.isEmpty()) return
            remote.upsertExpenses(pending.map { it.toRemoteWrite(userId) })
            expenseDao.markSynced(pending.map { it.id }, userId)
        }

        private suspend fun pullExpenses() {
            val remoteRows = remote.fetchExpenses()
            database.withTransaction {
                remoteRows.forEach { row ->
                    val local = expenseDao.findById(row.id)
                    val remoteUpdatedAt = parseSyncTimestamp(row.updatedAt)
                    when {
                        local == null -> expenseDao.insert(row.toEntity())
                        remoteUpdatedAt > local.updatedAt -> expenseDao.update(row.mergeInto(local))
                    }
                }
            }
        }
    }
