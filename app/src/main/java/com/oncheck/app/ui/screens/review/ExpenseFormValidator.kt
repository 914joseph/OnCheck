package com.oncheck.app.ui.screens.review

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.MoneyFormatter
import java.time.LocalDate
import java.time.ZoneId

sealed interface ExpenseFormResult {
    data class Valid(
        val merchantName: String,
        val amountCents: Long,
        val date: Long,
        val category: ExpenseCategory,
        val notes: String?,
        val items: List<ExpenseItem> = emptyList(),
        val location: ExpenseLocation? = null,
    ) : ExpenseFormResult

    data class Invalid(
        val message: String,
    ) : ExpenseFormResult
}

object ExpenseFormValidator {
    /** Converte a data ISO para epoch millis à meia-noite de [zone]. */
    fun validate(
        form: ExpenseFormState,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ExpenseFormResult {
        val merchantName = form.merchantName.trim()
        if (merchantName.isEmpty()) {
            return ExpenseFormResult.Invalid("Informe o nome do estabelecimento.")
        }

        val amountCents = MoneyFormatter.parseToCents(form.amount)
        if (amountCents == null || amountCents <= 0) {
            return ExpenseFormResult.Invalid("Informe um valor válido.")
        }

        val date =
            runCatching {
                LocalDate
                    .parse(form.date)
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull()
                ?: return ExpenseFormResult.Invalid("Informe uma data válida no formato AAAA-MM-DD.")

        return ExpenseFormResult.Valid(
            merchantName = merchantName,
            amountCents = amountCents,
            date = date,
            category = form.category,
            notes = form.notes.trim().ifEmpty { null },
            items = form.items,
            location = locationOf(form),
        )
    }

    /**
     * O local a salvar: nulo com o campo vazio. As coordenadas só valem se o texto do campo ainda for o
     * endereço que o app resolveu; digitado outro texto, o local fica sem elas.
     */
    fun locationOf(form: ExpenseFormState): ExpenseLocation? {
        val text = form.locationText.trim()
        if (text.isEmpty()) return null
        val resolved = form.resolvedLocation ?: return ExpenseLocation(text)
        return if (resolved.address.trim() == text) resolved else ExpenseLocation(text)
    }
}
