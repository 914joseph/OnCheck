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
        // Dinheiro é Long em centavos: sem este limite, o subtotal transbordaria ao desenhar a lista.
        require(subtotal() <= BigDecimal.valueOf(Long.MAX_VALUE)) {
            "A quantidade e o valor unitário são grandes demais."
        }
    }

    val subtotalCents: Long
        get() = subtotal().longValueExact()

    companion object {
        fun totalCents(items: List<ExpenseItem>): Long = items.sumOf(ExpenseItem::subtotalCents)
    }

    private fun subtotal(): BigDecimal =
        quantity
            .multiply(BigDecimal.valueOf(unitPriceCents))
            .setScale(0, RoundingMode.HALF_UP)
}
