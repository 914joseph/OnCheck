package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.FamilyEntity
import com.oncheck.app.data.local.FamilyMemberEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteEventContribution
import com.oncheck.app.domain.remote.RemoteEventContributionWrite
import com.oncheck.app.domain.remote.RemoteEventEdition
import com.oncheck.app.domain.remote.RemoteEventEditionWrite
import com.oncheck.app.domain.remote.RemoteEventLink
import com.oncheck.app.domain.remote.RemoteEventLinkWrite
import com.oncheck.app.domain.remote.RemoteEventSeries
import com.oncheck.app.domain.remote.RemoteEventSeriesWrite
import com.oncheck.app.domain.remote.RemoteEventStage
import com.oncheck.app.domain.remote.RemoteEventStageWrite
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.SystemNotifier
import com.oncheck.app.domain.repository.SystemPostResult
import com.oncheck.app.testing.FakeEventExpensePhotoRepository
import com.oncheck.app.testing.FakeRemoteDataSource
import com.oncheck.app.testing.FakeSessionManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventFamilySyncRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var events: EventRepositoryImpl
    private lateinit var sync: EventFamilySyncRepositoryImpl
    private lateinit var remote: RecordingRemote
    private lateinit var photos: FakeEventExpensePhotoRepository

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        remote = RecordingRemote()
        photos = FakeEventExpensePhotoRepository()
        events =
            EventRepositoryImpl(
                database,
                database.eventSeriesDao(),
                database.eventEditionDao(),
                database.eventStageDao(),
                database.eventLimitDao(),
                database.eventLinkDao(),
                database.eventContributionDao(),
                database.expenseDao(),
                database.familyMemberDao(),
                NotificationRepositoryImpl(database.notificationDao(), FakeSessionManager()),
                SilentNotifier,
            )
        sync =
            EventFamilySyncRepositoryImpl(
                database,
                remote,
                database.familyDao(),
                database.familyMemberDao(),
                database.eventSeriesDao(),
                database.eventEditionDao(),
                database.eventStageDao(),
                database.eventLimitDao(),
                database.eventLinkDao(),
                database.eventContributionDao(),
                database.expenseDao(),
                database.sharedExpenseDao(),
                photos,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `the photos of the family are reconciled after the pull`() =
        runBlocking {
            seedFamily("fam", "owner")

            sync.syncFamily("fam", "owner")

            assertEquals(listOf("fam" to "owner"), photos.syncedWith)
        }

    @Test
    fun `a removal made without network reaches the server on the owner's next sync`() =
        runBlocking {
            seedFamily("fam", "owner")
            database.familyMemberDao().insert(
                FamilyMemberEntity(
                    id = "member-other",
                    familyId = "fam",
                    userId = "other",
                    role = FamilyRole.MEMBER,
                    status = MemberStatus.LEFT,
                    syncStatus = SyncStatus.PENDING,
                ),
            )

            sync.syncFamily("fam", "owner")
            sync.syncFamily("fam", "owner")

            assertEquals(listOf("member-other" to "LEFT"), remote.statusUpdates)
            assertEquals(SyncStatus.SYNCED, database.familyMemberDao().findById("member-other")?.syncStatus)
        }

    @Test
    fun `only what is pending is sent once and then marked synced`() =
        runBlocking {
            seedFamily("fam", "owner")
            val series = createFamilySeries("fam", "owner")
            val editionId =
                database
                    .eventEditionDao()
                    .findBySeries(series.id)
                    .single()
                    .id
            assertEquals(0, remote.seriesWrites)

            sync.syncFamily("fam", "owner")
            assertEquals(1, remote.seriesWrites)
            assertEquals(1, remote.editionWrites)
            assertEquals(
                "SYNCED",
                database
                    .eventSeriesDao()
                    .findById(series.id)
                    ?.syncStatus
                    ?.name,
            )
            assertEquals(
                "SYNCED",
                database
                    .eventEditionDao()
                    .findById(editionId)
                    ?.syncStatus
                    ?.name,
            )

            sync.syncFamily("fam", "owner")
            assertEquals(1, remote.seriesWrites)
            assertEquals(1, remote.editionWrites)
        }

    @Test
    fun `editions of every family series are sent before the stages`() =
        runBlocking {
            seedFamily("fam", "owner")
            val first = createFamilySeries("fam", "owner")
            val second =
                events.createFamilySeries("fam", "owner", "EventoJan", EventRecurrence.UNICA, 10L, 20L)

            sync.syncFamily("fam", "owner")

            assertEquals(1, remote.editionWrites)
            assertEquals(2, remote.editionRows.size)
            assertEquals(
                "SYNCED",
                database
                    .eventEditionDao()
                    .findBySeries(first.id)
                    .single()
                    .syncStatus
                    .name,
            )
            assertEquals(
                "SYNCED",
                database
                    .eventEditionDao()
                    .findBySeries(second.id)
                    .single()
                    .syncStatus
                    .name,
            )
        }

    @Test
    fun `a failed push leaves everything pending and deletes nothing`() =
        runBlocking {
            seedFamily("fam", "owner")
            val series = createFamilySeries("fam", "owner")
            remote.failWrites = true

            val error =
                assertThrows(RemoteException::class.java) {
                    runBlocking { sync.syncFamily("fam", "owner") }
                }

            assertEquals(RemoteError.NETWORK, error.error)
            assertEquals(
                "PENDING",
                database
                    .eventSeriesDao()
                    .findById(series.id)
                    ?.syncStatus
                    ?.name,
            )
        }

    @Test
    fun `someone outside the family is refused before any call`() =
        runBlocking {
            seedFamily("fam", "owner")

            val error =
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking { sync.syncFamily("fam", "stranger") }
                }

            assertEquals(MEMBER_ONLY, error.message)
            assertEquals(0, remote.seriesWrites)
        }

    @Test
    fun `remote rows come into this device and a note from another member is skipped`() =
        runBlocking {
            seedFamily("fam", "owner")
            remote.seriesRows["serie-remota"] = remoteSeries("serie-remota")
            remote.editionRows["edicao-remota"] = remoteEdition("edicao-remota", "serie-remota")
            remote.stageRows["etapa-remota"] = remoteStage("etapa-remota", "edicao-remota")
            remote.linkRows["nota-do-outro"] = remoteLink("nota-do-outro", "edicao-remota")
            remote.contributionRows["aporte-remoto"] = remoteContribution("aporte-remoto", "edicao-remota")

            sync.syncFamily("fam", "owner")

            assertEquals(listOf("serie-remota"), events.observeFamilySeries("fam").first().map { it.id })
            assertEquals(
                "SYNCED",
                database
                    .eventSeriesDao()
                    .findById("serie-remota")
                    ?.syncStatus
                    ?.name,
            )
            assertEquals(1, database.eventStageDao().findByEdition("edicao-remota").size)
            assertEquals(1, database.eventContributionDao().findByEdition("edicao-remota").size)
            // A despesa do outro membro não existe aqui. Sem isso, a chave estrangeira quebraria o pull.
            assertNull(database.eventLinkDao().findByExpenseId("nota-do-outro"))
        }

    @Test
    fun `an unlinked note marker reaches the remote`() =
        runBlocking {
            seedFamily("fam", "owner")
            val series = createFamilySeries("fam", "owner")
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            database.expenseDao().insert(expense("despesa-1"))
            events.linkExpense("despesa-1", editionId, now = 3L, actorUserId = "owner")
            events.unlinkExpense("despesa-1")

            sync.syncFamily("fam", "owner")

            val sent = remote.linkRows.values.single()
            assertNotNull(sent.deletedAt)
            assertEquals(
                "SYNCED",
                database
                    .eventLinkDao()
                    .findByExpenseId("despesa-1")
                    ?.syncStatus
                    ?.name,
            )
            assertTrue(events.observeLinks(editionId).first().isEmpty())
        }

    private suspend fun seedFamily(
        familyId: String,
        userId: String,
    ) {
        database.familyDao().insert(FamilyEntity(id = familyId, name = "Casa", photoPath = null, creatorId = userId))
        database.familyMemberDao().insert(
            FamilyMemberEntity(
                id = "member-$userId",
                familyId = familyId,
                userId = userId,
                role = FamilyRole.OWNER,
                status = MemberStatus.ACTIVE,
            ),
        )
    }

    private suspend fun createFamilySeries(
        familyId: String,
        userId: String,
    ) = events.createFamilySeries(familyId, userId, "Churrasco", EventRecurrence.UNICA, 10L, 20L)

    private fun expense(id: String) =
        ExpenseEntity(
            id = id,
            merchantName = "Padaria",
            amountCents = 1250,
            date = 1L,
            categoryId = "ALIMENTACAO",
            notes = null,
        )

    private companion object {
        const val MEMBER_ONLY = "Só um membro da família pode criar este evento."
    }
}

