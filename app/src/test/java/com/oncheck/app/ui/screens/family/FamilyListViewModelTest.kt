package com.oncheck.app.ui.screens.family

import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Session
import com.oncheck.app.testing.FakeFamilyRepository
import com.oncheck.app.testing.FakeSessionManager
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
            val viewModel = FamilyListViewModel(FakeSessionManager(), FakeFamilyRepository())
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

            val viewModel = FamilyListViewModel(FakeSessionManager(authenticatedSession("user-1")), repository)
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
            val viewModel = FamilyListViewModel(FakeSessionManager(authenticatedSession("user-1")), repository)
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
            val viewModel = FamilyListViewModel(FakeSessionManager(authenticatedSession("user-1")), repository)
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
            val viewModel = FamilyListViewModel(FakeSessionManager(authenticatedSession("user-1")), repository)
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
            val viewModel = FamilyListViewModel(FakeSessionManager(authenticatedSession("user-1")), repository)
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
            val viewModel = FamilyListViewModel(FakeSessionManager(Session.Loading), FakeFamilyRepository())
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            assertTrue(viewModel.uiState.value is UiState.Loading)
        }

    private fun TestScope.collectHome(viewModel: FamilyListViewModel): FamilyHome {
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val state = viewModel.uiState.value
        assertTrue(state is UiState.Success)
        return (state as UiState.Success).data
    }
}
