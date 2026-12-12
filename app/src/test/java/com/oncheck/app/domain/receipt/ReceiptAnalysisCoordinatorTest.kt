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
import kotlinx.coroutines.delay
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
    fun `defaults to image-only mode and keeps the recognized text`() =
        runTest {
            val recognized = recognized("TOTAL R$ 20,97", "A", "B", "C")
            val recognizer = FakeRecognizer(recognized)
            val analyzer = FakeReceiptAnalyzer(Result.success(receipt()))
            val steps = mutableListOf<AnalysisStep>()

            val result =
                coordinator(analyzer, recognizer)
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, onStep = steps::add)

            assertEquals(1, recognizer.calls)
            assertEquals(listOf(AnalysisStep.READING_TEXT, AnalysisStep.INTERPRETING), steps)
            assertEquals(ExtractionMode.IMAGE_ONLY, analyzer.mode)
            assertNull(analyzer.ocrText)
            assertEquals(recognized.text, success(result).rawText)
            assertEquals(emptyList<ExtractionWarning>(), success(result).warnings)
        }

    @Test
    fun `validates model data against OCR in the default mode`() =
        runTest {
            val recognizer = FakeRecognizer(recognized("MERCADO BOM DIA", "RUA DAS FLORES 123", "12/08/2026"))

            val result =
                coordinator(FakeReceiptAnalyzer(Result.success(receipt())), recognizer)
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            assertEquals(listOf(ExtractionWarning.AMOUNT_NOT_IN_TEXT), success(result).warnings)
        }

    @Test
    fun `calls the model before OCR finishes in image-only mode`() =
        runTest {
            val recognizer = delayedRecognizer()
            var ocrFinishedWhenModelRan: Boolean? = null
            val analyzer =
                FakeReceiptAnalyzer(Result.success(receipt())) {
                    ocrFinishedWhenModelRan = recognizer.finished
                }

            val result =
                coordinator(analyzer, recognizer).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            assertEquals(false, ocrFinishedWhenModelRan)
            assertTrue(result.isSuccess)
            assertEquals(1, recognizer.calls)
        }

    @Test
    fun `waits for OCR when the mode sends text`() =
        runTest {
            for (mode in listOf(ExtractionMode.IMAGE_AND_TEXT, ExtractionMode.TEXT_ONLY)) {
                val recognized = recognized("MERCADO", "TOTAL R$ 20,97", "12/08/2026")
                val recognizer = delayedRecognizer(recognized)
                var ocrFinishedWhenModelRan: Boolean? = null
                val analyzer =
                    FakeReceiptAnalyzer(Result.success(receipt())) {
                        ocrFinishedWhenModelRan = recognizer.finished
                    }

                coordinator(analyzer, recognizer)
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, mode = mode)

                assertEquals("$mode", true, ocrFinishedWhenModelRan)
                assertEquals("$mode", recognized.text, analyzer.ocrText)
            }
        }

    @Test
    fun `continues with model when OCR returns null`() =
        runTest {
            val analyzer = FakeReceiptAnalyzer(Result.success(receipt()))
            val result =
                coordinator(analyzer, FakeRecognizer(null))
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            assertEquals(listOf(ExtractionWarning.OCR_UNAVAILABLE), success(result).warnings)
            assertNull(analyzer.ocrText)
        }

    @Test
    fun `continues with model when OCR fails`() =
        runTest {
            val recognizer =
                object : ReceiptTextRecognizer {
                    override suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText =
                        throw IllegalStateException("ML Kit indisponível")
                }

            val result =
                coordinator(FakeReceiptAnalyzer(Result.success(receipt())), recognizer)
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            assertEquals(listOf(ExtractionWarning.OCR_UNAVAILABLE), success(result).warnings)
        }

    @Test
    fun `falls back to local parser on network failure`() =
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
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            val local = success(result)
            assertEquals("MERCADO BOM DIA", local.merchantName)
            assertEquals(2097L, local.amountCents)
            assertEquals(
                listOf(ExtractionWarning.LOCAL_FALLBACK),
                local.warnings,
            )
            assertEquals(ReceiptConfidence(MEDIA, MEDIA, MEDIA, MEDIA), local.confidence)
            assertEquals(recognized.text, local.rawText)
        }

    @Test
    fun `falls back to local parser on any model failure`() =
        runTest {
            val analyzer = FakeReceiptAnalyzer(Result.failure(IllegalStateException("app check failed")))
            val result =
                coordinator(
                    analyzer,
                    FakeRecognizer(recognized("MERCADO", "TOTAL 20,97", "12/08/2026")),
                ).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            assertTrue(success(result).warnings.contains(ExtractionWarning.LOCAL_FALLBACK))
        }

    @Test
    fun `falls back when typed content error is returned`() =
        runTest {
            val analyzer =
                FakeReceiptAnalyzer(
                    Result.failure(ReceiptAnalysisFailure(ReceiptError.CONTEUDO_BLOQUEADO)),
                )
            val result =
                coordinator(
                    analyzer,
                    FakeRecognizer(recognized("MERCADO", "TOTAL 20,97", "12/08/2026")),
                ).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            assertTrue(success(result).warnings.contains(ExtractionWarning.LOCAL_FALLBACK))
        }

    @Test
    fun `falls back locally in every mode`() =
        runTest {
            for (mode in ExtractionMode.entries) {
                val analyzer = FakeReceiptAnalyzer(Result.failure(IllegalStateException("model unavailable")))

                val result =
                    coordinator(analyzer, FakeRecognizer(recognized("MERCADO", "TOTAL 20,97", "12/08/2026")))
                        .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES, mode = mode)

                val local = success(result)
                assertEquals("$mode", "MERCADO", local.merchantName)
                assertEquals("$mode", 2097L, local.amountCents)
                assertEquals("$mode", listOf(ExtractionWarning.LOCAL_FALLBACK), local.warnings)
            }
        }

    @Test
    fun `returns local entry failure when model fails and OCR has no text`() =
        runTest {
            val result =
                coordinator(
                    FakeReceiptAnalyzer(Result.failure(IllegalStateException("model unavailable"))),
                    FakeRecognizer(null),
                ).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            assertTrue(result.exceptionOrNull() is LocalReceiptAnalysisException)
        }

    @Test
    fun `returns local entry failure when OCR has no amount`() =
        runTest {
            val result =
                coordinator(
                    FakeReceiptAnalyzer(Result.failure(IllegalStateException("model unavailable"))),
                    FakeRecognizer(recognized("MERCADO BOM DIA", "RUA DAS FLORES", "12/08/2026")),
                ).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)

            assertTrue(result.exceptionOrNull() is LocalReceiptAnalysisException)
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
                assertTrue(exception.causedBy(cancellation))
            }
        }

    @Test
    fun `propagates cancellation from model`() =
        runTest {
            val cancellation = CancellationException("cancelled")
            val analyzer =
                object : ReceiptAnalyzer {
                    override suspend fun analyzeReceipt(
                        bitmap: Bitmap,
                        categories: List<ExpenseCategory>,
                        ocrText: String?,
                        mode: ExtractionMode,
                    ): Result<ExtractedReceiptData> = throw cancellation
                }

            try {
                coordinator(analyzer, delayedRecognizer())
                    .analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)
                throw AssertionError("CancellationException should be propagated")
            } catch (exception: CancellationException) {
                assertTrue(exception.causedBy(cancellation))
            }
        }

    @Test
    fun `cancels a pending model call when OCR is cancelled`() =
        runTest {
            val cancellation = CancellationException("cancelled")
            var modelCallCancelled = false
            val analyzer =
                object : ReceiptAnalyzer {
                    override suspend fun analyzeReceipt(
                        bitmap: Bitmap,
                        categories: List<ExpenseCategory>,
                        ocrText: String?,
                        mode: ExtractionMode,
                    ): Result<ExtractedReceiptData> {
                        try {
                            delay(10_000)
                        } catch (exception: CancellationException) {
                            modelCallCancelled = true
                            throw exception
                        }
                        return Result.success(receipt())
                    }
                }
            val recognizer =
                object : ReceiptTextRecognizer {
                    override suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText? {
                        delay(1_000)
                        throw cancellation
                    }
                }

            try {
                coordinator(analyzer, recognizer).analyze(bitmap(), ExpenseCategory.DEFAULT_CATEGORIES)
                throw AssertionError("CancellationException should be propagated")
            } catch (exception: CancellationException) {
                assertTrue(exception.causedBy(cancellation))
            }
            assertTrue(modelCallCancelled)
        }

    /** O `await` de um `async` pode reentregar uma cópia da exceção, com a original na causa. */
    private fun CancellationException.causedBy(expected: CancellationException): Boolean {
        var current: Throwable? = this
        while (current != null) {
            if (current === expected) return true
            current = current.cause?.takeUnless { it === current }
        }
        return false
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

    private fun delayedRecognizer(
        result: RecognizedReceiptText? = recognized("MERCADO", "TOTAL R$ 20,97", "12/08/2026"),
    ) = FakeRecognizer(result, delayMillis = 1_000)

    private class FakeRecognizer(
        private val result: RecognizedReceiptText?,
        private val delayMillis: Long = 0L,
    ) : ReceiptTextRecognizer {
        var calls = 0
            private set
        var finished = false
            private set

        override suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText? {
            calls++
            delay(delayMillis)
            finished = true
            return result
        }
    }

    private class FakeReceiptAnalyzer(
        private val result: Result<ExtractedReceiptData>,
        private val onCall: () -> Unit = {},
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
            onCall()
            return result
        }
    }

    private companion object {
        val TODAY = LocalDate.of(2026, 11, 28)
        val ZONE = ZoneId.of("America/Sao_Paulo")
        val MEDIA = FieldConfidence.MEDIA
    }
}
