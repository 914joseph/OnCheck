package com.oncheck.app.data.repository

import com.oncheck.app.domain.model.GoogleAccountRules
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.validation.EmailValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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

        override suspend fun signInWithGoogle(
            idToken: String,
            rawNonce: String,
        ) = remote.signInWithGoogle(idToken, rawNonce)

        override suspend fun linkGoogle(
            idToken: String,
            rawNonce: String,
        ) = remote.linkGoogle(idToken, rawNonce)

        override suspend fun unlinkGoogle(password: String) {
            require(password.isNotEmpty()) { "Informe sua senha." }
            val session =
                session.first() as? Session.Authenticated
                    ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
            if (!GoogleAccountRules.canUnlink(session.providers)) {
                throw RemoteException(RemoteError.CANNOT_UNLINK_ONLY_LOGIN)
            }
            val identityId = session.googleIdentityId ?: throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
            // A senha primeiro: se ela estiver errada, o Google continua vinculado.
            remote.signInWithEmail(EmailValidator.normalize(session.email), password)
            remote.unlinkGoogle(identityId)
        }

        override suspend fun resendConfirmationEmail(email: String) =
            remote.resendConfirmationEmail(EmailValidator.normalize(email))

        override suspend fun refreshSession() = sessionManager.refresh()

        override suspend fun signOut() = sessionManager.signOut()

        override fun currentUserId(): String? = sessionManager.currentUserId()
    }
