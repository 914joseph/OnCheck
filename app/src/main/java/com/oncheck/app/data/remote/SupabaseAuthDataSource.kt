package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.GoogleAccountProfile
import com.oncheck.app.domain.model.RecoveryLinkParser
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteUser
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.Identity
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseAuthDataSource
    @Inject
    constructor(
        private val provider: SupabaseClientProvider,
        private val recoveryGuard: RecoverySessionGuard,
    ) : RemoteAuthDataSource {
        private val auth get() = provider.client.auth

        /** Sessão do link, só em memória. Não é o login do app. */
        private var recoverySession: UserSession? = null

        // O cliente só é criado quando alguém começa a coletar.
        override val status: Flow<RemoteAuthStatus> =
            flow {
                emitAll(
                    auth.sessionStatus.map { status ->
                        when (status) {
                            SessionStatus.Initializing -> RemoteAuthStatus.Initializing
                            is SessionStatus.Authenticated -> {
                                val user = status.session.user
                                if (user == null) {
                                    RemoteAuthStatus.NotAuthenticated
                                } else {
                                    RemoteAuthStatus.Authenticated(user.toRemoteUser())
                                }
                            }
                            is SessionStatus.NotAuthenticated,
                            is SessionStatus.RefreshFailure,
                            -> RemoteAuthStatus.NotAuthenticated
                        }
                    },
                )
            }.distinctUntilChanged()

        override fun currentUser(): RemoteUser? = auth.currentUserOrNull()?.toRemoteUser()

        override fun googleAccountProfile(): GoogleAccountProfile? {
            val identity =
                auth
                    .currentUserOrNull()
                    ?.identities
                    .orEmpty()
                    .firstOrNull { it.provider == GOOGLE_PROVIDER }
                    ?: return null
            return identity.identityData.toGoogleAccountProfile()
        }

        override suspend fun signInWithEmail(
            email: String,
            password: String,
        ) = remoteCall {
            auth.signInWith(Email, redirectUrl = null) {
                this.email = email
                this.password = password
            }
        }

        override suspend fun signUpWithEmail(
            email: String,
            password: String,
        ) = remoteCall {
            auth.signUpWith(Email, redirectUrl = null) {
                this.email = email
                this.password = password
            }
            Unit
        }

        override suspend fun resendConfirmationEmail(email: String) =
            remoteCall { auth.resendEmail(OtpType.Email.SIGNUP, email, redirectUrl = null) }

        override suspend fun requestPasswordReset(email: String) =
            remoteCall {
                require(email.isNotBlank()) { "Informe um e-mail." }
                auth.resetPasswordForEmail(email, redirectUrl = RecoveryLinkParser.REDIRECT_URL)
            }

        override suspend fun openRecoveryCode(code: String) =
            remoteCall {
                require(code.isNotBlank()) { "O link de recuperação veio vazio." }
                try {
                    recoverySession = auth.exchangeCodeForSession(code, saveSession = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalArgumentException) {
                    // Sem o verificador PKCE (link aberto em outro aparelho) o SDK recusa antes do HTTP.
                    throw RemoteException(RemoteError.RECOVERY_LINK_INVALID)
                } catch (e: AuthRestException) {
                    throw mapRecoveryFailure(e)
                }
            }

        override suspend fun completePasswordRecovery(newPassword: String) =
            remoteCall {
                require(newPassword.isNotEmpty()) { "Informe a nova senha." }
                val recovered =
                    recoverySession ?: throw RemoteException(RemoteError.RECOVERY_LINK_INVALID)
                recoveryGuard.inRecovery {
                    val previous = auth.currentSessionOrNull()
                    try {
                        auth.importSession(recovered, autoRefresh = false)
                        try {
                            auth.updateUser(redirectUrl = null) {
                                password = newPassword
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: AuthRestException) {
                            throw mapRecoveryFailure(e)
                        }
                        recoverySession = null
                    } finally {
                        restoreSessionAfterRecovery(previous)
                    }
                }
            }

        override suspend fun refreshSession() = remoteCall { auth.refreshCurrentSession() }

        override suspend fun signInWithGoogle(
            idToken: String,
            rawNonce: String,
        ) = remoteCall {
            require(idToken.isNotBlank()) { "O token do Google veio vazio." }
            require(rawNonce.isNotBlank()) { "O nonce do Google veio vazio." }
            auth.signInWith(IDToken, redirectUrl = null) {
                this.idToken = idToken
                provider = Google
                nonce = rawNonce
            }
            Unit
        }

        override suspend fun linkGoogle(
            idToken: String,
            rawNonce: String,
        ) = remoteCall {
            require(idToken.isNotBlank()) { "O token do Google veio vazio." }
            require(rawNonce.isNotBlank()) { "O nonce do Google veio vazio." }
            auth.linkIdentityWithIdToken(provider = Google, idToken = idToken) {
                nonce = rawNonce
            }
            // O vínculo muda as identidades sem trocar o token; sem isso o Perfil continua "não vinculado".
            auth.retrieveUserForCurrentSession(updateSession = true)
            Unit
        }

        override suspend fun unlinkGoogle(identityId: String) =
            remoteCall {
                require(identityId.isNotBlank()) { "Não há conta Google para desvincular." }
                auth.unlinkIdentity(identityId)
                auth.retrieveUserForCurrentSession(updateSession = true)
                Unit
            }

        override suspend fun updateEmail(newEmail: String) =
            remoteCall {
                require(newEmail.isNotBlank()) { "Informe o novo e-mail." }
                auth.updateUser(redirectUrl = null) {
                    email = newEmail
                }
                Unit
            }

        override suspend fun updatePassword(
            newPassword: String,
            currentPassword: String,
        ) = remoteCall {
            require(newPassword.isNotEmpty()) { "Informe a nova senha." }
            require(currentPassword.isNotEmpty()) { "Informe sua senha atual." }
            auth.updateUser(redirectUrl = null) {
                password = newPassword
                this.currentPassword = currentPassword
            }
            Unit
        }

        override suspend fun reauthenticateWithGoogle(
            idToken: String,
            rawNonce: String,
        ) = remoteCall {
            require(idToken.isNotBlank()) { "O token do Google veio vazio." }
            require(rawNonce.isNotBlank()) { "O nonce do Google veio vazio." }
            val previousSession =
                auth.currentSessionOrNull() ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
            val previousUserId =
                auth.currentUserOrNull()?.id ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
            auth.signInWith(IDToken, redirectUrl = null) {
                this.idToken = idToken
                provider = Google
                nonce = rawNonce
            }
            if (auth.currentUserOrNull()?.id != previousUserId) {
                try {
                    auth.importSession(previousSession, autoRefresh = true)
                } catch (e: CancellationException) {
                    throw e
                } catch (ignored: Exception) {
                    auth.clearSession()
                    throw RemoteException(RemoteError.SESSION_EXPIRED)
                }
                throw RemoteException(RemoteError.GOOGLE_WRONG_ACCOUNT)
            }
            Unit
        }

        override suspend fun signOut() {
            try {
                auth.signOut()
            } catch (e: CancellationException) {
                throw e
            } catch (ignored: Exception) {
                // A revogação no servidor é de melhor esforço: offline, a sessão local sai do mesmo jeito.
            } finally {
                auth.clearSession()
            }
        }

        /**
         * Tira a sessão de recuperação do cliente. Se a pessoa já estava logada, a sessão dela volta.
         * [clearSession] apaga o verificador PKCE: um e-mail pedido no meio da troca precisa continuar
         * válido, então o verificador que ainda existir é gravado de novo.
         */
        private suspend fun restoreSessionAfterRecovery(previous: UserSession?) {
            if (previous != null) {
                try {
                    auth.importSession(previous, autoRefresh = true)
                    return
                } catch (e: CancellationException) {
                    throw e
                } catch (ignored: Exception) {
                    // A sessão anterior não voltou; segue o caminho de quem não estava logado.
                }
            }
            val verifier =
                try {
                    auth.codeVerifierCache.loadCodeVerifier()
                } catch (e: CancellationException) {
                    throw e
                } catch (ignored: Exception) {
                    null
                }
            auth.clearSession()
            if (!verifier.isNullOrBlank()) {
                auth.codeVerifierCache.saveCodeVerifier(verifier)
            }
        }
    }

private fun mapRecoveryFailure(error: AuthRestException): RemoteException {
    val mapped = SupabaseErrorMapper.map(error)
    return when (mapped.error) {
        RemoteError.RATE_LIMITED,
        RemoteError.SERVER_UNAVAILABLE,
        RemoteError.WEAK_PASSWORD,
        RemoteError.SAME_PASSWORD,
        RemoteError.NETWORK,
        -> mapped
        else -> RemoteException(RemoteError.RECOVERY_LINK_INVALID)
    }
}

private fun UserInfo.toRemoteUser(): RemoteUser {
    val linked = identities.orEmpty()
    if (linked.isEmpty()) {
        return RemoteUser(
            id = id,
            email = email.orEmpty(),
            emailVerified = emailConfirmedAt != null,
        )
    }
    val providers = mutableSetOf<AuthProvider>()
    var googleIdentityId: String? = null
    for (identity in linked) {
        when (identity.provider) {
            EMAIL_PROVIDER -> providers += AuthProvider.EMAIL
            GOOGLE_PROVIDER -> {
                providers += AuthProvider.GOOGLE
                googleIdentityId = identity.googleIdentityId()
            }
            else -> Unit
        }
    }
    return RemoteUser(
        id = id,
        email = email.orEmpty(),
        emailVerified = emailConfirmedAt != null,
        providers = providers,
        googleIdentityId = googleIdentityId,
    )
}

/** `identity_id` é o que o servidor espera ao desvincular; `id` cobre respostas antigas sem esse campo. */
private fun Identity.googleIdentityId(): String = identityId?.takeIf { it.isNotBlank() } ?: id

private const val EMAIL_PROVIDER = "email"
private const val GOOGLE_PROVIDER = "google"
