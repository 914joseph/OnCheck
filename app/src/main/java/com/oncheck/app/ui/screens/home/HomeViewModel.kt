package com.oncheck.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HomeContent(
    val monthTotal: Double,
    val expenses: List<Expense>,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    repository: ExpenseRepository,
) : ViewModel() {
    private val selectedCategory = MutableStateFlow<ExpenseCategory?>(null)
    val selectedCategoryState = selectedCategory.asStateFlow()

    val uiState = combine(repository.observeExpenses(), selectedCategory) { expenses, category ->
        val now = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val monthStart = now.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val nextMonthStart = now.plusMonths(1).withDayOfMonth(1)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        HomeContent(
            monthTotal = expenses.asSequence()
                .filter { it.date >= monthStart && it.date < nextMonthStart }
                .sumOf(Expense::amount),
            expenses = expenses.filter { category == null || it.category == category },
        )
    }
        .map<HomeContent, UiState<HomeContent>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.message ?: "Não foi possível carregar as despesas.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun filterBy(category: ExpenseCategory?) {
        selectedCategory.value = category
    }
}
