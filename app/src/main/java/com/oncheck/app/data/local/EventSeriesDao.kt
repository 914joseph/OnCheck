package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EventSeriesDao {
    @Query(
        """
        SELECT * FROM event_series
        WHERE scope = 'PESSOAL' AND deletedAt IS NULL
        ORDER BY name COLLATE NOCASE, id
        """,
    )
    fun observePersonal(): Flow<List<EventSeriesEntity>>

    @Query(
        """
        SELECT * FROM event_series
        WHERE scope = 'FAMILIA' AND familyId = :familyId AND deletedAt IS NULL
        ORDER BY name COLLATE NOCASE, id
        """,
    )
    fun observeFamily(familyId: String): Flow<List<EventSeriesEntity>>

    @Query("SELECT * FROM event_series WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<EventSeriesEntity?>

    @Query("SELECT * FROM event_series WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): EventSeriesEntity?

    @Query(
        """
        SELECT * FROM event_series
        WHERE familyId = :familyId AND deletedAt IS NULL
        """,
    )
    suspend fun findByFamily(familyId: String): List<EventSeriesEntity>

    @Query("SELECT * FROM event_series WHERE familyId = :familyId")
    suspend fun findAllByFamily(familyId: String): List<EventSeriesEntity>

    @Insert
    suspend fun insert(series: EventSeriesEntity)

    @Upsert
    suspend fun upsert(series: EventSeriesEntity)

    @Update
    suspend fun update(series: EventSeriesEntity)

    /** Só a linha que ainda tem o mesmo `updatedAt` do envio: uma edição feita depois segue pendente. */
    @Query("UPDATE event_series SET syncStatus = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(
        id: String,
        updatedAt: Long,
    )

    @Query(
        "UPDATE event_series SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )
}
