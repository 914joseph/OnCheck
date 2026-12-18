package com.oncheck.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FamilyDao {
    @Query(
        """
        SELECT families.* FROM families
        INNER JOIN family_members ON family_members.familyId = families.id
        WHERE family_members.userId = :userId
          AND family_members.status = 'ACTIVE'
          AND family_members.deletedAt IS NULL
          AND families.deletedAt IS NULL
        ORDER BY families.name COLLATE NOCASE, families.id
        """,
    )
    fun observeByMember(userId: String): Flow<List<FamilyEntity>>

    @Query("SELECT * FROM families WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<FamilyEntity?>

    @Query("SELECT * FROM families WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): FamilyEntity?

    @Insert
    suspend fun insert(family: FamilyEntity)

    @Update
    suspend fun update(family: FamilyEntity)

    @Query(
        "UPDATE families SET deletedAt = :at, updatedAt = :at, syncStatus = 'PENDING' " +
            "WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun markDeleted(
        id: String,
        at: Long,
    )
}
