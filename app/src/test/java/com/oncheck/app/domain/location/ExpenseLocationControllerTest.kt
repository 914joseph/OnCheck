package com.oncheck.app.domain.location

import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.LocationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseLocationControllerTest {
    private class FakeLocationProvider : LocationProvider {
        var permissionGranted = false
        var point: GeoPoint? = null
        var failure: LocationFailure? = null

        /** Quando existe, a posição só sai depois de liberado. */
        var release: CompletableDeferred<Unit>? = null
        var lookups = 0

        override fun hasPermission(): Boolean = permissionGranted

        override suspend fun currentLocation(): GeoPoint {
            lookups++
            release?.await()
            failure?.let { throw LocationException(it) }
            return checkNotNull(point) { "o teste precisa informar a posição" }
        }
    }

    private class FakeAddressSearch : AddressSearch {
        var address: String? = null
        var failure: LocationFailure? = null
        var points = emptyList<GeoPoint>()

        override suspend fun addressFor(point: GeoPoint): String {
            points = points + point
            failure?.let { throw LocationException(it) }
            return address ?: throw LocationException(LocationFailure.ADDRESS_UNAVAILABLE)
        }
    }

    private val locationProvider = FakeLocationProvider()
    private val addressSearch = FakeAddressSearch()
    private val resolved = mutableListOf<ExpenseLocation>()
    private val onResolved: (ExpenseLocation) -> Unit = { resolved += it }

    private fun TestScope.controller() = ExpenseLocationController(this, locationProvider, addressSearch)

    @Test
    fun `use current location without permission shows the rationale`() =
        runTest {
            val controller = controller()
            locationProvider.permissionGranted = false

            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)

            assertEquals(LocationUiState(rationaleVisible = true), controller.state.value)
            assertEquals(0, locationProvider.lookups)
        }

    @Test
    fun `permission not now dismisses the rationale`() =
        runTest {
            val controller = controller()
            locationProvider.permissionGranted = false
            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)

            controller.onEvent(LocationEvent.PermissionNotNow, onResolved)

            assertEquals(LocationUiState(), controller.state.value)
        }

    @Test
    fun `permission allowed dismisses the rationale`() =
        runTest {
            val controller = controller()
            locationProvider.permissionGranted = false
            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)

            controller.onEvent(LocationEvent.PermissionAllowed, onResolved)

            assertEquals(LocationUiState(), controller.state.value)
        }

    @Test
    fun `denied permission result marks the permission as denied`() =
        runTest {
            val controller = controller()

            controller.onEvent(LocationEvent.PermissionResult(granted = false), onResolved)

            assertEquals(
                LocationUiState(rationaleVisible = false, permissionDenied = true),
                controller.state.value,
            )
            assertEquals(0, locationProvider.lookups)
        }

    @Test
    fun `a granted permission result clears the denial and looks up the location`() =
        runTest {
            val controller = controller()
            locationProvider.point = POINT
            addressSearch.address = "Rua A, 10"
            controller.onEvent(LocationEvent.PermissionResult(granted = false), onResolved)

            controller.onEvent(LocationEvent.PermissionResult(granted = true), onResolved)
            advanceUntilIdle()

            assertEquals(listOf(ExpenseLocation("Rua A, 10", POINT)), resolved)
            assertEquals(LocationUiState(), controller.state.value)
        }

    @Test
    fun `use current location with permission fills the field and clears the messages`() =
        runTest {
            val controller = controller()
            locationProvider.permissionGranted = true
            locationProvider.point = POINT
            addressSearch.address = "Rua A, 10"
            controller.onEvent(LocationEvent.PermissionResult(granted = false), onResolved)

            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)
            advanceUntilIdle()

            assertEquals(listOf(ExpenseLocation("Rua A, 10", POINT)), resolved)
            assertEquals(listOf(POINT), addressSearch.points)
            assertEquals(LocationUiState(), controller.state.value)
        }

    @Test
    fun `the lookup is shown as looking until the address arrives`() =
        runTest {
            val controller = controller()
            val release = CompletableDeferred<Unit>()
            locationProvider.permissionGranted = true
            locationProvider.release = release
            locationProvider.point = POINT
            addressSearch.address = "Rua A, 10"

            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)

            assertEquals(LocationUiState(lookup = LocationLookup.Looking), controller.state.value)
            assertEquals(emptyList<ExpenseLocation>(), resolved)

            release.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(ExpenseLocation("Rua A, 10", POINT)), resolved)
            assertEquals(LocationUiState(), controller.state.value)
        }

    @Test
    fun `use current location is ignored while looking`() =
        runTest {
            val controller = controller()
            val release = CompletableDeferred<Unit>()
            locationProvider.permissionGranted = true
            locationProvider.release = release

            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)
            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)
            advanceUntilIdle()

            assertEquals(1, locationProvider.lookups)
            locationProvider.point = POINT
            addressSearch.address = "Rua A, 10"
            release.complete(Unit)
            advanceUntilIdle()
        }

    @Test
    fun `a failed position shows its failure and does not ask for the address`() =
        runTest {
            val controller = controller()
            locationProvider.permissionGranted = true
            locationProvider.failure = LocationFailure.LOCATION_DISABLED

            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)
            advanceUntilIdle()

            val failed = LocationLookup.Failed(LocationFailure.LOCATION_DISABLED)
            assertEquals(LocationUiState(lookup = failed), controller.state.value)
            assertEquals(emptyList<GeoPoint>(), addressSearch.points)
            assertEquals(emptyList<ExpenseLocation>(), resolved)
        }

    @Test
    fun `a failed address shows address unavailable and delivers nothing`() =
        runTest {
            val controller = controller()
            locationProvider.permissionGranted = true
            locationProvider.point = POINT
            addressSearch.failure = LocationFailure.ADDRESS_UNAVAILABLE

            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)
            advanceUntilIdle()

            val failed = LocationLookup.Failed(LocationFailure.ADDRESS_UNAVAILABLE)
            assertEquals(LocationUiState(lookup = failed), controller.state.value)
            assertEquals(emptyList<ExpenseLocation>(), resolved)
        }

    @Test
    fun `an unexpected failure shows the unknown failure`() =
        runTest {
            val controller = controller()
            locationProvider.permissionGranted = true

            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)
            advanceUntilIdle()

            val failed = LocationLookup.Failed(LocationFailure.UNKNOWN)
            assertEquals(LocationUiState(lookup = failed), controller.state.value)
        }

    private companion object {
        val POINT = GeoPoint(latitude = -23.5505, longitude = -46.6333)
    }
}
