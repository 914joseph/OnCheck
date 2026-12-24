package com.oncheck.app.ui.theme

import app.cash.turbine.test
import com.oncheck.app.domain.model.AppearanceSettings
import com.oncheck.app.domain.model.ThemeMode
import com.oncheck.app.domain.repository.AppearancePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeViewModelTest {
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
    fun `settings start at the default and follow the preference`() =
        runTest(dispatcher) {
            val preferences = FakeAppearancePreferences()
            val viewModel = ThemeViewModel(preferences)

            viewModel.settings.test {
                assertEquals(AppearanceSettings(), awaitItem())
                runCurrent()
                preferences.state.value = AppearanceSettings(themeMode = ThemeMode.DARK, dynamicColor = true)
                assertEquals(AppearanceSettings(ThemeMode.DARK, true), awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a preference failure falls back to the default`() =
        runTest(dispatcher) {
            val viewModel = ThemeViewModel(FailingAppearancePreferences())

            viewModel.settings.test {
                assertEquals(AppearanceSettings(), awaitItem())
                runCurrent()
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

    private class FakeAppearancePreferences : AppearancePreferences {
        val state = MutableStateFlow(AppearanceSettings())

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
        override fun observe(): Flow<AppearanceSettings> = flow { throw IOException("disco") }

        override suspend fun current(): AppearanceSettings = AppearanceSettings()

        override suspend fun setThemeMode(mode: ThemeMode) = Unit

        override suspend fun setDynamicColor(enabled: Boolean) = Unit
    }
}
