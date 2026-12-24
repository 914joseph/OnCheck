package com.oncheck.app.ui.screens.scanner

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.oncheck.app.R
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.receipt.AnalysisStep
import com.oncheck.app.domain.receipt.ExtractionMode
import com.oncheck.app.domain.receipt.ReceiptAnalysisCoordinator
import com.oncheck.app.domain.receipt.RecognizedReceiptText
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import com.oncheck.app.domain.repository.ReceiptTextRecognizer
import com.oncheck.app.testing.FakeExpenseRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScannerViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `analysis starts loading and succeeds with the image path`() =
        runTest(dispatcher) {
            val release = CompletableDeferred<Unit>()
            val viewModel = viewModel(analyzer = DelayedAnalyzer(release, Result.success(receipt())))
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

            viewModel.analyzeReceipt(bitmap, "foto.jpg")
            runCurrent()

            assertEquals(UiState.Loading, viewModel.uiState.value)
            assertEquals(AnalysisStep.INTERPRETING, viewModel.analysisStep.value)

            release.complete(Unit)
            runCurrent()

            val state = viewModel.uiState.value as UiState.Success
            assertEquals("foto.jpg", state.data.imagePath)
            assertNull(viewModel.analysisStep.value)
        }

    @Test
    fun `a failed analysis shows the unknown receipt error`() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    analyzer = ImmediateAnalyzer(Result.failure(IOException("falhou"))),
                    recognizer = ImmediateRecognizer(RecognizedReceiptText("xyz", listOf("xyz"))),
                )
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

            viewModel.analyzeReceipt(bitmap, "foto.jpg")
            runCurrent()

            val state = viewModel.uiState.value as UiState.Error
            assertEquals(context.getString(R.string.scanner_local_analysis_failed), state.message)
            assertNull(viewModel.analysisStep.value)
        }

    private fun viewModel(
        analyzer: ReceiptAnalyzer,
        recognizer: ReceiptTextRecognizer = ImmediateRecognizer(),
    ) = ScannerViewModel(
        context = context,
        analysisCoordinator =
            ReceiptAnalysisCoordinator(
                modelAnalyzer = analyzer,
                recognizer = recognizer,
                today = { LocalDate.of(2026, 12, 20) },
                zone = { ZoneId.of("America/Sao_Paulo") },
            ),
        debugExtractionMode = DebugExtractionMode(context),
        repository = FakeExpenseRepository(),
        photoStore = ReceiptPhotoStore(context),
    )

    private fun receipt() =
        ExtractedReceiptData(
            merchantName = "Padaria",
            amountCents = 1_250,
            date = 1L,
            category = ExpenseCategory.ALIMENTACAO,
        )

    private class ImmediateRecognizer(
        private val result: RecognizedReceiptText =
            RecognizedReceiptText("PADARIA\nTOTAL 12,50", listOf("PADARIA", "TOTAL 12,50")),
    ) : ReceiptTextRecognizer {
        override suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText = result
    }

    private class ImmediateAnalyzer(
        private val result: Result<ExtractedReceiptData>,
    ) : ReceiptAnalyzer {
        override suspend fun analyzeReceipt(
            bitmap: Bitmap,
            categories: List<ExpenseCategory>,
            ocrText: String?,
            mode: ExtractionMode,
        ): Result<ExtractedReceiptData> = result
    }

    private class DelayedAnalyzer(
        private val release: CompletableDeferred<Unit>,
        private val result: Result<ExtractedReceiptData>,
    ) : ReceiptAnalyzer {
        override suspend fun analyzeReceipt(
            bitmap: Bitmap,
            categories: List<ExpenseCategory>,
            ocrText: String?,
            mode: ExtractionMode,
        ): Result<ExtractedReceiptData> {
            release.await()
            return result
        }
    }
}
