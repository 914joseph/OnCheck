package com.oncheck.app.ui.screens.review

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ExpenseFormValidatorTest {
    private val zone = ZoneId.of("America/Sao_Paulo")

    @Test
    fun `validate rejects a blank merchant name`() {
        val result =
            ExpenseFormValidator.validate(
                ExpenseFormState(merchantName = "   ", amount = "12,50", date = "2026-12-01"),
                zone,
            )

        assertEquals(ExpenseFormResult.Invalid("Informe o nome do estabelecimento."), result)
    }

    @Test
    fun `validate rejects invalid zero and negative amounts`() {
        listOf("abc", "0", "0,00", "-5").forEach { amount ->
            val result =
                ExpenseFormValidator.validate(
                    ExpenseFormState(merchantName = "Mercado", amount = amount, date = "2026-12-01"),
                    zone,
                )

            assertEquals(ExpenseFormResult.Invalid("Informe um valor válido."), result)
        }
    }

    @Test
    fun `validate rejects an invalid ISO date`() {
        val result =
            ExpenseFormValidator.validate(
                ExpenseFormState(merchantName = "Mercado", amount = "12,50", date = "2026-02-30"),
                zone,
            )

        assertEquals(ExpenseFormResult.Invalid("Informe uma data válida no formato AAAA-MM-DD."), result)
    }

    @Test
    fun `validate returns normalized values for a valid form`() {
        val form =
            ExpenseFormState(
                merchantName = "  Mercado  ",
                amount = "12,50",
                date = "2026-12-01",
                category = ExpenseCategory.ALIMENTACAO,
                notes = "  Compra semanal  ",
            )
        val expectedDate =
            LocalDate
                .parse(form.date)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

        val result = ExpenseFormValidator.validate(form, zone)

        assertEquals(
            ExpenseFormResult.Valid(
                merchantName = "Mercado",
                amountCents = 1250,
                date = expectedDate,
                category = ExpenseCategory.ALIMENTACAO,
                notes = "Compra semanal",
            ),
            result,
        )
    }

    @Test
    fun `validate converts blank notes to null`() {
        val result =
            ExpenseFormValidator.validate(
                ExpenseFormState(merchantName = "Mercado", amount = "12,50", date = "2026-12-01", notes = "  "),
                zone,
            )

        assertNull((result as ExpenseFormResult.Valid).notes)
    }

    @Test
    fun `validate preserves items without changing the total`() {
        val items =
            listOf(
                ExpenseItem(name = "Pão", quantity = BigDecimal("6"), unitPriceCents = 125),
                ExpenseItem(name = "Café", quantity = BigDecimal("1.5"), unitPriceCents = 700),
            )
        val form =
            ExpenseFormState(
                merchantName = "Mercado",
                amount = "12,50",
                date = "2026-12-01",
                items = items,
            )

        val result = ExpenseFormValidator.validate(form, zone) as ExpenseFormResult.Valid

        assertEquals(1250L, result.amountCents)
        assertEquals(items, result.items)
        assertEquals(1800L, ExpenseItem.totalCents(result.items))
    }

    @Test
    fun `validate accepts a form without items`() {
        val result =
            ExpenseFormValidator.validate(
                ExpenseFormState(merchantName = "Mercado", amount = "12,50", date = "2026-12-01"),
                zone,
            ) as ExpenseFormResult.Valid

        assertEquals(emptyList<ExpenseItem>(), result.items)
    }

    @Test
    fun `validate converts date to midnight in the selected zone`() {
        val form = ExpenseFormState(merchantName = "Mercado", amount = "1,00", date = "2026-12-01")

        val result = ExpenseFormValidator.validate(form, zone) as ExpenseFormResult.Valid

        assertEquals(
            Instant.parse("2026-12-01T03:00:00Z").toEpochMilli(),
            result.date,
        )
    }
}
