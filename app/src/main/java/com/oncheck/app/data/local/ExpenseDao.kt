package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE deletedAt IS NULL ORDER BY date DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query(
        """
        SELECT * FROM expenses
        WHERE deletedAt IS NULL
          AND (:pattern IS NULL OR merchantName LIKE :pattern ESCAPE '\'
               OR notes LIKE :pattern ESCAPE '\'
               OR locationAddress LIKE :pattern ESCAPE '\')
          AND (:categoryId IS NULL OR category = :categoryId)
          AND (:startAt IS NULL OR date >= :startAt)
          AND (:endAt IS NULL OR date < :endAt)
        ORDER BY date DESC
        """,
    )
    fun observeFiltered(
        pattern: String?,
        categoryId: String?,
        startAt: Long?,
        endAt: Long?,
    ): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id AND deletedAt IS NULL LIMIT 1")
    fun observeById(id: String): Flow<ExpenseEntity?>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: ExpenseEntity): Long

    @Update
    suspend fun update(expense: ExpenseEntity)

    @Query(
        "UPDATE expenses SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )

    @Query(
        "UPDATE expenses SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id IN (:ids) AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        ids: List<String>,
        at: Long,
    )

    @Query(
        "UPDATE expenses SET deletedAt = NULL, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND purgedAt IS NULL",
    )
    suspend fun restore(
        id: String,
        at: Long,
    )

    @Query(
        "UPDATE expenses SET deletedAt = NULL, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id IN (:ids) AND purgedAt IS NULL",
    )
    suspend fun restore(
        ids: List<String>,
        at: Long,
    )

    @Query(
        """
        SELECT * FROM expenses
        WHERE deletedAt IS NOT NULL AND purgedAt IS NULL
        ORDER BY deletedAt DESC
        """,
    )
    fun observeTrashed(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<ExpenseEntity>

    @Query(
        """
        SELECT id FROM expenses
        WHERE deletedAt IS NOT NULL AND purgedAt IS NULL AND deletedAt <= :cutoff
        """,
    )
    suspend fun findExpiredIds(cutoff: Long): List<String>

    @Query(
        "UPDATE expenses SET purgedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id IN (:ids) AND ownerId IS NOT NULL AND deletedAt IS NOT NULL AND purgedAt IS NULL",
    )
    suspend fun markPurged(
        ids: List<String>,
        at: Long,
    )

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM expenses WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query(
        "UPDATE expenses SET receiptPhotoPath = :path, updatedAt = :at, syncStatus = 'PENDING' WHERE id = :id",
    )
    suspend fun updatePhotoPath(
        id: String,
        path: String,
        at: Long,
    )

    /** Linhas que ainda não existem no servidor ou mudaram desde a última sincronização. */
    @Query("SELECT * FROM expenses WHERE syncStatus IN ('LOCAL', 'PENDING')")
    suspend fun getPendingForSync(): List<ExpenseEntity>

    @Query("SELECT COUNT(*) FROM expenses WHERE syncStatus IN ('LOCAL', 'PENDING')")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM expenses WHERE category = :categoryId AND deletedAt IS NULL")
    suspend fun countLiveByCategory(categoryId: String): Int

    /** Despesas que a pessoa ainda vê e que não pertencem a nenhuma conta. */
    @Query("SELECT COUNT(*) FROM expenses WHERE ownerId IS NULL AND deletedAt IS NULL")
    suspend fun countUnownedLive(): Int

    @Query(
        "UPDATE expenses SET ownerId = :ownerId, syncStatus = 'SYNCED', updatedAt = :updatedAt WHERE id = :id",
    )
    suspend fun markSynced(
        id: String,
        ownerId: String,
        updatedAt: Long,
    )

    /**
     * Despesas excluídas que pertenciam a uma conta: seriam enviadas como linhas excluídas para a
     * próxima conta que sincronizasse neste aparelho.
     */
    @Query(
        "DELETE FROM expense_items WHERE expenseId IN " +
            "(SELECT id FROM expenses WHERE ownerId IS NOT NULL AND deletedAt IS NOT NULL)",
    )
    suspend fun deleteItemsOfDeletedAccountExpenses()

    @Query("DELETE FROM expenses WHERE ownerId IS NOT NULL AND deletedAt IS NOT NULL")
    suspend fun deleteDeletedAccountExpenses()

    /** As despesas que sobraram deixam de ser da conta e passam a ser dados de visitante. */
    @Query("UPDATE expenses SET ownerId = NULL, syncStatus = 'LOCAL' WHERE ownerId IS NOT NULL")
    suspend fun detachFromAccount()
}
