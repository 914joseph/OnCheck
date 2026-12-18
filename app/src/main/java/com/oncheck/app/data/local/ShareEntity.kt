package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus

@Entity(
    tableName = "shares",
    foreignKeys = [
        ForeignKey(
            entity = SharedExpenseCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["cycleId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FamilyMemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["memberId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["cycleId", "memberId"], unique = true),
        Index("memberId"),
    ],
)
data class ShareEntity(
    @PrimaryKey val id: String,
    val cycleId: String,
    val memberId: String,
    val amountCents: Long,
    val status: ShareStatus,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        Share(
            id = id,
            cycleId = cycleId,
            memberId = memberId,
            amountCents = amountCents,
            status = status,
        )

    companion object {
        fun fromDomain(
            share: Share,
            now: Long,
        ) = ShareEntity(
            id = share.id,
            cycleId = share.cycleId,
            memberId = share.memberId,
            amountCents = share.amountCents,
            status = share.status,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
        )
    }
}
