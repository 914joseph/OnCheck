package com.oncheck.app.domain.location

import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.LocationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        var permissionChecks = 0

        override fun hasPermission(): Boolean {
            permissionChecks++
            return permissionGranted
        }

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
        var results: List<ExpenseLocation> = emptyList()
        var searchFailure: LocationFailure? = null
        var queries = emptyList<String>()
        var searchRelease: CompletableDeferred<Unit>? = null

        override suspend fun addressFor(point: GeoPoint): String {
            points = points + point
            failure?.let { throw LocationException(it) }
            return address ?: throw LocationException(LocationFailure.ADDRESS_UNAVAILABLE)
        }

        override suspend fun search(query: String): List<ExpenseLocation> {
            queries = queries + query
            searchRelease?.await()
            searchFailure?.let { throw LocationException(it) }
            return results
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

    @Test
    fun `open search shows the dialog and close search resets it`() =
        runTest {
            val controller = controller()

            controller.onEvent(LocationEvent.OpenSearch, onResolved)
            controller.onEvent(LocationEvent.SearchQueryChanged("Rua"), onResolved)
            advanceTimeBy(SEARCH_DEBOUNCE_MILLIS)
            runCurrent()

            assertTrue(controller.state.value.search.visible)
            assertEquals("Rua", controller.state.value.search.query)

            controller.onEvent(LocationEvent.CloseSearch, onResolved)

            assertEquals(AddressSearchState(), controller.state.value.search)
            assertEquals(emptyList<ExpenseLocation>(), resolved)
        }

    @Test
    fun `fewer than three letters do not ask for addresses`() =
        runTest {
            val controller = controller()
            controller.onEvent(LocationEvent.OpenSearch, onResolved)
            controller.onEvent(LocationEvent.SearchQueryChanged("ab"), onResolved)

            advanceTimeBy(SEARCH_DEBOUNCE_MILLIS)
            runCurrent()

            assertEquals(emptyList<String>(), addressSearch.queries)
            assertEquals(AddressResults.Idle, controller.state.value.search.results)
        }

    @Test
    fun `quick changes become one search after the debounce`() =
        runTest {
            val controller = controller()
            val location = ExpenseLocation("Rua A, 10", POINT)
            addressSearch.results = listOf(location)
            controller.onEvent(LocationEvent.OpenSearch, onResolved)

            controller.onEvent(LocationEvent.SearchQueryChanged("Rua"), onResolved)
            advanceTimeBy(100)
            controller.onEvent(LocationEvent.SearchQueryChanged("Rua A"), onResolved)
            advanceTimeBy(100)
            controller.onEvent(LocationEvent.SearchQueryChanged("Rua A, 10"), onResolved)
            advanceTimeBy(SEARCH_DEBOUNCE_MILLIS)
            runCurrent()

            assertEquals(listOf("Rua A, 10"), addressSearch.queries)
            assertEquals(AddressResults.Found(listOf(location)), controller.state.value.search.results)
        }

    @Test
    fun `the search shows looking until the results arrive`() =
        runTest {
            val controller = controller()
            val release = CompletableDeferred<Unit>()
            val location = ExpenseLocation("Rua A, 10", POINT)
            addressSearch.results = listOf(location)
            addressSearch.searchRelease = release
            controller.onEvent(LocationEvent.OpenSearch, onResolved)

            controller.onEvent(LocationEvent.SearchQueryChanged("Rua A"), onResolved)
            advanceTimeBy(SEARCH_DEBOUNCE_MILLIS)
            runCurrent()

            assertEquals(AddressResults.Looking, controller.state.value.search.results)

            release.complete(Unit)
            advanceUntilIdle()

            assertEquals(AddressResults.Found(listOf(location)), controller.state.value.search.results)
        }

    @Test
    fun `an empty search result is not found`() =
        runTest {
            val controller = controller()
            controller.onEvent(LocationEvent.OpenSearch, onResolved)

            controller.onEvent(LocationEvent.SearchQueryChanged("xkqzv 987654"), onResolved)
            advanceTimeBy(SEARCH_DEBOUNCE_MILLIS)
            runCurrent()

            assertEquals(AddressResults.NotFound, controller.state.value.search.results)
            assertEquals("xkqzv 987654", controller.state.value.search.query)
        }

    @Test
    fun `a failed search is reported as failed`() =
        runTest {
            val controller = controller()
            addressSearch.searchFailure = LocationFailure.ADDRESS_UNAVAILABLE
            controller.onEvent(LocationEvent.OpenSearch, onResolved)

            controller.onEvent(LocationEvent.SearchQueryChanged("Rua A"), onResolved)
            advanceTimeBy(SEARCH_DEBOUNCE_MILLIS)
            runCurrent()

            assertEquals(AddressResults.Failed, controller.state.value.search.results)
        }

    @Test
    fun `picking a result closes the search and delivers the location`() =
        runTest {
            val controller = controller()
            val location = ExpenseLocation("Rua A, 10", POINT)
            controller.onEvent(LocationEvent.OpenSearch, onResolved)

            controller.onEvent(LocationEvent.PickResult(location), onResolved)

            assertEquals(listOf(location), resolved)
            assertEquals(AddressSearchState(), controller.state.value.search)
        }

    @Test
    fun `picking a result clears the message of a failed lookup`() =
        runTest {
            val controller = controller()
            locationProvider.permissionGranted = true
            locationProvider.failure = LocationFailure.LOCATION_TIMEOUT
            controller.onEvent(LocationEvent.UseCurrentLocation, onResolved)
            advanceUntilIdle()
            controller.onEvent(LocationEvent.OpenSearch, onResolved)

            controller.onEvent(LocationEvent.PickResult(ExpenseLocation("Rua A, 10", POINT)), onResolved)

            assertEquals(LocationUiState(), controller.state.value)
        }

    @Test
    fun `a search that finishes after closing does not reopen results`() =
        runTest {
            val controller = controller()
            val release = CompletableDeferred<Unit>()
            addressSearch.results = listOf(ExpenseLocation("Rua A, 10", POINT))
            addressSearch.searchRelease = release
            controller.onEvent(LocationEvent.OpenSearch, onResolved)
            controller.onEvent(LocationEvent.SearchQueryChanged("Rua A"), onResolved)
            advanceTimeBy(SEARCH_DEBOUNCE_MILLIS)
            runCurrent()

            controller.onEvent(LocationEvent.CloseSearch, onResolved)
            release.complete(Unit)
            advanceUntilIdle()

            assertEquals(AddressSearchState(), controller.state.value.search)
        }

    @Test
    fun `the search does not check the location permission`() =
        runTest {
            val controller = controller()
            controller.onEvent(LocationEvent.OpenSearch, onResolved)

            controller.onEvent(LocationEvent.SearchQueryChanged("Rua A"), onResolved)
            advanceTimeBy(SEARCH_DEBOUNCE_MILLIS)
            runCurrent()

            assertEquals(0, locationProvider.permissionChecks)
        }

    private companion object {
        val POINT = GeoPoint(latitude = -23.5505, longitude = -46.6333)
        const val SEARCH_DEBOUNCE_MILLIS = 500L
    }
}
