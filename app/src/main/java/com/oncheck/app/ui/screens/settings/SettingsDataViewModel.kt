package com.oncheck.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCsvExporter
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.repository.CsvWriter
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsDataContent(
    val expenses: List<Expense>,
    val syncSnapshot: SyncSnapshot,
    val clearing: Boolean,
) {
    val canExport: Boolean
        get() = expenses.isNotEmpty()
}

@HiltViewModel
class SettingsDataViewModel
    @Inject
    constructor(
        private val repository: ExpenseRepository,
        private val csvWriter: CsvWriter,
        private val syncRepository: SyncRepository,
    ) : ViewModel() {
        private val clearing = MutableStateFlow(false)
        private val _exportState = MutableStateFlow<UiState<Unit>?>(null)
        private val _clearState = MutableStateFlow<UiState<Unit>?>(null)
        private val _syncError = MutableStateFlow<String?>(null)

        val exportState: StateFlow<UiState<Unit>?> = _exportState.asStateFlow()
        val clearState: StateFlow<UiState<Unit>?> = _clearState.asStateFlow()
        val syncError: StateFlow<String?> = _syncError.asStateFlow()

        val uiState: StateFlow<UiState<SettingsDataContent>> =
            combine(
                repository.observeExpenses(),
                syncRepository.observeStatus(),
                clearing,
            ) { expenses, sync, isClearing ->
                UiState.Success(
                    SettingsDataContent(
                        expenses = expenses,
                        syncSnapshot = sync,
                        clearing = isClearing,
                    ),
                ) as UiState<SettingsDataContent>
            }.catch { exception ->
                if (exception is CancellationException) throw exception
                emit(UiState.Error(exception.message ?: "Não foi possível carregar os dados."))
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        fun exportCsv(destinationUri: String) {
            if (_exportState.value == UiState.Loading) return
            _exportState.value = UiState.Loading
            viewModelScope.launch {
                try {
                    val current = uiState.first { it !is UiState.Loading }
                    val expenses = (current as? UiState.Success)?.data?.expenses
                    if (expenses == null) {
                        _exportState.value = UiState.Error("Não foi possível exportar o arquivo CSV.")
                        return@launch
                    }
                    val csv = ExpenseCsvExporter.export(expenses.sortedByDescending { it.date })
                    csvWriter.write(destinationUri, csv)
                    _exportState.value = UiState.Success(Unit)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    _exportState.value = UiState.Error("Não foi possível exportar o arquivo CSV.")
                }
            }
        }

        fun clearLocalData() {
            if (clearing.value) return
            clearing.value = true
            viewModelScope.launch {
                try {
                    syncRepository.clearLocalData()
                    _clearState.value = UiState.Success(Unit)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    _clearState.value = UiState.Error("Não foi possível apagar os dados deste aparelho.")
                } finally {
                    clearing.value = false
                }
            }
        }

        fun syncNow() {
            viewModelScope.launch {
                try {
                    _syncError.value = null
                    syncRepository.syncNow()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    _syncError.value = "Não foi possível sincronizar."
                }
            }
        }

        fun consumeExportState() {
            _exportState.value = null
        }

        fun consumeClearState() {
            _clearState.value = null
        }
    }
