package com.oncheck.app.ui.screens.review

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.GeoPoint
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
    fun `validate saves the location of the form`() {
        val form = formWithLocation("Padaria do José")

        val result = ExpenseFormValidator.validate(form, zone) as ExpenseFormResult.Valid

        assertEquals(ExpenseFormValidator.locationOf(form), result.location)
    }

    @Test
    fun `location is null when the field is blank`() {
        val resolved = ExpenseLocation("Rua A, 10", POINT)

        assertEquals(null, locationOf(""))
        assertEquals(null, locationOf("  ", resolved))
    }

    @Test
    fun `typed location is saved trimmed and without coordinates`() {
        assertEquals(ExpenseLocation("Padaria do José"), locationOf("Padaria do José"))
        assertEquals(ExpenseLocation("Padaria do José"), locationOf(" Padaria do José "))
    }

    @Test
    fun `resolved location keeps its coordinates while the text is its address`() {
        val resolved = ExpenseLocation("Rua A, 10", POINT)

        assertEquals(resolved, locationOf("Rua A, 10", resolved))
        assertEquals(resolved, locationOf(" Rua A, 10 ", resolved))
    }

    @Test
    fun `editing the resolved text drops the coordinates`() {
        val resolved = ExpenseLocation("Rua A, 10", POINT)

        assertEquals(ExpenseLocation("Rua A, 11"), locationOf("Rua A, 11", resolved))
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

    private fun locationOf(
        text: String,
        resolved: ExpenseLocation? = null,
    ) = ExpenseFormValidator.locationOf(formWithLocation(text, resolved))

    private fun formWithLocation(
        text: String,
        resolved: ExpenseLocation? = null,
    ) = ExpenseFormState(
        merchantName = "Mercado",
        amount = "12,50",
        date = "2026-12-01",
        locationText = text,
        resolvedLocation = resolved,
    )

    private companion object {
        val POINT = GeoPoint(latitude = -23.5505, longitude = -46.6333)
    }
}
