package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationNavigationTest {
    @Test
    fun `expense notification opens the expense detail`() {
        val notification =
            notification(NotificationReference(NotificationReferenceType.EXPENSE, "expense-1"))

        assertEquals(NotificationTarget.Expense("expense-1"), NotificationNavigation.target(notification))
    }

    @Test
    fun `expense notification without an id has no target`() {
        val notification =
            notification(NotificationReference(NotificationReferenceType.EXPENSE, " "))

        assertNull(NotificationNavigation.target(notification))
    }

    @Test
    fun `family and invite notifications open the family tab`() {
        assertEquals(
            NotificationTarget.Family,
            NotificationNavigation.target(
                notification(NotificationReference(NotificationReferenceType.FAMILY, "family-1")),
            ),
        )
        assertEquals(
            NotificationTarget.Family,
            NotificationNavigation.target(
                notification(NotificationReference(NotificationReferenceType.INVITE, "invite-1")),
            ),
        )
    }

    @Test
    fun `shared expense notification opens the shared expense detail`() {
        val notification =
            notification(NotificationReference(NotificationReferenceType.SHARED_EXPENSE, "shared-1"))

        assertEquals(NotificationTarget.SharedExpense("shared-1"), NotificationNavigation.target(notification))
    }

    @Test
    fun `sync notification opens the sync target`() {
        val notification =
            notification(NotificationReference(NotificationReferenceType.SYNC))

        assertEquals(NotificationTarget.Sync, NotificationNavigation.target(notification))
    }

    @Test
    fun `event notification has no route`() {
        val notification =
            notification(NotificationReference(NotificationReferenceType.EVENT, "series-1"))

        assertNull(NotificationNavigation.target(notification))
    }

    private fun notification(reference: NotificationReference) =
        AppNotification(
            id = "notification",
            type = NotificationType.DEADLINE,
            title = "Título",
            body = "Corpo",
            createdAt = 1_700_000_000_000L,
            reference = reference,
            eventKey = "event",
        )
}
