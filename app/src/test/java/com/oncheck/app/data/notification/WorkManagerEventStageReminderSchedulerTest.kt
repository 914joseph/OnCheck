package com.oncheck.app.data.notification

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.WorkManagerTestInitHelper
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.repository.EventRepositoryImpl
import com.oncheck.app.data.repository.NotificationRepositoryImpl
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.EventStageStatus
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SystemNotifier
import com.oncheck.app.domain.repository.SystemPostResult
import com.oncheck.app.testing.FakeSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkManagerEventStageReminderSchedulerTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var preferences: EventStageMemoryPreferences
    private lateinit var events: EventRepositoryImpl
    private lateinit var scheduler: WorkManagerEventStageReminderScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        preferences = EventStageMemoryPreferences()
        val notifications = NotificationRepositoryImpl(database.notificationDao(), FakeSessionManager())
        events =
            EventRepositoryImpl(
                database,
                database.eventSeriesDao(),
                database.eventEditionDao(),
                database.eventStageDao(),
                database.eventLimitDao(),
                database.eventLinkDao(),
                database.eventContributionDao(),
                database.expenseDao(),
                database.familyMemberDao(),
                notifications,
                SilentNotifier,
            )
        scheduler =
            WorkManagerEventStageReminderScheduler(
                context,
                preferences,
                database.eventStageDao(),
                database.eventEditionDao(),
                database.eventSeriesDao(),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `seven days schedules one stage work without duplicating for a guest`() =
        runBlocking {
            val now = 1_000_000L
            val dueAt = now + 10 * 24L * 60L * 60L * 1_000L
            scheduler.clock = { now }
            preferences.replace(
                ReminderSettings(leadDays = 7, enabledChannels = setOf(SystemNotificationChannel.DEADLINES)),
            )
            seed(dueAt)

            scheduler.rescheduleAll()
            scheduler.rescheduleAll()

            val infos =
                WorkManager
                    .getInstance(context)
                    .getWorkInfosByTag(WorkManagerEventStageReminderScheduler.TAG)
                    .get()
            assertEquals(1, infos.size)
            val delay =
                WorkManagerImpl
                    .getInstance(context)
                    .workDatabase
                    .workSpecDao()
                    .getWorkSpec(infos.single().id.toString())!!
                    .initialDelay
            assertEquals(3 * 24L * 60L * 60L * 1_000L, delay)
        }

    @Test
    fun `a disabled channel schedules nothing`() =
        runBlocking {
            scheduler.clock = { 1_000L }
            preferences.replace(ReminderSettings(leadDays = 7))
            seed(dueAt = 50_000L)

            scheduler.rescheduleAll()

            val infos =
                WorkManager
                    .getInstance(context)
                    .getWorkInfosByTag(WorkManagerEventStageReminderScheduler.TAG)
                    .get()
            assertTrue(infos.isEmpty())
        }

    @Test
    fun `a paid stage and a closed edition cancel the work`() =
        runBlocking {
            val now = 1_000_000L
            val dueAt = now + 10 * 24L * 60L * 60L * 1_000L
            scheduler.clock = { now }
            preferences.replace(
                ReminderSettings(leadDays = 1, enabledChannels = setOf(SystemNotificationChannel.DEADLINES)),
            )
            val seeded = seed(dueAt)
            scheduler.rescheduleAll()
            assertEquals(1, workCount())

            events.updateStage(seeded.stage.copy(status = EventStageStatus.PAGA), now = 3L)
            scheduler.rescheduleAll()
            assertEquals(0, workCount())

            events.updateStage(seeded.stage.copy(status = EventStageStatus.PLANEJADA), now = 4L)
            scheduler.rescheduleAll()
            assertEquals(1, workCount())

            events.closeEdition(seeded.editionId, now = 5L)
            scheduler.rescheduleAll()
            assertEquals(0, workCount())
        }

    @Test
    fun `changing the due date replaces the unique work`() =
        runBlocking {
            val now = 1_000_000L
            val dueAt = now + 10 * 24L * 60L * 60L * 1_000L
            scheduler.clock = { now }
            preferences.replace(
                ReminderSettings(leadDays = 1, enabledChannels = setOf(SystemNotificationChannel.DEADLINES)),
            )
            val seeded = seed(dueAt)
            scheduler.rescheduleAll()
            val first =
                WorkManager
                    .getInstance(context)
                    .getWorkInfosByTag(WorkManagerEventStageReminderScheduler.TAG)
                    .get()
                    .single()
                    .id

            events.updateStage(seeded.stage.copy(dueAt = dueAt + 24L * 60L * 60L * 1_000L), now = 3L)
            scheduler.rescheduleAll()

            val infos =
                WorkManager
                    .getInstance(context)
                    .getWorkInfosByTag(WorkManagerEventStageReminderScheduler.TAG)
                    .get()
            assertEquals(1, infos.size)
            assertTrue(infos.single().id != first)
        }

    private suspend fun workCount(): Int =
        WorkManager
            .getInstance(context)
            .getWorkInfosByTag(WorkManagerEventStageReminderScheduler.TAG)
            .get()
            .count { info ->
                info.state == androidx.work.WorkInfo.State.ENQUEUED ||
                    info.state == androidx.work.WorkInfo.State.RUNNING ||
                    info.state == androidx.work.WorkInfo.State.BLOCKED
            }

    private suspend fun seed(dueAt: Long): Seeded {
        val series = events.createPersonalSeries("Churrasco", EventRecurrence.UNICA, 1L, dueAt, now = 1L)
        val editionId =
            events
                .observeEditions(series.id)
                .first()
                .single()
                .id
        val stage =
            EventStage(
                editionId = editionId,
                name = "Buffet",
                plannedAmountCents = 3000,
                dueAt = dueAt,
            )
        events.saveStage(stage, now = 2L)
        return Seeded(editionId, stage)
    }

    private data class Seeded(
        val editionId: String,
        val stage: EventStage,
    )
}

private class EventStageMemoryPreferences : ReminderPreferences {
    private val state = MutableStateFlow(ReminderSettings())

    fun replace(settings: ReminderSettings) {
        state.value = settings
    }

    override fun observe(): Flow<ReminderSettings> = state

    override suspend fun current(): ReminderSettings = state.value

    override suspend fun setLeadDays(days: Int) = Unit

    override suspend fun setChannelEnabled(
        channel: SystemNotificationChannel,
        enabled: Boolean,
    ) = Unit
}

private object SilentNotifier : SystemNotifier {
    override suspend fun post(
        type: com.oncheck.app.domain.model.NotificationType,
        notificationId: Int,
        title: String,
        body: String,
        sharedExpenseId: String?,
    ): SystemPostResult = SystemPostResult.SkippedDisabled

    override fun cancel(channel: SystemNotificationChannel) = Unit
}
