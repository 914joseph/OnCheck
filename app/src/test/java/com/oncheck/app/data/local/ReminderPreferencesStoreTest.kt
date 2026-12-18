package com.oncheck.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.oncheck.app.domain.model.SystemNotificationChannel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class ReminderPreferencesStoreTest {
    private lateinit var file: File
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var store: ReminderPreferencesStore

    @Before
    fun setUp() {
        file = File(System.getProperty("java.io.tmpdir"), "oncheck-reminder-${System.nanoTime()}.preferences_pb")
        dataStore = reminderDataStore(file)
        store = ReminderPreferencesStore(dataStore)
    }

    @After
    fun tearDown() {
        file.delete()
    }

    @Test
    fun `defaults are one day and every channel off`() =
        runBlocking {
            val settings = store.current()

            assertEquals(1, settings.leadDays)
            assertTrue(settings.enabledChannels.isEmpty())
        }

    @Test
    fun `lead days and channels round-trip`() =
        runBlocking {
            store.setLeadDays(7)
            store.setChannelEnabled(SystemNotificationChannel.DEADLINES, true)
            store.setChannelEnabled(SystemNotificationChannel.FAMILY, false)

            val settings = store.observe().first()
            assertEquals(7, settings.leadDays)
            assertEquals(setOf(SystemNotificationChannel.DEADLINES), settings.enabledChannels)
        }

    @Test
    fun `invalid lead days fall back to the default`() =
        runBlocking {
            store.setLeadDays(4)
            assertEquals(1, store.current().leadDays)

            dataStore.edit { preferences -> preferences[ReminderPreferenceKeys.leadDays] = 9 }
            assertEquals(1, store.current().leadDays)
            assertEquals(1, store.observe().first().leadDays)
        }
}
