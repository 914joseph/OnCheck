package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EventStageDao {
    @Query(
        """
        SELECT event_stages.* FROM event_stages
        INNER JOIN event_editions ON event_editions.id = event_stages.editionId
        WHERE event_stages.editionId = :editionId
          AND event_stages.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        ORDER BY event_stages.dueAt, event_stages.id
        """,
    )
    fun observeByEdition(editionId: String): Flow<List<EventStageEntity>>

    @Query(
        """
        SELECT event_stages.* FROM event_stages
        INNER JOIN event_editions ON event_editions.id = event_stages.editionId
        WHERE event_stages.editionId = :editionId
          AND event_stages.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        ORDER BY event_stages.dueAt, event_stages.id
        """,
    )
    suspend fun findByEdition(editionId: String): List<EventStageEntity>

    @Query("SELECT * FROM event_stages WHERE editionId = :editionId")
    suspend fun findAllByEdition(editionId: String): List<EventStageEntity>

    @Query("SELECT * FROM event_stages WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): EventStageEntity?

    @Query(
        """
        SELECT event_stages.* FROM event_stages
        INNER JOIN event_editions ON event_editions.id = event_stages.editionId
        INNER JOIN event_series ON event_series.id = event_editions.seriesId
        WHERE event_stages.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
          AND event_series.deletedAt IS NULL
          AND event_series.scope = 'PESSOAL'
          AND event_editions.status IN ('PLANEJANDO', 'EM_ANDAMENTO')
          AND event_stages.status != 'PAGA'
        """,
    )
    suspend fun findLiveRemindable(): List<EventStageEntity>

    @Insert
    suspend fun insert(stage: EventStageEntity)

    @Upsert
    suspend fun upsert(stage: EventStageEntity)

    @Update
    suspend fun update(stage: EventStageEntity)

    @Query("UPDATE event_stages SET syncStatus = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(
        id: String,
        updatedAt: Long,
    )

    @Query(
        "UPDATE event_stages SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )

    @Query(
        "UPDATE event_stages SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE editionId = :editionId AND deletedAt IS NULL",
    )
    suspend fun markDeletedByEdition(
        editionId: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )
}
