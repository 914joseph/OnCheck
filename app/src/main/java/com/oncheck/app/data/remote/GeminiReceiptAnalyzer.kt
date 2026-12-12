package com.oncheck.app.data.remote

import android.graphics.Bitmap
import android.util.Log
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
import com.oncheck.app.domain.model.ReceiptAnalysisFailure
import com.oncheck.app.domain.model.ReceiptError
import com.oncheck.app.domain.receipt.ExtractionMode
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

class GeminiReceiptAnalyzer : ReceiptAnalyzer {
    override suspend fun analyzeReceipt(
        bitmap: Bitmap,
        categories: List<ExpenseCategory>,
        ocrText: String?,
        mode: ExtractionMode,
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
                        if (mode != ExtractionMode.TEXT_ONLY) image(bitmap)
                        text(buildReceiptPrompt(receiptCategories, ocrText, mode))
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
                is ReceiptParseResult.Failure -> {
                    Log.w(TAG, "Resposta da IA sem os campos da nota: ${parsed.message}")
                    Result.failure(ReceiptAnalysisException(ReceiptError.CONTEUDO_BLOQUEADO))
                }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(
                TAG,
                "Análise por IA falhou: ${exception.javaClass.simpleName} (${exception.toReceiptError()})",
            )
            Result.failure(exception)
        }

    private companion object {
        const val TAG = "GeminiReceiptAnalyzer"

        // Revise este modelo a cada fase de IA.
        const val MODEL_NAME = "gemini-3.5-flash-lite"
    }
}

internal fun Throwable.toReceiptError(): ReceiptError {
    var current: Throwable? = this
    while (current != null) {
        when (current) {
            is ReceiptAnalysisFailure -> return current.receiptError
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
    receiptError: ReceiptError,
) : ReceiptAnalysisFailure(receiptError)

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
                "items" to
                    Schema.array(
                        Schema.obj(
                            properties =
                                mapOf(
                                    "name" to Schema.string(nullable = true),
                                    "quantity" to Schema.double(nullable = true),
                                    "unitPrice" to Schema.double(nullable = true),
                                ),
                            nullable = true,
                        ),
                        nullable = true,
                    ),
            ),
    )
}

internal fun buildReceiptPrompt(categories: List<ExpenseCategory>): String =
    buildReceiptPrompt(categories, "Analise a imagem do recibo ou nota fiscal e extraia os dados com rigor.")

private fun buildReceiptPrompt(
    categories: List<ExpenseCategory>,
    instruction: String,
): String {
    val categoryIds = categories.joinToString(", ") { "${it.id} (${it.label})" }
    return """
        $instruction
        Escolha a categoria somente entre estes IDs e rótulos: $categoryIds.
        Responda apenas com um objeto JSON, sem Markdown ou texto adicional, com as chaves
        "merchantName", "amount", "date", "category", "confidence" e "items".
        Não invente valores: qualquer campo que não encontrar deve ser null.
        "confidence" deve conter a confiança de cada campo ("merchantName", "amount", "date"
        e "category"): use "ALTA" quando estiver claramente legível, "MEDIA" quando houver
        dúvida e "BAIXA" quando não for encontrado ou estiver muito incerto.
        Use a data no formato yyyy-MM-dd e informe a categoria pelo ID exato, não pelo rótulo.
        "items" deve ser uma lista dos produtos ou serviços da nota. Cada item tem "name",
        "quantity" e "unitPrice". "quantity" é a quantidade, inclusive fracionária (ex.: 1.5);
        "unitPrice" é o valor unitário em reais (ex.: 7.00), não em centavos.
        Inclua apenas linhas de produtos ou serviços: não inclua subtotal, total, desconto ou
        tributo. Se não houver itens legíveis, devolva "items": [] e não invente itens para
        completar a soma.
        """.trimIndent()
}

internal fun buildReceiptPrompt(
    categories: List<ExpenseCategory>,
    ocrText: String?,
    mode: ExtractionMode,
): String {
    val basePrompt =
        buildReceiptPrompt(
            categories,
            if (mode == ExtractionMode.TEXT_ONLY) {
                "Analise somente o texto do recibo e extraia os dados com rigor."
            } else {
                "Analise a imagem do recibo ou nota fiscal e extraia os dados com rigor."
            },
        )
    return when (mode) {
        ExtractionMode.IMAGE_ONLY -> basePrompt
        ExtractionMode.IMAGE_AND_TEXT ->
            """
            $basePrompt

            O texto a seguir foi reconhecido por OCR e pode conter erros. A imagem é a fonte principal;
            use o texto como referência para conferir os caracteres exatos.
            Texto do OCR:
            ${ocrText.orEmpty()}
            """.trimIndent()
        ExtractionMode.TEXT_ONLY ->
            """
            $basePrompt

            Texto reconhecido por OCR:
            ${ocrText.orEmpty()}
            """.trimIndent()
    }
}
