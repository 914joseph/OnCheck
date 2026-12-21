package com.oncheck.app.domain.model

enum class DeadlineReminderKind { REMINDER, OVERDUE }

data class DeadlineReminderInput(
    val cycleId: String,
    val userId: String,
    val sharedExpenseId: String,
    val dueAt: Long,
    val cycleStatus: CycleStatus,
    val shareStatus: ShareStatus,
)

data class DeadlineReminderPlan(
    val cycleId: String,
    val userId: String,
    val sharedExpenseId: String,
    val dueAt: Long,
    val kind: DeadlineReminderKind,
    val leadDays: Int,
    val delayMillis: Long,
) {
    val uniqueName: String
        get() =
            when (kind) {
                DeadlineReminderKind.REMINDER -> "deadline-reminder:$cycleId:$userId"
                DeadlineReminderKind.OVERDUE -> "deadline-overdue:$cycleId:$userId"
            }

    val signature: String
        get() = "sig:$dueAt:$leadDays:${kind.name}"
}

object DeadlineReminderPlanner {
    const val DAY_MILLIS = 24L * 60L * 60L * 1_000L

    fun plan(
        now: Long,
        leadDays: Int?,
        items: List<DeadlineReminderInput>,
    ): List<DeadlineReminderPlan> {
        val days = leadDays ?: return emptyList()
        val lead = ReminderPolicy.normalizeLeadDays(days)
        val leadMillis = lead * DAY_MILLIS
        return items.flatMap { item ->
            if (item.cycleStatus == CycleStatus.PAID || item.shareStatus != ShareStatus.PENDING) {
                emptyList()
            } else {
                listOf(
                    scheduled(item, DeadlineReminderKind.REMINDER, item.dueAt - leadMillis, now, lead),
                    scheduled(item, DeadlineReminderKind.OVERDUE, item.dueAt, now, lead),
                )
            }
        }
    }

    /** Lembrete na janela da antecedência, inclusive no instante do prazo. Encerrado só depois. */
    fun shouldNotify(
        kind: DeadlineReminderKind,
        now: Long,
        dueAt: Long,
        leadDays: Int,
    ): Boolean {
        val leadMillis = ReminderPolicy.normalizeLeadDays(leadDays) * DAY_MILLIS
        return when (kind) {
            DeadlineReminderKind.REMINDER -> now >= dueAt - leadMillis && now <= dueAt
            DeadlineReminderKind.OVERDUE -> now > dueAt
        }
    }

    private fun scheduled(
        item: DeadlineReminderInput,
        kind: DeadlineReminderKind,
        fireAt: Long,
        now: Long,
        leadDays: Int,
    ) = DeadlineReminderPlan(
        cycleId = item.cycleId,
        userId = item.userId,
        sharedExpenseId = item.sharedExpenseId,
        dueAt = item.dueAt,
        kind = kind,
        leadDays = leadDays,
        delayMillis = (fireAt - now).coerceAtLeast(0L),
    )
}
