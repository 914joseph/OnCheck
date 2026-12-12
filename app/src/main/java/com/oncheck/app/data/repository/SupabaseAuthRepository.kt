package com.oncheck.app.data.repository

import com.oncheck.app.domain.model.AuthSessionState
import com.oncheck.app.domain.repository.AuthRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SupabaseAuthRepository
    @Inject
    constructor(
        private val client: SupabaseClient,
    ) : AuthRepository {
        override val session: Flow<AuthSessionState> =
            client.auth.sessionStatus.map { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        val user = status.session.user
                        if (user == null) {
                            AuthSessionState.SignedOut
                        } else {
                            AuthSessionState.SignedIn(userId = user.id, email = user.email.orEmpty())
                        }
                    }
                    SessionStatus.Initializing -> AuthSessionState.Loading
                    is SessionStatus.NotAuthenticated,
                    is SessionStatus.RefreshFailure,
                    -> AuthSessionState.SignedOut
                }
            }

        override suspend fun signIn(
            email: String,
            password: String,
        ) {
            client.auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
        }

        override suspend fun signUp(
            email: String,
            password: String,
        ) {
            client.auth.signUpWith(Email) {
                this.email = email
                this.password = password
            }
        }

        override suspend fun signOut() {
            client.auth.signOut()
        }

        override fun currentUserId(): String? = client.auth.currentUserOrNull()?.id
    }
