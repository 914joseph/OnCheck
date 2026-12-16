package com.oncheck.app.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkManagerSyncSchedulerTest {
    private lateinit var context: Context
    private lateinit var scheduler: WorkManagerSyncScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        scheduler = WorkManagerSyncScheduler(context)
    }

    @Test
    fun `two enqueues keep a single connected work`() {
        scheduler.enqueueAutomatic()
        scheduler.enqueueAutomatic()

        val infos =
            WorkManager
                .getInstance(context)
                .getWorkInfosForUniqueWork(WorkManagerSyncScheduler.UNIQUE_SYNC)
                .get()

        assertEquals(1, infos.size)
        assertEquals(NetworkType.CONNECTED, infos.single().constraints.requiredNetworkType)
    }

    @Test
    fun `periodic sync is also unique and waits for a network`() {
        scheduler.ensurePeriodic()
        scheduler.ensurePeriodic()

        val infos =
            WorkManager
                .getInstance(context)
                .getWorkInfosForUniqueWork(WorkManagerSyncScheduler.UNIQUE_PERIODIC)
                .get()

        assertEquals(1, infos.size)
        assertEquals(NetworkType.CONNECTED, infos.single().constraints.requiredNetworkType)
    }
}
