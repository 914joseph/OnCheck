package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseFilterTest {
    @Test
    fun `blank query has no like pattern and matches everything`() {
        assertNull(ExpenseSearch.likePattern(""))
        assertNull(ExpenseSearch.likePattern("   "))
        assertTrue(ExpenseSearch.matches(expense("Mercado"), ""))
    }

    @Test
    fun `like pattern wraps the term and escapes wildcards`() {
        assertEquals("%Mercado%", ExpenseSearch.likePattern(" Mercado "))
        assertEquals("%100\\%%", ExpenseSearch.likePattern("100%"))
        assertEquals("%a\\_b%", ExpenseSearch.likePattern("a_b"))
        assertEquals("%a\\\\b%", ExpenseSearch.likePattern("a\\b"))
    }

    @Test
    fun `like pattern replaces non-ascii characters so SQLite can find case variants`() {
        assertEquals("%P_O%", ExpenseSearch.likePattern("PÃO"))
        assertEquals("%A_A_%", ExpenseSearch.likePattern("AÇAÍ"))
    }

    @Test
    fun `matches searches merchant name notes and location`() {
        val merchant = expense("Mercado Central")
        val notes = expense("Padaria", notes = "Café da manhã")
        val location = expense("Loja", address = "Avenida Mercado, 10")

        assertTrue(ExpenseSearch.matches(merchant, "mercado"))
        assertTrue(ExpenseSearch.matches(notes, "café"))
        assertTrue(ExpenseSearch.matches(location, "avenida mercado"))
        assertFalse(ExpenseSearch.matches(merchant, "farmácia"))
    }

    @Test
    fun `matches ignores case in accented text`() {
        val expense = expense("Açaí do Bairro", notes = "PÃO de queijo")

        assertTrue(ExpenseSearch.matches(expense, "AÇAÍ"))
        assertTrue(ExpenseSearch.matches(expense, "pão"))
    }

    @Test
    fun `filter normalizes the query`() {
        val filter = ExpenseFilter(query = "  Mercado  ")

        assertEquals("Mercado", filter.normalizedQuery)
        assertEquals("%Mercado%", filter.likePattern)
    }

    private fun expense(
        merchant: String,
        notes: String? = null,
        address: String? = null,
    ) = Expense(
        merchantName = merchant,
        amountCents = 1_000,
        date = 0,
        category = ExpenseCategory.OUTROS,
        notes = notes,
        location = address?.let { ExpenseLocation(it) },
    )
}
