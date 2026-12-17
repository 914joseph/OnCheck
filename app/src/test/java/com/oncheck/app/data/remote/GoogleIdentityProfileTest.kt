package com.oncheck.app.data.remote

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleIdentityProfileTest {
    @Test
    fun `reads the google identity fields and ignores anything that is not text`() {
        val profile =
            buildJsonObject {
                put("name", "Ana")
                put("full_name", "Outra")
                put("picture", "https://lh3.googleusercontent.com/a")
                put("avatar_url", "https://lh3.googleusercontent.com/b")
                put("email", "a@example.test")
                put("sub", "123")
            }.toGoogleAccountProfile()

        assertEquals("Ana", profile.displayName)
        assertEquals("https://lh3.googleusercontent.com/a", profile.pictureUrl)
    }

    @Test
    fun `falls back when the preferred field is missing or not text`() {
        val profile =
            buildJsonObject {
                put("name", JsonPrimitive(false))
                put("full_name", "Ana Silva")
                put("picture", JsonPrimitive(1))
                put("avatar_url", "https://lh3.googleusercontent.com/c")
            }.toGoogleAccountProfile()

        assertEquals("Ana Silva", profile.displayName)
        assertEquals("https://lh3.googleusercontent.com/c", profile.pictureUrl)
    }

    @Test
    fun `an identity without name or picture stays empty`() {
        val profile = buildJsonObject { put("email", "a@example.test") }.toGoogleAccountProfile()

        assertNull(profile.displayName)
        assertNull(profile.pictureUrl)
    }
}
