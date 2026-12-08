package com.oncheck.app.domain.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ExpenseCsvExporterTest {
    private val saoPauloZone = ZoneId.of("America/Sao_Paulo")

    @Test
    fun `export returns only UTF-8 BOM and header when list is empty`() {
        val csv = ExpenseCsvExporter.export(emptyList(), saoPauloZone)

        assertEquals(
            "\uFEFFData;Estabelecimento;Categoria;Valor (R$);Local;Observações;Origem",
            csv,
        )
    }

    @Test
    fun `export starts with UTF-8 BOM bytes for Excel in Portuguese`() {
        val csv = ExpenseCsvExporter.export(emptyList(), saoPauloZone)
        val bytes = csv.toByteArray(Charsets.UTF_8)

        assertArrayEquals(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()),
            bytes.copyOfRange(0, 3),
        )
    }

    @Test
    fun `export formats dates, pt-BR amounts, optional fields and source labels`() {
        val timestamp =
            ZonedDateTime
                .of(2026, 12, 7, 23, 30, 0, 0, saoPauloZone)
                .toInstant()
                .toEpochMilli()
        val scanned =
            Expense(
                id = "1",
                merchantName = "Padaria Central",
                amountCents = 123456,
                date = timestamp,
                category = ExpenseCategory.ALIMENTACAO,
                notes = null,
                source = ExpenseSource.SCANNED,
                location = ExpenseLocation("Av. Paulista, 1000"),
            )
        val manual =
            Expense(
                id = "2",
                merchantName = "Café da Praça",
                amountCents = 5,
                date = timestamp,
                category = ExpenseCategory.LAZER,
                notes = "Expresso",
                source = ExpenseSource.MANUAL,
                location = null,
            )

        val csv = ExpenseCsvExporter.export(listOf(scanned, manual), saoPauloZone)

        assertEquals(
            "\uFEFFData;Estabelecimento;Categoria;Valor (R$);Local;Observações;Origem\r\n" +
                "07/12/2026;Padaria Central;Alimentação;1.234,56;Av. Paulista, 1000;;Escaneada\r\n" +
                "07/12/2026;Café da Praça;Lazer;0,05;;Expresso;Manual",
            csv,
        )
    }

    @Test
    fun `export escapes quotes, semicolons and line breaks while keeping accents`() {
        val timestamp =
            ZonedDateTime
                .of(2026, 12, 7, 12, 0, 0, 0, saoPauloZone)
                .toInstant()
                .toEpochMilli()
        val expense =
            Expense(
                id = "1",
                merchantName = "Bar \"Central\"",
                amountCents = 4590,
                date = timestamp,
                category = ExpenseCategory("custom:1", "Saúde & Café", isDefault = false),
                notes = "Pão; queijo\nLinha 2\r\nLinha 3",
                source = ExpenseSource.MANUAL,
                location = ExpenseLocation("Rua A; São José"),
            )

        val csv = ExpenseCsvExporter.export(listOf(expense), saoPauloZone)

        assertEquals(
            "\uFEFFData;Estabelecimento;Categoria;Valor (R$);Local;Observações;Origem\r\n" +
                "07/12/2026;\"Bar \"\"Central\"\"\";Saúde & Café;45,90;" +
                "\"Rua A; São José\";\"Pão; queijo\nLinha 2\r\nLinha 3\";Manual",
            csv,
        )
        assertTrue(
            String(csv.toByteArray(Charsets.UTF_8), Charsets.UTF_8).contains("Saúde & Café"),
        )
    }

    @Test
    fun `export uses the supplied zoneId so dates are deterministic across timezones`() {
        val lateNightSaoPaulo =
            ZonedDateTime
                .of(2026, 12, 7, 23, 30, 0, 0, saoPauloZone)
                .toInstant()
                .toEpochMilli()
        val expense =
            Expense(
                id = "1",
                merchantName = "Mercado",
                amountCents = 1000,
                date = lateNightSaoPaulo,
                category = ExpenseCategory.ALIMENTACAO,
            )

        val saoPauloCsv = ExpenseCsvExporter.export(listOf(expense), saoPauloZone)
        val utcCsv = ExpenseCsvExporter.export(listOf(expense), ZoneId.of("UTC"))

        assertTrue(saoPauloCsv.contains("\r\n07/12/2026;Mercado;"))
        assertTrue(utcCsv.contains("\r\n08/12/2026;Mercado;"))
    }

    @Test
    fun `export preserves the input order of expenses`() {
        val timestamp =
            ZonedDateTime
                .of(2026, 12, 7, 10, 0, 0, 0, saoPauloZone)
                .toInstant()
                .toEpochMilli()
        val first =
            Expense(
                id = "1",
                merchantName = "Primeiro",
                amountCents = 100,
                date = timestamp,
                category = ExpenseCategory.OUTROS,
            )
        val second =
            Expense(
                id = "2",
                merchantName = "Segundo",
                amountCents = 200,
                date = timestamp,
                category = ExpenseCategory.OUTROS,
            )

        val csv = ExpenseCsvExporter.export(listOf(second, first), saoPauloZone)

        assertTrue(csv.indexOf("Segundo") < csv.indexOf("Primeiro"))
    }

    @Test
    fun `defaultFileName formats the date in ISO pattern`() {
        assertEquals(
            "despesas-2026-12-07.csv",
            ExpenseCsvExporter.defaultFileName(LocalDate.of(2026, 12, 7)),
        )
    }
}
