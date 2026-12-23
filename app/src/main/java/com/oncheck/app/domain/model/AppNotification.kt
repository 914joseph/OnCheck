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
    SHARED_EXPENSE,
    EVENT,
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
    val audienceUserId: String? = null,
) {
    val isRead: Boolean
        get() = readAt != null
}

sealed interface NotificationTarget {
    data class Expense(
        val id: String,
    ) : NotificationTarget

    data class SharedExpense(
        val id: String,
    ) : NotificationTarget

    data object Family : NotificationTarget

    data object Sync : NotificationTarget
}

object NotificationNavigation {
    fun target(notification: AppNotification): NotificationTarget? =
        when (notification.reference.type) {
            NotificationReferenceType.EXPENSE ->
                notification.reference.id
                    ?.takeIf { it.isNotBlank() }
                    ?.let(NotificationTarget::Expense)
            NotificationReferenceType.SHARED_EXPENSE ->
                notification.reference.id
                    ?.takeIf { it.isNotBlank() }
                    ?.let(NotificationTarget::SharedExpense)
            NotificationReferenceType.FAMILY,
            NotificationReferenceType.INVITE,
            -> NotificationTarget.Family
            NotificationReferenceType.SYNC -> NotificationTarget.Sync
            NotificationReferenceType.EVENT -> null
        }
}
