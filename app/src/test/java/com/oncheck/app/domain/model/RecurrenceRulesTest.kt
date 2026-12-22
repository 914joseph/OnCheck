package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RecurrenceRulesTest {
    private val zone: ZoneId = RecurrenceRules.ZONE

    @Test
    fun `upcoming competence is the month whose due date is still ahead`() {
        assertCompetence(LocalDate.of(2026, 3, 5), 10, 2026, 3)
        assertCompetence(LocalDate.of(2026, 3, 10), 10, 2026, 3)
        assertCompetence(LocalDate.of(2026, 3, 11), 10, 2026, 4)
        assertCompetence(LocalDate.of(2026, 12, 11), 10, 2027, 1)
        assertCompetence(LocalDate.of(2026, 3, 11), 31, 2026, 3)
        assertCompetence(LocalDate.of(2026, 4, 1), 31, 2026, 4)
        assertCompetence(LocalDate.of(2026, 2, 5), 31, 2026, 2)
    }

    @Test
    fun `due day 31 in a short month falls on the last day`() {
        assertEquals(LocalDate.of(2026, 2, 28), RecurrenceRules.clampedDueDate(2026, 2, 31))
        assertEquals(LocalDate.of(2024, 2, 29), RecurrenceRules.clampedDueDate(2024, 2, 31))
        assertEquals(LocalDate.of(2026, 4, 30), RecurrenceRules.clampedDueDate(2026, 4, 31))
    }

    @Test
    fun `due instant is the end of that day in Sao Paulo`() {
        val due = RecurrenceRules.dueAtMillis(2026, 3, 10)
        val local =
            java.time.Instant
                .ofEpochMilli(due)
                .atZone(zone)
                .toLocalDate()
        assertEquals(LocalDate.of(2026, 3, 10), local)
    }

    @Test
    fun `only an active monthly expense generates a cycle`() {
        assertTrue(RecurrenceRules.shouldGenerate(Recurrence.MONTHLY, RecurrenceStatus.ACTIVE))
        assertFalse(RecurrenceRules.shouldGenerate(Recurrence.MONTHLY, RecurrenceStatus.PAUSED))
        assertFalse(RecurrenceRules.shouldGenerate(Recurrence.MONTHLY, RecurrenceStatus.ENDED))
        assertFalse(RecurrenceRules.shouldGenerate(Recurrence.ONCE, RecurrenceStatus.ACTIVE))
    }

    private fun assertCompetence(
        today: LocalDate,
        dueDay: Int,
        year: Int,
        month: Int,
    ) {
        assertEquals(year to month, RecurrenceRules.upcomingCompetence(today, dueDay))
    }
}
