package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Session
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val session: Flow<Session>

    suspend fun signIn(
        email: String,
        password: String,
    )

    suspend fun signUp(
        email: String,
        password: String,
    )

    suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
    )

    suspend fun linkGoogle(
        idToken: String,
        rawNonce: String,
    )

    /**
     * Confirma a senha da conta e só então desvincula o Google.
     * Recusa quando o Google é a única forma de entrar.
     */
    suspend fun unlinkGoogle(password: String)

    /**
     * Confirma a senha atual e pede a troca do e-mail. O servidor envia o link de confirmação ao
     * novo endereço; a sessão continua válida com o e-mail atual até a confirmação.
     */
    suspend fun changeEmail(
        newEmail: String,
        currentPassword: String,
    )

    /** Confirma a senha atual e define a nova. A sessão continua válida. */
    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    )

    suspend fun resendConfirmationEmail(email: String)

    /** Pede o e-mail de redefinição. Não revela se o endereço tem conta. */
    suspend fun requestPasswordReset(email: String)

    /** Abre o código do link de redefinição, sem iniciar uma sessão de uso do app. */
    suspend fun openRecoveryLink(code: String)

    /** Define a senha nova a partir do link já aberto. A sessão de antes continua valendo. */
    suspend fun completePasswordRecovery(newPassword: String)

    /** Renova a sessão agora para ler do servidor o estado novo da conta, como o e-mail verificado. */
    suspend fun refreshSession()

    suspend fun signOut()

    fun currentUserId(): String?
}
