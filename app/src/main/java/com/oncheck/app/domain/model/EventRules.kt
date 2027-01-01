package com.oncheck.app.domain.model

import java.time.Instant
import java.time.ZoneId
import java.util.UUID

object EventRules {
    const val MAX_NAME_LENGTH = 60

    fun normalizeName(name: String): String = normalize(name, "Informe o nome do evento.", "O nome do evento")

    fun normalizeStageName(name: String): String = normalize(name, "Informe o nome da etapa.", "O nome da etapa")

    fun validateScope(
        scope: EventScope,
        familyId: String?,
    ) {
        when (scope) {
            EventScope.PESSOAL ->
                require(familyId == null) { "Evento pessoal não pertence a uma família." }
            EventScope.FAMILIA ->
                require(!familyId.isNullOrBlank()) { "Informe a família do evento." }
        }
    }

    fun validateInterval(
        startsAt: Long,
        endsAt: Long,
    ) {
        require(endsAt >= startsAt) { "O fim do evento não pode ser antes do começo." }
    }

    fun requireNonNegative(amountCents: Long) {
        require(amountCents >= 0L) { "O valor não pode ser negativo." }
    }

    fun canAcceptExpense(status: EventEditionStatus): Boolean =
        status == EventEditionStatus.PLANEJANDO || status == EventEditionStatus.EM_ANDAMENTO

    fun requireAcceptsExpense(status: EventEditionStatus) {
        require(canAcceptExpense(status)) { "Este evento não aceita nota nova." }
    }

    fun canMutatePlan(status: EventEditionStatus): Boolean = canAcceptExpense(status)

    fun requireMutablePlan(status: EventEditionStatus) {
        require(canMutatePlan(status)) { "Este evento não aceita nota nova." }
    }

    /** Na edição da família, só dono ou admin encerra ou cancela. Membro comum só acompanha. */
    fun canCloseFamilyEdition(role: FamilyRole): Boolean = role == FamilyRole.OWNER || role == FamilyRole.ADMIN

    /**
     * Soma e diferença comparam notas com previsto. No evento da família isso leria como conta de
     * acerto: lá a tela mostra só previsto, arrecadado e gasto.
     */
    fun showsSettlement(scope: EventScope): Boolean = scope == EventScope.PESSOAL

    /** No evento da família o detalhe lista as notas incluídas, com a foto de cada uma. */
    fun showsIncludedExpenses(scope: EventScope): Boolean = scope == EventScope.FAMILIA

    /**
     * A etapa aponta para a despesa compartilhada, que é a fonte do valor. Etapa pessoal nunca
     * aponta; etapa da família só aponta para despesa da mesma família.
     */
    fun requireStageSharedExpense(
        scope: EventScope,
        stageFamilyId: String?,
        sharedExpenseId: String?,
        sharedExpenseFamilyId: String?,
    ) {
        if (scope == EventScope.PESSOAL) {
            require(sharedExpenseId == null) { "Etapa pessoal não aponta para despesa da família." }
            return
        }
        if (sharedExpenseId != null) {
            require(sharedExpenseFamilyId != null && sharedExpenseFamilyId == stageFamilyId) {
                "A despesa não pertence a esta família."
            }
        }
    }

    /**
     * Gasto da edição da família: notas pessoais vinculadas mais o valor atual de cada despesa
     * compartilhada apontada por uma etapa. O mapa é por id da despesa: a mesma despesa apontada
     * por duas etapas entra uma vez só. [foreignCents] são as notas de outros membros, que este
     * aparelho só conhece pelo instantâneo do evento.
     */
    fun familySpentCents(
        linkedExpenses: List<Expense>,
        sharedAmountsById: Map<String, Long>,
        foreignCents: List<Long> = emptyList(),
    ): Long = linkedExpenses.sumOf { it.amountCents } + sharedAmountsById.values.sum() + foreignCents.sum()

    fun requireWholeExpense(
        expenseAmountCents: Long,
        linkedAmountCents: Long,
    ) {
        require(expenseAmountCents == linkedAmountCents) { "A nota entra inteira no evento." }
    }

    fun requireSingleEdition(
        existingEditionId: String?,
        targetEditionId: String,
    ) {
        require(existingEditionId == null || existingEditionId == targetEditionId) {
            "Esta despesa já está em outro evento."
        }
    }

    fun ceilingOverage(
        spentCents: Long,
        ceilingCents: Long,
    ): Long = (spentCents - ceilingCents).coerceAtLeast(0L)

    fun canSaveDespiteCeiling(): Boolean = true

    fun ceilingWarnings(
        limits: List<EventLimit>,
        linkedExpenses: List<Expense>,
        pendingExpense: Expense? = null,
    ): List<EventCeilingWarning> {
        val expenses =
            if (pendingExpense == null) {
                linkedExpenses
            } else {
                linkedExpenses.filterNot { it.id == pendingExpense.id } + pendingExpense
            }
        val warnings = mutableListOf<EventCeilingWarning>()
        val eventCeiling = limits.firstOrNull { it.kind == EventLimitKind.TETO && it.categoryId == null }
        if (eventCeiling != null) {
            val overage = ceilingOverage(expenses.sumOf { it.amountCents }, eventCeiling.amountCents)
            if (overage > 0L) warnings += EventCeilingWarning(categoryId = null, overageCents = overage)
        }
        limits
            .filter { it.kind == EventLimitKind.TETO && it.categoryId != null }
            .forEach { limit ->
                val spent =
                    expenses
                        .filter { it.category.id == limit.categoryId }
                        .sumOf { it.amountCents }
                val overage = ceilingOverage(spent, limit.amountCents)
                if (overage > 0L) {
                    warnings += EventCeilingWarning(categoryId = limit.categoryId, overageCents = overage)
                }
            }
        return warnings
    }