private object SilentNotifier : SystemNotifier {
    override suspend fun post(
        type: NotificationType,
        notificationId: Int,
        title: String,
        body: String,
        sharedExpenseId: String?,
    ): SystemPostResult = SystemPostResult.Posted(SystemNotificationChannel.DEADLINES)

    override fun cancel(channel: SystemNotificationChannel) = Unit
}

/** Guarda só as tabelas do evento da família. As outras vêm do fake compartilhado. */
private class RecordingRemote : RemoteDataSource by FakeRemoteDataSource() {
    val seriesRows = linkedMapOf<String, RemoteEventSeries>()
    val editionRows = linkedMapOf<String, RemoteEventEdition>()
    val stageRows = linkedMapOf<String, RemoteEventStage>()
    val linkRows = linkedMapOf<String, RemoteEventLink>()
    val contributionRows = linkedMapOf<String, RemoteEventContribution>()
    var failWrites = false
    var seriesWrites = 0
    var editionWrites = 0
    val statusUpdates = mutableListOf<Pair<String, String>>()

    override suspend fun updateFamilyMemberStatus(
        memberId: String,
        status: String,
        updatedAt: String,
    ) {
        statusUpdates += memberId to status
    }

    private fun guard() {
        if (failWrites) throw RemoteException(RemoteError.NETWORK)
    }

