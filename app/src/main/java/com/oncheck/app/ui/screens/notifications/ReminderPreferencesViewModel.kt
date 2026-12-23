package com.oncheck.app.ui.screens.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.ReminderPolicy
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.DeadlineReminderScheduler
import com.oncheck.app.domain.repository.EventStageReminderScheduler
import com.oncheck.app.domain.repository.NoDeadlineReminderScheduler
import com.oncheck.app.domain.repository.NoEventStageReminderScheduler
import com.oncheck.app.domain.repository.NotificationPermission
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SystemNotifier
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReminderPrompt {
    RATIONALE,
    SETTINGS,
}

data class ReminderPreferencesContent(
    val leadDays: Int,
    val channels: Map<SystemNotificationChannel, Boolean>,
    val permissionGranted: Boolean,
    val prompt: ReminderPrompt?,
)

@HiltViewModel
class ReminderPreferencesViewModel
    @Inject
    constructor(
        private val preferences: ReminderPreferences,
        private val permission: NotificationPermission,
        private val notifier: SystemNotifier,
        private val reminders: DeadlineReminderScheduler = NoDeadlineReminderScheduler,
        private val stageReminders: EventStageReminderScheduler = NoEventStageReminderScheduler,
    ) : ViewModel() {
        private val permissionGranted = MutableStateFlow(permission.isGranted())
        private val prompt = MutableStateFlow<ReminderPrompt?>(null)
        private val _actionError = MutableStateFlow<String?>(null)
        val actionError = _actionError.asStateFlow()
        private var pendingChannel: SystemNotificationChannel? = null
        private var askedRuntime = false

        val uiState: StateFlow<UiState<ReminderPreferencesContent>> =
            preferences
                .observe()
                .combine(permissionGranted) { settings, granted -> settings to granted }
                .combine(prompt) { (settings, granted), currentPrompt ->
                    UiState.Success(
                        ReminderPreferencesContent(
                            leadDays = settings.leadDays,
                            channels = SystemNotificationChannel.entries.associateWith { settings.isEnabled(it) },
                            permissionGranted = granted,
                            prompt = currentPrompt,
                        ),
                    ) as UiState<ReminderPreferencesContent>
                }.catch { exception ->
                    if (exception is CancellationException) throw exception
                    emit(UiState.Error(exception.message ?: "Não foi possível carregar os lembretes."))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        fun refreshPermission() {
            val granted = permission.isGranted()
            permissionGranted.value = granted
            if (granted) prompt.value = null
        }

        fun setLeadDays(days: Int) {
            launch("Não foi possível salvar a antecedência.") {
                preferences.setLeadDays(ReminderPolicy.normalizeLeadDays(days))
                reminders.rescheduleAll()
                stageReminders.rescheduleAll()
            }
        }

        fun onChannelChecked(
            channel: SystemNotificationChannel,
            enabled: Boolean,
            runtimeRequestAvailable: Boolean,
            shouldShowRationale: Boolean,
        ) {
            if (!enabled) {
                pendingChannel = null
                prompt.value = null
                launch("Não foi possível salvar o canal.") {
                    preferences.setChannelEnabled(channel, false)
                    notifier.cancel(channel)
                    reminders.rescheduleAll()
                    stageReminders.rescheduleAll()
                }
                return
            }
            if (permission.isGranted()) {
                pendingChannel = null
                prompt.value = null
                permissionGranted.value = true
                launch("Não foi possível salvar o canal.") {
                    preferences.setChannelEnabled(channel, true)
                    reminders.rescheduleAll()
                    stageReminders.rescheduleAll()
                }
                return
            }
            pendingChannel = channel
            val canAsk = runtimeRequestAvailable && (shouldShowRationale || !askedRuntime)
            prompt.value = if (canAsk) ReminderPrompt.RATIONALE else ReminderPrompt.SETTINGS
        }

        fun onRuntimeRequestLaunched() {
            askedRuntime = true
            prompt.value = null
        }

        fun onPermissionResult(
            granted: Boolean,
            canAskAgain: Boolean,
        ) {
            permissionGranted.value = permission.isGranted()
            val channel = pendingChannel
            if (granted && permission.isGranted() && channel != null) {
                pendingChannel = null
                prompt.value = null
                launch("Não foi possível salvar o canal.") {
                    preferences.setChannelEnabled(channel, true)
                    reminders.rescheduleAll()
                    stageReminders.rescheduleAll()
                }
                return
            }
            if (!canAskAgain && channel != null) {
                prompt.value = ReminderPrompt.SETTINGS
                return
            }
            pendingChannel = null
            prompt.value = null
        }

        fun dismissPrompt() {
            pendingChannel = null
            prompt.value = null
        }

        fun consumeActionError() {
            _actionError.value = null
        }

        private fun launch(
            fallback: String,
            block: suspend () -> Unit,
        ) {
            viewModelScope.launch {
                try {
                    block()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _actionError.value = exception.message ?: fallback
                }
            }
        }
    }
