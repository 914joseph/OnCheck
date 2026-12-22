package com.oncheck.app.domain.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Textos do cartão de resumo. Só o que pode sair do aparelho. */
data class ExpenseShareCard(
    val merchantName: String,
    val amountLabel: String,
    val dateLabel: String,
    val categoryLabel: String,
) {
    fun visibleLines(): List<String> = listOf(merchantName, amountLabel, dateLabel, categoryLabel)

    companion object {
        private val dateFormatter =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))

        fun from(
            expense: Expense,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): ExpenseShareCard {
            val date =
                Instant
                    .ofEpochMilli(expense.date)
                    .atZone(zoneId)
                    .toLocalDate()
            return ExpenseShareCard(
                merchantName = expense.merchantName,
                amountLabel = MoneyFormatter.format(expense.amountCents),
                dateLabel = date.format(dateFormatter),
                categoryLabel = expense.category.label,
            )
        }
    }
}
