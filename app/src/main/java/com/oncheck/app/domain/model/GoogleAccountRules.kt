package com.oncheck.app.domain.model

/**
 * Desvincular o Google só é seguro quando a conta ainda entra com e-mail e senha.
 * Sem isso, a pessoa perderia o único caminho de volta.
 */
object GoogleAccountRules {
    fun canUnlink(providers: Set<AuthProvider>): Boolean =
        AuthProvider.EMAIL in providers && AuthProvider.GOOGLE in providers
}
