package com.oncheck.app.ui.screens.family

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Payment
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.repository.EventFamilySyncRepository
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.testing.FakeEventRepository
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
    fun `uiState stays loading while the session is loading`() =
        runTest(dispatcher) {
            val viewModel =
                FamilyManageViewModel(
                    SavedStateHandle(mapOf("familyId" to "missing")),
                    FakeSessionManager(Session.Loading),
                    FakeFamilyRepository(),
                    FakeFamilyInviteRepository(),
                    FakeProfiles(),
                    FakeSharedExpenseRepository(),
                    FakeEventRepository(),
                    EventFamilySyncRepository.None,
                )

            assertEquals(UiState.Loading, viewModel.uiState.value)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()
            assertEquals(UiState.Loading, viewModel.uiState.value)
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
    fun `leaving unlinks the notes of who leaves from the family events`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            repository.saveActiveMember(family.id, "member", FamilyRole.MEMBER)
            val events = FakeEventRepository()
            val sync = RecordingEventSync()
            val viewModel =
                manageViewModel(repository, family.id, "member", events = events, sync = sync)
            collectContent(viewModel)

            viewModel.leave()
            runCurrent()

            assertEquals(listOf(family.id to "member"), events.unlinkedMembers)
            assertEquals(MemberStatus.LEFT, statusOf(repository, family.id, "member"))
            // O servidor precisa da saída: é o status dele que revoga as fotos do evento lá.
            assertEquals(listOf(memberIdOf(repository, family.id, "member")), sync.departures)
        }

    @Test
    fun `removing a member unlinks only that member's notes`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            val member = repository.saveActiveMember(family.id, "member", FamilyRole.MEMBER)
            val events = FakeEventRepository()
            val sync = RecordingEventSync()
            val viewModel =
                manageViewModel(repository, family.id, "owner", events = events, sync = sync)
            collectContent(viewModel)

            viewModel.remove(member.id)
            runCurrent()

            assertEquals(listOf(family.id to "member"), events.unlinkedMembers)
            assertEquals(listOf(member.id), sync.departures)
            assertEquals(MemberStatus.LEFT, statusOf(repository, family.id, "member"))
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
    fun `the detail shows accepted members, active expenses and the balance`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = repository.createFamily("Casa", "owner")
            val member = repository.saveActiveMember(family.id, "member", FamilyRole.MEMBER)
            repository.saveMember(
                FamilyMember(
                    familyId = family.id,
                    userId = "saiu",
                    role = FamilyRole.MEMBER,
                    status = MemberStatus.LEFT,
                ),
            )
            val ownerMember =
                repository.observeMembers(family.id).first().first { it.userId == "owner" }
            seedExpense(
                expenses = expenses,
                familyId = family.id,
                title = "Aluguel",
                amountCents = 300,
                status = CycleStatus.OPEN,
                shares =
                    listOf(
                        Share(
                            cycleId = "pending",
                            memberId = ownerMember.id,
                            amountCents = 100,
                            status = ShareStatus.PAID,
                        ),
                        Share(cycleId = "pending", memberId = member.id, amountCents = 200),
                    ),
                payments =
                    listOf(
                        Payment(
                            cycleId = "pending",
                            memberId = ownerMember.id,
                            amountCents = 300,
                            paidAt = 1_000,
                        ),
                    ),
            )
            seedExpense(
                expenses = expenses,
                familyId = family.id,
                title = "Internet",
                amountCents = 80,
                status = CycleStatus.PAID,
                shares =
                    listOf(
                        Share(
                            cycleId = "pending",
                            memberId = ownerMember.id,
                            amountCents = 80,
                            status = ShareStatus.PAID,
                        ),
                    ),
            )
            val other = repository.createFamily("Outra", "owner")
            seedExpense(
                expenses = expenses,
                familyId = other.id,
                title = "Nao deve aparecer",
                amountCents = 50,
                status = CycleStatus.OPEN,
                shares = emptyList(),
            )

            val content = collectContent(manageViewModel(repository, family.id, "owner", expenses))

            assertEquals("Casa", content.name)
            assertEquals(setOf("owner", "member"), content.members.map { it.userId }.toSet())
            assertEquals(FamilyRole.OWNER, content.members.first { it.userId == "owner" }.role)
            assertEquals(FamilyRole.MEMBER, content.members.first { it.userId == "member" }.role)
            assertEquals(listOf("Aluguel"), content.expenses.map { it.title })
            assertEquals(CycleStatus.OPEN, content.expenses.single().status)
            assertEquals(0L, content.payableCents)
            assertEquals(200L, content.receivableCents)

            val otherContent = collectContent(manageViewModel(repository, other.id, "owner", expenses))
            assertEquals("Outra", otherContent.name)
            assertEquals(listOf("Nao deve aparecer"), otherContent.expenses.map { it.title })
            assertTrue(otherContent.members.none { it.userId == "member" })
        }

    @Test
    fun `a family with only the owner has an empty expense list and a zero balance`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            val content = collectContent(manageViewModel(repository, family.id, "owner"))

            assertEquals("Casa", content.name)
            assertEquals(1, content.members.size)
            assertTrue(content.members.single().isCurrentUser)
            assertTrue(content.expenses.isEmpty())
            assertEquals(0L, content.payableCents)
            assertEquals(0L, content.receivableCents)
        }

    @Test
    fun `a missing family and a guest are errors`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val missing = manageViewModel(repository, "missing", "owner")
            backgroundScope.launch { missing.uiState.collect {} }
            runCurrent()
            assertEquals("Família não encontrada.", (missing.uiState.value as UiState.Error).message)

            val guest =
                FamilyManageViewModel(
                    SavedStateHandle(mapOf("familyId" to "missing")),
                    FakeSessionManager(Session.Guest),
                    repository,
                    FakeFamilyInviteRepository(),
                    FakeProfiles(),
                    FakeSharedExpenseRepository(),
                    FakeEventRepository(),
                    EventFamilySyncRepository.None,
                )
            backgroundScope.launch { guest.uiState.collect {} }
            runCurrent()
            assertTrue(guest.uiState.value is UiState.Error)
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
        events: FakeEventRepository = FakeEventRepository(),
        sync: EventFamilySyncRepository = EventFamilySyncRepository.None,
    ) = FamilyManageViewModel(
        SavedStateHandle(mapOf("familyId" to familyId)),
        FakeSessionManager(authenticatedSession(userId)),
        repository,
        invites,
        FakeProfiles(),
        expenses,
        events,
        sync,
    )

    private suspend fun memberIdOf(
        repository: FakeFamilyRepository,
        familyId: String,
        userId: String,
    ): String =
        repository
            .observeMembers(familyId)
            .first()
            .single { it.userId == userId }
            .id

    private class RecordingEventSync : EventFamilySyncRepository {
        val departures = mutableListOf<String>()

        override suspend fun syncFamily(
            familyId: String,
            actorUserId: String,
        ) = Unit

        override suspend fun publishMemberLeft(
            memberId: String,
            updatedAt: Long,
        ) {
            departures += memberId
        }
    }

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

    private suspend fun seedExpense(
        expenses: FakeSharedExpenseRepository,
        familyId: String,
        title: String,
        amountCents: Long,
        status: CycleStatus,
        shares: List<Share>,
        payments: List<Payment> = emptyList(),
    ) {
        val expense =
            SharedExpense(
                familyId = familyId,
                title = title,
                amountCents = amountCents,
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
                dueAt = if (status == CycleStatus.OVERDUE) 1L else System.currentTimeMillis() + 86_400_000L,
                status = status,
            )
        expenses.saveCycle(cycle)
        if (shares.isNotEmpty()) {
            expenses.replaceShares(cycle.id, shares.map { share -> share.copy(cycleId = cycle.id) })
        }
        payments.forEach { payment ->
            expenses.savePayment(payment.copy(cycleId = cycle.id))
        }
    }
}

private class FakeProfiles : ProfileRepository {
    override suspend fun load() = UserProfile(displayName = "Ana", avatarJpeg = null)

    override suspend fun cachedDisplay() = null

    override suspend fun peekCachedDisplay() = null

    override suspend fun clearCachedDisplay() = Unit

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
