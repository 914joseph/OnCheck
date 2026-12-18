package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyMember
import kotlinx.coroutines.flow.Flow

interface FamilyRepository {
    fun observeFamilies(userId: String): Flow<List<Family>>

    fun observeFamily(id: String): Flow<Family?>

    fun observeMembers(familyId: String): Flow<List<FamilyMember>>

    /** Cria a família e a participação do criador como dono, na mesma transação. */
    suspend fun createFamily(
        name: String,
        creatorUserId: String,
        photoPath: String? = null,
        now: Long = System.currentTimeMillis(),
    ): Family

    suspend fun updateFamily(
        family: Family,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun deleteFamily(
        id: String,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun saveMember(
        member: FamilyMember,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updateMember(
        member: FamilyMember,
        now: Long = System.currentTimeMillis(),
    )
}
