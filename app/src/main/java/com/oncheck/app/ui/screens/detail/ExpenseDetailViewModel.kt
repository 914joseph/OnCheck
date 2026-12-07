package com.oncheck.app.ui.screens.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.MapOpenResult
import com.oncheck.app.domain.repository.MapOpener
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExpenseDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: ExpenseRepository,
        private val mapOpener: MapOpener,
    ) : ViewModel() {
        val expenseId: String = requireNotNull(savedStateHandle["id"])

        val uiState =
            repository
                .observeExpense(expenseId)
                .map<Expense?, UiState<Expense>> { expense ->
                    if (expense == null) {
                        UiState.Error("A despesa não existe mais.")
                    } else {
                        UiState.Success(expense)
                    }
                }.catch { exception ->
                    emit(UiState.Error(exception.message ?: "Não foi possível carregar a despesa."))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        private val _deleteState = MutableStateFlow<UiState<Boolean>>(UiState.Success(false))
        val deleteState = _deleteState.asStateFlow()

        private val _mapError = MutableStateFlow(false)
        val mapError = _mapError.asStateFlow()

        fun deleteExpense() {
            if (_deleteState.value == UiState.Loading) return
            viewModelScope.launch {
                _deleteState.value = UiState.Loading
                try {
                    repository.deleteExpense(expenseId)
                    _deleteState.value = UiState.Success(true)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _deleteState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível excluir a despesa.",
                        )
                }
            }
        }

        /** Abre o local no app de mapas. Sem coordenadas, não faz nada. */
        fun openMap() {
            _mapError.value = false
            val location = (uiState.value as? UiState.Success)?.data?.location ?: return
            if (location.point == null) return
            if (mapOpener.open(location) == MapOpenResult.NO_MAP_APP) {
                _mapError.value = true
            }
        }
    }
