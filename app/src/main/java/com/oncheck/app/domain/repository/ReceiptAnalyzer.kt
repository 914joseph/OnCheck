package com.oncheck.app.domain.repository

import android.graphics.Bitmap
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.receipt.ExtractionMode

interface ReceiptAnalyzer {
    suspend fun analyzeReceipt(
        bitmap: Bitmap,
        categories: List<ExpenseCategory>,
        ocrText: String?,
        mode: ExtractionMode,
    ): Result<ExtractedReceiptData>
}
