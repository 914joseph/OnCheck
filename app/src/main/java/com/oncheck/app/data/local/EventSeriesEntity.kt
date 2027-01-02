package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventSeries

@Entity(
    tableName = "event_series",
    foreignKeys = [
        ForeignKey(
            entity = FamilyEntity::class,
            parentColumns = ["id"],
            childColumns = ["familyId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("familyId"), Index("updatedAt")],
)
data class EventSeriesEntity(
    @PrimaryKey val id: String,
    val name: String,
    val scope: EventScope,
    val familyId: String?,
    val recurrence: EventRecurrence,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        EventSeries(
            id = id,
            name = name,
            scope = scope,
            familyId = familyId,
            recurrence = recurrence,
        )

    companion object {
        fun fromDomain(
            series: EventSeries,
            now: Long,
            syncStatus: SyncStatus = SyncStatus.LOCAL,
        ) = EventSeriesEntity(
            id = series.id,
            name = series.name,
            scope = series.scope,
            familyId = series.familyId,
            recurrence = series.recurrence,
            createdAt = now,
            updatedAt = now,
            syncStatus = syncStatus,
        )
    }
}
