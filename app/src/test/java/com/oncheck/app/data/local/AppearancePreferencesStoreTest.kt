package com.oncheck.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.oncheck.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.io.File

class AppearancePreferencesStoreTest {
    private lateinit var file: File
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var store: AppearancePreferencesStore

    @Before
    fun setUp() {
        file = File(System.getProperty("java.io.tmpdir"), "oncheck-appearance-${System.nanoTime()}.preferences_pb")
        dataStore = appearanceDataStore(file)
        store = AppearancePreferencesStore(dataStore)
    }

    @After
    fun tearDown() {
        file.delete()
    }

    @Test
    fun `defaults are system theme and dynamic color off`() =
        runBlocking {
            val settings = store.current()

            assertEquals(ThemeMode.SYSTEM, settings.themeMode)
            assertFalse(settings.dynamicColor)
        }

    @Test
    fun `theme mode round-trips`() =
        runBlocking {
            store.setThemeMode(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, store.current().themeMode)

            store.setThemeMode(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, store.observe().first().themeMode)

            store.setThemeMode(ThemeMode.SYSTEM)
            assertEquals(ThemeMode.SYSTEM, store.current().themeMode)
        }

    @Test
    fun `dynamic color round-trips`() =
        runBlocking {
            store.setDynamicColor(true)
            assertEquals(true, store.current().dynamicColor)

            store.setDynamicColor(false)
            assertEquals(false, store.observe().first().dynamicColor)
        }

    @Test
    fun `unknown theme mode falls back to system`() =
        runBlocking {
            dataStore.edit { preferences -> preferences[AppearancePreferenceKeys.themeMode] = "sepia" }

            assertEquals(ThemeMode.SYSTEM, store.current().themeMode)
            assertEquals(ThemeMode.SYSTEM, store.observe().first().themeMode)
        }

    @Test
    fun `dark theme persists in the same file`() =
        runBlocking {
            store.setThemeMode(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, store.current().themeMode)
            assertEquals(ThemeMode.DARK, AppearancePreferencesStore(dataStore).current().themeMode)
        }

    @Test
    fun `corrupt file falls back to defaults`() =
        runBlocking {
            val corruptFile =
                File(
                    System.getProperty("java.io.tmpdir"),
                    "oncheck-appearance-corrupt-${System.nanoTime()}.preferences_pb",
                )
            try {
                corruptFile.writeText("not-a-preferences-file")
                val corruptStore = AppearancePreferencesStore(appearanceDataStore(corruptFile))

                val settings = corruptStore.current()
                assertEquals(ThemeMode.SYSTEM, settings.themeMode)
                assertFalse(settings.dynamicColor)
            } finally {
                corruptFile.delete()
            }
        }
}
