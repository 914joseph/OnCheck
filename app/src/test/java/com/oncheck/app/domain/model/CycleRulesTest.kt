package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleRulesTest {
    private val dueAt = 1_000L

    @Test
    fun `open cycle stays open before the deadline and becomes overdue after it`() {
        assertEquals(
            CycleStatus.OPEN,
            CycleRules.nextStatus(CycleStatus.OPEN, now = 1_000, dueAt, listOf(ShareStatus.PENDING)),
        )
        assertEquals(
            CycleStatus.OVERDUE,
            CycleRules.nextStatus(CycleStatus.OPEN, now = 1_001, dueAt, listOf(ShareStatus.PENDING)),
        )
    }

    @Test
    fun `a cycle with every share paid becomes paid from open or overdue`() {
        val paid = listOf(ShareStatus.PAID, ShareStatus.PAID)

        assertEquals(CycleStatus.PAID, CycleRules.nextStatus(CycleStatus.OPEN, now = 1, dueAt, paid))
        assertEquals(CycleStatus.PAID, CycleRules.nextStatus(CycleStatus.OVERDUE, now = 2_000, dueAt, paid))
    }

    @Test
    fun `overdue returns to open when the deadline moves to the future`() {
        assertEquals(
            CycleStatus.OPEN,
            CycleRules.nextStatus(CycleStatus.OVERDUE, now = 500, dueAt, listOf(ShareStatus.PENDING)),
        )
    }

    @Test
    fun `paid does not reopen`() {
        assertEquals(
            CycleStatus.PAID,
            CycleRules.nextStatus(CycleStatus.PAID, now = 2_000, dueAt, listOf(ShareStatus.PENDING)),
        )
        assertFalse(CycleRules.canTransition(CycleStatus.PAID, CycleStatus.OPEN))
        assertFalse(CycleRules.canTransition(CycleStatus.PAID, CycleStatus.OVERDUE))
        assertTrue(CycleRules.canTransition(CycleStatus.PAID, CycleStatus.PAID))
    }

    @Test
    fun `a cycle without shares is not settled`() {
        assertEquals(CycleStatus.OVERDUE, CycleRules.nextStatus(CycleStatus.OPEN, now = 2_000, dueAt, emptyList()))
        assertEquals(CycleStatus.OPEN, CycleRules.nextStatus(CycleStatus.OPEN, now = 500, dueAt, emptyList()))
    }

    @Test
    fun `allowed transitions stay inside open, overdue and paid`() {
        assertTrue(CycleRules.canTransition(CycleStatus.OPEN, CycleStatus.OVERDUE))
        assertTrue(CycleRules.canTransition(CycleStatus.OPEN, CycleStatus.PAID))
        assertTrue(CycleRules.canTransition(CycleStatus.OVERDUE, CycleStatus.OPEN))
        assertTrue(CycleRules.canTransition(CycleStatus.OVERDUE, CycleStatus.PAID))
    }
}
