package com.oncheck.app.testing

import com.oncheck.app.domain.model.CycleRules
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyActor
import com.oncheck.app.domain.model.FamilyInvite
import com.oncheck.app.domain.model.FamilyInviteLinks
import com.oncheck.app.domain.model.FamilyInviteRules
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.InviteActionResult
import com.oncheck.app.domain.model.InviteClosedReason
import com.oncheck.app.domain.model.InviteLookup
import com.oncheck.app.domain.model.InvitePreview
import com.oncheck.app.domain.model.InviteStatus
import com.oncheck.app.domain.model.IssuedFamilyInvite
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Payment
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceRules
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.SharedExpenseRecorder
import com.oncheck.app.domain.repository.CycleGenerationReport
import com.oncheck.app.domain.repository.FamilyInviteRepository
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.SharedExpenseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

class FakeFamilyRepository : FamilyRepository {
    private val families = MutableStateFlow<List<Family>>(emptyList())
    private val members = MutableStateFlow<List<FamilyMember>>(emptyList())

    override fun observeFamilies(userId: String): Flow<List<Family>> =
        combine(families, members) { familyRows, memberRows ->
            familyRows.filter { family ->
                memberRows.any { member ->
                    member.familyId == family.id &&
                        member.userId == userId &&
                        member.status == MemberStatus.ACTIVE
                }
            }
        }

    override fun observeFamily(id: String): Flow<Family?> = families.map { rows -> rows.find { it.id == id } }

    override fun observeMembers(familyId: String): Flow<List<FamilyMember>> =
        members.map { rows -> rows.filter { it.familyId == familyId } }

    override suspend fun createFamily(
        name: String,
        creatorUserId: String,
        photoPath: String?,
        now: Long,
    ): Family {
        val family =
            Family(
                name = FamilyRules.normalizeName(name),
                photoPath = photoPath?.trim()?.ifEmpty { null },
                creatorId = creatorUserId.trim(),
            )
        require(family.creatorId.isNotEmpty()) { "Informe o criador da família." }
        families.value = families.value + family
        members.value =
            members.value +
            FamilyMember(
                familyId = family.id,
                userId = family.creatorId,
                role = FamilyRole.OWNER,
                status = MemberStatus.ACTIVE,
            )
        return family
    }

    override suspend fun updateFamily(
        family: Family,
        now: Long,
    ) {
        require(families.value.any { it.id == family.id }) { "Família não encontrada." }
        val normalized = family.copy(name = FamilyRules.normalizeName(family.name))
        families.value = families.value.map { if (it.id == family.id) normalized else it }
    }

    override suspend fun deleteFamily(
        id: String,
        now: Long,
    ) {
        families.value = families.value.filterNot { it.id == id }
    }

    override suspend fun saveMember(
        member: FamilyMember,
        now: Long,
    ) {
        require(families.value.any { it.id == member.familyId }) { "Família não encontrada." }
        require(members.value.none { it.familyId == member.familyId && it.userId == member.userId }) {
            "Este usuário já faz parte da família."
        }
        members.value = members.value + member
    }

    override suspend fun updateMember(
        member: FamilyMember,
        now: Long,
    ) {
        require(members.value.any { it.id == member.id }) { "Família não encontrada." }
        members.value = members.value.map { if (it.id == member.id) member else it }
    }
}

class FakeFamilyInviteRepository : FamilyInviteRepository {
    private val invites = MutableStateFlow<List<FamilyInvite>>(emptyList())
    private val families = mutableMapOf<String, Pair<String, String>>()
    private val activeMembers = mutableMapOf<String, MutableSet<String>>()

    fun bindFamily(
        id: String,
        name: String,
        creatorId: String,
    ) {
        families[id] = name to creatorId
        activeMembers.getOrPut(id) { mutableSetOf() }.add(creatorId)
    }

