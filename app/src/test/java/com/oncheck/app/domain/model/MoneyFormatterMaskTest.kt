package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterMaskTest {
    @Test
    fun `maskAmountInput returns empty when there is no digit`() {
        assertEquals("", MoneyFormatter.maskAmountInput(""))
        assertEquals("", MoneyFormatter.maskAmountInput("abc"))
    }

    @Test
    fun `maskAmountInput reads a single digit as one cent`() {
        assertEquals("0,01", MoneyFormatter.maskAmountInput("1"))
    }

    @Test
    fun `maskAmountInput reads the digits as cents`() {
        assertEquals("12,99", MoneyFormatter.maskAmountInput("1299"))
        assertEquals("1.234,56", MoneyFormatter.maskAmountInput("123456"))
    }

    @Test
    fun `maskAmountInput keeps the value of pasted text`() {
        assertEquals("12,50", MoneyFormatter.maskAmountInput("12,50"))
        assertEquals("1.234,56", MoneyFormatter.maskAmountInput("R$ 1.234,56"))
    }
}
