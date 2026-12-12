package com.oncheck.app.domain.model

/** Estado da conta no app. O modo visitante é a ausência de sessão: [Guest]. */
sealed interface Session {
    /** A sessão guardada ainda está sendo lida ou renovada. */
    data object Loading : Session

    data object Guest : Session

    data class Authenticated(
        val userId: String,
        val email: String,
    ) : Session
}
