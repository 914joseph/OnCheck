package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.EventEdition
import com.oncheck.app.domain.model.EventEditionStatus

@Entity(
    tableName = "event_editions",
    foreignKeys = [
        ForeignKey(
            entity = EventSeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("seriesId"), Index("updatedAt")],
)
data class EventEditionEntity(
    @PrimaryKey val id: String,
    val seriesId: String,
    val startsAt: Long,
    val endsAt: Long,
    val status: EventEditionStatus,
    val frozenPlannedCents: Long? = null,
    val frozenRaisedCents: Long? = null,
    val frozenSpentCents: Long? = null,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        EventEdition(
            id = id,
            seriesId = seriesId,
            startsAt = startsAt,
            endsAt = endsAt,
            status = status,
            frozenPlannedCents = frozenPlannedCents,
            frozenRaisedCents = frozenRaisedCents,
            frozenSpentCents = frozenSpentCents,
        )

    companion object {
        fun fromDomain(
            edition: EventEdition,
            now: Long,
            syncStatus: SyncStatus = SyncStatus.LOCAL,
        ) = EventEditionEntity(
            id = edition.id,
            seriesId = edition.seriesId,
            startsAt = edition.startsAt,
            endsAt = edition.endsAt,
            status = edition.status,
            frozenPlannedCents = edition.frozenPlannedCents,
            frozenRaisedCents = edition.frozenRaisedCents,
            frozenSpentCents = edition.frozenSpentCents,
            createdAt = now,
            updatedAt = now,
            syncStatus = syncStatus,
        )
    }
}
