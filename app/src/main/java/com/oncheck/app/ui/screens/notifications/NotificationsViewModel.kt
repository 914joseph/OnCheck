package com.oncheck.app.ui.screens.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class NotificationFilter(
    val types: Set<NotificationType>?,
) {
    ALL(null),
    INVITE(setOf(NotificationType.INVITE)),
    DEADLINE(setOf(NotificationType.DEADLINE)),
    EXPENSE_ACTIVITY(setOf(NotificationType.EXPENSE_ACTIVITY)),
    SYNC_FAILURE(setOf(NotificationType.SYNC_FAILURE)),
}

data class NotificationsContent(
    val notifications: List<AppNotification>,
    val hasAny: Boolean,
)

@HiltViewModel
class NotificationsViewModel
    @Inject
    constructor(
        private val repository: NotificationRepository,
        private val syncRepository: SyncRepository,
    ) : ViewModel() {
        private val _filter = MutableStateFlow(NotificationFilter.ALL)
        val filter = _filter.asStateFlow()

        private val _actionError = MutableStateFlow<String?>(null)
        val actionError = _actionError.asStateFlow()

        private val _removedNotification = MutableStateFlow<AppNotification?>(null)
        val removedNotification = _removedNotification.asStateFlow()

        private val _retryingSync = MutableStateFlow(false)
        val retryingSync = _retryingSync.asStateFlow()

        private val removingIds = mutableSetOf<String>()

        val uiState: StateFlow<UiState<NotificationsContent>> =
            combine(
                repository.observeNotifications(),
                _filter,
            ) { notifications, filter ->
                val visible =
                    if (filter.types == null) {
                        notifications
                    } else {
                        notifications.filter { it.type in filter.types }
                    }
                NotificationsContent(
                    notifications = visible,
                    hasAny = notifications.isNotEmpty(),
                )
            }.map<NotificationsContent, UiState<NotificationsContent>> { UiState.Success(it) }
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    emit(UiState.Error(exception.message ?: "Não foi possível carregar as notificações."))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        fun selectFilter(filter: NotificationFilter) {
            _filter.value = filter
        }

        fun markAsRead(id: String) {
            if (id.isBlank()) return
            launchAction("Não foi possível marcar a notificação como lida.") {
                repository.markAsRead(id)
            }
        }

        fun remove(notification: AppNotification) {
            if (!removingIds.add(notification.id)) return
            viewModelScope.launch {
                try {
                    repository.remove(notification.id)
                    _removedNotification.value = notification
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _actionError.value = exception.message ?: "Não foi possível remover a notificação."
                } finally {
                    removingIds.remove(notification.id)
                }
            }
        }

        fun restore(notification: AppNotification) {
            launchAction("Não foi possível restaurar a notificação.") {
                repository.restore(notification)
            }
        }

        fun clearAll() {
            launchAction("Não foi possível limpar as notificações.") {
                repository.clearAll()
            }
        }

        fun retrySync() {
            if (_retryingSync.value) return
            viewModelScope.launch {
                _retryingSync.value = true
                try {
                    syncRepository.syncNow()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    val message =
                        when (exception) {
                            is RemoteException -> exception.error.message
                            is IllegalStateException -> exception.message ?: SYNC_ERROR_FALLBACK
                            else -> SYNC_ERROR_FALLBACK
                        }
                    _actionError.value = message
                } finally {
                    _retryingSync.value = false
                }
            }
        }

        fun consumeRemovedNotification() {
            _removedNotification.value = null
        }

        fun consumeActionError() {
            _actionError.value = null
        }

        private fun launchAction(
            fallbackMessage: String,
            action: suspend () -> Unit,
        ) {
            viewModelScope.launch {
                try {
                    action()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _actionError.value = exception.message ?: fallbackMessage
                }
            }
        }

        private companion object {
            const val SYNC_ERROR_FALLBACK = "Não foi possível sincronizar."
        }
    }
