package com.oncheck.app.domain.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddressTextTest {
    @Test
    fun `the first line of the geocoder is the location text`() {
        val text =
            AddressText.from(
                "Av. Paulista, 1000 - Bela Vista",
                "Bela Vista",
                null,
            )

        assertEquals("Av. Paulista, 1000 - Bela Vista", text)
    }

    @Test
    fun `without the first line the parts are joined by comma`() {
        val text = AddressText.from(null, "Bela Vista", "São Paulo", null, "SP")

        assertEquals("Bela Vista, São Paulo, SP", text)
    }

    @Test
    fun `repeated and blank parts count once`() {
        val text = AddressText.from("  ", "Centro", "Centro", "  ", "")

        assertEquals("Centro", text)
    }

    @Test
    fun `nothing to show is null`() {
        assertNull(AddressText.from(null, null, ""))
        assertNull(AddressText.from(null))
    }
}
