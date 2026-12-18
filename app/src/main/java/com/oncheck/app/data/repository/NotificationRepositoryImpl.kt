package com.oncheck.app.data.repository

import com.oncheck.app.data.local.NotificationDao
import com.oncheck.app.data.local.NotificationEntity
import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject

class NotificationRepositoryImpl
    @Inject
    constructor(
        private val notificationDao: NotificationDao,
    ) : NotificationRepository {
        override fun observeNotifications(): Flow<List<AppNotification>> =
            notificationDao.observeAll().map { notifications -> notifications.map(NotificationEntity::toDomain) }

        override fun observeUnreadCount(): Flow<Int> = notificationDao.observeUnreadCount()

        override suspend fun markAsRead(
            id: String,
            at: Long,
        ) {
            notificationDao.markRead(id, at)
        }

        override suspend fun markAllAsRead(at: Long) {
            notificationDao.markAllRead(at)
        }

        override suspend fun remove(id: String) {
            notificationDao.deleteById(id)
        }

        override suspend fun restore(notification: AppNotification) {
            validate(notification)
            notificationDao.insert(NotificationEntity.fromDomain(notification))
        }

        override suspend fun clearAll() {
            notificationDao.clearAll()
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

        private companion object {
            const val SYNC_FAILURE_EVENT_KEY = "sync-failure"
            const val SYNC_FAILURE_TITLE = "Não foi possível sincronizar"
        }
    }
