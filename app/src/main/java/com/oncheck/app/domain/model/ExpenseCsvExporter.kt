package com.oncheck.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Gera o conteúdo CSV das despesas com BOM UTF-8, separador `;` e formatação pt-BR para Excel. */
object ExpenseCsvExporter {
    private const val UTF8_BOM = "\uFEFF"
    private const val SEPARATOR = ';'
    private const val LINE_ENDING = "\r\n"
    private val dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
    private val headers =
        listOf(
            "Data",
            "Estabelecimento",
            "Categoria",
            "Valor (R$)",
            "Local",
            "Observações",
            "Origem",
        )

    fun defaultFileName(date: LocalDate = LocalDate.now()): String = "despesas-$date.csv"

    fun export(
        expenses: List<Expense>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val rows = listOf(formatRow(headers)) + expenses.map { formatRow(it.toColumns(zoneId)) }
        return UTF8_BOM + rows.joinToString(LINE_ENDING)
    }

    private fun Expense.toColumns(zoneId: ZoneId): List<String> {
        val formattedDate =
            Instant
                .ofEpochMilli(date)
                .atZone(zoneId)
                .toLocalDate()
                .format(dateFormatter)
        val sourceLabel =
            when (source) {
                ExpenseSource.SCANNED -> "Escaneada"
                ExpenseSource.MANUAL -> "Manual"
            }
        return listOf(
            formattedDate,
            merchantName,
            category.label,
            MoneyFormatter.formatPlain(amountCents),
            location?.address.orEmpty(),
            notes.orEmpty(),
            sourceLabel,
        )
    }

    private fun formatRow(columns: List<String>): String =
        columns.joinToString(SEPARATOR.toString(), transform = ::escapeField)

    private fun escapeField(value: String): String {
        val needsQuotes = value.any { it == '"' || it == SEPARATOR || it == '\n' || it == '\r' }
        if (!needsQuotes) return value
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
