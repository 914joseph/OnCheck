package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.Family

@Entity(
    tableName = "families",
    indices = [Index("creatorId"), Index("updatedAt")],
)
data class FamilyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val photoPath: String?,
    val creatorId: String,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        Family(
            id = id,
            name = name,
            photoPath = photoPath,
            creatorId = creatorId,
        )

    companion object {
        fun fromDomain(
            family: Family,
            now: Long,
        ) = FamilyEntity(
            id = family.id,
            name = family.name,
            photoPath = family.photoPath,
            creatorId = family.creatorId,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
        )
    }
}
