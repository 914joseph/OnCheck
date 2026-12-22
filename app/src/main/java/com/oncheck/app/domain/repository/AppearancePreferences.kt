package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.AppearanceSettings
import com.oncheck.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface AppearancePreferences {
    fun observe(): Flow<AppearanceSettings>

    suspend fun current(): AppearanceSettings

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setDynamicColor(enabled: Boolean)
}
