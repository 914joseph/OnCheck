package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class MonthlyLimitRulesTest {
    private val zone = ZoneId.of("America/Sao_Paulo")
    private val december = YearMonth.of(2026, 12)
    private val food = ExpenseCategory(id = "ALIMENTACAO", label = "Alimentação", isDefault = true)
    private val transport = ExpenseCategory(id = "TRANSPORTE", label = "Transporte", isDefault = true)

    @Test
    fun `warnings stay empty without a limit and report how much passed`() {
        val spent = listOf(expense(150))
        assertTrue(MonthlyLimitRules.warnings(emptyList(), spent, december, zoneId = zone).isEmpty())
        assertTrue(
            MonthlyLimitRules.warnings(listOf(limit(100)), listOf(expense(80)), december, zoneId = zone).isEmpty(),
        )
        assertTrue(
            MonthlyLimitRules.warnings(listOf(limit(100)), listOf(expense(100)), december, zoneId = zone).isEmpty(),
        )
        assertEquals(
            listOf(MonthlyLimitWarning(categoryId = "ALIMENTACAO", overageCents = 50)),
            MonthlyLimitRules.warnings(listOf(limit(100)), spent, december, zoneId = zone),
        )
        assertEquals(
            listOf(MonthlyLimitWarning(categoryId = "ALIMENTACAO", overageCents = 1)),
            MonthlyLimitRules.warnings(listOf(limit(0)), listOf(expense(1)), december, zoneId = zone),
        )
        assertEquals(
            listOf(MonthlyLimitWarning(categoryId = "ALIMENTACAO", overageCents = 10)),
            MonthlyLimitRules.warnings(
                listOf(limit(30), limit(30, categoryId = "TRANSPORTE")),
                listOf(expense(40), expense(10, category = transport, id = "taxi")),
                december,
                zoneId = zone,
            ),
        )
        assertTrue(MonthlyLimitRules.canSaveDespiteLimit())
    }

    @Test
    fun `pending note adds to the month and the same id is not counted twice`() {
        val saved = expense(80, id = "mercado")
        val pending = expense(50, id = "nova")
        assertEquals(
            listOf(MonthlyLimitWarning(categoryId = "ALIMENTACAO", overageCents = 30)),
            MonthlyLimitRules.warnings(
                listOf(limit(100)),
                listOf(saved),
                december,
                pendingExpense = pending,
                zoneId = zone,
            ),
        )
        val alreadySaved = expense(50, id = "nota")
        assertEquals(
            50L,
            MonthlyLimitRules.spentCents(
                expenses = listOf(alreadySaved),
                month = december,
                categoryId = "ALIMENTACAO",
                pendingExpense = alreadySaved,
                zoneId = zone,
            ),
        )
    }

    @Test
    fun `the same expense counts once even when listed twice`() {
        val note = expense(50, id = "nota")
        assertEquals(
            50L,
            MonthlyLimitRules.spentCents(
                expenses = listOf(note, note),
                month = december,
                categoryId = "ALIMENTACAO",
                zoneId = zone,
            ),
        )
        assertEquals(
            listOf(MonthlyLimitWarning(categoryId = "ALIMENTACAO", overageCents = 10)),
            MonthlyLimitRules.warnings(
                listOf(limit(40)),
                listOf(note, note),
                december,
                zoneId = zone,
            ),
        )
    }

    @Test
    fun `contribution is not an expense so it stays out of the monthly spent`() {
        val expenses = listOf(expense(150))
        val contributions = listOf(EventContribution(editionId = "edicao", amountCents = 2_000))
        assertEquals(
            150L,
            MonthlyLimitRules.spentCents(expenses, december, "ALIMENTACAO", zoneId = zone),
        )
        assertEquals(150L, EventRules.monthTotalCents(expenses, contributions))
        assertTrue(
            MonthlyLimitRules.warnings(listOf(limit(200)), expenses, december, zoneId = zone).isEmpty(),
        )
    }

    @Test
    fun `another month and a missing expense stay out of the spent`() {
        val november =
            expense(
                80,
                id = "novembro",
                date = epoch(2026, 11, 10),
            )
        val decemberExpense = expense(40, id = "dezembro")
        assertEquals(
            40L,
            MonthlyLimitRules.spentCents(
                listOf(november, decemberExpense),
                december,
                "ALIMENTACAO",
                zoneId = zone,
            ),
        )
        assertEquals(
            0L,
            MonthlyLimitRules.spentCents(emptyList(), december, "ALIMENTACAO", zoneId = zone),
        )
    }

    private fun limit(
        amountCents: Long,
        categoryId: String = "ALIMENTACAO",
    ) = MonthlyCategoryLimit(categoryId = categoryId, amountCents = amountCents)

    private fun expense(
        amountCents: Long,
        id: String = "despesa",
        category: ExpenseCategory = food,
        date: Long = epoch(2026, 12, 10),
    ) = Expense(
        id = id,
        merchantName = "Mercado",
        amountCents = amountCents,
        date = date,
        category = category,
    )

    private fun epoch(
        year: Int,
        month: Int,
        day: Int,
    ): Long =
        LocalDateTime
            .of(year, month, day, 12, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
}
