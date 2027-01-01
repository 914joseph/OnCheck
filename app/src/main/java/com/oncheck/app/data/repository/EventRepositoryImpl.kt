package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.EventContributionDao
import com.oncheck.app.data.local.EventContributionEntity
import com.oncheck.app.data.local.EventEditionDao
import com.oncheck.app.data.local.EventEditionEntity
import com.oncheck.app.data.local.EventLimitDao
import com.oncheck.app.data.local.EventLimitEntity
import com.oncheck.app.data.local.EventLinkDao
import com.oncheck.app.data.local.EventLinkEntity
import com.oncheck.app.data.local.EventSeriesDao
import com.oncheck.app.data.local.EventSeriesEntity
import com.oncheck.app.data.local.EventStageDao
import com.oncheck.app.data.local.EventStageEntity
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventEdition
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventLimit
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventLink
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventSeries
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.EventTotals
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.OpenEvent
import com.oncheck.app.domain.repository.EventExpensePhotoRepository
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.EventStageReminderScheduler
import com.oncheck.app.domain.repository.NoEventStageReminderScheduler
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.SystemNotifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class EventRepositoryImpl
    @Inject
    constructor(
        private val database: AppDatabase,
        private val seriesDao: EventSeriesDao,
        private val editionDao: EventEditionDao,
        private val stageDao: EventStageDao,
        private val limitDao: EventLimitDao,
        private val linkDao: EventLinkDao,
        private val contributionDao: EventContributionDao,
        private val expenseDao: ExpenseDao,
        private val memberDao: FamilyMemberDao,
        private val notifications: NotificationRepository,
        private val notifier: SystemNotifier,
        private val stageReminders: EventStageReminderScheduler = NoEventStageReminderScheduler,
        private val photos: EventExpensePhotoRepository = EventExpensePhotoRepository.None,
    ) : EventRepository {
        override fun observePersonalSeries(): Flow<List<EventSeries>> =
            seriesDao.observePersonal().map { rows -> rows.map(EventSeriesEntity::toDomain) }

        override fun observeFamilySeries(familyId: String): Flow<List<EventSeries>> =
            seriesDao.observeFamily(familyId).map { rows -> rows.map(EventSeriesEntity::toDomain) }

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observeOpenEvents(userId: String?): Flow<List<OpenEvent>> {
            val personal = observePersonalSeries().openEvents()
            if (userId == null) return personal
            val family =
                memberDao.observeActiveFamilyIds(userId).flatMapLatest { familyIds ->
                    if (familyIds.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        combine(familyIds.map { id -> observeFamilySeries(id).openEvents() }) { lists ->
                            lists.flatMap { it }
                        }
                    }
                }
            return combine(personal, family) { mine, theirs -> mine + theirs }
        }

        /** De cada série, a edição atual, se ela ainda aceita nota. */
        @OptIn(ExperimentalCoroutinesApi::class)
        private fun Flow<List<EventSeries>>.openEvents(): Flow<List<OpenEvent>> =
            flatMapLatest { list ->
                if (list.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    combine(
                        list.map { series ->
                            observeEditions(series.id).map { editions ->
                                val edition = editions.maxByOrNull { it.startsAt }
                                if (edition != null && EventRules.canAcceptExpense(edition.status)) {
                                    OpenEvent(
                                        seriesId = series.id,
                                        editionId = edition.id,
                                        name = series.name,
                                        scope = series.scope,
                                    )
                                } else {
                                    null
                                }
                            }
                        },
                    ) { items -> items.filterNotNull() }
                }
            }

        override fun observeSeries(id: String): Flow<EventSeries?> =
            seriesDao.observeById(id).map { series -> series?.toDomain() }

        override fun observeEditions(seriesId: String): Flow<List<EventEdition>> =
            editionDao.observeBySeries(seriesId).map { rows -> rows.map(EventEditionEntity::toDomain) }

        override fun observeEdition(id: String): Flow<EventEdition?> =
            editionDao.observeById(id).map { edition -> edition?.toDomain() }

        override fun observeStages(editionId: String): Flow<List<EventStage>> =
            stageDao.observeByEdition(editionId).map { rows -> rows.map(EventStageEntity::toDomain) }

        override fun observeLimits(editionId: String): Flow<List<EventLimit>> =
            limitDao.observeByEdition(editionId).map { rows -> rows.map(EventLimitEntity::toDomain) }

        override fun observeLinks(editionId: String): Flow<List<EventLink>> =
            linkDao.observeByEdition(editionId).map { rows -> rows.map(EventLinkEntity::toDomain) }

        override fun observeLinkByExpenseId(expenseId: String): Flow<EventLink?> =
            linkDao.observeByExpenseId(expenseId).map { link -> link?.toDomain() }

        override fun observeContributions(editionId: String): Flow<List<EventContribution>> =
            contributionDao.observeByEdition(editionId).map { rows ->
                rows.map(EventContributionEntity::toDomain)
            }

        override suspend fun getTotals(editionId: String): EventTotals {
            val edition = requireEdition(editionId)
            return totalsOf(edition)
        }

        override suspend fun getLinkedExpenses(editionId: String): List<Expense> {
            requireEdition(editionId)
            return linkedExpensesOf(editionId)
        }

        override suspend fun createPersonalSeries(
            name: String,
            recurrence: EventRecurrence,
            startsAt: Long,
            endsAt: Long,
            now: Long,
        ): EventSeries {
            EventRules.validateInterval(startsAt, endsAt)
            val series =
                EventSeries(
                    name = EventRules.normalizeName(name),
                    scope = EventScope.PESSOAL,
                    familyId = null,
                    recurrence = recurrence,
                )
            EventRules.validateScope(series.scope, series.familyId)
            val edition =
                EventEdition(
                    seriesId = series.id,
                    startsAt = startsAt,
                    endsAt = endsAt,
                    status = EventEditionStatus.PLANEJANDO,
                )
            database.withTransaction {
                seriesDao.insert(EventSeriesEntity.fromDomain(series, now))
                editionDao.insert(EventEditionEntity.fromDomain(edition, now))
            }
            return series
        }

        override suspend fun createFamilySeries(
            familyId: String,
            actorUserId: String,
            name: String,
            recurrence: EventRecurrence,
            startsAt: Long,
            endsAt: Long,
            now: Long,
        ): EventSeries {
            requireActiveMember(familyId, actorUserId)
            EventRules.validateInterval(startsAt, endsAt)
            val series =
                EventSeries(
                    name = EventRules.normalizeName(name),
                    scope = EventScope.FAMILIA,
                    familyId = familyId,
                    recurrence = recurrence,
                )
            EventRules.validateScope(series.scope, series.familyId)
            val edition =
                EventEdition(
                    seriesId = series.id,
                    startsAt = startsAt,
                    endsAt = endsAt,
                    status = EventEditionStatus.PLANEJANDO,
                )
            val pending = syncStatusOf(series.scope)
            database.withTransaction {
                seriesDao.insert(EventSeriesEntity.fromDomain(series, now, pending))
                editionDao.insert(EventEditionEntity.fromDomain(edition, now, pending))
            }
            return series
        }

        override suspend fun requireActiveMember(
            familyId: String,
            actorUserId: String,
        ) {
            require(activeMember(familyId, actorUserId) != null) { MEMBER_ONLY }
        }

        override suspend fun familyRole(
            familyId: String,
            userId: String,
        ): FamilyRole? = activeMember(familyId, userId)?.role

        override suspend fun updateSeries(
            series: EventSeries,
            now: Long,
        ) {
            val existing = requireSeries(series.id)
            EventRules.validateScope(series.scope, series.familyId)
            seriesDao.update(
                existing.copy(
                    name = EventRules.normalizeName(series.name),
                    scope = series.scope,
                    familyId = series.familyId,
                    recurrence = series.recurrence,
                    updatedAt = now,
                    syncStatus = syncStatusOf(series.scope),
                ),
            )
        }

        override suspend fun deleteSeries(
            id: String,
            now: Long,
        ) {
            val series = requireSeries(id)
            val status = syncStatusOf(series.scope)
            database.withTransaction {
                editionDao.findBySeries(id).forEach { edition ->
                    deleteEditionRows(edition.id, now, status)
                }
                seriesDao.markDeleted(id, now, status)
            }
            rescheduleStages()
        }

        override suspend fun createEdition(
            edition: EventEdition,
            now: Long,
        ): EventEdition {
            val series = requireSeries(edition.seriesId)
            EventRules.validateInterval(edition.startsAt, edition.endsAt)
            val stored = edition.copy(status = EventEditionStatus.PLANEJANDO)
            editionDao.insert(EventEditionEntity.fromDomain(stored, now, syncStatusOf(series.scope)))
            return stored
        }

        override suspend fun updateEdition(
            edition: EventEdition,
            now: Long,
        ) {
            val existing = requireEdition(edition.id)
            EventRules.requireMutablePlan(existing.status)
            EventRules.validateInterval(edition.startsAt, edition.endsAt)
            editionDao.update(
                existing.copy(
                    startsAt = edition.startsAt,
                    endsAt = edition.endsAt,
                    updatedAt = now,
                    syncStatus = syncStatusOf(existing),
                ),
            )
        }

        override suspend fun closeEdition(
            id: String,
            now: Long,
            actorUserId: String?,
        ): EventEdition {
            lateinit var closed: EventEdition
            database.withTransaction {
                val existing = requireEdition(id)
                requireCanClose(existing, actorUserId)
                val frozen = EventRules.freeze(existing.toDomain(), totalsOf(existing))
                editionDao.update(
                    existing.copy(
                        status = frozen.status,
                        frozenPlannedCents = frozen.frozenPlannedCents,
                        frozenRaisedCents = frozen.frozenRaisedCents,
                        frozenSpentCents = frozen.frozenSpentCents,
                        updatedAt = now,
                        syncStatus = syncStatusOf(existing),
                    ),
                )
                closed = frozen
            }
            rescheduleStages()
            return closed
        }

        override suspend fun cancelEdition(
            id: String,
            now: Long,
            actorUserId: String?,
        ): EventEdition {
            val existing = requireEdition(id)
            requireCanClose(existing, actorUserId)
            val cancelled = EventRules.cancel(existing.toDomain())
            editionDao.update(
                existing.copy(
                    status = cancelled.status,
                    updatedAt = now,
                    syncStatus = syncStatusOf(existing),
                ),
            )
            rescheduleStages()
            return cancelled
        }

        override suspend fun deleteEdition(
            id: String,
            now: Long,
        ) {
            val existing = requireEdition(id)
            database.withTransaction {
                deleteEditionRows(id, now, syncStatusOf(existing))
            }
            rescheduleStages()
        }

        override suspend fun openNextEdition(
            seriesId: String,
            now: Long,
        ): EventEdition {
            lateinit var created: EventEdition
            database.withTransaction {
                val series = requireSeries(seriesId)
                val editions = editionDao.findBySeries(seriesId)
                val current =
                    editions.maxByOrNull { it.startsAt }
                        ?: throw IllegalArgumentException("Edição não encontrada.")
                val stages = stageDao.findByEdition(current.id).map(EventStageEntity::toDomain)
                val plan = EventRules.nextEditionPlan(series.toDomain(), current.toDomain(), stages)
                val status = syncStatusOf(series.scope)
                editionDao.insert(EventEditionEntity.fromDomain(plan.edition, now, status))
                plan.stages.forEach { stage ->
                    stageDao.insert(EventStageEntity.fromDomain(stage, now, status))
                }
                created = plan.edition
            }
            rescheduleStages()
            return created
        }

        override suspend fun saveStage(
            stage: EventStage,
            now: Long,
        ) {
            val edition = requireEdition(stage.editionId)
            EventRules.requireMutablePlan(edition.status)
            EventRules.requireNonNegative(stage.plannedAmountCents)
            requireStagePointer(edition, stage.sharedExpenseId)
            val stored = stage.copy(name = EventRules.normalizeStageName(stage.name))
            stageDao.insert(EventStageEntity.fromDomain(stored, now, syncStatusOf(edition)))
            rescheduleStages()
        }

        override suspend fun updateStage(
            stage: EventStage,
            now: Long,
        ) {
            val existing = requireStage(stage.id)
            val edition = requireEdition(existing.editionId)
            EventRules.requireMutablePlan(edition.status)
            EventRules.requireNonNegative(stage.plannedAmountCents)
            requireStagePointer(edition, stage.sharedExpenseId)
            stageDao.update(
                existing.copy(
                    name = EventRules.normalizeStageName(stage.name),
                    plannedAmountCents = stage.plannedAmountCents,
                    dueAt = stage.dueAt,
                    status = stage.status,
                    sharedExpenseId = stage.sharedExpenseId,
                    updatedAt = now,
                    syncStatus = syncStatusOf(edition),
                ),
            )
            rescheduleStages()
        }

        override suspend fun attachSharedExpense(
            stageId: String,
            sharedExpenseId: String,
            now: Long,
        ): EventStage {
            val existing = requireStage(stageId)
            val edition = requireEdition(existing.editionId)
            EventRules.requireMutablePlan(edition.status)
            requireStagePointer(edition, sharedExpenseId)
            val stored =
                existing.copy(
                    sharedExpenseId = sharedExpenseId,
                    updatedAt = now,
                    syncStatus = syncStatusOf(edition),
                )
            stageDao.update(stored)
            rescheduleStages()
            return stored.toDomain()
        }

        override suspend fun deleteStage(
            id: String,
            now: Long,
        ) {
            val existing = requireStage(id)
            val edition = requireEdition(existing.editionId)
            EventRules.requireMutablePlan(edition.status)
            val status = syncStatusOf(edition)
            database.withTransaction {
                linkDao.clearStageId(id, now, status)
                stageDao.markDeleted(id, now, status)
            }
            rescheduleStages()
        }

        override suspend fun saveLimit(
            editionId: String,
            kind: EventLimitKind,
            amountCents: Long,
            categoryId: String?,
            now: Long,
        ): EventLimit {
            val edition = requireEdition(editionId)
            EventRules.requireMutablePlan(edition.status)
            EventRules.requireNonNegative(amountCents)
            val status = syncStatusOf(edition)
            val category = categoryId.blankToNull()
            require(limitDao.findByEditionKindAndCategory(editionId, kind, category) == null) {
                "Já existe um limite deste tipo neste evento."
            }
            val deleted = limitDao.findByEditionKindAndCategoryIncludingDeleted(editionId, kind, category)
            if (deleted != null && deleted.deletedAt != null) {
                val restored =
                    deleted.copy(
                        amountCents = amountCents,
                        deletedAt = null,
                        updatedAt = now,
                        syncStatus = status,
                    )
                limitDao.update(restored)
                notifyCeilingIfNeeded(editionId)
                return restored.toDomain()
            }
            val limit =
                EventLimit(
                    editionId = editionId,
                    kind = kind,
                    amountCents = amountCents,
                    categoryId = category,
                )
            limitDao.insert(EventLimitEntity.fromDomain(limit, now, status))
            notifyCeilingIfNeeded(editionId)
            return limit
        }

        override suspend fun updateLimit(
            limit: EventLimit,
            now: Long,
        ) {
            val existing = requireLimit(limit.id)
            val edition = requireEdition(existing.editionId)
            EventRules.requireMutablePlan(edition.status)
            EventRules.requireNonNegative(limit.amountCents)
            val category = limit.categoryId.blankToNull()
            val duplicate = limitDao.findByEditionKindAndCategory(existing.editionId, limit.kind, category)
            require(duplicate == null || duplicate.id == existing.id) {
                "Já existe um limite deste tipo neste evento."
            }
            limitDao.update(
                existing.copy(
                    kind = limit.kind,
                    amountCents = limit.amountCents,
                    categoryId = category,
                    updatedAt = now,
                    syncStatus = syncStatusOf(edition),
                ),
            )
            notifyCeilingIfNeeded(existing.editionId)
        }

        override suspend fun deleteLimit(
            id: String,
            now: Long,
        ) {
            val existing = requireLimit(id)
            val edition = requireEdition(existing.editionId)
            EventRules.requireMutablePlan(edition.status)
            limitDao.markDeleted(id, now, syncStatusOf(edition))
        }

        override suspend fun linkExpense(
            expenseId: String,
            editionId: String,
            stageId: String?,
            amountCents: Long?,
            now: Long,
            actorUserId: String?,
        ): EventLink {
            lateinit var stored: EventLink
            var included: IncludedExpense? = null
            database.withTransaction {
                val edition = requireEdition(editionId)
                EventRules.requireAcceptsExpense(edition.status)
                val expense = expenseDao.findById(expenseId)
                require(expense != null && expense.deletedAt == null) { "Despesa não encontrada." }
                EventRules.requireWholeExpense(expense.amountCents, amountCents ?: expense.amountCents)
                val row = linkDao.findByExpenseId(expenseId)
                val existing = row?.takeIf { it.deletedAt == null }
                EventRules.requireSingleEdition(existing?.editionId, editionId)
                val stage = stageId.blankToNull()
                if (stage != null) {
                    val stageRow = requireStage(stage)
                    require(stageRow.editionId == editionId) { "A etapa não pertence a esta edição." }
                }
                stored = EventLink(expenseId = expenseId, editionId = editionId, stageId = stage)
                val status = syncStatusOf(edition)
                if (row == null) {
                    linkDao.insert(EventLinkEntity.fromDomain(stored, now, status))
                } else {
                    linkDao.update(
                        row.copy(
                            editionId = editionId,
                            stageId = stage,
                            deletedAt = null,
                            updatedAt = now,
                            syncStatus = status,
                        ),
                    )
                }
                if (!EventRules.canSaveDespiteCeiling()) {
                    require(ceilingOverage(editionId) == 0L) { "O teto do evento foi ultrapassado." }
                }
                // A foto do recibo só sai do aparelho em evento da família, e a linha remota é
                // do usuário que incluiu. Evento pessoal não publica nada.
                val series = requireSeries(edition.seriesId)
                if (series.scope == EventScope.FAMILIA) {
                    require(!actorUserId.isNullOrBlank()) { SIGN_IN_TO_INCLUDE }
                    included =
                        IncludedExpense(
                            link = stored,
                            expense = expense.toDomain(ExpenseCategory.fromValue(expense.categoryId)),
                            familyId = series.familyId.orEmpty(),
                        )
                }
            }
            notifyCeilingIfNeeded(editionId)
            included?.let { photos.publish(it.link, it.expense, it.familyId, actorUserId.orEmpty()) }
            return stored
        }

        override suspend fun unlinkExpense(expenseId: String) {
            val row = linkDao.findByExpenseId(expenseId) ?: return
            val series = seriesDao.findById(editionDao.findById(row.editionId)?.seriesId ?: return) ?: return
            if (series.scope != EventScope.FAMILIA) {
                linkDao.deleteByExpenseId(expenseId)
                return
            }
            linkDao.markDeletedByExpenseId(expenseId, System.currentTimeMillis(), SyncStatus.PENDING)
            // Deixou de estar incluída: a foto sai da nuvem. A despesa e o arquivo local ficam.
            series.familyId?.let { photos.retract(expenseId, it) }
        }

        override suspend fun unlinkMember(
            familyId: String,
            userId: String,
        ) {
            val links = linkDao.findActiveByFamilyAndOwner(familyId, userId)
            if (links.isEmpty()) return
            val now = System.currentTimeMillis()
            database.withTransaction {
                links.forEach { link -> linkDao.markDeletedByExpenseId(link.expenseId, now, SyncStatus.PENDING) }
            }
            links.forEach { photos.retract(it.expenseId, familyId) }
        }

        override suspend fun saveContribution(
            contribution: EventContribution,
            now: Long,
        ) {
            val edition = requireEdition(contribution.editionId)
            EventRules.requireMutablePlan(edition.status)
            EventRules.requireNonNegative(contribution.amountCents)
            val stored = contribution.copy(photoPath = contribution.photoPath.blankToNull())
            contributionDao.insert(EventContributionEntity.fromDomain(stored, now, syncStatusOf(edition)))
        }

        override suspend fun updateContribution(
            contribution: EventContribution,
            now: Long,
        ) {
            val existing = requireContribution(contribution.id)
            val edition = requireEdition(existing.editionId)
            EventRules.requireMutablePlan(edition.status)
            EventRules.requireNonNegative(contribution.amountCents)
            contributionDao.update(
                existing.copy(
                    amountCents = contribution.amountCents,
                    photoPath = contribution.photoPath.blankToNull(),
                    updatedAt = now,
                    syncStatus = syncStatusOf(edition),
                ),
            )
        }

        override suspend fun deleteContribution(
            id: String,
            now: Long,
        ) {
            val existing = requireContribution(id)
            val edition = requireEdition(existing.editionId)
            EventRules.requireMutablePlan(edition.status)
            contributionDao.markDeleted(id, now, syncStatusOf(edition))
        }

        override suspend fun unlinkFamily(familyId: String) {
            database.withTransaction {
                linkDao.deleteByFamily(familyId)
            }
        }

        private suspend fun deleteEditionRows(
            editionId: String,
            now: Long,
            status: SyncStatus,
        ) {
            if (status == SyncStatus.PENDING) {
                linkDao.markDeletedByEditionId(editionId, now, status)
            } else {
                linkDao.deleteByEditionId(editionId)
            }
            stageDao.markDeletedByEdition(editionId, now, status)
            limitDao.markDeletedByEdition(editionId, now, status)
            contributionDao.markDeletedByEdition(editionId, now, status)
            editionDao.markDeleted(editionId, now, status)
        }

        private suspend fun totalsOf(edition: EventEditionEntity): EventTotals {
            val stages = stageDao.findByEdition(edition.id).map(EventStageEntity::toDomain)
            val contributions = contributionDao.findByEdition(edition.id).map(EventContributionEntity::toDomain)
            // Nota de outro membro não existe neste aparelho: entra pelo instantâneo do evento.
            val series = requireSeries(edition.seriesId)
            val foreign =
                if (series.scope == EventScope.FAMILIA) {
                    photos.foreignCents(edition.id)
                } else {
                    emptyList()
                }
            return EventRules.totals(
                edition.toDomain(),
                stages,
                contributions,
                linkedExpensesOf(edition.id),
                sharedAmountsOf(stages),
                foreign,
            )
        }

        /** Valor atual de cada despesa compartilhada apontada por etapa. A que sumiu não entra. */
        private suspend fun sharedAmountsOf(stages: List<EventStage>): Map<String, Long> =
            stages
                .mapNotNull { it.sharedExpenseId }
                .distinct()
                .mapNotNull { id -> database.sharedExpenseDao().findById(id)?.let { id to it.amountCents } }
                .toMap()

        /** A etapa só aponta para despesa compartilhada da família do evento, e nunca no pessoal. */
        private suspend fun requireStagePointer(
            edition: EventEditionEntity,
            sharedExpenseId: String?,
        ) {
            val series = requireSeries(edition.seriesId)
            val shared = sharedExpenseId?.let { database.sharedExpenseDao().findById(it) }
            EventRules.requireStageSharedExpense(
                series.scope,
                series.familyId,
                sharedExpenseId,
                shared?.familyId,
            )
        }

        private suspend fun linkedExpensesOf(editionId: String): List<Expense> =
            linkDao.findByEdition(editionId).mapNotNull { link ->
                val expense = expenseDao.findById(link.expenseId) ?: return@mapNotNull null
                if (expense.deletedAt != null) return@mapNotNull null
                expense.toDomain(ExpenseCategory.fromValue(expense.categoryId))
            }

        private suspend fun rescheduleStages() {
            stageReminders.rescheduleAll()
        }

        private suspend fun notifyCeilingIfNeeded(editionId: String) {
            val edition = requireEdition(editionId)
            val series = requireSeries(edition.seriesId)
            if (series.scope != EventScope.PESSOAL) return
            val limits = limitDao.findByEdition(editionId).map(EventLimitEntity::toDomain)
            val warnings = EventRules.ceilingWarnings(limits, linkedExpensesOf(editionId))
            warnings.forEach { warning ->
                val limit =
                    limits.firstOrNull {
                        it.kind == EventLimitKind.TETO && it.categoryId == warning.categoryId
                    } ?: return@forEach
                val body =
                    if (warning.categoryId == null) {
                        "O teto do evento foi ultrapassado em ${MoneyFormatter.format(warning.overageCents)}."
                    } else {
                        val label = ExpenseCategory.fromValue(warning.categoryId).label
                        "O teto de $label foi ultrapassado em ${MoneyFormatter.format(warning.overageCents)}."
                    }
                val inserted =
                    notifications.notifyEventCeiling(
                        seriesId = series.id,
                        limitId = limit.id,
                        title = EVENT_CEILING_TITLE,
                        body = body,
                    )
                if (inserted) {
                    notifier.post(
                        type = NotificationType.DEADLINE,
                        notificationId = ceilingNotificationId(limit.id),
                        title = EVENT_CEILING_TITLE,
                        body = body,
                    )
                }
            }
        }

        private fun ceilingNotificationId(limitId: String): Int {
            val hash = "event-ceiling:$limitId".hashCode()
            return if (hash == 0) 1 else hash
        }

        private suspend fun ceilingOverage(editionId: String): Long {
            val spent = totalsOf(requireEdition(editionId)).spentCents
            val ceiling =
                limitDao
                    .findByEdition(editionId)
                    .firstOrNull { it.kind == EventLimitKind.TETO && it.categoryId == null }
                    ?.amountCents
                    ?: return 0L
            return EventRules.ceilingOverage(spent, ceiling)
        }

        /** Evento pessoal fica só no aparelho. Evento da família espera a publicação. */
        private fun syncStatusOf(scope: EventScope): SyncStatus =
            if (scope == EventScope.FAMILIA) SyncStatus.PENDING else SyncStatus.LOCAL

        private suspend fun syncStatusOf(edition: EventEditionEntity): SyncStatus =
            syncStatusOf(requireSeries(edition.seriesId).scope)

        private suspend fun activeMember(
            familyId: String,
            actorUserId: String,
        ) = if (familyId.isBlank() || actorUserId.isBlank()) {
            null
        } else {
            memberDao.findByFamilyAndUser(familyId, actorUserId)?.takeIf {
                it.deletedAt == null && it.status == MemberStatus.ACTIVE
            }
        }

        /** Evento pessoal encerra sem papel. Na família, só dono ou admin ativo. */
        private suspend fun requireCanClose(
            edition: EventEditionEntity,
            actorUserId: String?,
        ) {
            val series = requireSeries(edition.seriesId)
            if (series.scope != EventScope.FAMILIA) return
            val member = series.familyId?.let { activeMember(it, actorUserId.orEmpty()) }
            require(member != null && EventRules.canCloseFamilyEdition(member.role)) { OWNER_OR_ADMIN_ONLY }
        }

        private suspend fun requireSeries(id: String): EventSeriesEntity {
            val series = seriesDao.findById(id)
            require(series != null && series.deletedAt == null) { "Evento não encontrado." }
            return series
        }

        private suspend fun requireEdition(id: String): EventEditionEntity {
            val edition = editionDao.findById(id)
            require(edition != null && edition.deletedAt == null) { "Edição não encontrada." }
            requireSeries(edition.seriesId)
            return edition
        }

        private suspend fun requireStage(id: String): EventStageEntity {
            val stage = stageDao.findById(id)
            require(stage != null && stage.deletedAt == null) { "Etapa não encontrada." }
            return stage
        }

        private suspend fun requireLimit(id: String): EventLimitEntity {
            val limit = limitDao.findById(id)
            require(limit != null && limit.deletedAt == null) { "Limite não encontrado." }
            return limit
        }

        private suspend fun requireContribution(id: String): EventContributionEntity {
            val contribution = contributionDao.findById(id)
            require(contribution != null && contribution.deletedAt == null) { "Aporte não encontrado." }
            return contribution
        }

        private companion object {
            const val EVENT_CEILING_TITLE = "Teto ultrapassado"
            const val MEMBER_ONLY = "Só um membro da família pode criar este evento."
            const val OWNER_OR_ADMIN_ONLY = "Só o dono ou um admin pode encerrar este evento."
            const val SIGN_IN_TO_INCLUDE = "Entre na sua conta para incluir neste evento."
        }
    }

/** Nota recém-incluída em evento da família, cuja foto pode ir para a nuvem. */
private data class IncludedExpense(
    val link: EventLink,
    val expense: Expense,
    val familyId: String,
)
