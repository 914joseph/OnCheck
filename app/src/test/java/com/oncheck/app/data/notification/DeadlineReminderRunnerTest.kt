package com.oncheck.app.data.notification

import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker.Result
import androidx.work.workDataOf
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.repository.FamilyRepositoryImpl
import com.oncheck.app.data.repository.NotificationRepositoryImpl
import com.oncheck.app.data.repository.SharedExpenseRepositoryImpl
import com.oncheck.app.domain.model.DeadlineReminderKind
import com.oncheck.app.domain.model.DeadlineReminderPlanner
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.ReminderSettings
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.NotificationPermission
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SystemNotifier
import com.oncheck.app.domain.repository.SystemPostResult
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
class DeadlineReminderRunnerTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var session: FakeSessionManager
    private lateinit var notifications: NotificationRepositoryImpl
    private lateinit var expenses: SharedExpenseRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        session = FakeSessionManager(authenticatedSession("user-1"))
        notifications = NotificationRepositoryImpl(database.notificationDao(), session)
        expenses =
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
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `denied permission returns success and still writes the center notice`() =
        runBlocking {
            val dueAt = System.currentTimeMillis() - DeadlineReminderPlanner.DAY_MILLIS
            val seeded = seed(dueAt)
            val preferences = RunnerReminderPreferences()
            preferences.replace(
                ReminderSettings(leadDays = 1, enabledChannels = setOf(SystemNotificationChannel.DEADLINES)),
            )
            val system =
                AndroidSystemNotifier(
                    context,
                    preferences,
                    DeniedPermission(granted = false),
                )
            val posts = mutableListOf<Posted>()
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
                        posts += Posted(sharedExpenseId, result)
                        return result
                    }

                    override fun cancel(channel: SystemNotificationChannel) = system.cancel(channel)
                }
            val runner =
                DeadlineReminderRunner(
                    expenses,
                    database.sharedExpenseDao(),
                    database.sharedExpenseCycleDao(),
                    database.shareDao(),
                    database.familyMemberDao(),
                    notifications,
                    notifier,
                )

            val result =
                runner.run(
                    workDataOf(
                        WorkManagerDeadlineReminderScheduler.KEY_CYCLE to seeded.cycleId,
                        WorkManagerDeadlineReminderScheduler.KEY_USER to "user-1",
                        WorkManagerDeadlineReminderScheduler.KEY_EXPENSE to seeded.expenseId,
                        WorkManagerDeadlineReminderScheduler.KEY_DUE to dueAt,
                        WorkManagerDeadlineReminderScheduler.KEY_KIND to DeadlineReminderKind.OVERDUE.name,
                        WorkManagerDeadlineReminderScheduler.KEY_LEAD to 1,
                    ),
                )

            assertEquals(Result.success(), result)
            assertEquals(listOf(Posted(seeded.expenseId, SystemPostResult.SkippedPermission)), posts)
            val notice = notifications.observeNotifications().first().single()
            assertEquals("Prazo encerrado", notice.title)
            assertEquals(seeded.expenseId, notice.reference.id)
            assertTrue(
                context.getSystemService(NotificationManager::class.java).activeNotifications.isEmpty(),
            )
        }

    private suspend fun seed(dueAt: Long): Seeded {
        val families = FamilyRepositoryImpl(database, database.familyDao(), database.familyMemberDao())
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
        return Seeded(expense.id, cycle.id)
    }

    private data class Seeded(
        val expenseId: String,
        val cycleId: String,
    )

    private data class Posted(
        val sharedExpenseId: String?,
        val result: SystemPostResult,
    )
}

private class DeniedPermission(
    var granted: Boolean,
) : NotificationPermission {
    override fun isGranted(): Boolean = granted
}

private class RunnerReminderPreferences : ReminderPreferences {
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
