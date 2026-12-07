package com.oncheck.app.data.local

import android.Manifest
import android.app.Application
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.domain.location.LocationException
import com.oncheck.app.domain.location.LocationFailure
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class DeviceLocationProviderTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val locationManager = application.getSystemService(LocationManager::class.java)

    @Test
    fun `has permission follows the granted permission`() {
        val provider = provider()

        assertFalse(provider.hasPermission())
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(provider.hasPermission())
    }

    @Test
    fun `current location without permission is denied`() =
        runBlocking {
            shadowOf(application).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

            assertEquals(LocationFailure.PERMISSION_DENIED, failureOf { provider().currentLocation() })
        }

    @Test
    fun `current location with the location switch off is disabled`() =
        runBlocking {
            grantPermission()
            shadowOf(locationManager).setLocationEnabled(false)

            assertEquals(LocationFailure.LOCATION_DISABLED, failureOf { provider().currentLocation() })
        }

    @Test
    fun `current location with no fix times out`() =
        runBlocking {
            grantPermission()

            val provider = provider(lookupTimeoutMillis = 200)

            assertEquals(LocationFailure.LOCATION_TIMEOUT, failureOf { provider.currentLocation() })
        }

    @Test
    fun `the first result cancels the requests still open`() =
        runTest {
            var cancelled = false
            val requests: List<suspend () -> String?> =
                listOf(
                    { "fix" },
                    {
                        try {
                            awaitCancellation()
                        } finally {
                            cancelled = true
                        }
                    },
                )

            val result = withTimeout(1_000) { firstResult(requests) }

            assertEquals("fix", result)
            assertTrue(cancelled)
        }

    private fun grantPermission() = shadowOf(application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun provider(lookupTimeoutMillis: Long = 2_000L) = DeviceLocationProvider(application, lookupTimeoutMillis)

    private suspend fun failureOf(block: suspend () -> Unit): LocationFailure {
        val exception = runCatching { block() }.exceptionOrNull()
        return (exception as LocationException).failure
    }
}
