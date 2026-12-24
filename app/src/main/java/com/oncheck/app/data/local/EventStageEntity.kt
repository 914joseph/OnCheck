package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.EventStageStatus

@Entity(
    tableName = "event_stages",
    foreignKeys = [
        ForeignKey(
            entity = EventEditionEntity::class,
            parentColumns = ["id"],
            childColumns = ["editionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SharedExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["sharedExpenseId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("editionId"), Index("sharedExpenseId"), Index("updatedAt")],
)
data class EventStageEntity(
    @PrimaryKey val id: String,
    val editionId: String,
    val name: String,
    val plannedAmountCents: Long,
    val dueAt: Long,
    val status: EventStageStatus,
    val sharedExpenseId: String? = null,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        EventStage(
            id = id,
            editionId = editionId,
            name = name,
            plannedAmountCents = plannedAmountCents,
            dueAt = dueAt,
            status = status,
            sharedExpenseId = sharedExpenseId,
        )

    companion object {
        fun fromDomain(
            stage: EventStage,
            now: Long,
            syncStatus: SyncStatus = SyncStatus.LOCAL,
        ) = EventStageEntity(
            id = stage.id,
            editionId = stage.editionId,
            name = stage.name,
            plannedAmountCents = stage.plannedAmountCents,
            dueAt = stage.dueAt,
            status = stage.status,
            sharedExpenseId = stage.sharedExpenseId,
            createdAt = now,
            updatedAt = now,
            syncStatus = syncStatus,
        )
    }
}
