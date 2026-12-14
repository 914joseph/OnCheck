package com.oncheck.app.domain.model

/**
 * Estado da conta no app. O visitante nunca tem sessão remota: [Guest] é uma escolha gravada no
 * aparelho, e [Undecided] é o estado de quem ainda não escolheu entre entrar e usar como visitante.
 */
sealed interface Session {
    /** A sessão guardada ainda está sendo lida ou renovada. */
    data object Loading : Session

    /** Sem conta e sem escolha gravada: o app mostra a tela "Bem-vindo". */
    data object Undecided : Session

    /** Visitante: sem conta, com os dados só no aparelho. */
    data object Guest : Session

    data class Authenticated(
        val userId: String,
        val email: String,
        val emailVerified: Boolean = true,
        val providers: Set<AuthProvider> = setOf(AuthProvider.EMAIL),
        val googleIdentityId: String? = null,
    ) : Session
}
