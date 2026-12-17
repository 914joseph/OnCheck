package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashRetentionTest {
    private val deletedAt = 1_700_000_000_000L

    @Test
    fun `expires at the exact 30 day mark and not one millisecond earlier`() {
        assertFalse(TrashRetention.isExpired(deletedAt, deletedAt + TrashRetention.MILLIS - 1L))
        assertTrue(TrashRetention.isExpired(deletedAt, deletedAt + TrashRetention.MILLIS))
        assertTrue(TrashRetention.isExpired(deletedAt, deletedAt + TrashRetention.MILLIS + 1L))
    }

    @Test
    fun `remaining days stay at 30 until a full day passes and hit zero only when expired`() {
        assertEquals(30L, TrashRetention.remainingWholeDays(deletedAt, deletedAt))
        assertEquals(30L, TrashRetention.remainingWholeDays(deletedAt, deletedAt + 1L))
        assertEquals(29L, TrashRetention.remainingWholeDays(deletedAt, deletedAt + DAY))
        assertEquals(1L, TrashRetention.remainingWholeDays(deletedAt, deletedAt + 29 * DAY + 1L))
        assertEquals(0L, TrashRetention.remainingWholeDays(deletedAt, deletedAt + TrashRetention.MILLIS))
    }

    private companion object {
        const val DAY = 24L * 60L * 60L * 1000L
    }
}
