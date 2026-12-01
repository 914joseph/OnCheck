package com.oncheck.app.data.remote

import android.graphics.Bitmap
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.ZoneId

class GeminiReceiptAnalyzer(
    private val apiKey: String,
) : ReceiptAnalyzer {
    private val model by lazy {
        GenerativeModel(
            modelName = MODEL_NAME,
            apiKey = apiKey,
        )
    }

    override suspend fun analyzeReceipt(
        bitmap: Bitmap,
        categories: List<ExpenseCategory>,
    ): Result<ExtractedReceiptData> {
        if (apiKey.isBlank()) {
            return Result.failure(IllegalStateException("Configure GEMINI_API_KEY em local.properties."))
        }

        return try {
            val response =
                model.generateContent(
                    content {
                        image(bitmap)
                        text(buildReceiptPrompt(categories))
                    },
                )
            val zone = ZoneId.systemDefault()
            when (
                val parsed =
                    ReceiptJsonParser.parse(
                        json = response.text.orEmpty(),
                        today = LocalDate.now(zone),
                        zone = zone,
                        categories = categories,
                    )
            ) {
                is ReceiptParseResult.Success -> Result.success(parsed.data)
                is ReceiptParseResult.Failure -> Result.failure(IllegalArgumentException(parsed.message))
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    private companion object {
        const val MODEL_NAME = "gemini-3.5-flash-lite"
    }
}

internal fun buildReceiptPrompt(categories: List<ExpenseCategory>): String {
    val categoryIds = categories.joinToString(", ") { "${it.id} (${it.label})" }
    return """
        Analise a imagem do recibo ou nota fiscal e extraia os dados com rigor.
        Escolha a categoria somente entre estes IDs e rótulos: $categoryIds.
        Responda apenas com um objeto JSON, sem Markdown ou texto adicional, com as chaves
        "merchantName", "amount", "date", "category" e "confidence".
        Não invente valores: qualquer campo que não encontrar deve ser null.
        "confidence" deve conter a confiança de cada campo ("merchantName", "amount", "date"
        e "category"): use "ALTA" quando estiver claramente legível, "MEDIA" quando houver
        dúvida e "BAIXA" quando não for encontrado ou estiver muito incerto.
        Use a data no formato yyyy-MM-dd e informe a categoria pelo ID exato, não pelo rótulo.
        """.trimIndent()
}
