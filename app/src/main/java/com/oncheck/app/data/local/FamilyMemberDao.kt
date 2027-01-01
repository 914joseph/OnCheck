package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FamilyMemberDao {
    @Query(
        """
        SELECT * FROM family_members
        WHERE familyId = :familyId AND deletedAt IS NULL
        ORDER BY role, userId
        """,
    )
    fun observeByFamily(familyId: String): Flow<List<FamilyMemberEntity>>

    @Query(
        """
        SELECT * FROM family_members
        WHERE familyId = :familyId AND deletedAt IS NULL
        ORDER BY role, userId
        """,
    )
    suspend fun findByFamily(familyId: String): List<FamilyMemberEntity>

    @Query(
        """
        SELECT * FROM family_members
        WHERE userId = :userId AND deletedAt IS NULL AND status = 'ACTIVE'
        """,
    )
    suspend fun findActiveByUser(userId: String): List<FamilyMemberEntity>

    @Query(
        """
        SELECT DISTINCT familyId FROM family_members
        WHERE userId = :userId AND deletedAt IS NULL AND status = 'ACTIVE'
        """,
    )
    fun observeActiveFamilyIds(userId: String): Flow<List<String>>

    @Query("SELECT * FROM family_members WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): FamilyMemberEntity?

    @Query("SELECT * FROM family_members WHERE familyId = :familyId AND userId = :userId LIMIT 1")
    suspend fun findByFamilyAndUser(
        familyId: String,
        userId: String,
    ): FamilyMemberEntity?

    @Insert
    suspend fun insert(member: FamilyMemberEntity)

    @Update
    suspend fun update(member: FamilyMemberEntity)

    @Query("UPDATE family_members SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query(
        "UPDATE family_members SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )
}
