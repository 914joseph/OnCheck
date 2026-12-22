package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SharedExpenseDao {
    @Query(
        """
        SELECT * FROM shared_expenses
        WHERE familyId = :familyId AND deletedAt IS NULL
        ORDER BY title COLLATE NOCASE, id
        """,
    )
    fun observeByFamily(familyId: String): Flow<List<SharedExpenseEntity>>

    @Query("SELECT * FROM shared_expenses WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<SharedExpenseEntity?>

    @Query("SELECT * FROM shared_expenses WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): SharedExpenseEntity?

    @Query(
        """
        SELECT * FROM shared_expenses
        WHERE familyId = :familyId AND deletedAt IS NULL
        """,
    )
    suspend fun findByFamily(familyId: String): List<SharedExpenseEntity>

    @Query(
        """
        SELECT * FROM shared_expenses
        WHERE recurrence = 'MONTHLY'
          AND recurrenceStatus = 'ACTIVE'
          AND deletedAt IS NULL
        """,
    )
    suspend fun findActiveMonthly(): List<SharedExpenseEntity>

    @Insert
    suspend fun insert(expense: SharedExpenseEntity)

    @Update
    suspend fun update(expense: SharedExpenseEntity)

    @Query(
        "UPDATE shared_expenses SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )
}
