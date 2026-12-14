package com.oncheck.app.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileNameTest {
    @Test
    fun `blank names are empty and the limit counts after trim`() {
        assertEquals(ProfileNameError.EMPTY, ProfileName.validate("   "))
        assertEquals(ProfileNameError.TOO_LONG, ProfileName.validate("  ${"a".repeat(ProfileName.MAX_LENGTH + 1)}"))
        assertNull(ProfileName.validate("  ${"á".repeat(ProfileName.MAX_LENGTH)}  "))
        assertEquals("Ana", ProfileName.normalize("  Ana  "))
    }
}
