package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class EventCreateState(
    val name: String = "",
    val startsOn: LocalDate? = LocalDate.now(),
    val endsOn: LocalDate? = LocalDate.now(),
    val recurrence: EventRecurrence = EventRecurrence.UNICA,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val createdSeriesId: String? = null,
)

@HiltViewModel
class EventCreateViewModel
    @Inject
    constructor(
        private val repository: EventRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(EventCreateState())
        val state = _state.asStateFlow()

        fun onNameChange(name: String) {
            _state.update { it.copy(name = name, errorMessage = null) }
        }

        fun onStartsOnChange(date: LocalDate) {
            _state.update { it.copy(startsOn = date, errorMessage = null) }
        }

        fun onEndsOnChange(date: LocalDate) {
            _state.update { it.copy(endsOn = date, errorMessage = null) }
        }

        fun onRecurrenceChange(recurrence: EventRecurrence) {
            _state.update { it.copy(recurrence = recurrence, errorMessage = null) }
        }

        fun save() {
            if (_state.value.isSubmitting) return
            _state.update { it.copy(isSubmitting = true, errorMessage = null) }
            viewModelScope.launch {
                try {
                    val current = _state.value
                    val startsOn = current.startsOn
                    val endsOn = current.endsOn
                    require(startsOn != null && endsOn != null) { MISSING_DATES }
                    val startsAt = startsOn.startOfDayMillis()
                    val endsAt = endsOn.endOfDayMillis()
                    EventRules.normalizeName(current.name)
                    EventRules.validateInterval(startsAt, endsAt)
                    val series =
                        repository.createPersonalSeries(
                            name = current.name,
                            recurrence = current.recurrence,
                            startsAt = startsAt,
                            endsAt = endsAt,
                        )
                    _state.update { it.copy(createdSeriesId = series.id) }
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

        private companion object {
            const val MISSING_DATES = "Informe o começo e o fim do evento."
            const val SAVE_ERROR = "Não foi possível salvar o evento."
        }
    }