    override fun observeInvites(familyId: String): Flow<List<FamilyInvite>> =
        invites.map { rows -> rows.filter { it.familyId == familyId } }

    override suspend fun findByCode(code: String): FamilyInvite? {
        val normalized = FamilyRules.normalizeInviteCode(code)
        return invites.value.find { it.code == normalized }
    }

    override suspend fun saveInvite(
        invite: FamilyInvite,
        now: Long,
    ) {
        val stored = invite.copy(code = FamilyRules.normalizeInviteCode(invite.code))
        require(invites.value.none { it.code == stored.code && it.id != stored.id }) {
            "Já existe um convite com esse código."
        }
        invites.value = invites.value + stored
    }

    override suspend fun updateInvite(
        invite: FamilyInvite,
        now: Long,
    ) {
        val stored = invite.copy(code = FamilyRules.normalizeInviteCode(invite.code))
        require(invites.value.any { it.id == stored.id }) { "Família não encontrada." }
        invites.value = invites.value.map { if (it.id == stored.id) stored else it }
    }

    override suspend fun issueInvite(
        familyId: String,
        createdBy: String,
        inviterName: String,
        now: Long,
        nextCode: () -> String,
    ): IssuedFamilyInvite {
        if (families[familyId] == null) throw IllegalArgumentException("Família não encontrada.")
        repeat(FamilyInviteRules.CODE_ATTEMPTS) {
            val code = FamilyRules.normalizeInviteCode(nextCode())
            if (invites.value.any { it.code == code }) return@repeat
            val invite =
                FamilyInvite(
                    familyId = familyId,
                    code = code,
                    expiresAt = FamilyInviteRules.expiresAt(now),
                    createdBy = createdBy,
                    inviterName = FamilyInviteRules.normalizeInviterName(inviterName),
                )
            invites.value = invites.value + invite
            return IssuedFamilyInvite(invite, FamilyInviteLinks.url(code))
        }
        throw IllegalArgumentException("Não foi possível gerar o convite.")
    }

    override suspend fun lookup(
        code: String,
        userId: String?,
        now: Long,
    ): InviteLookup =
        resolve(code, now).let { (invite, reason) ->
            if (reason != null) InviteLookup.Closed(reason) else open(invite!!)
        }

    override suspend fun accept(
        code: String,
        userId: String,
        memberName: String,
        now: Long,
    ): InviteActionResult {
        val (invite, reason) = resolve(code, now)
        if (reason != null) return InviteActionResult.Closed(reason)
        val current = invite!!
        val members = activeMembers.getOrPut(current.familyId) { mutableSetOf() }
        if (userId in members) return InviteActionResult.Closed(InviteClosedReason.ALREADY_MEMBER)
        members.add(userId)
        invites.value =
            invites.value.map {
                if (it.id == current.id) it.copy(status = InviteStatus.ACCEPTED, acceptedBy = userId) else it
            }
        return InviteActionResult.Joined(current.familyId)
    }

    override suspend fun decline(
        code: String,
        userId: String,
        now: Long,
    ): InviteActionResult {
        val (invite, reason) = resolve(code, now)
        if (reason != null) return InviteActionResult.Closed(reason)
        invites.value =
            invites.value.map {
                if (it.id == invite!!.id) it.copy(status = InviteStatus.DECLINED) else it
            }
        return InviteActionResult.Declined
    }

    private fun resolve(
        code: String,
        now: Long,
    ): Pair<FamilyInvite?, InviteClosedReason?> {
        val normalized =
            try {
                FamilyRules.normalizeInviteCode(code)
            } catch (exception: IllegalArgumentException) {
                return null to InviteClosedReason.NOT_FOUND
            }
        val invite = invites.value.find { it.code == normalized } ?: return null to InviteClosedReason.NOT_FOUND
        if (families[invite.familyId] == null) return invite to InviteClosedReason.FAMILY_GONE
        val closed = FamilyInviteRules.closedReason(invite.status, invite.expiresAt, now)
        if (closed == InviteClosedReason.EXPIRED && invite.status == InviteStatus.PENDING) {
            invites.value = invites.value.map { if (it.id == invite.id) it.copy(status = InviteStatus.EXPIRED) else it }
        }
        return invite to closed
    }

