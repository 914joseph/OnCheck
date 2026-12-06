package com.oncheck.app.domain.location

import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.LocationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LocationUiState(
    val rationaleVisible: Boolean = false,
    val permissionDenied: Boolean = false,
    val lookup: LocationLookup = LocationLookup.Idle,
    val search: AddressSearchState = AddressSearchState(),
)

sealed interface LocationLookup {
    data object Idle : LocationLookup

    data object Looking : LocationLookup

    data class Failed(
        val failure: LocationFailure,
    ) : LocationLookup
}

data class AddressSearchState(
    val visible: Boolean = false,
    val query: String = "",
    val results: AddressResults = AddressResults.Idle,
)

sealed interface AddressResults {
    data object Idle : AddressResults

    data object Looking : AddressResults

    data class Found(
        val locations: List<ExpenseLocation>,
    ) : AddressResults

    data object NotFound : AddressResults

    data object Failed : AddressResults
}

sealed interface LocationEvent {
    data object UseCurrentLocation : LocationEvent

    data object PermissionAllowed : LocationEvent

    data object PermissionNotNow : LocationEvent

    data class PermissionResult(
        val granted: Boolean,
    ) : LocationEvent

    data object OpenSearch : LocationEvent

    data object CloseSearch : LocationEvent

    data class SearchQueryChanged(
        val query: String,
    ) : LocationEvent

    data class PickResult(
        val location: ExpenseLocation,
    ) : LocationEvent
}

/** Guarda o estado da seção "Local" e decide o que cada evento faz nele. */
class ExpenseLocationController(
    private val scope: CoroutineScope,
    private val locationProvider: LocationProvider,
    private val addressSearch: AddressSearch,
) {
    private val _state = MutableStateFlow(LocationUiState())
    val state: StateFlow<LocationUiState> = _state.asStateFlow()

    private val searchQuery = MutableStateFlow("")
    private var searchJob: Job? = null

    /**
     * Aplica um evento da seção "Local". Quando o app resolve um local para o campo, entrega-o em
     * [onResolved].
     */
    fun onEvent(
        event: LocationEvent,
        onResolved: (ExpenseLocation) -> Unit,
    ) {
        when (event) {
            LocationEvent.UseCurrentLocation -> onUseCurrentLocation(onResolved)
            LocationEvent.PermissionAllowed, LocationEvent.PermissionNotNow -> dismissRationale()
            is LocationEvent.PermissionResult -> onPermissionResult(event.granted, onResolved)
            LocationEvent.OpenSearch -> _state.update { it.copy(search = it.search.copy(visible = true)) }
            LocationEvent.CloseSearch -> closeSearch()
            is LocationEvent.SearchQueryChanged -> onSearchQueryChanged(event.query)
            is LocationEvent.PickResult -> {
                closeSearch()
                // A busca já resolveu o local: a mensagem de uma obtenção que falhou deixou de valer.
                _state.update { state ->
                    if (state.lookup is LocationLookup.Failed) {
                        state.copy(lookup = LocationLookup.Idle)
                    } else {
                        state
                    }
                }
                onResolved(event.location)
            }
        }
    }

    private fun onUseCurrentLocation(onResolved: (ExpenseLocation) -> Unit) {
        if (_state.value.lookup == LocationLookup.Looking) return
        if (!locationProvider.hasPermission()) {
            _state.update { it.copy(rationaleVisible = true, permissionDenied = false) }
            return
        }
        lookupCurrentLocation(onResolved)
    }

    private fun dismissRationale() {
        _state.update { it.copy(rationaleVisible = false) }
    }

    private fun onPermissionResult(
        granted: Boolean,
        onResolved: (ExpenseLocation) -> Unit,
    ) {
        _state.update { it.copy(rationaleVisible = false, permissionDenied = !granted) }
        if (granted) lookupCurrentLocation(onResolved)
    }

    /** Posição e endereço, ou nada: sem o endereço as coordenadas são descartadas. */
    private fun lookupCurrentLocation(onResolved: (ExpenseLocation) -> Unit) {
        _state.update { it.copy(permissionDenied = false, lookup = LocationLookup.Looking) }
        scope.launch {
            val lookup =
                try {
                    val point = locationProvider.currentLocation()
                    val address = addressSearch.addressFor(point)
                    onResolved(ExpenseLocation(address, point))
                    LocationLookup.Idle
                } catch (exception: LocationException) {
                    LocationLookup.Failed(exception.failure)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    LocationLookup.Failed(LocationFailure.UNKNOWN)
                }
            _state.update { it.copy(lookup = lookup) }
        }
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private fun onSearchQueryChanged(query: String) {
        _state.update { it.copy(search = it.search.copy(query = query)) }
        searchJob?.cancel()
        searchQuery.value = query
        searchJob =
            scope.launch {
                searchQuery
                    .debounce(SEARCH_DEBOUNCE_MILLIS)
                    .distinctUntilChanged()
                    .mapLatest { text -> resultsFor(text) }
                    .first()
                    .let { results ->
                        // A consulta que termina depois de fechar o diálogo não pode reabrir resultados nele.
                        _state.update { state ->
                            if (state.search.visible) {
                                state.copy(search = state.search.copy(results = results))
                            } else {
                                state
                            }
                        }
                    }
            }
    }

    private fun closeSearch() {
        searchJob?.cancel()
        _state.update { it.copy(search = AddressSearchState()) }
        searchQuery.value = ""
    }

    /** A consulta de menos de três letras nem chega ao Geocoder; a anterior já foi cancelada pelo mapLatest. */
    private suspend fun resultsFor(query: String): AddressResults {
        val text = query.trim()
        if (text.length < MIN_SEARCH_LENGTH) return AddressResults.Idle
        _state.update { it.copy(search = it.search.copy(results = AddressResults.Looking)) }
        return try {
            val locations = addressSearch.search(text)
            if (locations.isEmpty()) AddressResults.NotFound else AddressResults.Found(locations)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: LocationException) {
            AddressResults.Failed
        } catch (exception: Exception) {
            AddressResults.Failed
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MILLIS = 500L
        const val MIN_SEARCH_LENGTH = 3
    }
}
