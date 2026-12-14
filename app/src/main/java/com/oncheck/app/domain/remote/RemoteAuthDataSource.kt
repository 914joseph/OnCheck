package com.oncheck.app.domain.remote

import kotlinx.coroutines.flow.Flow

data class RemoteUser(
    val id: String,
    val email: String,
    /** alse quando o servidor ainda espera o clique no link de confirmação enviado por e-mail. */
    val emailVerified: Boolean = true,
)

sealed interface RemoteAuthStatus {
    /** O SDK ainda está lendo a sessão guardada ou renovando o token. */
    data object Initializing : RemoteAuthStatus

    data object NotAuthenticated : RemoteAuthStatus

    data class Authenticated(
        val user: RemoteUser,
    ) : RemoteAuthStatus
}

/** Autenticação no backend. Falhas chegam como [RemoteException]. */
interface RemoteAuthDataSource {
    val status: Flow<RemoteAuthStatus>

    fun currentUser(): RemoteUser?

    suspend fun signInWithEmail(
        email: String,
        password: String,
    )

    /** Com a confirmação de e-mail ligada no servidor, a conta nasce sem sessão. */
    suspend fun signUpWithEmail(
        email: String,
        password: String,
    )

    /** Reenvia o e-mail de confirmação. Responde igual exista a conta ou não, para não revelar cadastros. */
    suspend fun resendConfirmationEmail(email: String)

    suspend fun refreshSession()

    /** Limpa a sessão local mesmo que o servidor não possa ser avisado. */
    suspend fun signOut()
}
