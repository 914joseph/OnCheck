package com.oncheck.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.CategoryTotal
import com.oncheck.app.domain.model.DashboardCalculator
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.MonthSummary
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
        private val syncRepository: SyncRepository,
    ) : ViewModel() {
        private val selectedCategoryId = MutableStateFlow<String?>(null)
        val selectedCategoryIdState = selectedCategoryId.asStateFlow()

        private val selectedMonth = MutableStateFlow(YearMonth.now())

        private val _categoryMutationState = MutableStateFlow<UiState<Unit>?>(null)
        val categoryMutationState = _categoryMutationState.asStateFlow()

        private val _undoDeleteState = MutableStateFlow<UiState<Unit>?>(null)
        val undoDeleteState = _undoDeleteState.asStateFlow()

        private val _selectedExpenseIds = MutableStateFlow<Set<String>>(emptySet())
        val selectedExpenseIds = _selectedExpenseIds.asStateFlow()

        private val _batchDeleteState = MutableStateFlow<UiState<List<String>>?>(null)
        val batchDeleteState = _batchDeleteState.asStateFlow()

        private val _batchRestoreError = MutableStateFlow<String?>(null)
        val batchRestoreError = _batchRestoreError.asStateFlow()

        val syncStatus =
            syncRepository
                .observeStatus()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncSnapshot.SignedOut)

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
                try {
                    repository.purgeExpired()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // A lixeira tenta de novo ao abrir e mostra o erro.
                }
            }
            viewModelScope.launch {
                categories.collect { availableCategories ->
                    val selectedId = selectedCategoryId.value
                    if (selectedId != null && availableCategories.none { it.id == selectedId }) {
                        selectedCategoryId.value = null
                    }
                }
            }
            viewModelScope.launch {
                uiState.collect { state ->
                    if (state is UiState.Success) {
                        val visibleIds = state.data.expenses.mapTo(mutableSetOf(), Expense::id)
                        _selectedExpenseIds.update { selected ->
                            selected.filterTo(mutableSetOf()) { it in visibleIds }
                        }
                    }
                }
            }
        }

        fun refresh() {
            viewModelScope.launch {
                try {
                    if (!syncRepository.observeStatus().first().signedIn) return@launch
                    syncRepository.syncNow()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // A falha fica em observeStatus; a lista local continua usável.
                }
            }
        }

        fun filterBy(category: ExpenseCategory?) {
            clearSelection()
            selectedCategoryId.value = category?.id
        }

        fun toggleSelection(id: String) {
            _selectedExpenseIds.update { selected ->
                if (id in selected) selected - id else selected + id
            }
        }

        fun selectAll() {
            val ids =
                (uiState.value as? UiState.Success)
                    ?.data
                    ?.expenses
                    ?.map { it.id }
                    ?.toSet()
                    .orEmpty()
            if (ids.isEmpty()) return
            _selectedExpenseIds.value = ids
        }

        fun clearSelection() {
            _selectedExpenseIds.value = emptySet()
        }

        fun deleteSelectedExpenses() {
            if (_batchDeleteState.value == UiState.Loading) return
            val visibleExpenses = (uiState.value as? UiState.Success)?.data?.expenses ?: return
            val visibleIds = visibleExpenses.mapTo(mutableSetOf(), Expense::id)
            val ids = _selectedExpenseIds.value.filter { it in visibleIds }
            _selectedExpenseIds.value = ids.toSet()
            if (ids.isEmpty()) return
            viewModelScope.launch {
                _batchDeleteState.value = UiState.Loading
                try {
                    repository.deleteExpenses(ids)
                    clearSelection()
                    _batchDeleteState.value = UiState.Success(ids)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _batchDeleteState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível excluir as despesas.",
                        )
                }
            }
        }

        fun restoreDeletedExpenses(ids: List<String>) {
            if (ids.isEmpty()) return
            _batchRestoreError.value = null
            viewModelScope.launch {
                try {
                    repository.restoreExpenses(ids)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _batchRestoreError.value =
                        exception.message ?: "Não foi possível restaurar as despesas."
                }
            }
        }

        fun consumeBatchDeleteState() {
            _batchDeleteState.value = null
        }

        fun consumeBatchRestoreError() {
            _batchRestoreError.value = null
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
