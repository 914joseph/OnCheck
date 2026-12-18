package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.SharedExpenseCycle

@Entity(
    tableName = "shared_expense_cycles",
    foreignKeys = [
        ForeignKey(
            entity = SharedExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["sharedExpenseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sharedExpenseId", "competenceYear", "competenceMonth"], unique = true),
    ],
)
data class SharedExpenseCycleEntity(
    @PrimaryKey val id: String,
    val sharedExpenseId: String,
    val competenceYear: Int,
    val competenceMonth: Int,
    val dueAt: Long,
    val status: CycleStatus,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        SharedExpenseCycle(
            id = id,
            sharedExpenseId = sharedExpenseId,
            competenceYear = competenceYear,
            competenceMonth = competenceMonth,
            dueAt = dueAt,
            status = status,
        )

    companion object {
        fun fromDomain(
            cycle: SharedExpenseCycle,
            now: Long,
        ) = SharedExpenseCycleEntity(
            id = cycle.id,
            sharedExpenseId = cycle.sharedExpenseId,
            competenceYear = cycle.competenceYear,
            competenceMonth = cycle.competenceMonth,
            dueAt = cycle.dueAt,
            status = cycle.status,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
        )
    }
}
