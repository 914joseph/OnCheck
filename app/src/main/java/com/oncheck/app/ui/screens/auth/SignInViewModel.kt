package com.oncheck.app.ui.screens.signin

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.AuthRepository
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

data class SignInUiState(
    val session: Session = Session.Loading,
    val email: String = "",
    val password: String = "",
    val isSubmitting: Boolean = false,
    @StringRes val messageRes: Int? = null,
    @StringRes val errorRes: Int? = null,
)

@HiltViewModel
class SignInViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val form = MutableStateFlow(FormState())
        private val operation = MutableStateFlow(OperationState())

        val uiState: StateFlow<SignInUiState> =
            combine(authRepository.session, form, operation) { session, form, operation ->
                SignInUiState(
                    session = session,
                    email = form.email,
                    password = form.password,
                    isSubmitting = operation.isSubmitting,
                    messageRes = operation.messageRes,
                    errorRes = operation.errorRes,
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

        fun signIn() {
            val email = form.value.email.trim()
            val password = form.value.password
            if (!validate(email, password)) return
            submit {
                authRepository.signIn(email, password)
                form.update { it.copy(password = "") }
                operation.update {
                    it.copy(messageRes = R.string.profile_message_signed_in, errorRes = null)
                }
            }
        }

        fun signUp() {
            val email = form.value.email.trim()
            val password = form.value.password
            if (!validate(email, password)) return
            submit {
                authRepository.signUp(email, password)
                form.update { it.copy(password = "") }
                val signedIn = authRepository.currentUserId() != null
                operation.update {
                    it.copy(
                        messageRes =
                            if (signedIn) {
                                R.string.profile_message_signed_up
                            } else {
                                R.string.profile_message_confirm_email
                            },
                        errorRes = null,
                    )
                }
            }
        }

        private fun submit(action: suspend () -> Unit) {
            if (operation.value.isSubmitting) return
            viewModelScope.launch {
                operation.update { it.copy(isSubmitting = true, messageRes = null, errorRes = null) }
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        private fun validate(
            email: String,
            password: String,
        ): Boolean {
            val error =
                when {
                    email.isBlank() || !email.contains("@") || email.endsWith("@") ->
                        R.string.profile_error_email
                    password.length < 6 -> R.string.profile_error_password
                    else -> null
                }
            operation.update { it.copy(errorRes = error, messageRes = null) }
            return error == null
        }

        private fun clearFeedback() {
            operation.update { it.copy(errorRes = null, messageRes = null) }
        }

        private data class FormState(
            val email: String = "",
            val password: String = "",
        )

        private data class OperationState(
            val isSubmitting: Boolean = false,
            @StringRes val messageRes: Int? = null,
            @StringRes val errorRes: Int? = null,
        )
    }
