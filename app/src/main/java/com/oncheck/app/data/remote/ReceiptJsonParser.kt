package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.FieldConfidence
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.QuantityFormatter
import com.oncheck.app.domain.model.ReceiptConfidence
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

sealed interface ReceiptParseResult {
    data class Success(
        val data: ExtractedReceiptData,
    ) : ReceiptParseResult

    data class Failure(
        val message: String,
    ) : ReceiptParseResult
}

object ReceiptJsonParser {
    private val decoder =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    private val dateFormatters =
        listOf(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT),
        )

    fun parse(
        json: String,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
        categories: List<ExpenseCategory> = ExpenseCategory.DEFAULT_CATEGORIES,
    ): ReceiptParseResult =
        try {
            val receipt = decoder.decodeFromString<ReceiptJsonPayload>(removeMarkdownFence(json))
            val merchantName =
                receipt.merchantName
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
                    ?: return ReceiptParseResult.Failure("O estabelecimento não foi identificado.")
            val amountCents =
                receipt.amount
                    ?.asAmountText()
                    ?.let(MoneyFormatter::centsFromText)
                    ?: return ReceiptParseResult.Failure("Não foi possível ler o valor da nota.")
            val parsedDate = receipt.date?.let(::parseDate)
            val resolvedCategory = resolveCategory(receipt.category, categories)
            val items = parseItems(receipt.items)

            ReceiptParseResult.Success(
                ExtractedReceiptData(
                    merchantName = merchantName,
                    amountCents = amountCents,
                    date = (parsedDate ?: today).atStartOfDay(zone).toInstant().toEpochMilli(),
                    category = resolvedCategory.category,
                    items = items,
                    confidence =
                        ReceiptConfidence(
                            merchantName = receipt.confidence?.merchantName ?: FieldConfidence.MEDIA,
                            amount = receipt.confidence?.amount ?: FieldConfidence.MEDIA,
                            date =
                                if (parsedDate == null) {
                                    FieldConfidence.BAIXA
                                } else {
                                    receipt.confidence?.date ?: FieldConfidence.MEDIA
                                },
                            category =
                                if (resolvedCategory.isKnown) {
                                    receipt.confidence?.category ?: FieldConfidence.MEDIA
                                } else {
                                    FieldConfidence.BAIXA
                                },
                        ),
                ),
            )
        } catch (_: Exception) {
            ReceiptParseResult.Failure("A IA não retornou um resultado legível.")
        }

    private fun JsonElement.asAmountText(): String? {
        val primitive = this as? JsonPrimitive ?: return null
        if (!primitive.isString && primitive.content.toDoubleOrNull() == null) return null
        return primitive.content
    }

    private fun parseItems(value: JsonElement?): List<ExpenseItem> =
        (value as? JsonArray)
            ?.mapNotNull { element -> parseItem(element as? JsonObject) }
            .orEmpty()

    private fun parseItem(payload: JsonObject?): ExpenseItem? {
        if (payload == null) return null
        val namePrimitive = payload["name"] as? JsonPrimitive ?: return null
        if (!namePrimitive.isString) return null
        val name = namePrimitive.content.trim().takeIf(String::isNotEmpty) ?: return null
        val quantity =
            (payload["quantity"] as? JsonPrimitive)
                ?.content
                ?.let(QuantityFormatter::parse)
                ?: return null
        val unitPriceCents =
            (payload["unitPrice"] as? JsonPrimitive)
                ?.asAmountText()
                ?.let(MoneyFormatter::centsFromText)
                ?: return null
        if (unitPriceCents <= 0) return null
        return runCatching {
            ExpenseItem(
                name = name,
                quantity = quantity,
                unitPriceCents = unitPriceCents,
            )
        }.getOrNull()
    }

    private fun parseDate(value: String): LocalDate? =
        dateFormatters.firstNotNullOfOrNull { formatter ->
            runCatching { LocalDate.parse(value, formatter) }.getOrNull()
        }

    private fun resolveCategory(
        value: String?,
        categories: List<ExpenseCategory>,
    ): ResolvedCategory {
        val category = value?.let { id -> categories.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) } }
        if (category != null) return ResolvedCategory(category, isKnown = true)

        val fallback =
            categories.firstOrNull { it.id == ExpenseCategory.OUTROS.id }
                ?: categories.firstOrNull()
                ?: ExpenseCategory.OUTROS
        return ResolvedCategory(fallback, isKnown = false)
    }

    private fun removeMarkdownFence(value: String): String {
        val trimmed = value.trim()
        if (!trimmed.startsWith("```") || !trimmed.endsWith("```")) return trimmed

        val firstLineEnd = trimmed.indexOf('\n')
        return if (firstLineEnd < 0) {
            trimmed.removePrefix("```").removeSuffix("```").trim()
        } else {
            trimmed.substring(firstLineEnd + 1).removeSuffix("```").trim()
        }
    }

    private data class ResolvedCategory(
        val category: ExpenseCategory,
        val isKnown: Boolean,
    )

    @Serializable
    private data class ReceiptJsonPayload(
        val merchantName: String? = null,
        val amount: JsonElement? = null,
        val date: String? = null,
        val category: String? = null,
        val confidence: ReceiptConfidencePayload? = null,
        val items: JsonElement? = null,
    )

    @Serializable
    private data class ReceiptConfidencePayload(
        val merchantName: FieldConfidence? = null,
        val amount: FieldConfidence? = null,
        val date: FieldConfidence? = null,
        val category: FieldConfidence? = null,
    )
}
