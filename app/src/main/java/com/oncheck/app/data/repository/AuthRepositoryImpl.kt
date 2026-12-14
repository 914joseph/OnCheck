package com.oncheck.app.data.repository

import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.validation.EmailValidator
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Credenciais ficam aqui; o estado da sessão é do [SessionManager]. */
class AuthRepositoryImpl
    @Inject
    constructor(
        private val remote: RemoteAuthDataSource,
        private val sessionManager: SessionManager,
    ) : AuthRepository {
        override val session: Flow<Session> = sessionManager.session

        override suspend fun signIn(
            email: String,
            password: String,
        ) = remote.signInWithEmail(EmailValidator.normalize(email), password)

        override suspend fun signUp(
            email: String,
            password: String,
        ) = remote.signUpWithEmail(EmailValidator.normalize(email), password)

        override suspend fun resendConfirmationEmail(email: String) =
            remote.resendConfirmationEmail(EmailValidator.normalize(email))

        override suspend fun refreshSession() = sessionManager.refresh()

        override suspend fun signOut() = sessionManager.signOut()

        override fun currentUserId(): String? = sessionManager.currentUserId()
    }
