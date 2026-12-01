package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.FieldConfidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.ObjectOutputStream
import java.time.LocalDate
import java.time.ZoneId

class ReceiptJsonParserTest {
    @Test
    fun `parses numeric amount into cents`() {
        val result = parse("""{"merchantName":"Mercado","amount":45.9,"date":"2026-08-12","category":"CASA"}""")

        assertEquals(4590L, success(result).amountCents)
    }

    @Test
    fun `parses text amount with comma into cents`() {
        val result = parse("""{"merchantName":"Mercado","amount":"45,90","date":"2026-08-12","category":"CASA"}""")

        assertEquals(4590L, success(result).amountCents)
    }

    @Test
    fun `fails when amount is missing`() {
        assertFailure(
            parse("""{"merchantName":"Mercado","date":"2026-08-12","category":"CASA"}"""),
            "Não foi possível ler o valor da nota.",
        )
    }

    @Test
    fun `fails when amount is null`() {
        assertFailure(
            parse("""{"merchantName":"Mercado","amount":null,"date":"2026-08-12","category":"CASA"}"""),
            "Não foi possível ler o valor da nota.",
        )
    }

    @Test
    fun `fails when amount is unreadable`() {
        assertFailure(
            parse("""{"merchantName":"Mercado","amount":"quarenta","date":"2026-08-12","category":"CASA"}"""),
            "Não foi possível ler o valor da nota.",
        )
    }

    @Test
    fun `fails when merchant name is missing`() {
        assertFailure(
            parse("""{"amount":45.9,"date":"2026-08-12","category":"CASA"}"""),
            "O estabelecimento não foi identificado.",
        )
    }

    @Test
    fun `fails when merchant name is blank`() {
        assertFailure(
            parse("""{"merchantName":"  ","amount":45.9,"date":"2026-08-12","category":"CASA"}"""),
            "O estabelecimento não foi identificado.",
        )
    }

    @Test
    fun `parses slash separated date`() {
        val result =
            success(parse("""{"merchantName":"Mercado","amount":45.9,"date":"12/08/2026","category":"CASA"}"""))

        assertEquals(todayMillis, result.date)
    }

    @Test
    fun `parses dash separated date`() {
        val result =
            success(parse("""{"merchantName":"Mercado","amount":45.9,"date":"12-08-2026","category":"CASA"}"""))

        assertEquals(todayMillis, result.date)
    }

    @Test
    fun `uses today with low confidence when date is absent`() {
        val result = success(parse("""{"merchantName":"Mercado","amount":45.9,"category":"CASA"}"""))

        assertEquals(todayMillis, result.date)
        assertEquals(FieldConfidence.BAIXA, result.confidence.date)
    }

    @Test
    fun `uses today with low confidence when date is unreadable`() {
        val result =
            success(parse("""{"merchantName":"Mercado","amount":45.9,"date":"31/02/2026","category":"CASA"}"""))

        assertEquals(todayMillis, result.date)
        assertEquals(FieldConfidence.BAIXA, result.confidence.date)
    }

    @Test
    fun `uses others with low confidence when category is absent`() {
        val result = success(parse("""{"merchantName":"Mercado","amount":45.9,"date":"2026-08-12"}"""))

        assertEquals(ExpenseCategory.OUTROS, result.category)
        assertEquals(FieldConfidence.BAIXA, result.confidence.category)
    }

    @Test
    fun `uses others with low confidence when category is unknown`() {
        val result =
            success(parse("""{"merchantName":"Mercado","amount":45.9,"date":"2026-08-12","category":"INVALIDA"}"""))

        assertEquals(ExpenseCategory.OUTROS, result.category)
        assertEquals(FieldConfidence.BAIXA, result.confidence.category)
    }

    @Test
    fun `ignores unknown fields`() {
        val result =
            success(
                parse(
                    """{"merchantName":"Mercado","amount":45.9,"date":"2026-08-12","category":"CASA","unexpected":"value"}""",
                ),
            )

        assertEquals("Mercado", result.merchantName)
    }

    @Test
    fun `parses json inside markdown fences`() {
        val result =
            success(
                parse(
                    """
                    ```json
                    {"merchantName":"Mercado","amount":45.9,"date":"2026-08-12","category":"CASA"}
                    ```
                    """.trimIndent(),
                ),
            )

        assertEquals(4590L, result.amountCents)
    }

    @Test
    fun `fails when response is not json`() {
        assertFailure(parse("Não consegui ler a nota."), "A IA não retornou um resultado legível.")
    }

    @Test
    fun `defaults missing and invalid confidence values to medium`() {
        val missing =
            success(parse("""{"merchantName":"Mercado","amount":45.9,"date":"2026-08-12","category":"CASA"}"""))
        val invalid =
            success(
                parse(
                    """{"merchantName":"Mercado","amount":45.9,"date":"2026-08-12","category":"CASA","confidence":{"merchantName":"ALTA","amount":"INVALIDA"}}""",
                ),
            )

        assertEquals(FieldConfidence.MEDIA, missing.confidence.merchantName)
        assertEquals(FieldConfidence.MEDIA, missing.confidence.amount)
        assertEquals(FieldConfidence.MEDIA, invalid.confidence.amount)
        assertEquals(FieldConfidence.ALTA, invalid.confidence.merchantName)
    }

    @Test
    fun `preserves a matching custom category id`() {
        val customCategory = ExpenseCategory("custom:123", "Pet")
        val result =
            success(
                parse(
                    """{"merchantName":"Pet Shop","amount":45.9,"date":"2026-08-12","category":"custom:123"}""",
                    categories = listOf(customCategory),
                ),
            )

        assertEquals(customCategory, result.category)
        val serialized = ByteArrayOutputStream()
        ObjectOutputStream(serialized).use { it.writeObject(result) }
        assertTrue(serialized.size() > 0)
    }

    @Test
    fun `uses first available category when others was deleted`() {
        val customCategory = ExpenseCategory("PET", "Pet")
        val result =
            success(
                parse(
                    """{"merchantName":"Mercado","amount":45.9,"date":"2026-08-12","category":"UNKNOWN"}""",
                    categories = listOf(customCategory),
                ),
            )

        assertEquals(customCategory, result.category)
        assertEquals(FieldConfidence.BAIXA, result.confidence.category)
    }

    private fun parse(
        json: String,
        categories: List<ExpenseCategory> = ExpenseCategory.DEFAULT_CATEGORIES,
    ): ReceiptParseResult =
        ReceiptJsonParser.parse(
            json = json,
            today = today,
            zone = zone,
            categories = categories,
        )

    private fun success(result: ReceiptParseResult) =
        when (result) {
            is ReceiptParseResult.Success -> result.data
            is ReceiptParseResult.Failure -> throw AssertionError(result.message)
        }

    private fun assertFailure(
        result: ReceiptParseResult,
        expectedMessage: String,
    ) {
        assertTrue(result is ReceiptParseResult.Failure)
        assertEquals(expectedMessage, (result as ReceiptParseResult.Failure).message)
    }

    private companion object {
        val today = LocalDate.of(2026, 8, 12)
        val zone = ZoneId.of("America/Sao_Paulo")
        val todayMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
    }
}
