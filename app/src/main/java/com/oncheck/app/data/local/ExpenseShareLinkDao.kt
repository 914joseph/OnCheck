package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ExpenseShareLinkDao {
    @Query("SELECT * FROM expense_share_links WHERE expenseId = :expenseId LIMIT 1")
    suspend fun findByExpense(expenseId: String): ExpenseShareLinkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(link: ExpenseShareLinkEntity)

    @Query("DELETE FROM expense_share_links WHERE expenseId = :expenseId")
    suspend fun deleteByExpense(expenseId: String)
}
