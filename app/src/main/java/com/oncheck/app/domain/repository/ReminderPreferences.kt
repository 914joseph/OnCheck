package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.SystemNotificationChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface ReminderPreferences {
    fun observe(): Flow<ReminderSettings>

    suspend fun current(): ReminderSettings

    suspend fun setLeadDays(days: Int)

    suspend fun setChannelEnabled(
        channel: SystemNotificationChannel,
        enabled: Boolean,
    )
}

/** Preferência vazia. Os testes que montam o repositório à mão não agendam lembrete. */
object PassiveReminderPreferences : ReminderPreferences {
    override fun observe(): Flow<ReminderSettings> = flowOf(ReminderSettings())

    override suspend fun current(): ReminderSettings = ReminderSettings()

    override suspend fun setLeadDays(days: Int) = Unit

    override suspend fun setChannelEnabled(
        channel: SystemNotificationChannel,
        enabled: Boolean,
    ) = Unit
}
