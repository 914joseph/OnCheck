package com.oncheck.app.ui.screens.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.location.ExpenseLocationController
import com.oncheck.app.domain.location.LocationEvent
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.LocationProvider
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class ExpenseEditViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: ExpenseRepository,
        private val locationProvider: LocationProvider,
        private val addressSearch: AddressSearch,
    ) : ViewModel() {
        private val expenseId: String = requireNotNull(savedStateHandle["id"])

        private val _formState = MutableStateFlow(ExpenseFormState())
        val formState = _formState.asStateFlow()

        private val _categories = MutableStateFlow<List<ExpenseCategory>>(emptyList())
        val categories = _categories.asStateFlow()

        private val _uiState = MutableStateFlow<UiState<Boolean>>(UiState.Loading)
        val uiState = _uiState.asStateFlow()

        private val _formLoaded = MutableStateFlow(false)
        val formLoaded = _formLoaded.asStateFlow()

        private val locationController =
            ExpenseLocationController(viewModelScope, locationProvider, addressSearch)
        val locationState = locationController.state

        init {
            viewModelScope.launch {
                try {
                    val expense =
                        repository.getExpense(expenseId)
                            ?: throw IllegalArgumentException("A despesa não existe mais.")
                    val availableCategories = repository.observeCategories().first()
                    _categories.value = availableCategories
                    val selectedCategory =
                        availableCategories.firstOrNull { it.id == expense.category.id }
                            ?: expense.category
                    _formState.value =
                        ExpenseFormState(
                            merchantName = expense.merchantName,
                            amount = MoneyFormatter.formatPlain(expense.amountCents),
                            date =
                                Instant
                                    .ofEpochMilli(expense.date)
                                    .atZone(ZoneId.systemDefault())
                                    .toLocalDate()
                                    .toString(),
                            category = selectedCategory,
                            notes = expense.notes.orEmpty(),
                            items = expense.items,
                            locationText = expense.location?.address.orEmpty(),
                            resolvedLocation = expense.location,
                        )
                    _formLoaded.value = true
                    _uiState.value = UiState.Success(false)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _uiState.value =
                        UiState.Error(
                            exception.message ?: "Não foi possível carregar a despesa.",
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

        fun save() {
            if (_uiState.value == UiState.Loading) return
            val validatedForm =
                when (val result = ExpenseFormValidator.validate(_formState.value)) {
                    is ExpenseFormResult.Invalid -> {
                        _uiState.value = UiState.Error(result.message)
                        return
                    }
                    is ExpenseFormResult.Valid -> result
                }
            _uiState.value = UiState.Loading
            viewModelScope.launch {
                try {
                    repository.updateExpense(
                        Expense(
                            id = expenseId,
                            merchantName = validatedForm.merchantName,
                            amountCents = validatedForm.amountCents,
                            date = validatedForm.date,
                            category = validatedForm.category,
                            notes = validatedForm.notes,
                            items = validatedForm.items,
                            location = validatedForm.location,
                        ),
                    )
                    _uiState.value = UiState.Success(true)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _uiState.value = UiState.Error(exception.message ?: "Não foi possível salvar a despesa.")
                }
            }
        }
    }
