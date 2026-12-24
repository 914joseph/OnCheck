package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EventContributionDao {
    @Query(
        """
        SELECT event_contributions.* FROM event_contributions
        INNER JOIN event_editions ON event_editions.id = event_contributions.editionId
        WHERE event_contributions.editionId = :editionId
          AND event_contributions.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        ORDER BY event_contributions.createdAt, event_contributions.id
        """,
    )
    fun observeByEdition(editionId: String): Flow<List<EventContributionEntity>>

    @Query(
        """
        SELECT event_contributions.* FROM event_contributions
        INNER JOIN event_editions ON event_editions.id = event_contributions.editionId
        WHERE event_contributions.editionId = :editionId
          AND event_contributions.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        """,
    )
    suspend fun findByEdition(editionId: String): List<EventContributionEntity>

    @Query("SELECT * FROM event_contributions WHERE editionId = :editionId")
    suspend fun findAllByEdition(editionId: String): List<EventContributionEntity>

    @Query("SELECT * FROM event_contributions WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): EventContributionEntity?

    @Insert
    suspend fun insert(contribution: EventContributionEntity)

    @Upsert
    suspend fun upsert(contribution: EventContributionEntity)

    @Update
    suspend fun update(contribution: EventContributionEntity)

    @Query(
        "UPDATE event_contributions SET syncStatus = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt",
    )
    suspend fun markSynced(
        id: String,
        updatedAt: Long,
    )

    @Query(
        "UPDATE event_contributions SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )

    @Query(
        "UPDATE event_contributions SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE editionId = :editionId AND deletedAt IS NULL",
    )
    suspend fun markDeletedByEdition(
        editionId: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )
}
