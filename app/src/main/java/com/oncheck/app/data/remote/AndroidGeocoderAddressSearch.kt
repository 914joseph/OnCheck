package com.oncheck.app.data.remote

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.annotation.RequiresApi
import com.oncheck.app.domain.location.AddressText
import com.oncheck.app.domain.location.LocationException
import com.oncheck.app.domain.location.LocationFailure
import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.repository.AddressSearch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Endereços pelo Geocoder do Android, que é um serviço atrás de rede. */
class AndroidGeocoderAddressSearch
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AddressSearch {
        override suspend fun addressFor(point: GeoPoint): String {
            val address =
                fetch(GeocodeRequest.Position(point), MAX_ADDRESS_RESULTS).firstOrNull()
                    ?: throw LocationException(LocationFailure.ADDRESS_UNAVAILABLE)
            return address.toLocationText() ?: throw LocationException(LocationFailure.ADDRESS_UNAVAILABLE)
        }

        override suspend fun search(query: String): List<ExpenseLocation> =
            fetch(GeocodeRequest.Name(query), MAX_SEARCH_RESULTS).mapNotNull { address -> address.toExpenseLocation() }

        /** Toda falha do serviço, inclusive sem rede e sem resposta a tempo, vira ADDRESS_UNAVAILABLE. */
        private suspend fun fetch(
            request: GeocodeRequest,
            maxResults: Int,
        ): List<Address> =
            try {
                withContext(Dispatchers.IO) { fetchOnIo(request, maxResults) }
            } catch (exception: LocationException) {
                throw exception
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                throw LocationException(LocationFailure.ADDRESS_UNAVAILABLE)
            }

        private suspend fun fetchOnIo(
            request: GeocodeRequest,
            maxResults: Int,
        ): List<Address> {
            if (!Geocoder.isPresent()) throw LocationException(LocationFailure.ADDRESS_UNAVAILABLE)
            val geocoder = Geocoder(context)
            return withTimeoutOrNull(GEOCODER_TIMEOUT_MILLIS) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    fetchWithListener(geocoder, request, maxResults)
                } else {
                    fetchBlocking(geocoder, request, maxResults)
                }
            } ?: throw LocationException(LocationFailure.ADDRESS_UNAVAILABLE)
        }

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private suspend fun fetchWithListener(
            geocoder: Geocoder,
            request: GeocodeRequest,
            maxResults: Int,
        ): List<Address> =
            suspendCancellableCoroutine { continuation ->
                val listener =
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (continuation.isActive) continuation.resume(addresses)
                        }

                        override fun onError(errorMessage: String?) {
                            if (!continuation.isActive) return
                            continuation.resumeWithException(IOException(errorMessage))
                        }
                    }
                when (request) {
                    is GeocodeRequest.Position -> {
                        val point = request.point
                        geocoder.getFromLocation(point.latitude, point.longitude, maxResults, listener)
                    }
                    is GeocodeRequest.Name -> {
                        geocoder.getFromLocationName(request.query, maxResults, listener)
                    }
                }
            }

        // Antes da API 33 só existe a chamada que bloqueia a thread; por isso ela roda em IO.
        @Suppress("DEPRECATION")
        private fun fetchBlocking(
            geocoder: Geocoder,
            request: GeocodeRequest,
            maxResults: Int,
        ): List<Address>? =
            when (request) {
                is GeocodeRequest.Position -> {
                    val point = request.point
                    geocoder.getFromLocation(point.latitude, point.longitude, maxResults)
                }
                is GeocodeRequest.Name -> {
                    geocoder.getFromLocationName(request.query, maxResults)
                }
            }

        private fun Address.toLocationText(): String? =
            AddressText.from(
                getAddressLine(0),
                thoroughfare,
                subThoroughfare,
                subLocality,
                locality,
                subAdminArea,
                adminArea,
                countryName,
            )

        private fun Address.toExpenseLocation(): ExpenseLocation? {
            val text = toLocationText() ?: return null
            val point =
                if (hasLatitude() && hasLongitude()) {
                    GeoPoint(latitude, longitude)
                } else {
                    null
                }
            return ExpenseLocation(text, point)
        }

        private companion object {
            const val MAX_ADDRESS_RESULTS = 1
            const val MAX_SEARCH_RESULTS = 5
            const val GEOCODER_TIMEOUT_MILLIS = 15_000L
        }
    }

private sealed interface GeocodeRequest {
    data class Position(
        val point: GeoPoint,
    ) : GeocodeRequest

    data class Name(
        val query: String,
    ) : GeocodeRequest
}
