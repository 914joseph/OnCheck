package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.FamilyActor
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.PaymentReceiptRepository
import com.oncheck.app.domain.repository.ReceiptImage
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExpenseShareRow(
    val memberId: String,
    val isCurrentUser: Boolean,
    val amountCents: Long,
    val status: ShareStatus,
    val receipt: ReceiptImage? = null,
)

data class FamilyExpenseDetailContent(
    val familyId: String,
    val title: String,
    val amountCents: Long,
    val mode: RegistrationMode,
    val dateLabel: String,
    val dueLabel: String,
    val status: CycleStatus,
    val payerLabelCurrentUser: Boolean?,
    val paid: Boolean,
    val paidCount: Int,
    val participantCount: Int,
    val shares: List<ExpenseShareRow>,
    val receipt: ReceiptImage?,
    val payableCents: Long,
    val receivableCents: Long,
    val needsSplit: Boolean,
    val canPay: Boolean,
    val canDelete: Boolean,
    val deleted: Boolean,
    val deleteError: String?,
    val recurrence: Recurrence = Recurrence.ONCE,
    val recurrenceStatus: RecurrenceStatus = RecurrenceStatus.ACTIVE,
    val dueDay: Int? = null,
    val history: List<CycleHistoryRow> = emptyList(),
    val canManageRecurrence: Boolean = false,
    val permission: RecordingPermission = RecordingPermission.ALL_MEMBERS,
    val canEditPermission: Boolean = false,
    val recorders: List<RecorderChoice> = emptyList(),
    val generationError: String? = null,
    val recordingBlocked: Boolean = false,
    val actionError: String? = null,
)

data class CycleHistoryRow(
    val label: String,
    val status: CycleStatus,
)

