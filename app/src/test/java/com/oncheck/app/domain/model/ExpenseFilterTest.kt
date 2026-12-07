package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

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

    @Test
    fun `month period covers the whole month in the informed zone`() {
        val zone = ZoneId.of("America/Sao_Paulo")
        val period = ExpensePeriod.Month(YearMonth.of(2026, 2))

        assertEquals(
            LocalDate
                .of(2026, 2, 1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli(),
            period.startMillis(zone),
        )
        assertEquals(
            LocalDate
                .of(2026, 3, 1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli(),
            period.endExclusiveMillis(zone),
        )
    }

    @Test
    fun `date range includes the start and the end days`() {
        val zone = ZoneId.of("America/Sao_Paulo")
        val period = ExpensePeriod.DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))

        assertEquals(
            LocalDate
                .of(2026, 12, 1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli(),
            period.startMillis(zone),
        )
        assertEquals(
            LocalDate
                .of(2027, 1, 1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli(),
            period.endExclusiveMillis(zone),
        )
    }

    @Test
    fun `date range rejects an end before the start`() {
        assertThrows(IllegalArgumentException::class.java) {
            ExpensePeriod.DateRange(LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 1))
        }
    }

    @Test
    fun `filter exposes the period boundaries and active state`() {
        val zone = ZoneId.of("America/Sao_Paulo")
        val filter =
            ExpenseFilter(
                query = " ",
                period = ExpensePeriod.Month(YearMonth.of(2026, 2)),
                zoneId = zone,
            )

        assertTrue(filter.hasActiveFilters)
        assertEquals(
            LocalDate
                .of(2026, 2, 1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli(),
            filter.startAt,
        )
        assertFalse(ExpenseFilter().hasActiveFilters)
        assertFalse(ExpenseFilter(query = "  ").hasActiveFilters)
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
