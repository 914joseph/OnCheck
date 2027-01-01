package com.oncheck.app.ui.screens.review

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.domain.location.ExpenseLocationController
import com.oncheck.app.domain.location.LocationEvent
import com.oncheck.app.domain.model.EventCeilingWarning
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseSource
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.MonthlyLimitRules
import com.oncheck.app.domain.model.MonthlyLimitWarning
import com.oncheck.app.domain.model.OpenEvent
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.LocationProvider
import com.oncheck.app.domain.repository.MonthlyLimitRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class ReviewEventLinkState(
    val events: List<OpenEvent> = emptyList(),
    val stages: List<EventStage> = emptyList(),
    val selectedEditionId: String? = null,
    val selectedStageId: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReviewExpenseViewModel
    @Inject
    constructor(
        private val repository: ExpenseRepository,
        private val events: EventRepository,
        private val monthlyLimits: MonthlyLimitRepository,
        private val photoStore: ReceiptPhotoStore,
        private val locationProvider: LocationProvider,
        private val addressSearch: AddressSearch,
        private val sessionManager: SessionManager,
    ) : ViewModel() {
        private val _formState = MutableStateFlow(ExpenseFormState())
        val formState = _formState.asStateFlow()

        private val _uiState = MutableStateFlow<UiState<Boolean>>(UiState.Success(false))
        val uiState = _uiState.asStateFlow()

        private val _eventLink = MutableStateFlow(ReviewEventLinkState())
        val eventLink = _eventLink.asStateFlow()

        private val _ceilingWarnings = MutableStateFlow<List<EventCeilingWarning>>(emptyList())
        val ceilingWarnings = _ceilingWarnings.asStateFlow()

        private val _monthlyLimitWarnings = MutableStateFlow<List<MonthlyLimitWarning>>(emptyList())
        val monthlyLimitWarnings = _monthlyLimitWarnings.asStateFlow()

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
                // Com conta, entram também os eventos das famílias do usuário. Visitante vê só os pessoais.
                sessionManager.session
                    .flatMapLatest { session ->
                        events
                            .observeOpenEvents((session as? Session.Authenticated)?.userId)
                            .catch { emit(emptyList()) }
                    }.collect { open ->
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
                        refreshCeilingWarnings()
                    }
            }
            viewModelScope.launch {
                repository
                    .observeExpenses()
                    .catch { emit(emptyList()) }
                    .collect { refreshMonthlyLimitWarnings() }
            }
            viewModelScope.launch {
                monthlyLimits
                    .observeLimits()
                    .catch { emit(emptyList()) }
                    .collect { refreshMonthlyLimitWarnings() }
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
                    refreshCeilingWarnings()
                    refreshMonthlyLimitWarnings()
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
            refreshCeilingWarnings()
            refreshMonthlyLimitWarnings()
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
            if (editionId == null) {
                _ceilingWarnings.value = emptyList()
                return
            }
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
                            refreshCeilingWarnings()
                        }
                }
        }

        fun selectStage(stageId: String?) {
            _eventLink.update { it.copy(selectedStageId = stageId) }
        }

        private fun refreshMonthlyLimitWarnings() {
            viewModelScope.launch {
                try {
                    val form = _formState.value
                    val month =
                        runCatching { YearMonth.from(LocalDate.parse(form.date)) }.getOrNull()
                    if (month == null) {
                        _monthlyLimitWarnings.value = emptyList()
                        return@launch
                    }
                    val limits = monthlyLimits.observeLimits().first()
                    val expenses = repository.observeExpenses().first()
                    val amountCents = MoneyFormatter.parseToCents(form.amount)
                    val zone = ZoneId.systemDefault()
                    val pendingDate =
                        LocalDate
                            .parse(form.date)
                            .atStartOfDay(zone)
                            .toInstant()
                            .toEpochMilli()
                    val pending =
                        amountCents?.let { cents ->
                            Expense(
                                id = savedExpenseId ?: PENDING_EXPENSE_ID,
                                merchantName = form.merchantName.ifBlank { PENDING_EXPENSE_ID },
                                amountCents = cents,
                                date = pendingDate,
                                category = form.category,
                            )
                        }
                    _monthlyLimitWarnings.value =
                        MonthlyLimitRules.warnings(
                            limits = limits,
                            expenses = expenses,
                            month = month,
                            pendingExpense = pending,
                            zoneId = zone,
                        )
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    _monthlyLimitWarnings.value = emptyList()
                }
            }
        }

        private fun refreshCeilingWarnings() {
            val editionId = _eventLink.value.selectedEditionId
            if (editionId == null) {
                _ceilingWarnings.value = emptyList()
                return
            }
            viewModelScope.launch {
                try {
                    val form = _formState.value
                    val limits = events.observeLimits(editionId).first()
                    val linked = events.getLinkedExpenses(editionId)
                    val amountCents = MoneyFormatter.parseToCents(form.amount)
                    val pending =
                        amountCents?.let { cents ->
                            Expense(
                                id = savedExpenseId ?: PENDING_EXPENSE_ID,
                                merchantName = form.merchantName.ifBlank { PENDING_EXPENSE_ID },
                                amountCents = cents,
                                date = 0L,
                                category = form.category,
                            )
                        }
                    val alreadyLinked =
                        savedExpenseId != null && linked.any { expense -> expense.id == savedExpenseId }
                    _ceilingWarnings.value =
                        EventRules.ceilingWarnings(
                            limits,
                            linked,
                            pendingExpense = pending.takeUnless { alreadyLinked },
                        )
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    _ceilingWarnings.value = emptyList()
                }
            }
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
                            actorUserId = sessionManager.currentUserId(),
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
            const val PENDING_EXPENSE_ID = "pending"
        }
    }