    /**
     * Em evento da família, [sharedAmountsById] traz o valor atual das despesas apontadas pelas
     * etapas e [foreignCents] o das notas de outros membros.
     */
    fun totals(
        edition: EventEdition,
        stages: List<EventStage>,
        contributions: List<EventContribution>,
        linkedExpenses: List<Expense>,
        sharedAmountsById: Map<String, Long> = emptyMap(),
        foreignCents: List<Long> = emptyList(),
    ): EventTotals {
        if (edition.status == EventEditionStatus.ENCERRADO) {
            val planned = edition.frozenPlannedCents
            val raised = edition.frozenRaisedCents
            val spent = edition.frozenSpentCents
            if (planned != null && raised != null && spent != null) {
                return EventTotals(planned, raised, spent)
            }
        }
        return EventTotals(
            plannedCents = stages.sumOf { it.plannedAmountCents },
            raisedCents = contributions.sumOf { it.amountCents },
            spentCents = familySpentCents(linkedExpenses, sharedAmountsById, foreignCents),
        )
    }

    fun stageNoteCents(
        stageId: String,
        links: List<EventLink>,
        expenses: List<Expense>,
    ): Long? {
        val expenseIds = links.filter { it.stageId == stageId }.map { it.expenseId }.toSet()
        if (expenseIds.isEmpty()) return null
        val matched = expenses.filter { it.id in expenseIds }
        if (matched.isEmpty()) return null
        return matched.sumOf { it.amountCents }
    }

    fun stageDifferenceCents(
        plannedAmountCents: Long,
        noteCents: Long?,
    ): Long? = noteCents?.minus(plannedAmountCents)

    fun editionSum(
        stages: List<EventStage>,
        links: List<EventLink>,
        expenses: List<Expense>,
    ): Long {
        val stageIds = stages.map { it.id }.toSet()
        val fromStages =
            stages.sumOf { stage ->
                stageNoteCents(stage.id, links, expenses) ?: stage.plannedAmountCents
            }
        val expensesById = expenses.associateBy { it.id }
        val unstaged =
            links
                .filter { link -> link.stageId == null || link.stageId !in stageIds }
                .mapNotNull { link -> expensesById[link.expenseId] }
                .sumOf { it.amountCents }
        return fromStages + unstaged
    }

    fun editionDifference(
        stages: List<EventStage>,
        links: List<EventLink>,
        expenses: List<Expense>,
    ): Long =
        stages.sumOf { stage ->
            stageDifferenceCents(
                stage.plannedAmountCents,
                stageNoteCents(stage.id, links, expenses),
            ) ?: 0L
        }

    fun monthTotalCents(
        expenses: List<Expense>,
        @Suppress("UNUSED_PARAMETER") contributions: List<EventContribution>,
    ): Long = expenses.sumOf { it.amountCents }

    fun unlinkDeletesExpense(): Boolean = false

    fun shiftInstant(
        epochMillis: Long,
        recurrence: EventRecurrence,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val shifted =
            Instant
                .ofEpochMilli(epochMillis)
                .atZone(zone)
                .let { zoned ->
                    when (recurrence) {
                        EventRecurrence.MENSAL -> zoned.plusMonths(1)
                        EventRecurrence.ANUAL -> zoned.plusYears(1)
                        EventRecurrence.UNICA ->
                            throw IllegalArgumentException("Série única não gera outra edição.")
                    }
                }
        return shifted.toInstant().toEpochMilli()
    }

    fun nextEditionPlan(
        series: EventSeries,
        current: EventEdition,
        stages: List<EventStage>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): EventEditionPlan {
        require(series.recurrence != EventRecurrence.UNICA) { "Série única não gera outra edição." }
        require(current.status == EventEditionStatus.ENCERRADO) {
            "Encerre a edição atual antes de abrir a próxima."
        }
        val editionId = UUID.randomUUID().toString()
        val edition =
            EventEdition(
                id = editionId,
                seriesId = series.id,
                startsAt = shiftInstant(current.startsAt, series.recurrence, zone),
                endsAt = shiftInstant(current.endsAt, series.recurrence, zone),
                status = EventEditionStatus.PLANEJANDO,
            )
        val copied =
            stages.map { stage ->
                EventStage(
                    editionId = editionId,
                    name = stage.name,
                    plannedAmountCents = stage.plannedAmountCents,
                    dueAt = shiftInstant(stage.dueAt, series.recurrence, zone),
                    status = EventStageStatus.PLANEJADA,
                    sharedExpenseId = stage.sharedExpenseId,
                )
            }
        return EventEditionPlan(edition, copied)
    }

    fun freeze(
        edition: EventEdition,
        totals: EventTotals,
    ): EventEdition {
        require(canAcceptExpense(edition.status)) { "Este evento não aceita nota nova." }
        return edition.copy(
            status = EventEditionStatus.ENCERRADO,
            frozenPlannedCents = totals.plannedCents,
            frozenRaisedCents = totals.raisedCents,
            frozenSpentCents = totals.spentCents,
        )
    }

    fun cancel(edition: EventEdition): EventEdition {
        require(canAcceptExpense(edition.status)) { "Este evento não aceita nota nova." }
        return edition.copy(status = EventEditionStatus.CANCELADO)
    }

    private fun normalize(
        value: String,
        emptyMessage: String,
        fieldLabel: String,
    ): String {
        val normalized = value.trim()
        require(normalized.isNotEmpty()) { emptyMessage }
        require(normalized.length <= MAX_NAME_LENGTH) {
            "$fieldLabel deve ter no máximo $MAX_NAME_LENGTH caracteres."
        }
        return normalized
    }
}
