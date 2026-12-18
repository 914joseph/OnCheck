package com.oncheck.app.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.oncheck.app.R

@Composable
fun TopBarActions(
    unreadNotifications: Int,
    onTrash: () -> Unit,
    onHistory: () -> Unit,
    onNotifications: () -> Unit,
) {
    val notificationsDescription =
        if (unreadNotifications > 0) {
            pluralStringResource(
                R.plurals.notifications_bell_unread_description,
                unreadNotifications,
                unreadNotifications,
            )
        } else {
            stringResource(R.string.notifications_bell_description)
        }
    TextButton(onClick = onTrash) {
        Text(stringResource(R.string.home_trash))
    }
    TextButton(onClick = onHistory) {
        Text(stringResource(R.string.home_history))
    }
    IconButton(
        onClick = onNotifications,
        modifier = Modifier.semantics { contentDescription = notificationsDescription },
    ) {
        BadgedBox(
            badge = {
                if (unreadNotifications > 0) {
                    Badge(modifier = Modifier.clearAndSetSemantics { }) {
                        Text(unreadNotifications.toString())
                    }
                }
            },
        ) {
            Icon(
                imageVector = Icons.Outlined.Notifications,
                contentDescription = null,
            )
        }
    }
}
