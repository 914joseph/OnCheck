package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchantName: String,
    val amount: Double,
    val date: Long,
    @ColumnInfo(name = "category") val categoryId: String,
    val notes: String?,
) {
    fun toDomain(category: ExpenseCategory) =
        Expense(
            id = id,
            merchantName = merchantName,
            amount = amount,
            date = date,
            category = category,
            notes = notes,
        )

    companion object {
        fun fromDomain(expense: Expense) =
            ExpenseEntity(
                id = expense.id,
                merchantName = expense.merchantName,
                amount = expense.amount,
                date = expense.date,
                categoryId = expense.category.id,
                notes = expense.notes,
            )
    }
}
