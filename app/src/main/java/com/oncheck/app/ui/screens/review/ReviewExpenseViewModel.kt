package com.oncheck.app.ui.screens.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class ReviewFormState(
    val merchantName: String = "",
    val amount: String = "",
    val date: String = LocalDate.now().toString(),
    val category: ExpenseCategory = ExpenseCategory.OUTROS,
    val notes: String = "",
)

@HiltViewModel
class ReviewExpenseViewModel
    @Inject
    constructor(
        private val repository: ExpenseRepository,
    ) : ViewModel() {
        private val _formState = MutableStateFlow(ReviewFormState())
        val formState = _formState.asStateFlow()

        private val _uiState = MutableStateFlow<UiState<Boolean>>(UiState.Success(false))
        val uiState = _uiState.asStateFlow()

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
                        ReviewFormState(
                            merchantName = receipt.merchantName,
                            amount = MoneyFormatter.formatPlain(receipt.amountCents),
                            date =
                                Instant
                                    .ofEpochMilli(receipt.date)
                                    .atZone(ZoneId.systemDefault())
                                    .toLocalDate()
                                    .toString(),
                            category = category,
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

        fun updateForm(form: ReviewFormState) {
            _formState.value = form
        }

        fun saveExpense() {
            val form = _formState.value
            val amountCents = MoneyFormatter.parseToCents(form.amount)
            if (form.merchantName.isBlank()) {
                _uiState.value = UiState.Error("Informe o nome do estabelecimento.")
                return
            }
            if (amountCents == null) {
                _uiState.value = UiState.Error("Informe um valor válido.")
                return
            }
            val date =
                runCatching {
                    LocalDate
                        .parse(form.date)
                        .atStartOfDay(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()
                }.getOrNull()
            if (date == null) {
                _uiState.value = UiState.Error("Informe uma data válida no formato AAAA-MM-DD.")
                return
            }

            if (_uiState.value == UiState.Loading) return
            _uiState.value = UiState.Loading
            viewModelScope.launch {
                try {
                    repository.saveExpense(
                        Expense(
                            merchantName = form.merchantName.trim(),
                            amountCents = amountCents,
                            date = date,
                            category = form.category,
                            notes = form.notes.trim().ifEmpty { null },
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
