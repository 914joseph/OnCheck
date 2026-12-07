package com.oncheck.app.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

sealed interface ExpenseHistoryItem {
    data class MonthHeader(
        val month: YearMonth,
    ) : ExpenseHistoryItem

    data class WeekHeader(
        val number: Int,
    ) : ExpenseHistoryItem

    data class DayHeader(
        val date: LocalDate,
    ) : ExpenseHistoryItem

    data class ExpenseItem(
        val expense: Expense,
    ) : ExpenseHistoryItem
}

object ExpenseHistory {
    fun build(
        expenses: List<Expense>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        sort: ExpenseSort = ExpenseSort.DATE_DESC,
    ): List<ExpenseHistoryItem> {
        if (sort == ExpenseSort.AMOUNT_DESC) {
            return expenses
                .sortedWith(
                    compareByDescending<Expense> { it.amountCents }
                        .thenByDescending { it.date }
                        .thenBy { it.id },
                ).map { expense -> ExpenseHistoryItem.ExpenseItem(expense) }
        }

        val items = mutableListOf<ExpenseHistoryItem>()
        var currentMonth: YearMonth? = null
        var currentWeekStart: LocalDate? = null
        var currentWeekNumber = 0
        var currentDay: LocalDate? = null

        expenses
            .sortedWith(compareByDescending<Expense> { it.date }.thenBy { it.id })
            .forEach { expense ->
                val date =
                    Instant
                        .ofEpochMilli(expense.date)
                        .atZone(zoneId)
                        .toLocalDate()
                val month = YearMonth.from(date)
                val weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

                if (month != currentMonth) {
                    items += ExpenseHistoryItem.MonthHeader(month)
                    currentMonth = month
                    currentWeekStart = null
                    currentWeekNumber = 0
                    currentDay = null
                }
                if (weekStart != currentWeekStart) {
                    currentWeekNumber += 1
                    items += ExpenseHistoryItem.WeekHeader(currentWeekNumber)
                    currentWeekStart = weekStart
                    currentDay = null
                }
                if (date != currentDay) {
                    items += ExpenseHistoryItem.DayHeader(date)
                    currentDay = date
                }
                items += ExpenseHistoryItem.ExpenseItem(expense)
            }

        return items
    }
}
