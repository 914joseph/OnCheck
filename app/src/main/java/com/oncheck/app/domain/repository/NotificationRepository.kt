package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.remote.RemoteError
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    fun observeNotifications(): Flow<List<AppNotification>>

    fun observeUnreadCount(): Flow<Int>

    suspend fun markAsRead(
        id: String,
        at: Long = System.currentTimeMillis(),
    )

    suspend fun markAllAsRead(at: Long = System.currentTimeMillis())

    suspend fun remove(id: String)

    suspend fun restore(notification: AppNotification)

    suspend fun clearAll()

    suspend fun notifySyncFailure(error: RemoteError)

    suspend fun resolveSyncFailure()

    suspend fun notifyDeadline(
        expenseId: String,
        dueAt: Long,
        title: String,
        body: String,
    )

    /** Só [audienceUserId] vê. Não avisa a pessoa que entrou. */
    suspend fun notifyMemberJoined(
        audienceUserId: String,
        familyId: String,
        familyName: String,
        memberName: String,
        inviteId: String,
    )

    /** Só [audienceUserId] vê. Quem pagou não recebe este aviso. */
    suspend fun notifyShareDue(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        payerName: String,
        shareCents: Long,
        dueAt: Long,
        paymentId: String,
    )
}
