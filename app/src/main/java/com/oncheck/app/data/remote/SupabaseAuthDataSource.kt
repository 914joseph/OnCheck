package com.oncheck.app.data.remote

import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteUser
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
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
                                    RemoteAuthStatus.Authenticated(RemoteUser(user.id, user.email.orEmpty()))
                                }
                            }
                            is SessionStatus.NotAuthenticated,
                            is SessionStatus.RefreshFailure,
                            -> RemoteAuthStatus.NotAuthenticated
                        }
                    },
                )
            }.distinctUntilChanged()

        override fun currentUser(): RemoteUser? =
            auth.currentUserOrNull()?.let { RemoteUser(it.id, it.email.orEmpty()) }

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
