package com.oncheck.app.data.local

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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

        /** Os provedores que existem e estão ligados, do mais econômico ao mais caro. */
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
         * Pede a todos os provedores ao mesmo tempo, e a primeira posição vence e cancela os outros
         * pedidos. Em sequência cada um teria só uma fatia do limite, e o que entrega muda de aparelho
         * para aparelho: o combinado não entrega no emulador, e o GPS é o único que entrega lá.
         */
        @RequiresPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        private suspend fun requestFirstFix(providers: List<String>): Location? {
            val requests: List<suspend () -> Location?> = providers.map { provider -> { requestOneFix(provider) } }
            return withTimeoutOrNull(lookupTimeoutMillis) { firstResult(requests) }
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
                        // O sistema entrega nulo quando desiste do pedido, por exemplo se o app sai
                        // de primeiro plano.
                        if (continuation.isActive) continuation.resume(location)
                    }
                locationManager.getCurrentLocation(provider, signal, executor, consumer)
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

/** Espera o primeiro resultado não nulo e cancela os pedidos que ainda estão abertos. */
internal suspend fun <T> firstResult(requests: List<suspend () -> T?>): T? =
    coroutineScope {
        val first = CompletableDeferred<T>()
        val jobs =
            requests.map { request ->
                launch { request()?.let(first::complete) }
            }
        val result = first.await()
        // Sem cancelar os pedidos abertos, o bloco só terminaria quando todos respondessem
        // ou o limite estourasse, mesmo já tendo um resultado.
        jobs.forEach { it.cancel() }
        result
    }
