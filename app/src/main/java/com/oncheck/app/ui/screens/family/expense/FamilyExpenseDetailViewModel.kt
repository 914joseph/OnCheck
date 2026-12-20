package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SharedExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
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
    val receiptPhotoPath: String?,
    val payableCents: Long,
    val receivableCents: Long,
    val needsSplit: Boolean,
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
    ) : ViewModel() {
        private val expenseId: String = requireNotNull(savedStateHandle["expenseId"])

        val uiState: StateFlow<UiState<FamilyExpenseDetailContent>> =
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

        private fun observe(userId: String): Flow<UiState<FamilyExpenseDetailContent>> =
            expenses.observeExpense(expenseId).flatMapLatest { expense ->
                if (expense == null) {
                    flowOf(UiState.Error(NOT_FOUND))
                } else {
                    families.observeMembers(expense.familyId).flatMapLatest { members ->
                        val active = members.filter { it.status == MemberStatus.ACTIVE }
                        val actor = active.find { it.userId == userId }
                        if (actor == null) {
                            flowOf(UiState.Error(NOT_FOUND))
                        } else {
                            expenses.observeCycles(expense.id).flatMapLatest { cycles ->
                                val cycle =
                                    cycles.maxWithOrNull(
                                        compareBy({ it.competenceYear }, { it.competenceMonth }),
                                    )
                                if (cycle == null) {
                                    flowOf(UiState.Error(NOT_FOUND))
                                } else {
                                    combine(
                                        expenses.observeShares(cycle.id),
                                        expenses.observePayments(cycle.id),
                                    ) { shares, payments ->
                                        val payment = payments.firstOrNull()
                                        val payer = payment?.let { paid -> members.find { it.id == paid.memberId } }
                                        var payable = 0L
                                        var receivable = 0L
                                        val actorPaid =
                                            payments.any { it.memberId == actor.id } ||
                                                shares.find { it.memberId == actor.id }?.status == ShareStatus.PAID
                                        shares
                                            .filter { it.status == ShareStatus.PENDING }
                                            .forEach { share ->
                                                if (share.memberId == actor.id) {
                                                    payable += share.amountCents
                                                } else if (actorPaid) {
                                                    receivable += share.amountCents
                                                }
                                            }
                                        UiState.Success(
                                            FamilyExpenseDetailContent(
                                                familyId = expense.familyId,
                                                title = expense.title,
                                                amountCents = expense.amountCents,
                                                dateLabel =
                                                    "%02d/%04d".format(cycle.competenceMonth, cycle.competenceYear),
                                                dueLabel = cycle.dueAt.toDisplayDate(),
                                                status = cycle.status,
                                                payerLabelCurrentUser = payer?.userId == userId,
                                                paid = payment != null,
                                                shares =
                                                    shares.map { share ->
                                                        ExpenseShareRow(
                                                            memberId = share.memberId,
                                                            isCurrentUser =
                                                                members.find { it.id == share.memberId }?.userId ==
                                                                    userId,
                                                            amountCents = share.amountCents,
                                                            status = share.status,
                                                        )
                                                    },
                                                receiptPhotoPath = payment?.receiptPhotoPath,
                                                payableCents = payable,
                                                receivableCents = receivable,
                                                needsSplit = shares.isEmpty(),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

        private companion object {
            const val ACCOUNT = "Entre na sua conta para dividir com a família."
            const val NOT_FOUND = "Despesa não encontrada."
            const val LOAD_ERROR = "Não foi possível carregar a despesa."
        }
    }
