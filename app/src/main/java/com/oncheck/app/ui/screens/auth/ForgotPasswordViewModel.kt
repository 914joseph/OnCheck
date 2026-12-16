package com.oncheck.app.ui.screens.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.validation.EmailError
import com.oncheck.app.domain.validation.EmailValidator
import com.oncheck.app.ui.common.toAccountMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ForgotPasswordUiState(
    val email: String = "",
    val emailError: EmailError? = null,
    val isSubmitting: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Verdadeiro depois do envio, exista a conta ou não. */
    val sent: Boolean = false,
)

@HiltViewModel
class ForgotPasswordViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val form = MutableStateFlow(FormState())
        private val operation = MutableStateFlow(OperationState())

        val formFields: StateFlow<FormState> = form.asStateFlow()

        val uiState: StateFlow<ForgotPasswordUiState> =
            combine(form, operation) { form, operation ->
                ForgotPasswordUiState(
                    email = form.email,
                    emailError = if (form.attempted) EmailValidator.validate(form.email) else null,
                    isSubmitting = operation.isSubmitting,
                    errorRes = operation.errorRes,
                    sent = operation.sent,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = ForgotPasswordUiState(),
            )

        fun onEmailChange(value: String) {
            form.update { it.copy(email = value) }
            operation.update { it.copy(errorRes = null) }
        }

        fun send() {
            val email = form.value.email
            form.update { it.copy(attempted = true) }
            if (EmailValidator.validate(email) != null) return
            if (!tryStartSubmitting()) return
            viewModelScope.launch {
                try {
                    authRepository.requestPasswordReset(email)
                    operation.update { it.copy(sent = true) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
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

        data class FormState(
            val email: String = "",
            val attempted: Boolean = false,
        )

        private data class OperationState(
            val isSubmitting: Boolean = false,
            @StringRes val errorRes: Int? = null,
            val sent: Boolean = false,
        )
    }
