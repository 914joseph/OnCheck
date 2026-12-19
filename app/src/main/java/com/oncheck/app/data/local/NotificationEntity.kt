package com.oncheck.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.NotificationReference
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.NotificationType

@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["eventKey"], unique = true),
        Index(value = ["createdAt"]),
    ],
)
data class NotificationEntity(
    @PrimaryKey val id: String,
    val type: NotificationType,
    val title: String,
    val body: String,
    val readAt: Long?,
    val createdAt: Long,
    val referenceType: NotificationReferenceType,
    val referenceId: String?,
    val eventKey: String,
    val audienceUserId: String? = null,
) {
    fun toDomain() =
        AppNotification(
            id = id,
            type = type,
            title = title,
            body = body,
            createdAt = createdAt,
            readAt = readAt,
            reference = NotificationReference(type = referenceType, id = referenceId),
            eventKey = eventKey,
            audienceUserId = audienceUserId,
        )

    companion object {
        fun fromDomain(notification: AppNotification) =
            NotificationEntity(
                id = notification.id,
                type = notification.type,
                title = notification.title,
                body = notification.body,
                readAt = notification.readAt,
                createdAt = notification.createdAt,
                referenceType = notification.reference.type,
                referenceId = notification.reference.id,
                eventKey = notification.eventKey,
                audienceUserId = notification.audienceUserId,
            )
    }
}
