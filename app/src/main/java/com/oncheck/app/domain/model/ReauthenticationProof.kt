package com.oncheck.app.domain.model

/**
 * Prova de identidade antes de uma ação sensível. As classes não são `data class` de propósito:
 * o `toString` padrão não expõe senha nem token em log ou mensagem de erro.
 */
sealed interface ReauthenticationProof {
    class Password(
        val value: String,
    ) : ReauthenticationProof

    class Google(
        val idToken: String,
        val rawNonce: String,
    ) : ReauthenticationProof
}
