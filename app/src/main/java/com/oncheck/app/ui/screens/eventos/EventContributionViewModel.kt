package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.data.local.ContributionPhotoStore
import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EventContributionFormState(
    val amount: String = "",
    val photoPath: String? = null,
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val saved: Boolean = false,
)

@HiltViewModel
class EventContributionViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: EventRepository,
        private val photoStore: ContributionPhotoStore,
    ) : ViewModel() {
        private val seriesId: String = requireNotNull(savedStateHandle["seriesId"])

        private val _state = MutableStateFlow(EventContributionFormState())
        val state = _state.asStateFlow()

        private var savedContribution: EventContribution? = null

        init {
            viewModelScope.launch {
                try {
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    _state.update { it.copy(isLoading = false) }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = exception.message ?: LOAD_ERROR,
                        )
                    }
                }
            }
        }

        fun onAmountChange(amount: String) {
            _state.update { it.copy(amount = maskedLimitInput(amount), errorMessage = null) }
        }

        fun onPhotoSelected(path: String) {
            _state.update { it.copy(photoPath = path, errorMessage = null) }
        }

        fun onPhotoRemoved() {
            _state.update { it.copy(photoPath = null, errorMessage = null) }
        }

        fun onPhotoError(message: String) {
            _state.update { it.copy(errorMessage = message) }
        }

        fun save() {
            if (_state.value.isSubmitting || _state.value.isLoading) return
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            viewModelScope.launch {
                try {
                    val current = _state.value
                    val amountCents =
                        MoneyFormatter.parseToCents(current.amount)
                            ?: throw IllegalArgumentException(AMOUNT)
                    EventRules.requireNonNegative(amountCents)
                    val edition = currentEdition()
                    EventRules.requireMutablePlan(edition.status)
                    val contribution =
                        savedContribution
                            ?: EventContribution(
                                editionId = edition.id,
                                amountCents = amountCents,
                            ).also { created ->
                                repository.saveContribution(created)
                                savedContribution = created
                            }
                    val sourcePath = current.photoPath
                    if (!sourcePath.isNullOrBlank()) {
                        val storedPath =
                            try {
                                photoStore.save(sourcePath, contribution.id)
                            } catch (exception: CancellationException) {
                                throw exception
                            } catch (_: Exception) {
                                throw IllegalArgumentException(PHOTO_ERROR)
                            }
                        repository.updateContribution(contribution.copy(photoPath = storedPath))
                    }
                    _state.update { it.copy(saved = true) }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: IllegalArgumentException) {
                    _state.update {
                        it.copy(errorMessage = exception.message ?: SAVE_ERROR)
                    }
                } catch (_: Exception) {
                    _state.update { it.copy(errorMessage = SAVE_ERROR) }
                } finally {
                    _state.update { it.copy(isSubmitting = false) }
                }
            }
        }

        private suspend fun currentEdition() =
            repository.observeEditions(seriesId).first().current()
                ?: throw IllegalArgumentException(EDITION_NOT_FOUND)

        private companion object {
            const val AMOUNT = "Informe o valor do aporte."
            const val PHOTO_ERROR = "Não foi possível guardar a foto do aporte."
            const val EDITION_NOT_FOUND = "Edição não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar o aporte."
            const val SAVE_ERROR = "Não foi possível salvar o aporte."
        }
    }
