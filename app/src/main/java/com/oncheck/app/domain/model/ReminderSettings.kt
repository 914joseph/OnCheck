package com.oncheck.app.domain.model

data class ReminderSettings(
    val leadDays: Int = ReminderPolicy.DEFAULT_LEAD_DAYS,
    val enabledChannels: Set<SystemNotificationChannel> = emptySet(),
) {
    fun isEnabled(channel: SystemNotificationChannel): Boolean = channel in enabledChannels
}

object ReminderPolicy {
    const val DEFAULT_LEAD_DAYS = 1
    val allowedLeadDays: Set<Int> = setOf(1, 3, 7)

    fun normalizeLeadDays(days: Int): Int = if (days in allowedLeadDays) days else DEFAULT_LEAD_DAYS

    /**
     * Antecedência que o agendador (M6.23) deve usar.
     * Canal desligado não agenda lembrete.
     */
    fun leadDaysBefore(
        settings: ReminderSettings,
        channel: SystemNotificationChannel,
    ): Int? = if (settings.isEnabled(channel)) normalizeLeadDays(settings.leadDays) else null
}
