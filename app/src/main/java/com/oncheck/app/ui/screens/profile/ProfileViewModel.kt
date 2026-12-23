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
import com.oncheck.app.domain.model.SyncPhase
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.repository.AvatarEncoder
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.domain.validation.ProfileName
import com.oncheck.app.domain.validation.ProfileNameError
import com.oncheck.app.ui.common.ConfirmationResender
import com.oncheck.app.ui.common.toAccountMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Leitura de nome e foto. Separado da sessão: visitante não é erro, e erro não é visitante. */
sealed interface ProfileDetails {
    data object Loading : ProfileDetails

    class Ready(
        val displayName: String?,
        val avatarJpeg: ByteArray?,
    ) : ProfileDetails

    data class Failed(
        @StringRes val messageRes: Int,
    ) : ProfileDetails
}

data class ProfileUiState(
    val session: Session = Session.Loading,
    val isSubmitting: Boolean = false,
    val isSyncing: Boolean = false,
    val isCheckingEmail: Boolean = false,
    val lastSyncAt: Long? = null,
    @StringRes val messageRes: Int? = null,
    @StringRes val errorRes: Int? = null,
    val resend: ConfirmationResender.State = ConfirmationResender.State(),
    val details: ProfileDetails = ProfileDetails.Loading,
    val syncPhase: SyncPhase = SyncPhase.HIDDEN,
    val pendingCount: Int = 0,
    @StringRes val syncErrorRes: Int? = null,
)

