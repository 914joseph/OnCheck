package com.oncheck.app.domain.receipt

import android.graphics.Bitmap
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.ExtractionWarning
import com.oncheck.app.domain.model.FieldConfidence
import com.oncheck.app.domain.model.ReceiptAnalysisFailure
import com.oncheck.app.domain.model.ReceiptConfidence
import com.oncheck.app.domain.model.ReceiptError
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import com.oncheck.app.domain.repository.ReceiptTextRecognizer
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

class ReceiptAnalysisCoordinator(
    private val modelAnalyzer: ReceiptAnalyzer,
    private val recognizer: ReceiptTextRecognizer,
    private val today: () -> LocalDate,
    private val zone: () -> ZoneId,
) {
    suspend fun analyze(
        bitmap: Bitmap,
        categories: List<ExpenseCategory>,
        mode: ExtractionMode = DEFAULT_EXTRACTION_MODE,
        onStep: (AnalysisStep) -> Unit = {},
    ): Result<ExtractedReceiptData> {
        val ocr =
            if (mode == ExtractionMode.IMAGE_ONLY) {
                null
            } else {
                onStep(AnalysisStep.READING_TEXT)
                try {
                    recognizer.recognize(bitmap)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    null
                }
            }

        onStep(AnalysisStep.INTERPRETING)
        val analysis =
            try {
                modelAnalyzer.analyzeReceipt(bitmap, categories, ocr?.text, mode)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Result.failure(exception)
            }

        val failure = analysis.exceptionOrNull()
        if (failure != null) {
            if (failure is CancellationException) throw failure
            if (!failure.isConnectionFailure()) return Result.failure(failure)
            return createOfflineResult(ocr, categories)
        }

        return Result.success(
            ReceiptValidator
                .validate(
                    analysis.getOrThrow(),
                    ocr,
                    today(),
                    zone(),
                ).copy(rawText = ocr?.text),
        )
    }

    private fun createOfflineResult(
        ocr: RecognizedReceiptText?,
        categories: List<ExpenseCategory>,
    ): Result<ExtractedReceiptData> {
        if (ocr == null) return Result.failure(OfflineReceiptAnalysisException())

        val currentDate = today()
        val currentZone = zone()
        val parsed = OfflineReceiptParser.parse(ocr, currentDate)
        val merchantName = parsed.merchantName ?: return Result.failure(OfflineReceiptAnalysisException())
        val amountCents = parsed.amountCents ?: return Result.failure(OfflineReceiptAnalysisException())
        val category =
            categories.firstOrNull { it.id == parsed.category.id }
                ?: categories.firstOrNull { it.id == ExpenseCategory.OUTROS.id }
                ?: categories.firstOrNull()
                ?: ExpenseCategory.OUTROS
        val date = parsed.date ?: currentDate
        val data =
            ExtractedReceiptData(
                merchantName = merchantName,
                amountCents = amountCents,
                date = date.atStartOfDay(currentZone).toInstant().toEpochMilli(),
                category = category,
                confidence =
                    ReceiptConfidence(
                        merchantName = FieldConfidence.MEDIA,
                        amount = FieldConfidence.MEDIA,
                        date = FieldConfidence.MEDIA,
                        category = FieldConfidence.MEDIA,
                    ),
                warnings = listOf(ExtractionWarning.OFFLINE_MODE),
                rawText = ocr.text,
            )
        return Result.success(ReceiptValidator.validate(data, ocr, currentDate, currentZone))
    }

    private fun Throwable.isConnectionFailure(): Boolean {
        var current: Throwable? = this
        while (current != null) {
            if (current is IOException ||
                (current is ReceiptAnalysisFailure && current.receiptError == ReceiptError.SEM_CONEXAO)
            ) {
                return true
            }
            current = current.cause?.takeUnless { it === current }
        }
        return false
    }

    companion object {
        val DEFAULT_EXTRACTION_MODE = ExtractionMode.IMAGE_ONLY
    }
}

class OfflineReceiptAnalysisException : Exception()
