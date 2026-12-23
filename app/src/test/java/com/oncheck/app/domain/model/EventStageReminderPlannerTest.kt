package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventStageReminderPlannerTest {
    @Test
    fun `lead days set the reminder delay`() {
        val now = 1_000L
        val dueAt = now + 10 * DeadlineReminderPlanner.DAY_MILLIS
        val item = input(dueAt)

        val seven = EventStageReminderPlanner.plan(now, 7, listOf(item))
        assertEquals(3 * DeadlineReminderPlanner.DAY_MILLIS, seven.single().delayMillis)
        assertEquals("event-stage-reminder:${item.stageId}", seven.single().uniqueName)
        assertEquals("sig:$dueAt:7", seven.single().signature)

        val one = EventStageReminderPlanner.plan(now, 1, listOf(item))
        assertEquals(9 * DeadlineReminderPlanner.DAY_MILLIS, one.single().delayMillis)
    }

    @Test
    fun `a disabled channel a paid stage and a closed edition schedule nothing`() {
        val item = input(dueAt = 5_000)
        assertTrue(EventStageReminderPlanner.plan(1, null, listOf(item)).isEmpty())
        assertTrue(
            EventStageReminderPlanner
                .plan(1, 7, listOf(item.copy(stageStatus = EventStageStatus.PAGA)))
                .isEmpty(),
        )
        assertTrue(
            EventStageReminderPlanner
                .plan(1, 7, listOf(item.copy(editionStatus = EventEditionStatus.ENCERRADO)))
                .isEmpty(),
        )
        assertTrue(
            EventStageReminderPlanner
                .plan(1, 7, listOf(item.copy(editionStatus = EventEditionStatus.CANCELADO)))
                .isEmpty(),
        )
    }

    @Test
    fun `a stage with a note still schedules and a past reminder uses delay zero`() {
        val dueAt = 2 * DeadlineReminderPlanner.DAY_MILLIS
        val now = dueAt - DeadlineReminderPlanner.DAY_MILLIS + 5
        val noted = input(dueAt).copy(stageStatus = EventStageStatus.COM_NOTA)
        val plans = EventStageReminderPlanner.plan(now, 1, listOf(noted))
        assertEquals(0L, plans.single().delayMillis)
        val again = EventStageReminderPlanner.plan(now + 4, 1, listOf(noted))
        assertEquals(plans.map { it.uniqueName }, again.map { it.uniqueName })
    }

    @Test
    fun `an overdue stage is not scheduled`() {
        val dueAt = 1_000L
        assertTrue(EventStageReminderPlanner.plan(dueAt + 1, 1, listOf(input(dueAt))).isEmpty())
    }

    @Test
    fun `notification window follows the lead and includes the due instant`() {
        val dueAt = 10 * DeadlineReminderPlanner.DAY_MILLIS
        assertTrue(EventStageReminderPlanner.shouldNotify(dueAt, dueAt, 1))
        assertFalse(
            EventStageReminderPlanner.shouldNotify(
                dueAt - 2 * DeadlineReminderPlanner.DAY_MILLIS,
                dueAt,
                1,
            ),
        )
        assertFalse(EventStageReminderPlanner.shouldNotify(dueAt + 1, dueAt, 7))
    }

    private fun input(dueAt: Long) =
        EventStageReminderInput(
            stageId = "stage-1",
            seriesId = "series-1",
            dueAt = dueAt,
            stageStatus = EventStageStatus.PLANEJADA,
            editionStatus = EventEditionStatus.PLANEJANDO,
        )
}
