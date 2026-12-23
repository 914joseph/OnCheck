package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.NotificationReference
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: NotificationRepositoryImpl
    private val session = FakeSessionManager()

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        repository = NotificationRepositoryImpl(database.notificationDao(), session)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `list, mark read, remove, restore and clear all work through the repository`() =
        runBlocking {
            repository.restore(notification(id = "a", createdAt = 100))
            repository.restore(notification(id = "b", createdAt = 200))
            assertEquals(listOf("b", "a"), repository.observeNotifications().first().map { it.id })
            assertEquals(2, repository.observeUnreadCount().first())

            repository.markAsRead("b", at = 500)

            val marked = repository.observeNotifications().first().first { it.id == "b" }
            assertEquals(500L, marked.readAt)
            assertTrue(marked.isRead)
            assertEquals(1, repository.observeUnreadCount().first())

            repository.remove("b")
            assertEquals(listOf("a"), repository.observeNotifications().first().map { it.id })

            repository.restore(marked)
            val restored = repository.observeNotifications().first().first { it.id == "b" }
            assertEquals(500L, restored.readAt)

            repository.clearAll()
            assertTrue(repository.observeNotifications().first().isEmpty())
            assertEquals(0, repository.observeUnreadCount().first())
        }

    @Test
    fun `markAllAsRead marks every unread notification without rewriting earlier reads`() =
        runBlocking {
            repository.restore(notification(id = "a", createdAt = 100))
            repository.restore(notification(id = "b", createdAt = 200))
            repository.markAsRead("a", at = 50)

            repository.markAllAsRead(at = 900)

            val byId = repository.observeNotifications().first().associateBy { it.id }
            assertEquals(50L, byId.getValue("a").readAt)
            assertEquals(900L, byId.getValue("b").readAt)
            assertEquals(0, repository.observeUnreadCount().first())
        }

    @Test
    fun `sync failure is grouped by event and a later failure gets a new id`() =
        runBlocking {
            repository.notifySyncFailure(RemoteError.NETWORK)
            repository.notifySyncFailure(RemoteError.NETWORK)

            val failures = repository.observeNotifications().first()
            assertEquals(1, failures.size)
            val first = failures.single()
            assertEquals(NotificationType.SYNC_FAILURE, first.type)
            assertEquals(NotificationReferenceType.SYNC, first.reference.type)
            assertNull(first.reference.id)
            assertFalse(first.isRead)
            assertEquals(RemoteError.NETWORK.message, first.body)

            repository.resolveSyncFailure()
            assertTrue(repository.observeNotifications().first().isEmpty())

            repository.notifySyncFailure(RemoteError.SERVER_UNAVAILABLE)

            val next = repository.observeNotifications().first().single()
            assertNotEquals(first.id, next.id)
            assertEquals(RemoteError.SERVER_UNAVAILABLE.message, next.body)
        }

    @Test
    fun `a fictitious deadline is inserted once per event and different due dates are distinct`() =
        runBlocking {
            val dueAt = 1_800_000_000_000L
            repository.notifyDeadline(
                expenseId = "expense-fake-1",
                dueAt = dueAt,
                title = "Prazo da família",
                body = "Fulano registrou R$ 12,00; sua parte é R$ 6,00.",
            )
            repository.notifyDeadline(
                expenseId = "expense-fake-1",
                dueAt = dueAt,
                title = "Prazo da família",
                body = "Fulano registrou R$ 12,00; sua parte é R$ 6,00.",
            )

            val firstList = repository.observeNotifications().first()
            assertEquals(1, firstList.size)
            val deadline = firstList.single()
            assertEquals(NotificationType.DEADLINE, deadline.type)
            assertEquals(NotificationReference(NotificationReferenceType.EXPENSE, "expense-fake-1"), deadline.reference)
            assertEquals("Prazo da família", deadline.title)
            assertEquals("Fulano registrou R$ 12,00; sua parte é R$ 6,00.", deadline.body)
            assertFalse(deadline.isRead)

            repository.notifyDeadline(
                expenseId = "expense-fake-1",
                dueAt = dueAt + 86_400_000L,
                title = "Prazo da família",
                body = "O prazo mudou.",
            )

            val secondList = repository.observeNotifications().first()
            assertEquals(2, secondList.size)
            val ids = secondList.map { it.id }.toSet()
            assertEquals(2, ids.size)
            assertEquals(
                setOf("deadline:expense-fake-1:$dueAt", "deadline:expense-fake-1:${dueAt + 86_400_000L}"),
                secondList.map { it.eventKey }.toSet(),
            )
        }

    @Test
    fun `restore rejects a notification without a typed reference`() =
        runBlocking {
            val invalid =
                notification(id = "bad", createdAt = 100).copy(
                    reference = NotificationReference(NotificationReferenceType.EXPENSE, null),
                )

            val error = runCatching { repository.restore(invalid) }.exceptionOrNull()

            assertTrue(error is IllegalArgumentException)
            assertEquals("Informe a referência da notificação.", error?.message)
            assertTrue(repository.observeNotifications().first().isEmpty())
        }

    @Test
    fun `a join notice is shown only to the family creator`() =
        runBlocking {
            repository.notifyMemberJoined(
                audienceUserId = "creator",
                familyId = "family-1",
                familyName = "Casa",
                memberName = "Bia",
                inviteId = "invite-1",
            )

            assertTrue(repository.observeNotifications().first().isEmpty())
            session.show(authenticatedSession("creator"))
            val notice = repository.observeNotifications().first().single()
            assertEquals("Bia entrou na família Casa.", notice.body)
            assertEquals(NotificationType.INVITE, notice.type)
            session.show(authenticatedSession("bia"))
            assertTrue(repository.observeNotifications().first().isEmpty())
        }

    @Test
    fun `a share notice is shown only to the other member`() =
        runBlocking {
            repository.notifyShareDue(
                audienceUserId = "bia",
                sharedExpenseId = "shared-1",
                expenseTitle = "Mercado",
                payerName = "Ana",
                shareCents = 3_450,
                dueAt = 1_798_000_000_000L,
                paymentId = "pay-1",
            )

            session.show(authenticatedSession("ana"))
            assertTrue(repository.observeNotifications().first().isEmpty())
            session.show(authenticatedSession("bia"))
            val notice = repository.observeNotifications().first().single()
            assertEquals(NotificationReferenceType.SHARED_EXPENSE, notice.reference.type)
            assertEquals("shared-1", notice.reference.id)
            assertTrue(notice.body.startsWith("Ana registrou Mercado, sua parte é R$ 34,50."))
        }

    @Test
    fun `reminder and overdue keys stay distinct and do not duplicate`() =
        runBlocking {
            repository.notifyShareReminder(
                audienceUserId = "bia",
                sharedExpenseId = "shared-1",
                expenseTitle = "Internet",
                shareCents = 1_500,
                dueAt = 1_798_000_000_000L,
                cycleId = "cycle-1",
            )
            repository.notifyShareReminder(
                audienceUserId = "bia",
                sharedExpenseId = "shared-1",
                expenseTitle = "Internet",
                shareCents = 1_500,
                dueAt = 1_798_000_000_000L,
                cycleId = "cycle-1",
            )
            repository.notifyShareOverdue(
                audienceUserId = "bia",
                sharedExpenseId = "shared-1",
                expenseTitle = "Internet",
                shareCents = 1_500,
                dueAt = 1_798_000_000_000L,
                cycleId = "cycle-1",
            )

            session.show(authenticatedSession("bia"))
            val notices = repository.observeNotifications().first()
            assertEquals(2, notices.size)
            assertEquals(
                setOf(
                    "share-reminder:cycle-1:bia:1798000000000",
                    "share-overdue:cycle-1:bia:1798000000000",
                ),
                notices.map { it.eventKey }.toSet(),
            )
        }

    @Test
    fun `event stage and ceiling notices are visible to a guest and do not duplicate`() =
        runBlocking {
            assertTrue(
                repository.notifyEventStageReminder(
                    seriesId = "series-1",
                    stageId = "stage-1",
                    stageName = "Buffet",
                    seriesName = "Churrasco",
                    dueAt = 1_798_000_000_000L,
                    leadDays = 1,
                ),
            )
            assertFalse(
                repository.notifyEventStageReminder(
                    seriesId = "series-1",
                    stageId = "stage-1",
                    stageName = "Buffet",
                    seriesName = "Churrasco",
                    dueAt = 1_798_000_000_000L,
                    leadDays = 1,
                ),
            )
            assertTrue(
                repository.notifyEventCeiling(
                    seriesId = "series-1",
                    limitId = "limit-1",
                    title = "Teto ultrapassado",
                    body = "O teto do evento foi ultrapassado em R$ 2,50.",
                ),
            )
            assertFalse(
                repository.notifyEventCeiling(
                    seriesId = "series-1",
                    limitId = "limit-1",
                    title = "Teto ultrapassado",
                    body = "O teto do evento foi ultrapassado em R$ 2,50.",
                ),
            )

            val notices = repository.observeNotifications().first()
            assertEquals(2, notices.size)
            assertEquals(
                setOf(
                    "event-stage-reminder:stage-1:1798000000000:1",
                    "event-ceiling:limit-1",
                ),
                notices.map { it.eventKey }.toSet(),
            )
            assertTrue(notices.all { it.audienceUserId == null })
            assertTrue(notices.all { it.reference.type == NotificationReferenceType.EVENT })
        }

    private fun notification(
        id: String,
        createdAt: Long,
    ) = AppNotification(
        id = id,
        type = NotificationType.EXPENSE_ACTIVITY,
        title = "Atividade",
        body = "Alguém registrou uma despesa.",
        createdAt = createdAt,
        reference = NotificationReference(NotificationReferenceType.EXPENSE, "expense-$id"),
        eventKey = "event-$id",
    )
}
