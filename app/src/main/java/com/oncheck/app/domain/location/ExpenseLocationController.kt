package com.oncheck.app.domain.location

import com.oncheck.app.domain.repository.LocationProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
    private val locationProvider: LocationProvider,
) {
    private val _state = MutableStateFlow(LocationUiState())
    val state: StateFlow<LocationUiState> = _state.asStateFlow()

    /** Aplica um evento da seção "Local". */
    fun onEvent(event: LocationEvent) {
        when (event) {
            LocationEvent.UseCurrentLocation -> onUseCurrentLocation()
            LocationEvent.PermissionAllowed, LocationEvent.PermissionNotNow -> dismissRationale()
            is LocationEvent.PermissionResult -> onPermissionResult(event.granted)
        }
    }

    private fun onUseCurrentLocation() {
        if (locationProvider.hasPermission()) return
        _state.update { it.copy(rationaleVisible = true, permissionDenied = false) }
    }

    private fun dismissRationale() {
        _state.update { it.copy(rationaleVisible = false) }
    }

    private fun onPermissionResult(granted: Boolean) {
        _state.update { it.copy(rationaleVisible = false, permissionDenied = !granted) }
    }
}
