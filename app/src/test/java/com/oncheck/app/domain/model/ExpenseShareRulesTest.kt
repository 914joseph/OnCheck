package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseShareRulesTest {
    @Test
    fun `expires seven days after creation`() {
        assertEquals(1_000L + ExpenseShareRules.VALIDITY_MILLIS, ExpenseShareRules.expiresAt(1_000L))
    }

    @Test
    fun `expiry is inclusive at the deadline`() {
        val expiresAt = ExpenseShareRules.expiresAt(1_000L)
        assertTrue(ExpenseShareRules.isExpired(expiresAt, expiresAt))
        assertFalse(ExpenseShareRules.isExpired(expiresAt, expiresAt - 1))
    }

    @Test
    fun `token is opaque url safe and not the expense id`() {
        val expenseId = "3f3a8647-dde4-6632-2e00-a7de1f789762"
        val token =
            ExpenseShareRules.generateToken { bytes ->
                bytes.indices.forEach { index -> bytes[index] = index.toByte() }
            }
        assertEquals(ExpenseShareRules.TOKEN_LENGTH, token.length)
        assertTrue(ExpenseShareRules.isValidToken(token))
        assertNotEquals(expenseId, token)
        assertFalse(token.contains(expenseId))
    }

    @Test
    fun `token with space or wrong length is rejected`() {
        assertFalse(ExpenseShareRules.isValidToken("abc def"))
        assertFalse(ExpenseShareRules.isValidToken("abc"))
        assertFalse(ExpenseShareRules.isValidToken(""))
    }
}
