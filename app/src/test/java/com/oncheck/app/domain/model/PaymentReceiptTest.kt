package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentReceiptTest {
    @Test
    fun `object path joins family and payment`() {
        assertEquals("fam-1/pay-1.jpg", PaymentReceipt.objectPath("fam-1", "pay-1"))
        assertTrue(PaymentReceipt.isObjectPath("fam-1/pay-1.jpg"))
    }

    @Test
    fun `signed url is not a stored path`() {
        assertFalse(PaymentReceipt.isStoredPath("https://example.test/sign/receipts/fam-1/pay-1.jpg"))
        assertFalse(PaymentReceipt.isObjectPath("fam-1/pay-1.jpg?token=abc"))
    }

    @Test
    fun `local file path stays local`() {
        assertTrue(PaymentReceipt.isLocalPath("/data/user/0/com.oncheck.app/files/payments/pay-1.jpg"))
        assertFalse(PaymentReceipt.isObjectPath("/data/user/0/com.oncheck.app/files/payments/pay-1.jpg"))
    }
}
