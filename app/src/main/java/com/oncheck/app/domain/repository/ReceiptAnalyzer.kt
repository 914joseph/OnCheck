package com.oncheck.app.domain.repository

import android.graphics.Bitmap
import com.oncheck.app.domain.model.ExtractedReceiptData

interface ReceiptAnalyzer {
    suspend fun analyzeReceipt(bitmap: Bitmap): Result<ExtractedReceiptData>
}
