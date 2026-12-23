package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.ExpenseRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EventCategoryLimitFormState(
    val categories: List<ExpenseCategory> = emptyList(),
    val selectedCategoryId: String? = null,
    val amount: String = "",
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val saved: Boolean = false,
)

@HiltViewModel
class EventCategoryLimitViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val events: EventRepository,
        expenses: ExpenseRepository,
    ) : ViewModel() {
        private val seriesId: String = requireNotNull(savedStateHandle["seriesId"])

        private val _state = MutableStateFlow(EventCategoryLimitFormState())
        val state = _state.asStateFlow()

        init {
            viewModelScope.launch {
                try {
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    val categories = expenses.observeCategories().first()
                    _state.update {
                        it.copy(
                            categories = categories,
                            selectedCategoryId = categories.firstOrNull()?.id,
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

        fun onCategoryChange(categoryId: String) {
            _state.update { it.copy(selectedCategoryId = categoryId, errorMessage = null) }
        }

        fun onAmountChange(amount: String) {
            _state.update { it.copy(amount = maskedLimitInput(amount), errorMessage = null) }
        }

        fun save() {
            if (_state.value.isSubmitting || _state.value.isLoading) return
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            viewModelScope.launch {
                try {
                    val current = _state.value
                    val categoryId =
                        current.selectedCategoryId?.ifBlank { null }
                            ?: throw IllegalArgumentException(CATEGORY)
                    val amountCents =
                        MoneyFormatter.parseToCents(current.amount)
                            ?: throw IllegalArgumentException(AMOUNT)
                    EventRules.requireNonNegative(amountCents)
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    events.saveLimit(
                        editionId = edition.id,
                        kind = EventLimitKind.TETO,
                        amountCents = amountCents,
                        categoryId = categoryId,
                    )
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
            events.observeEditions(seriesId).first().current()
                ?: throw IllegalArgumentException(EDITION_NOT_FOUND)

        private companion object {
            const val CATEGORY = "Informe a categoria do teto."
            const val AMOUNT = "Informe o valor do limite."
            const val EDITION_NOT_FOUND = "Edição não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar as categorias."
            const val SAVE_ERROR = "Não foi possível salvar o teto da categoria."
        }
    }
