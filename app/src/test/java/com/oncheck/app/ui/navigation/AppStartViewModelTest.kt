package com.oncheck.app.ui.navigation

import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteUser
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppStartViewModelTest {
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
    fun `session to start destination mapping`() {
        assertEquals(null, Session.Loading.toAppStart())
        assertEquals(AppStart.Welcome, Session.Undecided.toAppStart())
        assertEquals(AppStart.Main, Session.Guest.toAppStart())
        assertEquals(AppStart.Main, Session.Authenticated("u1", "a@example.test").toAppStart())
    }

    @Test
    fun `no session and no guest choice starts at the welcome screen`() =
        runTest(dispatcher) {
            val viewModel = newViewModel(guestChosen = false)
            runCurrent()

            assertEquals(UiState.Success(AppStart.Welcome), viewModel.start.value)
        }

    @Test
    fun `a chosen guest mode starts at the home`() =
        runTest(dispatcher) {
            val viewModel = newViewModel(guestChosen = true)
            runCurrent()

            assertEquals(UiState.Success(AppStart.Main), viewModel.start.value)
        }

    @Test
    fun `a stored session starts at the home even without a guest choice`() =
        runTest(dispatcher) {
            val auth = FakeRemoteAuthDataSource(RemoteAuthStatus.Authenticated(RemoteUser("u1", "a@example.test")))
            val viewModel = newViewModel(auth = auth, guestChosen = false)
            runCurrent()

            assertEquals(UiState.Success(AppStart.Main), viewModel.start.value)
        }

    @Test
    fun `waits while the session is loading and then decides`() =
        runTest(dispatcher) {
            val auth = FakeRemoteAuthDataSource(RemoteAuthStatus.Initializing)
            val viewModel = newViewModel(auth = auth, guestChosen = false)
            runCurrent()
            assertEquals(UiState.Loading, viewModel.start.value)

            auth.setStatus(RemoteAuthStatus.NotAuthenticated)
            runCurrent()

            assertEquals(UiState.Success(AppStart.Welcome), viewModel.start.value)
        }

    @Test
    fun `a session that never loads opens the home after the timeout`() =
        runTest(dispatcher) {
            val auth = FakeRemoteAuthDataSource(RemoteAuthStatus.Initializing)
            val viewModel = newViewModel(auth = auth, guestChosen = false)
            runCurrent()

            advanceTimeBy(AppStartViewModel.SESSION_TIMEOUT_MS - 1)
            runCurrent()
            assertEquals(UiState.Loading, viewModel.start.value)

            advanceTimeBy(2)
            runCurrent()
            assertEquals(UiState.Success(AppStart.Main), viewModel.start.value)
        }

    @Test
    fun `the decision does not follow later session changes`() =
        runTest(dispatcher) {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa") }
            val viewModel = newViewModel(auth = auth, guestChosen = false)
            runCurrent()
            assertEquals(UiState.Success(AppStart.Welcome), viewModel.start.value)

            auth.signInWithEmail("a@example.test", "senha-boa")
            runCurrent()

            assertEquals(UiState.Success(AppStart.Welcome), viewModel.start.value)
        }

    private fun newViewModel(
        auth: FakeRemoteAuthDataSource = FakeRemoteAuthDataSource(),
        guestChosen: Boolean,
    ) = AppStartViewModel(SessionManagerImpl(auth, FakeGuestModeStore(chosen = guestChosen)))
}
