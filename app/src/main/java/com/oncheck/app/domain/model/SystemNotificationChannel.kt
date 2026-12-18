package com.oncheck.app.domain.model

enum class SystemNotificationChannel(
    val systemId: String,
) {
    DEADLINES("oncheck_deadlines"),
    FAMILY("oncheck_family"),
    ACTIVITY("oncheck_activity"),
    ;

    companion object {
        fun of(type: NotificationType): SystemNotificationChannel? =
            when (type) {
                NotificationType.DEADLINE -> DEADLINES
                NotificationType.INVITE -> FAMILY
                NotificationType.EXPENSE_ACTIVITY -> ACTIVITY
                NotificationType.SYNC_FAILURE -> null
            }
    }
}
