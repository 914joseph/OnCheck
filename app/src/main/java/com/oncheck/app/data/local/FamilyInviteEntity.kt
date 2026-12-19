package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.FamilyInvite
import com.oncheck.app.domain.model.InviteStatus

@Entity(
    tableName = "family_invites",
    foreignKeys = [
        ForeignKey(
            entity = FamilyEntity::class,
            parentColumns = ["id"],
            childColumns = ["familyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["code"], unique = true),
        Index("familyId"),
    ],
)
data class FamilyInviteEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val code: String,
    val expiresAt: Long,
    val createdBy: String,
    val status: InviteStatus,
    val acceptedBy: String?,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
    @ColumnInfo(defaultValue = "''") val inviterName: String = "",
) {
    fun toDomain() =
        FamilyInvite(
            id = id,
            familyId = familyId,
            code = code,
            expiresAt = expiresAt,
            createdBy = createdBy,
            status = status,
            acceptedBy = acceptedBy,
            inviterName = inviterName,
        )

    companion object {
        fun fromDomain(
            invite: FamilyInvite,
            now: Long,
        ) = FamilyInviteEntity(
            id = invite.id,
            familyId = invite.familyId,
            code = invite.code,
            expiresAt = invite.expiresAt,
            createdBy = invite.createdBy,
            status = invite.status,
            acceptedBy = invite.acceptedBy,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
            inviterName = invite.inviterName,
        )
    }
}
