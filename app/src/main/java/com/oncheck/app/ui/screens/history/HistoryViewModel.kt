package com.oncheck.app.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseHistory
import com.oncheck.app.domain.model.ExpenseHistoryItem
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        private val repository: ExpenseRepository,
    ) : ViewModel() {
        private val searchQuery = MutableStateFlow("")
        val searchText = searchQuery.asStateFlow()

        private val selectedCategoryId = MutableStateFlow<String?>(null)
        val selectedCategoryIdState = selectedCategoryId.asStateFlow()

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
            combine(debouncedQuery, selectedCategoryId) { query, categoryId ->
                ExpenseFilter(query = query, categoryId = categoryId)
            }.flatMapLatest { filter ->
                repository.observeExpenses(filter).map<List<Expense>, List<ExpenseHistoryItem>> { expenses ->
                    ExpenseHistory.build(expenses)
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

        private companion object {
            const val SEARCH_DEBOUNCE_MILLIS = 300L
        }
    }
