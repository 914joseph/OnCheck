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

    /** Cobrança de "cada um paga a sua". A mesma chave não duplica. */
    suspend fun notifyShareCharge(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        creatorName: String,
        shareCents: Long,
        dueAt: Long,
        cycleId: String,
    )

    /** Aviso ao criador quando outro membro registra o pagamento. */
    suspend fun notifySharePaid(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        payerName: String,
        paymentId: String,
    )

    /** Lembrete a quem ainda deve, na véspera do prazo. */
    suspend fun notifyShareReminder(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        shareCents: Long,
        dueAt: Long,
        cycleId: String,
    )

    /** Aviso de prazo encerrado a quem ainda deve. Chave diferente do lembrete. */
    suspend fun notifyShareOverdue(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        shareCents: Long,
        dueAt: Long,
        cycleId: String,
    )

    /** Lembrete da etapa pessoal. Visível ao visitante. A mesma chave não duplica. */
    suspend fun notifyEventStageReminder(
        seriesId: String,
        stageId: String,
        stageName: String,
        seriesName: String,
        dueAt: Long,
        leadDays: Int,
    ): Boolean

    /** Estouro de teto. A mesma chave não grava outra linha. */
    suspend fun notifyEventCeiling(
        seriesId: String,
        limitId: String,
        title: String,
        body: String,
    ): Boolean
}
