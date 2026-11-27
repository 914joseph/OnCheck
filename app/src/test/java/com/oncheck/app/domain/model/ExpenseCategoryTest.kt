package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ExpenseCategoryTest {
    @Test
    fun `fromValue matches category ignoring case and whitespace`() {
        assertEquals(ExpenseCategory.ALIMENTACAO, ExpenseCategory.fromValue(" alimentacao "))
    }

    @Test
    fun `fromValue falls back to others for unknown category`() {
        assertEquals(ExpenseCategory.OUTROS, ExpenseCategory.fromValue("UNKNOWN"))
    }
}
