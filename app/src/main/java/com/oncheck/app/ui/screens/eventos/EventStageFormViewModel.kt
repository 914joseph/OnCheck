package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.EventStageStatus
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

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
)

@HiltViewModel
class EventStageFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: EventRepository,
    ) : ViewModel() {
        private val seriesId: String = requireNotNull(savedStateHandle["seriesId"])
        private val stageId: String? = savedStateHandle.get<String>("stageId")?.ifBlank { null }

        private val _state = MutableStateFlow(EventStageFormState(isEditing = stageId != null))
        val state = _state.asStateFlow()

        init {
            viewModelScope.launch {
                try {
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    val existingId = stageId
                    if (existingId != null) {
                        val stage =
                            repository.observeStages(edition.id).first().find { it.id == existingId }
                                ?: throw IllegalArgumentException(STAGE_NOT_FOUND)
                        _state.update {
                            it.copy(
                                name = stage.name,
                                amount = MoneyFormatter.formatPlain(stage.plannedAmountCents),
                                dueOn = stage.dueAt.toLocalDate(),
                                status = stage.status,
                                isLoading = false,
                            )
                        }
                    } else {
                        _state.update { it.copy(isLoading = false) }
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

        fun save() {
            if (_state.value.isSubmitting || _state.value.isLoading) return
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
                    val existingId = stageId
                    if (existingId == null) {
                        repository.saveStage(
                            EventStage(
                                editionId = edition.id,
                                name = name,
                                plannedAmountCents = amountCents,
                                dueAt = dueOn.endOfDayMillis(),
                                status = EventStageStatus.PLANEJADA,
                            ),
                        )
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
                            ),
                        )
                    }
                    _state.update { it.copy(saved = true) }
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

        private suspend fun currentEdition() =
            repository.observeEditions(seriesId).first().current()
                ?: throw IllegalArgumentException(EDITION_NOT_FOUND)

        private companion object {
            const val MISSING_DUE = "Informe o prazo da etapa."
            const val AMOUNT = "Informe o valor previsto da etapa."
            const val STAGE_NOT_FOUND = "Etapa não encontrada."
            const val EDITION_NOT_FOUND = "Edição não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar a etapa."
            const val SAVE_ERROR = "Não foi possível salvar a etapa."
        }
    }
