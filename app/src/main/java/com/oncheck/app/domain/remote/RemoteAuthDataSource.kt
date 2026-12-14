package com.oncheck.app.domain.remote

import com.oncheck.app.domain.model.AuthProvider
import kotlinx.coroutines.flow.Flow

data class RemoteUser(
    val id: String,
    val email: String,
    /** alse quando o servidor ainda espera o clique no link de confirmação enviado por e-mail. */
    val emailVerified: Boolean = true,
    /** Provedores com os quais a conta consegue entrar. E-mail é o padrão de quem já existia nos testes. */
    val providers: Set<AuthProvider> = setOf(AuthProvider.EMAIL),
    /** Identificador da identidade Google no servidor, para desvincular. */
    val googleIdentityId: String? = null,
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

    /**
     * Entra (ou cria a conta) com o ID token nativo do Google.
     * [rawNonce] é o valor cru; o hash correspondente já foi enviado ao Google.
     */
    suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
    )

    /** Vincula o Google à conta já autenticada. Falha se o token já pertence a outra conta. */
    suspend fun linkGoogle(
        idToken: String,
        rawNonce: String,
    )

    /** Remove a identidade Google. O servidor recusa se ela for a única forma de entrar. */
    suspend fun unlinkGoogle(identityId: String)

    /** Limpa a sessão local mesmo que o servidor não possa ser avisado. */
    suspend fun signOut()
}
