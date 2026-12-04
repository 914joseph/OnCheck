package com.oncheck.app.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseHistory
import com.oncheck.app.domain.model.ExpenseHistoryItem
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        repository: ExpenseRepository,
    ) : ViewModel() {
        val uiState =
            repository
                .observeExpenses()
                .map<List<Expense>, UiState<List<ExpenseHistoryItem>>> { expenses ->
                    UiState.Success(ExpenseHistory.build(expenses))
                }.catch { exception ->
                    emit(
                        UiState.Error(
                            exception.message ?: "Não foi possível carregar o histórico.",
                        ),
                    )
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)
    }
