package com.oncheck.app.ui.screens.notifications

import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.repository.NotificationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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

    private class FakeNotificationRepository(
        private val loadError: Exception? = null,
    ) : NotificationRepository {
        val unread = MutableStateFlow(0)

        override fun observeUnreadCount(): Flow<Int> =
            if (loadError != null) {
                flow { throw loadError }
            } else {
                unread
            }

        override fun observeNotifications(): Flow<List<AppNotification>> = flow { emit(emptyList()) }

        override suspend fun markAsRead(
            id: String,
            at: Long,
        ) = Unit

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
    }
}
