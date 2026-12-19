package com.oncheck.app.ui.screens.family

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyInviteRules
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.FamilyRules
import com.oncheck.app.domain.model.IssuedFamilyInvite
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Session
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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

data class FamilyManageContent(
    val name: String,
    val photoPath: String?,
    val members: List<FamilyMemberRow>,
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
    ) : ViewModel() {
        private val familyId: String = requireNotNull(savedStateHandle["familyId"])
        private val random = SecureRandom()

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
                repository.updateMember(target.copy(status = MemberStatus.LEFT))
            }

        fun leave() =
            runAction {
                val (actor, members) = requireActor()
                val soleOwner = actor.role == FamilyRole.OWNER && members.count { it.role == FamilyRole.OWNER } <= 1
                if (!FamilyRules.canLeave(actor.role, soleOwner)) {
                    throw IllegalArgumentException(SOLE_OWNER)
                }
                repository.updateMember(actor.copy(status = MemberStatus.LEFT))
                _closed.value = true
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
                        .transform<List<FamilyMember>, UiState<FamilyManageContent>> { members ->
                            val active = members.filter { it.status == MemberStatus.ACTIVE }
                            val actor = active.find { it.userId == userId }
                            if (actor == null) {
                                emit(UiState.Error(NOT_FOUND))
                            } else {
                                val pending = expenses.memberIdsWithPendingShares(active.map { it.id })
                                emit(UiState.Success(toContent(family, active, actor, pending)))
                            }
                        }
                }
            }

        private fun toContent(
            family: Family,
            active: List<FamilyMember>,
            actor: FamilyMember,
            pendingIds: Set<String>,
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
            return FamilyManageContent(
                name = family.name,
                photoPath = family.photoPath,
                members = rows,
                canEdit = FamilyRules.canEditFamily(actor.role),
                canDelete = FamilyRules.canDeleteFamily(actor.role),
                canLeave = FamilyRules.canLeave(actor.role, soleOwner),
                leaveBlocked = soleOwner,
                leaveNeedsWarning = FamilyRules.leaveNeedsWarning(actor.id in pendingIds),
                canInvite = FamilyRules.canManageInvites(actor.role),
            )
        }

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
