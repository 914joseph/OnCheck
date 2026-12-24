package com.oncheck.app.domain.model

import java.time.YearMonth
import java.time.ZoneId

object MonthlyLimitRules {
    fun spentCents(
        expenses: List<Expense>,
        month: YearMonth,
        categoryId: String,
        pendingExpense: Expense? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val monthExpenses = DashboardCalculator.expensesInMonth(expenses, month, zoneId)
        val unique = LinkedHashMap<String, Expense>()
        monthExpenses.forEach { expense -> unique[expense.id] = expense }
        if (pendingExpense != null && pendingExpense.id !in unique) {
            val pendingMonth =
                DashboardCalculator.expensesInMonth(listOf(pendingExpense), month, zoneId)
            if (pendingMonth.isNotEmpty()) {
                unique[pendingExpense.id] = pendingExpense
            }
        }
        return unique.values
            .filter { it.category.id == categoryId }
            .sumOf { it.amountCents }
    }

    fun warnings(
        limits: List<MonthlyCategoryLimit>,
        expenses: List<Expense>,
        month: YearMonth,
        pendingExpense: Expense? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<MonthlyLimitWarning> =
        limits.mapNotNull { limit ->
            val spent =
                spentCents(
                    expenses = expenses,
                    month = month,
                    categoryId = limit.categoryId,
                    pendingExpense = pendingExpense,
                    zoneId = zoneId,
                )
            val overage = EventRules.ceilingOverage(spent, limit.amountCents)
            if (overage > 0L) {
                MonthlyLimitWarning(categoryId = limit.categoryId, overageCents = overage)
            } else {
                null
            }
        }

    fun canSaveDespiteLimit(): Boolean = EventRules.canSaveDespiteCeiling()
}
