package com.oncheck.app.ui.screens.family

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.testing.FakeFamilyInviteRepository
import com.oncheck.app.testing.FakeFamilyRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.FakeSharedExpenseRepository
import com.oncheck.app.testing.authenticatedSession
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyManageViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the owner promotes a member to admin and demotes them back`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            val member = repository.saveActiveMember(family.id, "member", FamilyRole.MEMBER)
            val viewModel = manageViewModel(repository, family.id, "owner")
            val before = collectContent(viewModel).members.first { it.userId == "member" }

            assertTrue(before.canPromote)
            assertFalse(before.canDemote)
            viewModel.promote(member.id)
            runCurrent()

            assertEquals(FamilyRole.ADMIN, roleOf(repository, family.id, "member"))
            viewModel.demote(member.id)
            runCurrent()

            assertEquals(FamilyRole.MEMBER, roleOf(repository, family.id, "member"))
        }

    @Test
    fun `a member cannot promote or delete and an admin cannot delete`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            val member = repository.saveActiveMember(family.id, "member", FamilyRole.MEMBER)
            repository.saveActiveMember(family.id, "admin", FamilyRole.ADMIN)

            val memberView = manageViewModel(repository, family.id, "member")
            val memberContent = collectContent(memberView)
            assertFalse(memberContent.canEdit)
            assertFalse(memberContent.canInvite)
            assertFalse(memberContent.canDelete)
            assertFalse(memberContent.members.first { it.userId == "admin" }.canPromote)

            memberView.promote(member.id)
            runCurrent()
            memberView.delete()
            runCurrent()

            assertEquals("Só o dono pode apagar a família.", memberView.actionError.value)
            assertEquals(FamilyRole.MEMBER, roleOf(repository, family.id, "member"))
            assertEquals(family.id, repository.observeFamily(family.id).first()?.id)

            val adminView = manageViewModel(repository, family.id, "admin")
            collectContent(adminView)
            adminView.delete()
            runCurrent()

            assertEquals("Só o dono pode apagar a família.", adminView.actionError.value)
            assertFalse(adminView.closed.value)
        }

    @Test
    fun `a pending share blocks removal and a paid share does not`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = repository.createFamily("Casa", "owner")
            val member = repository.saveActiveMember(family.id, "member", FamilyRole.MEMBER)
            pendingShare(expenses, family.id, member.id)
            val blocked = manageViewModel(repository, family.id, "owner", expenses)
            val row = collectContent(blocked).members.first { it.id == member.id }

            assertFalse(row.canRemove)
            assertTrue(row.removalBlockedByPendingShare)
            blocked.remove(member.id)
            runCurrent()

            assertEquals("Este membro tem cotas pendentes.", blocked.actionError.value)
            assertEquals(MemberStatus.ACTIVE, statusOf(repository, family.id, "member"))

            val expenseId =
                expenses
                    .observeExpenses(family.id)
                    .first()
                    .single()
                    .id
            val cycleId =
                expenses
                    .observeCycles(expenseId)
                    .first()
                    .single()
                    .id
            expenses.replaceShares(cycleId, emptyList())
            val open = manageViewModel(repository, family.id, "owner", expenses)
            assertTrue(collectContent(open).members.first { it.id == member.id }.canRemove)

            open.remove(member.id)
            runCurrent()

            assertEquals(MemberStatus.LEFT, statusOf(repository, family.id, "member"))
            assertTrue(collectContent(open).members.none { it.id == member.id })
        }

    @Test
    fun `leaving with a pending share warns and still leaves`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = repository.createFamily("Casa", "owner")
            val member = repository.saveActiveMember(family.id, "member", FamilyRole.MEMBER)
            pendingShare(expenses, family.id, member.id)
            val viewModel = manageViewModel(repository, family.id, "member", expenses)
            val content = collectContent(viewModel)

            assertTrue(content.canLeave)
            assertTrue(content.leaveNeedsWarning)
            assertFalse(content.leaveBlocked)
            viewModel.leave()
            runCurrent()

            assertTrue(viewModel.closed.value)
            assertEquals(MemberStatus.LEFT, statusOf(repository, family.id, "member"))
            assertTrue(repository.observeFamilies("member").first().isEmpty())
        }

    @Test
    fun `the sole owner cannot leave and deletes only after confirmation`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            val viewModel = manageViewModel(repository, family.id, "owner")
            val content = collectContent(viewModel)

            assertTrue(content.leaveBlocked)
            assertFalse(content.canLeave)
            assertTrue(content.canDelete)
            assertEquals(FamilyRole.OWNER, content.members.single().role)
            assertTrue(content.members.single().isCurrentUser)

            viewModel.leave()
            runCurrent()

            assertEquals("O único dono não pode sair da família.", viewModel.actionError.value)
            assertFalse(viewModel.closed.value)
            assertEquals(listOf(family.id), repository.observeFamilies("owner").first().map { it.id })

            viewModel.delete()
            runCurrent()

            assertTrue(viewModel.closed.value)
            assertNull(repository.observeFamily(family.id).first())
        }

    @Test
    fun `the owner issues an invite with their name`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            val invites = FakeFamilyInviteRepository()
            invites.bindFamily(family.id, family.name, "owner")
            val viewModel = manageViewModel(repository, family.id, "owner", invites = invites)

            assertTrue(collectContent(viewModel).canInvite)
            viewModel.invite()
            runCurrent()

            val issued = viewModel.issuedInvite.value
            assertEquals("Ana", issued?.invite?.inviterName)
            assertEquals(family.id, issued?.invite?.familyId)
            assertTrue(issued?.link?.startsWith("oncheck://convite?code=") == true)
        }

    private fun TestScope.manageViewModel(
        repository: FakeFamilyRepository,
        familyId: String,
        userId: String,
        expenses: FakeSharedExpenseRepository = FakeSharedExpenseRepository(),
        invites: FakeFamilyInviteRepository = FakeFamilyInviteRepository(),
    ) = FamilyManageViewModel(
        SavedStateHandle(mapOf("familyId" to familyId)),
        FakeSessionManager(authenticatedSession(userId)),
        repository,
        invites,
        FakeProfiles(),
        expenses,
    )

    private fun TestScope.collectContent(viewModel: FamilyManageViewModel): FamilyManageContent {
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val state = viewModel.uiState.value
        assertTrue(state is UiState.Success)
        return (state as UiState.Success).data
    }

    private suspend fun roleOf(
        repository: FakeFamilyRepository,
        familyId: String,
        userId: String,
    ) = repository
        .observeMembers(familyId)
        .first()
        .first { it.userId == userId }
        .role

    private suspend fun statusOf(
        repository: FakeFamilyRepository,
        familyId: String,
        userId: String,
    ) = repository
        .observeMembers(familyId)
        .first()
        .first { it.userId == userId }
        .status

    private suspend fun pendingShare(
        expenses: FakeSharedExpenseRepository,
        familyId: String,
        memberId: String,
    ) {
        val expense =
            SharedExpense(
                familyId = familyId,
                title = "Aluguel",
                amountCents = 100,
                recurrence = Recurrence.ONCE,
                registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
                createdBy = "owner",
            )
        expenses.saveExpense(expense)
        val cycle =
            SharedExpenseCycle(
                sharedExpenseId = expense.id,
                competenceYear = 2026,
                competenceMonth = 12,
                dueAt = 2_000,
            )
        expenses.saveCycle(cycle)
        expenses.replaceShares(
            cycle.id,
            listOf(Share(cycleId = cycle.id, memberId = memberId, amountCents = 100)),
        )
    }
}

private class FakeProfiles : ProfileRepository {
    override suspend fun load() = UserProfile(displayName = "Ana", avatarJpeg = null)

    override suspend fun updateDisplayName(raw: String) = raw

    override suspend fun updateAvatar(jpeg: ByteArray) = Unit
}

private suspend fun FakeFamilyRepository.saveActiveMember(
    familyId: String,
    userId: String,
    role: FamilyRole,
): FamilyMember {
    val member = FamilyMember(familyId = familyId, userId = userId, role = role)
    saveMember(member)
    return observeMembers(familyId).first().first { it.userId == userId }
}
