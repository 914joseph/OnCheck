package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventCeilingWarning
import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventExpenseSnapshot
import com.oncheck.app.domain.model.EventLimit
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventLink
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventSeries
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.repository.EventExpensePhotoRepository
import com.oncheck.app.domain.repository.EventFamilySyncRepository
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SharedExpenseRepository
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
    val sharedExpense: SharedExpense? = null,
)

data class EventCategoryLimitRow(
    val limit: EventLimit,
    val categoryLabel: String,
)

/** Despesa incluída no evento. A de outro membro chega como instantâneo, sem a despesa em si. */
data class EventIncludedExpense(
    val id: String,
    val merchantName: String,
    val amountCents: Long,
    val date: Long,
    val photoPath: String? = null,
)

data class EventDetailContent(
    val seriesId: String,
    val editionId: String,
    val name: String,
    val startsAt: Long,
    val endsAt: Long,
    val recurrence: EventRecurrence,
    val status: EventEditionStatus,
    val scope: EventScope,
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
    /** Só no evento da família: as notas incluídas, com a foto do recibo de cada uma. */
    val showsIncludedExpenses: Boolean = false,
    val includedExpenses: List<EventIncludedExpense> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EventDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: EventRepository,
        private val expenses: ExpenseRepository,
        private val sharedExpenses: SharedExpenseRepository,
        private val sessionManager: SessionManager,
        private val familySync: EventFamilySyncRepository,
        private val photos: EventExpensePhotoRepository = EventExpensePhotoRepository.None,
    ) : ViewModel() {
        private val seriesId: String = requireNotNull(savedStateHandle["seriesId"])

        private val _isSubmitting = MutableStateFlow(false)
        val isSubmitting = _isSubmitting.asStateFlow()

        private val _actionError = MutableStateFlow<String?>(null)
        val actionError = _actionError.asStateFlow()

        /** Foto de outro membro já baixada nesta sessão, por id da despesa. */
        private val downloadedPhotos = MutableStateFlow<Map<String, String>>(emptyMap())

        private val downloadingPhotos = mutableSetOf<String>()

        init {
            viewModelScope.launch { syncFamilySeries() }
        }

        val uiState: StateFlow<UiState<EventDetailContent>> =
            repository
                .observeSeries(seriesId)
                .flatMapLatest { series ->
                    when {
                        series == null -> flowOf(UiState.Error(NOT_FOUND))
                        // Evento da família: só membro ativo vê. Quem saiu nem sabe que existe.
                        series.scope == EventScope.FAMILIA -> {
                            val userId = sessionManager.currentUserId()
                            if (userId != null && isActiveMember(series.familyId.orEmpty(), userId)) {
                                observe(series, userId)
                            } else {
                                flowOf(UiState.Error(NOT_FOUND))
                            }
                        }
                        else -> observe(series, null)
                    }
                }.catch { exception ->
                    emit(UiState.Error(exception.message ?: LOAD_ERROR))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        fun closeEdition() =
            mutate { editionId ->
                repository.closeEdition(editionId, actorUserId = sessionUserId())
            }

        fun cancelEdition() =
            mutate { editionId ->
                repository.cancelEdition(editionId, actorUserId = sessionUserId())
            }

        fun openNextEdition() = mutate { repository.openNextEdition(seriesId) }

        fun deleteStage(stageId: String) = mutate { repository.deleteStage(stageId) }

        fun deleteLimit(limitId: String) = mutate { repository.deleteLimit(limitId) }

        fun dismissError() {
            _actionError.value = null
        }

        /** Ao abrir o evento da família, publica o que mudou e puxa o resto. Sem rede, fica o local. */
        private suspend fun syncFamilySeries() {
            val series =
                try {
                    repository.observeSeries(seriesId).first()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // O fluxo da tela mostra o erro. Aqui só se evita duplicar a falha.
                    null
                } ?: return
            val familyId = series.familyId.takeIf { series.scope == EventScope.FAMILIA } ?: return
            val userId = sessionUserId() ?: return
            publish(familyId, userId)
        }

        private suspend fun publish(
            familyId: String,
            userId: String,
        ) {
            try {
                familySync.syncFamily(familyId, userId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // A tela segue com o que está no aparelho. A próxima abertura tenta de novo.
            }
        }

        private fun observe(
            series: EventSeries,
            userId: String?,
        ) = repository.observeEditions(series.id).flatMapLatest { editions ->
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
                }.let { room ->
                    combine(room, photos.observeForeign(edition.id), downloadedPhotos) { snapshot, foreign, local ->
                        WithForeign(snapshot, foreign, local)
                    }
                }.mapLatest { (snapshot, foreign, downloaded) ->
                    val current = repository.observeEdition(edition.id).first() ?: edition
                    val totals = repository.getTotals(current.id)
                    val linked = repository.getLinkedExpenses(current.id)
                    val canMutate = EventRules.canAcceptExpense(current.status)
                    val canOpenNextEdition =
                        series.scope == EventScope.PESSOAL &&
                            series.recurrence != EventRecurrence.UNICA &&
                            current.status == EventEditionStatus.ENCERRADO
                    val role = userId?.let { repository.familyRole(series.familyId.orEmpty(), it) }
                    val canClose =
                        series.scope == EventScope.PESSOAL ||
                            (role != null && EventRules.canCloseFamilyEdition(role))
                    val labels = snapshot.categories.associate { it.id to it.label }
                    val showsIncluded = EventRules.showsIncludedExpenses(series.scope)
                    val included =
                        if (showsIncluded) {
                            includedExpenses(linked, foreign, downloaded)
                        } else {
                            emptyList()
                        }
                    UiState.Success(
                        EventDetailContent(
                            seriesId = series.id,
                            editionId = current.id,
                            name = series.name,
                            startsAt = current.startsAt,
                            endsAt = current.endsAt,
                            recurrence = series.recurrence,
                            status = current.status,
                            scope = series.scope,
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
                                    // A etapa aponta; a despesa compartilhada é quem guarda valor, cotas e modo.
                                    val sharedExpense =
                                        stage.sharedExpenseId?.let { id ->
                                            sharedExpenses.observeExpense(id).first()
                                        }
                                    EventStageRow(
                                        stage = stage,
                                        noteCents = noteCents,
                                        differenceCents =
                                            EventRules.stageDifferenceCents(
                                                stage.plannedAmountCents,
                                                noteCents,
                                            ),
                                        sharedExpense = sharedExpense,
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
                            canCloseOrCancel = canMutate && canClose,
                            canEditStages = canMutate,
                            canEditLimits = canMutate,
                            canAddContribution = canMutate,
                            canOpenNextEdition = canOpenNextEdition,
                            refusesNewExpense = !canMutate,
                            showsIncludedExpenses = showsIncluded,
                            includedExpenses = included,
                        ),
                    )
                }
            }
        }

        /**
         * As notas deste aparelho com a foto local, e as dos outros membros pelo instantâneo.
         * A foto do outro membro é baixada uma vez; enquanto isso não dá, ela aparece sem foto.
         */
        private suspend fun includedExpenses(
            linked: List<Expense>,
            foreign: List<EventExpenseSnapshot>,
            downloaded: Map<String, String>,
        ): List<EventIncludedExpense> {
            foreign.forEach { snapshot ->
                val id = snapshot.expenseId
                if (snapshot.photoPath == null || id in downloaded || !downloadingPhotos.add(id)) {
                    return@forEach
                }
                viewModelScope.launch {
                    try {
                        val path = photos.downloadPhoto(snapshot)
                        if (path != null) downloadedPhotos.value = downloadedPhotos.value + (id to path)
                    } finally {
                        downloadingPhotos.remove(id)
                    }
                }
            }
            return (
                linked.map { expense ->
                    EventIncludedExpense(
                        id = expense.id,
                        merchantName = expense.merchantName,
                        amountCents = expense.amountCents,
                        date = expense.date,
                        photoPath = expense.receiptPhotoPath,
                    )
                } +
                    foreign.map { snapshot ->
                        EventIncludedExpense(
                            id = snapshot.expenseId,
                            merchantName = snapshot.merchantName,
                            amountCents = snapshot.amountCents,
                            date = snapshot.date,
                            photoPath = downloaded[snapshot.expenseId] ?: photos.cachedPhotoPath(snapshot),
                        )
                    }
            ).sortedByDescending { it.date }
        }

        private suspend fun isActiveMember(
            familyId: String,
            userId: String,
        ): Boolean = runCatching { repository.requireActiveMember(familyId, userId) }.isSuccess

        private fun sessionUserId(): String? = sessionManager.currentUserId()

        private fun mutate(action: suspend (String) -> Unit) {
            if (_isSubmitting.value) return
            val content = (uiState.value as? UiState.Success)?.data ?: return
            _isSubmitting.value = true
            viewModelScope.launch {
                try {
                    action(content.editionId)
                    repository.observeEdition(content.editionId).first()
                    if (content.scope == EventScope.FAMILIA) {
                        val familyId = repository.observeSeries(content.seriesId).first()?.familyId
                        val userId = sessionUserId()
                        if (familyId != null && userId != null) publish(familyId, userId)
                    }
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

private data class WithForeign(
    val snapshot: DetailSnapshot,
    val foreign: List<EventExpenseSnapshot>,
    val downloaded: Map<String, String>,
)
