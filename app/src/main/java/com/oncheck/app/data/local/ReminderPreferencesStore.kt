package com.oncheck.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import com.oncheck.app.domain.model.ReminderPolicy
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.ReminderPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ReminderDataStore

internal const val REMINDER_PREFERENCES_FILE = "reminder_preferences"

internal fun reminderDataStore(file: File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { file },
    )

internal object ReminderPreferenceKeys {
    val leadDays = intPreferencesKey("lead_days")

    fun channel(channel: SystemNotificationChannel): Preferences.Key<Boolean> = booleanPreferencesKey(channel.systemId)
}

class ReminderPreferencesStore
    @Inject
    constructor(
        @ReminderDataStore private val dataStore: DataStore<Preferences>,
    ) : ReminderPreferences {
        override fun observe(): Flow<ReminderSettings> = dataStore.data.map { preferences -> preferences.toSettings() }

        override suspend fun current(): ReminderSettings = observe().first()

        override suspend fun setLeadDays(days: Int) {
            dataStore.edit { preferences ->
                preferences[ReminderPreferenceKeys.leadDays] = ReminderPolicy.normalizeLeadDays(days)
            }
        }

        override suspend fun setChannelEnabled(
            channel: SystemNotificationChannel,
            enabled: Boolean,
        ) {
            dataStore.edit { preferences ->
                preferences[ReminderPreferenceKeys.channel(channel)] = enabled
            }
        }

        private fun Preferences.toSettings(): ReminderSettings {
            val enabled =
                SystemNotificationChannel.entries
                    .filter { this[ReminderPreferenceKeys.channel(it)] == true }
                    .toSet()
            val storedLead = this[ReminderPreferenceKeys.leadDays] ?: ReminderPolicy.DEFAULT_LEAD_DAYS
            return ReminderSettings(
                leadDays = ReminderPolicy.normalizeLeadDays(storedLead),
                enabledChannels = enabled,
            )
        }
    }
