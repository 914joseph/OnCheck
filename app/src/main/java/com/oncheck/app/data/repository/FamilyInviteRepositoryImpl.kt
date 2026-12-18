package com.oncheck.app.data.repository

import com.oncheck.app.data.local.FamilyDao
import com.oncheck.app.data.local.FamilyInviteDao
import com.oncheck.app.data.local.FamilyInviteEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.FamilyInvite
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.repository.FamilyInviteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class FamilyInviteRepositoryImpl
    @Inject
    constructor(
        private val familyDao: FamilyDao,
        private val inviteDao: FamilyInviteDao,
    ) : FamilyInviteRepository {
        override fun observeInvites(familyId: String): Flow<List<FamilyInvite>> =
            inviteDao.observeByFamily(familyId).map { invites -> invites.map(FamilyInviteEntity::toDomain) }

        override suspend fun findByCode(code: String): FamilyInvite? =
            inviteDao.findActiveByCode(FamilyRules.normalizeInviteCode(code))?.toDomain()

        override suspend fun saveInvite(
            invite: FamilyInvite,
            now: Long,
        ) {
            val stored = invite.validated()
            requireFamily(stored.familyId)
            val existing = inviteDao.findByCode(stored.code)
            require(existing == null || existing.id == stored.id) { "Já existe um convite com esse código." }
            inviteDao.insert(FamilyInviteEntity.fromDomain(stored, now))
        }

        override suspend fun updateInvite(
            invite: FamilyInvite,
            now: Long,
        ) {
            val stored = invite.validated()
            val existing = inviteDao.findById(stored.id)
            require(existing != null && existing.deletedAt == null) { "Família não encontrada." }
            require(existing.familyId == stored.familyId) { "Família não encontrada." }
            val duplicate = inviteDao.findByCode(stored.code)
            require(duplicate == null || duplicate.id == stored.id) { "Já existe um convite com esse código." }
            inviteDao.update(
                existing.copy(
                    code = stored.code,
                    expiresAt = stored.expiresAt,
                    status = stored.status,
                    acceptedBy = stored.acceptedBy.blankToNull(),
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
        }

        private suspend fun requireFamily(id: String) {
            val family = familyDao.findById(id)
            require(family != null && family.deletedAt == null) { "Família não encontrada." }
        }
    }

private fun FamilyInvite.validated(): FamilyInvite {
    require(createdBy.isNotBlank()) { "Informe o criador da família." }
    require(expiresAt > 0L) { "Informe a validade do convite." }
    return copy(code = FamilyRules.normalizeInviteCode(code), acceptedBy = acceptedBy.blankToNull())
}
