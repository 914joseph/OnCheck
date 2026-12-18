package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.FamilyDao
import com.oncheck.app.data.local.FamilyEntity
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.FamilyMemberEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.repository.FamilyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class FamilyRepositoryImpl
    @Inject
    constructor(
        private val database: AppDatabase,
        private val familyDao: FamilyDao,
        private val memberDao: FamilyMemberDao,
    ) : FamilyRepository {
        override fun observeFamilies(userId: String): Flow<List<Family>> =
            familyDao.observeByMember(userId).map { families -> families.map(FamilyEntity::toDomain) }

        override fun observeFamily(id: String): Flow<Family?> =
            familyDao.observeById(id).map { family -> family?.toDomain() }

        override fun observeMembers(familyId: String): Flow<List<FamilyMember>> =
            memberDao.observeByFamily(familyId).map { members -> members.map(FamilyMemberEntity::toDomain) }

        override suspend fun createFamily(
            name: String,
            creatorUserId: String,
            photoPath: String?,
            now: Long,
        ): Family {
            val family =
                Family(
                    name = FamilyRules.normalizeName(name),
                    photoPath = photoPath.blankToNull(),
                    creatorId = creatorUserId.trim(),
                )
            require(family.creatorId.isNotEmpty()) { "Informe o criador da família." }
            val owner =
                FamilyMember(
                    familyId = family.id,
                    userId = family.creatorId,
                    role = FamilyRole.OWNER,
                    status = MemberStatus.ACTIVE,
                )
            database.withTransaction {
                familyDao.insert(FamilyEntity.fromDomain(family, now))
                memberDao.insert(FamilyMemberEntity.fromDomain(owner, now))
            }
            return family
        }

        override suspend fun updateFamily(
            family: Family,
            now: Long,
        ) {
            val existing = requireFamily(family.id)
            familyDao.update(
                existing.copy(
                    name = FamilyRules.normalizeName(family.name),
                    photoPath = family.photoPath.blankToNull(),
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
        }

        override suspend fun deleteFamily(
            id: String,
            now: Long,
        ) {
            familyDao.markDeleted(id, now)
        }

        override suspend fun saveMember(
            member: FamilyMember,
            now: Long,
        ) {
            requireFamily(member.familyId)
            require(member.userId.isNotBlank()) { "Informe o usuário do membro." }
            require(memberDao.findByFamilyAndUser(member.familyId, member.userId) == null) {
                "Este usuário já faz parte da família."
            }
            memberDao.insert(FamilyMemberEntity.fromDomain(member, now))
        }

        override suspend fun updateMember(
            member: FamilyMember,
            now: Long,
        ) {
            val existing = memberDao.findById(member.id)
            require(existing != null && existing.deletedAt == null) { "Família não encontrada." }
            require(existing.familyId == member.familyId && existing.userId == member.userId) {
                "Família não encontrada."
            }
            memberDao.update(
                existing.copy(
                    role = member.role,
                    status = member.status,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
        }

        private suspend fun requireFamily(id: String): FamilyEntity {
            val family = familyDao.findById(id)
            require(family != null && family.deletedAt == null) { "Família não encontrada." }
            return family
        }
    }

internal fun String?.blankToNull(): String? = this?.trim()?.ifEmpty { null }
