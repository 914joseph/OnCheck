package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.EventEditionEntity
import com.oncheck.app.data.local.EventSeriesEntity
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.FamilyEntity
import com.oncheck.app.data.local.FamilyMemberEntity
import com.oncheck.app.data.local.SharedExpenseEntity
import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventExpenseSnapshot
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventSeries
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.EventStageStatus
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.SplitMethod
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.SystemNotifier
import com.oncheck.app.domain.repository.SystemPostResult
import com.oncheck.app.testing.FakeEventExpensePhotoRepository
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
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class EventRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var events: EventRepositoryImpl
    private lateinit var notifications: NotificationRepositoryImpl
    private lateinit var notifier: RecordingNotifier

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        notifications = NotificationRepositoryImpl(database.notificationDao(), FakeSessionManager())
        notifier = RecordingNotifier()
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
                notifications,
                notifier,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `guest creates a personal series without an account`() =
        runBlocking {
            val series =
                events.createPersonalSeries(
                    name = "  Churrasco  ",
                    recurrence = EventRecurrence.UNICA,
                    startsAt = 10L,
                    endsAt = 20L,
                    now = 5L,
                )

            assertEquals("Churrasco", series.name)
            assertEquals(EventScope.PESSOAL, series.scope)
            assertNull(series.familyId)
            assertEquals(listOf(series.id), events.observePersonalSeries().first().map { it.id })
            val edition = events.observeEditions(series.id).first().single()
            assertEquals(EventEditionStatus.PLANEJANDO, edition.status)
            assertEquals(10L, edition.startsAt)
            val stored = database.eventSeriesDao().findById(series.id)
            assertEquals(SYNC_LOCAL, stored?.syncStatus?.name)
        }

    @Test
    fun `an active member creates a family series that stays off the personal list`() =
        runBlocking {
            seedFamily("fam", "owner")
            val series =
                events.createFamilySeries(
                    familyId = "fam",
                    actorUserId = "owner",
                    name = "Churrasco",
                    recurrence = EventRecurrence.UNICA,
                    startsAt = 10L,
                    endsAt = 20L,
                    now = 5L,
                )

            assertEquals(EventScope.FAMILIA, series.scope)
            assertEquals("fam", series.familyId)
            assertEquals(listOf(series.id), events.observeFamilySeries("fam").first().map { it.id })
            assertTrue(events.observePersonalSeries().first().isEmpty())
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
    fun `someone outside the family cannot create the family event`() =
        runBlocking {
            seedFamily("fam", "owner")
            assertMessage("Só um membro da família pode criar este evento.") {
                runBlocking {
                    events.createFamilySeries(
                        familyId = "fam",
                        actorUserId = "stranger",
                        name = "Churrasco",
                        recurrence = EventRecurrence.UNICA,
                        startsAt = 10L,
                        endsAt = 20L,
                    )
                }
            }
            assertTrue(events.observeFamilySeries("fam").first().isEmpty())
        }

    @Test
    fun `a member who left cannot create the family event`() =
        runBlocking {
            seedFamily("fam", "owner")
            seedMember("fam", "ex", role = FamilyRole.MEMBER, status = MemberStatus.LEFT)

            assertMessage(MEMBER_ONLY) {
                runBlocking { createFamilySeries("fam", "ex") }
            }
            assertTrue(events.observeFamilySeries("fam").first().isEmpty())
        }

    @Test
    fun `a blank name creates no family event`() =
        runBlocking {
            seedFamily("fam", "owner")

            assertMessage("Informe o nome do evento.") {
                runBlocking { events.createFamilySeries("fam", "owner", "   ", EventRecurrence.UNICA, 10L, 20L) }
            }
            assertTrue(events.observeFamilySeries("fam").first().isEmpty())
        }

    @Test
    fun `writing in a family event waits for publication while the personal one stays local`() =
        runBlocking {
            seedFamily("fam", "owner")
            val series = createFamilySeries("fam", "owner")
            val familyEdition =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            events.saveStage(
                EventStage(editionId = familyEdition, name = "Carne", plannedAmountCents = 5000, dueAt = 15L),
                now = 2L,
            )
            val stage = events.observeStages(familyEdition).first().single()
            assertEquals(
                "PENDING",
                database
                    .eventStageDao()
                    .findById(stage.id)
                    ?.syncStatus
                    ?.name,
            )
            events.saveContribution(EventContribution(editionId = familyEdition, amountCents = 1000), now = 3L)
            assertEquals(
                "PENDING",
                database
                    .eventContributionDao()
                    .findByEdition(familyEdition)
                    .single()
                    .syncStatus.name,
            )
            events.deleteStage(stage.id, now = 4L)
            assertEquals(
                "PENDING",
                database
                    .eventStageDao()
                    .findById(stage.id)
                    ?.syncStatus
                    ?.name,
            )
            val closed = events.closeEdition(familyEdition, now = 5L, actorUserId = "owner")
            assertEquals(EventEditionStatus.ENCERRADO, closed.status)
            assertEquals(
                "PENDING",
                database
                    .eventEditionDao()
                    .findById(familyEdition)
                    ?.syncStatus
                    ?.name,
            )

            val personal = createEdition()
            events.saveStage(
                EventStage(editionId = personal, name = "Passagem", plannedAmountCents = 2000, dueAt = 15L),
                now = 2L,
            )
            assertEquals(
                SYNC_LOCAL,
                database
                    .eventStageDao()
                    .findByEdition(personal)
                    .single()
                    .syncStatus.name,
            )
        }

    @Test
    fun `unlinking a note from the family event leaves a marker for the remote`() =
        runBlocking {
            seedFamily("fam", "owner")
            val editionId =
                createFamilySeries("fam", "owner").let {
                    events
                        .observeEditions(it.id)
                        .first()
                        .single()
                        .id
                }
            insertExpense("despesa-1", 1250)
            events.linkExpense("despesa-1", editionId, now = 3L, actorUserId = "owner")
            assertEquals(
                "PENDING",
                database
                    .eventLinkDao()
                    .findByExpenseId("despesa-1")
                    ?.syncStatus
                    ?.name,
            )

            events.unlinkExpense("despesa-1")

            val row = database.eventLinkDao().findByExpenseId("despesa-1")
            assertNotNull(row)
            assertNotNull(row?.deletedAt)
            assertEquals("PENDING", row?.syncStatus?.name)
            assertTrue(events.observeLinks(editionId).first().isEmpty())
            assertNull(events.observeLinkByExpenseId("despesa-1").first())
            assertEquals(0L, events.getTotals(editionId).spentCents)

            events.linkExpense("despesa-1", editionId, now = 5L, actorUserId = "owner")

            assertNull(database.eventLinkDao().findByExpenseId("despesa-1")?.deletedAt)
            assertEquals(1250L, events.getTotals(editionId).spentCents)
        }

    @Test
    fun `unlinking a note from a personal event removes the row`() =
        runBlocking {
            val editionId = createEdition()
            insertExpense("despesa-1", 1250)
            events.linkExpense("despesa-1", editionId, now = 3L)

            events.unlinkExpense("despesa-1")

            assertNull(database.eventLinkDao().findByExpenseId("despesa-1"))
        }

    @Test
    fun `only an owner or an admin closes the family edition`() =
        runBlocking {
            seedFamily("fam", "owner")
            seedMember("fam", "member", role = FamilyRole.MEMBER)
            seedMember("fam", "admin", role = FamilyRole.ADMIN)
            val series = createFamilySeries("fam", "owner")
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            assertEquals(FamilyRole.OWNER, events.familyRole("fam", "owner"))
            assertEquals(FamilyRole.MEMBER, events.familyRole("fam", "member"))
            assertNull(events.familyRole("fam", "stranger"))

            assertMessage(
                OWNER_OR_ADMIN,
            ) { runBlocking { events.closeEdition(editionId, now = 5L, actorUserId = "member") } }
            assertMessage(
                OWNER_OR_ADMIN,
            ) { runBlocking { events.closeEdition(editionId, now = 5L, actorUserId = "stranger") } }
            assertMessage(
                OWNER_OR_ADMIN,
            ) { runBlocking { events.closeEdition(editionId, now = 5L, actorUserId = null) } }
            assertEquals(EventEditionStatus.PLANEJANDO, events.observeEdition(editionId).first()?.status)

            val closed = events.closeEdition(editionId, now = 6L, actorUserId = "admin")
            assertEquals(EventEditionStatus.ENCERRADO, closed.status)
        }

    @Test
    fun `only an owner or an admin cancels the family edition`() =
        runBlocking {
            seedFamily("fam", "owner")
            seedMember("fam", "member", role = FamilyRole.MEMBER)
            val series = createFamilySeries("fam", "owner")
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id

            assertMessage(
                OWNER_OR_ADMIN,
            ) { runBlocking { events.cancelEdition(editionId, now = 5L, actorUserId = "member") } }
            assertEquals(EventEditionStatus.PLANEJANDO, events.observeEdition(editionId).first()?.status)

            val cancelled = events.cancelEdition(editionId, now = 6L, actorUserId = "owner")
            assertEquals(EventEditionStatus.CANCELADO, cancelled.status)
            assertEquals(
                "PENDING",
                database
                    .eventEditionDao()
                    .findById(editionId)
                    ?.syncStatus
                    ?.name,
            )
        }

    @Test
    fun `a family stage points to a shared expense and the spent follows its current value`() =
        runBlocking {
            seedFamily("fam", "owner")
            insertSharedExpense("aluguel", "fam", 150000)
            val series = createFamilySeries("fam", "owner")
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            events.saveStage(
                EventStage(
                    id = "etapa-1",
                    editionId = editionId,
                    name = "Casa",
                    plannedAmountCents = 120000,
                    dueAt = 15L,
                ),
                now = 2L,
            )

            val pointed = events.attachSharedExpense("etapa-1", "aluguel", now = 3L)

            assertEquals("aluguel", pointed.sharedExpenseId)
            assertEquals(120000L, pointed.plannedAmountCents)
            assertEquals(150000L, events.getTotals(editionId).spentCents)
            assertEquals(
                "PENDING",
                database
                    .eventStageDao()
                    .findById("etapa-1")
                    ?.syncStatus
                    ?.name,
            )

            database.sharedExpenseDao().update(sharedExpense("aluguel", "fam", 160000))

            assertEquals(160000L, events.getTotals(editionId).spentCents)
        }

    @Test
    fun `the same shared expense pointed by two stages is counted once`() =
        runBlocking {
            seedFamily("fam", "owner")
            insertSharedExpense("aluguel", "fam", 150000)
            val series = createFamilySeries("fam", "owner")
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            events.saveStage(
                EventStage(id = "etapa-1", editionId = editionId, name = "Casa", plannedAmountCents = 1L, dueAt = 15L),
            )
            events.saveStage(
                EventStage(
                    id = "etapa-2",
                    editionId = editionId,
                    name = "Moradia",
                    plannedAmountCents = 1L,
                    dueAt = 15L,
                ),
            )
            events.attachSharedExpense("etapa-1", "aluguel")
            events.attachSharedExpense("etapa-2", "aluguel")
            insertExpense("nota-1", 2000)
            events.linkExpense("nota-1", editionId, now = 4L, actorUserId = "owner")

            assertEquals(152000L, events.getTotals(editionId).spentCents)
        }

    @Test
    fun `a stage of a personal event cannot point to a family expense`() =
        runBlocking {
            seedFamily("fam-x", "x-owner")
            insertSharedExpense("aluguel", "fam-x", 150000)
            val editionId = createEdition()

            assertMessage("Etapa pessoal não aponta para despesa da família.") {
                runBlocking {
                    events.saveStage(
                        EventStage(
                            editionId = editionId,
                            name = "Casa",
                            plannedAmountCents = 1L,
                            dueAt = 15L,
                            sharedExpenseId = "aluguel",
                        ),
                    )
                }
            }
        }

    @Test
    fun `a family stage cannot point to an expense of another family`() =
        runBlocking {
            seedFamily("fam", "owner")
            seedFamily("fam-g", "g-owner")
            insertSharedExpense("aluguel", "fam-g", 150000)
            val series = createFamilySeries("fam", "owner")
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            events.saveStage(
                EventStage(id = "etapa-1", editionId = editionId, name = "Casa", plannedAmountCents = 1L, dueAt = 15L),
            )

            assertMessage("A despesa não pertence a esta família.") {
                runBlocking { events.attachSharedExpense("etapa-1", "aluguel") }
            }
            assertNull(database.eventStageDao().findById("etapa-1")?.sharedExpenseId)
        }

    @Test
    fun `crud of stage limit link and contribution goes through the repository`() =
        runBlocking {
            val editionId = createEdition()
            insertExpense("despesa-1", 1250)

            val stage =
                EventStage(
                    editionId = editionId,
                    name = "Carne",
                    plannedAmountCents = 3000,
                    dueAt = 12L,
                )
            events.saveStage(stage, now = 6L)
            events.updateStage(stage.copy(plannedAmountCents = 3500), now = 7L)
            assertEquals(
                3500L,
                events
                    .observeStages(editionId)
                    .first()
                    .single()
                    .plannedAmountCents,
            )

            val teto = events.saveLimit(editionId, EventLimitKind.TETO, 4000, now = 8L)
            val meta = events.saveLimit(editionId, EventLimitKind.META, 1000, now = 8L)
            events.saveLimit(editionId, EventLimitKind.TETO, 500, categoryId = "ALIMENTACAO", now = 8L)
            assertEquals(3, events.observeLimits(editionId).first().size)
            events.updateLimit(teto.copy(amountCents = 4500), now = 9L)
            assertEquals(
                4500L,
                events
                    .observeLimits(editionId)
                    .first()
                    .first { it.id == teto.id }
                    .amountCents,
            )

            events.linkExpense("despesa-1", editionId, stage.id, now = 10L)
            assertEquals(
                editionId,
                events
                    .observeLinks(editionId)
                    .first()
                    .single()
                    .editionId,
            )
            assertEquals(editionId, events.observeLinkByExpenseId("despesa-1").first()?.editionId)
            assertEquals(stage.id, events.observeLinkByExpenseId("despesa-1").first()?.stageId)

            val contribution = EventContribution(editionId = editionId, amountCents = 700)
            events.saveContribution(contribution, now = 11L)
            events.updateContribution(contribution.copy(amountCents = 900), now = 12L)
            assertEquals(
                900L,
                events
                    .observeContributions(editionId)
                    .first()
                    .single()
                    .amountCents,
            )

            events.deleteContribution(contribution.id, now = 13L)
            events.deleteLimit(meta.id, now = 13L)
            events.deleteStage(stage.id, now = 13L)
            assertTrue(events.observeStages(editionId).first().isEmpty())
            assertEquals(
                null,
                events
                    .observeLinks(editionId)
                    .first()
                    .single()
                    .stageId,
            )
            assertNotNull(database.expenseDao().findById("despesa-1"))
            events.unlinkExpense("despesa-1")
            assertTrue(events.observeContributions(editionId).first().isEmpty())
            assertEquals(2, events.observeLimits(editionId).first().size)
            assertTrue(events.observeLinks(editionId).first().isEmpty())
            assertNull(events.observeLinkByExpenseId("despesa-1").first())
            assertNotNull(database.expenseDao().findById("despesa-1"))
        }

    @Test
    fun `a closed edition refuses a new stage`() =
        runBlocking {
            val editionId = createEdition()
            events.closeEdition(editionId, now = 2L)
            assertMessage("Este evento não aceita nota nova.") {
                runBlocking {
                    events.saveStage(
                        EventStage(
                            editionId = editionId,
                            name = "Buffet",
                            plannedAmountCents = 5000,
                            dueAt = 3L,
                        ),
                        now = 3L,
                    )
                }
            }
        }

    @Test
    fun `deleting the edition removes links and stages and keeps the expense`() =
        runBlocking {
            val series =
                events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L, now = 1L)
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            insertExpense("despesa-1", 1250)
            val stage =
                EventStage(
                    editionId = editionId,
                    name = "Hotel",
                    plannedAmountCents = 1000,
                    dueAt = 1L,
                )
            events.saveStage(stage, now = 2L)
            events.linkExpense("despesa-1", editionId, stage.id, now = 3L)

            events.deleteEdition(editionId, now = 4L)

            assertTrue(events.observeEditions(series.id).first().isEmpty())
            assertTrue(events.observeStages(editionId).first().isEmpty())
            assertTrue(events.observeLinks(editionId).first().isEmpty())
            assertNull(database.eventLinkDao().findByExpenseId("despesa-1"))
            assertEquals("Padaria", database.expenseDao().findById("despesa-1")?.merchantName)
            assertNull(database.expenseDao().findById("despesa-1")?.deletedAt)
        }

    @Test
    fun `the same expense cannot join a second edition`() =
        runBlocking {
            val first = createEdition()
            val secondSeries =
                events.createPersonalSeries("Outro", EventRecurrence.UNICA, 1L, 2L, now = 1L)
            val second =
                events
                    .observeEditions(secondSeries.id)
                    .first()
                    .single()
                    .id
            insertExpense("despesa-1", 1250)
            events.linkExpense("despesa-1", first, now = 2L)

            assertMessage("Esta despesa já está em outro evento.") {
                runBlocking { events.linkExpense("despesa-1", second, now = 3L) }
            }
            assertEquals(first, database.eventLinkDao().findByExpenseId("despesa-1")?.editionId)
        }

    @Test
    fun `partial note is refused and ceiling overflow still saves`() =
        runBlocking {
            val editionId = createEdition()
            insertExpense("despesa-1", 2000)
            events.saveLimit(editionId, EventLimitKind.TETO, 1000, now = 2L)

            assertMessage("A nota entra inteira no evento.") {
                runBlocking { events.linkExpense("despesa-1", editionId, amountCents = 500, now = 3L) }
            }

            events.linkExpense("despesa-1", editionId, now = 3L)
            assertEquals(2000L, events.getTotals(editionId).spentCents)
        }

    @Test
    fun `closing freezes totals and cancelled edition refuses a new expense`() =
        runBlocking {
            val editionId = createEdition()
            insertExpense("despesa-1", 700)
            events.saveStage(
                EventStage(
                    editionId = editionId,
                    name = "Bolo",
                    plannedAmountCents = 400,
                    dueAt = 1L,
                    status = EventStageStatus.PLANEJADA,
                ),
                now = 2L,
            )
            events.saveContribution(EventContribution(editionId = editionId, amountCents = 250), now = 2L)
            events.linkExpense("despesa-1", editionId, now = 3L)

            val closed = events.closeEdition(editionId, now = 4L)
            assertEquals(EventEditionStatus.ENCERRADO, closed.status)
            assertEquals(400L, closed.frozenPlannedCents)
            assertEquals(250L, closed.frozenRaisedCents)
            assertEquals(700L, closed.frozenSpentCents)
            assertEquals(400L, events.getTotals(editionId).plannedCents)
            assertEquals(
                1100L,
                EventRules.editionSum(
                    events.observeStages(editionId).first(),
                    events.observeLinks(editionId).first(),
                    events.getLinkedExpenses(editionId),
                ),
            )

            insertExpense("despesa-2", 100)
            assertMessage("Este evento não aceita nota nova.") {
                runBlocking { events.linkExpense("despesa-2", editionId, now = 5L) }
            }

            val other = createEdition(name = "Cancelado")
            events.cancelEdition(other, now = 6L)
            assertEquals(
                EventEditionStatus.CANCELADO,
                events.observeEdition(other).first()?.status,
            )
            assertMessage("Este evento não aceita nota nova.") {
                runBlocking { events.linkExpense("despesa-2", other, now = 7L) }
            }
            assertEquals(0, events.observeLinks(other).first().size)
        }

    @Test
    fun `next monthly edition copies stages without receipts`() =
        runBlocking {
            val startsAt = localMillis(2026, 1, 1, 0, 0)
            val endsAt = localMillis(2026, 1, 31, 23, 0)
            val dueAt = localMillis(2026, 1, 10, 12, 0)
            val series =
                events.createPersonalSeries("Aluguel", EventRecurrence.MENSAL, startsAt, endsAt, now = 1L)
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            insertExpense("despesa-1", 900)
            events.saveStage(
                EventStage(
                    editionId = editionId,
                    name = "Aluguel",
                    plannedAmountCents = 900,
                    dueAt = dueAt,
                ),
                now = 2L,
            )
            events.linkExpense("despesa-1", editionId, now = 3L)
            events.saveLimit(editionId, EventLimitKind.TETO, 1000, now = 3L)
            events.saveContribution(EventContribution(editionId = editionId, amountCents = 100), now = 3L)
            val closed = events.closeEdition(editionId, now = 4L)
            assertEquals(900L, closed.frozenPlannedCents)
            assertEquals(100L, closed.frozenRaisedCents)
            assertEquals(900L, closed.frozenSpentCents)

            val next = events.openNextEdition(series.id, now = 5L)
            val copied = events.observeStages(next.id).first().single()
            assertEquals("Aluguel", copied.name)
            assertEquals(900L, copied.plannedAmountCents)
            assertEquals(EventRules.shiftInstant(dueAt, EventRecurrence.MENSAL), copied.dueAt)
            assertEquals(EventStageStatus.PLANEJADA, copied.status)
            assertEquals(EventRules.shiftInstant(startsAt, EventRecurrence.MENSAL), next.startsAt)
            assertEquals(EventRules.shiftInstant(endsAt, EventRecurrence.MENSAL), next.endsAt)
            assertEquals(EventEditionStatus.PLANEJANDO, next.status)
            assertTrue(events.observeLinks(next.id).first().isEmpty())
            assertTrue(events.observeLimits(next.id).first().isEmpty())
            assertTrue(events.observeContributions(next.id).first().isEmpty())
            assertEquals(900L, events.getTotals(next.id).plannedCents)
            assertEquals(0L, events.getTotals(next.id).raisedCents)
            assertEquals(0L, events.getTotals(next.id).spentCents)
            assertEquals(
                "despesa-1",
                events
                    .observeLinks(editionId)
                    .first()
                    .single()
                    .expenseId,
            )
            assertEquals(900L, events.getTotals(editionId).spentCents)
            assertEquals(100L, events.getTotals(editionId).raisedCents)
            assertEquals(1, events.observeLimits(editionId).first().size)
            assertEquals(1, events.observeContributions(editionId).first().size)

            assertMessage("Encerre a edição atual antes de abrir a próxima.") {
                runBlocking { events.openNextEdition(series.id, now = 6L) }
            }
            assertEquals(2, events.observeEditions(series.id).first().size)
        }

    @Test
    fun `unique series does not open a next edition`() =
        runBlocking {
            val editionId = createEdition(name = "Viagem")
            events.closeEdition(editionId, now = 2L)
            val seriesId =
                events
                    .observeEdition(editionId)
                    .first()
                    ?.seriesId
            requireNotNull(seriesId)
            assertMessage("Série única não gera outra edição.") {
                runBlocking { events.openNextEdition(seriesId, now = 3L) }
            }
            assertEquals(1, events.observeEditions(seriesId).first().size)
        }

    @Test
    fun `invalid writes explain the problem in portuguese`() =
        runBlocking {
            assertMessage("Informe o nome do evento.") {
                runBlocking {
                    events.createPersonalSeries("  ", EventRecurrence.UNICA, 1L, 2L)
                }
            }
            assertMessage("O fim do evento não pode ser antes do começo.") {
                runBlocking {
                    events.createPersonalSeries("Festa", EventRecurrence.UNICA, 5L, 1L)
                }
            }
            val editionId = createEdition()
            events.saveLimit(editionId, EventLimitKind.TETO, 100, now = 2L)
            assertMessage("Já existe um limite deste tipo neste evento.") {
                runBlocking { events.saveLimit(editionId, EventLimitKind.TETO, 200, now = 3L) }
            }
            val categoryTeto =
                events.saveLimit(editionId, EventLimitKind.TETO, 3000, categoryId = "ALIMENTACAO", now = 3L)
            events.deleteLimit(categoryTeto.id, now = 4L)
            val restored =
                events.saveLimit(editionId, EventLimitKind.TETO, 3500, categoryId = "ALIMENTACAO", now = 5L)
            assertEquals(categoryTeto.id, restored.id)
            assertEquals(3500L, restored.amountCents)
            assertEquals(
                1,
                events.observeLimits(editionId).first().count { it.categoryId == "ALIMENTACAO" },
            )
            assertMessage("Despesa não encontrada.") {
                runBlocking { events.linkExpense("sumida", editionId, now = 3L) }
            }
            assertMessage("O valor não pode ser negativo.") {
                runBlocking {
                    events.saveContribution(
                        EventContribution(editionId = editionId, amountCents = -1),
                        now = 3L,
                    )
                }
            }
        }

    @Test
    fun `updating and deleting the series keeps expenses`() =
        runBlocking {
            val series =
                events.createPersonalSeries("Festa", EventRecurrence.UNICA, 1L, 2L, now = 1L)
            events.updateSeries(series.copy(name = "Formatura"), now = 2L)
            assertEquals("Formatura", events.observeSeries(series.id).first()?.name)

            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            insertExpense("despesa-1", 300)
            events.linkExpense("despesa-1", editionId, now = 3L)
            events.deleteSeries(series.id, now = 4L)

            assertTrue(events.observePersonalSeries().first().isEmpty())
            assertNull(database.eventLinkDao().findByExpenseId("despesa-1"))
            assertNotNull(database.expenseDao().findById("despesa-1"))
        }

    @Test
    fun `leaving the family unlinks the expense and keeps it`() =
        runBlocking {
            database.familyDao().insert(
                FamilyEntity(
                    id = "familia-1",
                    name = "Casa",
                    photoPath = null,
                    creatorId = "user-1",
                ),
            )
            database.eventSeriesDao().insert(
                EventSeriesEntity(
                    id = "serie-familia",
                    name = "Churrasco",
                    scope = EventScope.FAMILIA,
                    familyId = "familia-1",
                    recurrence = EventRecurrence.UNICA,
                ),
            )
            database.eventEditionDao().insert(
                EventEditionEntity(
                    id = "edicao-familia",
                    seriesId = "serie-familia",
                    startsAt = 1L,
                    endsAt = 2L,
                    status = EventEditionStatus.PLANEJANDO,
                ),
            )
            insertExpense("despesa-1", 1250)
            events.linkExpense("despesa-1", "edicao-familia", now = 3L, actorUserId = "owner")

            events.unlinkFamily("familia-1")

            assertNull(database.eventLinkDao().findByExpenseId("despesa-1"))
            assertNotNull(database.expenseDao().findById("despesa-1"))
            assertEquals("Padaria", database.expenseDao().findById("despesa-1")?.merchantName)
        }

    @Test
    fun `ceiling overflow writes one center notice and a second note does not repeat it`() =
        runBlocking {
            val editionId = createEdition("Teto")
            val teto = events.saveLimit(editionId, EventLimitKind.TETO, 1000, now = 2L)
            insertExpense("nota-1", 1250)
            events.linkExpense("nota-1", editionId, now = 3L)

            val first = notifications.observeNotifications().first()
            assertEquals(1, first.size)
            assertEquals("event-ceiling:${teto.id}", first.single().eventKey)
            assertEquals("Teto ultrapassado", first.single().title)
            assertEquals(1, notifier.posts.size)

            insertExpense("nota-2", 500)
            events.linkExpense("nota-2", editionId, now = 4L)

            assertEquals(1, notifications.observeNotifications().first().size)
            assertEquals(1, notifier.posts.size)
        }

    @Test
    fun `including a note in the family event publishes its photo and in a personal event publishes nothing`() =
        runBlocking {
            val photos = FakeEventExpensePhotoRepository()
            val familyEvents = eventsWith(photos)
            seedFamily("fam", "owner")
            val familyEdition = editionIdOf(createFamilySeries("fam", "owner"))
            val personalEdition = createEdition()
            insertExpense("na-familia", 1250)
            insertExpense("no-pessoal", 700)

            familyEvents.linkExpense("na-familia", familyEdition, now = 3L, actorUserId = "owner")
            familyEvents.linkExpense("no-pessoal", personalEdition, now = 3L)

            assertEquals(listOf("na-familia"), photos.published.map { it.id })
            assertEquals("Padaria", photos.published.single().merchantName)
        }

    @Test
    fun `a visitor cannot include a note in the family event`() =
        runBlocking {
            seedFamily("fam", "owner")
            val familyEdition = editionIdOf(createFamilySeries("fam", "owner"))
            insertExpense("nota-1", 1250)

            assertMessage("Entre na sua conta para incluir neste evento.") {
                runBlocking { events.linkExpense("nota-1", familyEdition, now = 3L) }
            }
            assertNull(database.eventLinkDao().findByExpenseId("nota-1"))
        }

    @Test
    fun `leaving unlinks only the notes of that member and keeps the others`() =
        runBlocking {
            val photos = FakeEventExpensePhotoRepository()
            val familyEvents = eventsWith(photos)
            seedFamily("fam", "owner")
            seedMember("fam", "other", role = FamilyRole.MEMBER)
            val familyEdition = editionIdOf(createFamilySeries("fam", "owner"))
            insertExpense("minha", 1250, ownerId = "owner")
            insertExpense("dele", 700, ownerId = "other")
            familyEvents.linkExpense("minha", familyEdition, now = 3L, actorUserId = "owner")
            familyEvents.linkExpense("dele", familyEdition, now = 4L, actorUserId = "other")

            familyEvents.unlinkMember("fam", "owner")

            assertNull(events.observeLinkByExpenseId("minha").first())
            assertNotNull(events.observeLinkByExpenseId("dele").first())
            assertEquals(listOf("minha"), photos.retracted)
            // A despesa de quem saiu continua no aparelho, e o evento segue para quem ficou.
            assertNull(database.expenseDao().findById("minha")?.deletedAt)
            assertEquals(700L, familyEvents.getTotals(familyEdition).spentCents)
        }

    @Test
    fun `a note without a registered owner counts as this device's when someone leaves`() =
        runBlocking {
            seedFamily("fam", "owner")
            val familyEdition = editionIdOf(createFamilySeries("fam", "owner"))
            insertExpense("sem-dono", 1250)
            events.linkExpense("sem-dono", familyEdition, now = 3L, actorUserId = "owner")

            events.unlinkMember("fam", "owner")

            assertNull(events.observeLinkByExpenseId("sem-dono").first())
        }

    @Test
    fun `the spent of the family edition counts the notes of the other members`() =
        runBlocking {
            val photos = FakeEventExpensePhotoRepository()
            val familyEvents = eventsWith(photos)
            seedFamily("fam", "owner")
            val familyEdition = editionIdOf(createFamilySeries("fam", "owner"))
            insertExpense("minha", 1250)
            familyEvents.linkExpense("minha", familyEdition, now = 3L, actorUserId = "owner")
            photos.seedForeign(
                familyEdition,
                EventExpenseSnapshot("dele", familyEdition, "Mercado", 700, date = 1L),
                EventExpenseSnapshot("dela", familyEdition, "Feira", 300, date = 1L),
            )

            assertEquals(2250L, familyEvents.getTotals(familyEdition).spentCents)
        }

    @Test
    fun `open events are the personal ones and the family ones of the user's families`() =
        runBlocking {
            seedFamily("fam", "owner")
            val personal = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L, now = 1L)
            val family = createFamilySeries("fam", "owner")
            val closed = events.createPersonalSeries("Formatura", EventRecurrence.UNICA, 1L, 2L, now = 1L)
            events.closeEdition(editionIdOf(closed), now = 2L)

            assertEquals(
                setOf(personal.id, family.id),
                events
                    .observeOpenEvents("owner")
                    .first()
                    .map { it.seriesId }
                    .toSet(),
            )
            assertEquals(listOf(personal.id), events.observeOpenEvents(null).first().map { it.seriesId })
            // Quem não é membro, ou já saiu, não vê o evento da família.
            assertEquals(listOf(personal.id), events.observeOpenEvents("other").first().map { it.seriesId })
        }

    private fun eventsWith(photos: FakeEventExpensePhotoRepository) =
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
            notifications,
            notifier,
            photos = photos,
        )

    private suspend fun editionIdOf(series: EventSeries): String =
        events
            .observeEditions(series.id)
            .first()
            .single()
            .id

    private suspend fun createEdition(name: String = "Viagem"): String {
        val series = events.createPersonalSeries(name, EventRecurrence.UNICA, 1L, 2L, now = 1L)
        return events
            .observeEditions(series.id)
            .first()
            .single()
            .id
    }

    private suspend fun insertExpense(
        id: String,
        amountCents: Long,
        ownerId: String? = null,
    ) {
        database.expenseDao().insert(
            ExpenseEntity(
                id = id,
                merchantName = "Padaria",
                amountCents = amountCents,
                date = 1L,
                categoryId = "ALIMENTACAO",
                notes = null,
                ownerId = ownerId,
            ),
        )
    }

    private suspend fun insertSharedExpense(
        id: String,
        familyId: String,
        amountCents: Long,
    ) {
        database.sharedExpenseDao().insert(sharedExpense(id, familyId, amountCents))
    }

    private fun sharedExpense(
        id: String,
        familyId: String,
        amountCents: Long,
    ) = SharedExpenseEntity(
        id = id,
        familyId = familyId,
        title = "Aluguel",
        amountCents = amountCents,
        recurrence = Recurrence.ONCE,
        dueDay = null,
        registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
        recordingPermission = RecordingPermission.ALL_MEMBERS,
        splitMethod = SplitMethod.EQUAL,
        createdBy = "owner",
    )

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        LocalDateTime
            .of(year, month, day, hour, minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private suspend fun seedFamily(
        familyId: String,
        userId: String,
    ) {
        database.familyDao().insert(
            FamilyEntity(
                id = familyId,
                name = "Casa",
                photoPath = null,
                creatorId = userId,
            ),
        )
        seedMember(familyId, userId)
    }

    private suspend fun seedMember(
        familyId: String,
        userId: String,
        role: FamilyRole = FamilyRole.OWNER,
        status: MemberStatus = MemberStatus.ACTIVE,
    ) {
        database.familyMemberDao().insert(
            FamilyMemberEntity(
                id = "member-$userId",
                familyId = familyId,
                userId = userId,
                role = role,
                status = status,
            ),
        )
    }

    private suspend fun createFamilySeries(
        familyId: String,
        userId: String,
    ): EventSeries = events.createFamilySeries(familyId, userId, "Churrasco", EventRecurrence.UNICA, 10L, 20L, now = 1L)

    private fun assertMessage(
        message: String,
        block: () -> Unit,
    ) {
        val error = assertThrows(IllegalArgumentException::class.java, block)
        assertEquals(message, error.message)
    }

    private companion object {
        const val SYNC_LOCAL = "LOCAL"
        const val MEMBER_ONLY = "Só um membro da família pode criar este evento."
        const val OWNER_OR_ADMIN = "Só o dono ou um admin pode encerrar este evento."
    }
}

private class RecordingNotifier : SystemNotifier {
    val posts = mutableListOf<String>()

    override suspend fun post(
        type: NotificationType,
        notificationId: Int,
        title: String,
        body: String,
        sharedExpenseId: String?,
    ): SystemPostResult {
        posts += title
        return SystemPostResult.Posted(SystemNotificationChannel.DEADLINES)
    }

    override fun cancel(channel: SystemNotificationChannel) = Unit
}
