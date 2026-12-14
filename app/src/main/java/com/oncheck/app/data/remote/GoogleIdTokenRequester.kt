package com.oncheck.app.data.remote

import android.content.Context

/** Resultado do seletor de contas. O token só vive até ser trocado pela sessão. */
sealed interface GoogleCredentialResult {
    data class Token(
        val idToken: String,
        val rawNonce: String,
    ) : GoogleCredentialResult

    /** A pessoa fechou o seletor. Não é falha. */
    data object Cancelled : GoogleCredentialResult
}

/**
 * Pede o ID token nativo do Google. [bind] recebe o contexto da tela porque o seletor precisa
 * de uma Activity, e cada tela vincula o seu antes de chamar [request].
 */
interface GoogleIdTokenRequester {
    fun bind(context: Context)

    suspend fun request(): GoogleCredentialResult
}
