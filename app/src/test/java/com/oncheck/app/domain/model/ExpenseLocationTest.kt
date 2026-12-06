package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ExpenseLocationTest {
    @Test
    fun `geo point accepts the limits of latitude and longitude`() {
        val point = GeoPoint(latitude = -23.5505, longitude = -46.6333)

        assertEquals(-23.5505, point.latitude, 0.0)
        assertEquals(-46.6333, point.longitude, 0.0)
        GeoPoint(latitude = -90.0, longitude = -180.0)
        GeoPoint(latitude = 90.0, longitude = 180.0)
    }

    @Test
    fun `geo point rejects coordinates outside the limits`() {
        val invalid =
            listOf(
                90.01 to 0.0,
                -90.01 to 0.0,
                0.0 to 180.01,
                0.0 to -180.01,
                Double.NaN to 0.0,
                0.0 to Double.POSITIVE_INFINITY,
            )

        invalid.forEach { (latitude, longitude) ->
            assertThrows(IllegalArgumentException::class.java) {
                GeoPoint(latitude = latitude, longitude = longitude)
            }
        }
    }

    @Test
    fun `rejects a blank address`() {
        assertThrows(IllegalArgumentException::class.java) {
            ExpenseLocation(address = "   ")
        }
    }

    @Test
    fun `location has no coordinates until one is given`() {
        val point = GeoPoint(latitude = -23.5505, longitude = -46.6333)

        assertEquals(null, ExpenseLocation(address = "Rua A, 10").point)
        assertEquals(point, ExpenseLocation(address = "Rua A, 10", point = point).point)
    }

    @Test
    fun `geo uri is null without coordinates`() {
        assertNull(ExpenseLocation(address = "Rua A, 10").geoUri())
    }

    @Test
    fun `geo uri uses six decimal places and an encoded label`() {
        val location =
            ExpenseLocation(
                address = "Rua A, 10",
                point = GeoPoint(latitude = -23.5505, longitude = -46.6333),
            )

        assertEquals("geo:0,0?q=-23.550500,-46.633300(Rua+A%2C+10)", location.geoUri())
    }
}
