package com.oncheck.app.data.repository

import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.GoogleAccountRules
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.validation.AccountValidation
import com.oncheck.app.domain.validation.EmailValidator
import com.oncheck.app.domain.validation.NewPasswordError
import com.oncheck.app.domain.validation.PasswordPolicy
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

        override suspend fun changeEmail(
            newEmail: String,
            currentPassword: String,
        ) {
            val session = requireEmailSession()
            val normalized = EmailValidator.normalize(newEmail)
            require(EmailValidator.validate(normalized) == null) { "Informe um e-mail válido." }
            require(normalized != EmailValidator.normalize(session.email)) {
                "O novo e-mail precisa ser diferente do atual."
            }
            require(currentPassword.isNotEmpty()) { "Informe sua senha." }
            // A senha primeiro: se ela estiver errada, nenhum pedido de troca sai daqui.
            remote.signInWithEmail(EmailValidator.normalize(session.email), currentPassword)
            remote.updateEmail(normalized)
        }

        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
        ) {
            val session = requireEmailSession()
            require(currentPassword.isNotEmpty()) { "Informe sua senha atual." }
            when (AccountValidation.validateNewPassword(currentPassword, newPassword)) {
                NewPasswordError.SAME_AS_CURRENT -> throw RemoteException(RemoteError.SAME_PASSWORD)
                NewPasswordError.POLICY,
                NewPasswordError.TOO_LONG,
                -> throw IllegalArgumentException("A nova senha não cumpre os requisitos.")
                null -> Unit
            }
            remote.signInWithEmail(EmailValidator.normalize(session.email), currentPassword)
            remote.updatePassword(newPassword, currentPassword)
        }

        override suspend fun resendConfirmationEmail(email: String) =
            remote.resendConfirmationEmail(EmailValidator.normalize(email))

        override suspend fun requestPasswordReset(email: String) {
            val normalized = EmailValidator.normalize(email)
            require(EmailValidator.validate(normalized) == null) { "Informe um e-mail válido." }
            try {
                remote.requestPasswordReset(normalized)
            } catch (e: RemoteException) {
                // Rede e limite não dizem se a conta existe. O resto, inclusive "não encontrado",
                // vira o mesmo sucesso para não revelar cadastros.
                when (e.error) {
                    RemoteError.NETWORK,
                    RemoteError.RATE_LIMITED,
                    RemoteError.INVALID_EMAIL,
                    RemoteError.EMAIL_NOT_AUTHORIZED,
                    RemoteError.SERVER_UNAVAILABLE,
                    -> throw e
                    else -> Unit
                }
            }
        }

        override suspend fun openRecoveryLink(code: String) {
            require(code.isNotBlank()) { "O link de recuperação veio vazio." }
            remote.openRecoveryCode(code)
        }

        override suspend fun completePasswordRecovery(newPassword: String) {
            val check = PasswordPolicy.evaluate(newPassword)
            require(check.isValid) { "A nova senha não cumpre os requisitos." }
            remote.completePasswordRecovery(newPassword)
        }

        override suspend fun refreshSession() = sessionManager.refresh()

        override suspend fun signOut() = sessionManager.signOut()

        override fun currentUserId(): String? = sessionManager.currentUserId()

        private suspend fun requireEmailSession(): Session.Authenticated {
            val session =
                session.first() as? Session.Authenticated
                    ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
            if (AuthProvider.EMAIL !in session.providers) {
                throw RemoteException(RemoteError.EMAIL_PROVIDER_REQUIRED)
            }
            return session
        }
    }