    private fun open(invite: FamilyInvite): InviteLookup.Open {
        val (name, _) = families.getValue(invite.familyId)
        return InviteLookup.Open(
            InvitePreview(
                code = invite.code,
                familyId = invite.familyId,
                familyName = name,
                inviterName = invite.inviterName,
            ),
        )
    }
}

class FakeSharedExpenseRepository : SharedExpenseRepository {
    private val expenses = MutableStateFlow<List<SharedExpense>>(emptyList())
    private val cycles = MutableStateFlow<List<SharedExpenseCycle>>(emptyList())
    private val shares = MutableStateFlow<List<Share>>(emptyList())
    private val payments = MutableStateFlow<List<Payment>>(emptyList())
    private val recorders = MutableStateFlow<List<SharedExpenseRecorder>>(emptyList())

    fun seed(expense: SharedExpense) {
        expenses.value = expenses.value.filterNot { it.id == expense.id } + expense
    }

    override fun observeExpenses(familyId: String): Flow<List<SharedExpense>> =
        expenses.map { rows -> rows.filter { it.familyId == familyId } }

    override fun observeExpense(id: String): Flow<SharedExpense?> = expenses.map { rows -> rows.find { it.id == id } }

    override suspend fun saveExpense(
        expense: SharedExpense,
        now: Long,
    ) {
        expenses.value = expenses.value + expense.checked()
    }

    override suspend fun saveExpenseWithCycle(
        expense: SharedExpense,
        cycle: SharedExpenseCycle,
        actorUserId: String,
        now: Long,
        recorderMemberIds: Set<String>,
    ) {
        require(actorUserId.isNotBlank()) { "Família não encontrada." }
        require(expense.createdBy == actorUserId) { "Informe o criador da família." }
        require(cycle.sharedExpenseId == expense.id) { "Ciclo não encontrado." }
        require(cycle.dueAt > 0L) { "Informe um prazo válido." }
        val applies =
            expense.recurrence == Recurrence.MONTHLY &&
                expense.registrationMode == RegistrationMode.ONE_PAYS_FOR_ALL
        if (applies) FamilyRules.validateRecorders(expense.recordingPermission, recorderMemberIds)
        saveExpense(expense, now)
        saveCycle(cycle, now)
        if (applies) {
            recorders.value =
                recorders.value.filter { it.sharedExpenseId != expense.id } +
                recorderMemberIds.map { memberId ->
                    SharedExpenseRecorder(sharedExpenseId = expense.id, memberId = memberId)
                }
        }
    }

    override suspend fun updateExpense(
        expense: SharedExpense,
        now: Long,
    ) {
        val current =
            expenses.value.find { it.id == expense.id }
                ?: throw IllegalArgumentException("Despesa não encontrada.")
        val stored =
            expense.checked().copy(
                recordingPermission = current.recordingPermission,
                recurrenceStatus = current.recurrenceStatus,
            )
        expenses.value = expenses.value.map { if (it.id == expense.id) stored else it }
    }

    override suspend fun deleteExpense(
        id: String,
        now: Long,
    ) {
        expenses.value = expenses.value.filterNot { it.id == id }
    }

    override fun observeCycles(expenseId: String): Flow<List<SharedExpenseCycle>> =
        cycles.map { rows -> rows.filter { it.sharedExpenseId == expenseId } }

    override suspend fun saveCycle(
        cycle: SharedExpenseCycle,
        now: Long,
    ) {
        require(cycle.dueAt > 0L) { "Informe um prazo válido." }
        val status = CycleRules.nextStatus(CycleStatus.OPEN, now, cycle.dueAt, shareStatuses(cycle.id))
        cycles.value = cycles.value + cycle.copy(status = status)
    }

