package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.SplitMethod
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

data class FamilyExpenseCreateState(
    val isLoading: Boolean = true,
    val needsAccount: Boolean = false,
    val families: List<Family> = emptyList(),
    val familyId: String = "",
    val title: String = "",
    val amount: String = "",
    val mode: RegistrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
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
    ) : ViewModel() {
        private val initialFamilyId: String = savedStateHandle["familyId"] ?: ""
        private val initialTitle: String = savedStateHandle["title"] ?: ""
        private val initialAmountCents: Long = savedStateHandle["amountCents"] ?: -1L
        private val initialDate: String = savedStateHandle["date"] ?: ""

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
            _state.update { it.copy(familyId = familyId, errorMessage = null) }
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
                    val date = current.date.toLocalDateOrNull() ?: throw IllegalArgumentException(DATE)
                    val due = current.dueDate.toLocalDateOrNull() ?: throw IllegalArgumentException(DUE)
                    val expense =
                        SharedExpense(
                            familyId = familyId,
                            title = current.title,
                            amountCents = amountCents,
                            recurrence = Recurrence.ONCE,
                            dueDay = null,
                            registrationMode = current.mode,
                            recordingPermission = RecordingPermission.ALL_MEMBERS,
                            splitMethod = SplitMethod.EQUAL,
                            createdBy = userId,
                        )
                    val cycle =
                        SharedExpenseCycle(
                            sharedExpenseId = expense.id,
                            competenceYear = date.year,
                            competenceMonth = date.monthValue,
                            dueAt = due.endOfDayMillis(),
                        )
                    expenses.saveExpenseWithCycle(expense, cycle, userId)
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
                _state.update { current ->
                    val selected =
                        current.familyId.ifBlank {
                            if (list.size == 1) list.single().id else ""
                        }
                    current.copy(
                        isLoading = false,
                        needsAccount = false,
                        families = list,
                        familyId = selected,
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _state.update {
                    it.copy(isLoading = false, errorMessage = exception.message ?: LOAD_ERROR)
                }
            }
        }

        private companion object {
            const val ACCOUNT = "Entre na sua conta para dividir com a família."
            const val NEED_FAMILY = "Crie uma família antes de dividir."
            const val NOT_FOUND = "Família não encontrada."
            const val AMOUNT = "Informe o valor da despesa."
            const val DATE = "Informe a data da despesa."
            const val DUE = "Informe um prazo válido."
            const val SAVE_ERROR = "Não foi possível salvar a despesa."
            const val LOAD_ERROR = "Não foi possível carregar a família."
        }
    }
