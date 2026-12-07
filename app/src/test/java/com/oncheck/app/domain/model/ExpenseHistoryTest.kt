package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

class ExpenseHistoryTest {
    private val zone = ZoneId.of("America/Sao_Paulo")

    @Test
    fun `build returns an empty list when there are no expenses`() {
        assertTrue(ExpenseHistory.build(emptyList(), zone).isEmpty())
    }

    @Test
    fun `build emits month, week and day headers before a single expense`() {
        val expense = expense("dec-4", LocalDate.of(2026, 12, 4))

        val items = ExpenseHistory.build(listOf(expense), zone)

        assertEquals(
            listOf(
                ExpenseHistoryItem.MonthHeader(YearMonth.of(2026, 12)),
                ExpenseHistoryItem.WeekHeader(1),
                ExpenseHistoryItem.DayHeader(LocalDate.of(2026, 12, 4)),
                ExpenseHistoryItem.ExpenseItem(expense),
            ),
            items,
        )
    }

    @Test
    fun `build emits one day header for expenses on the same day`() {
        val first = expense("dec-4-a", LocalDate.of(2026, 12, 4))
        val second = expense("dec-4-b", LocalDate.of(2026, 12, 4))

        val items = ExpenseHistory.build(listOf(first, second), zone)

        assertEquals(1, items.filterIsInstance<ExpenseHistoryItem.DayHeader>().size)
        assertEquals(2, items.filterIsInstance<ExpenseHistoryItem.ExpenseItem>().size)
    }

    @Test
    fun `build emits one week header and one day header per day in the same week`() {
        val monday = expense("dec-1", LocalDate.of(2026, 12, 1))
        val friday = expense("dec-4", LocalDate.of(2026, 12, 4))

        val items = ExpenseHistory.build(listOf(monday, friday), zone)

        assertEquals(1, items.filterIsInstance<ExpenseHistoryItem.WeekHeader>().size)
        assertEquals(2, items.filterIsInstance<ExpenseHistoryItem.DayHeader>().size)
    }

    @Test
    fun `build emits a new week header when the week changes inside the month`() {
        val firstWeek = expense("dec-4", LocalDate.of(2026, 12, 4))
        val secondWeek = expense("dec-10", LocalDate.of(2026, 12, 10))

        val items = ExpenseHistory.build(listOf(firstWeek, secondWeek), zone)

        assertEquals(1, items.filterIsInstance<ExpenseHistoryItem.MonthHeader>().size)
        assertEquals(2, items.filterIsInstance<ExpenseHistoryItem.WeekHeader>().size)
    }

    @Test
    fun `build numbers weeks from one inside each month`() {
        val decemberSecondWeek = expense("dec-10", LocalDate.of(2026, 12, 10))
        val decemberFirstWeek = expense("dec-4", LocalDate.of(2026, 12, 4))
        val november = expense("nov-30", LocalDate.of(2026, 11, 30))

        val items = ExpenseHistory.build(listOf(decemberFirstWeek, november, decemberSecondWeek), zone)
        val weeks = items.filterIsInstance<ExpenseHistoryItem.WeekHeader>()

        assertEquals(listOf(1, 2, 1), weeks.map { it.number })
    }

    @Test
    fun `build emits month headers in descending order`() {
        val december = expense("dec-4", LocalDate.of(2026, 12, 4))
        val november = expense("nov-15", LocalDate.of(2026, 11, 15))
        val october = expense("oct-10", LocalDate.of(2026, 10, 10))

        val items = ExpenseHistory.build(listOf(november, october, december), zone)
        val months = items.filterIsInstance<ExpenseHistoryItem.MonthHeader>().map { it.month }

        assertEquals(
            listOf(
                YearMonth.of(2026, 12),
                YearMonth.of(2026, 11),
                YearMonth.of(2026, 10),
            ),
            months,
        )
    }

