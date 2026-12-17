package com.oncheck.app.ui.screens.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TrashViewModel
    @Inject
    constructor(
        private val repository: ExpenseRepository,
    ) : ViewModel() {
        private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
        val selectedIds = _selectedIds.asStateFlow()

        private val _purgeState = MutableStateFlow<UiState<Unit>?>(null)
        val purgeState = _purgeState.asStateFlow()

        val uiState =
            repository
                .observeTrashed()
                .map<List<TrashedExpense>, UiState<List<TrashedExpense>>> { UiState.Success(it) }
                .catch { exception ->
                    if (exception is CancellationException) throw exception
                    emit(UiState.Error(exception.message ?: "Não foi possível carregar a lixeira."))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        init {
            viewModelScope.launch {
                try {
                    repository.purgeExpired()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // A lista continua. A exclusão manual mostra o erro dela.
                }
            }
            viewModelScope.launch {
                uiState.collect { state ->
                    val visible =
                        (state as? UiState.Success)?.data?.mapTo(mutableSetOf()) { it.expense.id } ?: return@collect
                    _selectedIds.update { selected -> selected.filterTo(mutableSetOf()) { it in visible } }
                }
            }
        }

        fun toggleSelection(id: String) {
            _selectedIds.update { selected -> if (id in selected) selected - id else selected + id }
        }

        fun clearSelection() {
            _selectedIds.value = emptySet()
        }

        fun purgeSelected() {
            if (_purgeState.value == UiState.Loading) return
            val visible = (uiState.value as? UiState.Success)?.data?.mapTo(mutableSetOf()) { it.expense.id } ?: return
            val ids = _selectedIds.value.filter { it in visible }
            _selectedIds.value = ids.toSet()
            if (ids.isEmpty()) return
            viewModelScope.launch {
                _purgeState.value = UiState.Loading
                try {
                    repository.purgeExpenses(ids)
                    clearSelection()
                    _purgeState.value = UiState.Success(Unit)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _purgeState.value =
                        UiState.Error(exception.message ?: "Não foi possível excluir permanentemente.")
                }
            }
        }

        fun consumePurgeState() {
            _purgeState.value = null
        }
    }
