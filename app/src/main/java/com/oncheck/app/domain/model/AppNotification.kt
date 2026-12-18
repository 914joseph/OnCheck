package com.oncheck.app.domain.model

enum class NotificationType {
    INVITE,
    DEADLINE,
    EXPENSE_ACTIVITY,
    SYNC_FAILURE,
}

enum class NotificationReferenceType {
    EXPENSE,
    FAMILY,
    INVITE,
    SYNC,
}

data class NotificationReference(
    val type: NotificationReferenceType,
    val id: String? = null,
)

data class AppNotification(
    val id: String,
    val type: NotificationType,
    val title: String,
    val body: String,
    val createdAt: Long,
    val readAt: Long? = null,
    val reference: NotificationReference,
    val eventKey: String,
) {
    val isRead: Boolean
        get() = readAt != null
}

object NotificationNavigation {
    fun expenseIdToOpen(notification: AppNotification): String? =
        notification.reference.id?.takeIf {
            notification.reference.type == NotificationReferenceType.EXPENSE
        }
}
