package com.oncheck.app.data.repository

import com.oncheck.app.domain.model.AuthSessionState
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class AuthRepositoryImpl
    @Inject
    constructor(
        private val remote: RemoteAuthDataSource,
    ) : AuthRepository {
        override val session: Flow<AuthSessionState> =
            remote.status.map { status ->
                when (status) {
                    RemoteAuthStatus.Initializing -> AuthSessionState.Loading
                    RemoteAuthStatus.NotAuthenticated -> AuthSessionState.SignedOut
                    is RemoteAuthStatus.Authenticated ->
                        AuthSessionState.SignedIn(userId = status.user.id, email = status.user.email)
                }
            }

        override suspend fun signIn(
            email: String,
            password: String,
        ) = remote.signInWithEmail(email, password)

        override suspend fun signUp(
            email: String,
            password: String,
        ) = remote.signUpWithEmail(email, password)

        override suspend fun signOut() = remote.signOut()

        override fun currentUserId(): String? = remote.currentUser()?.id
    }
