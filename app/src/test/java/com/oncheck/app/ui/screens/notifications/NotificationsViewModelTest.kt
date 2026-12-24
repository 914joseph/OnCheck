package com.oncheck.app.ui.screens.notifications

import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.NotificationReference
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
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
    fun `uiState starts loading before the list arrives`() =
        runTest(dispatcher) {
            val viewModel = NotificationsViewModel(FakeNotificationRepository(), FakeSyncRepository())

            assertEquals(UiState.Loading, viewModel.uiState.value)
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()
            assertTrue(viewModel.uiState.value is UiState.Success)
        }

    @Test
    fun `filter shows only the selected type and keeps hasAny`() =
        runTest(dispatcher) {
            val repository =
                FakeNotificationRepository(
                    initial =
                        listOf(
                            notification("deadline", NotificationType.DEADLINE),
                            notification("invite", NotificationType.INVITE),
                        ),
                )
            val viewModel = NotificationsViewModel(repository, FakeSyncRepository())
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            val all = (viewModel.uiState.value as UiState.Success).data
            assertEquals(listOf("deadline", "invite"), all.notifications.map { it.id })
            assertTrue(all.hasAny)

            viewModel.selectFilter(NotificationFilter.DEADLINE)
            runCurrent()
            val deadline = (viewModel.uiState.value as UiState.Success).data
            assertEquals(listOf("deadline"), deadline.notifications.map { it.id })
            assertTrue(deadline.hasAny)

            viewModel.selectFilter(NotificationFilter.SYNC_FAILURE)
            runCurrent()
            val filteredEmpty = (viewModel.uiState.value as UiState.Success).data
            assertTrue(filteredEmpty.notifications.isEmpty())
            assertTrue(filteredEmpty.hasAny)
        }

    @Test
    fun `empty repository reports hasAny false`() =
        runTest(dispatcher) {
            val viewModel = NotificationsViewModel(FakeNotificationRepository(), FakeSyncRepository())
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            val state = (viewModel.uiState.value as UiState.Success).data
            assertTrue(state.notifications.isEmpty())
            assertFalse(state.hasAny)
        }

    @Test
    fun `opening a notification marks it as read`() =
        runTest(dispatcher) {
            val repository = FakeNotificationRepository(listOf(notification("a")))
            val viewModel = NotificationsViewModel(repository, FakeSyncRepository())
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            viewModel.markAsRead("a")
            runCurrent()

            assertEquals(listOf("a"), repository.markedRead)
            val updated = (viewModel.uiState.value as UiState.Success).data.notifications.single()
            assertTrue(updated.isRead)
            assertNull(viewModel.actionError.value)
        }

    @Test
    fun `remove emits the removed notification and restore puts it back`() =
        runTest(dispatcher) {
            val item = notification("a")
            val repository = FakeNotificationRepository(listOf(item))
            val viewModel = NotificationsViewModel(repository, FakeSyncRepository())
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            viewModel.remove(item)
            runCurrent()

            assertEquals(listOf("a"), repository.removed)
            assertEquals(item, viewModel.removedNotification.value)
            assertTrue((viewModel.uiState.value as UiState.Success).data.notifications.isEmpty())

            viewModel.consumeRemovedNotification()
            assertNull(viewModel.removedNotification.value)

            viewModel.restore(item)
            runCurrent()

            assertEquals(listOf(item), repository.restored)
            assertEquals(listOf(item), (viewModel.uiState.value as UiState.Success).data.notifications)
        }

    @Test
    fun `swiping the same notification twice removes it once`() =
        runTest(dispatcher) {
            val item = notification("a")
            val repository = FakeNotificationRepository(listOf(item))
            val viewModel = NotificationsViewModel(repository, FakeSyncRepository())
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            viewModel.remove(item)
            viewModel.remove(item)
            runCurrent()

            assertEquals(listOf("a"), repository.removed)
        }

    @Test
    fun `clearAll empties the repository`() =
        runTest(dispatcher) {
            val repository =
                FakeNotificationRepository(
                    listOf(notification("a"), notification("b")),
                )
            val viewModel = NotificationsViewModel(repository, FakeSyncRepository())
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            viewModel.clearAll()
            runCurrent()

            assertEquals(1, repository.clearCalls)
            assertTrue((viewModel.uiState.value as UiState.Success).data.notifications.isEmpty())
            assertFalse((viewModel.uiState.value as UiState.Success).data.hasAny)
        }

    @Test
    fun `action failures surface the message and can be dismissed`() =
        runTest(dispatcher) {
            val item = notification("a")
            val repository =
                FakeNotificationRepository(listOf(item)).apply {
                    markReadError = IllegalStateException("Banco indisponível")
                    removeError = IllegalStateException("Não foi possível remover.")
                    restoreError = IllegalArgumentException("Não foi possível restaurar.")
                    clearError = IllegalStateException("Não foi possível limpar.")
                }
            val viewModel = NotificationsViewModel(repository, FakeSyncRepository())
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            viewModel.markAsRead("a")
            runCurrent()
            assertEquals("Banco indisponível", viewModel.actionError.value)
            viewModel.consumeActionError()
            assertNull(viewModel.actionError.value)

            viewModel.remove(item)
            runCurrent()
            assertEquals("Não foi possível remover.", viewModel.actionError.value)
            assertNull(viewModel.removedNotification.value)
            viewModel.consumeActionError()

            viewModel.restore(item)
            runCurrent()
            assertEquals("Não foi possível restaurar.", viewModel.actionError.value)
            viewModel.consumeActionError()

            viewModel.clearAll()
            runCurrent()
            assertEquals("Não foi possível limpar.", viewModel.actionError.value)
            viewModel.consumeActionError()
            assertNull(viewModel.actionError.value)
        }

    @Test
    fun `load failure becomes an error state with a Portuguese fallback`() =
        runTest(dispatcher) {
            val repository = FakeNotificationRepository(loadError = IllegalStateException())
            val viewModel = NotificationsViewModel(repository, FakeSyncRepository())
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            val state = viewModel.uiState.value as UiState.Error
            assertEquals("Não foi possível carregar as notificações.", state.message)
        }

    @Test
    fun `retry sync disables while running and reports a failure in Portuguese`() =
        runTest(dispatcher) {
            val release = CompletableDeferred<Unit>()
            val sync =
                FakeSyncRepository().apply {
                    block = release
                    error = RemoteException(RemoteError.NETWORK)
                }
            val viewModel = NotificationsViewModel(FakeNotificationRepository(), sync)

            viewModel.retrySync()
            runCurrent()

            assertEquals(1, sync.calls)
            assertTrue(viewModel.retryingSync.value)

            viewModel.retrySync()
            runCurrent()
            assertEquals(1, sync.calls)

            release.complete(Unit)
            runCurrent()

            assertFalse(viewModel.retryingSync.value)
            assertEquals(RemoteError.NETWORK.message, viewModel.actionError.value)
            viewModel.consumeActionError()
            assertNull(viewModel.actionError.value)
        }

    @Test
    fun `retry sync succeeds without an error`() =
        runTest(dispatcher) {
            val sync = FakeSyncRepository()
            val viewModel = NotificationsViewModel(FakeNotificationRepository(), sync)

            viewModel.retrySync()
            runCurrent()

            assertEquals(1, sync.calls)
            assertFalse(viewModel.retryingSync.value)
            assertNull(viewModel.actionError.value)
        }

    private fun notification(
        id: String,
        type: NotificationType = NotificationType.DEADLINE,
        readAt: Long? = null,
    ) = AppNotification(
        id = id,
        type = type,
        title = "Título $id",
        body = "Corpo $id",
        createdAt = 1_700_000_000_000L,
        readAt = readAt,
        reference = NotificationReference(NotificationReferenceType.EXPENSE, "expense-$id"),
        eventKey = "event-$id",
    )

    private class FakeNotificationRepository(
        initial: List<AppNotification> = emptyList(),
        private val loadError: Exception? = null,
    ) : NotificationRepository {
        val items = MutableStateFlow(initial)
        val markedRead = mutableListOf<String>()
        val removed = mutableListOf<String>()
        val restored = mutableListOf<AppNotification>()
        var clearCalls = 0
        var markReadError: Exception? = null
        var removeError: Exception? = null
        var restoreError: Exception? = null
        var clearError: Exception? = null

        override fun observeNotifications(): Flow<List<AppNotification>> =
            if (loadError != null) {
                flow { throw loadError }
            } else {
                items
            }

        override fun observeUnreadCount(): Flow<Int> = items.map { list -> list.count { !it.isRead } }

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
        }

        override suspend fun markAllAsRead(at: Long) {
            items.update { list ->
                list.map { item ->
                    if (item.readAt == null) item.copy(readAt = at) else item
                }
            }
        }

        override suspend fun remove(id: String) {
            removeError?.let { throw it }
            removed += id
            items.update { list -> list.filterNot { it.id == id } }
        }

        override suspend fun restore(notification: AppNotification) {
            restoreError?.let { throw it }
            restored += notification
            items.update { list -> list.filterNot { it.id == notification.id } + notification }
        }

        override suspend fun clearAll() {
            clearError?.let { throw it }
            clearCalls++
            items.value = emptyList()
        }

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

    private class FakeSyncRepository : SyncRepository {
        var calls = 0
        var error: Exception? = null
        var block: CompletableDeferred<Unit>? = null

        override suspend fun syncNow() {
            calls++
            block?.await()
            error?.let { throw it }
        }

        override fun observeStatus(): Flow<SyncSnapshot> = MutableStateFlow(SyncSnapshot.SignedOut)

        override suspend fun clearLocalData() = Unit

        override suspend fun keepLocalData() = Unit

        override fun lastSyncAt(): Long? = null
    }
}
