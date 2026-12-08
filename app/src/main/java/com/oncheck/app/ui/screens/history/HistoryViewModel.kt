package com.oncheck.app.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseHistory
import com.oncheck.app.domain.model.ExpenseHistoryItem
import com.oncheck.app.domain.model.ExpensePeriod
import com.oncheck.app.domain.model.ExpenseSort
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        private val repository: ExpenseRepository,
    ) : ViewModel() {
        private val searchQuery = MutableStateFlow("")
        private val selectedCategoryId = MutableStateFlow<String?>(null)
        private val selectedPeriod = MutableStateFlow<ExpensePeriod?>(null)
        private val selectedSort = MutableStateFlow(ExpenseSort.DATE_DESC)

        val filterState =
            combine(
                searchQuery,
                selectedCategoryId,
                selectedPeriod,
                selectedSort,
            ) { query, categoryId, period, sort ->
                ExpenseFilter(
                    query = query,
                    categoryId = categoryId,
                    period = period,
                    sort = sort,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExpenseFilter())

        val categories =
            repository
                .observeCategories()
                .catch { emit(emptyList()) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        private val debouncedQuery =
            searchQuery
                .debounce { query -> if (query.isBlank()) 0L else SEARCH_DEBOUNCE_MILLIS }
                .map(String::trim)
                .distinctUntilChanged()

        val uiState =
            combine(
                debouncedQuery,
                selectedCategoryId,
                selectedPeriod,
                selectedSort,
            ) { query, categoryId, period, sort ->
                ExpenseFilter(
                    query = query,
                    categoryId = categoryId,
                    period = period,
                    sort = sort,
                )
            }.flatMapLatest { filter ->
                repository.observeExpenses(filter).map<List<Expense>, List<ExpenseHistoryItem>> { expenses ->
                    ExpenseHistory.build(expenses, sort = filter.sort)
                }
            }.map<List<ExpenseHistoryItem>, UiState<List<ExpenseHistoryItem>>> { UiState.Success(it) }
                .catch { exception ->
                    emit(
                        UiState.Error(
                            exception.message ?: "Não foi possível carregar o histórico.",
                        ),
                    )
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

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

        fun updateSearchQuery(value: String) {
            searchQuery.value = value
        }

        fun clearSearch() {
            searchQuery.value = ""
        }

        fun selectCategory(category: ExpenseCategory?) {
            selectedCategoryId.value = category?.id
        }

        fun selectMonth(month: YearMonth) {
            selectedPeriod.value = ExpensePeriod.Month(month)
        }

        fun selectDateRange(
            start: LocalDate,
            end: LocalDate,
        ) {
            selectedPeriod.value = ExpensePeriod.DateRange(start, end)
        }

        fun clearPeriod() {
            selectedPeriod.value = null
        }

        fun setSort(sort: ExpenseSort) {
            selectedSort.value = sort
        }

        fun clearAllFilters() {
            searchQuery.value = ""
            selectedCategoryId.value = null
            selectedPeriod.value = null
            selectedSort.value = ExpenseSort.DATE_DESC
        }

        private companion object {
            const val SEARCH_DEBOUNCE_MILLIS = 300L
        }
    }
