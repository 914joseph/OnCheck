package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentDao {
    @Query(
        """
        SELECT * FROM payments
        WHERE cycleId = :cycleId AND deletedAt IS NULL
        ORDER BY paidAt, id
        """,
    )
    fun observeByCycle(cycleId: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): PaymentEntity?

    @Query(
        """
        SELECT * FROM payments
        WHERE cycleId = :cycleId AND deletedAt IS NULL
        ORDER BY paidAt, id
        """,
    )
    suspend fun findByCycle(cycleId: String): List<PaymentEntity>

    @Insert
    suspend fun insert(payment: PaymentEntity)

    @Update
    suspend fun update(payment: PaymentEntity)

    @Query(
        "UPDATE payments SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )
}
