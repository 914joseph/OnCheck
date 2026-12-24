package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.EventStageStatus
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.SharedExpenseRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Como a etapa do evento da família se liga à divisão que já existe na família. */
enum class StageDivision(
    val mode: RegistrationMode?,
) {
    NONE(null),
    ONE_PAYS_FOR_ALL(RegistrationMode.ONE_PAYS_FOR_ALL),
    EACH_PAYS_OWN(RegistrationMode.EACH_PAYS_OWN),
    EXISTING(null),
}

data class StageExpenseChoice(
    val id: String,
    val title: String,
    val amountCents: Long,
)

/** A etapa foi gravada e agora precisa da despesa compartilhada de um dos dois modos. */
data class StageExpenseRequest(
    val familyId: String,
    val seriesId: String,
    val stageId: String,
    val division: StageDivision,
    val title: String,
    val amountCents: Long,
)

data class EventStageFormState(
    val name: String = "",
    val amount: String = "",
    val dueOn: LocalDate? = null,
    val status: EventStageStatus = EventStageStatus.PLANEJADA,
    val isEditing: Boolean = false,
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val saved: Boolean = false,
    val isFamily: Boolean = false,
    val division: StageDivision = StageDivision.NONE,
    val sharedExpenseId: String? = null,
    val choices: List<StageExpenseChoice> = emptyList(),
    val pickingExisting: Boolean = false,
    /** Depois de gravar a etapa, a despesa compartilhada que ainda precisa ser criada. */
    val createSharedExpense: StageExpenseRequest? = null,
    val familyId: String = "",
)

