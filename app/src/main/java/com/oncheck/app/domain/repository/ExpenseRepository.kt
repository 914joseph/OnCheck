package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import kotlinx.coroutines.flow.Flow

interface ExpenseRepository {
    fun observeExpenses(): Flow<List<Expense>>

    fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>>

    fun observeExpense(id: String): Flow<Expense?>

    fun observeCategories(): Flow<List<ExpenseCategory>>

    suspend fun getExpense(id: String): Expense?

    suspend fun saveExpense(expense: Expense)

    /** Atualiza apenas os campos editáveis e preserva os metadados da linha existente. */
    suspend fun updateExpense(expense: Expense)

    /** Exclui logicamente; chamadas repetidas para uma despesa já excluída não alteram nada. */
    suspend fun deleteExpense(id: String)

    suspend fun restoreExpense(id: String)

    suspend fun updateReceiptPhoto(
        id: String,
        path: String,
    )

    suspend fun addCategory(label: String)

    suspend fun updateCategory(
        id: String,
        label: String,
    )

    suspend fun deleteCategory(id: String)
}
