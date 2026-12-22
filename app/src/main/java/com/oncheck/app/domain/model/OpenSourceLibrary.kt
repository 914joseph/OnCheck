package com.oncheck.app.domain.model

enum class OpenSourceLicense(
    val label: String,
) {
    APACHE_2_0("Apache-2.0"),
    MIT("MIT"),
    GOOGLE_APIS("Google APIs Terms of Service"),
}

data class OpenSourceLibrary(
    val id: String,
    val name: String,
    val license: OpenSourceLicense,
)

/** Bibliotecas `implementation` de `app/build.gradle.kts`. BOM entra como um item. */
object OpenSourceCatalog {
    val libraries: List<OpenSourceLibrary> =
        listOf(
            OpenSourceLibrary("compose", "Jetpack Compose", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("activity-compose", "AndroidX Activity Compose", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("splashscreen", "AndroidX Core SplashScreen", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("lifecycle", "AndroidX Lifecycle", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("work", "AndroidX WorkManager", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("navigation", "AndroidX Navigation Compose", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("serialization", "Kotlin Serialization", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("hilt", "Dagger Hilt", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("hilt-navigation", "AndroidX Hilt Navigation Compose", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("room", "AndroidX Room", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("datastore", "AndroidX DataStore", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("camera", "AndroidX CameraX", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("mlkit", "ML Kit Text Recognition", OpenSourceLicense.GOOGLE_APIS),
            OpenSourceLibrary("coil", "Coil", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("coroutines-play", "Kotlin Coroutines Play Services", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("firebase", "Firebase Android SDK", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("supabase", "Supabase Kotlin", OpenSourceLicense.MIT),
            OpenSourceLibrary("ktor", "Ktor Client", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("credentials", "AndroidX Credentials", OpenSourceLicense.APACHE_2_0),
            OpenSourceLibrary("googleid", "Google Identity Services", OpenSourceLicense.APACHE_2_0),
        )

    fun find(id: String): OpenSourceLibrary? = libraries.find { it.id == id }
}
