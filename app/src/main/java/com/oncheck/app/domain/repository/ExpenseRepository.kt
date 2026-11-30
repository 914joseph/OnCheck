package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import kotlinx.coroutines.flow.Flow

interface ExpenseRepository {
    fun observeExpenses(): Flow<List<Expense>>

    fun observeCategories(): Flow<List<ExpenseCategory>>

    suspend fun saveExpense(expense: Expense): Long

    suspend fun addCategory(label: String)

    suspend fun updateCategory(
        id: String,
        label: String,
    )

    suspend fun deleteCategory(id: String)
}
