package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSourceCatalogTest {
    @Test
    fun `catalog lists every implementation library with a license`() {
        val libraries = OpenSourceCatalog.libraries
        assertTrue(libraries.isNotEmpty())
        assertEquals(libraries.size, libraries.map { it.id }.toSet().size)
        libraries.forEach { library ->
            assertTrue(library.name.isNotBlank())
            assertTrue(library.license.label.isNotBlank())
        }
    }

    @Test
    fun `direct dependencies from the app module are present`() {
        val names = OpenSourceCatalog.libraries.map { it.name }.toSet()
        listOf(
            "Jetpack Compose",
            "AndroidX Room",
            "ML Kit Text Recognition",
            "Firebase Android SDK",
            "Supabase Kotlin",
            "Ktor Client",
            "Coil",
            "Dagger Hilt",
        ).forEach { expected ->
            assertTrue(expected, expected in names)
        }
        assertNotNull(OpenSourceCatalog.find("supabase"))
        assertEquals(OpenSourceLicense.MIT, OpenSourceCatalog.find("supabase")?.license)
    }
}
