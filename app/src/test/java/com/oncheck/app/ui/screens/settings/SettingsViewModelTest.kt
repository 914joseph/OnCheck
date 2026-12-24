package com.oncheck.app.ui.screens.settings

import com.oncheck.app.BuildConfig
import com.oncheck.app.domain.model.AppearanceSettings
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.model.ThemeMode
import com.oncheck.app.domain.repository.AppearancePreferences
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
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
    fun `uiState starts loading before the settings arrive`() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            assertEquals(UiState.Loading, viewModel.uiState.value)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()
            assertTrue(viewModel.uiState.value is UiState.Success)
        }

    @Test
    fun `guest sees visitor account and local-only data`() =
        runTest(dispatcher) {
            val viewModel = viewModel(session = FakeSessionManager(Session.Guest))
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            val content = viewModel.content()
            assertTrue(content.isGuest)
            assertEquals(null, content.accountEmail)
            assertFalse(content.syncSnapshot.signedIn)
            assertEquals(ThemeMode.SYSTEM, content.themeMode)
            assertEquals(BuildConfig.VERSION_NAME, content.versionName)
        }

    @Test
    fun `signed-in account shows email and dark theme`() =
        runTest(dispatcher) {
            val session =
                FakeSessionManager(
                    authenticatedSession("ana").copy(email = "ana@exemplo.test"),
                )
            val appearance = FakeAppearancePreferences(AppearanceSettings(themeMode = ThemeMode.DARK))
            val viewModel = viewModel(session = session, appearance = appearance)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            val content = viewModel.content()
            assertFalse(content.isGuest)
            assertEquals("ana@exemplo.test", content.accountEmail)
            assertEquals(ThemeMode.DARK, content.themeMode)
        }

    @Test
    fun `empty appearance store defaults to system`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            assertEquals(ThemeMode.SYSTEM, viewModel.content().themeMode)
        }

    @Test
    fun `reminders subtitle uses lead days and enabled channels`() =
        runTest(dispatcher) {
            val reminders =
                FakeReminderPreferences(
                    ReminderSettings(
                        leadDays = 7,
                        enabledChannels = setOf(SystemNotificationChannel.DEADLINES),
                    ),
                )
            val viewModel = viewModel(reminders = reminders)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            val content = viewModel.content()
            assertEquals(7, content.reminderSettings.leadDays)
            assertTrue(content.remindersEnabled)
        }

    @Test
    fun `about section exposes the build version`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            assertEquals(BuildConfig.VERSION_NAME, viewModel.content().versionName)
        }

    @Test
    fun `appearance failure becomes an error in Portuguese`() =
        runTest(dispatcher) {
            val viewModel = viewModel(appearance = FailingAppearancePreferences())
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state is UiState.Error)
            assertEquals(
                "Não foi possível carregar as configurações.",
                (state as UiState.Error).message,
            )
        }

    private fun viewModel(
        session: FakeSessionManager = FakeSessionManager(),
        appearance: AppearancePreferences = FakeAppearancePreferences(),
        reminders: ReminderPreferences = FakeReminderPreferences(),
        sync: SyncRepository = FakeSyncRepository(),
    ) = SettingsViewModel(session, appearance, reminders, sync)

    private fun SettingsViewModel.content(): SettingsContent = (uiState.value as UiState.Success).data
}

private class FakeAppearancePreferences(
    initial: AppearanceSettings = AppearanceSettings(),
) : AppearancePreferences {
    val state = MutableStateFlow(initial)

    override fun observe(): Flow<AppearanceSettings> = state

    override suspend fun current(): AppearanceSettings = state.value

    override suspend fun setThemeMode(mode: ThemeMode) {
        state.value = state.value.copy(themeMode = mode)
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        state.value = state.value.copy(dynamicColor = enabled)
    }
}

private class FailingAppearancePreferences : AppearancePreferences {
    override fun observe(): Flow<AppearanceSettings> =
        flow {
            throw IllegalStateException()
        }

    override suspend fun current(): AppearanceSettings = AppearanceSettings()

    override suspend fun setThemeMode(mode: ThemeMode) = Unit

    override suspend fun setDynamicColor(enabled: Boolean) = Unit
}

private class FakeReminderPreferences(
    initial: ReminderSettings = ReminderSettings(),
) : ReminderPreferences {
    private val state = MutableStateFlow(initial)

    override fun observe(): Flow<ReminderSettings> = state

    override suspend fun current(): ReminderSettings = state.value

    override suspend fun setLeadDays(days: Int) {
        state.value = state.value.copy(leadDays = days)
    }

    override suspend fun setChannelEnabled(
        channel: SystemNotificationChannel,
        enabled: Boolean,
    ) = Unit
}

private class FakeSyncRepository(
    snapshot: SyncSnapshot = SyncSnapshot.SignedOut,
) : SyncRepository {
    private val status = MutableStateFlow(snapshot)

    override suspend fun syncNow() = Unit

    override fun observeStatus(): Flow<SyncSnapshot> = status

    override suspend fun clearLocalData() = Unit

    override suspend fun keepLocalData() = Unit

    override fun lastSyncAt(): Long? = status.value.lastSyncAt
}
