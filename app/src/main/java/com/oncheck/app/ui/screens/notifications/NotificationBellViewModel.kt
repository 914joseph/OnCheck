package com.oncheck.app.ui.screens.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.repository.NotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class NotificationBellViewModel
    @Inject
    constructor(
        repository: NotificationRepository,
    ) : ViewModel() {
        val unreadCount: StateFlow<Int> =
            repository
                .observeUnreadCount()
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    emit(0)
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    }
