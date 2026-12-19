package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.FamilyDao
import com.oncheck.app.data.local.FamilyEntity
import com.oncheck.app.data.local.FamilyInviteDao
import com.oncheck.app.data.local.FamilyInviteEntity
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.FamilyMemberEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyInvite
import com.oncheck.app.domain.model.FamilyInviteLinks
import com.oncheck.app.domain.model.FamilyInviteRules
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.InviteActionResult
import com.oncheck.app.domain.model.InviteClosedReason
import com.oncheck.app.domain.model.InviteLookup
import com.oncheck.app.domain.model.InvitePreview
import com.oncheck.app.domain.model.InviteStatus
import com.oncheck.app.domain.model.IssuedFamilyInvite
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteFamilyInviteResolution
import com.oncheck.app.domain.repository.FamilyInviteRepository
import com.oncheck.app.domain.repository.NotificationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class FamilyInviteRepositoryImpl
    @Inject
    constructor(
        private val database: AppDatabase,
        private val familyDao: FamilyDao,
        private val memberDao: FamilyMemberDao,
        private val inviteDao: FamilyInviteDao,
        private val remote: RemoteDataSource,
        private val notifications: NotificationRepository,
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
                    inviterName = stored.inviterName,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
        }

        override suspend fun issueInvite(
            familyId: String,
            createdBy: String,
            inviterName: String,
            now: Long,
            nextCode: () -> String,
        ): IssuedFamilyInvite {
            require(createdBy.isNotBlank()) { "Informe o criador da família." }
            requireFamily(familyId)
            val actor = memberDao.findByFamilyAndUser(familyId, createdBy.trim())
            require(
                actor != null &&
                    actor.deletedAt == null &&
                    actor.status == MemberStatus.ACTIVE &&
                    FamilyRules.canManageInvites(actor.role),
            ) {
                "Só o dono ou um admin pode convidar."
            }
            val name = FamilyInviteRules.normalizeInviterName(inviterName)
            repeat(FamilyInviteRules.CODE_ATTEMPTS) {
                val code = FamilyRules.normalizeInviteCode(nextCode())
                if (inviteDao.findByCode(code) != null) return@repeat
                val invite =
                    FamilyInvite(
                        familyId = familyId,
                        code = code,
                        expiresAt = FamilyInviteRules.expiresAt(now),
                        createdBy = createdBy.trim(),
                        inviterName = name,
                    )
                inviteDao.insert(FamilyInviteEntity.fromDomain(invite, now))
                return IssuedFamilyInvite(invite, FamilyInviteLinks.url(code))
            }
            throw IllegalArgumentException("Não foi possível gerar o convite.")
        }

        override suspend fun lookup(
            code: String,
            userId: String?,
            now: Long,
        ): InviteLookup {
            val normalized =
                try {
                    FamilyRules.normalizeInviteCode(code)
                } catch (exception: IllegalArgumentException) {
                    return InviteLookup.Unavailable(exception.message ?: INVALID_CODE)
                }
            val local = inviteDao.findActiveByCode(normalized)
            if (local != null) return lookupLocal(local, now)
            return lookupRemote(normalized, userId)
        }

        override suspend fun accept(
            code: String,
            userId: String,
            memberName: String,
            now: Long,
        ): InviteActionResult {
            val normalized =
                try {
                    FamilyRules.normalizeInviteCode(code)
                } catch (exception: IllegalArgumentException) {
                    return InviteActionResult.Unavailable(exception.message ?: INVALID_CODE)
                }
            require(userId.isNotBlank()) { "Informe o usuário do membro." }
            val local = inviteDao.findActiveByCode(normalized)
            return if (local != null) {
                acceptLocal(local, userId.trim(), FamilyInviteRules.normalizeInviterName(memberName), now)
            } else {
                respondRemote(
                    normalized,
                    userId.trim(),
                    FamilyInviteRules.normalizeInviterName(memberName),
                    FamilyInviteRemote.ACCEPT,
                    now,
                )
            }
        }

        override suspend fun decline(
            code: String,
            userId: String,
            now: Long,
        ): InviteActionResult {
            val normalized =
                try {
                    FamilyRules.normalizeInviteCode(code)
                } catch (exception: IllegalArgumentException) {
                    return InviteActionResult.Unavailable(exception.message ?: INVALID_CODE)
                }
            val local = inviteDao.findActiveByCode(normalized)
            return if (local != null) {
                declineLocal(local, now)
            } else {
                respondRemote(normalized, userId.trim(), memberName = "", FamilyInviteRemote.DECLINE, now)
            }
        }

        private suspend fun lookupLocal(
            invite: FamilyInviteEntity,
            now: Long,
        ): InviteLookup {
            val family = familyDao.findById(invite.familyId)
            if (family == null || family.deletedAt != null) return InviteLookup.Closed(InviteClosedReason.FAMILY_GONE)
            val closed = FamilyInviteRules.closedReason(invite.status, invite.expiresAt, now)
            if (closed == InviteClosedReason.EXPIRED && invite.status == InviteStatus.PENDING) {
                inviteDao.update(
                    invite.copy(status = InviteStatus.EXPIRED, updatedAt = now, syncStatus = SyncStatus.PENDING),
                )
            }
            if (closed != null) return InviteLookup.Closed(closed)
            return InviteLookup.Open(
                InvitePreview(
                    code = invite.code,
                    familyId = family.id,
                    familyName = family.name,
                    inviterName = invite.inviterName,
                ),
            )
        }

        private suspend fun acceptLocal(
            invite: FamilyInviteEntity,
            userId: String,
            memberName: String,
            now: Long,
        ): InviteActionResult =
            database.withTransaction {
                val current =
                    inviteDao.findById(invite.id)
                        ?: return@withTransaction InviteActionResult.Closed(InviteClosedReason.NOT_FOUND)
                val family = familyDao.findById(current.familyId)
                if (family == null || family.deletedAt != null) {
                    return@withTransaction InviteActionResult.Closed(InviteClosedReason.FAMILY_GONE)
                }
                val closed = FamilyInviteRules.closedReason(current.status, current.expiresAt, now)
                if (closed != null) {
                    if (closed == InviteClosedReason.EXPIRED && current.status == InviteStatus.PENDING) {
                        inviteDao.update(
                            current.copy(
                                status = InviteStatus.EXPIRED,
                                updatedAt = now,
                                syncStatus = SyncStatus.PENDING,
                            ),
                        )
                    }
                    return@withTransaction InviteActionResult.Closed(closed)
                }
                val existing = memberDao.findByFamilyAndUser(family.id, userId)
                if (existing != null && existing.deletedAt == null && existing.status == MemberStatus.ACTIVE) {
                    return@withTransaction InviteActionResult.Closed(InviteClosedReason.ALREADY_MEMBER)
                }
                if (existing == null) {
                    memberDao.insert(
                        FamilyMemberEntity.fromDomain(
                            FamilyMember(
                                familyId = family.id,
                                userId = userId,
                                role = FamilyRole.MEMBER,
                                status = MemberStatus.ACTIVE,
                            ),
                            now,
                        ),
                    )
                } else {
                    memberDao.update(
                        existing.copy(
                            role = FamilyRole.MEMBER,
                            status = MemberStatus.ACTIVE,
                            deletedAt = null,
                            updatedAt = now,
                            syncStatus = SyncStatus.PENDING,
                        ),
                    )
                }
                inviteDao.update(
                    current.copy(
                        status = InviteStatus.ACCEPTED,
                        acceptedBy = userId,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING,
                    ),
                )
                if (family.creatorId != userId) {
                    notifications.notifyMemberJoined(
                        audienceUserId = family.creatorId,
                        familyId = family.id,
                        familyName = family.name,
                        memberName = memberName,
                        inviteId = current.id,
                    )
                }
                InviteActionResult.Joined(family.id)
            }

        private suspend fun declineLocal(
            invite: FamilyInviteEntity,
            now: Long,
        ): InviteActionResult {
            val family = familyDao.findById(invite.familyId)
            if (family == null ||
                family.deletedAt != null
            ) {
                return InviteActionResult.Closed(InviteClosedReason.FAMILY_GONE)
            }
            val closed = FamilyInviteRules.closedReason(invite.status, invite.expiresAt, now)
            if (closed != null) {
                if (closed == InviteClosedReason.EXPIRED && invite.status == InviteStatus.PENDING) {
                    inviteDao.update(
                        invite.copy(status = InviteStatus.EXPIRED, updatedAt = now, syncStatus = SyncStatus.PENDING),
                    )
                }
                return InviteActionResult.Closed(closed)
            }
            inviteDao.update(
                invite.copy(status = InviteStatus.DECLINED, updatedAt = now, syncStatus = SyncStatus.PENDING),
            )
            return InviteActionResult.Declined
        }

        private suspend fun lookupRemote(
            code: String,
            userId: String?,
        ): InviteLookup =
            try {
                val resolution = remote.resolveFamilyInvite(code, FamilyInviteRemote.PREVIEW)
                if (resolution.outcome == FamilyInviteRemote.USED &&
                    resolution.acceptedBy == userId &&
                    userId != null
                ) {
                    mirror(resolution, code, userId, InviteStatus.ACCEPTED)
                }
                resolution.toLookup(code)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: RemoteException) {
                if (exception.error == RemoteError.NOT_FOUND) {
                    InviteLookup.Closed(InviteClosedReason.NOT_FOUND)
                } else {
                    InviteLookup.Unavailable(exception.message ?: REMOTE_ERROR)
                }
            }

        private suspend fun respondRemote(
            code: String,
            userId: String,
            memberName: String,
            action: String,
            now: Long,
        ): InviteActionResult =
            try {
                val resolution = remote.resolveFamilyInvite(code, action)
                when (resolution.outcome) {
                    FamilyInviteRemote.ACCEPTED -> {
                        mirror(resolution, code, userId, InviteStatus.ACCEPTED, now)
                        val creatorId = resolution.creatorId
                        val familyId = resolution.familyId
                        val familyName = resolution.familyName
                        if (
                            creatorId != null &&
                            familyId != null &&
                            !familyName.isNullOrBlank() &&
                            creatorId != userId
                        ) {
                            notifications.notifyMemberJoined(
                                audienceUserId = creatorId,
                                familyId = familyId,
                                familyName = familyName,
                                memberName = memberName,
                                inviteId = resolution.inviteId ?: code,
                            )
                        }
                        familyId?.let(InviteActionResult::Joined) ?: InviteActionResult.Unavailable(REMOTE_ERROR)
                    }
                    FamilyInviteRemote.DECLINED -> {
                        if (action == FamilyInviteRemote.DECLINE) {
                            InviteActionResult.Declined
                        } else {
                            InviteActionResult.Closed(InviteClosedReason.DECLINED)
                        }
                    }
                    else -> resolution.toAction()
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: RemoteException) {
                if (exception.error == RemoteError.NOT_FOUND) {
                    InviteActionResult.Closed(InviteClosedReason.NOT_FOUND)
                } else {
                    InviteActionResult.Unavailable(exception.message ?: REMOTE_ERROR)
                }
            }

        private suspend fun mirror(
            resolution: RemoteFamilyInviteResolution,
            code: String,
            userId: String,
            status: InviteStatus,
            now: Long = System.currentTimeMillis(),
        ) {
            val familyId = resolution.familyId ?: return
            val creatorId = resolution.creatorId ?: return
            val familyName = resolution.familyName?.takeIf { it.isNotBlank() } ?: return
            database.withTransaction {
                val existingFamily = familyDao.findById(familyId)
                if (existingFamily == null) {
                    familyDao.insert(
                        FamilyEntity
                            .fromDomain(
                                Family(id = familyId, name = familyName, creatorId = creatorId),
                                now,
                            ).copy(syncStatus = SyncStatus.SYNCED),
                    )
                }
                val member = memberDao.findByFamilyAndUser(familyId, userId)
                if (member == null) {
                    memberDao.insert(
                        FamilyMemberEntity
                            .fromDomain(
                                FamilyMember(
                                    familyId = familyId,
                                    userId = userId,
                                    role = FamilyRole.MEMBER,
                                    status = MemberStatus.ACTIVE,
                                ),
                                now,
                            ).copy(syncStatus = SyncStatus.SYNCED),
                    )
                } else if (member.deletedAt != null || member.status != MemberStatus.ACTIVE) {
                    memberDao.update(
                        member.copy(
                            role = FamilyRole.MEMBER,
                            status = MemberStatus.ACTIVE,
                            deletedAt = null,
                            updatedAt = now,
                            syncStatus = SyncStatus.SYNCED,
                        ),
                    )
                }
                val inviteId = resolution.inviteId
                if (inviteId != null && inviteDao.findById(inviteId) == null) {
                    inviteDao.insert(
                        FamilyInviteEntity(
                            id = inviteId,
                            familyId = familyId,
                            code = FamilyRules.normalizeInviteCode(code),
                            expiresAt = now,
                            createdBy = creatorId,
                            status = status,
                            acceptedBy = userId,
                            createdAt = now,
                            updatedAt = now,
                            syncStatus = SyncStatus.SYNCED,
                            inviterName = FamilyInviteRules.normalizeInviterName(resolution.inviterName.orEmpty()),
                        ),
                    )
                }
            }
        }

        private suspend fun requireFamily(id: String) {
            val family = familyDao.findById(id)
            require(family != null && family.deletedAt == null) { "Família não encontrada." }
        }

        private fun RemoteFamilyInviteResolution.toLookup(code: String): InviteLookup =
            when (outcome) {
                FamilyInviteRemote.OPEN ->
                    InviteLookup.Open(
                        InvitePreview(
                            code = code,
                            familyId = familyId.orEmpty(),
                            familyName = familyName.orEmpty(),
                            inviterName = inviterName.orEmpty(),
                        ),
                    )
                else -> InviteLookup.Closed(toReason())
            }

        private fun RemoteFamilyInviteResolution.toAction(): InviteActionResult =
            when (outcome) {
                FamilyInviteRemote.ACCEPTED ->
                    familyId?.let(InviteActionResult::Joined) ?: InviteActionResult.Unavailable(REMOTE_ERROR)
                FamilyInviteRemote.DECLINED -> InviteActionResult.Declined
                else -> InviteActionResult.Closed(toReason())
            }

        private fun RemoteFamilyInviteResolution.toReason(): InviteClosedReason =
            when (outcome) {
                FamilyInviteRemote.EXPIRED -> InviteClosedReason.EXPIRED
                FamilyInviteRemote.USED -> InviteClosedReason.USED
                FamilyInviteRemote.DECLINED -> InviteClosedReason.DECLINED
                FamilyInviteRemote.REVOKED -> InviteClosedReason.REVOKED
                FamilyInviteRemote.FAMILY_GONE -> InviteClosedReason.FAMILY_GONE
                FamilyInviteRemote.ALREADY_MEMBER -> InviteClosedReason.ALREADY_MEMBER
                else -> InviteClosedReason.NOT_FOUND
            }

        private companion object {
            const val INVALID_CODE = "Informe o código do convite."
            const val REMOTE_ERROR = "Não foi possível abrir o convite."
        }
    }

private object FamilyInviteRemote {
    const val PREVIEW = "preview"
    const val ACCEPT = "accept"
    const val DECLINE = "decline"
    const val OPEN = "OPEN"
    const val ACCEPTED = "ACCEPTED"
    const val DECLINED = "DECLINED"
    const val EXPIRED = "EXPIRED"
    const val USED = "USED"
    const val REVOKED = "REVOKED"
    const val FAMILY_GONE = "FAMILY_GONE"
    const val ALREADY_MEMBER = "ALREADY_MEMBER"
}

private fun FamilyInvite.validated(): FamilyInvite {
    require(createdBy.isNotBlank()) { "Informe o criador da família." }
    require(expiresAt > 0L) { "Informe a validade do convite." }
    return copy(
        code = FamilyRules.normalizeInviteCode(code),
        acceptedBy = acceptedBy.blankToNull(),
        inviterName = FamilyInviteRules.normalizeInviterName(inviterName),
    )
}
