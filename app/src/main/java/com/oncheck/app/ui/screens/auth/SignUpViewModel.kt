package com.oncheck.app.ui.screens.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.validation.EmailConfirmationError
import com.oncheck.app.domain.validation.EmailError
import com.oncheck.app.domain.validation.EmailValidator
import com.oncheck.app.domain.validation.PasswordCheck
import com.oncheck.app.domain.validation.PasswordPolicy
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

enum class SignUpField {
    EMAIL,
    CONFIRMATION,
    PASSWORD,
}

/**
 * Os erros de campo só aparecem depois de a pessoa sair do campo ou tentar enviar, e somem assim
 * que o valor fica certo. [canSubmit] considera todos os campos, tocados ou não.
 */
data class SignUpUiState(
    val session: Session = Session.Loading,
    val email: String = "",
    val emailConfirmation: String = "",
    val password: String = "",
    val emailError: EmailError? = null,
    val confirmationError: EmailConfirmationError? = null,
    val passwordError: PasswordFieldError? = null,
    val passwordCheck: PasswordCheck = PasswordPolicy.evaluate(""),
    val canSubmit: Boolean = false,
    val isSubmitting: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Conta criada sem sessão (confirmação de e-mail ligada no servidor): falta confirmar pelo link. */
    val pendingConfirmationEmail: String? = null,
    val resend: ConfirmationResender.State = ConfirmationResender.State(),
)

@HiltViewModel
class SignUpViewModel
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

        val uiState: StateFlow<SignUpUiState> =
            combine(authRepository.session, form, operation, resender.state) { session, form, operation, resend ->
                val check = PasswordPolicy.evaluate(form.password)
                SignUpUiState(
                    session = session,
                    email = form.email,
                    emailConfirmation = form.emailConfirmation,
                    password = form.password,
                    emailError = EmailValidator.validate(form.email).takeIf { SignUpField.EMAIL in form.touched },
                    confirmationError =
                        EmailValidator
                            .validateConfirmation(form.email, form.emailConfirmation)
                            .takeIf { SignUpField.CONFIRMATION in form.touched },
                    passwordError = check.fieldError().takeIf { SignUpField.PASSWORD in form.touched },
                    passwordCheck = check,
                    canSubmit = form.isValid(),
                    isSubmitting = operation.isSubmitting,
                    errorRes = operation.errorRes,
                    pendingConfirmationEmail = operation.pendingConfirmationEmail,
                    resend = resend,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SignUpUiState(),
            )

        fun onEmailChange(value: String) {
            form.update { it.copy(email = value) }
            clearFeedback()
        }

        fun onEmailConfirmationChange(value: String) {
            form.update { it.copy(emailConfirmation = value) }
            clearFeedback()
        }

        fun onPasswordChange(value: String) {
            form.update { it.copy(password = value) }
            clearFeedback()
        }

        /** O campo perdeu o foco: a partir daqui o erro dele pode aparecer. */
        fun onFieldBlur(field: SignUpField) {
            form.update { it.copy(touched = it.touched + field) }
        }

        fun signUp() {
            form.update { it.copy(touched = SignUpField.entries.toSet()) }
            val current = form.value
            if (!current.isValid()) return
            if (!tryStartSubmitting()) return
            viewModelScope.launch {
                try {
                    authRepository.signUp(current.email, current.password)
                    form.update { it.copy(password = "") }
                    // Sem sessão depois de criar a conta: o servidor espera a confirmação pelo e-mail.
                    val pending =
                        if (authRepository.currentUserId() == null) EmailValidator.normalize(current.email) else null
                    operation.update { it.copy(pendingConfirmationEmail = pending) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        fun resendConfirmation() {
            operation.value.pendingConfirmationEmail?.let(resender::resend)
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
            operation.update { it.copy(errorRes = null) }
        }

        private fun PasswordCheck.fieldError(): PasswordFieldError? =
            when {
                tooLong -> PasswordFieldError.TOO_LONG
                !isValid -> PasswordFieldError.NOT_MET
                else -> null
            }

        data class FormState(
            val email: String = "",
            val emailConfirmation: String = "",
            val password: String = "",
            val touched: Set<SignUpField> = emptySet(),
        ) {
            fun isValid(): Boolean =
                EmailValidator.validate(email) == null &&
                    EmailValidator.validateConfirmation(email, emailConfirmation) == null &&
                    PasswordPolicy.evaluate(password).isValid
        }

        private data class OperationState(
            val isSubmitting: Boolean = false,
            @StringRes val errorRes: Int? = null,
            val pendingConfirmationEmail: String? = null,
        )
    }
