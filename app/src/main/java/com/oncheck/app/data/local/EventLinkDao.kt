package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EventLinkDao {
    @Query(
        """
        SELECT event_links.* FROM event_links
        INNER JOIN event_editions ON event_editions.id = event_links.editionId
        WHERE event_links.editionId = :editionId
          AND event_links.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        ORDER BY event_links.expenseId
        """,
    )
    fun observeByEdition(editionId: String): Flow<List<EventLinkEntity>>

    @Query(
        """
        SELECT event_links.* FROM event_links
        INNER JOIN event_editions ON event_editions.id = event_links.editionId
        WHERE event_links.editionId = :editionId
          AND event_links.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        """,
    )
    suspend fun findByEdition(editionId: String): List<EventLinkEntity>

    @Query("SELECT * FROM event_links WHERE expenseId = :expenseId LIMIT 1")
    suspend fun findByExpenseId(expenseId: String): EventLinkEntity?

    @Query(
        """
        SELECT event_links.* FROM event_links
        INNER JOIN event_editions ON event_editions.id = event_links.editionId
        WHERE event_links.expenseId = :expenseId
          AND event_links.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
        LIMIT 1
        """,
    )
    fun observeByExpenseId(expenseId: String): Flow<EventLinkEntity?>

    @Query(
        """
        SELECT event_links.* FROM event_links
        INNER JOIN event_editions ON event_editions.id = event_links.editionId
        INNER JOIN event_series ON event_series.id = event_editions.seriesId
        WHERE event_series.familyId = :familyId
        """,
    )
    suspend fun findByFamily(familyId: String): List<EventLinkEntity>

    @Insert
    suspend fun insert(link: EventLinkEntity)

    @Update
    suspend fun update(link: EventLinkEntity)

    @Query(
        "UPDATE event_links SET stageId = NULL, updatedAt = :at, syncStatus = 'LOCAL' " +
            "WHERE stageId = :stageId",
    )
    suspend fun clearStageId(
        stageId: String,
        at: Long,
    )

    @Query("DELETE FROM event_links WHERE expenseId = :expenseId")
    suspend fun deleteByExpenseId(expenseId: String)

    @Query("DELETE FROM event_links WHERE editionId = :editionId")
    suspend fun deleteByEditionId(editionId: String)

    @Query(
        """
        DELETE FROM event_links
        WHERE editionId IN (
            SELECT event_editions.id FROM event_editions
            INNER JOIN event_series ON event_series.id = event_editions.seriesId
            WHERE event_series.familyId = :familyId
        )
        """,
    )
    suspend fun deleteByFamily(familyId: String)
}
