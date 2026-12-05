package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseItemDao {
    @Query("SELECT * FROM expense_items WHERE expenseId = :expenseId ORDER BY position")
    fun observeByExpense(expenseId: String): Flow<List<ExpenseItemEntity>>

    @Query("SELECT * FROM expense_items WHERE expenseId = :expenseId ORDER BY position")
    suspend fun findByExpense(expenseId: String): List<ExpenseItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExpenseItemEntity>)

    @Query("DELETE FROM expense_items WHERE expenseId = :expenseId")
    suspend fun deleteByExpense(expenseId: String)
}