    override suspend fun updateCycle(
        cycle: SharedExpenseCycle,
        now: Long,
    ) {
        val current = cycles.value.find { it.id == cycle.id } ?: throw IllegalArgumentException("Ciclo não encontrado.")
        val next = CycleRules.nextStatus(current.status, now, cycle.dueAt, shareStatuses(cycle.id))
        cycles.value = cycles.value.map { if (it.id == cycle.id) cycle.copy(status = next) else it }
    }

    override suspend fun refreshCycleStatuses(now: Long) {
        cycles.value =
            cycles.value.map { cycle ->
                val next = CycleRules.nextStatus(cycle.status, now, cycle.dueAt, shareStatuses(cycle.id))
                if (next == cycle.status) cycle else cycle.copy(status = next)
            }
    }

    override suspend fun ensureUpcomingCycle(
        expenseId: String,
        now: Long,
    ): CycleGenerationReport {
        val expense =
            expenses.value.find { it.id == expenseId }
                ?: return CycleGenerationReport(0, "Despesa não encontrada.")
        if (!RecurrenceRules.shouldGenerate(expense.recurrence, expense.recurrenceStatus)) {
            return CycleGenerationReport(0, null)
        }
        val dueDay = expense.dueDay ?: return CycleGenerationReport(0, "Informe um dia de vencimento entre 1 e 31.")
        val today = RecurrenceRules.localDate(now)
        val (year, month) = RecurrenceRules.upcomingCompetence(today, dueDay)
        val exists =
            cycles.value.any {
                it.sharedExpenseId == expenseId && it.competenceYear == year && it.competenceMonth == month
            }
        if (exists) return CycleGenerationReport(0, null)
        val cycle =
            SharedExpenseCycle(
                sharedExpenseId = expenseId,
                competenceYear = year,
                competenceMonth = month,
                dueAt = RecurrenceRules.dueAtMillis(year, month, dueDay),
            )
        val source =
            cycles.value
                .filter { it.sharedExpenseId == expenseId }
                .maxWithOrNull(
                    compareBy<SharedExpenseCycle> { it.competenceYear }.thenBy { it.competenceMonth },
                )
        cycles.value = cycles.value + cycle
        if (source != null) {
            val copied =
                shares.value.filter { it.cycleId == source.id }.map { share ->
                    share.copy(
                        id = UUID.randomUUID().toString(),
                        cycleId = cycle.id,
                        status = ShareStatus.PENDING,
                    )
                }
            shares.value = shares.value + copied
        }
        return CycleGenerationReport(1, null)
    }

    override suspend fun ensureUpcomingCycles(now: Long): CycleGenerationReport {
        var created = 0
        var error: String? = null
        expenses.value
            .filter { RecurrenceRules.shouldGenerate(it.recurrence, it.recurrenceStatus) }
            .forEach { expense ->
                val report = ensureUpcomingCycle(expense.id, now)
                created += report.created
                if (error == null) error = report.errorMessage
            }
        return CycleGenerationReport(created, error)
    }

    override fun observeRecorders(expenseId: String): Flow<List<SharedExpenseRecorder>> =
        recorders.map { rows -> rows.filter { it.sharedExpenseId == expenseId } }

    override suspend fun updateRecordingPermission(
        expenseId: String,
        actorUserId: String,
        permission: RecordingPermission,
        memberIds: Set<String>,
        now: Long,
    ) {
        val expense =
            expenses.value.find { it.id == expenseId } ?: throw IllegalArgumentException("Despesa não encontrada.")
        require(
            expense.recurrence == Recurrence.MONTHLY &&
                expense.registrationMode == RegistrationMode.ONE_PAYS_FOR_ALL,
        ) {
            "A permissão de registro vale para a despesa mensal em que um paga por todos."
        }
        require(expense.createdBy == actorUserId) { "Só o criador altera quem pode registrar." }
        FamilyRules.validateRecorders(permission, memberIds)
        expenses.value =
            expenses.value.map { if (it.id == expenseId) it.copy(recordingPermission = permission) else it }
        recorders.value =
            recorders.value.filter { it.sharedExpenseId != expenseId } +
            memberIds.map { memberId -> SharedExpenseRecorder(sharedExpenseId = expenseId, memberId = memberId) }
    }

