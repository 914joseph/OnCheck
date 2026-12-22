package com.oncheck.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.ActiveExpenseShare

@Entity(
    tableName = "expense_share_links",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["token"], unique = true)],
)
data class ExpenseShareLinkEntity(
    @PrimaryKey val expenseId: String,
    val token: String,
    val expiresAt: Long,
    val createdAt: Long,
) {
    fun toDomain() =
        ActiveExpenseShare(
            expenseId = expenseId,
            token = token,
            expiresAt = expiresAt,
            createdAt = createdAt,
        )
}
