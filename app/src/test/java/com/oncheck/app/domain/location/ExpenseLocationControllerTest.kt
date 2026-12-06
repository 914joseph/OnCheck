package com.oncheck.app.domain.location

import com.oncheck.app.domain.repository.LocationProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class ExpenseLocationControllerTest {
    private class FakeLocationProvider(
        var permissionGranted: Boolean = false,
    ) : LocationProvider {
        override fun hasPermission(): Boolean = permissionGranted
    }

    private val locationProvider = FakeLocationProvider()
    private val controller = ExpenseLocationController(locationProvider)

    @Test
    fun `use current location without permission shows the rationale`() {
        locationProvider.permissionGranted = false

        controller.onEvent(LocationEvent.UseCurrentLocation)

        assertEquals(
            LocationUiState(rationaleVisible = true),
            controller.state.value,
        )
    }

    @Test
    fun `use current location with permission changes nothing`() {
        locationProvider.permissionGranted = true

        controller.onEvent(LocationEvent.UseCurrentLocation)

        assertEquals(LocationUiState(), controller.state.value)
    }

    @Test
    fun `permission not now dismisses the rationale`() {
        controller.onEvent(LocationEvent.UseCurrentLocation)

        controller.onEvent(LocationEvent.PermissionNotNow)

        assertEquals(LocationUiState(), controller.state.value)
    }

    @Test
    fun `permission allowed dismisses the rationale`() {
        controller.onEvent(LocationEvent.UseCurrentLocation)

        controller.onEvent(LocationEvent.PermissionAllowed)

        assertEquals(LocationUiState(), controller.state.value)
    }

    @Test
    fun `denied permission result marks the permission as denied`() {
        controller.onEvent(LocationEvent.UseCurrentLocation)

        controller.onEvent(LocationEvent.PermissionResult(granted = false))

        assertEquals(
            LocationUiState(rationaleVisible = false, permissionDenied = true),
            controller.state.value,
        )
    }

    @Test
    fun `granted permission result clears the denied state`() {
        controller.onEvent(LocationEvent.PermissionResult(granted = false))

        controller.onEvent(LocationEvent.PermissionResult(granted = true))

        assertEquals(LocationUiState(), controller.state.value)
    }
}
