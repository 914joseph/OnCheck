package com.oncheck.app.ui.screens.appearance

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.ThemeMode
import com.oncheck.app.domain.repository.AppearancePreferences
import com.oncheck.app.ui.common.UiState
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

data class AppearanceContent(
    val themeMode: ThemeMode,
    val dynamicColor: Boolean,
    val dynamicColorAvailable: Boolean,
)

@HiltViewModel
class AppearanceViewModel
    @Inject
    constructor(
        private val preferences: AppearancePreferences,
    ) : ViewModel() {
        private val _actionError = MutableStateFlow<String?>(null)
        val actionError = _actionError.asStateFlow()

        val uiState: StateFlow<UiState<AppearanceContent>> =
            preferences
                .observe()
                .map { settings ->
                    UiState.Success(
                        AppearanceContent(
                            themeMode = settings.themeMode,
                            dynamicColor = settings.dynamicColor,
                            dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        ),
                    ) as UiState<AppearanceContent>
                }.catch { exception ->
                    if (exception is CancellationException) throw exception
                    emit(UiState.Error(exception.message ?: "Não foi possível carregar a aparência."))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        fun setThemeMode(mode: ThemeMode) {
            launch("Não foi possível salvar o tema.") {
                preferences.setThemeMode(mode)
            }
        }

        fun setDynamicColor(enabled: Boolean) {
            launch("Não foi possível salvar a cor dinâmica.") {
                preferences.setDynamicColor(enabled)
            }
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
