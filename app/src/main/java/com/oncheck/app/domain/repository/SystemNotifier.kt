package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.SystemNotificationChannel

sealed interface SystemPostResult {
    data class Posted(
        val channel: SystemNotificationChannel,
    ) : SystemPostResult

    data object SkippedNoChannel : SystemPostResult

    data object SkippedPermission : SystemPostResult

    data object SkippedDisabled : SystemPostResult
}

/** Publicação no canal do sistema. M6.23 chama [post]; este branch não agenda. */
interface SystemNotifier {
    suspend fun post(
        type: NotificationType,
        notificationId: Int,
        title: String,
        body: String,
        sharedExpenseId: String? = null,
    ): SystemPostResult

    fun cancel(channel: SystemNotificationChannel)
}
