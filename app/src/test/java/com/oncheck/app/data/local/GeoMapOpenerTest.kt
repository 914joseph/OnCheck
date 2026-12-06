package com.oncheck.app.data.local

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.repository.MapOpenResult
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class GeoMapOpenerTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `open sends the geo intent to the map app`() {
        val location =
            ExpenseLocation(
                address = "Rua A, 10",
                point = GeoPoint(latitude = -23.5505, longitude = -46.6333),
            )

        val result = GeoMapOpener(application).open(location)

        assertEquals(MapOpenResult.OPENED, result)
        val intent = shadowOf(application).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("geo:0,0?q=-23.550500,-46.633300(Rua+A%2C+10)", intent.data.toString())
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    @Test
    fun `open reports a missing map app`() {
        shadowOf(application).checkActivities(true)
        val location =
            ExpenseLocation(
                address = "Rua A, 10",
                point = GeoPoint(latitude = -23.5505, longitude = -46.6333),
            )

        val result = GeoMapOpener(application).open(location)

        assertEquals(MapOpenResult.NO_MAP_APP, result)
    }
}
