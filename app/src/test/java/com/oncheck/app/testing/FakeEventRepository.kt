package com.oncheck.app.testing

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
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.OpenEvent
import com.oncheck.app.domain.repository.EventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class FakeEventRepository : EventRepository {
    private val series = MutableStateFlow<List<EventSeries>>(emptyList())
    private val editions = MutableStateFlow<List<EventEdition>>(emptyList())
    private val stages = MutableStateFlow<List<EventStage>>(emptyList())
    private val limits = MutableStateFlow<List<EventLimit>>(emptyList())
    private val links = MutableStateFlow<List<EventLink>>(emptyList())
    private val contributions = MutableStateFlow<List<EventContribution>>(emptyList())
    private val expenses = MutableStateFlow<List<Expense>>(emptyList())

    var readError: Exception? = null
    var createError: Exception? = null
    var createCalls: Int = 0
    var beforeCreate: suspend () -> Unit = {}
    var saveStageError: Exception? = null
    var saveStageCalls: Int = 0
    var beforeSaveStage: suspend () -> Unit = {}
    var linkError: Exception? = null
    var linkCalls: Int = 0
    var lastLinkedAmountCents: Long? = null
    var lastLinkActorUserId: String? = null
    val unlinkedMembers = mutableListOf<Pair<String, String>>()
    var saveLimitError: Exception? = null
    var saveLimitCalls: Int = 0
    var beforeSaveLimit: suspend () -> Unit = {}
    var saveContributionError: Exception? = null
    var saveContributionCalls: Int = 0
    var beforeSaveContribution: suspend () -> Unit = {}
    private val activeMembers = mutableMapOf<Pair<String, String>, FamilyRole>()
    private val expenseOwners = mutableMapOf<String, String>()
    private val sharedExpenses = mutableMapOf<String, Pair<String, Long>>()
    private val foreignCents = mutableMapOf<String, List<Long>>()

    fun seedActiveMember(
        familyId: String,
        userId: String,
        role: FamilyRole = FamilyRole.OWNER,
    ) {
        activeMembers[familyId to userId] = role
    }

    fun seedSeries(series: EventSeries) {
        this.series.value = this.series.value.filterNot { it.id == series.id } + series
    }

    fun seedExpense(expense: Expense) {
        expenses.value = expenses.value.filterNot { it.id == expense.id } + expense
    }

    /** Centavos das notas de outros membros, que o gasto da edição da família também soma. */
    fun seedForeignCents(
        editionId: String,
        vararg cents: Long,
    ) {
        foreignCents[editionId] = cents.toList()
    }

    /** Diz de quem é a nota. Nota sem dono registrado conta como deste aparelho. */
    fun seedExpenseOwner(
        expenseId: String,
        userId: String,
    ) {
        expenseOwners[expenseId] = userId
    }

    fun seedEdition(edition: EventEdition) {
        editions.value = editions.value.filterNot { it.id == edition.id } + edition
    }

    override fun observePersonalSeries(): Flow<List<EventSeries>> =
        series.map { rows ->
            readError?.let { throw it }
            rows
                .filter { it.scope == EventScope.PESSOAL }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, EventSeries::name).thenBy { it.id })
        }

    override fun observeFamilySeries(familyId: String): Flow<List<EventSeries>> =
        series.map { rows ->
            readError?.let { throw it }
            rows
                .filter { it.scope == EventScope.FAMILIA && it.familyId == familyId }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, EventSeries::name).thenBy { it.id })
        }

    override fun observeOpenEvents(userId: String?): Flow<List<OpenEvent>> =
        combine(series, editions) { rows, all ->
            rows
                .filter { it.scope == EventScope.PESSOAL || (it.familyId to userId) in activeMembers }
                .mapNotNull { item ->
                    val edition =
                        all
                            .filter { it.seriesId == item.id }
                            .maxByOrNull { it.startsAt } ?: return@mapNotNull null
                    if (!EventRules.canAcceptExpense(edition.status)) return@mapNotNull null
                    OpenEvent(
                        seriesId = item.id,
                        editionId = edition.id,
                        name = item.name,
                        scope = item.scope,
                    )
                }
        }

    override fun observeSeries(id: String): Flow<EventSeries?> =
        series.map { rows ->
            readError?.let { throw it }
            rows.find { it.id == id }
        }

    override fun observeEditions(seriesId: String): Flow<List<EventEdition>> =
        editions.map { rows ->
            readError?.let { throw it }
            rows.filter { it.seriesId == seriesId }.sortedWith(compareBy({ it.startsAt }, { it.id }))
        }

    override fun observeEdition(id: String): Flow<EventEdition?> =
        editions.map { rows ->
            readError?.let { throw it }
            rows.find { it.id == id }
        }

    override fun observeStages(editionId: String): Flow<List<EventStage>> =
        stages.map { rows -> rows.filter { it.editionId == editionId } }

    override fun observeLimits(editionId: String): Flow<List<EventLimit>> =
        limits.map { rows -> rows.filter { it.editionId == editionId } }

    override fun observeLinks(editionId: String): Flow<List<EventLink>> =
        links.map { rows -> rows.filter { it.editionId == editionId } }

    override fun observeLinkByExpenseId(expenseId: String): Flow<EventLink?> =
        links.map { rows -> rows.find { it.expenseId == expenseId } }

    override fun observeContributions(editionId: String): Flow<List<EventContribution>> =
        contributions.map { rows -> rows.filter { it.editionId == editionId } }

    override suspend fun getTotals(editionId: String): EventTotals {
        val edition = requireEdition(editionId)
        return totalsOf(edition)
    }

    override suspend fun getLinkedExpenses(editionId: String): List<Expense> {
        requireEdition(editionId)
        return links.value.filter { it.editionId == editionId }.mapNotNull { link ->
            expenses.value.find { it.id == link.expenseId }
        }
    }

    override suspend fun createPersonalSeries(
        name: String,
        recurrence: EventRecurrence,
        startsAt: Long,
        endsAt: Long,
        now: Long,
    ): EventSeries {
        createCalls += 1
        beforeCreate()
        createError?.let { throw it }
        EventRules.validateInterval(startsAt, endsAt)
        val created =
            EventSeries(
                name = EventRules.normalizeName(name),
                scope = EventScope.PESSOAL,
                familyId = null,
                recurrence = recurrence,
            )
        EventRules.validateScope(created.scope, created.familyId)
        val edition =
            EventEdition(
                seriesId = created.id,
                startsAt = startsAt,
                endsAt = endsAt,
                status = EventEditionStatus.PLANEJANDO,
            )
        series.value = series.value + created
        editions.value = editions.value + edition
        return created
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
        createCalls += 1
        beforeCreate()
        createError?.let { throw it }
        requireActiveMember(familyId, actorUserId)
        EventRules.validateInterval(startsAt, endsAt)
        val created =
            EventSeries(
                name = EventRules.normalizeName(name),
                scope = EventScope.FAMILIA,
                familyId = familyId,
                recurrence = recurrence,
            )
        EventRules.validateScope(created.scope, created.familyId)
        val edition =
            EventEdition(
                seriesId = created.id,
                startsAt = startsAt,
                endsAt = endsAt,
                status = EventEditionStatus.PLANEJANDO,
            )
        series.value = series.value + created
        editions.value = editions.value + edition
        return created
    }

    override suspend fun requireActiveMember(
        familyId: String,
        actorUserId: String,
    ) {
        require(familyId.isNotBlank() && actorUserId.isNotBlank()) {
            "Só um membro da família pode criar este evento."
        }
        require(familyId to actorUserId in activeMembers) {
            "Só um membro da família pode criar este evento."
        }
    }

    override suspend fun familyRole(
        familyId: String,
        userId: String,
    ): FamilyRole? = activeMembers[familyId to userId]

    override suspend fun updateSeries(
        series: EventSeries,
        now: Long,
    ) {
        requireSeries(series.id)
        EventRules.validateScope(series.scope, series.familyId)
        this.series.value =
            this.series.value.map { row ->
                if (row.id == series.id) {
                    series.copy(name = EventRules.normalizeName(series.name))
                } else {
                    row
                }
            }
    }

    override suspend fun deleteSeries(
        id: String,
        now: Long,
    ) {
        requireSeries(id)
        val editionIds =
            editions.value
                .filter { it.seriesId == id }
                .map { it.id }
                .toSet()
        links.value = links.value.filterNot { it.editionId in editionIds }
        editions.value = editions.value.filterNot { it.seriesId == id }
        series.value = series.value.filterNot { it.id == id }
    }

    override suspend fun createEdition(
        edition: EventEdition,
        now: Long,
    ): EventEdition {
        requireSeries(edition.seriesId)
        EventRules.validateInterval(edition.startsAt, edition.endsAt)
        val stored = edition.copy(status = EventEditionStatus.PLANEJANDO)
        editions.value = editions.value + stored
        return stored
    }

    override suspend fun updateEdition(
        edition: EventEdition,
        now: Long,
    ) {
        val existing = requireEdition(edition.id)
        EventRules.requireMutablePlan(existing.status)
        EventRules.validateInterval(edition.startsAt, edition.endsAt)
        editions.value =
            editions.value.map { row ->
                if (row.id == edition.id) {
                    existing.copy(startsAt = edition.startsAt, endsAt = edition.endsAt)
                } else {
                    row
                }
            }
    }

    override suspend fun closeEdition(
        id: String,
        now: Long,
        actorUserId: String?,
    ): EventEdition {
        val existing = requireEdition(id)
        requireCanClose(existing, actorUserId)
        val frozen = EventRules.freeze(existing, totalsOf(existing))
        editions.value = editions.value.map { row -> if (row.id == id) frozen else row }
        return frozen
    }

    override suspend fun cancelEdition(
        id: String,
        now: Long,
        actorUserId: String?,
    ): EventEdition {
        val existing = requireEdition(id)
        requireCanClose(existing, actorUserId)
        val cancelled = EventRules.cancel(existing)
        editions.value = editions.value.map { row -> if (row.id == id) cancelled else row }
        return cancelled
    }

    /** Evento pessoal encerra sem papel. Na família, só dono ou admin ativo. */
    private fun requireCanClose(
        edition: EventEdition,
        actorUserId: String?,
    ) {
        val series = requireSeries(seriesOf(edition))
        if (series.scope != EventScope.FAMILIA) return
        val role = series.familyId?.let { familyId -> actorUserId?.let { activeMembers[familyId to it] } }
        require(role != null && EventRules.canCloseFamilyEdition(role)) {
            "Só o dono ou um admin pode encerrar este evento."
        }
    }

    private fun seriesOf(edition: EventEdition): String = edition.seriesId

    override suspend fun deleteEdition(
        id: String,
        now: Long,
    ) {
        requireEdition(id)
        links.value = links.value.filterNot { it.editionId == id }
        editions.value = editions.value.filterNot { it.id == id }
    }

    override suspend fun openNextEdition(
        seriesId: String,
        now: Long,
    ): EventEdition {
        val currentSeries = requireSeries(seriesId)
        val current =
            editions.value.filter { it.seriesId == seriesId }.maxByOrNull { it.startsAt }
                ?: throw IllegalArgumentException("Edição não encontrada.")
        val plan =
            EventRules.nextEditionPlan(
                currentSeries,
                current,
                stages.value.filter { it.editionId == current.id },
            )
        editions.value = editions.value + plan.edition
        stages.value = stages.value + plan.stages
        return plan.edition
    }

    override suspend fun saveStage(
        stage: EventStage,
        now: Long,
    ) {
        saveStageCalls += 1
        beforeSaveStage()
        saveStageError?.let { throw it }
        val edition = requireEdition(stage.editionId)
        EventRules.requireMutablePlan(edition.status)
        EventRules.requireNonNegative(stage.plannedAmountCents)
        requireStagePointer(edition, stage.sharedExpenseId)
        stages.value = stages.value + stage.copy(name = EventRules.normalizeStageName(stage.name))
    }

    override suspend fun updateStage(
        stage: EventStage,
        now: Long,
    ) {
        val existing =
            stages.value.find { it.id == stage.id } ?: throw IllegalArgumentException("Etapa não encontrada.")
        val edition = requireEdition(existing.editionId)
        EventRules.requireMutablePlan(edition.status)
        EventRules.requireNonNegative(stage.plannedAmountCents)
        requireStagePointer(edition, stage.sharedExpenseId)
        stages.value =
            stages.value.map { row ->
                if (row.id == stage.id) {
                    stage.copy(name = EventRules.normalizeStageName(stage.name), editionId = existing.editionId)
                } else {
                    row
                }
            }
    }

    override suspend fun attachSharedExpense(
        stageId: String,
        sharedExpenseId: String,
        now: Long,
    ): EventStage {
        val existing =
            stages.value.find { it.id == stageId } ?: throw IllegalArgumentException("Etapa não encontrada.")
        val edition = requireEdition(existing.editionId)
        EventRules.requireMutablePlan(edition.status)
        requireStagePointer(edition, sharedExpenseId)
        val stored = existing.copy(sharedExpenseId = sharedExpenseId)
        stages.value = stages.value.map { row -> if (row.id == stageId) stored else row }
        return stored
    }

    /** Despesa compartilhada que a etapa pode apontar: id, família e valor atual. */
    fun seedSharedExpense(
        id: String,
        familyId: String,
        amountCents: Long,
    ) {
        sharedExpenses[id] = familyId to amountCents
    }

    fun updateSharedExpenseAmount(
        id: String,
        amountCents: Long,
    ) {
        sharedExpenses[id] = sharedExpenses.getValue(id).copy(second = amountCents)
    }

    override suspend fun deleteStage(
        id: String,
        now: Long,
    ) {
        val existing = stages.value.find { it.id == id } ?: throw IllegalArgumentException("Etapa não encontrada.")
        val edition = requireEdition(existing.editionId)
        EventRules.requireMutablePlan(edition.status)
        stages.value = stages.value.filterNot { it.id == id }
        links.value =
            links.value.map { link ->
                if (link.stageId == id) link.copy(stageId = null) else link
            }
    }

    override suspend fun saveLimit(
        editionId: String,
        kind: EventLimitKind,
        amountCents: Long,
        categoryId: String?,
        now: Long,
    ): EventLimit {
        saveLimitCalls += 1
        beforeSaveLimit()
        saveLimitError?.let { throw it }
        val edition = requireEdition(editionId)
        EventRules.requireMutablePlan(edition.status)
        EventRules.requireNonNegative(amountCents)
        val category = categoryId?.trim()?.ifEmpty { null }
        require(limits.value.none { it.editionId == editionId && it.kind == kind && it.categoryId == category }) {
            "Já existe um limite deste tipo neste evento."
        }
        val limit =
            EventLimit(
                editionId = editionId,
                kind = kind,
                amountCents = amountCents,
                categoryId = category,
            )
        limits.value = limits.value + limit
        return limit
    }

    override suspend fun updateLimit(
        limit: EventLimit,
        now: Long,
    ) {
        val existing =
            limits.value.find { it.id == limit.id } ?: throw IllegalArgumentException("Limite não encontrado.")
        val edition = requireEdition(existing.editionId)
        EventRules.requireMutablePlan(edition.status)
        EventRules.requireNonNegative(limit.amountCents)
        limits.value =
            limits.value.map { row -> if (row.id == limit.id) limit.copy(editionId = existing.editionId) else row }
    }

    override suspend fun deleteLimit(
        id: String,
        now: Long,
    ) {
        val existing = limits.value.find { it.id == id } ?: throw IllegalArgumentException("Limite não encontrado.")
        val edition = requireEdition(existing.editionId)
        EventRules.requireMutablePlan(edition.status)
        limits.value = limits.value.filterNot { it.id == id }
    }

    override suspend fun linkExpense(
        expenseId: String,
        editionId: String,
        stageId: String?,
        amountCents: Long?,
        now: Long,
        actorUserId: String?,
    ): EventLink {
        linkCalls += 1
        linkError?.let { throw it }
        val edition = requireEdition(editionId)
        EventRules.requireAcceptsExpense(edition.status)
        // Como no repositório real: a foto só sai em evento da família, e a linha remota é do usuário.
        if (requireSeries(edition.seriesId).scope == EventScope.FAMILIA) {
            require(!actorUserId.isNullOrBlank()) { "Entre na sua conta para incluir neste evento." }
        }
        lastLinkActorUserId = actorUserId
        val expense = expenses.value.find { it.id == expenseId }
        require(expense != null) { "Despesa não encontrada." }
        lastLinkedAmountCents = amountCents ?: expense.amountCents
        EventRules.requireWholeExpense(expense.amountCents, amountCents ?: expense.amountCents)
        val existing = links.value.find { it.expenseId == expenseId }
        EventRules.requireSingleEdition(existing?.editionId, editionId)
        val stored = EventLink(expenseId = expenseId, editionId = editionId, stageId = stageId)
        links.value = links.value.filterNot { it.expenseId == expenseId } + stored
        return stored
    }

    override suspend fun unlinkExpense(expenseId: String) {
        links.value = links.value.filterNot { it.expenseId == expenseId }
    }

    override suspend fun saveContribution(
        contribution: EventContribution,
        now: Long,
    ) {
        saveContributionCalls += 1
        beforeSaveContribution()
        saveContributionError?.let { throw it }
        val edition = requireEdition(contribution.editionId)
        EventRules.requireMutablePlan(edition.status)
        EventRules.requireNonNegative(contribution.amountCents)
        contributions.value = contributions.value + contribution
    }

    override suspend fun updateContribution(
        contribution: EventContribution,
        now: Long,
    ) {
        val existing =
            contributions.value.find { it.id == contribution.id }
                ?: throw IllegalArgumentException("Aporte não encontrado.")
        val edition = requireEdition(existing.editionId)
        EventRules.requireMutablePlan(edition.status)
        EventRules.requireNonNegative(contribution.amountCents)
        contributions.value =
            contributions.value.map { row ->
                if (row.id == contribution.id) contribution.copy(editionId = existing.editionId) else row
            }
    }

    override suspend fun deleteContribution(
        id: String,
        now: Long,
    ) {
        val existing =
            contributions.value.find { it.id == id } ?: throw IllegalArgumentException("Aporte não encontrado.")
        val edition = requireEdition(existing.editionId)
        EventRules.requireMutablePlan(edition.status)
        contributions.value = contributions.value.filterNot { it.id == id }
    }

    override suspend fun unlinkMember(
        familyId: String,
        userId: String,
    ) {
        unlinkedMembers += familyId to userId
        val seriesIds =
            series.value
                .filter { it.familyId == familyId }
                .map { it.id }
                .toSet()
        val editionIds =
            editions.value
                .filter { it.seriesId in seriesIds }
                .map { it.id }
                .toSet()
        links.value =
            links.value.filterNot { link ->
                link.editionId in editionIds &&
                    expenses.value.any {
                        it.id == link.expenseId &&
                            expenseOwners[it.id].let { owner -> owner == userId || owner == null }
                    }
            }
    }

    override suspend fun unlinkFamily(familyId: String) {
        val seriesIds =
            series.value
                .filter { it.familyId == familyId }
                .map { it.id }
                .toSet()
        val editionIds =
            editions.value
                .filter { it.seriesId in seriesIds }
                .map { it.id }
                .toSet()
        links.value = links.value.filterNot { it.editionId in editionIds }
    }

    private fun totalsOf(edition: EventEdition): EventTotals {
        val editionStages = stages.value.filter { it.editionId == edition.id }
        val linked =
            links.value.filter { it.editionId == edition.id }.mapNotNull { link ->
                expenses.value.find { it.id == link.expenseId }
            }
        return EventRules.totals(
            edition,
            editionStages,
            contributions.value.filter { it.editionId == edition.id },
            linked,
            editionStages.mapNotNull { it.sharedExpenseId }.associateWith { sharedExpenses.getValue(it).second },
            foreignCents[edition.id].orEmpty(),
        )
    }

    private fun requireStagePointer(
        edition: EventEdition,
        sharedExpenseId: String?,
    ) {
        val series = requireSeries(edition.seriesId)
        EventRules.requireStageSharedExpense(
            series.scope,
            series.familyId,
            sharedExpenseId,
            sharedExpenseId?.let { sharedExpenses[it]?.first },
        )
    }

    private fun requireSeries(id: String): EventSeries {
        val found = series.value.find { it.id == id }
        require(found != null) { "Evento não encontrado." }
        return found
    }

    private fun requireEdition(id: String): EventEdition {
        val found = editions.value.find { it.id == id }
        require(found != null) { "Edição não encontrada." }
        requireSeries(found.seriesId)
        return found
    }
}
