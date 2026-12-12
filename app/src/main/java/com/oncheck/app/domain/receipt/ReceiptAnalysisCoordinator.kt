package com.oncheck.app.domain.receipt

import android.graphics.Bitmap
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.ExtractionWarning
import com.oncheck.app.domain.model.FieldConfidence
import com.oncheck.app.domain.model.ReceiptConfidence
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import com.oncheck.app.domain.repository.ReceiptTextRecognizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    ): Result<ExtractedReceiptData> =
        coroutineScope {
            onStep(AnalysisStep.READING_TEXT)
            val recognized = async { recognizeText(bitmap) }

            // O modo só imagem não envia o texto ao modelo: a chamada remota começa enquanto o OCR roda.
            val textForModel = if (mode == ExtractionMode.IMAGE_ONLY) null else recognized.await()?.text
            val analysis = async { analyzeWithModel(bitmap, categories, textForModel, mode) }

            val ocr = recognized.await()
            onStep(AnalysisStep.INTERPRETING)

            val result = analysis.await()
            val failure = result.exceptionOrNull()
            if (failure != null) {
                if (failure is CancellationException) throw failure
                return@coroutineScope createLocalResult(ocr, categories)
            }

            Result.success(
                ReceiptValidator
                    .validate(
                        result.getOrThrow(),
                        ocr,
                        today(),
                        zone(),
                    ).copy(rawText = ocr?.text),
            )
        }

    private suspend fun recognizeText(bitmap: Bitmap): RecognizedReceiptText? =
        try {
            recognizer.recognize(bitmap)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }

    private suspend fun analyzeWithModel(
        bitmap: Bitmap,
        categories: List<ExpenseCategory>,
        ocrText: String?,
        mode: ExtractionMode,
    ): Result<ExtractedReceiptData> =
        try {
            modelAnalyzer.analyzeReceipt(
                bitmap = bitmap,
                categories = categories,
                ocrText = ocrText,
                mode = mode,
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }

    private fun createLocalResult(
        ocr: RecognizedReceiptText?,
        categories: List<ExpenseCategory>,
    ): Result<ExtractedReceiptData> {
        if (ocr == null) return Result.failure(LocalReceiptAnalysisException())

        val currentDate = today()
        val currentZone = zone()
        val parsed = OfflineReceiptParser.parse(ocr, currentDate)
        val merchantName = parsed.merchantName ?: return Result.failure(LocalReceiptAnalysisException())
        val amountCents = parsed.amountCents ?: return Result.failure(LocalReceiptAnalysisException())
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
                warnings = listOf(ExtractionWarning.LOCAL_FALLBACK),
                rawText = ocr.text,
            )
        return Result.success(ReceiptValidator.validate(data, ocr, currentDate, currentZone))
    }

    companion object {
        val DEFAULT_EXTRACTION_MODE = ExtractionMode.IMAGE_ONLY
    }
}

class LocalReceiptAnalysisException : Exception()
