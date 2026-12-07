package com.oncheck.app.domain.model

import java.util.UUID

data class Expense(
    val id: String = UUID.randomUUID().toString(),
    val merchantName: String,
    val amountCents: Long,
    val date: Long,
    val category: ExpenseCategory,
    val notes: String? = null,
    val receiptPhotoPath: String? = null,
    val source: ExpenseSource = ExpenseSource.MANUAL,
    val items: List<ExpenseItem> = emptyList(),
    val location: ExpenseLocation? = null,
)