    override suspend fun fetchEventSeries(familyId: String): List<RemoteEventSeries> =
        seriesRows.values.filter { it.familyId == familyId }

    override suspend fun upsertEventSeries(rows: List<RemoteEventSeriesWrite>) {
        guard()
        seriesWrites += 1
        rows.forEach { row ->
            seriesRows[row.id] =
                RemoteEventSeries(
                    id = row.id,
                    name = row.name,
                    scope = row.scope,
                    familyId = row.familyId,
                    recurrence = row.recurrence,
                    createdAt = NOW,
                    updatedAt = NOW,
                    deletedAt = row.deletedAt,
                )
        }
    }

    override suspend fun fetchEventEditions(seriesIds: List<String>): List<RemoteEventEdition> =
        editionRows.values.filter { it.seriesId in seriesIds }

    override suspend fun upsertEventEditions(rows: List<RemoteEventEditionWrite>) {
        guard()
        editionWrites += 1
        rows.forEach { row ->
            editionRows[row.id] =
                RemoteEventEdition(
                    id = row.id,
                    seriesId = row.seriesId,
                    startsAt = row.startsAt,
                    endsAt = row.endsAt,
                    status = row.status,
                    frozenPlannedCents = row.frozenPlannedCents,
                    frozenRaisedCents = row.frozenRaisedCents,
                    frozenSpentCents = row.frozenSpentCents,
                    createdAt = NOW,
                    updatedAt = NOW,
                    deletedAt = row.deletedAt,
                )
        }
    }

    override suspend fun fetchEventStages(editionIds: List<String>): List<RemoteEventStage> =
        stageRows.values.filter { it.editionId in editionIds }

    override suspend fun upsertEventStages(rows: List<RemoteEventStageWrite>) {
        guard()
        rows.forEach { row ->
            stageRows[row.id] =
                RemoteEventStage(
                    id = row.id,
                    editionId = row.editionId,
                    name = row.name,
                    plannedAmountCents = row.plannedAmountCents,
                    dueAt = row.dueAt,
                    status = row.status,
                    sharedExpenseId = row.sharedExpenseId,
                    createdAt = NOW,
                    updatedAt = NOW,
                    deletedAt = row.deletedAt,
                )
        }
    }

    override suspend fun fetchEventLinks(editionIds: List<String>): List<RemoteEventLink> =
        linkRows.values.filter { it.editionId in editionIds }

    override suspend fun upsertEventLinks(rows: List<RemoteEventLinkWrite>) {
        guard()
        rows.forEach { row ->
            linkRows[row.expenseId] =
                RemoteEventLink(
                    expenseId = row.expenseId,
                    editionId = row.editionId,
                    stageId = row.stageId,
                    createdAt = NOW,
                    updatedAt = NOW,
                    deletedAt = row.deletedAt,
                )
        }
    }

    override suspend fun fetchEventContributions(editionIds: List<String>): List<RemoteEventContribution> =
        contributionRows.values.filter { it.editionId in editionIds }

    override suspend fun upsertEventContributions(rows: List<RemoteEventContributionWrite>) {
        guard()
        rows.forEach { row ->
            contributionRows[row.id] =
                RemoteEventContribution(
                    id = row.id,
                    editionId = row.editionId,
                    amountCents = row.amountCents,
                    photoPath = row.photoPath,
                    createdAt = NOW,
                    updatedAt = NOW,
                    deletedAt = row.deletedAt,
                )
        }
    }
}

private const val NOW = "2026-12-24T12:00:00Z"

private fun remoteSeries(id: String) =
    RemoteEventSeries(
        id = id,
        name = "Festa",
        scope = "FAMILIA",
        familyId = "fam",
        recurrence = "UNICA",
        createdAt = NOW,
        updatedAt = NOW,
    )

private fun remoteEdition(
    id: String,
    seriesId: String,
) = RemoteEventEdition(
    id = id,
    seriesId = seriesId,
    startsAt = NOW,
    endsAt = NOW,
    status = "PLANEJANDO",
    createdAt = NOW,
    updatedAt = NOW,
)

private fun remoteStage(
    id: String,
    editionId: String,
) = RemoteEventStage(
    id = id,
    editionId = editionId,
    name = "Carne",
    plannedAmountCents = 5000,
    dueAt = NOW,
    status = "PLANEJADA",
    createdAt = NOW,
    updatedAt = NOW,
)

private fun remoteLink(
    expenseId: String,
    editionId: String,
) = RemoteEventLink(
    expenseId = expenseId,
    editionId = editionId,
    createdAt = NOW,
    updatedAt = NOW,
)

private fun remoteContribution(
    id: String,
    editionId: String,
) = RemoteEventContribution(
    id = id,
    editionId = editionId,
    amountCents = 1000,
    createdAt = NOW,
    updatedAt = NOW,
)
