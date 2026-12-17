package com.oncheck.app.domain.model

import com.oncheck.app.domain.validation.ProfileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleProfileClaimsTest {
    @Test
    fun `prefers the current claims and falls back when they are blank`() {
        val both =
            GoogleProfileClaims.parse(
                name = "Ana",
                fullName = "Outra",
                picture = "https://lh3.googleusercontent.com/a",
                avatarUrl = "https://lh3.googleusercontent.com/b",
            )
        assertEquals("Ana", both.displayName)
        assertEquals("https://lh3.googleusercontent.com/a", both.pictureUrl)

        val fallback =
            GoogleProfileClaims.parse(
                name = "  ",
                fullName = " Ana Silva ",
                picture = "",
                avatarUrl = " https://lh3.googleusercontent.com/c ",
            )
        assertEquals("Ana Silva", fallback.displayName)
        assertEquals("https://lh3.googleusercontent.com/c", fallback.pictureUrl)
    }

    @Test
    fun `a missing name or picture stays missing without clearing the other`() {
        val photoOnly = GoogleProfileClaims.parse(null, null, "https://lh3.googleusercontent.com/a", null)
        assertNull(photoOnly.displayName)
        assertEquals("https://lh3.googleusercontent.com/a", photoOnly.pictureUrl)

        val nameOnly = GoogleProfileClaims.parse("Ana", null, null, "  ")
        assertEquals("Ana", nameOnly.displayName)
        assertNull(nameOnly.pictureUrl)
    }

    @Test
    fun `cuts a long name to the profile limit and drops a split surrogate`() {
        val long = "a".repeat(ProfileName.MAX_LENGTH + 5)
        val cut = GoogleProfileClaims.parse(long, "Curto", null, null)
        assertEquals(ProfileName.MAX_LENGTH, cut.displayName?.length)
        assertEquals(long.take(ProfileName.MAX_LENGTH), cut.displayName)

        val split = "b".repeat(ProfileName.MAX_LENGTH - 1) + "\uD83D\uDE00"
        val safe = GoogleProfileClaims.parse(split, null, null, null)
        assertEquals("b".repeat(ProfileName.MAX_LENGTH - 1), safe.displayName)
    }

    @Test
    fun `rejects a picture that is not a plain https url`() {
        assertNull(GoogleProfileClaims.pictureUrl("http://lh3.googleusercontent.com/a"))
        assertNull(GoogleProfileClaims.pictureUrl("https://user:senha@lh3.googleusercontent.com/a"))
        assertNull(GoogleProfileClaims.pictureUrl("javascript:alert(1)"))
        assertNull(GoogleProfileClaims.pictureUrl("/relativa.jpg"))
        assertEquals(
            "https://lh3.googleusercontent.com/a=s96-c",
            GoogleProfileClaims.pictureUrl("https://lh3.googleusercontent.com/a=s96-c"),
        )
    }
}
