package com.oncheck.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.ExpenseItem
import java.math.BigDecimal

@Entity(tableName = "expense_items", indices = [Index("expenseId")])
data class ExpenseItemEntity(
    @PrimaryKey val id: String,
    val expenseId: String,
    val name: String,
    val quantity: String,
    val unitPriceCents: Long,
    val position: Int,
) {
    fun toDomain() =
        ExpenseItem(
            id = id,
            name = name,
            quantity = BigDecimal(quantity),
            unitPriceCents = unitPriceCents,
        )

    companion object {
        fun fromDomain(
            expenseId: String,
            item: ExpenseItem,
            position: Int,
        ) = ExpenseItemEntity(
            id = item.id,
            expenseId = expenseId,
            name = item.name,
            quantity = item.quantity.stripTrailingZeros().toPlainString(),
            unitPriceCents = item.unitPriceCents,
            position = position,
        )
    }
}
