package com.oncheck.app.ui.screens.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.validation.EmailError
import com.oncheck.app.domain.validation.EmailValidator
import com.oncheck.app.ui.common.ConfirmationResender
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

data class SignInUiState(
    val session: Session = Session.Loading,
    val email: String = "",
    val password: String = "",
    /** Só aparece depois de uma tentativa de entrar, e some assim que o campo fica certo. */
    val emailError: EmailError? = null,
    val passwordError: PasswordFieldError? = null,
    val isSubmitting: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** O servidor recusou o login porque o e-mail ainda não foi confirmado: oferece o reenvio. */
    val emailNotConfirmed: Boolean = false,
    val resend: ConfirmationResender.State = ConfirmationResender.State(),
)

@HiltViewModel
class SignInViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val form = MutableStateFlow(FormState())
        private val operation = MutableStateFlow(OperationState())
        private val resender = ConfirmationResender(viewModelScope, authRepository)

        /**
         * O texto dos campos vem direto daqui, sem passar pelo `combine` do [uiState]: o campo de
         * texto precisa do valor novo no mesmo quadro, senão digitar rápido embaralha as letras.
         */
        val formFields: StateFlow<FormState> = form.asStateFlow()

        val uiState: StateFlow<SignInUiState> =
            combine(authRepository.session, form, operation, resender.state) { session, form, operation, resend ->
                SignInUiState(
                    session = session,
                    email = form.email,
                    password = form.password,
                    emailError = if (form.attempted) EmailValidator.validate(form.email) else null,
                    passwordError = if (form.attempted) form.passwordError() else null,
                    isSubmitting = operation.isSubmitting,
                    errorRes = operation.errorRes,
                    emailNotConfirmed = operation.emailNotConfirmed,
                    resend = resend,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SignInUiState(),
            )

        fun onEmailChange(value: String) {
            form.update { it.copy(email = value) }
            clearFeedback()
        }

        fun onPasswordChange(value: String) {
            form.update { it.copy(password = value) }
            clearFeedback()
        }

        /** O login só exige e-mail válido e senha preenchida: a política de senha vale ao criar a conta. */
        fun signIn() {
            val current = form.value
            form.update { it.copy(attempted = true) }
            if (EmailValidator.validate(current.email) != null || current.passwordError() != null) return
            submit {
                authRepository.signIn(current.email, current.password)
                form.update { it.copy(password = "", attempted = false) }
            }
        }

        fun resendConfirmation() {
            if (operation.value.emailNotConfirmed) resender.resend(form.value.email)
        }

        private fun submit(action: suspend () -> Unit) {
            if (!tryStartSubmitting()) return
            viewModelScope.launch {
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update {
                        it.copy(
                            errorRes = e.toAccountMessageRes(),
                            emailNotConfirmed = e is RemoteException && e.error == RemoteError.EMAIL_NOT_CONFIRMED,
                        )
                    }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        /** Reserva o envio de forma atômica: dois toques seguidos nunca chegam ao servidor. */
        private fun tryStartSubmitting(): Boolean {
            while (true) {
                val current = operation.value
                if (current.isSubmitting) return false
                if (operation.compareAndSet(current, OperationState(isSubmitting = true))) return true
            }
        }

        private fun clearFeedback() {
            operation.update { it.copy(errorRes = null, emailNotConfirmed = false) }
            resender.clearFeedback()
        }

        data class FormState(
            val email: String = "",
            val password: String = "",
            val attempted: Boolean = false,
        ) {
            fun passwordError(): PasswordFieldError? = if (password.isEmpty()) PasswordFieldError.EMPTY else null
        }

        private data class OperationState(
            val isSubmitting: Boolean = false,
            @StringRes val errorRes: Int? = null,
            val emailNotConfirmed: Boolean = false,
        )
    }
