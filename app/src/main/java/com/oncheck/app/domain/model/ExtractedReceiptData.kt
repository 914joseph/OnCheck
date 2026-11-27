package com.oncheck.app.domain.model

import java.io.Serializable

data class ExtractedReceiptData(
    val merchantName: String,
    val amount: Double,
    val date: Long,
    val category: ExpenseCategory,
) : Serializable
