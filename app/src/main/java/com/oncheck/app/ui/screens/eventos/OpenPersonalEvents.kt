package com.oncheck.app.ui.screens.eventos

import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.repository.EventRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class OpenPersonalEvent(
    val seriesId: String,
    val editionId: String,
    val name: String,
)

@OptIn(ExperimentalCoroutinesApi::class)
fun EventRepository.observeOpenPersonalEvents(): Flow<List<OpenPersonalEvent>> =
    observePersonalSeries().flatMapLatest { seriesList ->
        if (seriesList.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(
                seriesList.map { series ->
                    observeEditions(series.id).map { editions ->
                        val edition = editions.current()
                        if (edition != null && EventRules.canAcceptExpense(edition.status)) {
                            OpenPersonalEvent(
                                seriesId = series.id,
                                editionId = edition.id,
                                name = series.name,
                            )
                        } else {
                            null
                        }
                    }
                },
            ) { items -> items.filterNotNull() }
        }
    }
