package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.EventLimit
import com.oncheck.app.domain.model.EventLimitKind

@Entity(
    tableName = "event_limits",
    foreignKeys = [
        ForeignKey(
            entity = EventEditionEntity::class,
            parentColumns = ["id"],
            childColumns = ["editionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("editionId"),
        Index("updatedAt"),
        Index(value = ["editionId", "kind", "categoryId"], unique = true),
    ],
)
data class EventLimitEntity(
    @PrimaryKey val id: String,
    val editionId: String,
    val kind: EventLimitKind,
    val amountCents: Long,
    val categoryId: String? = null,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        EventLimit(
            id = id,
            editionId = editionId,
            kind = kind,
            amountCents = amountCents,
            categoryId = categoryId,
        )

    companion object {
        fun fromDomain(
            limit: EventLimit,
            now: Long,
            syncStatus: SyncStatus = SyncStatus.LOCAL,
        ) = EventLimitEntity(
            id = limit.id,
            editionId = limit.editionId,
            kind = limit.kind,
            amountCents = limit.amountCents,
            categoryId = limit.categoryId,
            createdAt = now,
            updatedAt = now,
            syncStatus = syncStatus,
        )
    }
}
