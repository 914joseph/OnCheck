package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class DashboardCalculatorTest {
    private val zone = ZoneId.of("America/Sao_Paulo")

    @Test
    fun `summarize totals the selected month and the previous month`() {
        val expenses =
            listOf(
                expense("dec-1", LocalDate.of(2026, 12, 1), 1_000L),
                expense("dec-2", LocalDate.of(2026, 12, 15), 2_500L),
                expense("nov-1", LocalDate.of(2026, 11, 30), 500L),
                expense("oct-1", LocalDate.of(2026, 10, 31), 9_999L),
            )

        val summary = DashboardCalculator.summarize(expenses, YearMonth.of(2026, 12), zone)

        assertEquals(3_500L, summary.totalCents)
        assertEquals(500L, summary.previousMonthTotalCents)
        assertEquals(3_000L, summary.differenceCents)
        assertEquals(6.0, summary.changePercent!!, 0.0001)
    }

    @Test
    fun `summarize returns zeros when there are no expenses`() {
        val summary = DashboardCalculator.summarize(emptyList(), YearMonth.of(2026, 12), zone)

        assertEquals(0L, summary.totalCents)
        assertEquals(0L, summary.previousMonthTotalCents)
        assertEquals(0L, summary.differenceCents)
        assertNull(summary.changePercent)
    }

    @Test
    fun `changePercent is null when the previous month is empty`() {
        val expenses = listOf(expense("dec-1", LocalDate.of(2026, 12, 1), 1_000L))

        val summary = DashboardCalculator.summarize(expenses, YearMonth.of(2026, 12), zone)

        assertEquals(1_000L, summary.totalCents)
        assertEquals(0L, summary.previousMonthTotalCents)
        assertNull(summary.changePercent)
    }

    @Test
    fun `changePercent is negative when the selected month is lower`() {
        val expenses =
            listOf(
                expense("dec-1", LocalDate.of(2026, 12, 1), 500L),
                expense("nov-1", LocalDate.of(2026, 11, 30), 1_000L),
            )

        val summary = DashboardCalculator.summarize(expenses, YearMonth.of(2026, 12), zone)

        assertEquals(-500L, summary.differenceCents)
        assertEquals(-0.5, summary.changePercent!!, 0.0001)
    }

    @Test
    fun `summarize uses the informed time zone at the month boundary`() {
        val expense =
            Expense(
                id = "boundary",
                merchantName = "Mercado",
                amountCents = 1_000L,
                date =
                    LocalDate
                        .of(2026, 12, 1)
                        .atStartOfDay(ZoneId.of("UTC"))
                        .toInstant()
                        .toEpochMilli(),
                category = ExpenseCategory.ALIMENTACAO,
            )

        val utcSummary =
            DashboardCalculator.summarize(listOf(expense), YearMonth.of(2026, 12), ZoneId.of("UTC"))
        val saoPauloSummary =
            DashboardCalculator.summarize(listOf(expense), YearMonth.of(2026, 12), zone)

        assertEquals(1_000L, utcSummary.totalCents)
        assertEquals(0L, utcSummary.previousMonthTotalCents)
        assertEquals(0L, saoPauloSummary.totalCents)
        assertEquals(1_000L, saoPauloSummary.previousMonthTotalCents)
    }

    private fun expense(
        id: String,
        date: LocalDate,
        amountCents: Long,
    ) = Expense(
        id = id,
        merchantName = "Mercado $id",
        amountCents = amountCents,
        date = date.atStartOfDay(zone).toInstant().toEpochMilli(),
        category = ExpenseCategory.ALIMENTACAO,
    )
}
