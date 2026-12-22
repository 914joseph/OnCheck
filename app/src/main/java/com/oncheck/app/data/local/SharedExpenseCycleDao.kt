package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SharedExpenseCycleDao {
    @Query(
        """
        SELECT * FROM shared_expense_cycles
        WHERE sharedExpenseId = :expenseId AND deletedAt IS NULL
        ORDER BY competenceYear, competenceMonth
        """,
    )
    fun observeByExpense(expenseId: String): Flow<List<SharedExpenseCycleEntity>>

    @Query("SELECT * FROM shared_expense_cycles WHERE sharedExpenseId = :expenseId")
    suspend fun findByExpense(expenseId: String): List<SharedExpenseCycleEntity>

    @Query("SELECT * FROM shared_expense_cycles WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): SharedExpenseCycleEntity?

    @Query("SELECT * FROM shared_expense_cycles WHERE deletedAt IS NULL AND status != 'PAID'")
    suspend fun findUnsettled(): List<SharedExpenseCycleEntity>

    @Query(
        """
        SELECT * FROM shared_expense_cycles
        WHERE sharedExpenseId = :expenseId
          AND competenceYear = :year
          AND competenceMonth = :month
        LIMIT 1
        """,
    )
    suspend fun findByCompetence(
        expenseId: String,
        year: Int,
        month: Int,
    ): SharedExpenseCycleEntity?

    @Insert
    suspend fun insert(cycle: SharedExpenseCycleEntity)

    @Update
    suspend fun update(cycle: SharedExpenseCycleEntity)

    @Query(
        "UPDATE shared_expense_cycles SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )
}
