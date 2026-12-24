package com.oncheck.app.ui.screens.appearance

import android.os.Build
import com.oncheck.app.domain.model.AppearanceSettings
import com.oncheck.app.domain.model.ThemeMode
import com.oncheck.app.domain.repository.AppearancePreferences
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
class AppearanceViewModelTest {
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
    fun `uiState starts loading then shows appearance and a read failure becomes an error`() =
        runTest(dispatcher) {
            val viewModel = AppearanceViewModel(FakeAppearancePreferences())

            assertEquals(UiState.Loading, viewModel.uiState.value)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()
            assertEquals(ThemeMode.SYSTEM, viewModel.content().themeMode)

            val failing = AppearanceViewModel(FailingAppearancePreferences())
            backgroundScope.launch { failing.uiState.collect {} }
            runCurrent()
            assertEquals(
                "Não foi possível carregar a aparência.",
                (failing.uiState.value as UiState.Error).message,
            )
        }

    @Test
    fun `default theme is system`() =
        runTest(dispatcher) {
            val viewModel = AppearanceViewModel(FakeAppearancePreferences())
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            assertEquals(ThemeMode.SYSTEM, viewModel.content().themeMode)
        }

    @Test
    fun `choosing light dark and system is saved`() =
        runTest(dispatcher) {
            val preferences = FakeAppearancePreferences()
            val viewModel = AppearanceViewModel(preferences)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            viewModel.setThemeMode(ThemeMode.LIGHT)
            runCurrent()
            assertEquals(ThemeMode.LIGHT, viewModel.content().themeMode)
            assertEquals(ThemeMode.LIGHT, preferences.state.value.themeMode)

            viewModel.setThemeMode(ThemeMode.DARK)
            runCurrent()
            assertEquals(ThemeMode.DARK, viewModel.content().themeMode)

            viewModel.setThemeMode(ThemeMode.SYSTEM)
            runCurrent()
            assertEquals(ThemeMode.SYSTEM, viewModel.content().themeMode)
        }

    @Test
    fun `dynamic color starts off and can be toggled`() =
        runTest(dispatcher) {
            val preferences = FakeAppearancePreferences()
            val viewModel = AppearanceViewModel(preferences)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            assertFalse(viewModel.content().dynamicColor)

            viewModel.setDynamicColor(true)
            runCurrent()
            assertTrue(viewModel.content().dynamicColor)
            assertTrue(preferences.state.value.dynamicColor)

            viewModel.setDynamicColor(false)
            runCurrent()
            assertFalse(viewModel.content().dynamicColor)
        }

    @Test
    fun `dynamic color option follows the device api`() =
        runTest(dispatcher) {
            val viewModel = AppearanceViewModel(FakeAppearancePreferences())
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            assertEquals(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                viewModel.content().dynamicColorAvailable,
            )
        }

    private fun AppearanceViewModel.content(): AppearanceContent = (uiState.value as UiState.Success).data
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
    override fun observe(): Flow<AppearanceSettings> = flow { throw IllegalStateException() }

    override suspend fun current(): AppearanceSettings = AppearanceSettings()

    override suspend fun setThemeMode(mode: ThemeMode) = Unit

    override suspend fun setDynamicColor(enabled: Boolean) = Unit
}
