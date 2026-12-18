package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.FamilyInvite
import kotlinx.coroutines.flow.Flow

interface FamilyInviteRepository {
    fun observeInvites(familyId: String): Flow<List<FamilyInvite>>

    suspend fun findByCode(code: String): FamilyInvite?

    suspend fun saveInvite(
        invite: FamilyInvite,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updateInvite(
        invite: FamilyInvite,
        now: Long = System.currentTimeMillis(),
    )
}
