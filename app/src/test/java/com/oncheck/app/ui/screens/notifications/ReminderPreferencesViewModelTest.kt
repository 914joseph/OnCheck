package com.oncheck.app.ui.screens.notifications

import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.ReminderPolicy
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.NotificationPermission
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SystemNotifier
import com.oncheck.app.domain.repository.SystemPostResult
import com.oncheck.app.ui.common.UiState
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderPreferencesViewModelTest {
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
    fun `uiState starts loading then shows reminders and a read failure becomes an error`() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            assertEquals(UiState.Loading, viewModel.uiState.value)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()
            assertEquals(ReminderPolicy.DEFAULT_LEAD_DAYS, viewModel.content().leadDays)

            val failing =
                ReminderPreferencesViewModel(
                    FailingReminderPreferences(),
                    FakeNotificationPermission(false),
                    FakeSystemNotifier(),
                )
            backgroundScope.launch { failing.uiState.collect {} }
            runCurrent()
            assertEquals(
                "Não foi possível carregar os lembretes.",
                (failing.uiState.value as UiState.Error).message,
            )
        }

    @Test
    fun `defaults are one day with channels off`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            val content = viewModel.content()
            assertEquals(ReminderPolicy.DEFAULT_LEAD_DAYS, content.leadDays)
            assertTrue(content.channels.values.none { it })
            assertNull(content.prompt)
        }

    @Test
    fun `invalid lead days fall back to the default and a valid choice is saved`() =
        runTest(dispatcher) {
            val preferences = FakeReminderPreferences()
            val viewModel = viewModel(preferences)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            viewModel.setLeadDays(4)
            runCurrent()
            assertEquals(1, viewModel.content().leadDays)

            viewModel.setLeadDays(7)
            runCurrent()
            assertEquals(7, viewModel.content().leadDays)
            assertEquals(7, preferences.state.value.leadDays)
        }

    @Test
    fun `enabling without permission explains and does not turn the channel on`() =
        runTest(dispatcher) {
            val preferences = FakeReminderPreferences()
            val viewModel = viewModel(preferences, granted = false)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            viewModel.onChannelChecked(
                channel = SystemNotificationChannel.DEADLINES,
                enabled = true,
                runtimeRequestAvailable = true,
                shouldShowRationale = false,
            )
            runCurrent()

            assertEquals(ReminderPrompt.RATIONALE, viewModel.content().prompt)
            assertFalse(viewModel.content().channels.getValue(SystemNotificationChannel.DEADLINES))
            assertTrue(
                preferences.state.value.enabledChannels
                    .isEmpty(),
            )
        }

    @Test
    fun `a permanent denial explains with the settings prompt`() =
        runTest(dispatcher) {
            val viewModel = viewModel(granted = false)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            viewModel.onChannelChecked(
                channel = SystemNotificationChannel.FAMILY,
                enabled = true,
                runtimeRequestAvailable = true,
                shouldShowRationale = false,
            )
            viewModel.onRuntimeRequestLaunched()
            viewModel.onPermissionResult(granted = false, canAskAgain = false)
            runCurrent()

            assertEquals(ReminderPrompt.SETTINGS, viewModel.content().prompt)
            assertFalse(viewModel.content().channels.getValue(SystemNotificationChannel.FAMILY))
        }

    @Test
    fun `dismissing the prompt leaves the channel off`() =
        runTest(dispatcher) {
            val viewModel = viewModel(granted = false)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            viewModel.onChannelChecked(
                channel = SystemNotificationChannel.ACTIVITY,
                enabled = true,
                runtimeRequestAvailable = false,
                shouldShowRationale = false,
            )
            runCurrent()
            assertEquals(ReminderPrompt.SETTINGS, viewModel.content().prompt)

            viewModel.dismissPrompt()
            runCurrent()

            assertNull(viewModel.content().prompt)
            assertFalse(viewModel.content().channels.getValue(SystemNotificationChannel.ACTIVITY))
        }

    @Test
    fun `granting permission enables the pending channel`() =
        runTest(dispatcher) {
            val permission = FakeNotificationPermission(false)
            val viewModel = viewModel(permission = permission)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            viewModel.onChannelChecked(
                channel = SystemNotificationChannel.DEADLINES,
                enabled = true,
                runtimeRequestAvailable = true,
                shouldShowRationale = true,
            )
            viewModel.onRuntimeRequestLaunched()
            permission.granted = true
            viewModel.onPermissionResult(granted = true, canAskAgain = false)
            runCurrent()

            assertNull(viewModel.content().prompt)
            assertTrue(viewModel.content().permissionGranted)
            assertTrue(viewModel.content().channels.getValue(SystemNotificationChannel.DEADLINES))
        }

    @Test
    fun `turning a channel off is immediate and cancels its notifications`() =
        runTest(dispatcher) {
            val preferences =
                FakeReminderPreferences(
                    ReminderSettings(enabledChannels = setOf(SystemNotificationChannel.DEADLINES)),
                )
            val notifier = FakeSystemNotifier()
            val viewModel = viewModel(preferences, notifier, granted = true)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            viewModel.onChannelChecked(
                channel = SystemNotificationChannel.DEADLINES,
                enabled = false,
                runtimeRequestAvailable = true,
                shouldShowRationale = false,
            )
            runCurrent()

            assertFalse(viewModel.content().channels.getValue(SystemNotificationChannel.DEADLINES))
            assertEquals(listOf(SystemNotificationChannel.DEADLINES), notifier.cancelled)
        }

    @Test
    fun `enabling with permission already granted does not ask again`() =
        runTest(dispatcher) {
            val viewModel = viewModel(granted = true)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            viewModel.onChannelChecked(
                channel = SystemNotificationChannel.ACTIVITY,
                enabled = true,
                runtimeRequestAvailable = true,
                shouldShowRationale = false,
            )
            runCurrent()

            assertNull(viewModel.content().prompt)
            assertTrue(viewModel.content().channels.getValue(SystemNotificationChannel.ACTIVITY))
        }

    private fun viewModel(
        preferences: FakeReminderPreferences = FakeReminderPreferences(),
        notifier: FakeSystemNotifier = FakeSystemNotifier(),
        permission: FakeNotificationPermission = FakeNotificationPermission(false),
        granted: Boolean = permission.granted,
    ): ReminderPreferencesViewModel {
        permission.granted = granted
        return ReminderPreferencesViewModel(preferences, permission, notifier)
    }

    private fun ReminderPreferencesViewModel.content(): ReminderPreferencesContent =
        (uiState.value as UiState.Success).data
}

