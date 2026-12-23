package com.oncheck.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.CategoryTotal
import com.oncheck.app.domain.model.DashboardCalculator
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.MonthSummary
import com.oncheck.app.domain.model.MonthlyCategoryLimit
import com.oncheck.app.domain.model.MonthlyLimitRules
import com.oncheck.app.domain.model.MonthlyLimitWarning
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.MonthlyLimitRepository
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

data class MonthlyLimitRow(
    val id: String,
    val category: ExpenseCategory,
    val amountCents: Long,
    val spentCents: Long,
    val overageCents: Long,
)

data class HomeContent(
    val summary: MonthSummary,
    val categoryTotals: List<CategoryTotal>,
    val monthlyLimits: List<MonthlyLimitRow>,
    val monthlyLimitWarnings: List<MonthlyLimitWarning>,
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
        private val monthlyLimits: MonthlyLimitRepository,
    ) : ViewModel() {
        private val selectedCategoryId = MutableStateFlow<String?>(null)
        val selectedCategoryIdState = selectedCategoryId.asStateFlow()

        private val selectedMonth = MutableStateFlow(YearMonth.now())

        private val _categoryMutationState = MutableStateFlow<UiState<Unit>?>(null)
        val categoryMutationState = _categoryMutationState.asStateFlow()

        private val _monthlyLimitMutationState = MutableStateFlow<UiState<Unit>?>(null)
        val monthlyLimitMutationState = _monthlyLimitMutationState.asStateFlow()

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
            combine(
                repository.observeExpenses(),
                selectedCategoryId,
                selectedMonth,
                monthlyLimits.observeLimits(),
                categories,
            ) { expenses, categoryId, month, limits, availableCategories ->
                val monthExpenses = DashboardCalculator.expensesInMonth(expenses, month)
                val categoriesById = availableCategories.associateBy(ExpenseCategory::id)
                val rows =
                    limits.map { limit ->
                        val spent =
                            MonthlyLimitRules.spentCents(
                                expenses = expenses,
                                month = month,
                                categoryId = limit.categoryId,
                            )
                        MonthlyLimitRow(
                            id = limit.id,
                            category =
                                categoriesById[limit.categoryId]
                                    ?: ExpenseCategory(
                                        id = limit.categoryId,
                                        label = limit.categoryId,
                                        isDefault = false,
                                    ),
                            amountCents = limit.amountCents,
                            spentCents = spent,
                            overageCents = EventRules.ceilingOverage(spent, limit.amountCents),
                        )
                    }
                HomeContent(
                    summary = DashboardCalculator.summarize(expenses, month),
                    categoryTotals = DashboardCalculator.categoryTotals(expenses, month),
                    monthlyLimits = rows,
                    monthlyLimitWarnings = MonthlyLimitRules.warnings(limits, expenses, month),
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

        fun saveMonthlyLimit(
            categoryId: String,
            amount: String,
            existingId: String?,
        ) {
            if (_monthlyLimitMutationState.value == UiState.Loading) return
            _monthlyLimitMutationState.value = UiState.Loading
            viewModelScope.launch {
                try {
                    persistMonthlyLimit(categoryId, amount, existingId)
                    _monthlyLimitMutationState.value = UiState.Success(Unit)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _monthlyLimitMutationState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível salvar o limite mensal.",
                        )
                }
            }
        }

        fun deleteMonthlyLimit(id: String) {
            if (_monthlyLimitMutationState.value == UiState.Loading) return
            _monthlyLimitMutationState.value = UiState.Loading
            viewModelScope.launch {
                try {
                    monthlyLimits.delete(id)
                    _monthlyLimitMutationState.value = UiState.Success(Unit)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _monthlyLimitMutationState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível remover o limite mensal.",
                        )
                }
            }
        }

        fun consumeMonthlyLimitMutationState() {
            _monthlyLimitMutationState.value = null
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

        private suspend fun persistMonthlyLimit(
            categoryId: String,
            amount: String,
            existingId: String?,
        ) {
            if (amount.isBlank()) {
                if (existingId != null) {
                    monthlyLimits.delete(existingId)
                    return
                }
                throw IllegalArgumentException("Informe o valor do limite.")
            }
            val amountCents =
                MoneyFormatter.parseToCents(amount)
                    ?: throw IllegalArgumentException("Informe o valor do limite.")
            EventRules.requireNonNegative(amountCents)
            if (existingId == null) {
                monthlyLimits.save(categoryId, amountCents)
            } else {
                monthlyLimits.update(
                    MonthlyCategoryLimit(
                        id = existingId,
                        categoryId = categoryId,
                        amountCents = amountCents,
                    ),
                )
            }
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
