package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EventEditionDao {
    @Query(
        """
        SELECT * FROM event_editions
        WHERE seriesId = :seriesId AND deletedAt IS NULL
        ORDER BY startsAt, id
        """,
    )
    fun observeBySeries(seriesId: String): Flow<List<EventEditionEntity>>

    @Query("SELECT * FROM event_editions WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<EventEditionEntity?>

    @Query("SELECT * FROM event_editions WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): EventEditionEntity?

    @Query(
        """
        SELECT * FROM event_editions
        WHERE seriesId = :seriesId AND deletedAt IS NULL
        ORDER BY startsAt, id
        """,
    )
    suspend fun findBySeries(seriesId: String): List<EventEditionEntity>

    @Query("SELECT * FROM event_editions WHERE seriesId = :seriesId")
    suspend fun findAllBySeries(seriesId: String): List<EventEditionEntity>

    @Insert
    suspend fun insert(edition: EventEditionEntity)

    @Upsert
    suspend fun upsert(edition: EventEditionEntity)

    @Update
    suspend fun update(edition: EventEditionEntity)

    @Query("UPDATE event_editions SET syncStatus = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(
        id: String,
        updatedAt: Long,
    )

    @Query(
        "UPDATE event_editions SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )

    @Query(
        "UPDATE event_editions SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE seriesId = :seriesId AND deletedAt IS NULL",
    )
    suspend fun markDeletedBySeries(
        seriesId: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )
}
