package com.oncheck.app.data.remote

import android.graphics.Bitmap
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.google.ai.client.generativeai.type.generationConfig
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

class GeminiReceiptAnalyzer(
    private val apiKey: String,
) : ReceiptAnalyzer {
    private val model by lazy {
        GenerativeModel(
            modelName = MODEL_NAME,
            apiKey = apiKey,
            generationConfig =
                generationConfig {
                    responseMimeType = "application/json"
                },
        )
    }

    override suspend fun analyzeReceipt(bitmap: Bitmap): Result<ExtractedReceiptData> {
        if (apiKey.isBlank()) {
            return Result.failure(IllegalStateException("Configure GEMINI_API_KEY em local.properties."))
        }

        return try {
            val response =
                model.generateContent(
                    content {
                        image(bitmap)
                        text(RECEIPT_PROMPT)
                    },
                )
            val json = JSONObject(response.text ?: error("A IA não retornou conteúdo."))
            val merchantName = json.getString("merchantName").trim()
            require(merchantName.isNotEmpty()) { "O estabelecimento não foi identificado." }
            val amountCents =
                requireNotNull(MoneyFormatter.centsFromText(json.optString("amount"))) {
                    "Não foi possível ler o valor da nota."
                }

            Result.success(
                ExtractedReceiptData(
                    merchantName = merchantName,
                    amountCents = amountCents,
                    date = parseIsoDate(json.getString("date")),
                    category = ExpenseCategory.fromValue(json.getString("category")),
                ),
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    private fun parseIsoDate(value: String): Long =
        runCatching {
            Instant.parse(value).toEpochMilli()
        }.recoverCatching {
            OffsetDateTime.parse(value).toInstant().toEpochMilli()
        }.recoverCatching {
            LocalDate
                .parse(value)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrThrow()

    private companion object {
        const val MODEL_NAME = "gemini-3.5-flash-lite"
        const val RECEIPT_PROMPT = """
            Analise a imagem do recibo ou nota fiscal e extraia os dados com rigor.
            Responda somente com um objeto JSON válido, sem Markdown ou texto adicional,
            contendo exatamente estas chaves: "merchantName" (nome do estabelecimento),
            "amount" (valor total numérico), "date" (data em formato ISO 8601) e
            "category" (uma destas categorias: ALIMENTACAO, TRANSPORTE, LAZER, SAUDE,
            CASA ou OUTROS). Não invente valores; se a categoria não for clara, use OUTROS.
        """
    }
}
