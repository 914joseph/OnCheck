package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventCeilingWarning
import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventLimit
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventLink
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EventStageRow(
    val stage: EventStage,
    val noteCents: Long?,
    val differenceCents: Long?,
)

data class EventCategoryLimitRow(
    val limit: EventLimit,
    val categoryLabel: String,
)

data class EventDetailContent(
    val seriesId: String,
    val editionId: String,
    val name: String,
    val startsAt: Long,
    val endsAt: Long,
    val recurrence: EventRecurrence,
    val status: EventEditionStatus,
    val plannedCents: Long,
    val raisedCents: Long,
    val spentCents: Long,
    val sumCents: Long,
    val differenceCents: Long,
    val stages: List<EventStageRow>,
    val ceilingCents: Long?,
    val goalCents: Long?,
    val categoryLimits: List<EventCategoryLimitRow>,
    val ceilingWarnings: List<EventCeilingWarning>,
    val contributions: List<EventContribution>,
    val canCloseOrCancel: Boolean,
    val canEditStages: Boolean,
    val canEditLimits: Boolean,
    val canAddContribution: Boolean,
    val canOpenNextEdition: Boolean,
    val refusesNewExpense: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EventDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: EventRepository,
        private val expenses: ExpenseRepository,
    ) : ViewModel() {
        private val seriesId: String = requireNotNull(savedStateHandle["seriesId"])

        private val _isSubmitting = MutableStateFlow(false)
        val isSubmitting = _isSubmitting.asStateFlow()

        private val _actionError = MutableStateFlow<String?>(null)
        val actionError = _actionError.asStateFlow()

        val uiState: StateFlow<UiState<EventDetailContent>> =
            repository
                .observeSeries(seriesId)
                .flatMapLatest { series ->
                    if (series == null) {
                        flowOf(UiState.Error(NOT_FOUND))
                    } else {
                        repository.observeEditions(series.id).flatMapLatest { editions ->
                            val edition = editions.current()
                            if (edition == null) {
                                flowOf(UiState.Error(EDITION_NOT_FOUND))
                            } else {
                                combine(
                                    repository.observeStages(edition.id),
                                    repository.observeLinks(edition.id),
                                    repository.observeContributions(edition.id),
                                    repository.observeLimits(edition.id),
                                    expenses.observeCategories(),
                                ) { stages, links, contributions, limits, categories ->
                                    DetailSnapshot(stages, links, contributions, limits, categories)
                                }.mapLatest { snapshot ->
                                    val current =
                                        repository.observeEdition(edition.id).first() ?: edition
                                    val totals = repository.getTotals(current.id)
                                    val linked = repository.getLinkedExpenses(current.id)
                                    val canMutate = EventRules.canAcceptExpense(current.status)
                                    val canOpenNextEdition =
                                        series.recurrence != EventRecurrence.UNICA &&
                                            current.status == EventEditionStatus.ENCERRADO
                                    val labels = snapshot.categories.associate { it.id to it.label }
                                    UiState.Success(
                                        EventDetailContent(
                                            seriesId = series.id,
                                            editionId = current.id,
                                            name = series.name,
                                            startsAt = current.startsAt,
                                            endsAt = current.endsAt,
                                            recurrence = series.recurrence,
                                            status = current.status,
                                            plannedCents = totals.plannedCents,
                                            raisedCents = totals.raisedCents,
                                            spentCents = totals.spentCents,
                                            sumCents =
                                                EventRules.editionSum(
                                                    snapshot.stages,
                                                    snapshot.links,
                                                    linked,
                                                ),
                                            differenceCents =
                                                EventRules.editionDifference(
                                                    snapshot.stages,
                                                    snapshot.links,
                                                    linked,
                                                ),
                                            stages =
                                                snapshot.stages.map { stage ->
                                                    val noteCents =
                                                        EventRules.stageNoteCents(
                                                            stage.id,
                                                            snapshot.links,
                                                            linked,
                                                        )
                                                    EventStageRow(
                                                        stage = stage,
                                                        noteCents = noteCents,
                                                        differenceCents =
                                                            EventRules.stageDifferenceCents(
                                                                stage.plannedAmountCents,
                                                                noteCents,
                                                            ),
                                                    )
                                                },
                                            ceilingCents =
                                                snapshot.limits.eventLimit(EventLimitKind.TETO)?.amountCents,
                                            goalCents =
                                                snapshot.limits.eventLimit(EventLimitKind.META)?.amountCents,
                                            categoryLimits =
                                                snapshot.limits
                                                    .filter {
                                                        it.kind == EventLimitKind.TETO &&
                                                            it.categoryId != null
                                                    }.map { limit ->
                                                        EventCategoryLimitRow(
                                                            limit = limit,
                                                            categoryLabel =
                                                                labels[limit.categoryId]
                                                                    ?: ExpenseCategory
                                                                        .fromValue(
                                                                            limit.categoryId.orEmpty(),
                                                                        ).label,
                                                        )
                                                    },
                                            ceilingWarnings =
                                                EventRules.ceilingWarnings(snapshot.limits, linked),
                                            contributions = snapshot.contributions,
                                            canCloseOrCancel = canMutate,
                                            canEditStages = canMutate,
                                            canEditLimits = canMutate,
                                            canAddContribution = canMutate,
                                            canOpenNextEdition = canOpenNextEdition,
                                            refusesNewExpense = !canMutate,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }.catch { exception ->
                    emit(UiState.Error(exception.message ?: LOAD_ERROR))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        fun closeEdition() = mutate { editionId -> repository.closeEdition(editionId) }

        fun cancelEdition() = mutate { editionId -> repository.cancelEdition(editionId) }

        fun openNextEdition() = mutate { repository.openNextEdition(seriesId) }

        fun deleteStage(stageId: String) = mutate { repository.deleteStage(stageId) }

        fun deleteLimit(limitId: String) = mutate { repository.deleteLimit(limitId) }

        fun dismissError() {
            _actionError.value = null
        }

        private fun mutate(action: suspend (String) -> Unit) {
            if (_isSubmitting.value) return
            val editionId = (uiState.value as? UiState.Success)?.data?.editionId ?: return
            _isSubmitting.value = true
            viewModelScope.launch {
                try {
                    action(editionId)
                    repository.observeEdition(editionId).first()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _actionError.value = exception.message ?: ACTION_ERROR
                } finally {
                    _isSubmitting.value = false
                }
            }
        }

        private companion object {
            const val NOT_FOUND = "Evento não encontrado."
            const val EDITION_NOT_FOUND = "Edição não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar o evento."
            const val ACTION_ERROR = "Não foi possível atualizar o evento."
        }
    }

private data class DetailSnapshot(
    val stages: List<EventStage>,
    val links: List<EventLink>,
    val contributions: List<EventContribution>,
    val limits: List<EventLimit>,
    val categories: List<ExpenseCategory>,
)
