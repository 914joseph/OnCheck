package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.repository.EventRepository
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
    val canCloseOrCancel: Boolean,
    val canEditStages: Boolean,
    val refusesNewExpense: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EventDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: EventRepository,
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
                                ) { stages, links, _ -> stages to links }
                                    .mapLatest { (stages, links) ->
                                        val current =
                                            repository.observeEdition(edition.id).first() ?: edition
                                        val totals = repository.getTotals(current.id)
                                        val expenses = repository.getLinkedExpenses(current.id)
                                        val canMutate = EventRules.canAcceptExpense(current.status)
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
                                                sumCents = EventRules.editionSum(stages, links, expenses),
                                                differenceCents =
                                                    EventRules.editionDifference(stages, links, expenses),
                                                stages =
                                                    stages.map { stage ->
                                                        val noteCents =
                                                            EventRules.stageNoteCents(
                                                                stage.id,
                                                                links,
                                                                expenses,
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
                                                canCloseOrCancel = canMutate,
                                                canEditStages = canMutate,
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

        fun deleteStage(stageId: String) = mutate { repository.deleteStage(stageId) }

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
