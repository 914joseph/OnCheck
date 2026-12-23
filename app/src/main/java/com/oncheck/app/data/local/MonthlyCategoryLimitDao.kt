package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MonthlyCategoryLimitDao {
    @Query(
        """
        SELECT * FROM monthly_category_limits
        WHERE deletedAt IS NULL
        ORDER BY categoryId
        """,
    )
    fun observeActive(): Flow<List<MonthlyCategoryLimitEntity>>

    @Query("SELECT * FROM monthly_category_limits WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): MonthlyCategoryLimitEntity?

    @Query(
        """
        SELECT * FROM monthly_category_limits
        WHERE categoryId = :categoryId
          AND deletedAt IS NULL
        LIMIT 1
        """,
    )
    suspend fun findActiveByCategory(categoryId: String): MonthlyCategoryLimitEntity?

    @Query(
        """
        SELECT * FROM monthly_category_limits
        WHERE categoryId = :categoryId
        LIMIT 1
        """,
    )
    suspend fun findByCategoryIncludingDeleted(categoryId: String): MonthlyCategoryLimitEntity?

    @Insert
    suspend fun insert(limit: MonthlyCategoryLimitEntity)

    @Update
    suspend fun update(limit: MonthlyCategoryLimitEntity)

    @Query(
        "UPDATE monthly_category_limits SET deletedAt = :at, updatedAt = :at, syncStatus = 'LOCAL' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )
}
