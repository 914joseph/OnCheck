package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.repository.GuestModeStore
import com.oncheck.app.domain.repository.SessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionManagerImpl
    @Inject
    constructor(
        private val auth: RemoteAuthDataSource,
        private val guestMode: GuestModeStore,
    ) : SessionManager {
        override val session: Flow<Session> =
            combine(auth.status, guestMode.chosen) { status, guestChosen ->
                when (status) {
                    RemoteAuthStatus.Initializing -> Session.Loading
                    RemoteAuthStatus.NotAuthenticated -> if (guestChosen) Session.Guest else Session.Undecided
                    is RemoteAuthStatus.Authenticated ->
                        Session.Authenticated(
                            userId = status.user.id,
                            email = status.user.email,
                            emailVerified = status.user.emailVerified,
                            providers = status.user.providers,
                            googleIdentityId = status.user.googleIdentityId,
                        )
                }
            }.distinctUntilChanged()

        override fun currentUserId(): String? = auth.currentUser()?.id

        override suspend fun continueAsGuest() = guestMode.markChosen()

        override suspend fun refresh() = auth.refreshSession()

        override suspend fun signOut() {
            // Antes do logout, para a sessão ir direto de Authenticated a Guest, sem passar por Undecided.
            guestMode.markChosen()
            auth.signOut()
        }
    }
