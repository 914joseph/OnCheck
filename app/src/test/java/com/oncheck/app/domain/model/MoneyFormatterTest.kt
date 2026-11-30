package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class MoneyFormatterTest {
    @Test
    fun `format shows the pt-BR currency`() {
        assertEquals("R$ 1.234,56", MoneyFormatter.format(123456))
        assertEquals("R$ 0,05", MoneyFormatter.format(5))
        assertEquals("R$ 0,00", MoneyFormatter.format(0))
    }

    @Test
    fun `format groups every three integer digits`() {
        assertEquals("R$ 1.234.567,89", MoneyFormatter.format(123456789))
        assertEquals("R$ 92.233.720.368.547.758,07", MoneyFormatter.format(Long.MAX_VALUE))
    }

    @Test
    fun `formatPlain drops the currency symbol`() {
        assertEquals("1.234,56", MoneyFormatter.formatPlain(123456))
        assertEquals("5,00", MoneyFormatter.formatPlain(500))
    }

    @Test
    fun `parseToCents takes the comma as decimal separator`() {
        assertEquals(1234L, MoneyFormatter.parseToCents("12,34"))
        assertEquals(1234L, MoneyFormatter.parseToCents("R$ 12,34"))
    }

    @Test
    fun `parseToCents takes a lone dot as decimal separator`() {
        assertEquals(1234L, MoneyFormatter.parseToCents("12.34"))
    }

    @Test
    fun `parseToCents takes the dots as thousands separators when there is a comma`() {
        assertEquals(123456L, MoneyFormatter.parseToCents("1.234,56"))
        assertEquals(123456789L, MoneyFormatter.parseToCents("1.234.567,89"))
    }

    @Test
    fun `parseToCents reads whole reais when there is no separator`() {
        assertEquals(1200L, MoneyFormatter.parseToCents("12"))
    }

    @Test
    fun `parseToCents rounds half up past two decimal places`() {
        assertEquals(1235L, MoneyFormatter.parseToCents("12.345"))
        assertEquals(1235L, MoneyFormatter.parseToCents("12,345"))
        assertEquals(123457L, MoneyFormatter.parseToCents("1.234,567"))
    }

    @Test
    fun `parseToCents ignores spaces and the non-breaking space`() {
        assertEquals(1234L, MoneyFormatter.parseToCents(" 12,34 "))
        assertEquals(123456L, MoneyFormatter.parseToCents("R$\u00A01.234,56"))
    }

    @Test
    fun `parseToCents returns null for empty negative or invalid input`() {
        assertNull(MoneyFormatter.parseToCents(""))
        assertNull(MoneyFormatter.parseToCents("-5"))
        assertNull(MoneyFormatter.parseToCents("abc"))
    }

    @Test
    fun `parseToCents returns null when the separators do not form a number`() {
        assertNull(MoneyFormatter.parseToCents("+5"))
        assertNull(MoneyFormatter.parseToCents("12.3.4"))
        assertNull(MoneyFormatter.parseToCents("12,3,4"))
        assertNull(MoneyFormatter.parseToCents("R$"))
        assertNull(MoneyFormatter.parseToCents("1.23,45"))
        assertNull(MoneyFormatter.parseToCents("1R2"))
        assertNull(MoneyFormatter.parseToCents("12R$"))
        assertNull(MoneyFormatter.parseToCents("$12"))
    }

    @Test
    fun `parseToCents reads back what formatPlain writes`() {
        listOf(0L, 5L, 999L, 1000L, 123456L, Long.MAX_VALUE).forEach { amountCents ->
            assertEquals(amountCents, MoneyFormatter.parseToCents(MoneyFormatter.formatPlain(amountCents)))
        }
    }

    @Test
    fun `centsFromText reads the formats a receipt can bring`() {
        assertEquals(4590L, MoneyFormatter.centsFromText("45,90"))
        assertEquals(4590L, MoneyFormatter.centsFromText("45.90"))
        assertEquals(4590L, MoneyFormatter.centsFromText("R$ 45,90"))
        assertEquals(123456L, MoneyFormatter.centsFromText("R$ 1.234,56"))
    }

    @Test
    fun `centsFromText returns null when it does not recognize the text`() {
        assertNull(MoneyFormatter.centsFromText(""))
        assertNull(MoneyFormatter.centsFromText("doze reais"))
    }

    @Test
    fun `centsFrom converts reais to cents`() {
        assertEquals(1234L, MoneyFormatter.centsFrom(12.34))
    }

    @Test
    fun `centsFrom rounds half up`() {
        assertEquals(1235L, MoneyFormatter.centsFrom(12.345))
        assertEquals(101L, MoneyFormatter.centsFrom(1.005))
    }

    @Test
    fun `centsFrom rejects a value that is not finite`() {
        val error =
            assertThrows(IllegalArgumentException::class.java) {
                MoneyFormatter.centsFrom(Double.NaN)
            }

        assertEquals("O valor não é um número finito.", error.message)
        assertThrows(IllegalArgumentException::class.java) { MoneyFormatter.centsFrom(Double.POSITIVE_INFINITY) }
        assertThrows(IllegalArgumentException::class.java) { MoneyFormatter.centsFrom(Double.NEGATIVE_INFINITY) }
    }
}
