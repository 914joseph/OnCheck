package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventLimit
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EventLimitsFormState(
    val ceiling: String = "",
    val goal: String = "",
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val saved: Boolean = false,
)

@HiltViewModel
class EventLimitsViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: EventRepository,
    ) : ViewModel() {
        private val seriesId: String = requireNotNull(savedStateHandle["seriesId"])

        private val _state = MutableStateFlow(EventLimitsFormState())
        val state = _state.asStateFlow()

        private var ceilingLimit: EventLimit? = null
        private var goalLimit: EventLimit? = null

        init {
            viewModelScope.launch {
                try {
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    val limits = repository.observeLimits(edition.id).first()
                    ceilingLimit = limits.eventLimit(EventLimitKind.TETO)
                    goalLimit = limits.eventLimit(EventLimitKind.META)
                    _state.update {
                        it.copy(
                            ceiling = ceilingLimit?.amountCents?.let(MoneyFormatter::formatPlain).orEmpty(),
                            goal = goalLimit?.amountCents?.let(MoneyFormatter::formatPlain).orEmpty(),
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

        fun onCeilingChange(value: String) {
            _state.update { it.copy(ceiling = maskedLimitInput(value), errorMessage = null) }
        }

        fun onGoalChange(value: String) {
            _state.update { it.copy(goal = maskedLimitInput(value), errorMessage = null) }
        }

        fun save() {
            if (_state.value.isSubmitting || _state.value.isLoading) return
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            viewModelScope.launch {
                try {
                    val current = _state.value
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    persistLimit(edition.id, EventLimitKind.TETO, ceilingLimit, current.ceiling)
                    persistLimit(edition.id, EventLimitKind.META, goalLimit, current.goal)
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

        private suspend fun persistLimit(
            editionId: String,
            kind: EventLimitKind,
            existing: EventLimit?,
            input: String,
        ) {
            if (input.isBlank()) {
                if (existing != null) repository.deleteLimit(existing.id)
                return
            }
            val amountCents =
                MoneyFormatter.parseToCents(input)
                    ?: throw IllegalArgumentException(AMOUNT)
            EventRules.requireNonNegative(amountCents)
            if (existing == null) {
                repository.saveLimit(editionId, kind, amountCents)
            } else {
                repository.updateLimit(existing.copy(amountCents = amountCents))
            }
        }

        private suspend fun currentEdition() =
            repository.observeEditions(seriesId).first().current()
                ?: throw IllegalArgumentException(EDITION_NOT_FOUND)

        private companion object {
            const val AMOUNT = "Informe o valor do limite."
            const val EDITION_NOT_FOUND = "Edição não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar os limites."
            const val SAVE_ERROR = "Não foi possível salvar os limites."
        }
    }

internal fun List<EventLimit>.eventLimit(kind: EventLimitKind): EventLimit? =
    firstOrNull { it.kind == kind && it.categoryId == null }
