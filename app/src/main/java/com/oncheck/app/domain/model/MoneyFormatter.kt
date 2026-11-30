package com.oncheck.app.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

object MoneyFormatter {
    private const val CURRENCY_PREFIX = "R$ "
    private const val CENTS_SCALE = 2

    /** 123456 -> "R$ 1.234,56" */
    fun format(amountCents: Long): String = CURRENCY_PREFIX + formatPlain(amountCents)

    /** 123456 -> "1.234,56", sem símbolo, para os campos do formulário. */
    fun formatPlain(amountCents: Long): String {
        val absolute = BigDecimal.valueOf(amountCents, CENTS_SCALE).abs()
        val (integerDigits, decimalDigits) = absolute.toPlainString().split('.')
        val sign = if (amountCents < 0) "-" else ""
        val digitGroups = integerDigits.reversed().chunked(3)
        val groupedInteger = digitGroups.joinToString(".").reversed()

        return "$sign$groupedInteger,$decimalDigits"
    }

    /** Entrada do usuário. Null se vazia, inválida ou negativa. */
    fun parseToCents(input: String): Long? = centsFromText(input)

    /** Número que chegou como texto: "45.90", "45,90", "R$ 45,90". Null se não reconhecer. */
    fun centsFromText(text: String): Long? {
        val digits = text.filterNot { it == 'R' || it == '$' || it.isWhitespace() }
        val isRecognizable = digits.all { it in '0'..'9' || it == '.' || it == ',' }
        if (!isRecognizable) return null

        val decimal = if (',' in digits) digits.replace(".", "").replace(',', '.') else digits
        val reais = decimal.toBigDecimalOrNull() ?: return null

        return runCatching { reais.toCents() }.getOrNull()
    }

    /** Número que chegou como Double. Lança IllegalArgumentException se não for finito. */
    fun centsFrom(value: Double): Long {
        require(value.isFinite()) { "O valor não é um número finito." }

        // valueOf passa pelo decimal mais curto do Double (12.345), não pela sua soma binária exata.
        return BigDecimal.valueOf(value).toCents()
    }

    private fun BigDecimal.toCents(): Long =
        movePointRight(CENTS_SCALE)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
}
