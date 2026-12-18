package com.oncheck.app.ui.screens.notifications

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.ui.graphics.vector.ImageVector
import com.oncheck.app.R
import com.oncheck.app.domain.model.NotificationType

internal fun NotificationType.icon(): ImageVector =
    when (this) {
        NotificationType.INVITE -> Icons.Outlined.Email
        NotificationType.DEADLINE -> Icons.Outlined.DateRange
        NotificationType.EXPENSE_ACTIVITY -> Icons.AutoMirrored.Outlined.ReceiptLong
        NotificationType.SYNC_FAILURE -> Icons.Outlined.Warning
    }

internal fun NotificationType.labelRes(): Int =
    when (this) {
        NotificationType.INVITE -> R.string.notifications_type_invite
        NotificationType.DEADLINE -> R.string.notifications_type_deadline
        NotificationType.EXPENSE_ACTIVITY -> R.string.notifications_type_activity
        NotificationType.SYNC_FAILURE -> R.string.notifications_type_sync
    }
