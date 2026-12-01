package com.oncheck.app.data.remote

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.oncheck.app.domain.receipt.RecognizedReceiptText
import com.oncheck.app.domain.repository.ReceiptTextRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject

class MlKitReceiptTextRecognizer
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : ReceiptTextRecognizer {
        private val isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

        private val client by lazy {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        }

        override suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText? {
            val startTime = SystemClock.elapsedRealtime()
            try {
                return withContext(Dispatchers.Default) {
                    val result = client.process(InputImage.fromBitmap(bitmap, 0)).await()
                    val lines = result.textBlocks.flatMap { block -> block.lines.map { it.text } }
                    if (lines.isEmpty()) null else RecognizedReceiptText(result.text, lines)
                }
            } finally {
                if (isDebuggable) {
                    val elapsedMillis = SystemClock.elapsedRealtime() - startTime
                    Log.d(TAG, "OCR em $elapsedMillis ms")
                }
            }
        }

        private companion object {
            const val TAG = "OnCheckOcr"
        }
    }
