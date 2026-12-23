package com.oncheck.app.data.repository

import com.oncheck.app.data.local.NotificationDao
import com.oncheck.app.data.local.NotificationEntity
import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.SessionManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationRepositoryImpl
    @Inject
    constructor(
        private val notificationDao: NotificationDao,
        private val sessionManager: SessionManager,
    ) : NotificationRepository {
        override fun observeNotifications(): Flow<List<AppNotification>> =
            sessionManager.session
                .flatMapLatest { session ->
                    notificationDao.observeVisible(visibleUserId(session))
                }.map { notifications -> notifications.map(NotificationEntity::toDomain) }

        override fun observeUnreadCount(): Flow<Int> =
            sessionManager.session.flatMapLatest { session ->
                notificationDao.observeUnreadCountVisible(visibleUserId(session))
            }

        override suspend fun markAsRead(
            id: String,
            at: Long,
        ) {
            notificationDao.markRead(id, at)
        }

        override suspend fun markAllAsRead(at: Long) {
            notificationDao.markAllReadVisible(sessionManager.currentUserId().orEmpty(), at)
        }

        override suspend fun remove(id: String) {
            notificationDao.deleteById(id)
        }

        override suspend fun restore(notification: AppNotification) {
            validate(notification)
            notificationDao.insert(NotificationEntity.fromDomain(notification))
        }

        override suspend fun clearAll() {
            notificationDao.clearVisible(sessionManager.currentUserId().orEmpty())
        }

        override suspend fun notifySyncFailure(error: RemoteError) {
            notificationDao.insert(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    type = NotificationType.SYNC_FAILURE,
                    title = SYNC_FAILURE_TITLE,
                    body = error.message,
                    readAt = null,
                    createdAt = System.currentTimeMillis(),
                    referenceType = NotificationReferenceType.SYNC,
                    referenceId = null,
                    eventKey = SYNC_FAILURE_EVENT_KEY,
                ),
            )
        }

        override suspend fun resolveSyncFailure() {
            notificationDao.deleteByEventKey(SYNC_FAILURE_EVENT_KEY)
        }

        override suspend fun notifyDeadline(
            expenseId: String,
            dueAt: Long,
            title: String,
            body: String,
        ) {
            require(expenseId.isNotBlank()) { "Informe a despesa do prazo." }
            require(dueAt > 0L) { "Informe um prazo válido." }
            require(title.isNotBlank()) { "Informe o título da notificação." }
            require(body.isNotBlank()) { "Informe o texto da notificação." }
            notificationDao.insert(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    type = NotificationType.DEADLINE,
                    title = title.trim(),
                    body = body.trim(),
                    readAt = null,
                    createdAt = System.currentTimeMillis(),
                    referenceType = NotificationReferenceType.EXPENSE,
                    referenceId = expenseId,
                    eventKey = "deadline:$expenseId:$dueAt",
                ),
            )
        }

        override suspend fun notifyMemberJoined(
            audienceUserId: String,
            familyId: String,
            familyName: String,
            memberName: String,
            inviteId: String,
        ) {
            require(audienceUserId.isNotBlank()) { "Informe quem recebe o aviso." }
            require(familyId.isNotBlank()) { "Família não encontrada." }
            require(familyName.isNotBlank()) { "Informe o nome da família." }
            require(inviteId.isNotBlank()) { "Informe o convite." }
            val who = memberName.trim().ifEmpty { null }
            notificationDao.insert(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    type = NotificationType.INVITE,
                    title = MEMBER_JOINED_TITLE,
                    body =
                        if (who == null) {
                            "Alguém entrou na família $familyName."
                        } else {
                            "$who entrou na família $familyName."
                        },
                    readAt = null,
                    createdAt = System.currentTimeMillis(),
                    referenceType = NotificationReferenceType.FAMILY,
                    referenceId = familyId,
                    eventKey = "family-join:$inviteId",
                    audienceUserId = audienceUserId,
                ),
            )
        }

        override suspend fun notifyShareDue(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            payerName: String,
            shareCents: Long,
            dueAt: Long,
            paymentId: String,
        ) {
            require(audienceUserId.isNotBlank()) { "Informe quem recebe o aviso." }
            require(sharedExpenseId.isNotBlank()) { "Despesa não encontrada." }
            require(expenseTitle.isNotBlank()) { "Informe o título da despesa." }
            require(shareCents >= 0) { "O valor não pode ser negativo." }
            require(dueAt > 0L) { "Informe um prazo válido." }
            require(paymentId.isNotBlank()) { "Informe o pagamento." }
            val who = payerName.trim().ifEmpty { "Alguém" }
            val due =
                Instant
                    .ofEpochMilli(dueAt)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
                    .format(DUE_DATE)
            notificationDao.insert(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    type = NotificationType.EXPENSE_ACTIVITY,
                    title = SHARE_DUE_TITLE,
                    body =
                        "$who registrou $expenseTitle, sua parte é ${MoneyFormatter.format(shareCents)}. " +
                            "Vence em $due.",
                    readAt = null,
                    createdAt = System.currentTimeMillis(),
                    referenceType = NotificationReferenceType.SHARED_EXPENSE,
                    referenceId = sharedExpenseId,
                    eventKey = "share-due:$paymentId:$audienceUserId",
                    audienceUserId = audienceUserId,
                ),
            )
        }

        override suspend fun notifyShareCharge(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            creatorName: String,
            shareCents: Long,
            dueAt: Long,
            cycleId: String,
        ) {
            requireShareNotice(audienceUserId, sharedExpenseId, expenseTitle, shareCents, dueAt)
            require(cycleId.isNotBlank()) { "Ciclo não encontrado." }
            val who = creatorName.trim().ifEmpty { "Alguém" }
            insertShared(
                audienceUserId = audienceUserId,
                sharedExpenseId = sharedExpenseId,
                type = NotificationType.EXPENSE_ACTIVITY,
                title = SHARE_CHARGE_TITLE,
                body =
                    "$who pediu $expenseTitle. Sua parte é ${MoneyFormatter.format(shareCents)}. " +
                        "Vence em ${formatDue(dueAt)}.",
                eventKey = "share-charge:$cycleId:$audienceUserId",
            )
        }

        override suspend fun notifySharePaid(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            payerName: String,
            paymentId: String,
        ) {
            require(audienceUserId.isNotBlank()) { "Informe quem recebe o aviso." }
            require(sharedExpenseId.isNotBlank()) { "Despesa não encontrada." }
            require(expenseTitle.isNotBlank()) { "Informe o título da despesa." }
            require(paymentId.isNotBlank()) { "Informe o pagamento." }
            val who = payerName.trim().ifEmpty { "Alguém" }
            insertShared(
                audienceUserId = audienceUserId,
                sharedExpenseId = sharedExpenseId,
                type = NotificationType.EXPENSE_ACTIVITY,
                title = SHARE_PAID_TITLE,
                body = "$who registrou o pagamento de $expenseTitle.",
                eventKey = "share-paid:$paymentId",
            )
        }

        override suspend fun notifyShareReminder(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            shareCents: Long,
            dueAt: Long,
            cycleId: String,
        ) {
            requireShareNotice(audienceUserId, sharedExpenseId, expenseTitle, shareCents, dueAt)
            require(cycleId.isNotBlank()) { "Ciclo não encontrado." }
            insertShared(
                audienceUserId = audienceUserId,
                sharedExpenseId = sharedExpenseId,
                type = NotificationType.DEADLINE,
                title = SHARE_REMINDER_TITLE,
                body =
                    "Sua parte em $expenseTitle é ${MoneyFormatter.format(shareCents)} e vence em " +
                        "${formatDue(dueAt)}.",
                eventKey = "share-reminder:$cycleId:$audienceUserId:$dueAt",
            )
        }

        override suspend fun notifyShareOverdue(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            shareCents: Long,
            dueAt: Long,
            cycleId: String,
        ) {
            requireShareNotice(audienceUserId, sharedExpenseId, expenseTitle, shareCents, dueAt)
            require(cycleId.isNotBlank()) { "Ciclo não encontrado." }
            insertShared(
                audienceUserId = audienceUserId,
                sharedExpenseId = sharedExpenseId,
                type = NotificationType.DEADLINE,
                title = SHARE_OVERDUE_TITLE,
                body =
                    "O prazo de $expenseTitle encerrou. Sua parte de ${MoneyFormatter.format(shareCents)} " +
                        "ainda está pendente.",
                eventKey = "share-overdue:$cycleId:$audienceUserId:$dueAt",
            )
        }

        override suspend fun notifyEventStageReminder(
            seriesId: String,
            stageId: String,
            stageName: String,
            seriesName: String,
            dueAt: Long,
            leadDays: Int,
        ): Boolean {
            require(seriesId.isNotBlank()) { "Evento não encontrado." }
            require(stageId.isNotBlank()) { "Etapa não encontrada." }
            require(stageName.isNotBlank()) { "Informe o nome da etapa." }
            require(seriesName.isNotBlank()) { "Informe o nome do evento." }
            require(dueAt > 0L) { "Informe um prazo válido." }
            val lead = leadDays.coerceAtLeast(1)
            return insertEvent(
                seriesId = seriesId,
                title = EVENT_STAGE_REMINDER_TITLE,
                body = "A etapa ${stageName.trim()} de ${seriesName.trim()} vence em ${formatDue(dueAt)}.",
                eventKey = "event-stage-reminder:$stageId:$dueAt:$lead",
            )
        }

        override suspend fun notifyEventCeiling(
            seriesId: String,
            limitId: String,
            title: String,
            body: String,
        ): Boolean {
            require(seriesId.isNotBlank()) { "Evento não encontrado." }
            require(limitId.isNotBlank()) { "Limite não encontrado." }
            require(title.isNotBlank()) { "Informe o título da notificação." }
            require(body.isNotBlank()) { "Informe o texto da notificação." }
            return insertEvent(
                seriesId = seriesId,
                title = title.trim(),
                body = body.trim(),
                eventKey = "event-ceiling:$limitId",
            )
        }

        private fun requireShareNotice(
            audienceUserId: String,
            sharedExpenseId: String,
            expenseTitle: String,
            shareCents: Long,
            dueAt: Long,
        ) {
            require(audienceUserId.isNotBlank()) { "Informe quem recebe o aviso." }
            require(sharedExpenseId.isNotBlank()) { "Despesa não encontrada." }
            require(expenseTitle.isNotBlank()) { "Informe o título da despesa." }
            require(shareCents >= 0) { "O valor não pode ser negativo." }
            require(dueAt > 0L) { "Informe um prazo válido." }
        }

        private suspend fun insertEvent(
            seriesId: String,
            title: String,
            body: String,
            eventKey: String,
        ): Boolean =
            notificationDao.insert(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    type = NotificationType.DEADLINE,
                    title = title,
                    body = body,
                    readAt = null,
                    createdAt = System.currentTimeMillis(),
                    referenceType = NotificationReferenceType.EVENT,
                    referenceId = seriesId,
                    eventKey = eventKey,
                ),
            ) != -1L

        private suspend fun insertShared(
            audienceUserId: String,
            sharedExpenseId: String,
            type: NotificationType,
            title: String,
            body: String,
            eventKey: String,
        ) {
            notificationDao.insert(
                NotificationEntity(
                    id = UUID.randomUUID().toString(),
                    type = type,
                    title = title,
                    body = body,
                    readAt = null,
                    createdAt = System.currentTimeMillis(),
                    referenceType = NotificationReferenceType.SHARED_EXPENSE,
                    referenceId = sharedExpenseId,
                    eventKey = eventKey,
                    audienceUserId = audienceUserId,
                ),
            )
        }

        private fun formatDue(dueAt: Long): String =
            Instant
                .ofEpochMilli(dueAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DUE_DATE)

        private fun validate(notification: AppNotification) {
            require(notification.title.isNotBlank()) { "Informe o título da notificação." }
            require(notification.body.isNotBlank()) { "Informe o texto da notificação." }
            require(notification.eventKey.isNotBlank()) { "Informe a chave do evento da notificação." }
            val reference = notification.reference
            if (reference.type == NotificationReferenceType.SYNC) {
                require(reference.id == null) { "A notificação de sincronização não tem id de referência." }
            } else {
                require(!reference.id.isNullOrBlank()) { "Informe a referência da notificação." }
            }
        }

        private fun visibleUserId(session: Session): String = (session as? Session.Authenticated)?.userId.orEmpty()

        private companion object {
            const val SYNC_FAILURE_EVENT_KEY = "sync-failure"
            const val SYNC_FAILURE_TITLE = "Não foi possível sincronizar"
            const val MEMBER_JOINED_TITLE = "Nova pessoa na família"
            const val SHARE_DUE_TITLE = "Sua parte na família"
            const val SHARE_CHARGE_TITLE = "Sua parte na família"
            const val SHARE_PAID_TITLE = "Pagamento na família"
            const val SHARE_REMINDER_TITLE = "Lembrete de prazo"
            const val SHARE_OVERDUE_TITLE = "Prazo encerrado"
            const val EVENT_STAGE_REMINDER_TITLE = "Lembrete de prazo"
            val DUE_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        }
    }
