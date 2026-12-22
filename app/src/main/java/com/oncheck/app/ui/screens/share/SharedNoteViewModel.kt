package com.oncheck.app.ui.screens.share

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.ExpenseShareClosedReason
import com.oncheck.app.domain.model.ExpenseShareLookup
import com.oncheck.app.domain.model.ExpenseShareSnapshot
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.ExpenseShareRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class SharedNoteContent(
    val snapshot: ExpenseShareSnapshot,
    val expiresAt: Long,
    val photoPath: String? = null,
    val photoError: String? = null,
)

@HiltViewModel
class SharedNoteViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        private val shares: ExpenseShareRepository,
        sessionManager: SessionManager,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        private val token: String = savedStateHandle["token"] ?: ""
        private val invalid: Boolean = savedStateHandle["invalid"] ?: false

        private val _uiState = MutableStateFlow<UiState<SharedNoteContent>>(UiState.Loading)
        val uiState = _uiState.asStateFlow()

        private val _importState = MutableStateFlow<UiState<String>?>(null)
        val importState = _importState.asStateFlow()

        val signedIn: StateFlow<Boolean> =
            sessionManager.session
                .map { it is Session.Authenticated }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

        val importedExpenseId: String?
            get() = savedStateHandle[IMPORTED_ID_KEY]

        init {
            val alreadyImported = savedStateHandle.get<String>(IMPORTED_ID_KEY)
            if (alreadyImported != null) {
                _importState.value = UiState.Success(alreadyImported)
            }
            load()
        }

        fun load() {
            viewModelScope.launch {
                _uiState.value = UiState.Loading
                if (invalid || token.isBlank()) {
                    _uiState.value = UiState.Error("Este link não é válido.")
                    return@launch
                }
                try {
                    when (val lookup = shares.resolveShare(token)) {
                        is ExpenseShareLookup.Open -> {
                            var photoPath: String? = null
                            var photoError: String? = null
                            if (lookup.snapshot.hasPhoto) {
                                try {
                                    photoPath = cachePhoto(shares.downloadSharedPhoto(token))
                                } catch (exception: CancellationException) {
                                    throw exception
                                } catch (ignored: Exception) {
                                    photoError = "Não foi possível carregar a foto."
                                }
                            }
                            _uiState.value =
                                UiState.Success(
                                    SharedNoteContent(
                                        snapshot = lookup.snapshot,
                                        expiresAt = lookup.expiresAt,
                                        photoPath = photoPath,
                                        photoError = photoError,
                                    ),
                                )
                        }
                        is ExpenseShareLookup.Closed ->
                            _uiState.value = UiState.Error(closedMessage(lookup.reason))
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _uiState.value =
                        UiState.Error(exception.message ?: "Não foi possível abrir a nota compartilhada.")
                }
            }
        }

        fun importNote() {
            if (_importState.value == UiState.Loading) return
            val alreadyImported = savedStateHandle.get<String>(IMPORTED_ID_KEY)
            if (alreadyImported != null) {
                _importState.value = UiState.Success(alreadyImported)
                return
            }
            viewModelScope.launch {
                _importState.value = UiState.Loading
                try {
                    val id = shares.importShare(token)
                    savedStateHandle[IMPORTED_ID_KEY] = id
                    _importState.value = UiState.Success(id)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _importState.value =
                        UiState.Error(exception.message ?: "Não foi possível importar a nota.")
                }
            }
        }

        private suspend fun cachePhoto(bytes: ByteArray): String =
            withContext(Dispatchers.IO) {
                val file = File(context.cacheDir, "shared-note.jpg")
                file.writeBytes(bytes)
                file.path
            }

        private fun closedMessage(reason: ExpenseShareClosedReason): String =
            when (reason) {
                ExpenseShareClosedReason.EXPIRED -> "Este link expirou."
                ExpenseShareClosedReason.REVOKED -> "Este link foi revogado."
                ExpenseShareClosedReason.NOT_FOUND -> "Este link não é válido."
            }

        companion object {
            const val IMPORTED_ID_KEY = "importedExpenseId"
        }
    }
