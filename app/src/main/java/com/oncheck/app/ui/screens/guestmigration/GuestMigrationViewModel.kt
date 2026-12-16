package com.oncheck.app.ui.screens.guestmigration

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.repository.SyncMode
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.toAccountMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GuestMigrationUiState(
    val count: Int,
    val sending: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

@HiltViewModel
class GuestMigrationViewModel
    @Inject
    constructor(
        private val syncRepository: SyncRepository,
    ) : ViewModel() {
        private val _prompt = MutableStateFlow<GuestMigrationUiState?>(null)
        val prompt: StateFlow<GuestMigrationUiState?> = _prompt.asStateFlow()

        private var checkInFlight = false

        /**
         * Chamado só depois de um login ou cadastro que criou sessão. Abrir o app já logado
         * não passa por aqui, então a pergunta não volta sozinha.
         */
        fun onSignedIn() {
            if (checkInFlight || _prompt.value != null) return
            checkInFlight = true
            viewModelScope.launch {
                try {
                    val count = syncRepository.countUnownedLiveExpenses()
                    if (count > 0 && _prompt.value == null) {
                        _prompt.value = GuestMigrationUiState(count = count)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Sem a contagem exata, não pergunta e não envia.
                } finally {
                    checkInFlight = false
                }
            }
        }

        fun send() {
            val current = _prompt.value ?: return
            if (current.sending) return
            _prompt.value = current.copy(sending = true, errorRes = null)
            viewModelScope.launch {
                try {
                    // Manual: o automático não sobe despesa sem dono, e a pessoa acabou de aceitar.
                    syncRepository.syncNow(SyncMode.MANUAL)
                    _prompt.value = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _prompt.value = current.copy(sending = false, errorRes = e.toAccountMessageRes())
                }
            }
        }

        fun decline() {
            val current = _prompt.value ?: return
            if (current.sending) return
            _prompt.value = null
        }
    }
