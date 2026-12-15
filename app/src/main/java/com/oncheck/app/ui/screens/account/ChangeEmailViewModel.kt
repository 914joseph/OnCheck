package com.oncheck.app.ui.screens.account

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.validation.AccountValidation
import com.oncheck.app.domain.validation.EmailValidator
import com.oncheck.app.domain.validation.NewEmailError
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

/**
 * O e-mail novo não é secreto e pode morar no estado. A senha atual entra só como parâmetro da
 * ação e não é guardada aqui.
 */
data class ChangeEmailUiState(
    val session: Session = Session.Loading,
    val newEmail: String = "",
    val newEmailError: NewEmailError? = null,
    val canSubmit: Boolean = false,
    val isSubmitting: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Preenchido só depois que o servidor aceitou o pedido e enviou o link de confirmação. */
    val changedTo: String? = null,
)

@HiltViewModel
class ChangeEmailViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val form = MutableStateFlow(FormState())
        private val operation = MutableStateFlow(OperationState())

        val uiState: StateFlow<ChangeEmailUiState> =
            combine(authRepository.session, form, operation) { session, form, operation ->
                val currentEmail = (session as? Session.Authenticated)?.email.orEmpty()
                val validation =
                    if (currentEmail.isBlank()) {
                        null
                    } else {
                        AccountValidation.validateNewEmail(currentEmail, form.newEmail)
                    }
                ChangeEmailUiState(
                    session = session,
                    newEmail = form.newEmail,
                    newEmailError = validation.takeIf { form.touched },
                    canSubmit = validation == null,
                    isSubmitting = operation.isSubmitting,
                    errorRes = operation.errorRes,
                    changedTo = operation.changedTo,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = ChangeEmailUiState(),
            )

        fun onNewEmailChange(value: String) {
            form.update { it.copy(newEmail = value) }
            operation.update { it.copy(errorRes = null) }
        }

        /** O campo perdeu o foco: a partir daqui o erro dele pode aparecer. */
        fun onNewEmailBlur() {
            form.update { it.copy(touched = true) }
        }

        fun changeEmail(currentPassword: String) {
            form.update { it.copy(touched = true) }
            val session = uiState.value.session as? Session.Authenticated ?: return
            val newEmail = form.value.newEmail
            if (AccountValidation.validateNewEmail(session.email, newEmail) != null) return
            if (currentPassword.isEmpty()) {
                operation.update { it.copy(errorRes = R.string.auth_error_password_empty) }
                return
            }
            if (!tryStartSubmitting()) return
            viewModelScope.launch {
                try {
                    authRepository.changeEmail(newEmail, currentPassword)
                    operation.update { it.copy(changedTo = EmailValidator.normalize(newEmail)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        fun dismissError() {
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

        private data class FormState(
            val newEmail: String = "",
            val touched: Boolean = false,
        )

        private data class OperationState(
            val isSubmitting: Boolean = false,
            @StringRes val errorRes: Int? = null,
            val changedTo: String? = null,
        )
    }
