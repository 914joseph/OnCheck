package com.oncheck.app.ui.screens.family

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.FamilyRepository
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class FamilyAuthorshipFilter { ALL, CREATED_BY_ME, CREATED_BY_OTHERS }

data class FamilySummary(
    val id: String,
    val name: String,
    val photoPath: String?,
    val canDelete: Boolean,
    val createdByMe: Boolean,
    val hasOverdue: Boolean = false,
)

data class FamilyHome(
    val signedIn: Boolean,
    val families: List<FamilySummary>,
    val hasAnyFamily: Boolean = families.isNotEmpty(),
    val authorshipFilter: FamilyAuthorshipFilter = FamilyAuthorshipFilter.ALL,
    val pendingCount: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FamilyListViewModel
    @Inject
    constructor(
        sessionManager: SessionManager,
        private val repository: FamilyRepository,
        private val expenses: SharedExpenseRepository,
    ) : ViewModel() {
        private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
        val selectedIds = _selectedIds.asStateFlow()

        private val _batchDeleteState = MutableStateFlow<UiState<List<String>>?>(null)
        val batchDeleteState = _batchDeleteState.asStateFlow()

        private val authorshipFilter = MutableStateFlow(FamilyAuthorshipFilter.ALL)

        private val loadedHome: StateFlow<UiState<FamilyHome>> =
            sessionManager.session
                .flatMapLatest { session ->
                    when (session) {
                        Session.Loading -> flowOf(UiState.Loading)
                        Session.Undecided, Session.Guest ->
                            flowOf(UiState.Success(FamilyHome(signedIn = false, families = emptyList())))
                        is Session.Authenticated ->
                            repository
                                .observeFamilies(session.userId)
                                .flatMapLatest { families -> home(session.userId, families) }
                                .catch { exception ->
                                    emit(UiState.Error(exception.message ?: LOAD_ERROR))
                                }
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        val uiState: StateFlow<UiState<FamilyHome>> =
            combine(loadedHome, authorshipFilter) { state, filter ->
                when (state) {
                    is UiState.Success ->
                        UiState.Success(
                            state.data.copy(
                                families = state.data.families.filter { family -> family.matches(filter) },
                                hasAnyFamily = state.data.families.isNotEmpty(),
                                authorshipFilter = filter,
                            ),
                        )
                    else -> state
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

        init {
            viewModelScope.launch {
                sessionManager.session.collect { session ->
                    if (session !is Session.Authenticated) return@collect
                    try {
                        expenses.refreshCycleStatuses()
                        expenses.ensureUpcomingCycles()
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (ignored: Exception) {
                        // A lista continua visível se a conferência do prazo falhar.
                    }
                }
            }
            viewModelScope.launch {
                uiState.collect { state ->
                    if (state is UiState.Success) {
                        val visible = state.data.families.mapTo(mutableSetOf()) { it.id }
                        _selectedIds.update { selected -> selected.filterTo(mutableSetOf()) { it in visible } }
                    }
                }
            }
        }

        fun filterBy(filter: FamilyAuthorshipFilter) {
            authorshipFilter.value = filter
        }

        fun toggleSelection(id: String) {
            if (id !in visibleFamilies()) return
            _selectedIds.update { selected -> if (id in selected) selected - id else selected + id }
        }

        fun selectAll() {
            val ids = visibleFamilies()
            if (ids.isEmpty()) return
            _selectedIds.value = ids
        }

        fun clearSelection() {
            _selectedIds.value = emptySet()
        }

        fun deleteSelected() {
            if (_batchDeleteState.value == UiState.Loading) return
            val visible = visibleSummaries().associateBy { it.id }
            val selected = _selectedIds.value.filter { it in visible }
            _selectedIds.value = selected.toSet()
            if (selected.isEmpty()) return
            val owned = selected.filter { visible.getValue(it).canDelete }
            val blocked = selected.filter { !visible.getValue(it).canDelete }
            if (owned.isEmpty()) {
                _batchDeleteState.value = UiState.Error(NOT_OWNER)
                return
            }
            viewModelScope.launch {
                _batchDeleteState.value = UiState.Loading
                val deleted = mutableListOf<String>()
                try {
                    for (id in owned) {
                        repository.deleteFamily(id)
                        deleted += id
                    }
                    _selectedIds.value = blocked.toSet()
                    _batchDeleteState.value = UiState.Success(deleted)
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _selectedIds.value = (selected - deleted.toSet()).toSet()
                    _batchDeleteState.value = UiState.Error(exception.message ?: DELETE_ERROR)
                }
            }
        }

        fun consumeBatchDeleteState() {
            _batchDeleteState.value = null
        }

        private fun visibleFamilies(): Set<String> = visibleSummaries().mapTo(mutableSetOf()) { it.id }

        private fun visibleSummaries(): List<FamilySummary> =
            (uiState.value as? UiState.Success)?.data?.families.orEmpty()

        private fun home(
            userId: String,
            families: List<Family>,
        ): Flow<UiState<FamilyHome>> =
            combine(
                summaries(userId, families),
                observeFamilyDeadlineIndicators(
                    userId = userId,
                    families = families,
                    membersOf = repository::observeMembers,
                    expensesOf = expenses::observeExpenses,
                    cyclesOf = expenses::observeCycles,
                    sharesOf = expenses::observeShares,
                ),
            ) { rows, indicators ->
                UiState.Success(
                    FamilyHome(
                        signedIn = true,
                        pendingCount = indicators.pendingCount,
                        families =
                            rows
                                .map { row -> row.copy(hasOverdue = row.id in indicators.overdueFamilyIds) }
                                .sortedWith(
                                    compareBy<FamilySummary, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
                                        .thenBy { it.id },
                                ),
                    ),
                )
            }

        private fun summaries(
            userId: String,
            families: List<Family>,
        ): Flow<List<FamilySummary>> {
            if (families.isEmpty()) return flowOf(emptyList())
            return combine(
                families.map { family ->
                    repository.observeMembers(family.id).map { members ->
                        summary(userId, family, members)
                    }
                },
            ) { summaries -> summaries.toList() }
        }

        private fun summary(
            userId: String,
            family: Family,
            members: List<FamilyMember>,
        ): FamilySummary {
            val actor =
                members.find { member ->
                    member.userId == userId && member.status == MemberStatus.ACTIVE
                }
            return FamilySummary(
                id = family.id,
                name = family.name,
                photoPath = family.photoPath,
                canDelete = actor != null && FamilyRules.canDeleteFamily(actor.role),
                createdByMe = family.creatorId == userId,
            )
        }

        private fun FamilySummary.matches(filter: FamilyAuthorshipFilter): Boolean =
            when (filter) {
                FamilyAuthorshipFilter.ALL -> true
                FamilyAuthorshipFilter.CREATED_BY_ME -> createdByMe
                FamilyAuthorshipFilter.CREATED_BY_OTHERS -> !createdByMe
            }

        private companion object {
            const val LOAD_ERROR = "Não foi possível carregar a família."
            const val NOT_OWNER = "Só o dono pode apagar a família."
            const val DELETE_ERROR = "Não foi possível excluir as famílias."
        }
    }