    override suspend fun updateRecurrenceStatus(
        expenseId: String,
        actorUserId: String,
        status: RecurrenceStatus,
        now: Long,
    ) {
        val expense =
            expenses.value.find { it.id == expenseId } ?: throw IllegalArgumentException("Despesa não encontrada.")
        require(expense.recurrence == Recurrence.MONTHLY) { "Despesa única não tem recorrência para pausar." }
        require(expense.createdBy == actorUserId) { "Só o criador altera a recorrência." }
        require(
            FamilyRules.canChangeRecurrenceStatus(
                actor = FamilyActor(actorUserId, FamilyRole.MEMBER, MemberStatus.ACTIVE),
                expenseCreatorMemberId = actorUserId,
                recurrence = expense.recurrence,
                from = expense.recurrenceStatus,
                to = status,
            ),
        ) {
            if (expense.recurrenceStatus == RecurrenceStatus.ENDED) {
                "Recorrência encerrada não volta."
            } else {
                "Não foi possível alterar a recorrência."
            }
        }
        expenses.value = expenses.value.map { if (it.id == expenseId) it.copy(recurrenceStatus = status) else it }
    }

    override fun observeShares(cycleId: String): Flow<List<Share>> =
        shares.map { rows -> rows.filter { it.cycleId == cycleId } }

    override suspend fun memberIdsWithPendingShares(memberIds: Collection<String>): Set<String> {
        if (memberIds.isEmpty()) return emptySet()
        val ids = memberIds.toSet()
        return shares.value
            .filter { share -> share.memberId in ids && share.status == ShareStatus.PENDING }
            .map { it.memberId }
            .toSet()
    }

    override suspend fun replaceShares(
        cycleId: String,
        shares: List<Share>,
        now: Long,
        creatorDisplayName: String,
    ) {
        val cycle = cycles.value.find { it.id == cycleId } ?: throw IllegalArgumentException("Ciclo não encontrado.")
        val expense =
            expenses.value.find { it.id == cycle.sharedExpenseId }
                ?: throw IllegalArgumentException("Despesa não encontrada.")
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
        val kept = this.shares.value.filterNot { it.cycleId == cycleId }
        this.shares.value = kept + shares
    }

    override fun observePayments(cycleId: String): Flow<List<Payment>> =
        payments.map { rows -> rows.filter { it.cycleId == cycleId } }

