package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SharedExpenseRecorderDao {
    @Query(
        """
        SELECT * FROM shared_expense_recorders
        WHERE sharedExpenseId = :expenseId AND deletedAt IS NULL
        ORDER BY memberId
        """,
    )
    fun observeByExpense(expenseId: String): Flow<List<SharedExpenseRecorderEntity>>

    @Query("SELECT * FROM shared_expense_recorders WHERE sharedExpenseId = :expenseId")
    suspend fun findByExpense(expenseId: String): List<SharedExpenseRecorderEntity>

    @Insert
    suspend fun insert(recorder: SharedExpenseRecorderEntity)

    @Update
    suspend fun update(recorder: SharedExpenseRecorderEntity)

    @Query(
        "UPDATE shared_expense_recorders SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )
}
