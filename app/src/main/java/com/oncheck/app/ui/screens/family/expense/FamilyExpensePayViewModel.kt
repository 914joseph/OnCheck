package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.PaymentReceiptRepository
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SharedExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class PayParticipant(
    val memberId: String,
    val isCurrentUser: Boolean,
)

data class FamilyExpensePayContent(
    val title: String,
    val amountCents: Long,
    val mode: RegistrationMode,
    val participants: List<PayParticipant>,
    val payerMemberId: String,
    val receiptUri: String?,
    val isSubmitting: Boolean,
    val errorMessage: String?,
    val completed: Boolean,
)

@HiltViewModel
class FamilyExpensePayViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val sessionManager: SessionManager,
        private val families: FamilyRepository,
        private val expenses: SharedExpenseRepository,
        private val profiles: ProfileRepository,
        private val receipts: PaymentReceiptRepository,
    ) : ViewModel() {
        private val expenseId: String = requireNotNull(savedStateHandle["expenseId"])

        private val _uiState = MutableStateFlow<UiState<FamilyExpensePayContent>>(UiState.Loading)
        val uiState = _uiState.asStateFlow()

        private var cycleId: String? = null
        private var familyId: String = ""
        private var actorUserId: String = ""
        private var mode: RegistrationMode = RegistrationMode.ONE_PAYS_FOR_ALL

        init {
            viewModelScope.launch { load() }
        }

        fun onPayer(memberId: String) {
            update { it.copy(payerMemberId = memberId, errorMessage = null) }
        }

        fun onReceipt(uri: String?) {
            update { it.copy(receiptUri = uri, errorMessage = null) }
        }

        fun confirm() {
            val content = (_uiState.value as? UiState.Success)?.data ?: return
            if (content.isSubmitting || content.completed) return
            viewModelScope.launch {
                update { it.copy(isSubmitting = true, errorMessage = null) }
                val paymentId = UUID.randomUUID().toString()
                var storedPath: String? = null
                var paymentRecorded = false
                try {
                    val cycle = cycleId ?: throw IllegalArgumentException(NOT_FOUND)
                    storedPath = content.receiptUri?.let { receipts.saveLocal(it, paymentId) }
                    val name =
                        try {
                            profiles.load().displayName.orEmpty()
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (ignored: Exception) {
                            ""
                        }
                    val payment =
                        if (mode == RegistrationMode.EACH_PAYS_OWN) {
                            expenses.recordEachPaysOwnPayment(
                                cycleId = cycle,
                                actorUserId = actorUserId,
                                paidAt = System.currentTimeMillis(),
                                receiptPhotoPath = storedPath,
                                payerDisplayName = name,
                                paymentId = paymentId,
                            )
                        } else {
                            expenses.recordOnePaysForAllPayment(
                                cycleId = cycle,
                                actorUserId = actorUserId,
                                payerMemberId = content.payerMemberId,
                                paidAt = System.currentTimeMillis(),
                                receiptPhotoPath = storedPath,
                                payerDisplayName = name,
                                paymentId = paymentId,
                            )
                        }
                    paymentRecorded = true
                    if (storedPath != null) {
                        try {
                            val remotePath = receipts.upload(familyId, paymentId, actorUserId)
                            expenses.updatePayment(payment.copy(receiptPhotoPath = remotePath))
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (ignored: Exception) {
                            // O pagamento já está gravado. O detalhe tenta o envio de novo.
                        }
                    }
                    update { it.copy(isSubmitting = false, completed = true) }
                } catch (exception: CancellationException) {
                    if (storedPath != null && !paymentRecorded) receipts.deleteLocal(paymentId)
                    throw exception
                } catch (exception: Exception) {
                    if (storedPath != null && !paymentRecorded) receipts.deleteLocal(paymentId)
                    update {
                        it.copy(isSubmitting = false, errorMessage = exception.message ?: SAVE_ERROR)
                    }
                }
            }
        }

        private suspend fun load() {
            try {
                val session = sessionManager.session.first()
                val userId =
                    (session as? Session.Authenticated)?.userId
                        ?: throw IllegalArgumentException(ACCOUNT)
                actorUserId = userId
                val expense = expenses.observeExpense(expenseId).first() ?: throw IllegalArgumentException(NOT_FOUND)
                val cycle =
                    expenses.observeCycles(expense.id).first().maxWithOrNull(
                        compareBy({ it.competenceYear }, { it.competenceMonth }),
                    ) ?: throw IllegalArgumentException(NOT_FOUND)
                val shares = expenses.observeShares(cycle.id).first()
                if (shares.isEmpty()) {
                    throw IllegalArgumentException(
                        if (expense.registrationMode ==
                            RegistrationMode.EACH_PAYS_OWN
                        ) {
                            NEED_PARTICIPANTS
                        } else {
                            NEED_SPLIT
                        },
                    )
                }
                val members =
                    families
                        .observeMembers(expense.familyId)
                        .first()
                        .filter { it.status == MemberStatus.ACTIVE }
                val actor = members.find { it.userId == userId } ?: throw IllegalArgumentException(NOT_FOUND)
                val payments = expenses.observePayments(cycle.id).first()
                val participants =
                    shares
                        .mapNotNull { share -> members.find { it.id == share.memberId } }
                        .sortedWith(
                            compareBy<FamilyMember> { it.role.rank() }
                                .thenBy { it.userId != userId }
                                .thenBy { it.id },
                        ).map { member ->
                            PayParticipant(member.id, member.userId == userId)
                        }
                val defaultPayer: String
                val amountCents: Long
                if (expense.registrationMode == RegistrationMode.EACH_PAYS_OWN) {
                    val own = shares.find { it.memberId == actor.id } ?: throw IllegalArgumentException(NOT_IN)
                    if (own.status == ShareStatus.PAID || payments.any { it.memberId == actor.id }) {
                        throw IllegalArgumentException(ALREADY_OWN)
                    }
                    defaultPayer = actor.id
                    amountCents = own.amountCents
                } else {
                    if (payments.isNotEmpty()) throw IllegalArgumentException(ALREADY_PAID)
                    defaultPayer =
                        participants.find { it.isCurrentUser }?.memberId
                            ?: participants.first().memberId
                    amountCents = expense.amountCents
                }
                cycleId = cycle.id
                familyId = expense.familyId
                mode = expense.registrationMode
                _uiState.value =
                    UiState.Success(
                        FamilyExpensePayContent(
                            title = expense.title,
                            amountCents = amountCents,
                            mode = expense.registrationMode,
                            participants = participants,
                            payerMemberId = defaultPayer,
                            receiptUri = null,
                            isSubmitting = false,
                            errorMessage = null,
                            completed = false,
                        ),
                    )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _uiState.value = UiState.Error(exception.message ?: LOAD_ERROR)
            }
        }

        private fun update(transform: (FamilyExpensePayContent) -> FamilyExpensePayContent) {
            val current = (_uiState.value as? UiState.Success)?.data ?: return
            _uiState.update { UiState.Success(transform(current)) }
        }

        private fun FamilyRole.rank(): Int =
            when (this) {
                FamilyRole.OWNER -> 0
                FamilyRole.ADMIN -> 1
                FamilyRole.MEMBER -> 2
            }

        private companion object {
            const val ACCOUNT = "Entre na sua conta para dividir com a família."
            const val NOT_FOUND = "Despesa não encontrada."
            const val NEED_SPLIT = "Divida a despesa antes de registrar o pagamento."
            const val NEED_PARTICIPANTS = "Escolha os participantes antes de registrar o pagamento."
            const val ALREADY_PAID = "Este ciclo já tem um pagamento."
            const val ALREADY_OWN = "Você já registrou o seu pagamento."
            const val NOT_IN = "Você não participa desta despesa."
            const val SAVE_ERROR = "Não foi possível registrar o pagamento."
            const val LOAD_ERROR = "Não foi possível carregar a despesa."
        }
    }
