package com.oncheck.app.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.AppearanceSettings
import com.oncheck.app.domain.repository.AppearancePreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel
    @Inject
    constructor(
        preferences: AppearancePreferences,
    ) : ViewModel() {
        val settings: StateFlow<AppearanceSettings> =
            preferences
                .observe()
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    emit(AppearanceSettings())
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppearanceSettings())
    }
