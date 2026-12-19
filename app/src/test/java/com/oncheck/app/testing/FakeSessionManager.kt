package com.oncheck.app.testing

import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.SessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSessionManager(
    initial: Session = Session.Guest,
) : SessionManager {
    private val state = MutableStateFlow(initial)

    override val session: Flow<Session> = state

    override fun currentUserId(): String? = (state.value as? Session.Authenticated)?.userId

    override suspend fun continueAsGuest() {
        state.value = Session.Guest
    }

    override suspend fun refresh() = Unit

    override suspend fun signOut() {
        state.value = Session.Guest
    }

    fun show(session: Session) {
        state.value = session
    }
}

fun authenticatedSession(userId: String): Session.Authenticated =
    Session.Authenticated(userId = userId, email = "$userId@example.test")
