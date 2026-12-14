package com.oncheck.app.ui.screens.profile

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.data.remote.GoogleCredentialResult
import com.oncheck.app.data.remote.GoogleIdTokenRequester
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.GoogleAccountRules
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.ConfirmationResender
import com.oncheck.app.ui.common.toAccountMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val session: Session = Session.Loading,
    val isSubmitting: Boolean = false,
    val isSyncing: Boolean = false,
    val isCheckingEmail: Boolean = false,
    val lastSyncAt: Long? = null,
    @StringRes val messageRes: Int? = null,
    @StringRes val errorRes: Int? = null,
    val resend: ConfirmationResender.State = ConfirmationResender.State(),
)

@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val syncRepository: SyncRepository,
        private val googleSignIn: GoogleIdTokenRequester,
    ) : ViewModel() {
        private val operation =
            MutableStateFlow(OperationState(lastSyncAt = syncRepository.lastSyncAt()))
        private val resender = ConfirmationResender(viewModelScope, authRepository)

        val uiState: StateFlow<ProfileUiState> =
            combine(authRepository.session, operation, resender.state) { session, operation, resend ->
                ProfileUiState(
                    session = session,
                    isSubmitting = operation.isSubmitting,
                    isSyncing = operation.isSyncing,
                    isCheckingEmail = operation.isCheckingEmail,
                    lastSyncAt = operation.lastSyncAt,
                    messageRes = operation.messageRes,
                    errorRes = operation.errorRes,
                    resend = resend,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = ProfileUiState(lastSyncAt = syncRepository.lastSyncAt()),
            )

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
                        it.copy(isSyncing = false, errorRes = e.toAccountMessageRes())
                    }
                }
            }
        }

        /**
         * Sai da conta e volta ao modo visitante. [keepData] decide o destino das despesas e
         * categorias deste aparelho; a tela só chama isto depois da confirmação da pessoa.
         */
        fun signOut(keepData: Boolean) {
            if (operation.value.isSubmitting || operation.value.isSyncing) return
            viewModelScope.launch {
                operation.update { it.copy(isSubmitting = true, messageRes = null, errorRes = null) }
                try {
                    // Os dados primeiro: se o app morrer no meio, a pessoa continua logada, nunca
                    // deslogada com dados que mandou apagar.
                    if (keepData) syncRepository.keepLocalData() else syncRepository.clearLocalData()
                    authRepository.signOut()
                    operation.update {
                        it.copy(
                            isSubmitting = false,
                            lastSyncAt = null,
                            messageRes =
                                if (keepData) {
                                    R.string.profile_message_signed_out_kept
                                } else {
                                    R.string.profile_message_signed_out_erased
                                },
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update {
                        it.copy(isSubmitting = false, errorRes = e.toAccountMessageRes())
                    }
                }
            }
        }

        /** Reenvia o e-mail de confirmação da conta aberta. A verificação não bloqueia o uso do app. */
        fun resendConfirmation() {
            val session = uiState.value.session as? Session.Authenticated ?: return
            if (!session.emailVerified) resender.resend(session.email)
        }

        /** "Já confirmei": renova a sessão para o servidor dizer se o e-mail já foi confirmado. */
        fun recheckEmailVerification() {
            if (operation.value.isCheckingEmail) return
            viewModelScope.launch {
                operation.update { it.copy(isCheckingEmail = true, messageRes = null, errorRes = null) }
                try {
                    authRepository.refreshSession()
                    val verified = (authRepository.session.first() as? Session.Authenticated)?.emailVerified == true
                    operation.update {
                        it.copy(
                            isCheckingEmail = false,
                            messageRes =
                                if (verified) {
                                    R.string.profile_message_email_verified
                                } else {
                                    R.string.profile_message_email_still_unverified
                                },
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(isCheckingEmail = false, errorRes = e.toAccountMessageRes()) }
                }
            }
        }

        /** Guarda a Activity da tela antes de abrir o seletor do Google. */
        fun prepareGoogleSignIn(context: Context) {
            googleSignIn.bind(context)
        }

        /** A reautenticação do vínculo é a pessoa escolher a conta Google de novo. */
        fun linkGoogle() {
            val session = uiState.value.session as? Session.Authenticated ?: return
            if (AuthProvider.GOOGLE in session.providers) return
            if (!tryStartAccountChange()) return
            viewModelScope.launch {
                try {
                    when (val result = googleSignIn.request()) {
                        GoogleCredentialResult.Cancelled -> Unit
                        is GoogleCredentialResult.Token -> {
                            authRepository.linkGoogle(result.idToken, result.rawNonce)
                            operation.update { it.copy(messageRes = R.string.profile_message_google_linked) }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        /**
         * Pede a senha de novo e só então desvincula. Senha vazia nem sai da tela;
         * conta só com Google nem chega ao servidor.
         */
        fun unlinkGoogle(password: String) {
            if (password.isEmpty()) return
            val session = uiState.value.session as? Session.Authenticated ?: return
            if (!GoogleAccountRules.canUnlink(session.providers)) {
                operation.update {
                    it.copy(messageRes = null, errorRes = R.string.profile_error_google_only_login)
                }
                return
            }
            if (!tryStartAccountChange()) return
            viewModelScope.launch {
                try {
                    authRepository.unlinkGoogle(password)
                    operation.update { it.copy(messageRes = R.string.profile_message_google_unlinked) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        /** Reserva vínculo ou desvínculo: um toque duplo não chama o servidor duas vezes. */
        private fun tryStartAccountChange(): Boolean {
            while (true) {
                val current = operation.value
                if (current.isSubmitting || current.isSyncing || current.isCheckingEmail) return false
                val next = current.copy(isSubmitting = true, messageRes = null, errorRes = null)
                if (operation.compareAndSet(current, next)) return true
            }
        }

        fun dismissError() {
            operation.update { it.copy(errorRes = null) }
        }

        fun dismissMessage() {
            operation.update { it.copy(messageRes = null) }
        }

        private data class OperationState(
            val isSubmitting: Boolean = false,
            val isSyncing: Boolean = false,
            val isCheckingEmail: Boolean = false,
            val lastSyncAt: Long?,
            @StringRes val messageRes: Int? = null,
            @StringRes val errorRes: Int? = null,
        )
    }
