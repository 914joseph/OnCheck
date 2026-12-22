package com.oncheck.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.oncheck.app.domain.model.AppearanceSettings
import com.oncheck.app.domain.model.ThemeMode
import com.oncheck.app.domain.repository.AppearancePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class AppearanceDataStore

internal const val APPEARANCE_PREFERENCES_FILE = "appearance_preferences"

internal fun appearanceDataStore(file: File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { file },
    )

internal object AppearancePreferenceKeys {
    val themeMode = stringPreferencesKey("theme_mode")
    val dynamicColor = booleanPreferencesKey("dynamic_color")
}

class AppearancePreferencesStore
    @Inject
    constructor(
        @AppearanceDataStore private val dataStore: DataStore<Preferences>,
    ) : AppearancePreferences {
        override fun observe(): Flow<AppearanceSettings> =
            dataStore.data.map { preferences ->
                preferences.toSettings()
            }

        override suspend fun current(): AppearanceSettings = observe().first()

        override suspend fun setThemeMode(mode: ThemeMode) {
            dataStore.edit { preferences ->
                preferences[AppearancePreferenceKeys.themeMode] = mode.storageKey
            }
        }

        override suspend fun setDynamicColor(enabled: Boolean) {
            dataStore.edit { preferences ->
                preferences[AppearancePreferenceKeys.dynamicColor] = enabled
            }
        }

        private fun Preferences.toSettings(): AppearanceSettings =
            AppearanceSettings(
                themeMode = ThemeMode.fromStorage(this[AppearancePreferenceKeys.themeMode]),
                dynamicColor = this[AppearancePreferenceKeys.dynamicColor] ?: false,
            )
    }
