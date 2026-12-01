package com.oncheck.app.domain.repository

import android.graphics.Bitmap
import com.oncheck.app.domain.receipt.RecognizedReceiptText

interface ReceiptTextRecognizer {
    /** Devolve null quando não há texto legível. */
    suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText?
}
