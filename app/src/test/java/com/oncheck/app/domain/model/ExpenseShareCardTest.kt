package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.math.BigDecimal
import java.time.ZoneOffset

class ExpenseShareCardTest {
    @Test
    fun `the card keeps merchant amount date and category`() {
        val expense =
            Expense(
                id = "expense-secret-id",
                merchantName = "Padaria",
                amountCents = 1_234,
                date = 0L,
                category = ExpenseCategory.ALIMENTACAO,
                notes = "CPF 000",
                receiptPhotoPath = "/data/receipts/expense-secret-id.jpg",
                source = ExpenseSource.SCANNED,
                items =
                    listOf(
                        ExpenseItem(
                            name = "Pão francês",
                            quantity = BigDecimal("2"),
                            unitPriceCents = 100,
                        ),
                    ),
                location =
                    ExpenseLocation(
                        address = "Rua A, 10",
                        point = GeoPoint(latitude = -23.5505, longitude = -46.6333),
                    ),
            )

        val card = ExpenseShareCard.from(expense, ZoneOffset.UTC)
        val visible = card.visibleLines().joinToString("\n")

        assertEquals("Padaria", card.merchantName)
        assertEquals("R$ 12,34", card.amountLabel)
        assertEquals("01/01/1970", card.dateLabel)
        assertEquals("Alimentação", card.categoryLabel)
        assertFalse(visible.contains("expense-secret-id"))
        assertFalse(visible.contains("CPF 000"))
        assertFalse(visible.contains("Rua A, 10"))
        assertFalse(visible.contains("Pão francês"))
        assertFalse(visible.contains("/data/receipts"))
        assertFalse(visible.contains("SCANNED"))
    }
}
