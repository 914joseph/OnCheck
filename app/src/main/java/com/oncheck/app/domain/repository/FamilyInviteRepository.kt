package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.FamilyInvite
import com.oncheck.app.domain.model.InviteActionResult
import com.oncheck.app.domain.model.InviteLookup
import com.oncheck.app.domain.model.IssuedFamilyInvite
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

    /**
     * Gera um convite `PENDING` de quem já é dono ou admin. [nextCode] é chamado de novo se o
     * código já existir.
     */
    suspend fun issueInvite(
        familyId: String,
        createdBy: String,
        inviterName: String,
        now: Long = System.currentTimeMillis(),
        nextCode: () -> String,
    ): IssuedFamilyInvite

    /** Não muda um convite que ainda pode ser respondido. Vencido passa a `EXPIRED`. */
    suspend fun lookup(
        code: String,
        userId: String?,
        now: Long = System.currentTimeMillis(),
    ): InviteLookup

    suspend fun accept(
        code: String,
        userId: String,
        memberName: String,
        now: Long = System.currentTimeMillis(),
    ): InviteActionResult

    suspend fun decline(
        code: String,
        userId: String,
        now: Long = System.currentTimeMillis(),
    ): InviteActionResult
}
