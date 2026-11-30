package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.CategoryDao
import com.oncheck.app.data.local.CategoryEntity
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.domain.model.CategoryRules
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.repository.ExpenseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject

class ExpenseRepositoryImpl
    @Inject
    constructor(
        private val database: AppDatabase,
        private val expenseDao: ExpenseDao,
        private val categoryDao: CategoryDao,
    ) : ExpenseRepository {
        override fun observeCategories(): Flow<List<ExpenseCategory>> =
            categoryDao.observeAll().map { categories -> categories.map(CategoryEntity::toDomain) }

        override fun observeExpenses(): Flow<List<Expense>> =
            combine(expenseDao.observeAll(), observeCategories()) { expenses, categories ->
                val categoriesById = categories.associateBy(ExpenseCategory::id)
                expenses.map { entity ->
                    entity.toDomain(
                        categoriesById[entity.categoryId] ?: ExpenseCategory.fromValue(entity.categoryId),
                    )
                }
            }

        override suspend fun saveExpense(expense: Expense) {
            database.withTransaction {
                val category =
                    categoryDao.findById(expense.category.id)
                        ?: throw IllegalArgumentException("A categoria selecionada não existe mais.")
                expenseDao.insert(
                    ExpenseEntity.fromDomain(
                        expense.copy(category = category.toDomain()),
                        now = System.currentTimeMillis(),
                    ),
                )
            }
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
        }

        private suspend fun validateCategoryLabel(
            label: String,
            excludingId: String? = null,
        ): String {
            val existing = categoryDao.findByLabel(label.trim())
            val isDuplicate = existing != null && existing.id != excludingId
            return CategoryRules.normalizeLabel(label, isDuplicate)
        }
    }
