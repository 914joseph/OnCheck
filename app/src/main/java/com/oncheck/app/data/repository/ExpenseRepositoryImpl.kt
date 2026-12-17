package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.CategoryDao
import com.oncheck.app.data.local.CategoryEntity
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.ExpenseItemDao
import com.oncheck.app.data.local.ExpenseItemEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.CategoryRules
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExpenseSearch
import com.oncheck.app.domain.model.TrashRetention
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.SyncTrigger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID
import javax.inject.Inject

class ExpenseRepositoryImpl
    @Inject
    constructor(
        private val database: AppDatabase,
        private val expenseDao: ExpenseDao,
        private val categoryDao: CategoryDao,
        private val expenseItemDao: ExpenseItemDao,
        private val syncTrigger: SyncTrigger = SyncTrigger.None,
    ) : ExpenseRepository {
        override fun observeCategories(): Flow<List<ExpenseCategory>> =
            categoryDao.observeAll().map { categories -> categories.map(CategoryEntity::toDomain) }

        override fun observeExpenses(): Flow<List<Expense>> =
            combine(expenseDao.observeAll(), observeCategories()) { expenses, categories ->
                expenses.toDomain(categories)
            }

        override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> =
            combine(
                expenseDao.observeFiltered(
                    pattern = filter.likePattern,
                    categoryId = filter.categoryId,
                    startAt = filter.startAt,
                    endAt = filter.endAt,
                ),
                observeCategories(),
            ) { expenses, categories ->
                expenses
                    .toDomain(categories)
                    .filter { ExpenseSearch.matches(it, filter.normalizedQuery) }
            }

        override fun observeExpense(id: String): Flow<Expense?> =
            combine(
                expenseDao.observeById(id),
                observeCategories(),
                expenseItemDao.observeByExpense(id),
            ) { entity, categories, items ->
                entity?.let { expense ->
                    val category =
                        categories.firstOrNull { it.id == expense.categoryId }
                            ?: ExpenseCategory.fromValue(expense.categoryId)
                    expense.toDomain(category, items.map(ExpenseItemEntity::toDomain))
                }
            }

        override suspend fun getExpense(id: String): Expense? {
            val entity = expenseDao.findById(id) ?: return null
            val category =
                categoryDao.findById(entity.categoryId)?.toDomain()
                    ?: ExpenseCategory.fromValue(entity.categoryId)
            val items = expenseItemDao.findByExpense(id).map(ExpenseItemEntity::toDomain)
            return entity.toDomain(category, items)
        }

        override suspend fun saveExpense(expense: Expense) {
            database.withTransaction {
                val category =
                    categoryDao.findById(expense.category.id)
                        ?: throw IllegalArgumentException("A categoria selecionada não existe mais.")
                expenseDao.insert(
                    ExpenseEntity
                        .fromDomain(
                            expense.copy(category = category.toDomain()),
                            now = System.currentTimeMillis(),
                        ).copy(syncStatus = SyncStatus.PENDING),
                )
                expenseItemDao.deleteByExpense(expense.id)
                expenseItemDao.insertAll(expense.items.toEntities(expense.id))
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun updateExpense(expense: Expense) {
            database.withTransaction {
                val current =
                    expenseDao.findById(expense.id)
                        ?: throw IllegalArgumentException("A despesa não existe mais.")
                val category =
                    categoryDao.findById(expense.category.id)
                        ?: throw IllegalArgumentException("A categoria selecionada não existe mais.")
                expenseDao.update(
                    current.copy(
                        merchantName = expense.merchantName,
                        amountCents = expense.amountCents,
                        date = expense.date,
                        categoryId = category.id,
                        notes = expense.notes,
                        updatedAt = System.currentTimeMillis(),
                        syncStatus = SyncStatus.PENDING,
                        receiptPhotoPath = current.receiptPhotoPath,
                        source = current.source,
                        locationAddress = expense.location?.address,
                        locationLatitude = expense.location?.point?.latitude,
                        locationLongitude = expense.location?.point?.longitude,
                    ),
                )
                expenseItemDao.deleteByExpense(expense.id)
                expenseItemDao.insertAll(expense.items.toEntities(expense.id))
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun deleteExpense(id: String) {
            database.withTransaction {
                val expense =
                    expenseDao.findById(id)
                        ?: throw IllegalArgumentException("A despesa não existe mais.")
                if (expense.deletedAt == null) {
                    expenseDao.markDeleted(id, System.currentTimeMillis())
                }
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun deleteExpenses(ids: Collection<String>) {
            if (ids.isEmpty()) return
            database.withTransaction {
                expenseDao.markDeleted(ids.toList(), System.currentTimeMillis())
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun restoreExpense(id: String) {
            database.withTransaction {
                expenseDao.findById(id)
                    ?: throw IllegalArgumentException("A despesa não existe mais.")
                expenseDao.restore(id, System.currentTimeMillis())
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun restoreExpenses(ids: Collection<String>) {
            if (ids.isEmpty()) return
            database.withTransaction {
                expenseDao.restore(ids.toList(), System.currentTimeMillis())
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun updateReceiptPhoto(
            id: String,
            path: String,
        ) {
            database.withTransaction {
                expenseDao.findById(id)
                    ?: throw IllegalArgumentException("A despesa não existe mais.")
                expenseDao.updatePhotoPath(id, path, System.currentTimeMillis())
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun addCategory(label: String) {
            database.withTransaction {
                val normalizedLabel = validateCategoryLabel(label)
                categoryDao.insert(
                    CategoryEntity(
                        id = "custom:${UUID.randomUUID()}",
                        label = normalizedLabel,
                        isDefault = false,
                    ),
                )
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun updateCategory(
            id: String,
            label: String,
        ) {
            database.withTransaction {
                val current =
                    categoryDao.findById(id)
                        ?: throw IllegalArgumentException("A categoria não existe mais.")
                require(CategoryRules.canEdit(current.toDomain())) { "A categoria padrão não pode ser editada." }
                val normalizedLabel = validateCategoryLabel(label, excludingId = id)
                categoryDao.update(current.copy(label = normalizedLabel))
            }
            syncTrigger.onLocalChange()
        }

        override suspend fun deleteCategory(id: String) {
            database.withTransaction {
                val categories = categoryDao.getAll().map(CategoryEntity::toDomain)
                // canDelete só responde sim ou não: a existência é checada à parte para manter as duas mensagens.
                require(categories.any { it.id == id }) { "A categoria não existe mais." }
                require(CategoryRules.canDelete(categories, id)) { "A última categoria não pode ser excluída." }

                val fallbackCategory = checkNotNull(CategoryRules.fallbackCategory(categories, id))
                categoryDao.reassignExpenses(id, fallbackCategory.id)
                categoryDao.deleteById(id)
            }
            syncTrigger.onLocalChange()
        }

        override fun observeTrashed(): Flow<List<TrashedExpense>> =
            combine(expenseDao.observeTrashed(), observeCategories()) { expenses, categories ->
                val categoriesById = categories.associateBy(ExpenseCategory::id)
                expenses.mapNotNull { entity ->
                    val deletedAt = entity.deletedAt ?: return@mapNotNull null
                    val category =
                        categoriesById[entity.categoryId] ?: ExpenseCategory.fromValue(entity.categoryId)
                    TrashedExpense(expense = entity.toDomain(category), deletedAt = deletedAt)
                }
            }

        override suspend fun purgeExpenses(
            ids: Collection<String>,
            scheduleSync: Boolean,
        ) {
            if (ids.isEmpty()) return
            val photos = mutableListOf<String>()
            var shouldSync = false
            database.withTransaction {
                val rows =
                    expenseDao
                        .findByIds(ids.distinct())
                        .filter { it.deletedAt != null && it.purgedAt == null }
                val ownedIds = rows.mapNotNull { row -> row.id.takeIf { row.ownerId != null } }
                val localIds = rows.mapNotNull { row -> row.id.takeIf { row.ownerId == null } }
                if (ownedIds.isNotEmpty()) {
                    expenseDao.markPurged(ownedIds, System.currentTimeMillis())
                    shouldSync = true
                }
                if (localIds.isNotEmpty()) {
                    localIds.forEach { id -> expenseItemDao.deleteByExpense(id) }
                    rows.filter { it.ownerId == null }.mapNotNullTo(photos) { it.receiptPhotoPath }
                    expenseDao.deleteByIds(localIds)
                }
            }
            photos.forEach { path -> File(path).delete() }
            if (shouldSync && scheduleSync) syncTrigger.onLocalChange()
        }

        override suspend fun purgeExpired(
            now: Long,
            scheduleSync: Boolean,
        ) {
            val ids = expenseDao.findExpiredIds(now - TrashRetention.MILLIS)
            purgeExpenses(ids, scheduleSync)
        }

        private suspend fun validateCategoryLabel(
            label: String,
            excludingId: String? = null,
        ): String {
            val existing = categoryDao.findByLabel(label.trim())
            val isDuplicate = existing != null && existing.id != excludingId
            return CategoryRules.normalizeLabel(label, isDuplicate)
        }

        private fun List<ExpenseItem>.toEntities(expenseId: String): List<ExpenseItemEntity> =
            mapIndexed { position, item -> ExpenseItemEntity.fromDomain(expenseId, item, position) }

        private fun List<ExpenseEntity>.toDomain(categories: List<ExpenseCategory>): List<Expense> {
            val categoriesById = categories.associateBy(ExpenseCategory::id)
            return map { entity ->
                entity.toDomain(
                    categoriesById[entity.categoryId] ?: ExpenseCategory.fromValue(entity.categoryId),
                )
            }
        }
    }
