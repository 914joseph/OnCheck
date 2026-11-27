package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Expense
import kotlinx.coroutines.flow.Flow

interface ExpenseRepository {
    fun observeExpenses(): Flow<List<Expense>>

    suspend fun saveExpense(expense: Expense): Long
}
