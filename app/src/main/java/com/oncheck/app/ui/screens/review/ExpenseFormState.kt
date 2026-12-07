package com.oncheck.app.ui.screens.review

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExpenseLocation
import java.time.LocalDate

data class ExpenseFormState(
    val merchantName: String = "",
    val amount: String = "",
    val date: String = LocalDate.now().toString(),
    val category: ExpenseCategory = ExpenseCategory.OUTROS,
    val notes: String = "",
    val receiptImagePath: String? = null,
    val items: List<ExpenseItem> = emptyList(),
    val locationText: String = "",
    // O último local que o app resolveu para o campo. Só vale enquanto locationText for o endereço dele.
    val resolvedLocation: ExpenseLocation? = null,
) {
    fun withResolvedLocation(location: ExpenseLocation) =
        copy(locationText = location.address, resolvedLocation = location)

    fun clearLocation() = copy(locationText = "", resolvedLocation = null)
}
