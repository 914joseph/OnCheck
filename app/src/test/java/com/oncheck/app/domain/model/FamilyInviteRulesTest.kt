package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyInviteRulesTest {
    @Test
    fun `an invite lasts seven days and is expired at the deadline`() {
        val now = 1_000L
        val expiresAt = FamilyInviteRules.expiresAt(now)

        assertEquals(now + FamilyInviteRules.VALIDITY_MILLIS, expiresAt)
        assertEquals(7L * 24 * 60 * 60 * 1000, FamilyInviteRules.VALIDITY_MILLIS)
        assertFalse(FamilyInviteRules.isExpired(expiresAt, expiresAt - 1))
        assertTrue(FamilyInviteRules.isExpired(expiresAt, expiresAt))
        assertNull(FamilyInviteRules.closedReason(InviteStatus.PENDING, expiresAt, expiresAt - 1))
        assertEquals(
            InviteClosedReason.EXPIRED,
            FamilyInviteRules.closedReason(InviteStatus.PENDING, expiresAt, expiresAt),
        )
    }

    @Test
    fun `a closed invite keeps its reason`() {
        val now = 50L
        assertEquals(InviteClosedReason.USED, FamilyInviteRules.closedReason(InviteStatus.ACCEPTED, 100, now))
        assertEquals(InviteClosedReason.DECLINED, FamilyInviteRules.closedReason(InviteStatus.DECLINED, 100, now))
        assertEquals(InviteClosedReason.EXPIRED, FamilyInviteRules.closedReason(InviteStatus.EXPIRED, 100, now))
        assertEquals(InviteClosedReason.REVOKED, FamilyInviteRules.closedReason(InviteStatus.REVOKED, 100, now))
    }

    @Test
    fun `the code uses eight unambiguous characters`() {
        var next = 0
        val code =
            FamilyInviteRules.generateCode { bound ->
                assertEquals(32, bound)
                next++ % bound
            }

        assertEquals(FamilyInviteRules.CODE_LENGTH, code.length)
        assertTrue(code.all { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" })
        assertEquals("Ana", FamilyInviteRules.normalizeInviterName("  Ana  "))
        assertEquals("", FamilyInviteRules.normalizeInviterName("   "))
    }
}
