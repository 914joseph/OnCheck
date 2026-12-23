package com.oncheck.app.domain.model

data class EventStageReminderInput(
    val stageId: String,
    val seriesId: String,
    val dueAt: Long,
    val stageStatus: EventStageStatus,
    val editionStatus: EventEditionStatus,
)

data class EventStageReminderPlan(
    val stageId: String,
    val seriesId: String,
    val dueAt: Long,
    val leadDays: Int,
    val delayMillis: Long,
) {
    val uniqueName: String
        get() = "event-stage-reminder:$stageId"

    val signature: String
        get() = "sig:$dueAt:$leadDays"
}

object EventStageReminderPlanner {
    fun plan(
        now: Long,
        leadDays: Int?,
        items: List<EventStageReminderInput>,
    ): List<EventStageReminderPlan> {
        val days = leadDays ?: return emptyList()
        val lead = ReminderPolicy.normalizeLeadDays(days)
        val leadMillis = lead * DeadlineReminderPlanner.DAY_MILLIS
        return items.mapNotNull { item ->
            if (!isRemindable(item) || now > item.dueAt) {
                null
            } else {
                EventStageReminderPlan(
                    stageId = item.stageId,
                    seriesId = item.seriesId,
                    dueAt = item.dueAt,
                    leadDays = lead,
                    delayMillis = (item.dueAt - leadMillis - now).coerceAtLeast(0L),
                )
            }
        }
    }

    fun shouldNotify(
        now: Long,
        dueAt: Long,
        leadDays: Int,
    ): Boolean {
        val leadMillis = ReminderPolicy.normalizeLeadDays(leadDays) * DeadlineReminderPlanner.DAY_MILLIS
        return now >= dueAt - leadMillis && now <= dueAt
    }

    fun isRemindable(item: EventStageReminderInput): Boolean =
        item.stageStatus != EventStageStatus.PAGA &&
            (
                item.editionStatus == EventEditionStatus.PLANEJANDO ||
                    item.editionStatus == EventEditionStatus.EM_ANDAMENTO
            )
}
