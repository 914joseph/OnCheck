package com.oncheck.app.domain.receipt

import org.junit.Assert.assertEquals
import org.junit.Test

class RecognizedReceiptTextTest {
    @Test
    fun `normalizedLines trims and collapses whitespace`() {
        val receipt = RecognizedReceiptText("", listOf("  TOTAL   R$ 20,97 "))

        assertEquals(listOf("TOTAL R$ 20,97"), receipt.normalizedLines)
    }

    @Test
    fun `normalizedLines removes empty lines`() {
        val receipt = RecognizedReceiptText("", listOf("", "PADARIA", "   "))

        assertEquals(listOf("PADARIA"), receipt.normalizedLines)
    }

    @Test
    fun `normalizedLines preserves the original order`() {
        val receipt = RecognizedReceiptText("", listOf("B", "A"))

        assertEquals(listOf("B", "A"), receipt.normalizedLines)
    }

    @Test
    fun `normalizedLines preserves capitalization`() {
        val receipt = RecognizedReceiptText("", listOf("Mercado"))

        assertEquals(listOf("Mercado"), receipt.normalizedLines)
    }
}
