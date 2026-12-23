package com.oncheck.app.data.notification

import androidx.work.Data
import androidx.work.ListenableWorker.Result
import com.oncheck.app.data.local.EventEditionDao
import com.oncheck.app.data.local.EventSeriesDao
import com.oncheck.app.data.local.EventStageDao
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventStageReminderInput
import com.oncheck.app.domain.model.EventStageReminderPlanner
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.ReminderPolicy
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SystemNotifier
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventStageReminderRunner
    @Inject
    constructor(
        private val stageDao: EventStageDao,
        private val editionDao: EventEditionDao,
        private val seriesDao: EventSeriesDao,
        private val preferences: ReminderPreferences,
        private val notifications: NotificationRepository,
        private val notifier: SystemNotifier,
    ) {
        suspend fun run(data: Data): Result {
            try {
                val stageId =
                    data.getString(WorkManagerEventStageReminderScheduler.KEY_STAGE) ?: return Result.success()
                val seriesId =
                    data.getString(WorkManagerEventStageReminderScheduler.KEY_SERIES) ?: return Result.success()
                val dueAt = data.getLong(WorkManagerEventStageReminderScheduler.KEY_DUE, 0L)
                val leadDays = data.getInt(WorkManagerEventStageReminderScheduler.KEY_LEAD, 1)
                if (dueAt <= 0L) return Result.success()
                val stage =
                    stageDao.findById(stageId)?.takeIf { it.deletedAt == null } ?: return Result.success()
                val edition =
                    editionDao.findById(stage.editionId)?.takeIf { it.deletedAt == null }
                        ?: return Result.success()
                val series =
                    seriesDao.findById(edition.seriesId)?.takeIf { it.deletedAt == null }
                        ?: return Result.success()
                if (series.id != seriesId || series.scope != EventScope.PESSOAL) return Result.success()
                if (stage.dueAt != dueAt) return Result.success()
                val input =
                    EventStageReminderInput(
                        stageId = stage.id,
                        seriesId = series.id,
                        dueAt = stage.dueAt,
                        stageStatus = stage.status,
                        editionStatus = edition.status,
                    )
                if (!EventStageReminderPlanner.isRemindable(input)) return Result.success()
                val now = System.currentTimeMillis()
                val notifyLead =
                    ReminderPolicy.leadDaysBefore(
                        preferences.current(),
                        SystemNotificationChannel.DEADLINES,
                    ) ?: leadDays
                if (!EventStageReminderPlanner.shouldNotify(now, stage.dueAt, notifyLead)) {
                    return Result.success()
                }
                val dueLabel = formatDue(stage.dueAt)
                val title = "Lembrete de prazo"
                val body = "A etapa ${stage.name} de ${series.name} vence em $dueLabel."
                val inserted =
                    notifications.notifyEventStageReminder(
                        seriesId = series.id,
                        stageId = stage.id,
                        stageName = stage.name,
                        seriesName = series.name,
                        dueAt = stage.dueAt,
                        leadDays = notifyLead,
                    )
                if (inserted) {
                    notifier.post(
                        type = NotificationType.DEADLINE,
                        notificationId = notificationId(stage.id),
                        title = title,
                        body = body,
                    )
                }
                return Result.success()
            } catch (exception: CancellationException) {
                throw exception
            } catch (ignored: Exception) {
                return Result.success()
            }
        }

        private fun formatDue(dueAt: Long): String =
            Instant
                .ofEpochMilli(dueAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DUE_DATE)

        companion object {
            private val DUE_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

            fun notificationId(stageId: String): Int {
                val hash = "event-stage-reminder:$stageId".hashCode()
                return if (hash == 0) 1 else hash
            }
        }
    }
