package com.oncheck.app.ui.screens.scanner

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.R
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.data.remote.toReceiptError
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.ReceiptError
import com.oncheck.app.domain.receipt.AnalysisStep
import com.oncheck.app.domain.receipt.ExtractionMode
import com.oncheck.app.domain.receipt.OfflineReceiptAnalysisException
import com.oncheck.app.domain.receipt.ReceiptAnalysisCoordinator
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
        private val analysisCoordinator: ReceiptAnalysisCoordinator,
        private val debugExtractionMode: DebugExtractionMode,
        private val repository: ExpenseRepository,
        private val photoStore: ReceiptPhotoStore,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<UiState<ExtractedReceiptData>?>(null)
        val uiState = _uiState.asStateFlow()
        private val _analysisStep = MutableStateFlow<AnalysisStep?>(null)
        val analysisStep = _analysisStep.asStateFlow()

        init {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { photoStore.clearStaleCache() }
                    .onFailure { Log.e(TAG, "Não foi possível limpar o cache das fotos antigas.", it) }
            }
        }

        val canChangeExtractionMode: Boolean
            get() = debugExtractionMode.isEnabled

        fun advanceExtractionMode() = debugExtractionMode.advance()

        fun analyzeReceipt(
            bitmap: Bitmap,
            imagePath: String,
        ) {
            val extractionMode = debugExtractionMode.current
            viewModelScope.launch {
                _uiState.value = UiState.Loading
                _analysisStep.value =
                    if (extractionMode == ExtractionMode.IMAGE_ONLY) {
                        AnalysisStep.INTERPRETING
                    } else {
                        AnalysisStep.READING_TEXT
                    }
                try {
                    val categories =
                        repository
                            .observeCategories()
                            .first()
                            .ifEmpty { ExpenseCategory.DEFAULT_CATEGORIES }
                    analysisCoordinator
                        .analyze(
                            bitmap = bitmap,
                            categories = categories,
                            mode = extractionMode,
                            onStep = { _analysisStep.value = it },
                        ).onSuccess { _uiState.value = UiState.Success(it.copy(imagePath = imagePath)) }
                        .onFailure {
                            if (it is CancellationException) throw it
                            _uiState.value = UiState.Error(it.toReceiptErrorMessage())
                        }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _uiState.value = UiState.Error(exception.toReceiptErrorMessage())
                } finally {
                    _analysisStep.value = null
                }
            }
        }

        fun retry() {
            _analysisStep.value = null
            _uiState.value = null
        }

        fun consumeResult() {
            _analysisStep.value = null
            _uiState.value = null
        }

        fun showError(message: String) {
            _analysisStep.value = null
            _uiState.value = UiState.Error(message)
        }

        private fun Throwable.toReceiptErrorMessage(): String =
            if (this is OfflineReceiptAnalysisException) {
                context.getString(R.string.scanner_offline_analysis_failed)
            } else {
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

        private companion object {
            const val TAG = "ScannerViewModel"
        }
    }
