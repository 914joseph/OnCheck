package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.UserProfile

/**
 * Cópia local só para abrir o Perfil. A fonte continua sendo a nuvem.
 * [read] devolve `null` quando não há cópia desta conta.
 */
interface ProfileDisplayCache {
    suspend fun read(userId: String): UserProfile?

    /** Cópia gravada, sem conferir a sessão. Serve enquanto ela ainda está `Initializing`. */
    suspend fun peek(): UserProfile?

    suspend fun write(
        userId: String,
        profile: UserProfile,
    )

    suspend fun clear()
}
