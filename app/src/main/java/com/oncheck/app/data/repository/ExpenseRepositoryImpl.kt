package com.oncheck.app.data.repository

import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.repository.ExpenseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ExpenseRepositoryImpl @Inject constructor(
    private val expenseDao: ExpenseDao,
) : ExpenseRepository {
    override fun observeExpenses(): Flow<List<Expense>> =
        expenseDao.observeAll().map { entities -> entities.map(ExpenseEntity::toDomain) }

    override suspend fun saveExpense(expense: Expense): Long =
        expenseDao.insert(ExpenseEntity.fromDomain(expense))
}
