package com.oncheck.app.ui.screens.scanner

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.data.remote.toReceiptError
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.ReceiptError
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ScannerViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val receiptAnalyzer: ReceiptAnalyzer,
        private val repository: ExpenseRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<UiState<ExtractedReceiptData>?>(null)
        val uiState = _uiState.asStateFlow()

        fun analyzeReceipt(bitmap: Bitmap) {
            viewModelScope.launch {
                _uiState.value = UiState.Loading
                try {
                    val categories =
                        repository
                            .observeCategories()
                            .first()
                            .ifEmpty { ExpenseCategory.DEFAULT_CATEGORIES }
                    receiptAnalyzer
                        .analyzeReceipt(bitmap, categories)
                        .onSuccess { _uiState.value = UiState.Success(it) }
                        .onFailure { _uiState.value = UiState.Error(it.toReceiptErrorMessage()) }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _uiState.value = UiState.Error(exception.toReceiptErrorMessage())
                }
            }
        }

        fun retry() {
            _uiState.value = null
        }

        fun consumeResult() {
            _uiState.value = null
        }

        fun showError(message: String) {
            _uiState.value = UiState.Error(message)
        }

        private fun Throwable.toReceiptErrorMessage(): String =
            context.getString(
                when (toReceiptError()) {
                    ReceiptError.SEM_CONEXAO -> R.string.receipt_error_no_connection
                    ReceiptError.LIMITE_DE_USO -> R.string.receipt_error_quota_exceeded
                    ReceiptError.CONTEUDO_BLOQUEADO -> R.string.receipt_error_blocked_content
                    ReceiptError.TEMPO_ESGOTADO -> R.string.receipt_error_timeout
                    ReceiptError.DESCONHECIDO -> R.string.receipt_error_unknown
                },
            )
    }
