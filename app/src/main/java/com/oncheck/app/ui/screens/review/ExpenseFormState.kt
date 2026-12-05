package com.oncheck.app.ui.screens.review

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import java.time.LocalDate

data class ExpenseFormState(
    val merchantName: String = "",
    val amount: String = "",
    val date: String = LocalDate.now().toString(),
    val category: ExpenseCategory = ExpenseCategory.OUTROS,
    val notes: String = "",
    val receiptImagePath: String? = null,
    val items: List<ExpenseItem> = emptyList(),
)
