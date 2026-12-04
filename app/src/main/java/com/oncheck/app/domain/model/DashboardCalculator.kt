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
            val expenseMonth =
                YearMonth.from(
                    Instant
                        .ofEpochMilli(expense.date)
                        .atZone(zoneId)
                        .toLocalDate(),
                )
            when (expenseMonth) {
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
}
