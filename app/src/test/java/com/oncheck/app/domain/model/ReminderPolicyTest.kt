package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderPolicyTest {
    @Test
    fun `only one, three and seven days are accepted`() {
        assertEquals(1, ReminderPolicy.normalizeLeadDays(1))
        assertEquals(3, ReminderPolicy.normalizeLeadDays(3))
        assertEquals(7, ReminderPolicy.normalizeLeadDays(7))
        listOf(0, 2, 4, 8, -1, 14).forEach { days ->
            assertEquals(1, ReminderPolicy.normalizeLeadDays(days))
        }
    }

    @Test
    fun `scheduler skips a disabled channel and reads an enabled one`() {
        val settings =
            ReminderSettings(
                leadDays = 7,
                enabledChannels = setOf(SystemNotificationChannel.DEADLINES),
            )

        assertNull(ReminderPolicy.leadDaysBefore(settings, SystemNotificationChannel.FAMILY))
        assertEquals(7, ReminderPolicy.leadDaysBefore(settings, SystemNotificationChannel.DEADLINES))
    }

    @Test
    fun `scheduler normalizes an invalid lead time`() {
        val settings =
            ReminderSettings(
                leadDays = 9,
                enabledChannels = setOf(SystemNotificationChannel.ACTIVITY),
            )

        assertEquals(1, ReminderPolicy.leadDaysBefore(settings, SystemNotificationChannel.ACTIVITY))
    }

    @Test
    fun `sync failure has no system channel`() {
        assertEquals(SystemNotificationChannel.DEADLINES, SystemNotificationChannel.of(NotificationType.DEADLINE))
        assertEquals(SystemNotificationChannel.FAMILY, SystemNotificationChannel.of(NotificationType.INVITE))
        assertEquals(
            SystemNotificationChannel.ACTIVITY,
            SystemNotificationChannel.of(NotificationType.EXPENSE_ACTIVITY),
        )
        assertNull(SystemNotificationChannel.of(NotificationType.SYNC_FAILURE))
    }
}
