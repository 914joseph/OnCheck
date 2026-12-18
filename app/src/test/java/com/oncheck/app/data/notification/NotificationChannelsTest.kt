package com.oncheck.app.data.notification

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
class NotificationChannelsTest {
    @Test
    @Config(sdk = [33])
    fun `three channels exist with name and description`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        NotificationChannels.ensure(context)
        NotificationChannels.ensure(context)

        val channels =
            context
                .getSystemService(NotificationManager::class.java)
                .notificationChannels
                .associateBy { it.id }

        assertEquals(
            setOf("oncheck_deadlines", "oncheck_family", "oncheck_activity"),
            channels.keys,
        )
        assertEquals("Prazos", channels.getValue("oncheck_deadlines").name.toString())
        assertEquals(
            "Lembretes de vencimento e prazos de despesas.",
            channels.getValue("oncheck_deadlines").description,
        )
        assertEquals("Família", channels.getValue("oncheck_family").name.toString())
        assertEquals("Convites e avisos da família.", channels.getValue("oncheck_family").description)
        assertEquals("Atividade", channels.getValue("oncheck_activity").name.toString())
        assertEquals("Atividade de despesas e notas.", channels.getValue("oncheck_activity").description)
        assertEquals(
            NotificationManager.IMPORTANCE_DEFAULT,
            channels.getValue("oncheck_deadlines").importance,
        )
    }

    @Test
    fun `startup creates channels and does not request the permission`() {
        val application = File("src/main/java/com/oncheck/app/OnCheckApplication.kt").readText()
        val activity = File("src/main/java/com/oncheck/app/MainActivity.kt").readText()
        val manifest = File("src/main/AndroidManifest.xml").readText()

        assertTrue(application.contains("NotificationChannels.ensure"))
        assertFalse(application.contains("POST_NOTIFICATIONS"))
        assertFalse(activity.contains("POST_NOTIFICATIONS"))
        assertTrue(manifest.contains("android.permission.POST_NOTIFICATIONS"))
    }
}

@RunWith(AndroidJUnit4::class)
class AndroidNotificationPermissionTest {
    @Test
    @Config(sdk = [33])
    fun `api 33 requires the runtime permission and enabled notifications`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val permission = AndroidNotificationPermission(context)
        val manager = context.getSystemService(NotificationManager::class.java)

        Shadows.shadowOf(manager).setNotificationsEnabled(true)
        Shadows.shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(permission.isGranted())

        Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(permission.isGranted())

        Shadows.shadowOf(manager).setNotificationsEnabled(false)
        assertFalse(permission.isGranted())
    }

    @Test
    @Config(sdk = [28])
    fun `before android 13 only the system toggle matters`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val permission = AndroidNotificationPermission(context)
        val manager = context.getSystemService(NotificationManager::class.java)

        Shadows.shadowOf(manager).setNotificationsEnabled(true)
        assertTrue(permission.isGranted())

        Shadows.shadowOf(manager).setNotificationsEnabled(false)
        assertFalse(permission.isGranted())
    }
}
