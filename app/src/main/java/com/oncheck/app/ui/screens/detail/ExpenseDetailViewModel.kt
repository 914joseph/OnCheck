package com.oncheck.app.ui.screens.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.ActiveExpenseShare
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseShareCard
import com.oncheck.app.domain.repository.ExpenseImageShareStore
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.ExpenseShareRepository
import com.oncheck.app.domain.repository.MapOpenResult
import com.oncheck.app.domain.repository.MapOpener
import com.oncheck.app.domain.repository.SessionManager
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

data class ExpenseShareDialogState(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val share: ActiveExpenseShare? = null,
    val message: String? = null,
    val error: String? = null,
)

data class ExpenseShareMenuState(
    val visible: Boolean = false,
    val hasPhoto: Boolean = false,
    val loading: Boolean = false,
    val pendingImagePath: String? = null,
    val error: String? = null,
)

@HiltViewModel
class ExpenseDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: ExpenseRepository,
        private val mapOpener: MapOpener,
        private val sessionManager: SessionManager,
        private val shares: ExpenseShareRepository,
        private val imageShareStore: ExpenseImageShareStore,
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

        private val _shareDialog = MutableStateFlow(ExpenseShareDialogState())
        val shareDialog = _shareDialog.asStateFlow()

        private val _shareMenu = MutableStateFlow(ExpenseShareMenuState())
        val shareMenu = _shareMenu.asStateFlow()

        init {
            viewModelScope.launch {
                try {
                    imageShareStore.clearStale()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // A limpeza do cache não impede abrir o detalhe.
                }
            }
        }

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

        fun openShare() {
            val expense = (uiState.value as? UiState.Success)?.data ?: return
            _shareMenu.value =
                ExpenseShareMenuState(
                    visible = true,
                    hasPhoto = !expense.receiptPhotoPath.isNullOrBlank(),
                )
        }

        fun shareCard() {
            val expense = (uiState.value as? UiState.Success)?.data ?: return
            prepareImageShare("Não foi possível compartilhar o cartão.") {
                imageShareStore.prepareCard(ExpenseShareCard.from(expense))
            }
        }

        fun sharePhoto() {
            val photoPath = (uiState.value as? UiState.Success)?.data?.receiptPhotoPath
            if (photoPath.isNullOrBlank()) {
                _shareMenu.value =
                    _shareMenu.value.copy(
                        visible = true,
                        error = "Não foi possível compartilhar a foto.",
                    )
                return
            }
            prepareImageShare("Não foi possível compartilhar a foto.") {
                imageShareStore.preparePhoto(photoPath)
            }
        }

        fun consumeImageShare() {
            _shareMenu.value = ExpenseShareMenuState()
        }

        fun reportImageShareError(message: String) {
            _shareMenu.value =
                _shareMenu.value.copy(
                    visible = true,
                    loading = false,
                    pendingImagePath = null,
                    error = message,
                )
        }

        fun dismissShareMenu() {
            if (_shareMenu.value.loading) return
            _shareMenu.value = ExpenseShareMenuState()
        }

        fun openLinkShare() {
            _shareMenu.value = ExpenseShareMenuState()
            if (sessionManager.currentUserId() == null) {
                _shareDialog.value =
                    ExpenseShareDialogState(
                        visible = true,
                        message = "Entre para compartilhar esta nota.",
                    )
                return
            }
            viewModelScope.launch {
                _shareDialog.value = ExpenseShareDialogState(visible = true, loading = true)
                try {
                    val current = shares.currentShare(expenseId)
                    _shareDialog.value = ExpenseShareDialogState(visible = true, share = current)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _shareDialog.value =
                        ExpenseShareDialogState(
                            visible = true,
                            error = exception.message ?: "Não foi possível criar o link.",
                        )
                }
            }
        }

        fun createShare() {
            if (_shareDialog.value.loading) return
            viewModelScope.launch {
                _shareDialog.value = _shareDialog.value.copy(loading = true, error = null)
                try {
                    val created = shares.createShare(expenseId)
                    _shareDialog.value = ExpenseShareDialogState(visible = true, share = created)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _shareDialog.value =
                        _shareDialog.value.copy(
                            loading = false,
                            error = exception.message ?: "Não foi possível criar o link.",
                        )
                }
            }
        }

        fun revokeShare() {
            if (_shareDialog.value.loading) return
            viewModelScope.launch {
                _shareDialog.value = _shareDialog.value.copy(loading = true, error = null)
                try {
                    shares.revokeShare(expenseId)
                    _shareDialog.value = ExpenseShareDialogState(visible = true)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _shareDialog.value =
                        _shareDialog.value.copy(
                            loading = false,
                            error = exception.message ?: "Não foi possível revogar o link.",
                        )
                }
            }
        }

        fun dismissShare() {
            if (_shareDialog.value.loading) return
            _shareDialog.value = ExpenseShareDialogState()
        }

        private fun prepareImageShare(
            fallbackMessage: String,
            prepare: suspend () -> String,
        ) {
            if (_shareMenu.value.loading) return
            viewModelScope.launch {
                _shareMenu.value = _shareMenu.value.copy(visible = true, loading = true, error = null)
                try {
                    val path = prepare()
                    _shareMenu.value =
                        _shareMenu.value.copy(
                            loading = false,
                            pendingImagePath = path,
                        )
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _shareMenu.value =
                        _shareMenu.value.copy(
                            loading = false,
                            pendingImagePath = null,
                            error = exception.message ?: fallbackMessage,
                        )
                }
            }
        }
    }
