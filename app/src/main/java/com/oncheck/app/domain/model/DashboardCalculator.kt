package com.oncheck.app.domain.model

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class MonthSummary(
    val month: YearMonth,
    val totalCents: Long,
    val previousMonthTotalCents: Long,
) {
    val differenceCents: Long get() = totalCents - previousMonthTotalCents

    val changePercent: Double?
        get() = if (previousMonthTotalCents == 0L) null else differenceCents.toDouble() / previousMonthTotalCents
}

data class CategoryTotal(
    val category: ExpenseCategory,
    val amountCents: Long,
    val percentage: Double,
)

object DashboardCalculator {
    fun summarize(
        expenses: List<Expense>,
        month: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): MonthSummary {
        val previousMonth = month.minusMonths(1)
        var totalCents = 0L
        var previousMonthTotalCents = 0L

        expenses.forEach { expense ->
            when (monthOf(expense, zoneId)) {
                month -> totalCents += expense.amountCents
                previousMonth -> previousMonthTotalCents += expense.amountCents
            }
        }

        return MonthSummary(
            month = month,
            totalCents = totalCents,
            previousMonthTotalCents = previousMonthTotalCents,
        )
    }

    fun expensesInMonth(
        expenses: List<Expense>,
        month: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<Expense> = expenses.filter { monthOf(it, zoneId) == month }

    fun categoryTotals(
        expenses: List<Expense>,
        month: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<CategoryTotal> {
        val totalsByCategory = linkedMapOf<String, Pair<ExpenseCategory, Long>>()
        var monthTotalCents = 0L

        expenses.forEach { expense ->
            if (monthOf(expense, zoneId) == month) {
                monthTotalCents += expense.amountCents
                val current = totalsByCategory[expense.category.id]
                totalsByCategory[expense.category.id] =
                    expense.category to ((current?.second ?: 0L) + expense.amountCents)
            }
        }

        if (monthTotalCents == 0L) return emptyList()

        return totalsByCategory.values
            .map { (category, amountCents) ->
                CategoryTotal(
                    category = category,
                    amountCents = amountCents,
                    percentage = amountCents.toDouble() / monthTotalCents,
                )
            }.sortedWith(
                compareByDescending<CategoryTotal> { it.amountCents }
                    .thenBy { it.category.label },
            )
    }

    private fun monthOf(
        expense: Expense,
        zoneId: ZoneId,
    ): YearMonth =
        YearMonth.from(
            Instant
                .ofEpochMilli(expense.date)
                .atZone(zoneId)
                .toLocalDate(),
        )
}
