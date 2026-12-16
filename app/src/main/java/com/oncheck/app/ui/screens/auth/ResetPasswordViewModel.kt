package com.oncheck.app.ui.screens.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.RecoveryLink
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.validation.PasswordPolicy
import com.oncheck.app.ui.common.toAccountMessageRes
import com.oncheck.app.ui.navigation.PendingRecoveryLink
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ResetPasswordPhase {
    Checking,
    Ready,
    Invalid,
    Saved,
}

data class ResetPasswordUiState(
    val phase: ResetPasswordPhase = ResetPasswordPhase.Checking,
    val isSubmitting: Boolean = false,
    val passwordError: PasswordFieldError? = null,
    val confirmationMismatch: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

@HiltViewModel
class ResetPasswordViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val pendingRecoveryLink: PendingRecoveryLink,
    ) : ViewModel() {
        private val operation = MutableStateFlow(ResetPasswordUiState())
        private var pendingCode: String? = null
        private var verifyJob: Job? = null

        val uiState: StateFlow<ResetPasswordUiState> = operation.asStateFlow()

        init {
            viewModelScope.launch {
                pendingRecoveryLink.link.collect {
                    val taken = pendingRecoveryLink.consume()
                    if (taken != null) open(taken)
                }
            }
        }

        fun retry() {
            pendingCode?.let(::verify)
        }

        fun clearFeedback() {
            operation.update {
                it.copy(passwordError = null, confirmationMismatch = false, errorRes = null)
            }
        }

        fun submit(
            password: String,
            confirmation: String,
        ) {
            if (operation.value.phase != ResetPasswordPhase.Ready) return
            val check = PasswordPolicy.evaluate(password)
            val passwordError =
                when {
                    password.isEmpty() -> PasswordFieldError.EMPTY
                    check.tooLong -> PasswordFieldError.TOO_LONG
                    !check.isValid -> PasswordFieldError.NOT_MET
                    else -> null
                }
            val mismatch = confirmation != password
            if (passwordError != null || mismatch) {
                operation.update {
                    it.copy(passwordError = passwordError, confirmationMismatch = mismatch, errorRes = null)
                }
                return
            }
            if (!tryStartSubmitting()) return
            viewModelScope.launch {
                try {
                    authRepository.completePasswordRecovery(password)
                    operation.update { it.copy(phase = ResetPasswordPhase.Saved, errorRes = null) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    onFailure(e)
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        private fun open(link: RecoveryLink) {
            when (link) {
                is RecoveryLink.Code -> verify(link.code)
                RecoveryLink.Invalid -> operation.value = ResetPasswordUiState(phase = ResetPasswordPhase.Invalid)
                RecoveryLink.NotRecovery -> Unit
            }
        }

        private fun verify(code: String) {
            pendingCode = code
            verifyJob?.cancel()
            operation.value = ResetPasswordUiState(phase = ResetPasswordPhase.Checking, isSubmitting = true)
            verifyJob =
                viewModelScope.launch {
                    try {
                        authRepository.openRecoveryLink(code)
                        operation.value = ResetPasswordUiState(phase = ResetPasswordPhase.Ready)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        onFailure(e)
                    }
                }
        }

        private fun onFailure(error: Exception) {
            if (error is RemoteException && error.error == RemoteError.RECOVERY_LINK_INVALID) {
                operation.value = ResetPasswordUiState(phase = ResetPasswordPhase.Invalid)
            } else {
                operation.update {
                    it.copy(
                        isSubmitting = false,
                        errorRes = error.toAccountMessageRes(),
                        passwordError = null,
                        confirmationMismatch = false,
                    )
                }
            }
        }

        private fun tryStartSubmitting(): Boolean {
            while (true) {
                val current = operation.value
                if (current.isSubmitting) return false
                if (operation.compareAndSet(current, current.copy(isSubmitting = true, errorRes = null))) {
                    return true
                }
            }
        }
    }
