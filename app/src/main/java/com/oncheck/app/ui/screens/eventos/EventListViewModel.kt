package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.EventEdition
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventSeries
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class EventListItem(
    val seriesId: String,
    val name: String,
    val startsAt: Long,
    val endsAt: Long,
    val status: EventEditionStatus,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EventListViewModel
    @Inject
    constructor(
        private val repository: EventRepository,
    ) : ViewModel() {
        val uiState: StateFlow<UiState<List<EventListItem>>> =
            repository
                .observePersonalSeries()
                .flatMapLatest { seriesList -> itemsOf(seriesList) }
                .map<List<EventListItem>, UiState<List<EventListItem>>> { UiState.Success(it) }
                .catch { exception ->
                    emit(UiState.Error(exception.message ?: LOAD_ERROR))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        private fun itemsOf(seriesList: List<EventSeries>) =
            if (seriesList.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    seriesList.map { series ->
                        repository.observeEditions(series.id).map { editions ->
                            editions.current()?.toItem(series)
                        }
                    },
                ) { items -> items.filterNotNull() }
            }

        private companion object {
            const val LOAD_ERROR = "Não foi possível carregar os eventos."
        }
    }

internal fun List<EventEdition>.current(): EventEdition? = maxByOrNull { it.startsAt }

private fun EventEdition.toItem(series: EventSeries): EventListItem =
    EventListItem(
        seriesId = series.id,
        name = series.name,
        startsAt = startsAt,
        endsAt = endsAt,
        status = status,
    )
