package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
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

    @Test
    fun `categoryTotals groups, sorts and calculates percentages`() {
        val expenses =
            listOf(
                expense("food", LocalDate.of(2026, 12, 1), 1_000L, ExpenseCategory.ALIMENTACAO),
                expense("transport", LocalDate.of(2026, 12, 2), 3_000L, ExpenseCategory.TRANSPORTE),
                expense("leisure", LocalDate.of(2026, 12, 3), 2_000L, ExpenseCategory.LAZER),
                expense("november", LocalDate.of(2026, 11, 30), 9_000L, ExpenseCategory.CASA),
            )

        val totals = DashboardCalculator.categoryTotals(expenses, YearMonth.of(2026, 12), zone)

        assertEquals(
            listOf(ExpenseCategory.TRANSPORTE, ExpenseCategory.LAZER, ExpenseCategory.ALIMENTACAO),
            totals.map { it.category },
        )
        assertEquals(listOf(3_000L, 2_000L, 1_000L), totals.map { it.amountCents })
        assertEquals(0.5, totals[0].percentage, 0.0001)
        assertEquals(0.3333, totals[1].percentage, 0.0001)
        assertEquals(0.1667, totals[2].percentage, 0.0001)
        assertEquals(1.0, totals.sumOf { it.percentage }, 0.0001)
    }

    @Test
    fun `categoryTotals returns an empty list when the month has no expenses`() {
        val expenses = listOf(expense("november", LocalDate.of(2026, 11, 30), 1_000L))

        assertTrue(DashboardCalculator.categoryTotals(emptyList(), YearMonth.of(2026, 12), zone).isEmpty())
        assertTrue(DashboardCalculator.categoryTotals(expenses, YearMonth.of(2026, 12), zone).isEmpty())
    }

    @Test
    fun `categoryTotals breaks amount ties by category label`() {
        val expenses =
            listOf(
                expense("transport", LocalDate.of(2026, 12, 1), 1_000L, ExpenseCategory.TRANSPORTE),
                expense("home", LocalDate.of(2026, 12, 2), 1_000L, ExpenseCategory.CASA),
            )

        val totals = DashboardCalculator.categoryTotals(expenses, YearMonth.of(2026, 12), zone)

        assertEquals(
            listOf(ExpenseCategory.CASA, ExpenseCategory.TRANSPORTE),
            totals.map { it.category },
        )
    }

    @Test
    fun `expensesInMonth keeps only expenses of the selected month`() {
        val december = expense("dec", LocalDate.of(2026, 12, 1), 1_000L)
        val november = expense("nov", LocalDate.of(2026, 11, 30), 2_000L)

        val filtered = DashboardCalculator.expensesInMonth(listOf(november, december), YearMonth.of(2026, 12), zone)

        assertEquals(listOf(december), filtered)
    }

    @Test
    fun `summarize puts the last minute and the first minute in the correct months`() {
        val lastMinute =
            expenseAt(
                id = "last-minute",
                epochMillis =
                    LocalDate
                        .of(2026, 12, 31)
                        .atTime(LocalTime.of(23, 59))
                        .atZone(zone)
                        .toInstant()
                        .toEpochMilli(),
                amountCents = 1_000L,
            )
        val firstMinute =
            expenseAt(
                id = "first-minute",
                epochMillis =
                    LocalDate
                        .of(2027, 1, 1)
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli(),
                amountCents = 2_000L,
            )

        val december =
            DashboardCalculator.summarize(listOf(lastMinute, firstMinute), YearMonth.of(2026, 12), zone)
        val january =
            DashboardCalculator.summarize(listOf(lastMinute, firstMinute), YearMonth.of(2027, 1), zone)

        assertEquals(1_000L, december.totalCents)
        assertEquals(0L, december.previousMonthTotalCents)
        assertEquals(2_000L, january.totalCents)
        assertEquals(1_000L, january.previousMonthTotalCents)
    }

    @Test
    fun `the month total counts each expense once by its date`() {
        val expense = expense("ligada", LocalDate.of(2026, 12, 10), 1_250L)

        val summary = DashboardCalculator.summarize(listOf(expense), YearMonth.of(2026, 12), zone)

        assertEquals(1_250L, summary.totalCents)
        assertEquals(1_250L, EventRules.monthTotalCents(listOf(expense), emptyList()))
    }

    @Test
    fun `empty month has no total and no categories`() {
        val summary = DashboardCalculator.summarize(emptyList(), YearMonth.of(2026, 12), zone)
        val totals = DashboardCalculator.categoryTotals(emptyList(), YearMonth.of(2026, 12), zone)

        assertEquals(0L, summary.totalCents)
        assertNull(summary.changePercent)
        assertTrue(totals.isEmpty())
    }

    private fun expense(
        id: String,
        date: LocalDate,
        amountCents: Long,
        category: ExpenseCategory = ExpenseCategory.ALIMENTACAO,
    ) = expenseAt(
        id = id,
        epochMillis = date.atStartOfDay(zone).toInstant().toEpochMilli(),
        amountCents = amountCents,
        category = category,
    )

    private fun expenseAt(
        id: String,
        epochMillis: Long,
        amountCents: Long,
        category: ExpenseCategory = ExpenseCategory.ALIMENTACAO,
    ) = Expense(
        id = id,
        merchantName = "Mercado $id",
        amountCents = amountCents,
        date = epochMillis,
        category = category,
    )
}
