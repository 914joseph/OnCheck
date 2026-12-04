package com.oncheck.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.CategoryTotal
import com.oncheck.app.domain.model.DashboardCalculator
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.MonthSummary
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

data class HomeContent(
    val summary: MonthSummary,
    val categoryTotals: List<CategoryTotal>,
    val canGoNextMonth: Boolean,
    val hasMonthExpenses: Boolean,
    val expenses: List<Expense>,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val repository: ExpenseRepository,
    ) : ViewModel() {
        private val selectedCategoryId = MutableStateFlow<String?>(null)
        val selectedCategoryIdState = selectedCategoryId.asStateFlow()

        private val selectedMonth = MutableStateFlow(YearMonth.now())

        private val _categoryMutationState = MutableStateFlow<UiState<Unit>?>(null)
        val categoryMutationState = _categoryMutationState.asStateFlow()

        private val _undoDeleteState = MutableStateFlow<UiState<Unit>?>(null)
        val undoDeleteState = _undoDeleteState.asStateFlow()

        val categories =
            repository
                .observeCategories()
                .catch { exception ->
                    _categoryMutationState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível carregar as categorias.",
                        )
                    emit(emptyList())
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val uiState =
            combine(repository.observeExpenses(), selectedCategoryId, selectedMonth) { expenses, categoryId, month ->
                val monthExpenses = DashboardCalculator.expensesInMonth(expenses, month)
                HomeContent(
                    summary = DashboardCalculator.summarize(expenses, month),
                    categoryTotals = DashboardCalculator.categoryTotals(expenses, month),
                    canGoNextMonth = month < YearMonth.now(),
                    hasMonthExpenses = monthExpenses.isNotEmpty(),
                    expenses = monthExpenses.filter { categoryId == null || it.category.id == categoryId },
                )
            }.map<HomeContent, UiState<HomeContent>> { UiState.Success(it) }
                .catch { emit(UiState.Error(it.message ?: "Não foi possível carregar as despesas.")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        init {
            viewModelScope.launch {
                categories.collect { availableCategories ->
                    val selectedId = selectedCategoryId.value
                    if (selectedId != null && availableCategories.none { it.id == selectedId }) {
                        selectedCategoryId.value = null
                    }
                }
            }
        }

        fun filterBy(category: ExpenseCategory?) {
            selectedCategoryId.value = category?.id
        }

        fun previousMonth() {
            selectedMonth.value = selectedMonth.value.minusMonths(1)
        }

        fun nextMonth() {
            if (selectedMonth.value < YearMonth.now()) {
                selectedMonth.value = selectedMonth.value.plusMonths(1)
            }
        }

        fun addCategory(label: String) = runCategoryMutation { repository.addCategory(label) }

        fun updateCategory(
            id: String,
            label: String,
        ) = runCategoryMutation { repository.updateCategory(id, label) }

        fun deleteCategory(id: String) = runCategoryMutation { repository.deleteCategory(id) }

        fun consumeCategoryMutationState() {
            _categoryMutationState.value = null
        }

        fun undoDelete(id: String) {
            if (_undoDeleteState.value == UiState.Loading) return
            viewModelScope.launch {
                _undoDeleteState.value = UiState.Loading
                try {
                    repository.restoreExpense(id)
                    _undoDeleteState.value = UiState.Success(Unit)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _undoDeleteState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível restaurar a despesa.",
                        )
                }
            }
        }

        fun consumeUndoDeleteState() {
            _undoDeleteState.value = null
        }

        private fun runCategoryMutation(action: suspend () -> Unit) {
            if (_categoryMutationState.value == UiState.Loading) return
            viewModelScope.launch {
                _categoryMutationState.value = UiState.Loading
                try {
                    action()
                    _categoryMutationState.value = UiState.Success(Unit)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _categoryMutationState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível atualizar as categorias.",
                        )
                }
            }
        }
    }
