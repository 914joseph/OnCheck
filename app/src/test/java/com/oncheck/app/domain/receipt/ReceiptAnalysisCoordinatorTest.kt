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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ReceiptAnalysisCoordinatorTest {
    @Test
    fun `online analysis recognizes text then validates model data`() =
        runTest {
            val recognized = recognized("TOTAL R$ 20,97", "A", "B", "C")
            val analyzer = FakeReceiptAnalyzer(Result.success(receipt()))
            val steps = mutableListOf<AnalysisStep>()
            val coordinator = coordinator(analyzer, FakeRecognizer(recognized))

            val result =
                coordinator.analyze(
                    bitmap(),
                    ExpenseCategory.DEFAULT_CATEGORIES,
                    mode = ExtractionMode.IMAGE_AND_TEXT,
                    onStep = steps::add,
                )

            assertEquals(emptyList<ExtractionWarning>(), success(result).warnings)
            assertEquals(listOf(AnalysisStep.READING_TEXT, AnalysisStep.INTERPRETING), steps)
            assertEquals(recognized.text, analyzer.ocrText)
            assertEquals(ExtractionMode.IMAGE_AND_TEXT, analyzer.mode)
        }

    @Test
    fun `defaults to image-only mode`() =
        runTest {
            val recognizer = FakeRecognizer(recognized("TOTAL R$ 20,97", "A", "B", "C"))
            val analyzer = FakeReceiptAnalyzer(Result.success(receipt()))
            val steps = mutableListOf<AnalysisStep>()

            val result =
                coordinator(analyzer, recognizer)
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, onStep = steps::add)

            assertEquals(0, recognizer.calls)
            assertEquals(listOf(AnalysisStep.INTERPRETING), steps)
            assertEquals(ExtractionMode.IMAGE_ONLY, analyzer.mode)
            assertEquals(listOf(ExtractionWarning.OCR_UNAVAILABLE), success(result).warnings)
        }

    @Test
    fun `continues with model when OCR returns null`() =
        runTest {
            val analyzer = FakeReceiptAnalyzer(Result.success(receipt()))
            val result =
                coordinator(analyzer, FakeRecognizer(null))
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, mode = ExtractionMode.IMAGE_AND_TEXT)

            assertEquals(listOf(ExtractionWarning.OCR_UNAVAILABLE), success(result).warnings)
            assertNull(analyzer.ocrText)
        }

    @Test
    fun `falls back to offline parser on network failure`() =
        runTest {
            val analyzer = FakeReceiptAnalyzer(Result.failure(IOException("offline")))
            val recognized =
                recognized(
                    "MERCADO BOM DIA",
                    "TOTAL R$ 20,97",
                    "12/08/2026",
                )
            val result =
                coordinator(analyzer, FakeRecognizer(recognized))
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, mode = ExtractionMode.IMAGE_AND_TEXT)

            val offline = success(result)
            assertEquals("MERCADO BOM DIA", offline.merchantName)
            assertEquals(2097L, offline.amountCents)
            assertEquals(
                listOf(ExtractionWarning.OFFLINE_MODE),
                offline.warnings,
            )
            assertEquals(ReceiptConfidence(MEDIA, MEDIA, MEDIA, MEDIA), offline.confidence)
        }

    @Test
    fun `falls back when typed connection error is returned`() =
        runTest {
            val analyzer =
                FakeReceiptAnalyzer(
                    Result.failure(ReceiptAnalysisFailure(ReceiptError.SEM_CONEXAO)),
                )
            val result =
                coordinator(
                    analyzer,
                    FakeRecognizer(recognized("MERCADO", "TOTAL 20,97", "12/08/2026")),
                ).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, mode = ExtractionMode.IMAGE_AND_TEXT)

            assertTrue(success(result).warnings.contains(ExtractionWarning.OFFLINE_MODE))
        }

    @Test
    fun `returns manual entry failure when network is unavailable and OCR has no text`() =
        runTest {
            val result =
                coordinator(
                    FakeReceiptAnalyzer(Result.failure(IOException("offline"))),
                    FakeRecognizer(null),
                ).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, mode = ExtractionMode.IMAGE_AND_TEXT)

            assertTrue(result.exceptionOrNull() is OfflineReceiptAnalysisException)
        }

    @Test
    fun `propagates cancellation from OCR`() =
        runTest {
            val cancellation = CancellationException("cancelled")
            try {
                coordinator(
                    FakeReceiptAnalyzer(Result.success(receipt())),
                    object : ReceiptTextRecognizer {
                        override suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText? = throw cancellation
                    },
                ).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, mode = ExtractionMode.IMAGE_AND_TEXT)
                throw AssertionError("CancellationException should be propagated")
            } catch (exception: CancellationException) {
                assertEquals(cancellation, exception)
            }
        }

    @Test
    fun `does not run OCR in image-only mode`() =
        runTest {
            val recognizer = FakeRecognizer(null)
            val analyzer = FakeReceiptAnalyzer(Result.success(receipt()))

            coordinator(analyzer, recognizer)
                .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, ExtractionMode.IMAGE_ONLY)

            assertEquals(0, recognizer.calls)
            assertEquals(ExtractionMode.IMAGE_ONLY, analyzer.mode)
            assertNull(analyzer.ocrText)
        }

    private fun coordinator(
        analyzer: ReceiptAnalyzer,
        recognizer: ReceiptTextRecognizer,
    ) = ReceiptAnalysisCoordinator(
        modelAnalyzer = analyzer,
        recognizer = recognizer,
        today = { TODAY },
        zone = { ZONE },
    )

    private fun success(result: Result<ExtractedReceiptData>) =
        result.getOrElse { throw AssertionError("Analysis failed", it) }

    private fun bitmap() = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    private fun receipt() =
        ExtractedReceiptData(
            merchantName = "Mercado",
            amountCents = 2097,
            date =
                LocalDate
                    .of(2026, 8, 12)
                    .atStartOfDay(ZONE)
                    .toInstant()
                    .toEpochMilli(),
            category = ExpenseCategory.ALIMENTACAO,
        )

    private fun recognized(vararg lines: String) = RecognizedReceiptText(lines.joinToString("\n"), lines.toList())

    private class FakeRecognizer(
        private val result: RecognizedReceiptText?,
    ) : ReceiptTextRecognizer {
        var calls = 0
            private set

        override suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText? {
            calls++
            return result
        }
    }

    private class FakeReceiptAnalyzer(
        private val result: Result<ExtractedReceiptData>,
    ) : ReceiptAnalyzer {
        var ocrText: String? = null
            private set
        var mode: ExtractionMode? = null
            private set

        override suspend fun analyzeReceipt(
            bitmap: Bitmap,
            categories: List<ExpenseCategory>,
            ocrText: String?,
            mode: ExtractionMode,
        ): Result<ExtractedReceiptData> {
            this.ocrText = ocrText
            this.mode = mode
            return result
        }
    }

    private companion object {
        val TODAY = LocalDate.of(2026, 11, 28)
        val ZONE = ZoneId.of("America/Sao_Paulo")
        val MEDIA = FieldConfidence.MEDIA
    }
}
