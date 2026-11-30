package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val merchantName: String,
    val amountCents: Long,
    val date: Long,
    @ColumnInfo(name = "category") val categoryId: String,
    val notes: String?,
) {
    fun toDomain(category: ExpenseCategory) =
        Expense(
            id = id,
            merchantName = merchantName,
            amountCents = amountCents,
            date = date,
            category = category,
            notes = notes,
        )

    companion object {
        fun fromDomain(expense: Expense) =
            ExpenseEntity(
                id = expense.id,
                merchantName = expense.merchantName,
                amountCents = expense.amountCents,
                date = expense.date,
                categoryId = expense.category.id,
                notes = expense.notes,
            )
    }
}
