package com.oncheck.app.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Decide uma única vez, por abertura do app, qual é a primeira tela. Trocar o `startDestination`
 * de um `NavHost` já criado recria o grafo, então a decisão não acompanha mudanças posteriores
 * da sessão.
 */
@HiltViewModel
class AppStartViewModel
    @Inject
    constructor(
        sessionManager: SessionManager,
    ) : ViewModel() {
        // Eagerly: a splash lê `value` antes de qualquer tela coletar o fluxo.
        val start: StateFlow<UiState<AppStart>> =
            flow {
                // Só uma sessão guardada e sem rede demora; nesse caso o app abre na Home.
                val decided =
                    withTimeoutOrNull(SESSION_TIMEOUT_MS) {
                        sessionManager.session.mapNotNull { it.toAppStart() }.first()
                    }
                emit(UiState.Success(decided ?: AppStart.Main))
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = UiState.Loading,
            )

        companion object {
            const val SESSION_TIMEOUT_MS = 5_000L
        }
    }
