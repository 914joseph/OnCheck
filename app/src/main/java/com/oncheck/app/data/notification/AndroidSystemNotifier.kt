package com.oncheck.app.data.notification

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.oncheck.app.R
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.ReminderPolicy
import com.oncheck.app.domain.model.SharedExpenseNotification
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.NotificationPermission
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SystemNotifier
import com.oncheck.app.domain.repository.SystemPostResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class AndroidSystemNotifier
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val preferences: ReminderPreferences,
        private val permission: NotificationPermission,
    ) : SystemNotifier {
        override suspend fun post(
            type: NotificationType,
            notificationId: Int,
            title: String,
            body: String,
            sharedExpenseId: String?,
        ): SystemPostResult {
            require(notificationId != 0) { "Informe o identificador da notificação." }
            require(title.isNotBlank()) { "Informe o título da notificação." }
            require(body.isNotBlank()) { "Informe o texto da notificação." }
            val channel = SystemNotificationChannel.of(type) ?: return SystemPostResult.SkippedNoChannel
            NotificationChannels.ensure(context)
            if (!permission.isGranted()) return SystemPostResult.SkippedPermission
            if (ReminderPolicy.leadDaysBefore(preferences.current(), channel) == null) {
                return SystemPostResult.SkippedDisabled
            }
            val manager =
                context.getSystemService(NotificationManager::class.java)
                    ?: return SystemPostResult.SkippedPermission
            val notification =
                Notification
                    .Builder(context, channel.systemId)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .apply { contentIntent(notificationId, sharedExpenseId)?.let(::setContentIntent) }
                    .build()
            manager.notify(notificationId, notification)
            return SystemPostResult.Posted(channel)
        }

        override fun cancel(channel: SystemNotificationChannel) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.activeNotifications
                .filter { it.notification.channelId == channel.systemId }
                .forEach { manager.cancel(it.tag, it.id) }
        }

        private fun contentIntent(
            notificationId: Int,
            sharedExpenseId: String?,
        ): PendingIntent? {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
            launch.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!sharedExpenseId.isNullOrBlank()) {
                launch.putExtra(SharedExpenseNotification.EXTRA_ID, sharedExpenseId)
            }
            return PendingIntent.getActivity(
                context,
                notificationId,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
