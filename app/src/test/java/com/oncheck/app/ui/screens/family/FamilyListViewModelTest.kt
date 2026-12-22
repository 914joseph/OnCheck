package com.oncheck.app.ui.screens.family

import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.testing.FakeFamilyRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.FakeSharedExpenseRepository
import com.oncheck.app.testing.authenticatedSession
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyListViewModelTest {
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
    fun `a guest keeps the signed out home`() =
        runTest(dispatcher) {
            val viewModel =
                FamilyListViewModel(FakeSessionManager(), FakeFamilyRepository(), FakeSharedExpenseRepository())
            val home = collectHome(viewModel)

            assertFalse(home.signedIn)
            assertTrue(home.families.isEmpty())
        }

    @Test
    fun `a signed in user sees only the families they still belong to, in name order`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val zeta = repository.createFamily("Zeta", "user-1")
            val alfa = repository.createFamily("alfa", "user-1")
            repository.createFamily("Outra", "user-2")

            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(authenticatedSession("user-1")),
                    repository,
                    FakeSharedExpenseRepository(),
                )
            val home = collectHome(viewModel)

            assertTrue(home.signedIn)
            assertEquals(listOf(alfa.id, zeta.id), home.families.map { it.id })
            assertTrue(home.families.all { it.canDelete })
        }

    @Test
    fun `selecting one family and then all of them marks every visible family`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val first = repository.createFamily("Alfa", "user-1")
            val second = repository.createFamily("Beta", "user-1")
            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(authenticatedSession("user-1")),
                    repository,
                    FakeSharedExpenseRepository(),
                )
            collectHome(viewModel)

            viewModel.toggleSelection(first.id)
            assertEquals(setOf(first.id), viewModel.selectedIds.value)

            viewModel.toggleSelection(first.id)
            assertTrue(viewModel.selectedIds.value.isEmpty())

            viewModel.toggleSelection(second.id)
            viewModel.selectAll()
            assertEquals(setOf(first.id, second.id), viewModel.selectedIds.value)
        }

    @Test
    fun `deleting the selection removes only families the user owns`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val owned = repository.createFamily("Minha", "user-1")
            val other = repository.createFamily("Deles", "owner")
            repository.saveMember(
                FamilyMember(
                    familyId = other.id,
                    userId = "user-1",
                    role = FamilyRole.MEMBER,
                    status = MemberStatus.ACTIVE,
                ),
            )
            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(authenticatedSession("user-1")),
                    repository,
                    FakeSharedExpenseRepository(),
                )
            val home = collectHome(viewModel)

            assertEquals(setOf(true, false), home.families.map { it.canDelete }.toSet())
            viewModel.selectAll()
            viewModel.deleteSelected()
            runCurrent()

            assertEquals(listOf(other.id), repository.observeFamilies("user-1").first().map { it.id })
            assertEquals(setOf(other.id), viewModel.selectedIds.value)
            assertTrue(viewModel.batchDeleteState.value is UiState.Success)
        }

    @Test
    fun `a family that disappears leaves the selection`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "user-1")
            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(authenticatedSession("user-1")),
                    repository,
                    FakeSharedExpenseRepository(),
                )
            collectHome(viewModel)

            viewModel.toggleSelection(family.id)
            repository.deleteFamily(family.id)
            runCurrent()

            assertTrue(viewModel.selectedIds.value.isEmpty())
        }

    @Test
    fun `someone who is not the owner cannot delete the family`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val family = repository.createFamily("Casa", "owner")
            repository.saveMember(
                FamilyMember(
                    familyId = family.id,
                    userId = "user-1",
                    role = FamilyRole.ADMIN,
                    status = MemberStatus.ACTIVE,
                ),
            )
            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(authenticatedSession("user-1")),
                    repository,
                    FakeSharedExpenseRepository(),
                )
            collectHome(viewModel)

            viewModel.selectAll()
            viewModel.deleteSelected()

            assertEquals(listOf(family.id), repository.observeFamilies("user-1").first().map { it.id })
            assertEquals(setOf(family.id), viewModel.selectedIds.value)
            assertTrue(viewModel.batchDeleteState.value is UiState.Error)
        }

    @Test
    fun `the list stays loading while the session is loading`() =
        runTest(dispatcher) {
            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(Session.Loading),
                    FakeFamilyRepository(),
                    FakeSharedExpenseRepository(),
                )
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            assertTrue(viewModel.uiState.value is UiState.Loading)
        }

    @Test
    fun `authorship filters keep only the matching families`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val mine = repository.createFamily("Minha", "user-1")
            val theirs = repository.createFamily("Deles", "owner")
            repository.saveMember(
                FamilyMember(
                    familyId = theirs.id,
                    userId = "user-1",
                    role = FamilyRole.MEMBER,
                    status = MemberStatus.ACTIVE,
                ),
            )
            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(authenticatedSession("user-1")),
                    repository,
                    FakeSharedExpenseRepository(),
                )
            collectHome(viewModel)

            viewModel.filterBy(FamilyAuthorshipFilter.CREATED_BY_ME)
            val mineOnly = collectHome(viewModel)
            assertEquals(listOf(mine.id), mineOnly.families.map { it.id })
            assertEquals(FamilyAuthorshipFilter.CREATED_BY_ME, mineOnly.authorshipFilter)
            assertTrue(mineOnly.hasAnyFamily)

            viewModel.filterBy(FamilyAuthorshipFilter.CREATED_BY_OTHERS)
            val othersOnly = collectHome(viewModel)
            assertEquals(listOf(theirs.id), othersOnly.families.map { it.id })
            assertEquals(FamilyAuthorshipFilter.CREATED_BY_OTHERS, othersOnly.authorshipFilter)

            viewModel.filterBy(FamilyAuthorshipFilter.ALL)
            assertEquals(setOf(mine.id, theirs.id), collectHome(viewModel).families.map { it.id }.toSet())
        }

    @Test
    fun `a filter with no match keeps the authorship selection and shows an empty list`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            repository.createFamily("Minha", "user-1")
            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(authenticatedSession("user-1")),
                    repository,
                    FakeSharedExpenseRepository(),
                )
            collectHome(viewModel)

            viewModel.filterBy(FamilyAuthorshipFilter.CREATED_BY_OTHERS)
            val home = collectHome(viewModel)

            assertTrue(home.families.isEmpty())
            assertTrue(home.hasAnyFamily)
            assertEquals(FamilyAuthorshipFilter.CREATED_BY_OTHERS, home.authorshipFilter)
        }

    @Test
    fun `changing the authorship filter drops families that left the list from the selection`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val mine = repository.createFamily("Minha", "user-1")
            val theirs = repository.createFamily("Deles", "owner")
            repository.saveMember(
                FamilyMember(
                    familyId = theirs.id,
                    userId = "user-1",
                    role = FamilyRole.MEMBER,
                    status = MemberStatus.ACTIVE,
                ),
            )
            val viewModel =
                FamilyListViewModel(
                    FakeSessionManager(authenticatedSession("user-1")),
                    repository,
                    FakeSharedExpenseRepository(),
                )
            collectHome(viewModel)

            viewModel.selectAll()
            viewModel.filterBy(FamilyAuthorshipFilter.CREATED_BY_ME)
            collectHome(viewModel)

            assertEquals(setOf(mine.id), viewModel.selectedIds.value)
        }

    @Test
    fun `a guest does not observe families and signing in loads the list`() =
        runTest(dispatcher) {
            val inner = FakeFamilyRepository()
            inner.createFamily("Casa", "user-1")
            val repository = CountingFamilyRepository(inner)
            val session = FakeSessionManager()
            val viewModel = FamilyListViewModel(session, repository, FakeSharedExpenseRepository())
            val guest = collectHome(viewModel)

            assertFalse(guest.signedIn)
            assertEquals(0, repository.observeFamiliesCalls)

            session.show(authenticatedSession("user-1"))
            val signedIn = collectHome(viewModel)

            assertTrue(signedIn.signedIn)
            assertEquals(listOf("Casa"), signedIn.families.map { it.name })
            assertTrue(repository.observeFamiliesCalls > 0)
            assertEquals(0, guest.pendingCount)
        }

    @Test
    fun `an overdue cycle shows the seal and a paid cycle is not a pending item`() =
        runTest(dispatcher) {
            val repository = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = repository.createFamily("Casa", "user-1")
            val member = repository.observeMembers(family.id).first().single()
            val open = sharedExpense(family.id, "Aluguel")
            val paid = sharedExpense(family.id, "Internet")
            expenses.saveExpense(open)
            expenses.saveExpense(paid)
            val overdueCycle =
                SharedExpenseCycle(
                    sharedExpenseId = open.id,
                    competenceYear = 2026,
                    competenceMonth = 12,
                    dueAt = 1,
                )
            val paidCycle =
                SharedExpenseCycle(
                    sharedExpenseId = paid.id,
                    competenceYear = 2026,
                    competenceMonth = 11,
                    dueAt = 1,
                )
            expenses.saveCycle(overdueCycle, now = 5_000)
            expenses.saveCycle(paidCycle, now = 5_000)
            expenses.replaceShares(
                overdueCycle.id,
                listOf(Share(cycleId = overdueCycle.id, memberId = member.id, amountCents = 100)),
            )
            expenses.replaceShares(
                paidCycle.id,
                listOf(
                    Share(
                        cycleId = paidCycle.id,
                        memberId = member.id,
                        amountCents = 100,
                        status = ShareStatus.PAID,
                    ),
                ),
            )
            expenses.refreshCycleStatuses(now = 5_000)

            val viewModel =
                FamilyListViewModel(FakeSessionManager(authenticatedSession("user-1")), repository, expenses)
            val home = collectHome(viewModel)

            assertTrue(home.families.single().hasOverdue)
            assertEquals(1, home.pendingCount)

            expenses.replaceShares(
                overdueCycle.id,
                listOf(
                    Share(
                        cycleId = overdueCycle.id,
                        memberId = member.id,
                        amountCents = 100,
                        status = ShareStatus.PAID,
                    ),
                ),
            )
            expenses.refreshCycleStatuses(now = 6_000)
            val settled = collectHome(viewModel)

            assertFalse(settled.families.single().hasOverdue)
            assertEquals(0, settled.pendingCount)
            assertEquals(
                CycleStatus.PAID,
                expenses
                    .observeCycles(open.id)
                    .first()
                    .single()
                    .status,
            )
        }

    private fun sharedExpense(
        familyId: String,
        title: String,
    ) = SharedExpense(
        familyId = familyId,
        title = title,
        amountCents = 100,
        recurrence = Recurrence.ONCE,
        registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
        createdBy = "user-1",
    )

    private fun TestScope.collectHome(viewModel: FamilyListViewModel): FamilyHome {
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val state = viewModel.uiState.value
        assertTrue(state is UiState.Success)
        return (state as UiState.Success).data
    }
}

private class CountingFamilyRepository(
    private val inner: FakeFamilyRepository,
) : FamilyRepository by inner {
    var observeFamiliesCalls = 0
        private set

    override fun observeFamilies(userId: String): Flow<List<Family>> {
        observeFamiliesCalls += 1
        return inner.observeFamilies(userId)
    }
}
