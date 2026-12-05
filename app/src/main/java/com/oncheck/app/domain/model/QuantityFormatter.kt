package com.oncheck.app.domain.model

import java.math.BigDecimal

object QuantityFormatter {
    private val QUANTITY_PATTERN = Regex("""\d+(?:[.,]\d+)?""")

    /** Aceita "6", "1,5" e "0.25". Null se vazia, inválida ou não positiva. */
    fun parse(text: String): BigDecimal? {
        val compact = text.trim()
        if (!QUANTITY_PATTERN.matches(compact)) return null
        return compact
            .replace(',', '.')
            .toBigDecimalOrNull()
            ?.takeIf { it.signum() > 0 }
    }

    /** 1.50 -> "1,5"; 6 -> "6". */
    fun format(quantity: BigDecimal): String =
        quantity
            .stripTrailingZeros()
            .toPlainString()
            .replace('.', ',')
}
