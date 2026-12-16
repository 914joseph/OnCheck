package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.CategoryDao
import com.oncheck.app.data.local.CategoryEntity
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.data.local.SyncPreferences
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.data.sync.laterCursor
import com.oncheck.app.data.sync.mergeInto
import com.oncheck.app.data.sync.parseSyncTimestamp
import com.oncheck.app.data.sync.toEntity
import com.oncheck.app.data.sync.toRemoteWrite
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.SyncConflict
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.model.SyncWinner
import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteCategoryWrite
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SyncMode
import com.oncheck.app.domain.repository.SyncRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
        private val mutex = Mutex()
        private val runState = MutableStateFlow<RunState>(RunState.Idle)
        private val lastSync = MutableStateFlow(preferences.lastSyncAt())

        override suspend fun syncNow() = syncNow(SyncMode.MANUAL)

        override suspend fun syncNow(mode: SyncMode) =
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    runState.value = RunState.Running
                    try {
                        doSync(mode)
                        lastSync.value = preferences.lastSyncAt()
                        runState.value = RunState.Idle
                    } catch (e: CancellationException) {
                        runState.value = RunState.Idle
                        throw e
                    } catch (e: Exception) {
                        runState.value = RunState.Failed(e.toRemoteError())
                        throw e
                    }
                }
            }

        override fun observeStatus(): Flow<SyncSnapshot> =
            combine(
                runState,
                lastSync,
                expenseDao.observePendingCount(),
                sessionManager.session,
            ) { run, syncedAt, pending, session ->
                val failure = (run as? RunState.Failed)?.error
                SyncSnapshot(
                    signedIn = session is Session.Authenticated,
                    running = run is RunState.Running,
                    pendingCount = pending,
                    lastSyncAt = syncedAt,
                    failure = failure,
                )
            }

        override fun conflicts(): List<SyncConflict> = preferences.conflicts()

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
                lastSync.value = null
                runState.value = RunState.Idle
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
                lastSync.value = null
                runState.value = RunState.Idle
            }

        override fun lastSyncAt(): Long? = preferences.lastSyncAt()

        override suspend fun countUnownedLiveExpenses(): Int =
            withContext(Dispatchers.IO) {
                expenseDao.countUnownedLive()
            }

        private suspend fun doSync(mode: SyncMode) {
            val userId =
                sessionManager.currentUserId()
                    ?: throw IllegalStateException("Entre na sua conta para sincronizar.")
            val previouslySynced = preferences.syncedCategoryIds()
            val deletedLocally = previouslySynced - categoryDao.getAll().map { it.id }.toSet()
            val conflicts = mutableListOf<SyncConflict>()
            pullExpenses(conflicts)
            pullCategories(deletedLocally)
            if (conflicts.isNotEmpty()) preferences.addConflicts(conflicts)
            if (shouldPushCategories(mode)) {
                markCategoriesDeleted(userId, deletedLocally)
                pushCategories(userId)
                preferences.setSyncedCategoryIds(categoryDao.getAll().map { it.id }.toSet())
            }
            pushExpenses(userId, mode)
            if (mode == SyncMode.MANUAL) preferences.setUploadsEnabled()
            preferences.setLastSyncAt(System.currentTimeMillis())
        }

        private fun shouldPushCategories(mode: SyncMode): Boolean =
            mode == SyncMode.MANUAL || preferences.uploadsEnabled()

        private suspend fun pullExpenses(conflicts: MutableList<SyncConflict>) {
            val cursor = preferences.expenseCursor()
            val remoteRows = remote.fetchExpenses(cursor)
            database.withTransaction {
                remoteRows.forEach { row -> conflicts.addAll(applyRemoteExpense(row)) }
            }
            preferences.setExpenseCursor(laterCursor(cursor, remoteRows.map { it.updatedAt }))
        }

        private suspend fun applyRemoteExpense(row: RemoteExpense): List<SyncConflict> {
            val remoteUpdatedAt = parseSyncTimestamp(row.updatedAt)
            val local = expenseDao.findById(row.id)
            if (local == null) {
                expenseDao.insert(row.toEntity())
                return emptyList()
            }
            val conflict =
                if (local.syncStatus != SyncStatus.SYNCED && remoteUpdatedAt != local.updatedAt) {
                    SyncConflict(
                        entity = ENTITY_EXPENSE,
                        id = local.id,
                        localUpdatedAt = local.updatedAt,
                        remoteUpdatedAt = remoteUpdatedAt,
                        winner = if (remoteUpdatedAt > local.updatedAt) SyncWinner.REMOTE else SyncWinner.LOCAL,
                    )
                } else {
                    null
                }
            if (remoteUpdatedAt > local.updatedAt) expenseDao.update(row.mergeInto(local))
            return listOfNotNull(conflict)
        }

        private suspend fun pullCategories(deletedLocally: Set<String>) {
            val cursor = preferences.categoryCursor()
            val remoteRows = remote.fetchCategories(cursor)
            val applied = mutableListOf<String?>()
            for (row in remoteRows) {
                if (applyRemoteCategory(row, deletedLocally)) applied += row.updatedAt
            }
            preferences.setCategoryCursor(laterCursor(cursor, applied))
        }

        private suspend fun applyRemoteCategory(
            row: RemoteCategory,
            deletedLocally: Set<String>,
        ): Boolean {
            if (row.deletedAt != null) {
                if (expenseDao.countLiveByCategory(row.id) > 0) return false
                categoryDao.deleteById(row.id)
                return true
            }
            if (row.id in deletedLocally) return true
            if (categoryDao.findById(row.id) == null) {
                categoryDao.insert(CategoryEntity(id = row.id, label = row.label, isDefault = row.isDefault))
            }
            return true
        }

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

        private suspend fun pushExpenses(
            userId: String,
            mode: SyncMode,
        ) {
            val pending = expenseDao.getPendingForSync().filter { shouldPush(it.ownerId, userId, mode) }
            if (pending.isEmpty()) return
            val returned = remote.upsertExpenses(pending.map { it.toRemoteWrite(userId) }).associateBy { it.id }
            pending.forEach { expense ->
                val serverUpdatedAt =
                    returned[expense.id]?.updatedAt?.let { raw ->
                        runCatching { parseSyncTimestamp(raw) }.getOrNull()
                    } ?: expense.updatedAt
                expenseDao.markSynced(expense.id, userId, serverUpdatedAt)
            }
        }

        private fun shouldPush(
            ownerId: String?,
            userId: String,
            mode: SyncMode,
        ): Boolean {
            if (mode == SyncMode.MANUAL) return true
            if (ownerId == userId) return true
            return preferences.uploadsEnabled() && ownerId == null
        }

        private fun Throwable.toRemoteError(): RemoteError =
            when (this) {
                is RemoteException -> error
                is IllegalStateException -> RemoteError.NOT_AUTHENTICATED
                else -> RemoteError.UNKNOWN
            }

        private sealed interface RunState {
            data object Idle : RunState

            data object Running : RunState

            data class Failed(
                val error: RemoteError,
            ) : RunState
        }

        private companion object {
            const val ENTITY_EXPENSE = "expense"
        }
    }
