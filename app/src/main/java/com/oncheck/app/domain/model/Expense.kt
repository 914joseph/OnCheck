package com.oncheck.app.domain.model

data class Expense(
    val id: Long = 0,
    val merchantName: String,
    val amount: Double,
    val date: Long,
    val category: ExpenseCategory,
    val notes: String? = null,
)
