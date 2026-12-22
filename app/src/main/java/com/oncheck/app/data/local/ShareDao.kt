package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.oncheck.app.domain.model.ShareStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ShareDao {
    @Query(
        """
        SELECT * FROM shares
        WHERE cycleId = :cycleId AND deletedAt IS NULL
        ORDER BY memberId
        """,
    )
    fun observeByCycle(cycleId: String): Flow<List<ShareEntity>>

    @Query("SELECT * FROM shares WHERE cycleId = :cycleId")
    suspend fun findByCycle(cycleId: String): List<ShareEntity>

    @Query(
        """
        SELECT * FROM shares
        WHERE memberId = :memberId AND status = 'PENDING' AND deletedAt IS NULL
        """,
    )
    suspend fun findPendingByMember(memberId: String): List<ShareEntity>

    @Query(
        """
        SELECT DISTINCT memberId FROM shares
        WHERE memberId IN (:memberIds) AND status = :status AND deletedAt IS NULL
        """,
    )
    suspend fun findMemberIdsWithStatus(
        memberIds: List<String>,
        status: ShareStatus,
    ): List<String>

    @Insert
    suspend fun insert(share: ShareEntity)

    @Update
    suspend fun update(share: ShareEntity)

    @Query(
        "UPDATE shares SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )
}
