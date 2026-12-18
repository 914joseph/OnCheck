package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.SystemNotificationChannel
import kotlinx.coroutines.flow.Flow

interface ReminderPreferences {
    fun observe(): Flow<ReminderSettings>

    suspend fun current(): ReminderSettings

    suspend fun setLeadDays(days: Int)

    suspend fun setChannelEnabled(
        channel: SystemNotificationChannel,
        enabled: Boolean,
    )
}
