package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.FamilyDao
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.PaymentDao
import com.oncheck.app.data.local.PaymentEntity
import com.oncheck.app.data.local.ShareDao
import com.oncheck.app.data.local.ShareEntity
import com.oncheck.app.data.local.SharedExpenseCycleDao
import com.oncheck.app.data.local.SharedExpenseCycleEntity
import com.oncheck.app.data.local.SharedExpenseDao
import com.oncheck.app.data.local.SharedExpenseEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.CycleRules
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.DeadlineReminderPlanner
import com.oncheck.app.domain.model.FamilyActor
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Payment
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.ReminderPolicy
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.domain.repository.DeadlineReminderScheduler
import com.oncheck.app.domain.repository.NoDeadlineReminderScheduler
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.PassiveReminderPreferences
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SharedExpenseRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SharedExpenseRepositoryImpl
    @Inject
    constructor(
        private val database: AppDatabase,
        private val expenseDao: SharedExpenseDao,
        private val cycleDao: SharedExpenseCycleDao,
        private val shareDao: ShareDao,
        private val paymentDao: PaymentDao,
        private val memberDao: FamilyMemberDao,
        private val familyDao: FamilyDao,
        private val notifications: NotificationRepository,
        private val preferences: ReminderPreferences = PassiveReminderPreferences,
        private val reminders: DeadlineReminderScheduler = NoDeadlineReminderScheduler,
    ) : SharedExpenseRepository {
        override fun observeExpenses(familyId: String): Flow<List<SharedExpense>> =
            expenseDao.observeByFamily(familyId).map { expenses -> expenses.map(SharedExpenseEntity::toDomain) }

        override fun observeExpense(id: String): Flow<SharedExpense?> =
            expenseDao.observeById(id).map { expense -> expense?.toDomain() }

        override suspend fun saveExpense(
            expense: SharedExpense,
            now: Long,
        ) {
            val stored = expense.validated()
            requireFamily(stored.familyId)
            expenseDao.insert(SharedExpenseEntity.fromDomain(stored, now))
        }

        override suspend fun saveExpenseWithCycle(
            expense: SharedExpense,
            cycle: SharedExpenseCycle,
            actorUserId: String,
            now: Long,
        ) {
            val stored = expense.validated()
            requireFamily(stored.familyId)
            requireActiveMember(stored.familyId, actorUserId)
            require(stored.createdBy == actorUserId) { "Informe o criador da família." }
            val storedCycle = cycle.validated()
            require(storedCycle.sharedExpenseId == stored.id) { "Ciclo não encontrado." }
            val duplicate =
                cycleDao.findByCompetence(
                    storedCycle.sharedExpenseId,
                    storedCycle.competenceYear,
                    storedCycle.competenceMonth,
                )
            require(duplicate == null || duplicate.id == storedCycle.id) { "Informe a competência." }
            val status =
                CycleRules.nextStatus(
                    CycleStatus.OPEN,
                    now,
                    storedCycle.dueAt,
                    emptyList(),
                )
            database.withTransaction {
                expenseDao.insert(SharedExpenseEntity.fromDomain(stored, now))
                cycleDao.insert(
                    SharedExpenseCycleEntity.fromDomain(storedCycle.copy(status = status), now),
                )
            }
            rescheduleReminders()
        }

        override suspend fun updateExpense(
            expense: SharedExpense,
            now: Long,
        ) {
            val stored = expense.validated()
            requireFamily(stored.familyId)
            val existing = requireExpense(stored.id)
            require(existing.familyId == stored.familyId && existing.createdBy == stored.createdBy) {
                "Despesa não encontrada."
            }
            expenseDao.update(
                existing.copy(
                    title = stored.title,
                    amountCents = stored.amountCents,
                    recurrence = stored.recurrence,
                    dueDay = stored.dueDay,
                    registrationMode = stored.registrationMode,
                    recordingPermission = stored.recordingPermission,
                    splitMethod = stored.splitMethod,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
        }

        override suspend fun deleteExpense(
            id: String,
            now: Long,
        ) {
            expenseDao.markDeleted(id, now)
            rescheduleReminders()
        }

        override fun observeCycles(expenseId: String): Flow<List<SharedExpenseCycle>> =
            cycleDao.observeByExpense(expenseId).map { cycles -> cycles.map(SharedExpenseCycleEntity::toDomain) }

        override suspend fun saveCycle(
            cycle: SharedExpenseCycle,
            now: Long,
        ) {
            val stored = cycle.validated()
            requireExpense(stored.sharedExpenseId)
            val duplicate =
                cycleDao.findByCompetence(
                    stored.sharedExpenseId,
                    stored.competenceYear,
                    stored.competenceMonth,
                )
            require(duplicate == null || duplicate.id == stored.id) { "Informe a competência." }
            val status = CycleRules.nextStatus(CycleStatus.OPEN, now, stored.dueAt, shareStatuses(stored.id))
            cycleDao.insert(SharedExpenseCycleEntity.fromDomain(stored.copy(status = status), now))
            rescheduleReminders()
        }

        override suspend fun updateCycle(
            cycle: SharedExpenseCycle,
            now: Long,
        ) {
            val stored = cycle.validated()
            val existing = cycleDao.findById(stored.id)
            require(existing != null && existing.deletedAt == null) { "Ciclo não encontrado." }
            require(existing.sharedExpenseId == stored.sharedExpenseId) { "Ciclo não encontrado." }
            val duplicate =
                cycleDao.findByCompetence(
                    stored.sharedExpenseId,
                    stored.competenceYear,
                    stored.competenceMonth,
                )
            require(duplicate == null || duplicate.id == stored.id) { "Informe a competência." }
            val next = CycleRules.nextStatus(existing.status, now, stored.dueAt, shareStatuses(stored.id))
            cycleDao.update(
                existing.copy(
                    competenceYear = stored.competenceYear,
                    competenceMonth = stored.competenceMonth,
                    dueAt = stored.dueAt,
                    status = next,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
            rescheduleReminders()
        }

        override suspend fun refreshCycleStatuses(now: Long) {
            cycleDao.findUnsettled().forEach { cycle ->
                val expense = expenseDao.findById(cycle.sharedExpenseId) ?: return@forEach
                if (expense.deletedAt != null) return@forEach
                val next = CycleRules.nextStatus(cycle.status, now, cycle.dueAt, shareStatuses(cycle.id))
                if (next == cycle.status) return@forEach
                cycleDao.update(
                    cycle.copy(
                        status = next,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING,
                    ),
                )
            }
            rescheduleReminders()
        }

        override fun observeShares(cycleId: String): Flow<List<Share>> =
            shareDao.observeByCycle(cycleId).map { shares -> shares.map(ShareEntity::toDomain) }

        override suspend fun memberIdsWithPendingShares(memberIds: Collection<String>): Set<String> {
            if (memberIds.isEmpty()) return emptySet()
            return shareDao.findMemberIdsWithStatus(memberIds.toList(), ShareStatus.PENDING).toSet()
        }

        override suspend fun replaceShares(
            cycleId: String,
            shares: List<Share>,
            now: Long,
            creatorDisplayName: String,
        ) {
            val cycle = cycleDao.findById(cycleId)
            require(cycle != null && cycle.deletedAt == null) { "Ciclo não encontrado." }
            val expense = requireExpense(cycle.sharedExpenseId)
            require(shares.all { it.cycleId == cycleId }) { "A cota não pertence ao ciclo." }
            require(shares.map(Share::memberId).distinct().size == shares.size) {
                "Participante repetido na divisão."
            }
            require(shares.all { it.amountCents >= 0 }) { "O valor não pode ser negativo." }
            shares.forEach { share -> requireMember(share.memberId, expense.familyId) }
            if (shares.isNotEmpty()) {
                when (expense.registrationMode) {
                    RegistrationMode.ONE_PAYS_FOR_ALL ->
                        require(shares.sumOf(Share::amountCents) == expense.amountCents) {
                            "A soma das cotas deve ser igual ao total."
                        }
                    RegistrationMode.EACH_PAYS_OWN ->
                        require(shares.all { it.amountCents == expense.amountCents }) {
                            "Cada cota deve ter o valor definido por pessoa."
                        }
                }
            }
            database.withTransaction {
                val current = shareDao.findByCycle(cycleId).associateBy { it.memberId }
                val incoming = shares.map(Share::memberId).toSet()
                current.values
                    .filter { it.deletedAt == null && it.memberId !in incoming }
                    .forEach { shareDao.markDeleted(it.id, now) }
                shares.forEach { share ->
                    val existing = current[share.memberId]
                    if (existing == null) {
                        shareDao.insert(ShareEntity.fromDomain(share, now))
                    } else {
                        shareDao.update(
                            existing.copy(
                                amountCents = share.amountCents,
                                status = share.status,
                                deletedAt = null,
                                updatedAt = now,
                                syncStatus = SyncStatus.PENDING,
                            ),
                        )
                    }
                }
            }
            if (expense.registrationMode == RegistrationMode.EACH_PAYS_OWN && shares.isNotEmpty()) {
                shares.forEach { share ->
                    val member = memberDao.findById(share.memberId) ?: return@forEach
                    if (member.deletedAt != null || member.status != MemberStatus.ACTIVE) return@forEach
                    notifications.notifyShareCharge(
                        audienceUserId = member.userId,
                        sharedExpenseId = expense.id,
                        expenseTitle = expense.title,
                        creatorName = creatorDisplayName,
                        shareCents = share.amountCents,
                        dueAt = cycle.dueAt,
                        cycleId = cycleId,
                    )
                }
            }
            rescheduleReminders()
        }

        override fun observePayments(cycleId: String): Flow<List<Payment>> =
            paymentDao.observeByCycle(cycleId).map { payments -> payments.map(PaymentEntity::toDomain) }

        override suspend fun savePayment(
            payment: Payment,
            now: Long,
        ) {
            val stored = payment.validated()
            val cycle = cycleDao.findById(stored.cycleId)
            require(cycle != null && cycle.deletedAt == null) { "Ciclo não encontrado." }
            val expense = requireExpense(cycle.sharedExpenseId)
            requireMember(stored.memberId, expense.familyId)
            paymentDao.insert(PaymentEntity.fromDomain(stored, now))
        }

        override suspend fun recordOnePaysForAllPayment(
            cycleId: String,
            actorUserId: String,
            payerMemberId: String,
            paidAt: Long,
            receiptPhotoPath: String?,
            payerDisplayName: String,
            paymentId: String,
            now: Long,
        ): Payment {
            val cycle = cycleDao.findById(cycleId)
            require(cycle != null && cycle.deletedAt == null) { "Ciclo não encontrado." }
            val expense = requireExpense(cycle.sharedExpenseId)
            require(expense.registrationMode == RegistrationMode.ONE_PAYS_FOR_ALL) {
                "Esta despesa não é um paga por todos."
            }
            val actor = requireActiveMember(expense.familyId, actorUserId)
            val payer = memberDao.findById(payerMemberId)
            require(
                payer != null &&
                    payer.deletedAt == null &&
                    payer.familyId == expense.familyId &&
                    payer.status == MemberStatus.ACTIVE,
            ) { "Membro não encontrado." }
            val creator =
                memberDao.findByFamilyAndUser(expense.familyId, expense.createdBy)
            require(
                FamilyRules.canRecordPayment(
                    recurrence = expense.recurrence,
                    mode = expense.registrationMode,
                    permission = expense.recordingPermission,
                    actor = FamilyActor(actor.id, actor.role, actor.status),
                    payerMemberId = payer.id,
                    expenseCreatorMemberId = creator?.id.orEmpty(),
                ),
            ) { "Você não pode registrar este pagamento." }
            require(paidAt > 0L) { "Informe a data do pagamento." }
            require(paymentDao.findByCycle(cycleId).isEmpty()) { "Este ciclo já tem um pagamento." }
            val currentShares = shareDao.findByCycle(cycleId).filter { it.deletedAt == null }
            require(currentShares.isNotEmpty()) { "Divida a despesa antes de registrar o pagamento." }
            require(currentShares.any { it.memberId == payer.id }) {
                "Quem pagou precisa participar da divisão."
            }
            require(paymentId.isNotBlank()) { "Informe o pagamento." }
            val payment =
                Payment(
                    id = paymentId,
                    cycleId = cycleId,
                    memberId = payer.id,
                    amountCents = expense.amountCents,
                    paidAt = paidAt,
                    receiptPhotoPath = receiptPhotoPath,
                ).validated()
            database.withTransaction {
                paymentDao.insert(PaymentEntity.fromDomain(payment, now))
                currentShares.forEach { share ->
                    val status =
                        if (share.memberId == payer.id) ShareStatus.PAID else ShareStatus.PENDING
                    shareDao.update(
                        share.copy(
                            status = status,
                            updatedAt = now,
                            syncStatus = SyncStatus.PENDING,
                        ),
                    )
                }
                val statuses =
                    currentShares.map { share ->
                        if (share.memberId == payer.id) ShareStatus.PAID else ShareStatus.PENDING
                    }
                val next =
                    CycleRules.nextStatus(cycle.status, now, cycle.dueAt, statuses)
                cycleDao.update(
                    cycle.copy(
                        status = next,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING,
                    ),
                )
                currentShares
                    .filter { it.memberId != payer.id }
                    .forEach { share ->
                        val member = memberDao.findById(share.memberId) ?: return@forEach
                        if (member.deletedAt != null || member.status != MemberStatus.ACTIVE) return@forEach
                        notifications.notifyShareDue(
                            audienceUserId = member.userId,
                            sharedExpenseId = expense.id,
                            expenseTitle = expense.title,
                            payerName = payerDisplayName,
                            shareCents = share.amountCents,
                            dueAt = cycle.dueAt,
                            paymentId = payment.id,
                        )
                    }
            }
            rescheduleReminders()
            return payment
        }

        override suspend fun recordEachPaysOwnPayment(
            cycleId: String,
            actorUserId: String,
            paidAt: Long,
            receiptPhotoPath: String?,
            payerDisplayName: String,
            paymentId: String,
            now: Long,
        ): Payment {
            val cycle = cycleDao.findById(cycleId)
            require(cycle != null && cycle.deletedAt == null) { "Ciclo não encontrado." }
            val expense = requireExpense(cycle.sharedExpenseId)
            require(expense.registrationMode == RegistrationMode.EACH_PAYS_OWN) {
                "Esta despesa não é cada um paga a sua."
            }
            val actor = requireActiveMember(expense.familyId, actorUserId)
            val creator = memberDao.findByFamilyAndUser(expense.familyId, expense.createdBy)
            require(
                FamilyRules.canRecordPayment(
                    recurrence = expense.recurrence,
                    mode = expense.registrationMode,
                    permission = expense.recordingPermission,
                    actor = FamilyActor(actor.id, actor.role, actor.status),
                    payerMemberId = actor.id,
                    expenseCreatorMemberId = creator?.id.orEmpty(),
                ),
            ) { "Você só pode registrar o próprio pagamento." }
            require(paidAt > 0L) { "Informe a data do pagamento." }
            require(paymentId.isNotBlank()) { "Informe o pagamento." }
            val currentShares = shareDao.findByCycle(cycleId).filter { it.deletedAt == null }
            require(currentShares.isNotEmpty()) { "Escolha os participantes antes de registrar o pagamento." }
            val ownShare =
                currentShares.find { it.memberId == actor.id }
                    ?: throw IllegalArgumentException("Você não participa desta despesa.")
            require(ownShare.status != ShareStatus.PAID) { "Você já registrou o seu pagamento." }
            require(paymentDao.findByCycle(cycleId).none { it.memberId == actor.id }) {
                "Você já registrou o seu pagamento."
            }
            val payment =
                Payment(
                    id = paymentId,
                    cycleId = cycleId,
                    memberId = actor.id,
                    amountCents = expense.amountCents,
                    paidAt = paidAt,
                    receiptPhotoPath = receiptPhotoPath,
                ).validated()
            database.withTransaction {
                paymentDao.insert(PaymentEntity.fromDomain(payment, now))
                shareDao.update(
                    ownShare.copy(
                        status = ShareStatus.PAID,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING,
                    ),
                )
                val statuses =
                    currentShares.map { share ->
                        if (share.memberId == actor.id) ShareStatus.PAID else share.status
                    }
                val next = CycleRules.nextStatus(cycle.status, now, cycle.dueAt, statuses)
                cycleDao.update(
                    cycle.copy(
                        status = next,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING,
                    ),
                )
                if (expense.createdBy != actorUserId) {
                    notifications.notifySharePaid(
                        audienceUserId = expense.createdBy,
                        sharedExpenseId = expense.id,
                        expenseTitle = expense.title,
                        payerName = payerDisplayName,
                        paymentId = payment.id,
                    )
                }
            }
            refreshEachPaysOwnDeadlines(expenseId = expense.id, now = now)
            rescheduleReminders()
            return payment
        }

        override suspend fun refreshEachPaysOwnDeadlines(
            familyId: String?,
            expenseId: String?,
            now: Long,
        ) {
            val expenses =
                when {
                    !expenseId.isNullOrBlank() ->
                        listOfNotNull(expenseDao.findById(expenseId)?.takeIf { it.deletedAt == null })
                    !familyId.isNullOrBlank() -> expenseDao.findByFamily(familyId)
                    else -> return
                }
            val leadDays =
                ReminderPolicy.leadDaysBefore(preferences.current(), SystemNotificationChannel.DEADLINES)
                    ?: ReminderPolicy.DEFAULT_LEAD_DAYS
            val leadMillis = leadDays * DeadlineReminderPlanner.DAY_MILLIS
            expenses.forEach { expense ->
                cycleDao.findByExpense(expense.id).filter { it.deletedAt == null }.forEach { cycle ->
                    if (cycle.status == CycleStatus.PAID) return@forEach
                    shareDao.findByCycle(cycle.id).filter { it.deletedAt == null }.forEach { share ->
                        if (share.status != ShareStatus.PENDING) return@forEach
                        val member = memberDao.findById(share.memberId) ?: return@forEach
                        if (member.deletedAt != null || member.status != MemberStatus.ACTIVE) return@forEach
                        if (now > cycle.dueAt) {
                            notifications.notifyShareOverdue(
                                audienceUserId = member.userId,
                                sharedExpenseId = expense.id,
                                expenseTitle = expense.title,
                                shareCents = share.amountCents,
                                dueAt = cycle.dueAt,
                                cycleId = cycle.id,
                            )
                        } else if (now >= cycle.dueAt - leadMillis) {
                            notifications.notifyShareReminder(
                                audienceUserId = member.userId,
                                sharedExpenseId = expense.id,
                                expenseTitle = expense.title,
                                shareCents = share.amountCents,
                                dueAt = cycle.dueAt,
                                cycleId = cycle.id,
                            )
                        }
                    }
                }
            }
        }

        override suspend fun updatePayment(
            payment: Payment,
            now: Long,
        ) {
            val stored = payment.validated()
            val existing = paymentDao.findById(stored.id)
            require(existing != null && existing.deletedAt == null) { "Ciclo não encontrado." }
            require(existing.cycleId == stored.cycleId && existing.memberId == stored.memberId) {
                "Ciclo não encontrado."
            }
            paymentDao.update(
                existing.copy(
                    amountCents = stored.amountCents,
                    paidAt = stored.paidAt,
                    receiptPhotoPath = stored.receiptPhotoPath,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
        }

        private suspend fun requireFamily(id: String) {
            val family = familyDao.findById(id)
            require(family != null && family.deletedAt == null) { "Família não encontrada." }
        }

        private suspend fun requireExpense(id: String): SharedExpenseEntity {
            val expense = expenseDao.findById(id)
            require(expense != null && expense.deletedAt == null) { "Despesa não encontrada." }
            return expense
        }

        private suspend fun requireMember(
            memberId: String,
            familyId: String,
        ) {
            val member = memberDao.findById(memberId)
            require(member != null && member.deletedAt == null && member.familyId == familyId) {
                "Membro não encontrado."
            }
        }

        private suspend fun rescheduleReminders() {
            try {
                reminders.rescheduleAll()
            } catch (exception: CancellationException) {
                throw exception
            } catch (ignored: Exception) {
                // A despesa já foi gravada. Falha ao agendar não desfaz o ciclo.
            }
        }

        private suspend fun shareStatuses(cycleId: String): List<ShareStatus> =
            shareDao.findByCycle(cycleId).filter { it.deletedAt == null }.map { it.status }

        private suspend fun requireActiveMember(
            familyId: String,
            userId: String,
        ) = memberDao.findByFamilyAndUser(familyId, userId).also { member ->
            require(
                member != null &&
                    member.deletedAt == null &&
                    member.status == MemberStatus.ACTIVE,
            ) { "Família não encontrada." }
        }!!
    }

private fun SharedExpense.validated(): SharedExpense {
    require(createdBy.isNotBlank()) { "Informe o criador da família." }
    require(amountCents >= 0) { "O valor não pode ser negativo." }
    FamilyRules.validateSchedule(recurrence, dueDay)
    return copy(title = FamilyRules.normalizeTitle(title))
}

private fun SharedExpenseCycle.validated(): SharedExpenseCycle {
    CycleRules.validateCompetence(competenceYear, competenceMonth)
    require(dueAt > 0L) { "Informe um prazo válido." }
    return this
}

private fun Payment.validated(): Payment {
    require(amountCents >= 0) { "O valor não pode ser negativo." }
    require(paidAt > 0L) { "Informe a data do pagamento." }
    return copy(receiptPhotoPath = receiptPhotoPath.blankToNull())
}
