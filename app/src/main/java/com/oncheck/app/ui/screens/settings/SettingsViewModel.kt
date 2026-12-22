package com.oncheck.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.BuildConfig
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.model.ThemeMode
import com.oncheck.app.domain.repository.AppearancePreferences
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class SettingsContent(
    val session: Session,
    val themeMode: ThemeMode,
    val reminderSettings: ReminderSettings,
    val syncSnapshot: SyncSnapshot,
    val versionName: String,
) {
    val isGuest: Boolean
        get() = session !is Session.Authenticated

    val accountEmail: String?
        get() = (session as? Session.Authenticated)?.email

    val remindersEnabled: Boolean
        get() = reminderSettings.enabledChannels.isNotEmpty()
}

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        sessionManager: SessionManager,
        appearancePreferences: AppearancePreferences,
        reminderPreferences: ReminderPreferences,
        syncRepository: SyncRepository,
    ) : ViewModel() {
        val uiState: StateFlow<UiState<SettingsContent>> =
            combine(
                sessionManager.session,
                appearancePreferences.observe(),
                reminderPreferences.observe(),
                syncRepository.observeStatus(),
            ) { session, appearance, reminders, sync ->
                if (session == Session.Loading) {
                    UiState.Loading
                } else {
                    UiState.Success(
                        SettingsContent(
                            session = session,
                            themeMode = appearance.themeMode,
                            reminderSettings = reminders,
                            syncSnapshot = sync,
                            versionName = BuildConfig.VERSION_NAME,
                        ),
                    )
                }
            }.catch { exception ->
                if (exception is CancellationException) throw exception
                emit(UiState.Error(exception.message ?: "Não foi possível carregar as configurações."))
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)
    }
