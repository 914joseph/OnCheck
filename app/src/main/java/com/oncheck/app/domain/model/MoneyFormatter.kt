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

    /** Deixa só os dígitos e os interpreta como centavos. "" -> ""; "1" -> "0,01". */
    fun maskAmountInput(raw: String): String {
        val digits = raw.filter(Char::isDigit)
        if (digits.isEmpty()) return ""
        val cents = digits.toLongOrNull() ?: return ""
        return formatPlain(cents)
    }

    /** Entrada do usuário. Null se vazia, inválida ou negativa. */
    fun parseToCents(input: String): Long? = centsFromText(input)

    /** Número que chegou como texto: "45.90", "45,90", "R$ 45,90". Null se não reconhecer. */
    fun centsFromText(text: String): Long? {
        val compact = text.filterNot(Char::isWhitespace).removePrefix("R$")
        if (compact.isEmpty() || compact.any { it == 'R' || it == '$' }) return null
        if (!compact.all { it in '0'..'9' || it == '.' || it == ',' }) return null

        val commaIndex = compact.indexOf(',')
        if (commaIndex != compact.lastIndexOf(',')) return null

        val integerPart = if (commaIndex >= 0) compact.substring(0, commaIndex) else compact.substringBefore('.')
        val decimalPart = if (commaIndex >= 0) compact.substring(commaIndex + 1) else compact.substringAfter('.', "")
        val hasDecimalSeparator = commaIndex >= 0 || '.' in compact

        if (!integerPart.isValidIntegerPart(hasThousandsSeparators = commaIndex >= 0)) return null
        if (!decimalPart.all { it in '0'..'9' }) return null

        val decimal = integerPart.replace(".", "") + if (hasDecimalSeparator) ".$decimalPart" else ""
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

    private fun String.isValidIntegerPart(hasThousandsSeparators: Boolean): Boolean {
        if (!hasThousandsSeparators || '.' !in this) return all { it in '0'..'9' }

        val groups = split('.')
        return groups.first().let { it.length in 1..3 && it.all { digit -> digit in '0'..'9' } } &&
            groups.drop(1).all { group -> group.length == 3 && group.all { digit -> digit in '0'..'9' } }
    }
}
