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

    suspend fun resendConfirmationEmail(email: String)

    /** Renova a sessão agora para ler do servidor o estado novo da conta, como o e-mail verificado. */
    suspend fun refreshSession()

    suspend fun signOut()

    fun currentUserId(): String?
}
