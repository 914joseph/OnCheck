package com.oncheck.app.data.local

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import com.oncheck.app.domain.location.LocationException
import com.oncheck.app.domain.location.LocationFailure
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.repository.LocationProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.function.Consumer
import javax.inject.Inject
import kotlin.coroutines.resume

/** A localização do aparelho, lida pelo LocationManager. */
class DeviceLocationProvider
    internal constructor(
        private val context: Context,
        private val lookupTimeoutMillis: Long,
    ) : LocationProvider {
        @Inject
        constructor(
            @ApplicationContext context: Context,
        ) : this(context, LOCATION_TIMEOUT_MILLIS)

        private val locationManager = context.getSystemService(LocationManager::class.java)

        override fun hasPermission(): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

        override suspend fun currentLocation(): GeoPoint =
            try {
                withContext(Dispatchers.IO) { lookup() }
            } catch (exception: LocationException) {
                throw exception
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: SecurityException) {
                throw LocationException(LocationFailure.PERMISSION_DENIED)
            } catch (exception: Exception) {
                throw LocationException(LocationFailure.UNKNOWN)
            }

        private suspend fun lookup(): GeoPoint {
            // A checagem é repetida aqui, e não só em hasPermission, porque as chamadas de posição logo
            // abaixo exigem a permissão conferida no mesmo caminho.
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                throw LocationException(LocationFailure.PERMISSION_DENIED)
            }
            val providers = enabledProviders()
            if (providers.isEmpty()) throw LocationException(LocationFailure.LOCATION_DISABLED)
            val location =
                requestFirstFix(providers) ?: throw LocationException(LocationFailure.LOCATION_TIMEOUT)
            return GeoPoint(location.latitude, location.longitude)
        }

        /** Os provedores que existem e estão ligados: o fused, depois a rede e por último o GPS. */
        private fun enabledProviders(): List<String> {
            val candidates =
                buildList {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
                    add(LocationManager.NETWORK_PROVIDER)
                    add(LocationManager.GPS_PROVIDER)
                }
            val available = locationManager.allProviders
            return candidates.filter { it in available && locationManager.isProviderEnabled(it) }
        }

        /**
         * Pede a cada provedor pela sua fatia do limite; a primeira posição vence. O combinado não liga o
         * GPS para um pedido aproximado: sem fonte de rede ele não entrega nada, e o GPS entra de reserva.
         */
        @RequiresPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        private suspend fun requestFirstFix(providers: List<String>): Location? {
            val slices = splitTimeout(lookupTimeoutMillis, providers.size)
            for ((provider, slice) in providers.zip(slices)) {
                val location = withTimeoutOrNull(slice) { requestOneFix(provider) }
                if (location != null) return location
            }
            return null
        }

        @RequiresPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        private suspend fun requestOneFix(provider: String): Location? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                requestCurrentLocation(provider)
            } else {
                requestSingleUpdate(provider)
            }

        @RequiresApi(Build.VERSION_CODES.R)
        @RequiresPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        private suspend fun requestCurrentLocation(provider: String): Location? =
            suspendCancellableCoroutine { continuation ->
                val signal = CancellationSignal()
                val executor = ContextCompat.getMainExecutor(context)
                val consumer =
                    Consumer<Location> { location ->
                        if (continuation.isActive) continuation.resume(location)
                    }
                // Um pedido de baixo consumo só acende o GPS quando a última posição tem mais de dez
                // minutos. Para a reserva funcionar sempre, o pedido ao GPS sai em alta precisão.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && provider == LocationManager.GPS_PROVIDER) {
                    val request =
                        LocationRequest.Builder(0).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
                    locationManager.getCurrentLocation(provider, request, signal, executor, consumer)
                } else {
                    locationManager.getCurrentLocation(provider, signal, executor, consumer)
                }
                continuation.invokeOnCancellation { signal.cancel() }
            }

        // É a chamada de uma posição só que existe antes da API 30: deprecada no SDK novo, mas certa lá.
        @Suppress("DEPRECATION")
        @RequiresPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        private suspend fun requestSingleUpdate(provider: String): Location =
            suspendCancellableCoroutine { continuation ->
                val listener =
                    object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            locationManager.removeUpdates(this)
                            if (continuation.isActive) continuation.resume(location)
                        }
                    }
                locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                continuation.invokeOnCancellation { locationManager.removeUpdates(listener) }
            }

        private companion object {
            const val LOCATION_TIMEOUT_MILLIS = 15_000L
        }
    }

/** Reparte o limite em fatias iguais entre os provedores; os restos de milissegundo vão para as primeiras. */
internal fun splitTimeout(
    totalMillis: Long,
    parts: Int,
): List<Long> {
    val base = totalMillis / parts
    val remainder = (totalMillis % parts).toInt()
    return List(parts) { index -> base + if (index < remainder) 1L else 0L }
}
