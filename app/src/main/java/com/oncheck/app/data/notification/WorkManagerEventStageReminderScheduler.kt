package com.oncheck.app.data.notification

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.oncheck.app.data.local.EventEditionDao
import com.oncheck.app.data.local.EventSeriesDao
import com.oncheck.app.data.local.EventStageDao
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventStageReminderInput
import com.oncheck.app.domain.model.EventStageReminderPlan
import com.oncheck.app.domain.model.EventStageReminderPlanner
import com.oncheck.app.domain.model.ReminderPolicy
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.EventStageReminderScheduler
import com.oncheck.app.domain.repository.ReminderPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerEventStageReminderScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val preferences: ReminderPreferences,
        private val stageDao: EventStageDao,
        private val editionDao: EventEditionDao,
        private val seriesDao: EventSeriesDao,
    ) : EventStageReminderScheduler {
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
                val name = info.tags.firstOrNull { it.startsWith("event-stage-reminder:") }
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
                    OneTimeWorkRequestBuilder<EventStageReminderWorker>()
                        .setInitialDelay(plan.delayMillis, TimeUnit.MILLISECONDS)
                        .setInputData(
                            workDataOf(
                                KEY_STAGE to plan.stageId,
                                KEY_SERIES to plan.seriesId,
                                KEY_DUE to plan.dueAt,
                                KEY_LEAD to plan.leadDays,
                            ),
                        ).addTag(TAG)
                        .addTag(plan.uniqueName)
                        .addTag(plan.signature)
                        .build()
                manager.enqueueUniqueWork(plan.uniqueName, ExistingWorkPolicy.REPLACE, request)
            }
        }

        private suspend fun plan(): List<EventStageReminderPlan> {
            val leadDays =
                ReminderPolicy.leadDaysBefore(
                    preferences.current(),
                    SystemNotificationChannel.DEADLINES,
                ) ?: return emptyList()
            val now = clock()
            val items =
                stageDao.findLiveRemindable().mapNotNull { stage ->
                    val edition = editionDao.findById(stage.editionId) ?: return@mapNotNull null
                    if (edition.deletedAt != null) return@mapNotNull null
                    val series = seriesDao.findById(edition.seriesId) ?: return@mapNotNull null
                    if (series.deletedAt != null || series.scope != EventScope.PESSOAL) return@mapNotNull null
                    EventStageReminderInput(
                        stageId = stage.id,
                        seriesId = series.id,
                        dueAt = stage.dueAt,
                        stageStatus = stage.status,
                        editionStatus = edition.status,
                    )
                }
            return EventStageReminderPlanner.plan(now, leadDays, items)
        }

        companion object {
            const val TAG = "oncheck-event-stage"
            const val KEY_STAGE = "stageId"
            const val KEY_SERIES = "seriesId"
            const val KEY_DUE = "dueAt"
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
