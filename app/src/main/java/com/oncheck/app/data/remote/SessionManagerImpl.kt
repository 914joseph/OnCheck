package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.repository.SessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionManagerImpl
    @Inject
    constructor(
        private val auth: RemoteAuthDataSource,
    ) : SessionManager {
        override val session: Flow<Session> =
            auth.status
                .map { status ->
                    when (status) {
                        RemoteAuthStatus.Initializing -> Session.Loading
                        RemoteAuthStatus.NotAuthenticated -> Session.Guest
                        is RemoteAuthStatus.Authenticated ->
                            Session.Authenticated(userId = status.user.id, email = status.user.email)
                    }
                }.distinctUntilChanged()

        override fun currentUserId(): String? = auth.currentUser()?.id

        override suspend fun refresh() = auth.refreshSession()

        override suspend fun signOut() = auth.signOut()
    }
