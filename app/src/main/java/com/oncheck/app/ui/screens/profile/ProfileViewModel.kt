package com.oncheck.app.ui.screens.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.domain.model.AuthSessionState
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.repository.SyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class ProfileUiState(
    val session: AuthSessionState = AuthSessionState.Loading,
    val email: String = "",
    val password: String = "",
    val isSubmitting: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncAt: Long? = null,
    @StringRes val messageRes: Int? = null,
    @StringRes val errorRes: Int? = null,
)

@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val syncRepository: SyncRepository,
    ) : ViewModel() {
        private val form = MutableStateFlow(FormState())
        private val operation =
            MutableStateFlow(OperationState(lastSyncAt = syncRepository.lastSyncAt()))

        val uiState: StateFlow<ProfileUiState> =
            combine(authRepository.session, form, operation) { session, form, operation ->
                ProfileUiState(
                    session = session,
                    email = form.email,
                    password = form.password,
                    isSubmitting = operation.isSubmitting,
                    isSyncing = operation.isSyncing,
                    lastSyncAt = operation.lastSyncAt,
                    messageRes = operation.messageRes,
                    errorRes = operation.errorRes,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = ProfileUiState(lastSyncAt = syncRepository.lastSyncAt()),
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

        fun syncNow() {
            if (operation.value.isSyncing) return
            viewModelScope.launch {
                operation.update { it.copy(isSyncing = true, messageRes = null, errorRes = null) }
                try {
                    syncRepository.syncNow()
                    operation.update {
                        it.copy(
                            isSyncing = false,
                            lastSyncAt = syncRepository.lastSyncAt(),
                            messageRes = R.string.profile_message_synced,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update {
                        it.copy(isSyncing = false, errorRes = e.toMessageRes())
                    }
                }
            }
        }

        fun signOut() {
            if (operation.value.isSubmitting) return
            viewModelScope.launch {
                operation.update { it.copy(isSubmitting = true, messageRes = null, errorRes = null) }
                try {
                    authRepository.signOut()
                    syncRepository.clearLocalData()
                    form.value = FormState()
                    operation.update {
                        it.copy(
                            isSubmitting = false,
                            lastSyncAt = null,
                            messageRes = R.string.profile_message_signed_out,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update {
                        it.copy(isSubmitting = false, errorRes = e.toMessageRes())
                    }
                }
            }
        }

        fun dismissError() {
            operation.update { it.copy(errorRes = null) }
        }

        fun dismissMessage() {
            operation.update { it.copy(messageRes = null) }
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
                    operation.update { it.copy(errorRes = e.toMessageRes()) }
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

        private fun Throwable.toMessageRes(): Int =
            when (this) {
                is RemoteException ->
                    when (error) {
                        RemoteError.INVALID_CREDENTIALS -> R.string.profile_error_credentials
                        RemoteError.EMAIL_ALREADY_USED -> R.string.profile_error_email_exists
                        RemoteError.WEAK_PASSWORD -> R.string.profile_error_weak_password
                        RemoteError.EMAIL_NOT_CONFIRMED -> R.string.profile_error_email_not_confirmed
                        RemoteError.RATE_LIMITED -> R.string.profile_error_rate_limit
                        RemoteError.SIGNUP_DISABLED -> R.string.profile_error_signup_disabled
                        RemoteError.NETWORK -> R.string.profile_error_network
                        RemoteError.SESSION_EXPIRED,
                        RemoteError.NOT_AUTHENTICATED,
                        -> R.string.profile_error_sync_login
                        RemoteError.PERMISSION_DENIED,
                        RemoteError.NOT_FOUND,
                        RemoteError.CONFLICT,
                        RemoteError.SERVER_UNAVAILABLE,
                        RemoteError.UNKNOWN,
                        -> R.string.profile_error_generic
                    }
                is IOException -> R.string.profile_error_network
                is IllegalStateException -> R.string.profile_error_sync_login
                else -> R.string.profile_error_generic
            }

        private data class FormState(
            val email: String = "",
            val password: String = "",
        )

        private data class OperationState(
            val isSubmitting: Boolean = false,
            val isSyncing: Boolean = false,
            val lastSyncAt: Long?,
            @StringRes val messageRes: Int? = null,
            @StringRes val errorRes: Int? = null,
        )
    }
