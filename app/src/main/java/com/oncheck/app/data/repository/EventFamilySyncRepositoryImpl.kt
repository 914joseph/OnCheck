package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.EventContributionDao
import com.oncheck.app.data.local.EventEditionDao
import com.oncheck.app.data.local.EventLimitDao
import com.oncheck.app.data.local.EventLinkDao
import com.oncheck.app.data.local.EventSeriesDao
import com.oncheck.app.data.local.EventStageDao
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.FamilyDao
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.SharedExpenseDao
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.data.sync.toEntity
import com.oncheck.app.data.sync.toRemoteWrite
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.repository.EventExpensePhotoRepository
import com.oncheck.app.domain.repository.EventFamilySyncRepository
import javax.inject.Inject

/**
 * Publica o que mudou neste aparelho e puxa o que os outros membros gravaram. Só passa por aqui
 * o evento da família: o pessoal fica no Room, sem chamada remota.
 */
class EventFamilySyncRepositoryImpl
    @Inject
    constructor(
        private val database: AppDatabase,
        private val remote: RemoteDataSource,
        private val familyDao: FamilyDao,
        private val memberDao: FamilyMemberDao,
        private val seriesDao: EventSeriesDao,
        private val editionDao: EventEditionDao,
        private val stageDao: EventStageDao,
        private val limitDao: EventLimitDao,
        private val linkDao: EventLinkDao,
        private val contributionDao: EventContributionDao,
        private val expenseDao: ExpenseDao,
        private val sharedExpenseDao: SharedExpenseDao,
        private val photos: EventExpensePhotoRepository = EventExpensePhotoRepository.None,
    ) : EventFamilySyncRepository {
        override suspend fun syncFamily(
            familyId: String,
            actorUserId: String,
        ) {
            require(familyId.isNotBlank()) { FAMILY_NOT_FOUND }
            require(actorUserId.isNotBlank() && isActiveMember(familyId, actorUserId)) { MEMBER_ONLY }
            publishFamily(familyId, actorUserId)
            pushPending(familyId)
            pullRemote(familyId)
            // Depois do puxamento: a decisão sobre cada foto depende dos vínculos que acabaram de chegar.
            photos.sync(familyId, actorUserId)
        }

        override suspend fun publishMemberLeft(
            memberId: String,
            updatedAt: Long,
        ) {
            remote.updateFamilyMemberStatus(memberId, MemberStatus.LEFT.name, formatSyncTimestamp(updatedAt))
        }

        /** Mesmo mínimo do comprovante: sem a família e os membros publicados, o RLS recusa. */
        private suspend fun publishFamily(
            familyId: String,
            actorUserId: String,
        ) {
            val family = familyDao.findById(familyId) ?: return
            if (family.deletedAt != null) return
            val members = memberDao.findByFamily(familyId).filter { it.status == MemberStatus.ACTIVE }
            val actorRole = members.find { it.userId == actorUserId }?.role
            val canPublishMembers = actorRole == FamilyRole.OWNER || actorRole == FamilyRole.ADMIN
            if (family.creatorId == actorUserId) {
                remote.upsertFamilies(listOf(family.toRemoteWrite()))
                remote.upsertFamilyMembers(members.filter { it.userId == actorUserId }.map { it.toRemoteWrite() })
            }
            if (canPublishMembers) {
                remote.upsertFamilyMembers(members.filter { it.userId != actorUserId }.map { it.toRemoteWrite() })
                // Remoção feita sem rede: o dono ou o admin publica na próxima vez que sincronizar.
                memberDao
                    .findByFamily(familyId)
                    .filter {
                        it.deletedAt == null &&
                            it.status == MemberStatus.LEFT &&
                            it.syncStatus == SyncStatus.PENDING
                    }.forEach { member ->
                        publishMemberLeft(member.id, member.updatedAt)
                        memberDao.markSynced(member.id)
                    }
            }
        }

        private suspend fun pushPending(familyId: String) {
            val series = seriesDao.findAllByFamily(familyId).filter { it.scope == EventScope.FAMILIA }
            series.pushPending({ it.syncStatus }, { it.toRemoteWrite() }, { remote.upsertEventSeries(it) }) { row ->
                seriesDao.markSynced(row.id, row.updatedAt)
            }
            // As edições de todas as séries sobem antes das filhas: o vínculo e a foto
            // dependem da edição no remoto, e uma etapa recusada não pode deixar a
            // edição seguinte só no aparelho.
            val editions =
                series.flatMap { seriesRow -> editionDao.findAllBySeries(seriesRow.id) }
            editions.pushPending(
                { it.syncStatus },
                { it.toRemoteWrite() },
                { remote.upsertEventEditions(it) },
            ) { edition ->
                editionDao.markSynced(edition.id, edition.updatedAt)
            }
            editions.forEach { edition ->
                val editionId = edition.id
                stageDao.findAllByEdition(editionId).pushPending(
                    { it.syncStatus },
                    { it.toRemoteWrite() },
                    { remote.upsertEventStages(it) },
                ) { stage -> stageDao.markSynced(stage.id, stage.updatedAt) }
                limitDao.findAllByEdition(editionId).pushPending(
                    { it.syncStatus },
                    { it.toRemoteWrite() },
                    { remote.upsertEventLimits(it) },
                ) { limit -> limitDao.markSynced(limit.id, limit.updatedAt) }
                // Entra também o vínculo desfeito: a linha com `deletedAt` avisa o remoto.
                linkDao.findAllByEdition(editionId).pushPending(
                    { it.syncStatus },
                    { it.toRemoteWrite() },
                    { remote.upsertEventLinks(it) },
                ) { link -> linkDao.markSynced(link.expenseId, link.updatedAt) }
                contributionDao.findAllByEdition(editionId).pushPending(
                    { it.syncStatus },
                    { it.toRemoteWrite() },
                    { remote.upsertEventContributions(it) },
                ) { contribution -> contributionDao.markSynced(contribution.id, contribution.updatedAt) }
            }
        }

        private suspend fun pullRemote(familyId: String) {
            val series = remote.fetchEventSeries(familyId)
            val editions = remote.fetchEventEditions(series.map { it.id })
            val editionIds = editions.map { it.id }
            val stages = remote.fetchEventStages(editionIds)
            val limits = remote.fetchEventLimits(editionIds)
            val links = remote.fetchEventLinks(editionIds)
            val contributions = remote.fetchEventContributions(editionIds)
            database.withTransaction {
                series.forEach { row ->
                    if (seriesDao.findById(row.id)?.syncStatus != SyncStatus.PENDING) seriesDao.upsert(row.toEntity())
                }
                editions.forEach { row ->
                    if (editionDao.findById(row.id)?.syncStatus != SyncStatus.PENDING) {
                        editionDao.upsert(row.toEntity())
                    }
                }
                stages.forEach { row ->
                    if (stageDao.findById(row.id)?.syncStatus == SyncStatus.PENDING) return@forEach
                    val entity = row.toEntity()
                    // A despesa compartilhada pode ainda não ter chegado a este aparelho.
                    val sharedId = entity.sharedExpenseId
                    if (sharedId == null || sharedExpenseDao.findById(sharedId) != null) {
                        stageDao.upsert(entity)
                    } else {
                        stageDao.upsert(entity.copy(sharedExpenseId = null))
                    }
                }
                limits.forEach { row ->
                    val entity = row.toEntity()
                    if (limitDao.findById(entity.id)?.syncStatus == SyncStatus.PENDING) return@forEach
                    // Dois membros criando o mesmo limite ao mesmo tempo: fica o que já estava aqui.
                    val clash =
                        limitDao.findByEditionKindAndCategoryIncludingDeleted(
                            entity.editionId,
                            entity.kind,
                            entity.categoryId,
                        )
                    if (clash == null || clash.id == entity.id) limitDao.upsert(entity)
                }
                contributions.forEach { row ->
                    val entity = row.toEntity()
                    val local = contributionDao.findById(entity.id)
                    if (local?.syncStatus == SyncStatus.PENDING) return@forEach
                    // A foto do aporte é deste aparelho e nunca vai ao remoto.
                    contributionDao.upsert(entity.copy(photoPath = local?.photoPath ?: entity.photoPath))
                }
                links.forEach { row ->
                    // Nota de outro membro não existe neste aparelho. Ele vê a foto pelo remoto.
                    if (expenseDao.findById(row.expenseId) != null) linkDao.upsert(row.toEntity())
                }
            }
        }

        private suspend fun isActiveMember(
            familyId: String,
            userId: String,
        ): Boolean {
            val member = memberDao.findByFamilyAndUser(familyId, userId) ?: return false
            return member.deletedAt == null && member.status == MemberStatus.ACTIVE
        }

        /** Envia as linhas pendentes e só então as marca como sincronizadas. Falha deixa tudo pendente. */
        private suspend fun <T, W> List<T>.pushPending(
            status: (T) -> SyncStatus,
            write: (T) -> W,
            send: suspend (List<W>) -> Unit,
            markSynced: suspend (T) -> Unit,
        ) {
            val pending = filter { status(it) == SyncStatus.PENDING }
            if (pending.isEmpty()) return
            send(pending.map(write))
            pending.forEach { markSynced(it) }
        }

        private companion object {
            const val FAMILY_NOT_FOUND = "Família não encontrada."
            const val MEMBER_ONLY = "Só um membro da família pode criar este evento."
        }
    }