@HiltViewModel
class EventStageFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: EventRepository,
        private val sharedExpenses: SharedExpenseRepository,
    ) : ViewModel() {
        private val seriesId: String = requireNotNull(savedStateHandle["seriesId"])
        private val stageId: String? = savedStateHandle.get<String>("stageId")?.ifBlank { null }

        private val _state = MutableStateFlow(EventStageFormState(isEditing = stageId != null))
        val state = _state.asStateFlow()

        /** Id da etapa gravada, para o fluxo de criar a despesa poder apontar de volta. */
        var savedStageId: String? = null
            private set

        init {
            viewModelScope.launch {
                try {
                    val series = repository.observeSeries(seriesId).first()
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    val family = series?.takeIf { it.scope == EventScope.FAMILIA }?.familyId.orEmpty()
                    val existingId = stageId
                    val existing =
                        existingId?.let { id ->
                            repository.observeStages(edition.id).first().find {
                                it.id ==
                                    id
                            }
                        }
                    if (existingId != null && existing == null) throw IllegalArgumentException(STAGE_NOT_FOUND)
                    _state.update {
                        it.copy(
                            name = existing?.name.orEmpty(),
                            amount =
                                existing
                                    ?.let { stage ->
                                        MoneyFormatter.formatPlain(stage.plannedAmountCents)
                                    }.orEmpty(),
                            dueOn = existing?.dueAt?.toLocalDate(),
                            status = existing?.status ?: EventStageStatus.PLANEJADA,
                            isFamily = family.isNotBlank(),
                            familyId = family,
                            sharedExpenseId = existing?.sharedExpenseId,
                            division =
                                if (existing?.sharedExpenseId !=
                                    null
                                ) {
                                    StageDivision.EXISTING
                                } else {
                                    StageDivision.NONE
                                },
                            isLoading = false,
                        )
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = exception.message ?: LOAD_ERROR,
                        )
                    }
                }
            }
        }

        fun onNameChange(name: String) {
            _state.update { it.copy(name = name, errorMessage = null) }
        }

        fun onAmountChange(amount: String) {
            _state.update { it.copy(amount = MoneyFormatter.maskAmountInput(amount), errorMessage = null) }
        }

        fun onDueOnChange(date: LocalDate) {
            _state.update { it.copy(dueOn = date, errorMessage = null) }
        }

        fun onStatusChange(status: EventStageStatus) {
            _state.update { it.copy(status = status, errorMessage = null) }
        }

        fun onDivisionChange(division: StageDivision) {
            if (division == StageDivision.EXISTING) {
                _state.update { it.copy(pickingExisting = true, errorMessage = null) }
                loadChoices()
                return
            }
            _state.update {
                it.copy(division = division, sharedExpenseId = null, errorMessage = null)
            }
        }

        fun onPickExisting(id: String?) {
            if (id == null) {
                _state.update { it.copy(pickingExisting = false) }
                return
            }
            _state.update {
                it.copy(pickingExisting = false, division = StageDivision.EXISTING, sharedExpenseId = id)
            }
        }

        fun save() {
            if (_state.value.isSubmitting || _state.value.isLoading) return
            if (_state.value.division == StageDivision.EXISTING && _state.value.sharedExpenseId == null) {
                _state.update { it.copy(errorMessage = PICK_EXPENSE) }
                return
            }
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            viewModelScope.launch {
                try {
                    val current = _state.value
                    val name = EventRules.normalizeStageName(current.name)
                    val amountCents =
                        MoneyFormatter.parseToCents(current.amount)
                            ?: throw IllegalArgumentException(AMOUNT)
                    EventRules.requireNonNegative(amountCents)
                    val dueOn = current.dueOn
                    require(dueOn != null) { MISSING_DUE }
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    // Etapa aponta; não copia o valor da despesa para o previsto.
                    val pointer = if (current.division == StageDivision.EXISTING) current.sharedExpenseId else null
                    val existingId = stageId
                    if (existingId == null) {
                        val stage =
                            EventStage(
                                editionId = edition.id,
                                name = name,
                                plannedAmountCents = amountCents,
                                dueAt = dueOn.endOfDayMillis(),
                                status = EventStageStatus.PLANEJADA,
                                sharedExpenseId = pointer,
                            )
                        repository.saveStage(stage)
                        savedStageId = stage.id
                    } else {
                        val existing =
                            repository.observeStages(edition.id).first().find { it.id == existingId }
                                ?: throw IllegalArgumentException(STAGE_NOT_FOUND)
                        repository.updateStage(
                            existing.copy(
                                name = name,
                                plannedAmountCents = amountCents,
                                dueAt = dueOn.endOfDayMillis(),
                                status = current.status,
                                sharedExpenseId = pointer,
                            ),
                        )
                        savedStageId = existing.id
                    }
                    val create =
                        current.division.takeIf { it.mode != null }?.let { division ->
                            StageExpenseRequest(
                                familyId = current.familyId,
                                seriesId = seriesId,
                                stageId = savedStageId.orEmpty(),
                                division = division,
                                title = name,
                                amountCents = amountCents,
                            )
                        }
                    _state.update { it.copy(saved = create == null, createSharedExpense = create) }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: IllegalArgumentException) {
                    _state.update {
                        it.copy(errorMessage = exception.message ?: SAVE_ERROR)
                    }
                } catch (_: Exception) {
                    _state.update { it.copy(errorMessage = SAVE_ERROR) }
                } finally {
                    _state.update { it.copy(isSubmitting = false) }
                }
            }
        }

        private fun loadChoices() {
            val familyId = _state.value.familyId
            viewModelScope.launch {
                try {
                    val rows = sharedExpenses.observeExpenses(familyId).first()
                    _state.update {
                        it.copy(
                            choices =
                                rows
                                    .sortedWith(
                                        compareBy(String.CASE_INSENSITIVE_ORDER, SharedExpense::title).thenBy { it.id },
                                    ).map { expense ->
                                        StageExpenseChoice(expense.id, expense.title, expense.amountCents)
                                    },
                        )
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _state.update { it.copy(pickingExisting = false, errorMessage = exception.message ?: LOAD_ERROR) }
                }
            }
        }

        private suspend fun currentEdition() =
            repository.observeEditions(seriesId).first().current()
                ?: throw IllegalArgumentException(EDITION_NOT_FOUND)

        private companion object {
            const val MISSING_DUE = "Informe o prazo da etapa."
            const val AMOUNT = "Informe o valor previsto da etapa."
            const val PICK_EXPENSE = "Escolha a despesa da família."
            const val STAGE_NOT_FOUND = "Etapa não encontrada."
            const val EDITION_NOT_FOUND = "Edição não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar a etapa."
            const val SAVE_ERROR = "Não foi possível salvar a etapa."
        }
    }
