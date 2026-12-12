package com.oncheck.app.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuestModePreferencesTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context
            .getSharedPreferences("oncheck_guest_mode", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `nothing is chosen on a fresh install`() =
        runBlocking {
            assertFalse(GuestModePreferences(context).chosen.first())
        }

    @Test
    fun `the choice survives a restart`() =
        runBlocking {
            val before = GuestModePreferences(context)
            before.markChosen()
            assertTrue(before.chosen.first())

            // Uma instância nova lê do disco, como depois de reiniciar o app.
            assertTrue(GuestModePreferences(context).chosen.first())
        }

    @Test
    fun `clearing the sync preferences does not undo the choice`() =
        runBlocking {
            GuestModePreferences(context).markChosen()

            SyncPreferences(context).clear()

            assertTrue(GuestModePreferences(context).chosen.first())
        }
}
