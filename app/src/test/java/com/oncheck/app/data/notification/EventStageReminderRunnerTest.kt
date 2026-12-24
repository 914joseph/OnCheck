package com.oncheck.app.data.notification

import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker.Result
import androidx.work.workDataOf
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.repository.EventRepositoryImpl
import com.oncheck.app.data.repository.NotificationRepositoryImpl
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.NotificationPermission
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
class EventStageReminderRunnerTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var notifications: NotificationRepositoryImpl
    private lateinit var events: EventRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        notifications = NotificationRepositoryImpl(database.notificationDao(), FakeSessionManager())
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
                SilentStageNotifier,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `denied permission returns success and still writes the center notice`() =
        runBlocking {
            val dueAt = System.currentTimeMillis() + 60L * 60L * 1_000L
            val seeded = seed(dueAt)
            val preferences = EventStageRunnerReminderPreferences()
            preferences.replace(
                ReminderSettings(leadDays = 1, enabledChannels = setOf(SystemNotificationChannel.DEADLINES)),
            )
            val system =
                AndroidSystemNotifier(
                    context,
                    preferences,
                    EventStageDeniedPermission(granted = false),
                )
            val posts = mutableListOf<SystemPostResult>()
            val notifier =
                object : SystemNotifier {
                    override suspend fun post(
                        type: NotificationType,
                        notificationId: Int,
                        title: String,
                        body: String,
                        sharedExpenseId: String?,
                    ): SystemPostResult {
                        val result = system.post(type, notificationId, title, body, sharedExpenseId)
                        posts += result
                        return result
                    }

                    override fun cancel(channel: SystemNotificationChannel) = system.cancel(channel)
                }
            val runner =
                EventStageReminderRunner(
                    database.eventStageDao(),
                    database.eventEditionDao(),
                    database.eventSeriesDao(),
                    preferences,
                    notifications,
                    notifier,
                )

            val result =
                runner.run(
                    workDataOf(
                        WorkManagerEventStageReminderScheduler.KEY_STAGE to seeded.stageId,
                        WorkManagerEventStageReminderScheduler.KEY_SERIES to seeded.seriesId,
                        WorkManagerEventStageReminderScheduler.KEY_DUE to dueAt,
                        WorkManagerEventStageReminderScheduler.KEY_LEAD to 1,
                    ),
                )

            assertEquals(Result.success(), result)
            assertEquals(listOf(SystemPostResult.SkippedPermission), posts)
            val notice = notifications.observeNotifications().first().single()
            assertEquals("Lembrete de prazo", notice.title)
            assertEquals(seeded.seriesId, notice.reference.id)
            assertTrue(
                context.getSystemService(NotificationManager::class.java).activeNotifications.isEmpty(),
            )
        }

    @Test
    fun `a disabled channel still writes the center and does not post`() =
        runBlocking {
            val dueAt = System.currentTimeMillis() + 60L * 60L * 1_000L
            val seeded = seed(dueAt)
            val preferences = EventStageRunnerReminderPreferences()
            preferences.replace(ReminderSettings(leadDays = 1))
            val posts = mutableListOf<SystemPostResult>()
            val system = AndroidSystemNotifier(context, preferences, EventStageDeniedPermission(granted = true))
            val notifier =
                object : SystemNotifier {
                    override suspend fun post(
                        type: NotificationType,
                        notificationId: Int,
                        title: String,
                        body: String,
                        sharedExpenseId: String?,
                    ): SystemPostResult {
                        val result = system.post(type, notificationId, title, body, sharedExpenseId)
                        posts += result
                        return result
                    }

                    override fun cancel(channel: SystemNotificationChannel) = system.cancel(channel)
                }
            val runner =
                EventStageReminderRunner(
                    database.eventStageDao(),
                    database.eventEditionDao(),
                    database.eventSeriesDao(),
                    preferences,
                    notifications,
                    notifier,
                )

            val result =
                runner.run(
                    workDataOf(
                        WorkManagerEventStageReminderScheduler.KEY_STAGE to seeded.stageId,
                        WorkManagerEventStageReminderScheduler.KEY_SERIES to seeded.seriesId,
                        WorkManagerEventStageReminderScheduler.KEY_DUE to dueAt,
                        WorkManagerEventStageReminderScheduler.KEY_LEAD to 1,
                    ),
                )

            assertEquals(Result.success(), result)
            assertEquals(listOf(SystemPostResult.SkippedDisabled), posts)
            assertEquals(
                "Lembrete de prazo",
                notifications
                    .observeNotifications()
                    .first()
                    .single()
                    .title,
            )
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
        return Seeded(series.id, stage.id)
    }

    private data class Seeded(
        val seriesId: String,
        val stageId: String,
    )
}

private class EventStageDeniedPermission(
    var granted: Boolean,
) : NotificationPermission {
    override fun isGranted(): Boolean = granted
}

private class EventStageRunnerReminderPreferences : ReminderPreferences {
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

private object SilentStageNotifier : SystemNotifier {
    override suspend fun post(
        type: NotificationType,
        notificationId: Int,
        title: String,
        body: String,
        sharedExpenseId: String?,
    ): SystemPostResult = SystemPostResult.SkippedDisabled

    override fun cancel(channel: SystemNotificationChannel) = Unit
}
