package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SplitMethod

@Entity(
    tableName = "shared_expenses",
    foreignKeys = [
        ForeignKey(
            entity = FamilyEntity::class,
            parentColumns = ["id"],
            childColumns = ["familyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("familyId"), Index("updatedAt")],
)
data class SharedExpenseEntity(
    @PrimaryKey val id: String,
    val familyId: String,
    val title: String,
    val amountCents: Long,
    val recurrence: Recurrence,
    val dueDay: Int?,
    val registrationMode: RegistrationMode,
    val recordingPermission: RecordingPermission,
    val splitMethod: SplitMethod,
    val createdBy: String,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
    @ColumnInfo(defaultValue = "ACTIVE") val recurrenceStatus: RecurrenceStatus = RecurrenceStatus.ACTIVE,
) {
    fun toDomain() =
        SharedExpense(
            id = id,
            familyId = familyId,
            title = title,
            amountCents = amountCents,
            recurrence = recurrence,
            dueDay = dueDay,
            registrationMode = registrationMode,
            recordingPermission = recordingPermission,
            splitMethod = splitMethod,
            createdBy = createdBy,
            recurrenceStatus = recurrenceStatus,
        )

    companion object {
        fun fromDomain(
            expense: SharedExpense,
            now: Long,
        ) = SharedExpenseEntity(
            id = expense.id,
            familyId = expense.familyId,
            title = expense.title,
            amountCents = expense.amountCents,
            recurrence = expense.recurrence,
            dueDay = expense.dueDay,
            registrationMode = expense.registrationMode,
            recordingPermission = expense.recordingPermission,
            splitMethod = expense.splitMethod,
            createdBy = expense.createdBy,
            createdAt = now,
            recurrenceStatus = expense.recurrenceStatus,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
        )
    }
}
