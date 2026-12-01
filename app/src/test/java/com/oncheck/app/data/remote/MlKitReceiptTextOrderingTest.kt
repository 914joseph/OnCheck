package com.oncheck.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class MlKitReceiptTextOrderingTest {
    @Test
    fun `sorts OCR fragments by position and joins fragments from the same row`() {
        val lines =
            listOf(
                PositionedLine("78,40", 571, 791, 825),
                PositionedLine("29,90", 593, 508, 532),
                PositionedLine("TOTAL R$", 256, 788, 822),
                PositionedLine("MERCADO EXEMPLO LTDA", 286, 243, 272),
            )

        assertEquals(
            listOf("MERCADO EXEMPLO LTDA", "29,90", "TOTAL R$ 78,40"),
            recognizedLinesInReadingOrder(lines),
        )
    }
}