    @Test
    fun `build repeats the crossing week header in both month groups`() {
        val december = expense("dec-1", LocalDate.of(2026, 12, 1))
        val november = expense("nov-30", LocalDate.of(2026, 11, 30))
        val crossingWeek = ExpenseHistoryItem.WeekHeader(1)

        val items = ExpenseHistory.build(listOf(november, december), zone)
        val weeks = items.filterIsInstance<ExpenseHistoryItem.WeekHeader>()

        assertEquals(2, weeks.size)
        assertEquals(listOf(crossingWeek, crossingWeek), weeks)
        assertEquals(
            listOf(
                ExpenseHistoryItem.MonthHeader(YearMonth.of(2026, 12)),
                crossingWeek,
                ExpenseHistoryItem.DayHeader(LocalDate.of(2026, 12, 1)),
                ExpenseHistoryItem.ExpenseItem(december),
                ExpenseHistoryItem.MonthHeader(YearMonth.of(2026, 11)),
                crossingWeek,
                ExpenseHistoryItem.DayHeader(LocalDate.of(2026, 11, 30)),
                ExpenseHistoryItem.ExpenseItem(november),
            ),
            items,
        )
    }

    @Test
    fun `build sorts out of order expenses from newest to oldest`() {
        val decemberFirst = expense("dec-1", LocalDate.of(2026, 12, 1))
        val decemberFourth = expense("dec-4", LocalDate.of(2026, 12, 4))
        val november = expense("nov-15", LocalDate.of(2026, 11, 15))

        val items = ExpenseHistory.build(listOf(decemberFirst, november, decemberFourth), zone)
        val expenses = items.filterIsInstance<ExpenseHistoryItem.ExpenseItem>().map { it.expense }

        assertEquals(listOf(decemberFourth, decemberFirst, november), expenses)
    }

    @Test
    fun `build breaks date ties by id ascending`() {
        val second = expense("b", LocalDate.of(2026, 12, 4))
        val first = expense("a", LocalDate.of(2026, 12, 4))

        val items = ExpenseHistory.build(listOf(second, first), zone)
        val expenses = items.filterIsInstance<ExpenseHistoryItem.ExpenseItem>().map { it.expense.id }

        assertEquals(listOf("a", "b"), expenses)
    }

    @Test
    fun `amount sort returns a flat list from the highest value to the lowest`() {
        val low = expense("low", LocalDate.of(2026, 12, 1), amountCents = 1_000)
        val high = expense("high", LocalDate.of(2026, 12, 2), amountCents = 5_000)
        val middle = expense("middle", LocalDate.of(2026, 12, 3), amountCents = 3_000)

        val items = ExpenseHistory.build(listOf(low, high, middle), zone, ExpenseSort.AMOUNT_DESC)

        assertEquals(listOf(high, middle, low), items.map { (it as ExpenseHistoryItem.ExpenseItem).expense })
        assertTrue(items.all { it is ExpenseHistoryItem.ExpenseItem })
    }

    @Test
    fun `amount sort breaks ties by newest date and then by id`() {
        val older = expense("a", LocalDate.of(2026, 12, 1), amountCents = 5_000)
        val newer = expense("b", LocalDate.of(2026, 12, 2), amountCents = 5_000)
        val sameDate = expense("c", LocalDate.of(2026, 12, 1), amountCents = 5_000)

        val items =
            ExpenseHistory.build(
                listOf(older, newer, sameDate),
                zone,
                ExpenseSort.AMOUNT_DESC,
            )

        assertEquals(
            listOf("b", "a", "c"),
            items.map { (it as ExpenseHistoryItem.ExpenseItem).expense.id },
        )
    }

    @Test
    fun `build uses the informed time zone to choose the month`() {
        val instant =
            LocalDate
                .of(2026, 12, 1)
                .atTime(LocalTime.of(0, 30))
                .atZone(ZoneId.of("UTC"))
                .toInstant()
                .toEpochMilli()
        val expense = expense("boundary", instant)

        val utcItems = ExpenseHistory.build(listOf(expense), ZoneId.of("UTC"))
        val saoPauloItems = ExpenseHistory.build(listOf(expense), zone)

        assertEquals(
            YearMonth.of(2026, 12),
            (utcItems.first() as ExpenseHistoryItem.MonthHeader).month,
        )
        assertEquals(
            YearMonth.of(2026, 11),
            (saoPauloItems.first() as ExpenseHistoryItem.MonthHeader).month,
        )
    }

    private fun expense(
        id: String,
        date: LocalDate,
        hour: Int = 12,
        amountCents: Long = 1_000,
    ) = expense(
        id,
        date
            .atTime(hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli(),
        amountCents,
    )

    private fun expense(
        id: String,
        epochMillis: Long,
        amountCents: Long = 1_000,
    ) = Expense(
        id = id,
        merchantName = "Mercado $id",
        amountCents = amountCents,
        date = epochMillis,
        category = ExpenseCategory.ALIMENTACAO,
    )
}
