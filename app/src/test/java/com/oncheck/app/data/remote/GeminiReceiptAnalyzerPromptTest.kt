package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.receipt.ExtractionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiReceiptAnalyzerPromptTest {
    @Test
    fun `prompt includes custom category id and field confidence instructions`() {
        val prompt = buildReceiptPrompt(listOf(ExpenseCategory("custom:123", "Pet")))

        assertTrue(prompt.contains("custom:123 (Pet)"))
        assertTrue(
            prompt.contains("\"merchantName\", \"amount\", \"date\", \"category\", \"confidence\" e \"items\""),
        )
        assertTrue(prompt.contains("\"ALTA\""))
        assertTrue(prompt.contains("\"MEDIA\""))
        assertTrue(prompt.contains("\"BAIXA\""))
        assertTrue(prompt.contains("null"))
    }

    @Test
    fun `response schema allows missing fields and restricts categories`() {
        val schema = buildReceiptResponseSchema(listOf(ExpenseCategory("custom:123", "Pet")))

        assertEquals("OBJECT", schema.type)
        assertEquals(true, schema.properties?.get("merchantName")?.nullable)
        assertEquals(listOf("custom:123"), schema.properties?.get("category")?.enum)
    }

    @Test
    fun `response schema describes items with name quantity and unit price`() {
        val schema = buildReceiptResponseSchema(listOf(ExpenseCategory.ALIMENTACAO))

        val items = schema.properties?.get("items")
        assertEquals("ARRAY", items?.type)
        assertEquals(true, items?.nullable)
        assertEquals("OBJECT", items?.items?.type)
        val itemProperties = items?.items?.properties
        assertEquals(setOf("name", "quantity", "unitPrice"), itemProperties?.keys)
        assertEquals("STRING", itemProperties?.get("name")?.type)
        assertEquals("NUMBER", itemProperties?.get("quantity")?.type)
        assertEquals("NUMBER", itemProperties?.get("unitPrice")?.type)
    }

    @Test
    fun `prompt asks for items without inventing or changing the total`() {
        val prompt = buildReceiptPrompt(listOf(ExpenseCategory.ALIMENTACAO))

        assertTrue(prompt.contains("\"items\""))
        assertTrue(prompt.contains("quantidade, inclusive fracionária"))
        assertTrue(prompt.contains("valor unitário em reais"))
        assertTrue(prompt.contains("\"items\": []"))
        assertTrue(prompt.contains("não invente itens"))
    }

    @Test
    fun `image and text prompt treats OCR as fallible and image as primary`() {
        val prompt =
            buildReceiptPrompt(
                listOf(ExpenseCategory.ALIMENTACAO),
                "TOTAL R$ 20,97",
                ExtractionMode.IMAGE_AND_TEXT,
            )

        assertTrue(prompt.contains("reconhecido por OCR e pode conter erros"))
        assertTrue(prompt.contains("A imagem é a fonte principal"))
        assertTrue(prompt.contains("TOTAL R$ 20,97"))
    }

    @Test
    fun `text-only prompt includes OCR without requesting image input`() {
        val prompt =
            buildReceiptPrompt(
                listOf(ExpenseCategory.ALIMENTACAO),
                "TOTAL R$ 20,97",
                ExtractionMode.TEXT_ONLY,
            )

        assertTrue(prompt.contains("Analise somente o texto"))
        assertTrue(prompt.contains("TOTAL R$ 20,97"))
    }
}
