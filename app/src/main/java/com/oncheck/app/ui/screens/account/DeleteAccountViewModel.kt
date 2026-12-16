package com.oncheck.app.ui.screens.account

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.data.remote.GoogleCredentialResult
import com.oncheck.app.data.remote.GoogleIdTokenRequester
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.ReauthenticationProof
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.AccountRepository
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.repository.DeleteAccountResult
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

data class DeleteAccountUiState(
    val session: Session = Session.Loading,
    val isSubmitting: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val result: DeleteAccountResult? = null,
)

@HiltViewModel
class DeleteAccountViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val accountRepository: AccountRepository,
        private val googleSignIn: GoogleIdTokenRequester,
    ) : ViewModel() {
        private val operation = MutableStateFlow(OperationState())

        val uiState: StateFlow<DeleteAccountUiState> =
            combine(authRepository.session, operation) { session, operation ->
                DeleteAccountUiState(
                    session = session,
                    isSubmitting = operation.isSubmitting,
                    errorRes = operation.errorRes,
                    result = operation.result,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = DeleteAccountUiState(),
            )

        /** Guarda a Activity antes de abrir o seletor do Google. */
        fun prepareGoogleSignIn(context: Context) {
            googleSignIn.bind(context)
        }

        /**
         * A senha entra só como parâmetro e não fica no estado. Em conta só Google, o seletor de
         * contas confirma a identidade; fechá-lo não é erro e não apaga nada.
         */
        fun deleteAccount(currentPassword: String) {
            val session = uiState.value.session as? Session.Authenticated ?: return
            val usesPassword = AuthProvider.EMAIL in session.providers
            if (usesPassword && currentPassword.isEmpty()) {
                operation.update { it.copy(errorRes = R.string.auth_error_password_empty) }
                return
            }
            if (!usesPassword && AuthProvider.GOOGLE !in session.providers) {
                operation.update { it.copy(errorRes = R.string.profile_error_generic) }
                return
            }
            if (!tryStartSubmitting()) return
            viewModelScope.launch {
                try {
                    val proof =
                        if (usesPassword) {
                            ReauthenticationProof.Password(currentPassword)
                        } else {
                            when (val credential = googleSignIn.request()) {
                                GoogleCredentialResult.Cancelled -> return@launch
                                is GoogleCredentialResult.Token ->
                                    ReauthenticationProof.Google(credential.idToken, credential.rawNonce)
                            }
                        }
                    val result = accountRepository.deleteAccount(proof)
                    operation.update { it.copy(result = result, errorRes = null) }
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

        /** Reserva a exclusão de forma atômica: um toque duplo não chama o repositório duas vezes. */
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
            val result: DeleteAccountResult? = null,
        )
    }
