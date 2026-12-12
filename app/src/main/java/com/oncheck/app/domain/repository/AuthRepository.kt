package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.AuthSessionState
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val session: Flow<AuthSessionState>

    suspend fun signIn(
        email: String,
        password: String,
    )

    suspend fun signUp(
        email: String,
        password: String,
    )

    suspend fun signOut()

    fun currentUserId(): String?
}
