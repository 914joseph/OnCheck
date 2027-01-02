package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceRules
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.SplitMethod
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SharedExpenseRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExpenseMemberChoice(
    val id: String,
    val isCurrentUser: Boolean,
    val role: FamilyRole,
)

data class FamilyExpenseCreateState(
    val isLoading: Boolean = true,
    val needsAccount: Boolean = false,
    val families: List<Family> = emptyList(),
    val familyId: String = "",
    val title: String = "",
    val amount: String = "",
    val mode: RegistrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
    val recurrence: Recurrence = Recurrence.ONCE,
    val dueDay: String = "",
    val permission: RecordingPermission = RecordingPermission.ALL_MEMBERS,
    val members: List<ExpenseMemberChoice> = emptyList(),
    val selectedRecorderIds: Set<String> = emptySet(),
    val date: String = todayIso(),
    val dueDate: String = todayIso(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val completedExpenseId: String? = null,
)

@HiltViewModel
class FamilyExpenseCreateViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val sessionManager: SessionManager,
        private val families: FamilyRepository,
        private val expenses: SharedExpenseRepository,
        private val events: EventRepository,
    ) : ViewModel() {
        private val initialFamilyId: String = savedStateHandle["familyId"] ?: ""
        private val initialTitle: String = savedStateHandle["title"] ?: ""
        private val initialAmountCents: Long = savedStateHandle["amountCents"] ?: -1L
        private val initialDate: String = savedStateHandle["date"] ?: ""
        private val stageId: String = savedStateHandle["stageId"] ?: ""
        private val initialMode: RegistrationMode =
            savedStateHandle.get<String>("mode")?.let { value ->
                RegistrationMode.entries.firstOrNull { it.name == value }
            } ?: RegistrationMode.ONE_PAYS_FOR_ALL

        private val _state =
            MutableStateFlow(
                FamilyExpenseCreateState(
                    familyId = initialFamilyId,
                    title = initialTitle,
                    amount =
                        if (initialAmountCents >= 0) {
                            MoneyFormatter.formatPlain(initialAmountCents)
                        } else {
                            ""
                        },
                    date = initialDate.ifBlank { todayIso() },
                    dueDate = initialDate.ifBlank { todayIso() },
                    mode = initialMode,
                ),
            )
        val state = _state.asStateFlow()

        init {
            viewModelScope.launch {
                sessionManager.session.collect { session ->
                    when (session) {
                        Session.Loading -> _state.update { it.copy(isLoading = true, needsAccount = false) }
                        Session.Undecided, Session.Guest ->
                            _state.update {
                                it.copy(isLoading = false, needsAccount = true, families = emptyList())
                            }
                        is Session.Authenticated -> loadFamilies(session.userId)
                    }
                }
            }
        }

        fun onFamilySelected(familyId: String) {
            _state.update { it.copy(familyId = familyId, errorMessage = null, selectedRecorderIds = emptySet()) }
            viewModelScope.launch {
                val userId = sessionManager.currentUserId() ?: return@launch
                loadMembers(familyId, userId)
            }
        }

        fun onRecurrenceChange(recurrence: Recurrence) {
            _state.update {
                it.copy(
                    recurrence = recurrence,
                    permission = RecordingPermission.ALL_MEMBERS,
                    selectedRecorderIds = emptySet(),
                    errorMessage = null,
                )
            }
        }

        fun onDueDayChange(dueDay: String) {
            _state.update {
                it.copy(dueDay = dueDay.filter(Char::isDigit).take(2), errorMessage = null)
            }
        }

        fun onPermissionChange(permission: RecordingPermission) {
            _state.update {
                it.copy(
                    permission = permission,
                    selectedRecorderIds =
                        if (permission == RecordingPermission.SPECIFIC_MEMBERS) {
                            it.selectedRecorderIds
                        } else {
                            emptySet()
                        },
                    errorMessage = null,
                )
            }
        }

        fun onRecorderToggled(memberId: String) {
            _state.update { current ->
                val selected =
                    if (memberId in current.selectedRecorderIds) {
                        current.selectedRecorderIds - memberId
                    } else {
                        current.selectedRecorderIds + memberId
                    }
                current.copy(selectedRecorderIds = selected, errorMessage = null)
            }
        }

        fun onTitleChange(title: String) {
            _state.update { it.copy(title = title, errorMessage = null) }
        }

        fun onAmountChange(amount: String) {
            _state.update { it.copy(amount = MoneyFormatter.maskAmountInput(amount), errorMessage = null) }
        }

        fun onModeChange(mode: RegistrationMode) {
            _state.update { it.copy(mode = mode, errorMessage = null) }
        }

        fun onDateChange(date: String) {
            _state.update { it.copy(date = date, errorMessage = null) }
        }

        fun onDueDateChange(dueDate: String) {
            _state.update { it.copy(dueDate = dueDate, errorMessage = null) }
        }

        fun save() {
            val current = _state.value
            if (current.isSubmitting || current.completedExpenseId != null) return
            viewModelScope.launch {
                _state.update { it.copy(isSubmitting = true, errorMessage = null) }
                try {
                    val userId = sessionManager.currentUserId() ?: throw IllegalArgumentException(ACCOUNT)
                    val familyId = current.familyId.ifBlank { throw IllegalArgumentException(NEED_FAMILY) }
                    val member =
                        families
                            .observeMembers(familyId)
                            .first()
                            .find { it.userId == userId && it.status == MemberStatus.ACTIVE }
                    if (member == null) throw IllegalArgumentException(NOT_FOUND)
                    val amountCents =
                        MoneyFormatter.parseToCents(current.amount)
                            ?: throw IllegalArgumentException(AMOUNT)
                    val monthly = current.recurrence == Recurrence.MONTHLY
                    val dueDay = if (monthly) current.dueDay.toIntOrNull() else null
                    if (monthly && (dueDay == null || dueDay !in 1..31)) throw IllegalArgumentException(DUE_DAY)
                    val permission =
                        if (monthly && current.mode == RegistrationMode.ONE_PAYS_FOR_ALL) {
                            current.permission
                        } else {
                            RecordingPermission.ALL_MEMBERS
                        }
                    val recorders =
                        if (permission == RecordingPermission.SPECIFIC_MEMBERS) {
                            current.selectedRecorderIds
                        } else {
                            emptySet()
                        }
                    if (monthly && current.mode == RegistrationMode.ONE_PAYS_FOR_ALL) {
                        FamilyRules.validateRecorders(permission, recorders)
                    }
                    val date = if (monthly) null else current.date.toLocalDateOrNull()
                    val due = if (monthly) null else current.dueDate.toLocalDateOrNull()
                    if (!monthly && date == null) throw IllegalArgumentException(DATE)
                    if (!monthly && due == null) throw IllegalArgumentException(DUE)
                    val today = RecurrenceRules.localDate(System.currentTimeMillis())
                    val competence =
                        if (monthly) {
                            RecurrenceRules.upcomingCompetence(today, dueDay!!)
                        } else {
                            date!!.year to date.monthValue
                        }
                    val dueAt =
                        if (monthly) {
                            RecurrenceRules.dueAtMillis(competence.first, competence.second, dueDay!!)
                        } else {
                            due!!.endOfDayMillis()
                        }
                    val expense =
                        SharedExpense(
                            familyId = familyId,
                            title = current.title,
                            amountCents = amountCents,
                            recurrence = current.recurrence,
                            dueDay = dueDay,
                            registrationMode = current.mode,
                            recordingPermission = permission,
                            splitMethod = SplitMethod.EQUAL,
                            createdBy = userId,
                        )
                    val cycle =
                        SharedExpenseCycle(
                            sharedExpenseId = expense.id,
                            competenceYear = competence.first,
                            competenceMonth = competence.second,
                            dueAt = dueAt,
                        )
                    expenses.saveExpenseWithCycle(expense, cycle, userId, recorderMemberIds = recorders)
                    // Nasceu de uma etapa do evento da família: a etapa aponta para ela.
                    if (stageId.isNotBlank()) events.attachSharedExpense(stageId, expense.id)
                    _state.update { it.copy(isSubmitting = false, completedExpenseId = expense.id) }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _state.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = exception.message ?: SAVE_ERROR,
                        )
                    }
                }
            }
        }

        private suspend fun loadFamilies(userId: String) {
            try {
                val list = families.observeFamilies(userId).first()
                val selected =
                    _state.value.familyId.ifBlank {
                        if (list.size == 1) list.single().id else ""
                    }
                _state.update { current ->
                    current.copy(
                        isLoading = false,
                        needsAccount = false,
                        families = list,
                        familyId = selected,
                    )
                }
                if (selected.isNotBlank()) loadMembers(selected, userId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _state.update {
                    it.copy(isLoading = false, errorMessage = exception.message ?: LOAD_ERROR)
                }
            }
        }

        private suspend fun loadMembers(
            familyId: String,
            userId: String,
        ) {
            val members =
                families
                    .observeMembers(familyId)
                    .first()
                    .filter { it.status == MemberStatus.ACTIVE }
                    .map { member ->
                        ExpenseMemberChoice(
                            id = member.id,
                            isCurrentUser = member.userId == userId,
                            role = member.role,
                        )
                    }
            _state.update { it.copy(members = members) }
        }

        private companion object {
            const val ACCOUNT = "Entre na sua conta para dividir com a família."
            const val NEED_FAMILY = "Crie uma família antes de dividir."
            const val NOT_FOUND = "Família não encontrada."
            const val AMOUNT = "Informe o valor da despesa."
            const val DATE = "Informe a data da despesa."
            const val DUE = "Informe um prazo válido."
            const val DUE_DAY = "Informe um dia de vencimento entre 1 e 31."
            const val SAVE_ERROR = "Não foi possível salvar a despesa."
            const val LOAD_ERROR = "Não foi possível carregar a família."
        }
    }
