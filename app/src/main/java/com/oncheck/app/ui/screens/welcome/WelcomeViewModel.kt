package com.oncheck.app.ui.screens.welcome

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.domain.repository.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WelcomeUiState(
    val isWorking: Boolean = false,
    /** `true` depois que o modo visitante foi gravado: a tela já pode seguir para a Home. */
    val guestReady: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

@HiltViewModel
class WelcomeViewModel
    @Inject
    constructor(
        private val sessionManager: SessionManager,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(WelcomeUiState())
        val uiState: StateFlow<WelcomeUiState> = _uiState

        fun continueAsGuest() {
            if (_uiState.value.isWorking) return
            viewModelScope.launch {
                _uiState.update { it.copy(isWorking = true, errorRes = null) }
                try {
                    sessionManager.continueAsGuest()
                    _uiState.update { it.copy(isWorking = false, guestReady = true) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.update { it.copy(isWorking = false, errorRes = R.string.welcome_error_guest) }
                }
            }
        }
    }
