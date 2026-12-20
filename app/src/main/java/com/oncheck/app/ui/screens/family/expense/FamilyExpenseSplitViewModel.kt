package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.AllocatedShare
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.PercentShare
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareSplit
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SplitMethod
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SharedExpenseRepository
import com.oncheck.app.ui.common.UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

data class SplitParticipant(
    val memberId: String,
    val userId: String,
    val isCurrentUser: Boolean,
    val selected: Boolean,
    val amountInput: String,
    val percentInput: String,
    val previewCents: Long?,
)

data class FamilyExpenseSplitContent(
    val title: String,
    val amountCents: Long,
    val mode: RegistrationMode,
    val method: SplitMethod,
    val participants: List<SplitParticipant>,
    val remainderNote: Boolean,
    val isSubmitting: Boolean,
    val errorMessage: String?,
    val completed: Boolean,
)

@HiltViewModel
class FamilyExpenseSplitViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val sessionManager: SessionManager,
        private val families: FamilyRepository,
        private val expenses: SharedExpenseRepository,
        private val profiles: ProfileRepository,
    ) : ViewModel() {
        private val expenseId: String = requireNotNull(savedStateHandle["expenseId"])

        private val _uiState = MutableStateFlow<UiState<FamilyExpenseSplitContent>>(UiState.Loading)
        val uiState = _uiState.asStateFlow()

        private var expense: SharedExpense? = null
        private var cycleId: String? = null
        private var members: List<FamilyMember> = emptyList()
        private var actorUserId: String = ""

        init {
            viewModelScope.launch { load() }
        }

        fun onMethod(method: SplitMethod) {
            updateContent { it.copy(method = method, errorMessage = null).recalculated() }
        }

        fun onToggle(memberId: String) {
            updateContent { content ->
                val selectedCount = content.participants.count { it.selected }
                val target = content.participants.find { it.memberId == memberId } ?: return@updateContent content
                if (target.selected && selectedCount <= 1) {
                    content.copy(errorMessage = "Informe ao menos um participante.")
                } else {
                    content
                        .copy(
                            participants =
                                content.participants.map { row ->
                                    if (row.memberId == memberId) row.copy(selected = !row.selected) else row
                                },
                            errorMessage = null,
                        ).recalculated()
                }
            }
        }

        fun onAmountChange(
            memberId: String,
            amount: String,
        ) {
            updateContent { content ->
                content
                    .copy(
                        participants =
                            content.participants.map { row ->
                                if (row.memberId == memberId) {
                                    row.copy(amountInput = MoneyFormatter.maskAmountInput(amount))
                                } else {
                                    row
                                }
                            },
                        errorMessage = null,
                    ).recalculated()
            }
        }

        fun onPercentChange(
            memberId: String,
            percent: String,
        ) {
            updateContent { content ->
                content
                    .copy(
                        participants =
                            content.participants.map { row ->
                                if (row.memberId == memberId) row.copy(percentInput = percent) else row
                            },
                        errorMessage = null,
                    ).recalculated()
            }
        }

        fun save() {
            val content = (_uiState.value as? UiState.Success)?.data ?: return
            if (content.isSubmitting || content.completed) return
            viewModelScope.launch {
                updateContent { it.copy(isSubmitting = true, errorMessage = null) }
                try {
                    val stored = expense ?: throw IllegalArgumentException(NOT_FOUND)
                    val cycle = cycleId ?: throw IllegalArgumentException(NOT_FOUND)
                    val shares =
                        if (stored.registrationMode == RegistrationMode.EACH_PAYS_OWN) {
                            content.participants.filter { it.selected }.map { row ->
                                Share(
                                    cycleId = cycle,
                                    memberId = row.memberId,
                                    amountCents = stored.amountCents,
                                    status = ShareStatus.PENDING,
                                )
                            }
                        } else {
                            expenses.updateExpense(stored.copy(splitMethod = content.method))
                            allocate(content).map { part ->
                                Share(
                                    cycleId = cycle,
                                    memberId = part.participantId,
                                    amountCents = part.amountCents,
                                    status = ShareStatus.PENDING,
                                )
                            }
                        }
                    require(shares.isNotEmpty()) { "Informe ao menos um participante." }
                    val creatorName =
                        try {
                            profiles.load().displayName.orEmpty()
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (ignored: Exception) {
                            ""
                        }
                    expenses.replaceShares(cycle, shares, creatorDisplayName = creatorName)
                    updateContent { it.copy(isSubmitting = false, completed = true) }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    updateContent {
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
                val stored = expenses.observeExpense(expenseId).first() ?: throw IllegalArgumentException(NOT_FOUND)
                val cycle =
                    expenses.observeCycles(stored.id).first().maxWithOrNull(
                        compareBy({ it.competenceYear }, { it.competenceMonth }),
                    ) ?: throw IllegalArgumentException(NOT_FOUND)
                val active =
                    families
                        .observeMembers(stored.familyId)
                        .first()
                        .filter { it.status == MemberStatus.ACTIVE }
                        .sortedWith(
                            compareBy<FamilyMember> { it.role.rank() }
                                .thenBy { it.userId != userId }
                                .thenBy { it.id },
                        )
                if (active.none { it.userId == userId }) throw IllegalArgumentException(NOT_FOUND)
                expense = stored
                cycleId = cycle.id
                members = active
                val existing = expenses.observeShares(cycle.id).first()
                val selectedIds =
                    existing.map { it.memberId }.toSet().ifEmpty { active.map { it.id }.toSet() }
                val content =
                    FamilyExpenseSplitContent(
                        title = stored.title,
                        amountCents = stored.amountCents,
                        mode = stored.registrationMode,
                        method = stored.splitMethod,
                        participants =
                            active.map { member ->
                                val share = existing.find { it.memberId == member.id }
                                SplitParticipant(
                                    memberId = member.id,
                                    userId = member.userId,
                                    isCurrentUser = member.userId == userId,
                                    selected = member.id in selectedIds,
                                    amountInput = share?.let { MoneyFormatter.formatPlain(it.amountCents) }.orEmpty(),
                                    percentInput = "",
                                    previewCents = share?.amountCents,
                                )
                            },
                        remainderNote = false,
                        isSubmitting = false,
                        errorMessage = null,
                        completed = false,
                    ).recalculated()
                _uiState.value = UiState.Success(content)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _uiState.value = UiState.Error(exception.message ?: LOAD_ERROR)
            }
        }

        private fun FamilyExpenseSplitContent.recalculated(): FamilyExpenseSplitContent {
            val selected = participants.filter { it.selected }
            if (selected.isEmpty()) return copy(remainderNote = false)
            if (mode == RegistrationMode.EACH_PAYS_OWN) {
                return copy(
                    participants =
                        participants.map { row ->
                            row.copy(previewCents = if (row.selected) amountCents else null)
                        },
                    remainderNote = false,
                    errorMessage = null,
                )
            }
            return try {
                val allocated = allocate(this)
                val byId = allocated.associateBy { it.participantId }
                val equal = method == SplitMethod.EQUAL
                val remainder =
                    equal && selected.size > 1 && amountCents % selected.size != 0L
                copy(
                    participants =
                        participants.map { row ->
                            row.copy(previewCents = byId[row.memberId]?.amountCents)
                        },
                    remainderNote = remainder,
                    errorMessage = null,
                )
            } catch (exception: Exception) {
                copy(
                    participants = participants.map { it.copy(previewCents = null) },
                    remainderNote = false,
                    errorMessage = exception.message,
                )
            }
        }

        private fun allocate(content: FamilyExpenseSplitContent): List<AllocatedShare> {
            val selected = content.participants.filter { it.selected }
            return when (content.method) {
                SplitMethod.EQUAL -> ShareSplit.divideEqually(content.amountCents, selected.map { it.memberId })
                SplitMethod.BY_AMOUNT ->
                    ShareSplit.divideByAmount(
                        content.amountCents,
                        selected.map { row ->
                            AllocatedShare(
                                participantId = row.memberId,
                                amountCents =
                                    MoneyFormatter.parseToCents(row.amountInput)
                                        ?: throw IllegalArgumentException("Informe o valor da despesa."),
                            )
                        },
                    )
                SplitMethod.BY_PERCENT ->
                    ShareSplit.divideByPercent(
                        content.amountCents,
                        selected.map { row ->
                            PercentShare(
                                participantId = row.memberId,
                                basisPoints =
                                    parseBasisPoints(row.percentInput)
                                        ?: throw IllegalArgumentException("O percentual deve fechar 100%."),
                            )
                        },
                    )
            }
        }

        private fun updateContent(transform: (FamilyExpenseSplitContent) -> FamilyExpenseSplitContent) {
            val current = (_uiState.value as? UiState.Success)?.data ?: return
            _uiState.value = UiState.Success(transform(current))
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
            const val SAVE_ERROR = "Não foi possível salvar a divisão."
            const val LOAD_ERROR = "Não foi possível carregar a despesa."
        }
    }

internal fun parseBasisPoints(raw: String): Int? {
    val compact = raw.trim().replace(',', '.')
    if (compact.isEmpty()) return null
    val value = compact.toBigDecimalOrNull() ?: return null
    if (value < BigDecimal.ZERO) return null
    return value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).intValueExact()
}
