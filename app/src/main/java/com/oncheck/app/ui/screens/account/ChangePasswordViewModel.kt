package com.oncheck.app.ui.screens.account

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.validation.AccountValidation
import com.oncheck.app.domain.validation.NewPasswordError
import com.oncheck.app.ui.common.toAccountMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChangePasswordUiState(
    val session: Session = Session.Loading,
    val isSubmitting: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val changed: Boolean = false,
)

@HiltViewModel
class ChangePasswordViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val operation = MutableStateFlow(OperationState())

        val uiState: StateFlow<ChangePasswordUiState> =
            combine(authRepository.session, operation) { session, operation ->
                ChangePasswordUiState(
                    session = session,
                    isSubmitting = operation.isSubmitting,
                    errorRes = operation.errorRes,
                    changed = operation.changed,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = ChangePasswordUiState(),
            )

        /**
         * As duas senhas entram só como parâmetros: não ficam no estado do ViewModel. A tela limpa
         * os campos locais depois do sucesso.
         */
        fun changePassword(
            currentPassword: String,
            newPassword: String,
        ) {
            val session = uiState.value.session as? Session.Authenticated ?: return
            if (AuthProvider.EMAIL !in session.providers) {
                operation.update { it.copy(errorRes = R.string.profile_error_email_provider_required) }
                return
            }
            if (currentPassword.isEmpty()) {
                operation.update { it.copy(errorRes = R.string.auth_error_password_empty) }
                return
            }
            when (AccountValidation.validateNewPassword(currentPassword, newPassword)) {
                NewPasswordError.POLICY -> {
                    operation.update { it.copy(errorRes = R.string.auth_error_password_policy) }
                    return
                }
                NewPasswordError.TOO_LONG -> {
                    operation.update { it.copy(errorRes = R.string.auth_error_password_too_long) }
                    return
                }
                NewPasswordError.SAME_AS_CURRENT -> {
                    operation.update { it.copy(errorRes = R.string.profile_error_same_password) }
                    return
                }
                null -> Unit
            }
            if (!tryStartSubmitting()) return
            viewModelScope.launch {
                try {
                    authRepository.changePassword(currentPassword, newPassword)
                    operation.update { it.copy(changed = true) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        fun clearFeedback() {
            operation.update { it.copy(errorRes = null) }
        }

        /** Reserva o envio de forma atômica: dois toques seguidos nunca chegam ao servidor. */
        private fun tryStartSubmitting(): Boolean {
            while (true) {
                val current = operation.value
                if (current.isSubmitting) return false
                if (operation.compareAndSet(current, current.copy(isSubmitting = true, errorRes = null))) {
                    return true
                }
            }
        }

        private data class OperationState(
            val isSubmitting: Boolean = false,
            @StringRes val errorRes: Int? = null,
            val changed: Boolean = false,
        )
    }
