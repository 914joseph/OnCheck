package com.oncheck.app.testing

import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.repository.ProfileDisplayCache

/** Cópia de perfil em memória. [read] só devolve o valor se o dono for o mesmo. */
class FakeProfileDisplayCache : ProfileDisplayCache {
    var owner: String? = null
        private set
    var profile: UserProfile? = null
        private set
    var clearCount: Int = 0
        private set

    override suspend fun read(userId: String): UserProfile? {
        val stored = profile ?: return null
        if (owner != userId) return null
        return UserProfile(stored.displayName, stored.avatarJpeg?.copyOf())
    }

    override suspend fun peek(): UserProfile? {
        val stored = profile ?: return null
        return UserProfile(stored.displayName, stored.avatarJpeg?.copyOf())
    }

    override suspend fun write(
        userId: String,
        profile: UserProfile,
    ) {
        owner = userId
        this.profile = UserProfile(profile.displayName, profile.avatarJpeg?.copyOf())
    }

    override suspend fun clear() {
        clearCount++
        owner = null
        profile = null
    }
}
