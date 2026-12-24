package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.EventLink

@Entity(
    tableName = "event_links",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventEditionEntity::class,
            parentColumns = ["id"],
            childColumns = ["editionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventStageEntity::class,
            parentColumns = ["id"],
            childColumns = ["stageId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("editionId"), Index("stageId"), Index("updatedAt")],
)
data class EventLinkEntity(
    @PrimaryKey val expenseId: String,
    val editionId: String,
    val stageId: String? = null,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        EventLink(
            expenseId = expenseId,
            editionId = editionId,
            stageId = stageId,
        )

    companion object {
        fun fromDomain(
            link: EventLink,
            now: Long,
            syncStatus: SyncStatus = SyncStatus.LOCAL,
        ) = EventLinkEntity(
            expenseId = link.expenseId,
            editionId = link.editionId,
            stageId = link.stageId,
            createdAt = now,
            updatedAt = now,
            syncStatus = syncStatus,
        )
    }
}
