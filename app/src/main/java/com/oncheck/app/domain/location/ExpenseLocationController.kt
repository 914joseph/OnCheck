package com.oncheck.app.domain.location

import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.LocationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LocationUiState(
    val rationaleVisible: Boolean = false,
    val permissionDenied: Boolean = false,
    val lookup: LocationLookup = LocationLookup.Idle,
)

sealed interface LocationLookup {
    data object Idle : LocationLookup

    data object Looking : LocationLookup

    data class Failed(
        val failure: LocationFailure,
    ) : LocationLookup
}

sealed interface LocationEvent {
    data object UseCurrentLocation : LocationEvent

    data object PermissionAllowed : LocationEvent

    data object PermissionNotNow : LocationEvent

    data class PermissionResult(
        val granted: Boolean,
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
}
