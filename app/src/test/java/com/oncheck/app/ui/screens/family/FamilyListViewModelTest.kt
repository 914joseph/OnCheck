package com.oncheck.app.ui.screens.family

import com.oncheck.app.domain.model.Session
import com.oncheck.app.testing.FakeFamilyRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
