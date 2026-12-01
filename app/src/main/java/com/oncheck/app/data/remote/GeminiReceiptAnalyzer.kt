package com.oncheck.app.data.remote

import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.ReceiptError
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

class GeminiReceiptAnalyzer : ReceiptAnalyzer {
    override suspend fun analyzeReceipt(
        bitmap: Bitmap,
        categories: List<ExpenseCategory>,
    ): Result<ExtractedReceiptData> =
        try {
            val receiptCategories = categories.ifEmpty { ExpenseCategory.DEFAULT_CATEGORIES }
            val model =
                Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                    modelName = MODEL_NAME,
                    generationConfig =
                        generationConfig {
                            responseMimeType = "application/json"
                            responseSchema = buildReceiptResponseSchema(receiptCategories)
                        },
                )
            val response =
                model.generateContent(
                    content {
                        image(bitmap)
                        text(buildReceiptPrompt(receiptCategories))
                    },
                )
            val zone = ZoneId.systemDefault()
            when (
                val parsed =
                    ReceiptJsonParser.parse(
                        json = response.text.orEmpty(),
                        today = LocalDate.now(zone),
                        zone = zone,
                        categories = receiptCategories,
                    )
            ) {
                is ReceiptParseResult.Success -> Result.success(parsed.data)
                is ReceiptParseResult.Failure ->
                    Result.failure(ReceiptAnalysisException(ReceiptError.CONTEUDO_BLOQUEADO))
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }

    private companion object {
        // Revise este modelo a cada fase de IA.
        const val MODEL_NAME = "gemini-3.5-flash-lite"
    }
}

internal fun Throwable.toReceiptError(): ReceiptError {
    var current: Throwable? = this
    while (current != null) {
        when (current) {
            is ReceiptAnalysisException -> return current.receiptError
            is IOException -> return ReceiptError.SEM_CONEXAO
            is QuotaExceededException -> return ReceiptError.LIMITE_DE_USO
            is ContentBlockedException, is PromptBlockedException -> return ReceiptError.CONTEUDO_BLOQUEADO
            is RequestTimeoutException -> return ReceiptError.TEMPO_ESGOTADO
        }
        val cause = current.cause
        current = if (cause === current) null else cause
    }
    return ReceiptError.DESCONHECIDO
}

internal class ReceiptAnalysisException(
    val receiptError: ReceiptError,
) : Exception()

internal fun buildReceiptResponseSchema(categories: List<ExpenseCategory>): Schema {
    val categoryIds = categories.map { it.id }.ifEmpty { listOf(ExpenseCategory.OUTROS.id) }
    val confidenceLevels = listOf("ALTA", "MEDIA", "BAIXA")
    return Schema.obj(
        properties =
            mapOf(
                "merchantName" to Schema.string(nullable = true),
                "amount" to Schema.double(nullable = true),
                "date" to Schema.string(nullable = true),
                "category" to Schema.enumeration(values = categoryIds, nullable = true),
                "confidence" to
                    Schema.obj(
                        properties =
                            mapOf(
                                "merchantName" to Schema.enumeration(values = confidenceLevels, nullable = true),
                                "amount" to Schema.enumeration(values = confidenceLevels, nullable = true),
                                "date" to Schema.enumeration(values = confidenceLevels, nullable = true),
                                "category" to Schema.enumeration(values = confidenceLevels, nullable = true),
                            ),
                        nullable = true,
                    ),
            ),
    )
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
