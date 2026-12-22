package com.oncheck.app.data.notification

import androidx.work.Data
import androidx.work.ListenableWorker.Result
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.ShareDao
import com.oncheck.app.data.local.SharedExpenseCycleDao
import com.oncheck.app.data.local.SharedExpenseDao
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.DeadlineReminderKind
import com.oncheck.app.domain.model.DeadlineReminderPlanner
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.SharedExpenseRepository
import com.oncheck.app.domain.repository.SystemNotifier
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeadlineReminderRunner
    @Inject
    constructor(
        private val expenses: SharedExpenseRepository,
        private val expenseDao: SharedExpenseDao,
        private val cycleDao: SharedExpenseCycleDao,
        private val shareDao: ShareDao,
        private val memberDao: FamilyMemberDao,
        private val notifications: NotificationRepository,
        private val notifier: SystemNotifier,
    ) {
        suspend fun run(data: Data): Result {
            try {
                val cycleId = data.getString(WorkManagerDeadlineReminderScheduler.KEY_CYCLE) ?: return Result.success()
                val userId = data.getString(WorkManagerDeadlineReminderScheduler.KEY_USER) ?: return Result.success()
                val expenseId =
                    data.getString(WorkManagerDeadlineReminderScheduler.KEY_EXPENSE) ?: return Result.success()
                val dueAt = data.getLong(WorkManagerDeadlineReminderScheduler.KEY_DUE, 0L)
                val leadDays = data.getInt(WorkManagerDeadlineReminderScheduler.KEY_LEAD, 1)
                val kind =
                    data.getString(WorkManagerDeadlineReminderScheduler.KEY_KIND)?.let { raw ->
                        DeadlineReminderKind.entries.find { it.name == raw }
                    } ?: return Result.success()
                if (dueAt <= 0L) return Result.success()
                expenses.refreshCycleStatuses()
                val expense = expenseDao.findById(expenseId)?.takeIf { it.deletedAt == null } ?: return Result.success()
                val cycle = cycleDao.findById(cycleId)?.takeIf { it.deletedAt == null } ?: return Result.success()
                if (cycle.status == CycleStatus.PAID || cycle.sharedExpenseId != expense.id) return Result.success()
                val member =
                    memberDao.findByFamilyAndUser(expense.familyId, userId)?.takeIf {
                        it.deletedAt == null && it.status == MemberStatus.ACTIVE
                    } ?: return Result.success()
                val share =
                    shareDao.findByCycle(cycle.id).find { row ->
                        row.memberId == member.id && row.deletedAt == null && row.status == ShareStatus.PENDING
                    } ?: return Result.success()
                val now = System.currentTimeMillis()
                if (!DeadlineReminderPlanner.shouldNotify(kind, now, cycle.dueAt, leadDays)) return Result.success()
                val dueLabel = formatDue(cycle.dueAt)
                val (title, body) =
                    when (kind) {
                        DeadlineReminderKind.REMINDER -> {
                            notifications.notifyShareReminder(
                                audienceUserId = userId,
                                sharedExpenseId = expense.id,
                                expenseTitle = expense.title,
                                shareCents = share.amountCents,
                                dueAt = cycle.dueAt,
                                cycleId = cycle.id,
                            )
                            "Lembrete de prazo" to
                                "Sua parte em ${expense.title} é ${MoneyFormatter.format(
                                    share.amountCents,
                                )} e vence em $dueLabel."
                        }
                        DeadlineReminderKind.OVERDUE -> {
                            notifications.notifyShareOverdue(
                                audienceUserId = userId,
                                sharedExpenseId = expense.id,
                                expenseTitle = expense.title,
                                shareCents = share.amountCents,
                                dueAt = cycle.dueAt,
                                cycleId = cycle.id,
                            )
                            "Prazo encerrado" to
                                "O prazo de ${expense.title} encerrou. Sua parte de ${MoneyFormatter.format(
                                    share.amountCents,
                                )} " +
                                "ainda está pendente."
                        }
                    }
                notifier.post(
                    type = NotificationType.DEADLINE,
                    notificationId = notificationId(kind, cycle.id, userId),
                    title = title,
                    body = body,
                    sharedExpenseId = expense.id,
                )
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

            fun notificationId(
                kind: DeadlineReminderKind,
                cycleId: String,
                userId: String,
            ): Int {
                val hash = "$kind:$cycleId:$userId".hashCode()
                return if (hash == 0) 1 else hash
            }
        }
    }
