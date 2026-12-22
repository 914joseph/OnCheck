package com.oncheck.app.domain.repository

interface DeadlineReminderScheduler {
    suspend fun rescheduleAll()
}

object NoDeadlineReminderScheduler : DeadlineReminderScheduler {
    override suspend fun rescheduleAll() = Unit
}
