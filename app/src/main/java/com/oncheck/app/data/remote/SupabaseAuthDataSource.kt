package com.oncheck.app.data.remote

import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteUser
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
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
    ) : RemoteAuthDataSource {
        private val auth get() = provider.client.auth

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

        override suspend fun signInWithEmail(
            email: String,
            password: String,
        ) = remoteCall {
            auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
        }

        override suspend fun signUpWithEmail(
            email: String,
            password: String,
        ) = remoteCall {
            auth.signUpWith(Email) {
                this.email = email
                this.password = password
            }
            Unit
        }

        override suspend fun resendConfirmationEmail(email: String) =
            remoteCall { auth.resendEmail(OtpType.Email.SIGNUP, email) }

        override suspend fun refreshSession() = remoteCall { auth.refreshCurrentSession() }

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
    }

private fun UserInfo.toRemoteUser() =
    RemoteUser(
        id = id,
        email = email.orEmpty(),
        emailVerified =
            emailConfirmedAt != null,
    )
