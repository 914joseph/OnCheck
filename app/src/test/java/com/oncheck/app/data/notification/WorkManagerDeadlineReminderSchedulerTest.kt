package com.oncheck.app.data.notification

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.WorkManagerTestInitHelper
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.repository.FamilyRepositoryImpl
import com.oncheck.app.data.repository.NotificationRepositoryImpl
import com.oncheck.app.data.repository.SharedExpenseRepositoryImpl
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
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
class WorkManagerDeadlineReminderSchedulerTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var preferences: MemoryPreferences
    private lateinit var session: FakeSessionManager
    private lateinit var scheduler: WorkManagerDeadlineReminderScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        preferences = MemoryPreferences()
        session = FakeSessionManager(authenticatedSession("user-1"))
        scheduler =
            WorkManagerDeadlineReminderScheduler(
                context,
                session,
                preferences,
                database.familyMemberDao(),
                database.shareDao(),
                database.sharedExpenseCycleDao(),
                database.sharedExpenseDao(),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `seven days schedules one reminder and one due work without duplicating`() =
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
                    .getInstance(
                        context,
                    ).getWorkInfosByTag(WorkManagerDeadlineReminderScheduler.TAG)
                    .get()
            assertEquals(2, infos.size)
            val delays =
                infos.map { info ->
                    WorkManagerImpl
                        .getInstance(context)
                        .workDatabase
                        .workSpecDao()
                        .getWorkSpec(info.id.toString())!!
                        .initialDelay
                }
            assertEquals(
                setOf(3 * 24L * 60L * 60L * 1_000L, 10 * 24L * 60L * 60L * 1_000L),
                delays.toSet(),
            )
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
                    .getInstance(
                        context,
                    ).getWorkInfosByTag(WorkManagerDeadlineReminderScheduler.TAG)
                    .get()
            assertTrue(infos.isEmpty())
        }

    private suspend fun seed(dueAt: Long) {
        val families = FamilyRepositoryImpl(database, database.familyDao(), database.familyMemberDao())
        val notifications = NotificationRepositoryImpl(database.notificationDao(), session)
        val expenses =
            SharedExpenseRepositoryImpl(
                database,
                database.sharedExpenseDao(),
                database.sharedExpenseCycleDao(),
                database.shareDao(),
                database.paymentDao(),
                database.familyMemberDao(),
                database.familyDao(),
                database.sharedExpenseRecorderDao(),
                notifications,
            )
        val family = families.createFamily("Casa", "user-1")
        val owner = families.observeMembers(family.id).first().single()
        val expense =
            SharedExpense(
                familyId = family.id,
                title = "Aluguel",
                amountCents = 100,
                recurrence = Recurrence.ONCE,
                registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
                createdBy = "user-1",
            )
        val cycle =
            SharedExpenseCycle(
                sharedExpenseId = expense.id,
                competenceYear = 2026,
                competenceMonth = 12,
                dueAt = dueAt,
            )
        expenses.saveExpenseWithCycle(expense, cycle, "user-1", now = 1)
        expenses.replaceShares(
            cycle.id,
            listOf(Share(cycleId = cycle.id, memberId = owner.id, amountCents = 100)),
            now = 2,
        )
    }
}

private class MemoryPreferences : ReminderPreferences {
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