@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val syncRepository: SyncRepository,
        private val googleSignIn: GoogleIdTokenRequester,
        private val profileRepository: ProfileRepository,
        private val avatarEncoder: AvatarEncoder,
    ) : ViewModel() {
        private val operation =
            MutableStateFlow(OperationState(lastSyncAt = syncRepository.lastSyncAt()))
        private val resender = ConfirmationResender(viewModelScope, authRepository)
        private var loadJob: Job? = null
        private var loadGeneration = 0

        val uiState: StateFlow<ProfileUiState> =
            combine(
                authRepository.session,
                operation,
                resender.state,
                syncRepository.observeStatus(),
            ) { session, operation, resend, sync ->
                val signedIn = session is Session.Authenticated
                ProfileUiState(
                    session = session,
                    isSubmitting = operation.isSubmitting,
                    isSyncing = operation.isSyncing || (signedIn && sync.running),
                    isCheckingEmail = operation.isCheckingEmail,
                    lastSyncAt = if (signedIn) sync.lastSyncAt ?: operation.lastSyncAt else operation.lastSyncAt,
                    messageRes = operation.messageRes,
                    errorRes = operation.errorRes,
                    resend = resend,
                    details = operation.details,
                    syncPhase = if (signedIn) sync.phase else SyncPhase.HIDDEN,
                    pendingCount = if (signedIn) sync.pendingCount else 0,
                    syncErrorRes = sync.failure?.let { RemoteException(it).toAccountMessageRes() },
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = ProfileUiState(lastSyncAt = syncRepository.lastSyncAt()),
            )

        init {
            viewModelScope.launch {
                authRepository.session.collect { session ->
                    when (session) {
                        // Ainda lendo a sessão: não é saída da conta e não apaga a cópia desta.
                        Session.Loading -> showCachedDisplayWhileSessionLoads()
                        is Session.Authenticated -> {
                            val userId = session.userId
                            if (userId != operation.value.ownerId) {
                                // A sincronização anterior pode ser de outra conta; comece pelo valor desta.
                                operation.update { it.copy(lastSyncAt = syncRepository.lastSyncAt()) }
                                startLoad(userId)
                            }
                        }
                        Session.Guest,
                        Session.Undecided,
                        -> {
                            // Sem conta não há perfil remoto. Não vira erro: a tela usa o estado da sessão.
                            loadJob?.cancel()
                            loadGeneration++
                            operation.update {
                                it.copy(ownerId = null, details = ProfileDetails.Loading, lastSyncAt = null)
                            }
                            clearCachedDisplayQuietly()
                        }
                    }
                }
            }
        }

        /** Lê de novo depois de uma falha. Enquanto carrega, o nome e a foto anteriores saem da tela. */
        fun retryProfile() {
            val userId = (uiState.value.session as? Session.Authenticated)?.userId ?: return
            if (operation.value.details !is ProfileDetails.Failed) return
            startLoad(userId)
        }

        fun saveDisplayName(raw: String) {
            val session = uiState.value.session as? Session.Authenticated ?: return
            if (operation.value.details !is ProfileDetails.Ready) return
            when (ProfileName.validate(raw)) {
                ProfileNameError.EMPTY -> {
                    operation.update { it.copy(messageRes = null, errorRes = R.string.profile_error_name_empty) }
                    return
                }
                ProfileNameError.TOO_LONG -> {
                    operation.update { it.copy(messageRes = null, errorRes = R.string.profile_error_name_long) }
                    return
                }
                null -> Unit
            }
            if (!tryStartAccountChange()) return
            viewModelScope.launch {
                try {
                    val saved = profileRepository.updateDisplayName(raw)
                    operation.update { current ->
                        if (current.ownerId != session.userId) {
                            current
                        } else {
                            val ready = current.details as? ProfileDetails.Ready
                            if (ready == null) {
                                current
                            } else {
                                current.copy(
                                    details = ProfileDetails.Ready(saved, ready.avatarJpeg),
                                    messageRes = R.string.profile_message_name_saved,
                                    errorRes = null,
                                )
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(messageRes = null, errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
                }
            }
        }

        fun saveAvatar(
            uri: String,
            panX: Float,
            panY: Float,
        ) {
            val session = uiState.value.session as? Session.Authenticated ?: return
            if (operation.value.details !is ProfileDetails.Ready) return
            if (uri.isBlank()) return
            if (!tryStartAccountChange()) return
            viewModelScope.launch {
                try {
                    val jpeg = avatarEncoder.encode(uri, panX, panY)
                    profileRepository.updateAvatar(jpeg)
                    operation.update { current ->
                        if (current.ownerId != session.userId) {
                            current
                        } else {
                            val ready = current.details as? ProfileDetails.Ready
                            if (ready == null) {
                                current
                            } else {
                                current.copy(
                                    details = ProfileDetails.Ready(ready.displayName, jpeg),
                                    messageRes = R.string.profile_message_photo_saved,
                                    errorRes = null,
                                )
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    operation.update { it.copy(messageRes = null, errorRes = e.toAccountMessageRes()) }
                } finally {
                    operation.update { it.copy(isSubmitting = false) }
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
                    clearCachedDisplayQuietly()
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
                            // O vínculo não troca o userId, então a leitura inicial não roda de novo.
                            reloadAfterGoogleLink(session.userId)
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

        /**
         * Publica o perfil já com o que o Google preencheu, sem passar de novo por "Carregando perfil…".
         * Se a leitura falhar e ainda não havia perfil pronto, a falha fica na tela e o vínculo permanece.
         */
        private suspend fun reloadAfterGoogleLink(userId: String) {
            val generation = ++loadGeneration
            loadJob?.cancel()
            var loadError: Exception? = null
            val profile =
                try {
                    profileRepository.load()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    loadError = e
                    null
                }
            val error = loadError
            operation.update { current ->
                if (generation != loadGeneration || current.ownerId != userId) {
                    current
                } else {
                    val details =
                        when {
                            profile != null -> ProfileDetails.Ready(profile.displayName, profile.avatarJpeg)
                            current.details is ProfileDetails.Ready -> current.details
                            error != null -> ProfileDetails.Failed(error.toAccountMessageRes())
                            else -> current.details
                        }
                    current.copy(
                        details = details,
                        messageRes = R.string.profile_message_google_linked,
                        errorRes = null,
                    )
                }
            }
        }

        /**
         * Troca de conta publica [ProfileDetails.Loading] antes da leitura, para a tela não
         * manter o nome e a foto de quem saiu. Cache desta mesma conta entra em seguida, antes
         * da nuvem.
         */
        private fun startLoad(userId: String) {
            val generation = ++loadGeneration
            loadJob?.cancel()
            operation.update { current ->
                val switchingAccount = current.ownerId != null && current.ownerId != userId
                val hidePrevious = switchingAccount || current.details !is ProfileDetails.Ready
                current.copy(
                    ownerId = userId,
                    details = if (hidePrevious) ProfileDetails.Loading else current.details,
                    messageRes = null,
                    errorRes = null,
                )
            }
            loadJob =
                viewModelScope.launch {
                    val cached = readCachedDisplay()
                    operation.update { current ->
                        if (generation != loadGeneration || current.ownerId != userId) {
                            current
                        } else if (cached != null) {
                            current.copy(
                                details = ProfileDetails.Ready(cached.displayName, cached.avatarJpeg),
                            )
                        } else if (current.details is ProfileDetails.Ready) {
                            // A cópia vista em Initializing não é desta conta.
                            current.copy(details = ProfileDetails.Loading)
                        } else {
                            current
                        }
                    }
                    try {
                        val profile = profileRepository.load()
                        operation.update { current ->
                            if (generation != loadGeneration || current.ownerId != userId) {
                                current
                            } else {
                                current.copy(
                                    details = ProfileDetails.Ready(profile.displayName, profile.avatarJpeg),
                                )
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        operation.update { current ->
                            if (generation != loadGeneration || current.ownerId != userId) {
                                current
                            } else if (current.details is ProfileDetails.Ready) {
                                current
                            } else {
                                current.copy(details = ProfileDetails.Failed(e.toAccountMessageRes()))
                            }
                        }
                    }
                }
        }

        private fun showCachedDisplayWhileSessionLoads() {
            viewModelScope.launch {
                val cached = peekCachedDisplay() ?: return@launch
                operation.update { current ->
                    if (current.ownerId != null) {
                        current
                    } else {
                        current.copy(
                            details = ProfileDetails.Ready(cached.displayName, cached.avatarJpeg),
                        )
                    }
                }
            }
        }

        private suspend fun readCachedDisplay() =
            try {
                profileRepository.cachedDisplay()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }

        private suspend fun peekCachedDisplay() =
            try {
                profileRepository.peekCachedDisplay()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }

        private suspend fun clearCachedDisplayQuietly() {
            try {
                profileRepository.clearCachedDisplay()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A sessão já saiu. A próxima abertura como visitante tenta de novo.
            }
        }

        private data class OperationState(
            val isSubmitting: Boolean = false,
            val isSyncing: Boolean = false,
            val isCheckingEmail: Boolean = false,
            val lastSyncAt: Long?,
            @StringRes val messageRes: Int? = null,
            @StringRes val errorRes: Int? = null,
            val ownerId: String? = null,
            val details: ProfileDetails = ProfileDetails.Loading,
        )
    }
