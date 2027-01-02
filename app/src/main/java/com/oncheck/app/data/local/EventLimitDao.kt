package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.oncheck.app.domain.model.EventLimitKind
import kotlinx.coroutines.flow.Flow

@Dao
interface EventLimitDao {
    @Query(
        """
        SELECT event_limits.* FROM event_limits
        INNER JOIN event_editions ON event_editions.id = event_limits.editionId
        WHERE event_limits.editionId = :editionId
          AND event_limits.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        ORDER BY event_limits.kind, event_limits.id
        """,
    )
    fun observeByEdition(editionId: String): Flow<List<EventLimitEntity>>

    @Query(
        """
        SELECT event_limits.* FROM event_limits
        INNER JOIN event_editions ON event_editions.id = event_limits.editionId
        WHERE event_limits.editionId = :editionId
          AND event_limits.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        """,
    )
    suspend fun findByEdition(editionId: String): List<EventLimitEntity>

    @Query("SELECT * FROM event_limits WHERE editionId = :editionId")
    suspend fun findAllByEdition(editionId: String): List<EventLimitEntity>

    @Query("SELECT * FROM event_limits WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): EventLimitEntity?

    @Query(
        """
        SELECT * FROM event_limits
        WHERE editionId = :editionId
          AND kind = :kind
          AND ((:categoryId IS NULL AND categoryId IS NULL) OR categoryId = :categoryId)
          AND deletedAt IS NULL
        LIMIT 1
        """,
    )
    suspend fun findByEditionKindAndCategory(
        editionId: String,
        kind: EventLimitKind,
        categoryId: String?,
    ): EventLimitEntity?

    @Query(
        """
        SELECT * FROM event_limits
        WHERE editionId = :editionId
          AND kind = :kind
          AND ((:categoryId IS NULL AND categoryId IS NULL) OR categoryId = :categoryId)
        LIMIT 1
        """,
    )
    suspend fun findByEditionKindAndCategoryIncludingDeleted(
        editionId: String,
        kind: EventLimitKind,
        categoryId: String?,
    ): EventLimitEntity?

    @Insert
    suspend fun insert(limit: EventLimitEntity)

    @Upsert
    suspend fun upsert(limit: EventLimitEntity)

    @Update
    suspend fun update(limit: EventLimitEntity)

    @Query("UPDATE event_limits SET syncStatus = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(
        id: String,
        updatedAt: Long,
    )

    @Query(
        "UPDATE event_limits SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )

    @Query(
        "UPDATE event_limits SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE editionId = :editionId AND deletedAt IS NULL",
    )
    suspend fun markDeletedByEdition(
        editionId: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )
}
