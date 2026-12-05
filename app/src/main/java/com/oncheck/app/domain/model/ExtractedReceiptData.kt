package com.oncheck.app.domain.model

import java.io.Serializable

data class ExtractedReceiptData(
    val merchantName: String,
    val amountCents: Long,
    val date: Long,
    val category: ExpenseCategory,
    val confidence: ReceiptConfidence = ReceiptConfidence(),
    val items: List<ExpenseItem> = emptyList(),
    val warnings: List<ExtractionWarning> = emptyList(),
    val rawText: String? = null,
    val imagePath: String? = null,
) : Serializable