    override suspend fun savePayment(
        payment: Payment,
        now: Long,
    ) {
        require(payment.amountCents >= 0) { "O valor não pode ser negativo." }
        payments.value = payments.value + payment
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
        require(actorUserId.isNotBlank()) { "Família não encontrada." }
        val cycle = cycles.value.find { it.id == cycleId } ?: throw IllegalArgumentException("Ciclo não encontrado.")
        val expense =
            expenses.value.find { it.id == cycle.sharedExpenseId }
                ?: throw IllegalArgumentException("Despesa não encontrada.")
        require(expense.registrationMode == RegistrationMode.ONE_PAYS_FOR_ALL) {
            "Esta despesa não é um paga por todos."
        }
        if (
            expense.recurrence == Recurrence.MONTHLY &&
            expense.recordingPermission == RecordingPermission.CREATOR_ONLY &&
            actorUserId != expense.createdBy
        ) {
            throw IllegalArgumentException("Você não pode registrar este pagamento.")
        }
        require(paidAt > 0L) { "Informe a data do pagamento." }
        require(payments.value.none { it.cycleId == cycleId }) { "Este ciclo já tem um pagamento." }
        val current = shares.value.filter { it.cycleId == cycleId }
        require(current.isNotEmpty()) { "Divida a despesa antes de registrar o pagamento." }
        require(current.any { it.memberId == payerMemberId }) {
            "Quem pagou precisa participar da divisão."
        }
        val payment =
            Payment(
                id = paymentId,
                cycleId = cycleId,
                memberId = payerMemberId,
                amountCents = expense.amountCents,
                paidAt = paidAt,
                receiptPhotoPath = receiptPhotoPath,
            )
        payments.value = payments.value + payment
        shares.value =
            shares.value.map { share ->
                if (share.cycleId != cycleId) {
                    share
                } else if (share.memberId == payerMemberId) {
                    share.copy(status = ShareStatus.PAID)
                } else {
                    share.copy(status = ShareStatus.PENDING)
                }
            }
        val settled = shares.value.filter { it.cycleId == cycleId }.all { it.status == ShareStatus.PAID }
        if (settled) {
            cycles.value =
                cycles.value.map { row ->
                    if (row.id == cycleId) row.copy(status = com.oncheck.app.domain.model.CycleStatus.PAID) else row
                }
        }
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
        require(actorUserId.isNotBlank()) { "Família não encontrada." }
        val cycle = cycles.value.find { it.id == cycleId } ?: throw IllegalArgumentException("Ciclo não encontrado.")
        val expense =
            expenses.value.find { it.id == cycle.sharedExpenseId }
                ?: throw IllegalArgumentException("Despesa não encontrada.")
        require(expense.registrationMode == RegistrationMode.EACH_PAYS_OWN) {
            "Esta despesa não é cada um paga a sua."
        }
        require(paidAt > 0L) { "Informe a data do pagamento." }
        val current = shares.value.filter { it.cycleId == cycleId }
        require(current.isNotEmpty()) { "Escolha os participantes antes de registrar o pagamento." }
        val own =
            current.find { it.status == ShareStatus.PENDING }
                ?: throw IllegalArgumentException("Você já registrou o seu pagamento.")
        require(payments.value.none { it.cycleId == cycleId && it.memberId == own.memberId }) {
            "Você já registrou o seu pagamento."
        }
        val payment =
            Payment(
                id = paymentId,
                cycleId = cycleId,
                memberId = own.memberId,
                amountCents = expense.amountCents,
                paidAt = paidAt,
                receiptPhotoPath = receiptPhotoPath,
            )
        payments.value = payments.value + payment
        shares.value =
            shares.value.map { share ->
                if (share.id == own.id) share.copy(status = ShareStatus.PAID) else share
            }
        val settled = shares.value.filter { it.cycleId == cycleId }.all { it.status == ShareStatus.PAID }
        if (settled) {
            cycles.value =
                cycles.value.map { row ->
                    if (row.id == cycleId) row.copy(status = com.oncheck.app.domain.model.CycleStatus.PAID) else row
                }
        }
        return payment
    }

    override suspend fun refreshEachPaysOwnDeadlines(
        familyId: String?,
        expenseId: String?,
        now: Long,
    ) = Unit

    override suspend fun updatePayment(
        payment: Payment,
        now: Long,
    ) {
        require(payments.value.any { it.id == payment.id }) { "Ciclo não encontrado." }
        payments.value = payments.value.map { if (it.id == payment.id) payment else it }
    }

    private fun shareStatuses(cycleId: String): List<ShareStatus> =
        shares.value.filter { it.cycleId == cycleId }.map { it.status }

    private fun SharedExpense.checked(): SharedExpense {
        FamilyRules.validateSchedule(recurrence, dueDay)
        require(amountCents >= 0) { "O valor não pode ser negativo." }
        return copy(title = FamilyRules.normalizeTitle(title))
    }
}
