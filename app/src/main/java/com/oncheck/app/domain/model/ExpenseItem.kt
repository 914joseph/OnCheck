package com.oncheck.app.domain.model

import java.io.Serializable
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

data class ExpenseItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val quantity: BigDecimal,
    val unitPriceCents: Long,
) : Serializable {
    init {
        require(name.isNotBlank()) { "O nome do item é obrigatório." }
        require(quantity.signum() > 0) { "A quantidade deve ser maior que zero." }
        require(unitPriceCents > 0) { "O valor unitário deve ser maior que zero." }
    }

    val subtotalCents: Long
        get() =
            quantity
                .multiply(BigDecimal.valueOf(unitPriceCents))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()

    companion object {
        fun totalCents(items: List<ExpenseItem>): Long = items.sumOf(ExpenseItem::subtotalCents)
    }
}
