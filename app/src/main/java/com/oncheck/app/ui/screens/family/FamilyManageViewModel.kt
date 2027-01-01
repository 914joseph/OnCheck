package com.oncheck.app.ui.screens.family

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyInviteRules
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.IssuedFamilyInvite
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Payment
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.EventFamilySyncRepository
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.FamilyInviteRepository
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SharedExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import java.security.SecureRandom
import javax.inject.Inject

data class FamilyMemberRow(
    val id: String,
    val userId: String,
    val role: FamilyRole,
    val isCurrentUser: Boolean,
    val canPromote: Boolean,
    val canDemote: Boolean,
    val canRemove: Boolean,
    val removalBlockedByPendingShare: Boolean,
)

data class FamilyEventRow(
    val seriesId: String,
    val name: String,
    val startsAt: Long,
    val endsAt: Long,
    val status: EventEditionStatus,
)

data class FamilyExpenseRow(
    val id: String,
    val title: String,
    val amountCents: Long,
    val status: CycleStatus?,
    val recurrence: Recurrence = Recurrence.ONCE,
    val recurrenceStatus: RecurrenceStatus = RecurrenceStatus.ACTIVE,
    val dueDay: Int? = null,
)

data class FamilyManageContent(
    val name: String,
    val photoPath: String?,
    val members: List<FamilyMemberRow>,
    val expenses: List<FamilyExpenseRow>,
    val events: List<FamilyEventRow>,
    val payableCents: Long,
    val receivableCents: Long,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val canLeave: Boolean,
    val leaveBlocked: Boolean,
    val leaveNeedsWarning: Boolean,
    val canInvite: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FamilyManageViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val sessionManager: SessionManager,
        private val repository: FamilyRepository,
        private val invites: FamilyInviteRepository,
        private val profiles: ProfileRepository,
        private val expenses: SharedExpenseRepository,
        private val events: EventRepository,
        private val familyEvents: EventFamilySyncRepository,
    ) : ViewModel() {
        private val familyId: String = requireNotNull(savedStateHandle["familyId"])
        private val random = SecureRandom()

        init {
            viewModelScope.launch {
                val userId = sessionManager.currentUserId() ?: return@launch
                try {
                    familyEvents.syncFamily(familyId, userId)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // A lista local continua visível se a publicação falhar.
                }
            }
        }

        private val _isSubmitting = MutableStateFlow(false)
        val isSubmitting = _isSubmitting.asStateFlow()

        private val _actionError = MutableStateFlow<String?>(null)
        val actionError = _actionError.asStateFlow()

        private val _closed = MutableStateFlow(false)
        val closed = _closed.asStateFlow()

        private val _issuedInvite = MutableStateFlow<IssuedFamilyInvite?>(null)
        val issuedInvite = _issuedInvite.asStateFlow()

        val uiState: StateFlow<UiState<FamilyManageContent>> =
            sessionManager.session
                .flatMapLatest { session ->
                    when (session) {
                        Session.Loading -> flowOf(UiState.Loading)
                        Session.Undecided, Session.Guest -> flowOf(UiState.Error(ACCOUNT))
                        is Session.Authenticated -> observe(session.userId)
                    }
                }.catch { exception ->
                    emit(UiState.Error(exception.message ?: LOAD_ERROR))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        fun dismissError() {
            _actionError.value = null
        }

        fun promote(memberId: String) = changeRole(memberId, FamilyRole.ADMIN)

        fun demote(memberId: String) = changeRole(memberId, FamilyRole.MEMBER)

        fun remove(memberId: String) =
            runAction {
                val (actor, members) = requireActor()
                val target = members.find { it.id == memberId } ?: throw IllegalArgumentException(NOT_FOUND)
                val pending = target.id in expenses.memberIdsWithPendingShares(listOf(target.id))
                if (!FamilyRules.canRemoveMember(actor.role, target.role, pending)) {
                    val message =
                        if (pending && FamilyRules.canRemoveMember(actor.role, target.role, false)) {
                            PENDING
                        } else {
                            CANNOT_REMOVE
                        }
                    throw IllegalArgumentException(message)
                }
                // As notas da pessoa saem dos eventos da família junto com ela. No servidor, o
                // gatilho de saída faz o mesmo para o que só está em outro aparelho.
                events.unlinkMember(familyId, target.userId)
                repository.updateMember(target.copy(status = MemberStatus.LEFT))
                publishDeparture(target.id)
            }

        fun leave() =
            runAction {
                val (actor, members) = requireActor()
                val soleOwner = actor.role == FamilyRole.OWNER && members.count { it.role == FamilyRole.OWNER } <= 1
                if (!FamilyRules.canLeave(actor.role, soleOwner)) {
                    throw IllegalArgumentException(SOLE_OWNER)
                }
                // Ainda como membro, para a apagem da foto ser aceita; quem já saiu não apaga nada.
                events.unlinkMember(familyId, actor.userId)
                repository.updateMember(actor.copy(status = MemberStatus.LEFT))
                publishDeparture(actor.id)
                _closed.value = true
            }

        /**
         * Sem rede, a saída vale neste aparelho. Uma remoção fica pendente e o dono ou um admin
         * publica na próxima sincronização do evento; a saída de quem saiu sozinho sem rede não
         * chega ao servidor depois, porque ele já não é membro para sincronizar.
         */
        private suspend fun publishDeparture(memberId: String) {
            try {
                familyEvents.publishMemberLeft(memberId, System.currentTimeMillis())
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: RemoteException) {
                // A saída local já foi gravada.
            }
        }

        fun invite() =
            runAction {
                val (actor, _) = requireActor()
                if (!FamilyRules.canManageInvites(actor.role)) {
                    throw IllegalArgumentException(INVITE_ROLE)
                }
                val name =
                    try {
                        profiles.load().displayName.orEmpty()
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (ignored: Exception) {
                        ""
                    }
                _issuedInvite.value =
                    invites.issueInvite(
                        familyId = familyId,
                        createdBy = actor.userId,
                        inviterName = name,
                        nextCode = { FamilyInviteRules.generateCode { bound -> random.nextInt(bound) } },
                    )
            }

        fun dismissInvite() {
            _issuedInvite.value = null
        }

        fun delete() =
            runAction {
                val (actor, _) = requireActor()
                if (!FamilyRules.canDeleteFamily(actor.role)) {
                    throw IllegalArgumentException(DELETE_ROLE)
                }
                repository.deleteFamily(familyId)
                _closed.value = true
            }

        private fun changeRole(
            memberId: String,
            newRole: FamilyRole,
        ) = runAction {
            val (actor, members) = requireActor()
            val target = members.find { it.id == memberId } ?: throw IllegalArgumentException(NOT_FOUND)
            if (!FamilyRules.canChangeRole(actor.role, target.role, newRole)) {
                throw IllegalArgumentException(CHANGE_ROLE)
            }
            repository.updateMember(target.copy(role = newRole))
        }

        private fun runAction(block: suspend () -> Unit) {
            if (_isSubmitting.value || _closed.value) return
            viewModelScope.launch {
                _isSubmitting.value = true
                _actionError.value = null
                try {
                    block()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _actionError.value = exception.message ?: ACTION_ERROR
                } finally {
                    _isSubmitting.value = false
                }
            }
        }

        private suspend fun requireActor(): Pair<FamilyMember, List<FamilyMember>> {
            val userId = sessionManager.currentUserId() ?: throw IllegalArgumentException(ACCOUNT)
            val members =
                repository
                    .observeMembers(familyId)
                    .first()
                    .filter { it.status == MemberStatus.ACTIVE }
            val actor = members.find { it.userId == userId } ?: throw IllegalArgumentException(NOT_FOUND)
            return actor to members
        }

        private fun observe(userId: String): Flow<UiState<FamilyManageContent>> =
            repository.observeFamily(familyId).flatMapLatest { family ->
                if (family == null) {
                    flowOf(UiState.Error(NOT_FOUND))
                } else {
                    repository
                        .observeMembers(familyId)
                        .flatMapLatest { members ->
                            val active = members.filter { it.status == MemberStatus.ACTIVE }
                            val actor = active.find { it.userId == userId }
                            if (actor == null) {
                                flowOf<UiState<FamilyManageContent>>(UiState.Error(NOT_FOUND))
                            } else {
                                combine(observeBoards(), observeFamilyEvents()) { boards, eventRows ->
                                    boards to eventRows
                                }.transform { (boards, eventRows) ->
                                    try {
                                        expenses.refreshCycleStatuses()
                                        expenses.ensureUpcomingCycles()
                                        expenses.refreshEachPaysOwnDeadlines(familyId = familyId)
                                    } catch (exception: CancellationException) {
                                        throw exception
                                    } catch (ignored: Exception) {
                                        // A lista continua visível se o aviso de prazo falhar.
                                    }
                                    val pending = expenses.memberIdsWithPendingShares(active.map { it.id })
                                    emit(
                                        UiState.Success(
                                            toContent(family, active, actor, pending, boards, eventRows),
                                        ),
                                    )
                                }
                            }
                        }
                }
            }

        private fun observeFamilyEvents(): Flow<List<FamilyEventRow>> =
            events.observeFamilySeries(familyId).flatMapLatest { seriesList ->
                if (seriesList.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    combine(
                        seriesList.map { series ->
                            events.observeEditions(series.id).map { editions ->
                                val edition = editions.maxByOrNull { it.startsAt } ?: return@map null
                                FamilyEventRow(
                                    seriesId = series.id,
                                    name = series.name,
                                    startsAt = edition.startsAt,
                                    endsAt = edition.endsAt,
                                    status = edition.status,
                                )
                            }
                        },
                    ) { rows -> rows.filterNotNull() }
                }
            }

        private fun observeBoards(): Flow<List<ExpenseBoard>> =
            expenses.observeExpenses(familyId).flatMapLatest { list ->
                if (list.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    combine(list.map { expense -> observeBoard(expense) }) { boards -> boards.toList() }
                }
            }

        private fun observeBoard(expense: SharedExpense): Flow<ExpenseBoard> =
            expenses.observeCycles(expense.id).flatMapLatest { cycles ->
                if (cycles.isEmpty()) {
                    flowOf(ExpenseBoard(expense, emptyList()))
                } else {
                    combine(
                        cycles.map { cycle ->
                            combine(
                                expenses.observeShares(cycle.id),
                                expenses.observePayments(cycle.id),
                            ) { shares, payments -> CycleBoard(cycle, shares, payments) }
                        },
                    ) { boards -> ExpenseBoard(expense, boards.toList()) }
                }
            }

        private fun toContent(
            family: Family,
            active: List<FamilyMember>,
            actor: FamilyMember,
            pendingIds: Set<String>,
            boards: List<ExpenseBoard>,
            eventRows: List<FamilyEventRow>,
        ): FamilyManageContent {
            val soleOwner = actor.role == FamilyRole.OWNER && active.count { it.role == FamilyRole.OWNER } <= 1
            val rows =
                active
                    .sortedWith(
                        compareBy<FamilyMember> { it.role.rank() }
                            .thenBy { it.userId != actor.userId }
                            .thenBy { it.userId },
                    ).map { member ->
                        val pending = member.id in pendingIds
                        val canRemove = FamilyRules.canRemoveMember(actor.role, member.role, pending)
                        FamilyMemberRow(
                            id = member.id,
                            userId = member.userId,
                            role = member.role,
                            isCurrentUser = member.userId == actor.userId,
                            canPromote = FamilyRules.canChangeRole(actor.role, member.role, FamilyRole.ADMIN),
                            canDemote = FamilyRules.canChangeRole(actor.role, member.role, FamilyRole.MEMBER),
                            canRemove = canRemove,
                            removalBlockedByPendingShare =
                                !canRemove && FamilyRules.canRemoveMember(actor.role, member.role, false),
                        )
                    }
            val ledger = ledger(actor.id, boards)
            return FamilyManageContent(
                name = family.name,
                photoPath = family.photoPath,
                members = rows,
                expenses = ledger.expenses,
                events = eventRows,
                payableCents = ledger.payableCents,
                receivableCents = ledger.receivableCents,
                canEdit = FamilyRules.canEditFamily(actor.role),
                canDelete = FamilyRules.canDeleteFamily(actor.role),
                canLeave = FamilyRules.canLeave(actor.role, soleOwner),
                leaveBlocked = soleOwner,
                leaveNeedsWarning = FamilyRules.leaveNeedsWarning(actor.id in pendingIds),
                canInvite = FamilyRules.canManageInvites(actor.role),
            )
        }

        private fun ledger(
            actorId: String,
            boards: List<ExpenseBoard>,
        ): FamilyLedger {
            var payable = 0L
            var receivable = 0L
            val rows =
                boards
                    .filter { board -> board.isActive() }
                    .sortedWith(
                        compareBy<ExpenseBoard, String>(String.CASE_INSENSITIVE_ORDER) { it.expense.title }
                            .thenBy { it.expense.id },
                    ).map { board ->
                        val latest = board.latestCycle()
                        FamilyExpenseRow(
                            id = board.expense.id,
                            title = board.expense.title,
                            amountCents = board.expense.amountCents,
                            status = latest?.status,
                            recurrence = board.expense.recurrence,
                            recurrenceStatus = board.expense.recurrenceStatus,
                            dueDay = board.expense.dueDay,
                        )
                    }
            boards.forEach { board ->
                board.cycles.forEach { cycle ->
                    val actorShare = cycle.shares.find { share -> share.memberId == actorId }
                    val actorPaid =
                        cycle.payments.any { payment -> payment.memberId == actorId } ||
                            actorShare?.status == ShareStatus.PAID
                    cycle.shares
                        .filter { share -> share.status == ShareStatus.PENDING }
                        .forEach { share ->
                            if (share.memberId == actorId) {
                                payable += share.amountCents
                            } else if (actorPaid) {
                                receivable += share.amountCents
                            }
                        }
                }
            }
            return FamilyLedger(rows, payable, receivable)
        }

        private fun ExpenseBoard.isActive(): Boolean {
            if (expense.recurrence == Recurrence.MONTHLY) return true
            val latest = latestCycle()
            return latest == null || latest.status != CycleStatus.PAID
        }

        private fun ExpenseBoard.latestCycle(): SharedExpenseCycle? =
            cycles
                .maxWithOrNull(
                    compareBy<CycleBoard> { it.cycle.competenceYear }.thenBy { it.cycle.competenceMonth },
                )?.cycle

        private fun FamilyRole.rank(): Int =
            when (this) {
                FamilyRole.OWNER -> 0
                FamilyRole.ADMIN -> 1
                FamilyRole.MEMBER -> 2
            }

        private companion object {
            const val ACCOUNT = "Entre na sua conta para criar uma família."
            const val NOT_FOUND = "Família não encontrada."
            const val CHANGE_ROLE = "Só o dono pode mudar o papel de um membro."
            const val PENDING = "Este membro tem cotas pendentes."
            const val CANNOT_REMOVE = "Não é possível remover este membro."
            const val SOLE_OWNER = "O único dono não pode sair da família."
            const val DELETE_ROLE = "Só o dono pode apagar a família."
            const val INVITE_ROLE = "Só o dono ou um admin pode convidar."
            const val ACTION_ERROR = "Não foi possível atualizar a família."
            const val LOAD_ERROR = "Não foi possível carregar a família."
        }
    }

private data class CycleBoard(
    val cycle: SharedExpenseCycle,
    val shares: List<Share>,
    val payments: List<Payment>,
)

private data class ExpenseBoard(
    val expense: SharedExpense,
    val cycles: List<CycleBoard>,
)

private data class FamilyLedger(
    val expenses: List<FamilyExpenseRow>,
    val payableCents: Long,
    val receivableCents: Long,
)
