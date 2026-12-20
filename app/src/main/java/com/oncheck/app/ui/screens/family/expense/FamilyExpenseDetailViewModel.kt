package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.MemberStatus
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
)

data class FamilyExpenseDetailContent(
    val familyId: String,
    val title: String,
    val amountCents: Long,
    val dateLabel: String,
    val dueLabel: String,
    val status: CycleStatus,
    val payerLabelCurrentUser: Boolean?,
    val paid: Boolean,
    val shares: List<ExpenseShareRow>,
    val receipt: ReceiptImage?,
    val payableCents: Long,
    val receivableCents: Long,
    val needsSplit: Boolean,
    val canDelete: Boolean,
    val deleted: Boolean,
    val deleteError: String?,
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
                                val cycle =
                                    cycles.maxWithOrNull(
                                        compareBy({ it.competenceYear }, { it.competenceMonth }),
                                    )
                                if (cycle == null) {
                                    flowOf<UiState<FamilyExpenseDetailContent>>(UiState.Error(NOT_FOUND))
                                } else {
                                    combine(
                                        expenses.observeShares(cycle.id),
                                        expenses.observePayments(cycle.id),
                                        deleted,
                                        deleteError,
                                    ) { shares, payments, gone, error ->
                                        DetailSnapshot(shares, payments, gone, error)
                                    }.transformLatest { snapshot ->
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
                                        val stored =
                                            payment?.let { paid ->
                                                receipts.retryUpload(
                                                    familyId = expense.familyId,
                                                    paymentId = paid.id,
                                                    storedPath = paid.receiptPhotoPath,
                                                    actorUserId = userId,
                                                )
                                            }
                                        if (payment != null && stored != null && stored != payment.receiptPhotoPath) {
                                            expenses.updatePayment(payment.copy(receiptPhotoPath = stored))
                                        }
                                        val image =
                                            if (payment != null && stored != null) {
                                                receipts.resolveImage(
                                                    familyId = expense.familyId,
                                                    paymentId = payment.id,
                                                    storedPath = stored,
                                                    actorUserId = userId,
                                                )
                                            } else {
                                                null
                                            }
                                        emit(
                                            UiState.Success(
                                                FamilyExpenseDetailContent(
                                                    familyId = expense.familyId,
                                                    title = expense.title,
                                                    amountCents = expense.amountCents,
                                                    dateLabel =
                                                        "%02d/%04d".format(
                                                            cycle.competenceMonth,
                                                            cycle.competenceYear,
                                                        ),
                                                    dueLabel = cycle.dueAt.toDisplayDate(),
                                                    status = cycle.status,
                                                    payerLabelCurrentUser = payer?.userId == userId,
                                                    paid = payment != null,
                                                    shares =
                                                        snapshot.shares.map { share ->
                                                            ExpenseShareRow(
                                                                memberId = share.memberId,
                                                                isCurrentUser =
                                                                    members.find { it.id == share.memberId }?.userId ==
                                                                        userId,
                                                                amountCents = share.amountCents,
                                                                status = share.status,
                                                            )
                                                        },
                                                    receipt = image?.takeIf { it.hasImage },
                                                    payableCents = payable,
                                                    receivableCents = receivable,
                                                    needsSplit = snapshot.shares.isEmpty(),
                                                    canDelete =
                                                        FamilyRules.canDeleteSharedExpense(
                                                            actor.role,
                                                            expense.createdBy == userId,
                                                        ),
                                                    deleted = snapshot.gone,
                                                    deleteError = snapshot.error,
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
                dateLabel = "",
                dueLabel = "",
                status = CycleStatus.OPEN,
                payerLabelCurrentUser = null,
                paid = false,
                shares = emptyList(),
                receipt = null,
                payableCents = 0,
                receivableCents = 0,
                needsSplit = false,
                canDelete = false,
                deleted = true,
                deleteError = null,
            )

        private data class DetailSnapshot(
            val shares: List<com.oncheck.app.domain.model.Share>,
            val payments: List<com.oncheck.app.domain.model.Payment>,
            val gone: Boolean,
            val error: String?,
        )

        private companion object {
            const val ACCOUNT = "Entre na sua conta para dividir com a família."
            const val NOT_FOUND = "Despesa não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar a despesa."
            const val DELETE_ERROR = "Não foi possível excluir a despesa."
        }
    }
