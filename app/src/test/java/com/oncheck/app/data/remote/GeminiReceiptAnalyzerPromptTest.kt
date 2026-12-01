package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.ExpenseCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiReceiptAnalyzerPromptTest {
    @Test
    fun `prompt includes custom category id and field confidence instructions`() {
        val prompt = buildReceiptPrompt(listOf(ExpenseCategory("custom:123", "Pet")))

        assertTrue(prompt.contains("custom:123 (Pet)"))
        assertTrue(prompt.contains("\"merchantName\", \"amount\", \"date\", \"category\" e \"confidence\""))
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
}
