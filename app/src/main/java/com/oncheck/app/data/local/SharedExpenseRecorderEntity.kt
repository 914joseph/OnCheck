package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.SharedExpenseRecorder

@Entity(
    tableName = "shared_expense_recorders",
    foreignKeys = [
        ForeignKey(
            entity = SharedExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["sharedExpenseId"],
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
        Index(value = ["sharedExpenseId", "memberId"], unique = true),
        Index("memberId"),
    ],
)
data class SharedExpenseRecorderEntity(
    @PrimaryKey val id: String,
    val sharedExpenseId: String,
    val memberId: String,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        SharedExpenseRecorder(
            id = id,
            sharedExpenseId = sharedExpenseId,
            memberId = memberId,
        )

    companion object {
        fun fromDomain(
            recorder: SharedExpenseRecorder,
            now: Long,
        ) = SharedExpenseRecorderEntity(
            id = recorder.id,
            sharedExpenseId = recorder.sharedExpenseId,
            memberId = recorder.memberId,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
        )
    }
}
