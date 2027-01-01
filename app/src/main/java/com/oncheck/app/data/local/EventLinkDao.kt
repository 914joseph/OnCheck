package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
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

    @Query("SELECT * FROM event_links WHERE editionId = :editionId")
    suspend fun findAllByEdition(editionId: String): List<EventLinkEntity>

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
          AND event_links.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
          AND event_series.deletedAt IS NULL
        """,
    )
    suspend fun findByFamily(familyId: String): List<EventLinkEntity>

    /**
     * Vínculos ativos das edições da família cuja nota é desta pessoa. Nota sem dono registrado
     * (lançada sem login e ainda não sincronizada) conta como deste aparelho.
     */
    @Query(
        """
        SELECT event_links.* FROM event_links
        INNER JOIN event_editions ON event_editions.id = event_links.editionId
        INNER JOIN event_series ON event_series.id = event_editions.seriesId
        INNER JOIN expenses ON expenses.id = event_links.expenseId
        WHERE event_series.familyId = :familyId
          AND (expenses.ownerId = :ownerId OR expenses.ownerId IS NULL)
          AND event_links.deletedAt IS NULL
          AND event_editions.deletedAt IS NULL
          AND event_series.deletedAt IS NULL
        """,
    )
    suspend fun findActiveByFamilyAndOwner(
        familyId: String,
        ownerId: String,
    ): List<EventLinkEntity>

    @Insert
    suspend fun insert(link: EventLinkEntity)

    @Upsert
    suspend fun upsert(link: EventLinkEntity)

    @Update
    suspend fun update(link: EventLinkEntity)

    @Query("UPDATE event_links SET syncStatus = 'SYNCED' WHERE expenseId = :expenseId AND updatedAt = :updatedAt")
    suspend fun markSynced(
        expenseId: String,
        updatedAt: Long,
    )

    @Query(
        "UPDATE event_links SET stageId = NULL, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE stageId = :stageId AND deletedAt IS NULL",
    )
    suspend fun clearStageId(
        stageId: String,
        at: Long,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    )

    @Query("DELETE FROM event_links WHERE expenseId = :expenseId")
    suspend fun deleteByExpenseId(expenseId: String)

    /**
     * Vínculo desfeito em evento da família. A linha fica para avisar o remoto; sem ela, o
     * vínculo voltaria no próximo puxamento.
     */
    @Query(
        "UPDATE event_links SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE expenseId = :expenseId AND deletedAt IS NULL",
    )
    suspend fun markDeletedByExpenseId(
        expenseId: String,
        at: Long,
        syncStatus: SyncStatus,
    )

    @Query("DELETE FROM event_links WHERE editionId = :editionId")
    suspend fun deleteByEditionId(editionId: String)

    @Query(
        "UPDATE event_links SET deletedAt = :at, updatedAt = :at, syncStatus = :syncStatus " +
            "WHERE editionId = :editionId AND deletedAt IS NULL",
    )
    suspend fun markDeletedByEditionId(
        editionId: String,
        at: Long,
        syncStatus: SyncStatus,
    )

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
