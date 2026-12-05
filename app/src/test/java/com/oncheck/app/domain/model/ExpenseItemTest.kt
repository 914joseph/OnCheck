package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal

class ExpenseItemTest {
    @Test
    fun `subtotal multiplies integer quantity by unit price`() {
        val item = item(quantity = "6", unitPriceCents = 125)

        assertEquals(750L, item.subtotalCents)
    }

    @Test
    fun `subtotal rounds fractional quantity to the nearest cent`() {
        assertEquals(1499L, item(quantity = "1.5", unitPriceCents = 999).subtotalCents)
        assertEquals(100L, item(quantity = "0.333", unitPriceCents = 300).subtotalCents)
    }

    @Test
    fun `total sums the subtotals`() {
        val items =
            listOf(
                item(quantity = "6", unitPriceCents = 125),
                item(quantity = "2", unitPriceCents = 700),
                item(quantity = "1", unitPriceCents = 2200),
            )

        assertEquals(4350L, ExpenseItem.totalCents(items))
    }

    @Test
    fun `total of an empty list is zero`() {
        assertEquals(0L, ExpenseItem.totalCents(emptyList()))
    }

    @Test
    fun `rejects a blank name`() {
        assertThrows(IllegalArgumentException::class.java) {
            item(name = "   ")
        }
    }

    @Test
    fun `rejects a non positive quantity`() {
        assertThrows(IllegalArgumentException::class.java) {
            item(quantity = "0")
        }
        assertThrows(IllegalArgumentException::class.java) {
            item(quantity = "-1")
        }
    }

    @Test
    fun `accepts the largest subtotal that fits in cents`() {
        assertEquals(Long.MAX_VALUE, item(quantity = "9223372036854775807", unitPriceCents = 1).subtotalCents)
    }

    @Test
    fun `rejects a subtotal that does not fit in cents`() {
        assertThrows(IllegalArgumentException::class.java) {
            item(quantity = "99999999999999999", unitPriceCents = 100)
        }
    }

    @Test
    fun `rejects a non positive unit price`() {
        assertThrows(IllegalArgumentException::class.java) {
            item(unitPriceCents = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            item(unitPriceCents = -1)
        }
    }

    private fun item(
        name: String = "Pão francês",
        quantity: String = "1",
        unitPriceCents: Long = 100,
    ) = ExpenseItem(
        name = name,
        quantity = BigDecimal(quantity),
        unitPriceCents = unitPriceCents,
    )
}
