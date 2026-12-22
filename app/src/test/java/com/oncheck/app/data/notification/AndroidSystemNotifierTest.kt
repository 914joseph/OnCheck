package com.oncheck.app.data.notification

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.SharedExpenseNotification
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.NotificationPermission
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SystemPostResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class AndroidSystemNotifierTest {
    private lateinit var context: Context
    private lateinit var preferences: MemoryReminderPreferences
    private lateinit var permission: TogglePermission
    private lateinit var notifier: AndroidSystemNotifier

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        preferences = MemoryReminderPreferences()
        permission = TogglePermission(granted = false)
        notifier = AndroidSystemNotifier(context, preferences, permission)
        Shadows.shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
    }

    @Test
    fun `each type is posted on its channel and sync failure is not`() =
        runBlocking {
            grant()
            preferences.replace(ReminderSettings(enabledChannels = SystemNotificationChannel.entries.toSet()))

            val deadlines = notifier.post(NotificationType.DEADLINE, 11, "Aluguel", "Vence amanhã")
            val family = notifier.post(NotificationType.INVITE, 12, "Convite", "Ana convidou")
            val activity = notifier.post(NotificationType.EXPENSE_ACTIVITY, 13, "Nota", "João registrou")
            val sync = notifier.post(NotificationType.SYNC_FAILURE, 14, "Falha", "Sem rede")

            assertEquals(SystemPostResult.Posted(SystemNotificationChannel.DEADLINES), deadlines)
            assertEquals(SystemPostResult.Posted(SystemNotificationChannel.FAMILY), family)
            assertEquals(SystemPostResult.Posted(SystemNotificationChannel.ACTIVITY), activity)
            assertEquals(SystemPostResult.SkippedNoChannel, sync)

            val byId = manager().activeNotifications.associate { it.id to it.notification.channelId }
            assertEquals(SystemNotificationChannel.DEADLINES.systemId, byId[11])
            assertEquals(SystemNotificationChannel.FAMILY.systemId, byId[12])
            assertEquals(SystemNotificationChannel.ACTIVITY.systemId, byId[13])
            assertFalse(byId.containsKey(14))
        }

    @Test
    fun `missing permission or a disabled channel does not post`() =
        runBlocking {
            preferences.replace(ReminderSettings(enabledChannels = setOf(SystemNotificationChannel.DEADLINES)))
            assertEquals(
                SystemPostResult.SkippedPermission,
                notifier.post(NotificationType.DEADLINE, 21, "Aluguel", "Vence amanhã"),
            )

            grant()
            preferences.replace(ReminderSettings())
            assertEquals(
                SystemPostResult.SkippedDisabled,
                notifier.post(NotificationType.DEADLINE, 22, "Aluguel", "Vence amanhã"),
            )
            assertTrue(manager().activeNotifications.isEmpty())
        }

    @Test
    fun `turning a channel off removes its visible notifications`() =
        runBlocking {
            grant()
            preferences.replace(ReminderSettings(enabledChannels = SystemNotificationChannel.entries.toSet()))
            notifier.post(NotificationType.DEADLINE, 31, "Aluguel", "Vence amanhã")
            notifier.post(NotificationType.INVITE, 32, "Convite", "Ana convidou")

            notifier.cancel(SystemNotificationChannel.DEADLINES)

            assertEquals(setOf(32), manager().activeNotifications.map { it.id }.toSet())
        }

    @Test
    fun `the tap intent keeps the shared expense id`() =
        runBlocking {
            grant()
            preferences.replace(ReminderSettings(enabledChannels = setOf(SystemNotificationChannel.DEADLINES)))

            notifier.post(NotificationType.DEADLINE, 41, "Aluguel", "Vence amanhã", sharedExpenseId = "expense-9")

            val pending =
                manager()
                    .activeNotifications
                    .single { it.id == 41 }
                    .notification.contentIntent
            val extra = Shadows.shadowOf(pending).savedIntent.getStringExtra(SharedExpenseNotification.EXTRA_ID)
            assertEquals("expense-9", extra)
        }

    @Test
    fun `blank title is rejected`() {
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { notifier.post(NotificationType.DEADLINE, 1, "  ", "corpo") }
            }
        assertTrue(error.message!!.contains("título"))
    }

    private fun grant() {
        val application = context.applicationContext as Application
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Shadows.shadowOf(manager()).setNotificationsEnabled(true)
        permission.granted = true
    }

    private fun manager(): NotificationManager = context.getSystemService(NotificationManager::class.java)
}

private class TogglePermission(
    var granted: Boolean,
) : NotificationPermission {
    override fun isGranted(): Boolean = granted
}

private class MemoryReminderPreferences : ReminderPreferences {
    private val state = MutableStateFlow(ReminderSettings())

    fun replace(settings: ReminderSettings) {
        state.value = settings
    }

    override fun observe(): Flow<ReminderSettings> = state

    override suspend fun current(): ReminderSettings = state.value

    override suspend fun setLeadDays(days: Int) = Unit

    override suspend fun setChannelEnabled(
        channel: SystemNotificationChannel,
        enabled: Boolean,
    ) = Unit
}
