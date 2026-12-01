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
                    val recognizedLines = result.textBlocks.flatMap { block -> block.lines }
                    val positionedLines =
                        recognizedLines.mapNotNull { line ->
                            line.boundingBox?.let { bounds ->
                                PositionedLine(line.text, bounds.left, bounds.top, bounds.bottom)
                            }
                        }
                    val lines =
                        if (positionedLines.size == recognizedLines.size) {
                            recognizedLinesInReadingOrder(positionedLines)
                        } else {
                            recognizedLines.map { it.text }
                        }
                    if (lines.isEmpty()) null else RecognizedReceiptText(lines.joinToString("\n"), lines)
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

internal fun recognizedLinesInReadingOrder(lines: List<PositionedLine>): List<String> {
    val fragments = lines.sortedWith(compareBy({ it.top }, { it.left }))
    val rows = mutableListOf<LineRow>()

    for (fragment in fragments) {
        val row = rows.firstOrNull { it.overlapsVertically(fragment) }
        if (row == null) {
            rows.add(LineRow(mutableListOf(fragment)))
        } else {
            row.fragments.add(fragment)
        }
    }

    return rows
        .sortedBy { row -> row.fragments.minOf { it.top } }
        .map { row -> row.fragments.sortedBy { it.left }.joinToString(" ") { it.text } }
}

internal data class PositionedLine(
    val text: String,
    val left: Int,
    val top: Int,
    val bottom: Int,
)

private data class LineRow(
    val fragments: MutableList<PositionedLine>,
) {
    fun overlapsVertically(line: PositionedLine): Boolean {
        val rowTop = fragments.minOf { it.top }
        val rowBottom = fragments.maxOf { it.bottom }
        val overlap = minOf(rowBottom, line.bottom) - maxOf(rowTop, line.top)
        val minimumHeight = minOf(rowBottom - rowTop, line.bottom - line.top)
        return overlap * 2 >= minimumHeight
    }
}
