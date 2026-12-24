package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.EventContribution

@Entity(
    tableName = "event_contributions",
    foreignKeys = [
        ForeignKey(
            entity = EventEditionEntity::class,
            parentColumns = ["id"],
            childColumns = ["editionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("editionId"), Index("updatedAt")],
)
data class EventContributionEntity(
    @PrimaryKey val id: String,
    val editionId: String,
    val amountCents: Long,
    val photoPath: String? = null,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        EventContribution(
            id = id,
            editionId = editionId,
            amountCents = amountCents,
            photoPath = photoPath,
        )

    companion object {
        fun fromDomain(
            contribution: EventContribution,
            now: Long,
            syncStatus: SyncStatus = SyncStatus.LOCAL,
        ) = EventContributionEntity(
            id = contribution.id,
            editionId = contribution.editionId,
            amountCents = contribution.amountCents,
            photoPath = contribution.photoPath,
            createdAt = now,
            updatedAt = now,
            syncStatus = syncStatus,
        )
    }
}