data class RecorderChoice(
    val memberId: String,
    val isCurrentUser: Boolean,
    val role: FamilyRole,
    val selected: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FamilyExpenseDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        sessionManager: SessionManager,
        private val families: FamilyRepository,
        private val expenses: SharedExpenseRepository,
        private val receipts: PaymentReceiptRepository,
    ) : ViewModel() {
        private val expenseId: String = requireNotNull(savedStateHandle["expenseId"])
        private val deleted = MutableStateFlow(false)
        private val deleteError = MutableStateFlow<String?>(null)
        private val generationError = MutableStateFlow<String?>(null)
        private val actionError = MutableStateFlow<String?>(null)
        private var actorUserId: String = ""
        private var familyId: String = ""

        val uiState: StateFlow<UiState<FamilyExpenseDetailContent>> =
            sessionManager.session
                .flatMapLatest { session ->
                    when (session) {
                        Session.Loading -> flowOf<UiState<FamilyExpenseDetailContent>>(UiState.Loading)
                        Session.Undecided, Session.Guest ->
                            flowOf<UiState<FamilyExpenseDetailContent>>(UiState.Error(ACCOUNT))
                        is Session.Authenticated -> observe(session.userId)
                    }
                }.catch { exception ->
                    emit(UiState.Error(exception.message ?: LOAD_ERROR))
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        fun pauseRecurrence() = changeRecurrence(RecurrenceStatus.PAUSED)

        fun resumeRecurrence() = changeRecurrence(RecurrenceStatus.ACTIVE)

        fun endRecurrence() = changeRecurrence(RecurrenceStatus.ENDED)

        fun updatePermission(
            permission: RecordingPermission,
            memberIds: Set<String>,
        ) {
            viewModelScope.launch {
                actionError.value = null
                try {
                    expenses.updateRecordingPermission(expenseId, actorUserId, permission, memberIds)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    actionError.value = exception.message ?: ACTION_ERROR
                }
            }
        }

        fun retryGeneration() {
            viewModelScope.launch {
                generationError.value = null
                try {
                    generationError.value = expenses.ensureUpcomingCycle(expenseId).errorMessage
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    generationError.value = exception.message ?: GENERATION_ERROR
                }
            }
        }

        fun deleteExpense() {
            if (deleted.value) return
            viewModelScope.launch {
                try {
                    receipts.deleteForExpense(expenseId, familyId, actorUserId)
                    deleteError.value = null
                    deleted.value = true
                    expenses.deleteExpense(expenseId)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    deleteError.value = exception.message ?: DELETE_ERROR
                }
            }
        }

        private fun observe(userId: String): Flow<UiState<FamilyExpenseDetailContent>> =
            expenses.observeExpense(expenseId).flatMapLatest { expense ->
                if (expense == null) {
                    deleted.flatMapLatest { gone ->
                        if (gone) {
                            flowOf(UiState.Success(deletedContent()))
                        } else {
                            flowOf<UiState<FamilyExpenseDetailContent>>(UiState.Error(NOT_FOUND))
                        }
                    }
                } else {
                    familyId = expense.familyId
                    actorUserId = userId
                    families.observeMembers(expense.familyId).flatMapLatest { members ->
                        val active = members.filter { it.status == MemberStatus.ACTIVE }
                        val actor = active.find { it.userId == userId }
                        if (actor == null) {
                            flowOf<UiState<FamilyExpenseDetailContent>>(UiState.Error(NOT_FOUND))
                        } else {
                            expenses.observeCycles(expense.id).flatMapLatest { cycles ->
                                val cycle = focusCycle(cycles)
                                if (cycle == null) {
                                    flowOf<UiState<FamilyExpenseDetailContent>>(UiState.Error(NOT_FOUND))
                                } else {
                                    combine(
                                        combine(
                                            expenses.observeShares(cycle.id),
                                            expenses.observePayments(cycle.id),
                                            expenses.observeRecorders(expense.id),
                                        ) { shares, payments, recorderRows ->
                                            Triple(shares, payments, recorderRows)
                                        },
                                        combine(
                                            deleted,
                                            deleteError,
                                            generationError,
                                            actionError,
                                        ) { gone, error, generation, action ->
                                            DetailFlags(gone, error, generation, action)
                                        },
                                    ) { rows, flags ->
                                        DetailSnapshot(rows.first, rows.second, rows.third, flags)
                                    }.transformLatest { snapshot ->
                                        try {
                                            expenses.refreshCycleStatuses()
                                            generationError.value =
                                                expenses.ensureUpcomingCycle(expense.id).errorMessage
                                            expenses.refreshEachPaysOwnDeadlines(expenseId = expense.id)
                                        } catch (exception: CancellationException) {
                                            throw exception
                                        } catch (ignored: Exception) {
                                            // O detalhe continua visível se o aviso de prazo falhar.
                                        }
                                        val payment = snapshot.payments.firstOrNull()
                                        val payer = payment?.let { paid -> members.find { it.id == paid.memberId } }
                                        var payable = 0L
                                        var receivable = 0L
                                        val actorPaid =
                                            snapshot.payments.any { it.memberId == actor.id } ||
                                                snapshot.shares.find { it.memberId == actor.id }?.status ==
                                                ShareStatus.PAID
                                        snapshot.shares
                                            .filter { it.status == ShareStatus.PENDING }
                                            .forEach { share ->
                                                if (share.memberId == actor.id) {
                                                    payable += share.amountCents
                                                } else if (actorPaid) {
                                                    receivable += share.amountCents
                                                }
                                            }
                                        val images = mutableMapOf<String, ReceiptImage>()
                                        snapshot.payments.forEach { paid ->
                                            val stored =
                                                receipts.retryUpload(
                                                    familyId = expense.familyId,
                                                    paymentId = paid.id,
                                                    storedPath = paid.receiptPhotoPath,
                                                    actorUserId = userId,
                                                )
                                            if (stored != null && stored != paid.receiptPhotoPath) {
                                                expenses.updatePayment(paid.copy(receiptPhotoPath = stored))
                                            }
                                            if (stored != null) {
                                                val image =
                                                    receipts.resolveImage(
                                                        familyId = expense.familyId,
                                                        paymentId = paid.id,
                                                        storedPath = stored,
                                                        actorUserId = userId,
                                                    )
                                                if (image.hasImage) images[paid.memberId] = image
                                            }
                                        }
                                        val eachPays = expense.registrationMode == RegistrationMode.EACH_PAYS_OWN
                                        val allowed = snapshot.recorders.map { it.memberId }.toSet()
                                        val creatorMemberId =
                                            members.find { it.userId == expense.createdBy }?.id.orEmpty()
                                        val canRecord =
                                            FamilyRules.canRecordPayment(
                                                recurrence = expense.recurrence,
                                                mode = expense.registrationMode,
                                                permission = expense.recordingPermission,
                                                actor = FamilyActor(actor.id, actor.role, actor.status),
                                                payerMemberId = actor.id,
                                                expenseCreatorMemberId = creatorMemberId,
                                                allowedMemberIds = allowed,
                                            )
                                        val actorShare = snapshot.shares.find { it.memberId == actor.id }
                                        val paidCount = snapshot.shares.count { it.status == ShareStatus.PAID }
                                        emit(
                                            UiState.Success(
                                                FamilyExpenseDetailContent(
                                                    familyId = expense.familyId,
                                                    title = expense.title,
                                                    amountCents = expense.amountCents,
                                                    mode = expense.registrationMode,
                                                    dateLabel =
                                                        "%02d/%04d".format(
                                                            cycle.competenceMonth,
                                                            cycle.competenceYear,
                                                        ),
                                                    dueLabel = cycle.dueAt.toDisplayDate(),
                                                    status = cycle.status,
                                                    payerLabelCurrentUser = payer?.userId == userId,
                                                    paid =
                                                        if (eachPays) {
                                                            paidCount == snapshot.shares.size &&
                                                                snapshot.shares.isNotEmpty()
                                                        } else {
                                                            payment != null
                                                        },
                                                    paidCount = paidCount,
                                                    participantCount = snapshot.shares.size,
                                                    shares =
                                                        snapshot.shares.map { share ->
                                                            ExpenseShareRow(
                                                                memberId = share.memberId,
                                                                isCurrentUser =
                                                                    members.find { it.id == share.memberId }?.userId ==
                                                                        userId,
                                                                amountCents = share.amountCents,
                                                                status = share.status,
                                                                receipt = images[share.memberId],
                                                            )
                                                        },
                                                    receipt = images.values.firstOrNull().takeUnless { eachPays },
                                                    payableCents = payable,
                                                    receivableCents = receivable,
                                                    needsSplit = snapshot.shares.isEmpty(),
                                                    canPay =
                                                        canRecord &&
                                                            if (eachPays) {
                                                                actorShare?.status == ShareStatus.PENDING
                                                            } else {
                                                                snapshot.shares.isNotEmpty() && payment == null
                                                            },
                                                    canDelete =
                                                        FamilyRules.canDeleteSharedExpense(
                                                            actor.role,
                                                            expense.createdBy == userId,
                                                        ),
                                                    deleted = snapshot.flags.gone,
                                                    deleteError = snapshot.flags.error,
                                                    recurrence = expense.recurrence,
                                                    recurrenceStatus = expense.recurrenceStatus,
                                                    dueDay = expense.dueDay,
                                                    history =
                                                        cycles.map { item ->
                                                            CycleHistoryRow(
                                                                label =
                                                                    "%02d/%04d".format(
                                                                        item.competenceMonth,
                                                                        item.competenceYear,
                                                                    ),
                                                                status = item.status,
                                                            )
                                                        },
                                                    canManageRecurrence =
                                                        expense.recurrence == Recurrence.MONTHLY &&
                                                            expense.createdBy == userId &&
                                                            expense.recurrenceStatus != RecurrenceStatus.ENDED,
                                                    permission = expense.recordingPermission,
                                                    canEditPermission =
                                                        expense.recurrence == Recurrence.MONTHLY &&
                                                            !eachPays &&
                                                            FamilyRules.canEditRecordingPermission(
                                                                FamilyActor(actor.id, actor.role, actor.status),
                                                                creatorMemberId,
                                                            ),
                                                    recorders =
                                                        active.map { member ->
                                                            RecorderChoice(
                                                                memberId = member.id,
                                                                isCurrentUser = member.userId == userId,
                                                                role = member.role,
                                                                selected = member.id in allowed,
                                                            )
                                                        },
                                                    generationError = snapshot.flags.generation,
                                                    recordingBlocked =
                                                        expense.recurrence == Recurrence.MONTHLY &&
                                                            !eachPays &&
                                                            !canRecord,
                                                    actionError = snapshot.flags.action,
                                                ),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

        private fun deletedContent() =
            FamilyExpenseDetailContent(
                familyId = familyId,
                title = "",
                amountCents = 0,
                mode = RegistrationMode.ONE_PAYS_FOR_ALL,
                dateLabel = "",
                dueLabel = "",
                status = CycleStatus.OPEN,
                payerLabelCurrentUser = null,
                paid = false,
                paidCount = 0,
                participantCount = 0,
                shares = emptyList(),
                receipt = null,
                payableCents = 0,
                receivableCents = 0,
                needsSplit = false,
                canPay = false,
                canDelete = false,
                deleted = true,
                deleteError = null,
            )

        private fun changeRecurrence(status: RecurrenceStatus) {
            viewModelScope.launch {
                actionError.value = null
                try {
                    expenses.updateRecurrenceStatus(expenseId, actorUserId, status)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    actionError.value = exception.message ?: ACTION_ERROR
                }
            }
        }

        private fun focusCycle(
            cycles: List<com.oncheck.app.domain.model.SharedExpenseCycle>,
        ): com.oncheck.app.domain.model.SharedExpenseCycle? {
            val open = cycles.filter { it.status != CycleStatus.PAID }
            val pool = open.ifEmpty { cycles }
            return pool.minWithOrNull(compareBy({ it.competenceYear }, { it.competenceMonth }))
        }

        private data class DetailFlags(
            val gone: Boolean,
            val error: String?,
            val generation: String?,
            val action: String?,
        )

        private data class DetailSnapshot(
            val shares: List<com.oncheck.app.domain.model.Share>,
            val payments: List<com.oncheck.app.domain.model.Payment>,
            val recorders: List<com.oncheck.app.domain.model.SharedExpenseRecorder>,
            val flags: DetailFlags,
        )

        private companion object {
            const val ACCOUNT = "Entre na sua conta para dividir com a família."
            const val NOT_FOUND = "Despesa não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar a despesa."
            const val DELETE_ERROR = "Não foi possível excluir a despesa."
            const val ACTION_ERROR = "Não foi possível atualizar a recorrência."
            const val GENERATION_ERROR = "Não foi possível gerar o próximo ciclo."
        }
    }
