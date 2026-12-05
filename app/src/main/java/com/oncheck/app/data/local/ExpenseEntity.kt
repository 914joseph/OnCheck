package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExpenseSource

@Entity(tableName = "expenses", indices = [Index("ownerId", "updatedAt")])
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val merchantName: String,
    val amountCents: Long,
    val date: Long,
    @ColumnInfo(name = "category") val categoryId: String,
    val notes: String?,
    val ownerId: String? = null,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
    val receiptPhotoPath: String? = null,
    @ColumnInfo(defaultValue = "MANUAL") val source: ExpenseSource = ExpenseSource.MANUAL,
) {
    fun toDomain(
        category: ExpenseCategory,
        items: List<ExpenseItem> = emptyList(),
    ) = Expense(
        id = id,
        merchantName = merchantName,
        amountCents = amountCents,
        date = date,
        category = category,
        notes = notes,
        receiptPhotoPath = receiptPhotoPath,
        source = source,
        items = items,
    )

    companion object {
        fun fromDomain(
            expense: Expense,
            now: Long,
        ) = ExpenseEntity(
            id = expense.id,
            merchantName = expense.merchantName,
            amountCents = expense.amountCents,
            date = expense.date,
            categoryId = expense.category.id,
            notes = expense.notes,
            createdAt = now,
            updatedAt = now,
            receiptPhotoPath = expense.receiptPhotoPath,
            source = expense.source,
        )
    }
}
