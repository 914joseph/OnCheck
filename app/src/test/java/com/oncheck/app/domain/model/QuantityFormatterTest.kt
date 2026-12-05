package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class QuantityFormatterTest {
    @Test
    fun `parses an integer quantity`() {
        assertEquals(BigDecimal("6"), QuantityFormatter.parse("6"))
    }

    @Test
    fun `parses a comma separated fraction`() {
        assertEquals(BigDecimal("1.5"), QuantityFormatter.parse("1,5"))
    }

    @Test
    fun `parses a dot separated fraction`() {
        assertEquals(BigDecimal("0.25"), QuantityFormatter.parse("0.25"))
    }

    @Test
    fun `rejects zero negative text and multiple separators`() {
        listOf("0", "-1", "abc", "1,2,3", "").forEach { text ->
            assertNull(text, QuantityFormatter.parse(text))
        }
    }

    @Test
    fun `formats without trailing zeros and with a comma`() {
        assertEquals("6", QuantityFormatter.format(BigDecimal("6.00")))
        assertEquals("1,5", QuantityFormatter.format(BigDecimal("1.50")))
        assertEquals("0,25", QuantityFormatter.format(BigDecimal("0.25")))
    }
}
