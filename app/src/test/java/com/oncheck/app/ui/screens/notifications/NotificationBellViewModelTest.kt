package com.oncheck.app.ui.screens.notifications

import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.NotificationReference
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.NotificationTarget
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.repository.NotificationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationBellViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `unread count follows the repository flow`() =
        runTest(dispatcher) {
            val repository = FakeNotificationRepository()
            val viewModel = NotificationBellViewModel(repository)
            assertEquals(0, viewModel.unreadCount.value)
            backgroundScope.launch { viewModel.unreadCount.collect { } }
            runCurrent()

            assertEquals(0, viewModel.unreadCount.value)

            repository.unread.value = 3
            runCurrent()
            assertEquals(3, viewModel.unreadCount.value)
        }

    @Test
    fun `read failure falls back to zero`() =
        runTest(dispatcher) {
            val repository = FakeNotificationRepository(loadError = IllegalStateException("Banco indisponível"))
            val viewModel = NotificationBellViewModel(repository)
            backgroundScope.launch { viewModel.unreadCount.collect { } }
            runCurrent()

            assertEquals(0, viewModel.unreadCount.value)
        }

    @Test
    fun `recent notifications keep only the five newest`() =
        runTest(dispatcher) {
            val initial = (1..7).map { index -> notification("n$index") }
            val repository = FakeNotificationRepository(initial)
            val viewModel = NotificationBellViewModel(repository)
            backgroundScope.launch { viewModel.recentNotifications.collect { } }
            runCurrent()

            assertEquals(listOf("n1", "n2", "n3", "n4", "n5"), viewModel.recentNotifications.value.map { it.id })

            repository.items.update { list -> listOf(notification("new")) + list }
            runCurrent()
            assertEquals(listOf("new", "n1", "n2", "n3", "n4"), viewModel.recentNotifications.value.map { it.id })
        }

    @Test
    fun `clicking a notification marks it read and opens its reference`() =
        runTest(dispatcher) {
            val expense = notification("expense")
            val invite =
                notification(
                    id = "invite",
                    type = NotificationType.INVITE,
                    reference = NotificationReference(NotificationReferenceType.INVITE, "family-1"),
                )
            val sync =
                notification(
                    id = "sync",
                    type = NotificationType.SYNC_FAILURE,
                    reference = NotificationReference(NotificationReferenceType.SYNC),
                )
            val repository = FakeNotificationRepository(listOf(expense, invite, sync))
            val viewModel = NotificationBellViewModel(repository)

            viewModel.openNotification(expense)
            runCurrent()
            assertEquals(listOf("expense"), repository.markedRead)
            assertEquals(NotificationTarget.Expense("expense-id"), viewModel.openTarget.value)
            val clickedExpense = repository.items.value.first { it.id == "expense" }
            assertTrue(clickedExpense.isRead)
            viewModel.consumeOpenTarget()
            assertNull(viewModel.openTarget.value)

            viewModel.openNotification(invite)
            runCurrent()
            assertEquals(NotificationTarget.Family, viewModel.openTarget.value)
            viewModel.consumeOpenTarget()

            viewModel.openNotification(sync)
            runCurrent()
            assertEquals(NotificationTarget.Sync, viewModel.openTarget.value)
            assertEquals(listOf("expense", "invite", "sync"), repository.markedRead)
        }

    @Test
    fun `notification without a destination is marked read and does not navigate`() =
        runTest(dispatcher) {
            val notification =
                notification(
                    id = "loose",
                    reference = NotificationReference(NotificationReferenceType.EXPENSE, " "),
                )
            val repository = FakeNotificationRepository(listOf(notification))
            val viewModel = NotificationBellViewModel(repository)

            viewModel.openNotification(notification)
            runCurrent()

            assertEquals(listOf("loose"), repository.markedRead)
            assertTrue(
                repository.items.value
                    .single()
                    .isRead,
            )
            assertNull(viewModel.openTarget.value)
        }

    @Test
    fun `mark all as read clears the unread count`() =
        runTest(dispatcher) {
            val repository =
                FakeNotificationRepository(
                    listOf(
                        notification("a"),
                        notification("b", readAt = 50),
                    ),
                )
            val viewModel = NotificationBellViewModel(repository)
            backgroundScope.launch { viewModel.unreadCount.collect { } }
            runCurrent()

            viewModel.markAllAsRead()
            runCurrent()

            assertEquals(1, repository.markAllCalls)
            assertEquals(0, viewModel.unreadCount.value)
            assertTrue(repository.items.value.all { it.isRead })
            val alreadyRead = repository.items.value.first { it.id == "b" }
            assertEquals(50L, alreadyRead.readAt)
        }

    @Test
    fun `action failures surface the message and can be dismissed`() =
        runTest(dispatcher) {
            val repository =
                FakeNotificationRepository(listOf(notification("a"))).apply {
                    markReadError = IllegalStateException("Banco indisponível")
                    markAllError = IllegalArgumentException("Não foi possível marcar.")
                }
            val viewModel = NotificationBellViewModel(repository)

            viewModel.openNotification(notification("a"))
            runCurrent()
            assertEquals("Banco indisponível", viewModel.actionError.value)
            assertNull(viewModel.openTarget.value)
            assertTrue(repository.items.value.none { it.isRead })
            viewModel.consumeActionError()
            assertNull(viewModel.actionError.value)

            viewModel.markAllAsRead()
            runCurrent()
            assertEquals("Não foi possível marcar.", viewModel.actionError.value)
            viewModel.consumeActionError()
            assertNull(viewModel.actionError.value)
        }

    private fun notification(
        id: String,
        type: NotificationType = NotificationType.EXPENSE_ACTIVITY,
        reference: NotificationReference = NotificationReference(NotificationReferenceType.EXPENSE, "expense-id"),
        readAt: Long? = null,
    ) = AppNotification(
        id = id,
        type = type,
        title = "Título $id",
        body = "Corpo $id",
        createdAt = 1_700_000_000_000L,
        readAt = readAt,
        reference = reference,
        eventKey = "event-$id",
    )

    private class FakeNotificationRepository(
        initial: List<AppNotification> = emptyList(),
        private val loadError: Exception? = null,
    ) : NotificationRepository {
        val items = MutableStateFlow(initial)
        val unread = MutableStateFlow(initial.count { !it.isRead })
        val markedRead = mutableListOf<String>()
        var markAllCalls = 0
        var markReadError: Exception? = null
        var markAllError: Exception? = null

        override fun observeUnreadCount(): Flow<Int> =
            if (loadError != null) {
                flow { throw loadError }
            } else {
                unread
            }

        override fun observeNotifications(): Flow<List<AppNotification>> =
            if (loadError != null) {
                flow { throw loadError }
            } else {
                items
            }

        override suspend fun markAsRead(
            id: String,
            at: Long,
        ) {
            markReadError?.let { throw it }
            markedRead += id
            items.update { list ->
                list.map { item ->
                    if (item.id == id && item.readAt == null) item.copy(readAt = at) else item
                }
            }
            unread.value = items.value.count { !it.isRead }
        }

        override suspend fun markAllAsRead(at: Long) {
            markAllError?.let { throw it }
            markAllCalls++
            items.update { list ->
                list.map { item ->
                    if (item.readAt == null) item.copy(readAt = at) else item
                }
            }
            unread.value = 0
        }

        override suspend fun remove(id: String) = Unit

        override suspend fun restore(notification: AppNotification) = Unit

        override suspend fun clearAll() = Unit

        override suspend fun notifySyncFailure(error: RemoteError) = Unit

        override suspend fun resolveSyncFailure() = Unit

        override suspend fun notifyDeadline(
            expenseId: String,
            dueAt: Long,
            title: String,
            body: String,
        ) = Unit

        override suspend fun notifyMemberJoined(
            audienceUserId: String,
            familyId: String,
            familyName: String,
            memberName: String,
            inviteId: String,
        ) = Unit

        override suspend fun notifyShareDue(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            payerName: String,
            shareCents: Long,
            dueAt: Long,
            paymentId: String,
        ) = Unit

        override suspend fun notifyShareCharge(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            creatorName: String,
            shareCents: Long,
            dueAt: Long,
            cycleId: String,
        ) = Unit

        override suspend fun notifySharePaid(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            payerName: String,
            paymentId: String,
        ) = Unit

        override suspend fun notifyShareReminder(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            shareCents: Long,
            dueAt: Long,
            cycleId: String,
        ) = Unit

        override suspend fun notifyShareOverdue(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            shareCents: Long,
            dueAt: Long,
            cycleId: String,
        ) = Unit

        override suspend fun notifyEventStageReminder(
            seriesId: String,
            stageId: String,
            stageName: String,
            seriesName: String,
            dueAt: Long,
            leadDays: Int,
        ): Boolean = true

        override suspend fun notifyEventCeiling(
            seriesId: String,
            limitId: String,
            title: String,
            body: String,
        ): Boolean = true
    }
}
