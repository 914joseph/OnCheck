package com.oncheck.app.ui.screens.review

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.domain.location.ExpenseLocationController
import com.oncheck.app.domain.location.LocationEvent
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseSource
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.LocationProvider
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.screens.eventos.OpenPersonalEvent
import com.oncheck.app.ui.screens.eventos.observeOpenPersonalEvents
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

data class ReviewEventLinkState(
    val events: List<OpenPersonalEvent> = emptyList(),
    val stages: List<EventStage> = emptyList(),
    val selectedEditionId: String? = null,
    val selectedStageId: String? = null,
)

@HiltViewModel
class ReviewExpenseViewModel
    @Inject
    constructor(
        private val repository: ExpenseRepository,
        private val events: EventRepository,
        private val photoStore: ReceiptPhotoStore,
        private val locationProvider: LocationProvider,
        private val addressSearch: AddressSearch,
    ) : ViewModel() {
        private val _formState = MutableStateFlow(ExpenseFormState())
        val formState = _formState.asStateFlow()

        private val _uiState = MutableStateFlow<UiState<Boolean>>(UiState.Success(false))
        val uiState = _uiState.asStateFlow()

        private val _eventLink = MutableStateFlow(ReviewEventLinkState())
        val eventLink = _eventLink.asStateFlow()

        private val locationController =
            ExpenseLocationController(viewModelScope, locationProvider, addressSearch)
        val locationState = locationController.state

        val categories =
            repository
                .observeCategories()
                .catch { exception ->
                    _uiState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível carregar as categorias.",
                        )
                    emit(emptyList())
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExpenseCategory.DEFAULT_CATEGORIES)

        private var initializedFromReceipt = false
        private var savedExpenseId: String? = null
        private var stagesJob: Job? = null

        init {
            viewModelScope.launch {
                categories.collect { availableCategories ->
                    if (availableCategories.isEmpty()) return@collect
                    val current = _formState.value
                    val selected =
                        availableCategories.firstOrNull { it.id == current.category.id }
                            ?: availableCategories.firstOrNull { it.id == ExpenseCategory.OUTROS.id }
                            ?: availableCategories.first()
                    if (selected != current.category) _formState.value = current.copy(category = selected)
                }
            }
            viewModelScope.launch {
                events
                    .observeOpenPersonalEvents()
                    .catch { emit(emptyList()) }
                    .collect { open ->
                        _eventLink.update { current ->
                            val selectedStillOpen = open.any { it.editionId == current.selectedEditionId }
                            if (selectedStillOpen) {
                                current.copy(events = open)
                            } else {
                                current.copy(
                                    events = open,
                                    stages = emptyList(),
                                    selectedEditionId = null,
                                    selectedStageId = null,
                                )
                            }
                        }
                    }
            }
        }

        fun initialize(receipt: ExtractedReceiptData?) {
            if (receipt == null || initializedFromReceipt) return
            initializedFromReceipt = true
            viewModelScope.launch {
                try {
                    val availableCategories = repository.observeCategories().first()
                    val category =
                        availableCategories.firstOrNull { it.id == receipt.category.id }
                            ?: availableCategories.firstOrNull { it.id == ExpenseCategory.OUTROS.id }
                            ?: availableCategories.firstOrNull()
                            ?: receipt.category
                    _formState.value =
                        ExpenseFormState(
                            merchantName = receipt.merchantName,
                            amount = MoneyFormatter.formatPlain(receipt.amountCents),
                            date =
                                Instant
                                    .ofEpochMilli(receipt.date)
                                    .atZone(ZoneId.systemDefault())
                                    .toLocalDate()
                                    .toString(),
                            category = category,
                            receiptImagePath = receipt.imagePath,
                            items = receipt.items,
                        )
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _uiState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível carregar as categorias.",
                        )
                }
            }
        }

        fun updateForm(form: ExpenseFormState) {
            _formState.value = form
        }

        fun onLocationEvent(event: LocationEvent) =
            locationController.onEvent(event) { location ->
                _formState.value = _formState.value.withResolvedLocation(location)
            }

        fun selectEvent(editionId: String?) {
            stagesJob?.cancel()
            _eventLink.update {
                it.copy(
                    selectedEditionId = editionId,
                    selectedStageId = null,
                    stages = emptyList(),
                )
            }
            if (editionId == null) return
            stagesJob =
                viewModelScope.launch {
                    events
                        .observeStages(editionId)
                        .catch { emit(emptyList()) }
                        .collect { stages ->
                            _eventLink.update { current ->
                                val stageStillThere = stages.any { it.id == current.selectedStageId }
                                current.copy(
                                    stages = stages,
                                    selectedStageId = current.selectedStageId.takeIf { stageStillThere },
                                )
                            }
                        }
                }
        }

        fun selectStage(stageId: String?) {
            _eventLink.update { it.copy(selectedStageId = stageId) }
        }

        fun saveExpense() {
            val form = _formState.value
            val validatedForm =
                when (val result = ExpenseFormValidator.validate(form)) {
                    is ExpenseFormResult.Invalid -> {
                        _uiState.value = UiState.Error(result.message)
                        return
                    }
                    is ExpenseFormResult.Valid -> result
                }

            if (_uiState.value == UiState.Loading) return
            _uiState.value = UiState.Loading
            viewModelScope.launch {
                try {
                    val expenseId = savedExpenseId ?: persistExpense(validatedForm, form.receiptImagePath)
                    val editionId = _eventLink.value.selectedEditionId
                    if (editionId != null) {
                        events.linkExpense(
                            expenseId = expenseId,
                            editionId = editionId,
                            stageId = _eventLink.value.selectedStageId,
                            amountCents = validatedForm.amountCents,
                        )
                    }
                    _uiState.value = UiState.Success(true)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _uiState.value = UiState.Error(exception.message ?: "Não foi possível salvar a despesa.")
                }
            }
        }

        private suspend fun persistExpense(
            validatedForm: ExpenseFormResult.Valid,
            receiptImagePath: String?,
        ): String {
            val expense =
                Expense(
                    merchantName = validatedForm.merchantName,
                    amountCents = validatedForm.amountCents,
                    date = validatedForm.date,
                    category = validatedForm.category,
                    notes = validatedForm.notes,
                    source = if (initializedFromReceipt) ExpenseSource.SCANNED else ExpenseSource.MANUAL,
                    items = validatedForm.items,
                    location = validatedForm.location,
                )
            repository.saveExpense(expense)
            savedExpenseId = expense.id
            receiptImagePath?.let { imagePath ->
                runCatching {
                    val savedPath = photoStore.save(imagePath, expense.id)
                    repository.updateReceiptPhoto(expense.id, savedPath)
                }.onFailure { exception ->
                    Log.e(TAG, "Não foi possível guardar a foto do recibo.", exception)
                }
            }
            return expense.id
        }

        private companion object {
            const val TAG = "ReviewExpenseViewModel"
        }
    }
