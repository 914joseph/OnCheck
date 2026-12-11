package com.oncheck.app.domain.model

/** Estado da conta usada pelo app. O modo visitante é representado por [SignedOut]. */
sealed interface AuthSessionState {
    data object Loading : AuthSessionState

    data object SignedOut : AuthSessionState

    data class SignedIn(
        val userId: String,
        val email: String,
    ) : AuthSessionState
}
