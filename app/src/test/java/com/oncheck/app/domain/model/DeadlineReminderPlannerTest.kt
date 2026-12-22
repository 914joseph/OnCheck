package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeadlineReminderPlannerTest {
    @Test
    fun `lead days set the reminder delay and the due instant`() {
        val now = 1_000L
        val dueAt = now + 10 * DeadlineReminderPlanner.DAY_MILLIS
        val item = input(dueAt)

        val seven = DeadlineReminderPlanner.plan(now, 7, listOf(item))
        assertEquals(3 * DeadlineReminderPlanner.DAY_MILLIS, delay(seven, DeadlineReminderKind.REMINDER))
        assertEquals(10 * DeadlineReminderPlanner.DAY_MILLIS, delay(seven, DeadlineReminderKind.OVERDUE))

        val one = DeadlineReminderPlanner.plan(now, 1, listOf(item))
        assertEquals(9 * DeadlineReminderPlanner.DAY_MILLIS, delay(one, DeadlineReminderKind.REMINDER))
        assertEquals("deadline-reminder:${item.cycleId}:${item.userId}", one.first().uniqueName)
    }

    @Test
    fun `a disabled channel and a paid share schedule nothing`() {
        val item = input(dueAt = 5_000)
        assertTrue(DeadlineReminderPlanner.plan(1, null, listOf(item)).isEmpty())
        assertTrue(
            DeadlineReminderPlanner
                .plan(1, 7, listOf(item.copy(shareStatus = ShareStatus.PAID)))
                .isEmpty(),
        )
        assertTrue(
            DeadlineReminderPlanner
                .plan(1, 7, listOf(item.copy(cycleStatus = CycleStatus.PAID)))
                .isEmpty(),
        )
    }

    @Test
    fun `a past instant is delayed by zero and a second plan keeps the same name`() {
        val dueAt = 1_000L
        val plans = DeadlineReminderPlanner.plan(dueAt + 5, 1, listOf(input(dueAt)))
        assertEquals(0L, delay(plans, DeadlineReminderKind.REMINDER))
        assertEquals(0L, delay(plans, DeadlineReminderKind.OVERDUE))
        val again = DeadlineReminderPlanner.plan(dueAt + 9, 1, listOf(input(dueAt)))
        assertEquals(plans.map { it.uniqueName }, again.map { it.uniqueName })
    }

    @Test
    fun `notification window follows the lead and does not treat the due instant as overdue`() {
        val dueAt = 10 * DeadlineReminderPlanner.DAY_MILLIS
        assertTrue(DeadlineReminderPlanner.shouldNotify(DeadlineReminderKind.REMINDER, dueAt, dueAt, 1))
        assertFalse(DeadlineReminderPlanner.shouldNotify(DeadlineReminderKind.OVERDUE, dueAt, dueAt, 1))
        assertFalse(
            DeadlineReminderPlanner.shouldNotify(
                DeadlineReminderKind.REMINDER,
                dueAt - 2 * DeadlineReminderPlanner.DAY_MILLIS,
                dueAt,
                1,
            ),
        )
        assertTrue(
            DeadlineReminderPlanner.shouldNotify(
                DeadlineReminderKind.OVERDUE,
                dueAt + 1,
                dueAt,
                7,
            ),
        )
    }

    private fun delay(
        plans: List<DeadlineReminderPlan>,
        kind: DeadlineReminderKind,
    ) = plans.single { it.kind == kind }.delayMillis

    private fun input(dueAt: Long) =
        DeadlineReminderInput(
            cycleId = "cycle-1",
            userId = "user-1",
            sharedExpenseId = "expense-1",
            dueAt = dueAt,
            cycleStatus = CycleStatus.OPEN,
            shareStatus = ShareStatus.PENDING,
        )
}
