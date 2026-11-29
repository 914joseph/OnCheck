package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.CategoryDao
import com.oncheck.app.data.local.CategoryEntity
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.repository.ExpenseRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class ExpenseRepositoryImpl @Inject constructor(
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

    override suspend fun saveExpense(expense: Expense): Long = database.withTransaction {
        val category = categoryDao.findById(expense.category.id)
            ?: throw IllegalArgumentException("A categoria selecionada não existe mais.")
        expenseDao.insert(
            ExpenseEntity.fromDomain(expense.copy(category = category.toDomain())),
        )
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

    override suspend fun updateCategory(id: String, label: String) {
        database.withTransaction {
            val current = categoryDao.findById(id)
                ?: throw IllegalArgumentException("A categoria não existe mais.")
            val normalizedLabel = validateCategoryLabel(label, excludingId = id)
            categoryDao.update(current.copy(label = normalizedLabel))
        }
    }

    override suspend fun deleteCategory(id: String) {
        database.withTransaction {
            val categories = categoryDao.getAll()
            require(categories.any { it.id == id }) { "A categoria não existe mais." }
            require(categories.size > 1) { "A última categoria não pode ser excluída." }

            val fallbackCategory = categories.firstOrNull {
                it.id == ExpenseCategory.OUTROS.id && it.id != id
            } ?: categories.first { it.id != id }
            categoryDao.reassignExpenses(id, fallbackCategory.id)
            categoryDao.deleteById(id)
        }
    }

    private suspend fun validateCategoryLabel(label: String, excludingId: String? = null): String {
        val normalizedLabel = label.trim()
        require(normalizedLabel.isNotEmpty()) { "Informe o nome da categoria." }
        require(normalizedLabel.length <= MAX_CATEGORY_NAME_LENGTH) {
            "O nome da categoria deve ter no máximo $MAX_CATEGORY_NAME_LENGTH caracteres."
        }
        val existing = categoryDao.findByLabel(normalizedLabel)
        require(existing == null || existing.id == excludingId) {
            "Já existe uma categoria com esse nome."
        }
        return normalizedLabel
    }

    private companion object {
        const val MAX_CATEGORY_NAME_LENGTH = 40
    }
}
