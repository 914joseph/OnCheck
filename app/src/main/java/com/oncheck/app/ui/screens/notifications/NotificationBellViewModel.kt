package com.oncheck.app.ui.screens.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.NotificationNavigation
import com.oncheck.app.domain.model.NotificationTarget
import com.oncheck.app.domain.repository.NotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationBellViewModel
    @Inject
    constructor(
        private val repository: NotificationRepository,
    ) : ViewModel() {
        val unreadCount: StateFlow<Int> =
            repository
                .observeUnreadCount()
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    emit(0)
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

        val recentNotifications: StateFlow<List<AppNotification>> =
            repository
                .observeNotifications()
                .map { notifications -> notifications.take(RECENT_LIMIT) }
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    emit(emptyList())
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        private val _openTarget = MutableStateFlow<NotificationTarget?>(null)
        val openTarget = _openTarget.asStateFlow()

        private val _actionError = MutableStateFlow<String?>(null)
        val actionError = _actionError.asStateFlow()

        fun openNotification(notification: AppNotification) {
            if (notification.id.isBlank()) return
            viewModelScope.launch {
                try {
                    repository.markAsRead(notification.id)
                    // Só navega depois de gravar a leitura: a bolinha some e o destino abre juntos.
                    NotificationNavigation.target(notification)?.let { _openTarget.value = it }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _actionError.value = exception.message ?: "Não foi possível marcar a notificação como lida."
                }
            }
        }

        fun markAllAsRead() {
            viewModelScope.launch {
                try {
                    repository.markAllAsRead()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _actionError.value = exception.message ?: "Não foi possível marcar as notificações como lidas."
                }
            }
        }

        fun consumeOpenTarget() {
            _openTarget.value = null
        }

        fun consumeActionError() {
            _actionError.value = null
        }

        private companion object {
            const val RECENT_LIMIT = 5
        }
    }
