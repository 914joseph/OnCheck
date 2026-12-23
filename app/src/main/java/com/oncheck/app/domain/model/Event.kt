package com.oncheck.app.domain.model

import java.util.UUID

enum class EventScope { PESSOAL, FAMILIA }

enum class EventRecurrence { UNICA, MENSAL, ANUAL }

enum class EventEditionStatus { PLANEJANDO, EM_ANDAMENTO, ENCERRADO, CANCELADO }

enum class EventStageStatus { PLANEJADA, COM_NOTA, PAGA }

enum class EventLimitKind { TETO, META }

data class EventSeries(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val scope: EventScope,
    val familyId: String? = null,
    val recurrence: EventRecurrence,
)

data class EventEdition(
    val id: String = UUID.randomUUID().toString(),
    val seriesId: String,
    val startsAt: Long,
    val endsAt: Long,
    val status: EventEditionStatus = EventEditionStatus.PLANEJANDO,
    val frozenPlannedCents: Long? = null,
    val frozenRaisedCents: Long? = null,
    val frozenSpentCents: Long? = null,
)

data class EventStage(
    val id: String = UUID.randomUUID().toString(),
    val editionId: String,
    val name: String,
    val plannedAmountCents: Long,
    val dueAt: Long,
    val status: EventStageStatus = EventStageStatus.PLANEJADA,
    val sharedExpenseId: String? = null,
)

data class EventLimit(
    val id: String = UUID.randomUUID().toString(),
    val editionId: String,
    val kind: EventLimitKind,
    val amountCents: Long,
    val categoryId: String? = null,
)

data class EventLink(
    val expenseId: String,
    val editionId: String,
    val stageId: String? = null,
)

data class EventContribution(
    val id: String = UUID.randomUUID().toString(),
    val editionId: String,
    val amountCents: Long,
    val photoPath: String? = null,
)

data class EventTotals(
    val plannedCents: Long,
    val raisedCents: Long,
    val spentCents: Long,
)

data class EventCeilingWarning(
    val categoryId: String?,
    val overageCents: Long,
)

data class EventEditionPlan(
    val edition: EventEdition,
    val stages: List<EventStage>,
)
