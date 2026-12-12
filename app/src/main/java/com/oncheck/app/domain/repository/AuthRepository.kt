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

    suspend fun resendConfirmationEmail(email: String)

    /** Renova a sessão agora para ler do servidor o estado novo da conta, como o e-mail verificado. */
    suspend fun refreshSession()

    suspend fun signOut()

    fun currentUserId(): String?
}
