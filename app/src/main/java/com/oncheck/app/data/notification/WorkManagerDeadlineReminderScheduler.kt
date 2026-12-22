package com.oncheck.app.data.notification

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.ShareDao
import com.oncheck.app.data.local.SharedExpenseCycleDao
import com.oncheck.app.data.local.SharedExpenseDao
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.DeadlineReminderPlan
import com.oncheck.app.domain.model.DeadlineReminderPlanner
import com.oncheck.app.domain.model.ReminderPolicy
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.DeadlineReminderScheduler
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerDeadlineReminderScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val sessionManager: SessionManager,
        private val preferences: ReminderPreferences,
        private val memberDao: FamilyMemberDao,
        private val shareDao: ShareDao,
        private val cycleDao: SharedExpenseCycleDao,
        private val expenseDao: SharedExpenseDao,
    ) : DeadlineReminderScheduler {
        var clock: () -> Long = System::currentTimeMillis

        override suspend fun rescheduleAll() {
            val plans = plan()
            val manager = WorkManager.getInstance(context)
            val existing =
                withContext(Dispatchers.IO) {
                    manager.getWorkInfosByTag(TAG).get()
                }
            val desired = plans.map { it.uniqueName }.toSet()
            existing.forEach { info ->
                val name =
                    info.tags.firstOrNull {
                        it.startsWith("deadline-reminder:") ||
                            it.startsWith("deadline-overdue:")
                    }
                if (name != null && name !in desired) {
                    manager.cancelUniqueWork(name)
                }
            }
            plans.forEach { plan ->
                val current = existing.find { plan.uniqueName in it.tags }
                val keep =
                    current != null &&
                        plan.signature in current.tags &&
                        current.state in KEEP
                if (keep) return@forEach
                val request =
                    OneTimeWorkRequestBuilder<DeadlineReminderWorker>()
                        .setInitialDelay(plan.delayMillis, TimeUnit.MILLISECONDS)
                        .setInputData(
                            workDataOf(
                                KEY_CYCLE to plan.cycleId,
                                KEY_USER to plan.userId,
                                KEY_EXPENSE to plan.sharedExpenseId,
                                KEY_DUE to plan.dueAt,
                                KEY_KIND to plan.kind.name,
                                KEY_LEAD to plan.leadDays,
                            ),
                        ).addTag(TAG)
                        .addTag(plan.uniqueName)
                        .addTag(plan.signature)
                        .build()
                manager.enqueueUniqueWork(plan.uniqueName, ExistingWorkPolicy.REPLACE, request)
            }
        }

        private suspend fun plan(): List<DeadlineReminderPlan> {
            val userId = sessionManager.currentUserId() ?: return emptyList()
            val leadDays =
                ReminderPolicy.leadDaysBefore(
                    preferences.current(),
                    SystemNotificationChannel.DEADLINES,
                ) ?: return emptyList()
            val now = clock()
            val items =
                memberDao.findActiveByUser(userId).flatMap { member ->
                    shareDao.findPendingByMember(member.id).mapNotNull { share ->
                        val cycle = cycleDao.findById(share.cycleId) ?: return@mapNotNull null
                        if (cycle.deletedAt != null || cycle.status == CycleStatus.PAID) return@mapNotNull null
                        val expense = expenseDao.findById(cycle.sharedExpenseId) ?: return@mapNotNull null
                        if (expense.deletedAt != null) return@mapNotNull null
                        com.oncheck.app.domain.model.DeadlineReminderInput(
                            cycleId = cycle.id,
                            userId = member.userId,
                            sharedExpenseId = expense.id,
                            dueAt = cycle.dueAt,
                            cycleStatus = cycle.status,
                            shareStatus = ShareStatus.PENDING,
                        )
                    }
                }
            return DeadlineReminderPlanner.plan(now, leadDays, items)
        }

        companion object {
            const val TAG = "oncheck-deadline"
            const val KEY_CYCLE = "cycleId"
            const val KEY_USER = "userId"
            const val KEY_EXPENSE = "sharedExpenseId"
            const val KEY_DUE = "dueAt"
            const val KEY_KIND = "kind"
            const val KEY_LEAD = "leadDays"

            private val KEEP =
                setOf(
                    WorkInfo.State.ENQUEUED,
                    WorkInfo.State.RUNNING,
                    WorkInfo.State.BLOCKED,
                    WorkInfo.State.SUCCEEDED,
                )
        }
    }
