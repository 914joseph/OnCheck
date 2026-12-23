package com.oncheck.app.ui.screens.eventos

import org.junit.Assert.assertEquals
import org.junit.Test

class EventLimitInputTest {
    @Test
    fun `typing digits keeps the cents mask`() {
        assertEquals("0,01", maskEditedLimitInput("", "1"))
        assertEquals("0,10", maskEditedLimitInput("0,01", "0,010"))
        assertEquals("100,00", maskEditedLimitInput("10,00", "10,000"))
    }

    @Test
    fun `deleting the last digit of zero clears the field`() {
        assertEquals("", maskEditedLimitInput("0,00", "0,0"))
        assertEquals("0,00", maskEditedLimitInput("0,01", "0,0"))
    }

    @Test
    fun `deleting a digit reduces the amount`() {
        assertEquals("10,00", maskEditedLimitInput("100,00", "100,0"))
    }

    @Test
    fun `blank stays empty and invalid text is kept`() {
        assertEquals("", maskedLimitInput(""))
        assertEquals("abc", maskedLimitInput("abc"))
    }
}
