package com.oncheck.app.domain.repository

interface EventStageReminderScheduler {
    suspend fun rescheduleAll()
}

object NoEventStageReminderScheduler : EventStageReminderScheduler {
    override suspend fun rescheduleAll() = Unit
}