private class FakeReminderPreferences(
    initial: ReminderSettings = ReminderSettings(),
) : ReminderPreferences {
    val state = MutableStateFlow(initial)

    override fun observe(): Flow<ReminderSettings> = state

    override suspend fun current(): ReminderSettings = state.value

    override suspend fun setLeadDays(days: Int) {
        state.value = state.value.copy(leadDays = days)
    }

    override suspend fun setChannelEnabled(
        channel: SystemNotificationChannel,
        enabled: Boolean,
    ) {
        val channels = state.value.enabledChannels.toMutableSet()
        if (enabled) channels += channel else channels -= channel
        state.value = state.value.copy(enabledChannels = channels)
    }
}

private class FailingReminderPreferences : ReminderPreferences {
    override fun observe(): Flow<ReminderSettings> = flow { throw IllegalStateException() }

    override suspend fun current(): ReminderSettings = ReminderSettings()

    override suspend fun setLeadDays(days: Int) = Unit

    override suspend fun setChannelEnabled(
        channel: SystemNotificationChannel,
        enabled: Boolean,
    ) = Unit
}

private class FakeNotificationPermission(
    var granted: Boolean,
) : NotificationPermission {
    override fun isGranted(): Boolean = granted
}

private class FakeSystemNotifier : SystemNotifier {
    val cancelled = mutableListOf<SystemNotificationChannel>()

    override suspend fun post(
        type: NotificationType,
        notificationId: Int,
        title: String,
        body: String,
        sharedExpenseId: String?,
    ): SystemPostResult = SystemPostResult.SkippedDisabled

    override fun cancel(channel: SystemNotificationChannel) {
        cancelled += channel
    }
}
