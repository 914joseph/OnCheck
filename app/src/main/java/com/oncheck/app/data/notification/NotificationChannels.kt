package com.oncheck.app.data.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.oncheck.app.R
import com.oncheck.app.domain.model.SystemNotificationChannel

/** Cria os canais antes do primeiro envio. Chamar de novo só atualiza nome e descrição. */
object NotificationChannels {
    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        SystemNotificationChannel.entries.forEach { channel ->
            val created =
                NotificationChannel(
                    channel.systemId,
                    context.getString(nameRes(channel)),
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            created.description = context.getString(descriptionRes(channel))
            manager.createNotificationChannel(created)
        }
    }

    private fun nameRes(channel: SystemNotificationChannel): Int =
        when (channel) {
            SystemNotificationChannel.DEADLINES -> R.string.notification_channel_deadlines_name
            SystemNotificationChannel.FAMILY -> R.string.notification_channel_family_name
            SystemNotificationChannel.ACTIVITY -> R.string.notification_channel_activity_name
        }

    private fun descriptionRes(channel: SystemNotificationChannel): Int =
        when (channel) {
            SystemNotificationChannel.DEADLINES -> R.string.notification_channel_deadlines_description
            SystemNotificationChannel.FAMILY -> R.string.notification_channel_family_description
            SystemNotificationChannel.ACTIVITY -> R.string.notification_channel_activity_description
        }
}
