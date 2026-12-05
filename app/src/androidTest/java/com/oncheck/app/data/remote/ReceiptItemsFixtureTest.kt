package com.oncheck.app.data.remote

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.QuantityFormatter
import com.oncheck.app.domain.receipt.ExtractionMode
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Verificação opt-in da extração real de itens nas seis fixtures sintéticas.
 *
 * Rode com `-Pandroid.testInstrumentationRunnerArguments.aiFixtures=true` e um emulador com
 * Google Play Services e internet. Sem o argumento, o teste é ignorado.
 */
@RunWith(AndroidJUnit4::class)
class ReceiptItemsFixtureTest {
    @Test
    fun extractsSixSyntheticReceiptsAndComparesWithGabarito() =
        runBlocking {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val enabled = InstrumentationRegistry.getArguments().getString(ARGUMENT) == "true"
            if (!enabled) {
                Log.i(TAG, "Verificação real da IA é opt-in: rode com $ARGUMENT=true para executá-la.")
            }
            assumeTrue(
                "Verificação real da IA desativada; use $ARGUMENT=true para executar.",
                enabled,
            )

            val assets = instrumentation.context.assets
            val fixtures =
                assets.open("$ASSET_DIRECTORY/gabarito.json").bufferedReader().use { reader ->
                    json.decodeFromString<List<Fixture>>(reader.readText())
                }
            val recognizer = MlKitReceiptTextRecognizer(instrumentation.targetContext.applicationContext)
            val analyzer = GeminiReceiptAnalyzer()
            val report = StringBuilder("Verificação das fixtures sintéticas\n")
            var allPassed = true

            for (fixture in fixtures) {
                val results = mutableListOf<String>()
                val observations = mutableListOf<String>()
                val bitmap =
                    assets.open("$ASSET_DIRECTORY/${fixture.file}").use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                if (bitmap == null) {
                    results.add("não foi possível abrir a imagem")
                } else {
                    try {
                        val ocr = recognizer.recognize(bitmap)
                        if (ocr == null) {
                            results.add("OCR não reconheceu texto")
                        } else {
                            observations.add("OCR: ${ocr.text.length} caracteres")
                        }
                        val analysis =
                            analyzer.analyzeReceipt(
                                bitmap = bitmap,
                                categories = ExpenseCategory.DEFAULT_CATEGORIES,
                                ocrText = ocr?.text,
                                mode = ExtractionMode.IMAGE_AND_TEXT,
                            )
                        val data = analysis.getOrNull()
                        if (data == null) {
                            val error = analysis.exceptionOrNull()
                            results.add("falha na análise: ${error?.message ?: error?.javaClass?.simpleName}")
                        } else {
                            compareFixture(fixture, data, results)
                            observations.addAll(describeRead(data))
                        }
                    } catch (exception: Exception) {
                        results.add("exceção: ${exception.message ?: exception.javaClass.simpleName}")
                    } finally {
                        bitmap.recycle()
                    }
                }
                if (results.isNotEmpty()) {
                    allPassed = false
                }
                report.appendResult(fixture.file, results, observations)
            }

            report.lines().filter { it.isNotEmpty() }.forEach { line -> Log.i(TAG, line) }
            assertTrue(report.toString(), allPassed)
        }

    private fun compareFixture(
        fixture: Fixture,
        data: ExtractedReceiptData,
        results: MutableList<String>,
    ) {
        if (normalize(data.merchantName) != normalize(fixture.merchantName)) {
            results.add("estabelecimento esperado \"${fixture.merchantName}\", lido \"${data.merchantName}\"")
        }
        if (data.amountCents != fixture.amountCents) {
            results.add("total esperado ${fixture.amountCents}, lido ${data.amountCents}")
        }
        val readDate = data.readDate()
        if (readDate != LocalDate.parse(fixture.date)) {
            results.add("data esperada ${fixture.date}, lida $readDate")
        }
        if (data.category.id != fixture.categoryId) {
            results.add("categoria esperada ${fixture.categoryId}, lida ${data.category.id}")
        }
        if (data.items.size != fixture.items.size) {
            results.add("itens esperados ${fixture.items.size}, lidos ${data.items.size}: ${formatItems(data.items)}")
            return
        }
        fixture.items.zip(data.items).forEachIndexed { index, (expected, actual) ->
            val position = index + 1
            if (normalize(actual.name) != normalize(expected.name)) {
                results.add("item $position: nome esperado \"${expected.name}\", lido \"${actual.name}\"")
            }
            val expectedQuantity = BigDecimal.valueOf(expected.quantity)
            if (actual.quantity.compareTo(expectedQuantity) != 0) {
                results.add("item $position: quantidade esperada $expectedQuantity, lida ${actual.quantity}")
            }
            if (actual.unitPriceCents != expected.unitPriceCents) {
                results.add(
                    "item $position: valor unitário esperado ${expected.unitPriceCents}, lido ${actual.unitPriceCents}",
                )
            }
        }
    }

    private fun StringBuilder.appendResult(
        file: String,
        failures: List<String>,
        observations: List<String>,
    ) {
        appendLine("$file: ${if (failures.isEmpty()) "ok" else "falhou"}")
        observations.forEach { observation -> appendLine("  · $observation") }
        failures.forEach { failure -> appendLine("  - $failure") }
    }

    /** O que a IA leu, para o relatório comparar com o gabarito. */
    private fun describeRead(data: ExtractedReceiptData): List<String> {
        val general =
            "lido: ${data.merchantName} · ${MoneyFormatter.formatPlain(data.amountCents)} · " +
                "${data.readDate()} · ${data.category.id}"
        val items =
            data.items.mapIndexed { index, item ->
                "item ${index + 1}: ${item.name} · ${QuantityFormatter.format(item.quantity)} × " +
                    MoneyFormatter.formatPlain(item.unitPriceCents)
            }
        return listOf(general) + items
    }

    private fun ExtractedReceiptData.readDate(): LocalDate =
        Instant
            .ofEpochMilli(date)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()

    private fun formatItems(items: List<ExpenseItem>): String =
        items.joinToString { item -> "${item.name} (${item.quantity} x ${item.unitPriceCents})" }

    private fun normalize(value: String): String =
        Normalizer
            .normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .uppercase()
            .replace(Regex("\\s+"), " ")
            .trim()

    @Serializable
    private data class Fixture(
        val file: String,
        val categoryId: String,
        val merchantName: String,
        val amountCents: Long,
        val date: String,
        val items: List<ExpectedItem>,
    )

    @Serializable
    private data class ExpectedItem(
        val name: String,
        val quantity: Double,
        val unitPriceCents: Long,
    )

    private companion object {
        const val ARGUMENT = "aiFixtures"
        const val ASSET_DIRECTORY = "receipts"
        const val TAG = "OnCheckFixtures"
        val json = Json { ignoreUnknownKeys = true }
    }
}
