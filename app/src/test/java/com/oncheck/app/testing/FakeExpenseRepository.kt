package com.oncheck.app.testing

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseSearch
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.ExpenseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class FakeExpenseRepository(
    initialExpenses: List<Expense> = emptyList(),
    initialCategories: List<ExpenseCategory> = ExpenseCategory.DEFAULT_CATEGORIES,
    var observeError: Exception? = null,
    var saveError: Exception? = null,
    var updateError: Exception? = null,
    var deleteError: Exception? = null,
) : ExpenseRepository {
    private val expenses = MutableStateFlow(initialExpenses)
    private val categories = MutableStateFlow(initialCategories)
    private val trashed = MutableStateFlow<List<TrashedExpense>>(emptyList())

    val saved = mutableListOf<Expense>()
    val updated = mutableListOf<Expense>()
    val deleted = mutableListOf<String>()

    fun emitExpenses(updatedExpenses: List<Expense>) {
        expenses.value = updatedExpenses
    }

    fun emitTrashed(rows: List<TrashedExpense>) {
        trashed.value = rows
    }

    override fun observeExpenses(): Flow<List<Expense>> =
        flow {
            observeError?.let { throw it }
            expenses.collect { emit(it) }
        }

    override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> =
        observeExpenses().map { rows ->
            rows.filter { expense ->
                ExpenseSearch.matches(expense, filter.normalizedQuery) &&
                    (filter.categoryId == null || expense.category.id == filter.categoryId)
            }
        }

    override fun observeExpense(id: String): Flow<Expense?> =
        flow {
            observeError?.let { throw it }
            expenses.collect { rows -> emit(rows.find { it.id == id }) }
        }

    override fun observeCategories(): Flow<List<ExpenseCategory>> = categories

    override suspend fun getExpense(id: String): Expense? = expenses.value.find { it.id == id }

    override suspend fun saveExpense(expense: Expense) {
        saveError?.let { throw it }
        saved += expense
        expenses.value = expenses.value.filterNot { it.id == expense.id } + expense
    }

    override suspend fun updateExpense(expense: Expense) {
        updateError?.let { throw it }
        updated += expense
        expenses.value = expenses.value.map { if (it.id == expense.id) expense else it }
    }

    override suspend fun deleteExpense(id: String) {
        deleteError?.let { throw it }
        deleted += id
        val current = expenses.value.find { it.id == id } ?: return
        expenses.value = expenses.value.filterNot { it.id == id }
        trashed.value = trashed.value + TrashedExpense(current, deletedAt = 1L)
    }

    override suspend fun deleteExpenses(ids: Collection<String>) {
        ids.forEach { deleteExpense(it) }
    }

    override suspend fun restoreExpense(id: String) {
        val row = trashed.value.find { it.expense.id == id } ?: return
        trashed.value = trashed.value.filterNot { it.expense.id == id }
        expenses.value = expenses.value + row.expense
    }

    override suspend fun restoreExpenses(ids: Collection<String>) {
        ids.forEach { restoreExpense(it) }
    }

    override suspend fun updateReceiptPhoto(
        id: String,
        path: String,
    ) {
        expenses.value =
            expenses.value.map { expense ->
                if (expense.id == id) expense.copy(receiptPhotoPath = path) else expense
            }
    }

    override suspend fun addCategory(label: String) {
        val category = ExpenseCategory(id = label.lowercase(), label = label, isDefault = false)
        categories.value = categories.value + category
    }

    override suspend fun updateCategory(
        id: String,
        label: String,
    ) {
        categories.value =
            categories.value.map { category ->
                if (category.id == id) category.copy(label = label) else category
            }
    }

    override suspend fun deleteCategory(id: String) {
        categories.value = categories.value.filterNot { it.id == id }
    }

    override fun observeTrashed(): Flow<List<TrashedExpense>> =
        flow {
            observeError?.let { throw it }
            trashed.collect { emit(it) }
        }

    override suspend fun purgeExpenses(
        ids: Collection<String>,
        scheduleSync: Boolean,
    ) {
        trashed.value = trashed.value.filterNot { it.expense.id in ids }
    }

    override suspend fun purgeExpired(
        now: Long,
        scheduleSync: Boolean,
    ) = Unit
}
