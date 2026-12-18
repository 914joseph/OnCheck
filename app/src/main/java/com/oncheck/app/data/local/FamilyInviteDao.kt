package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FamilyInviteDao {
    @Query(
        """
        SELECT * FROM family_invites
        WHERE familyId = :familyId AND deletedAt IS NULL
        ORDER BY expiresAt DESC, id
        """,
    )
    fun observeByFamily(familyId: String): Flow<List<FamilyInviteEntity>>

    @Query("SELECT * FROM family_invites WHERE code = :code AND deletedAt IS NULL LIMIT 1")
    suspend fun findActiveByCode(code: String): FamilyInviteEntity?

    @Query("SELECT * FROM family_invites WHERE code = :code LIMIT 1")
    suspend fun findByCode(code: String): FamilyInviteEntity?

    @Query("SELECT * FROM family_invites WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): FamilyInviteEntity?

    @Insert
    suspend fun insert(invite: FamilyInviteEntity)

    @Update
    suspend fun update(invite: FamilyInviteEntity)
}
