package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus

@Entity(
    tableName = "family_members",
    foreignKeys = [
        ForeignKey(
            entity = FamilyEntity::class,
            parentColumns = ["id"],
            childColumns = ["familyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["familyId", "userId"], unique = true),
        Index("userId"),
    ],
)
data class FamilyMemberEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val userId: String,
    val role: FamilyRole,
    val status: MemberStatus,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        FamilyMember(
            id = id,
            familyId = familyId,
            userId = userId,
            role = role,
            status = status,
        )

    companion object {
        fun fromDomain(
            member: FamilyMember,
            now: Long,
        ) = FamilyMemberEntity(
            id = member.id,
            familyId = member.familyId,
            userId = member.userId,
            role = member.role,
            status = member.status,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
        )
    }
}
