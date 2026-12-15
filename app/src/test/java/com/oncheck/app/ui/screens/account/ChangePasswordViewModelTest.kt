package com.oncheck.app.ui.screens.account

import com.oncheck.app.R
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
class ChangePasswordViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "Senha@123", id = "u1") }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a weak new password never reaches the server`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "Senha@123")
            val callsBefore = auth.callCount
            val viewModel = newViewModel()

            viewModel.changePassword("Senha@123", "curta")
            runCurrent()

            assertEquals(R.string.auth_error_password_policy, viewModel.uiState.value.errorRes)
            assertEquals(0, auth.passwordUpdateCount)
            assertEquals(callsBefore, auth.callCount)
            assertFalse(viewModel.uiState.value.changed)
        }

    @Test
    fun `a new password equal to the current one never reaches the server`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "Senha@123")
            val callsBefore = auth.callCount
            val viewModel = newViewModel()

            viewModel.changePassword("Senha@123", "Senha@123")
            runCurrent()

            assertEquals(R.string.profile_error_same_password, viewModel.uiState.value.errorRes)
            assertEquals(0, auth.passwordUpdateCount)
            assertEquals(callsBefore, auth.callCount)
            assertFalse(viewModel.uiState.value.changed)
        }

    @Test
    fun `an empty current password never reaches the server`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "Senha@123")
            val callsBefore = auth.callCount
            val viewModel = newViewModel()

            viewModel.changePassword("", "Outra@Senha1")
            runCurrent()

            assertEquals(R.string.auth_error_password_empty, viewModel.uiState.value.errorRes)
            assertEquals(callsBefore, auth.callCount)
        }

    @Test
    fun `a wrong current password shows the credentials error and keeps the session`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "Senha@123")
            val viewModel = newViewModel()

            viewModel.changePassword("errada", "Outra@Senha1")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_credentials, state.errorRes)
            assertEquals(0, auth.passwordUpdateCount)
            assertFalse(state.changed)
            assertFalse(state.isSubmitting)
            assertEquals(Session.Authenticated("u1", "a@example.test"), state.session)
        }

    @Test
    fun `offline shows the network error and keeps the password`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "Senha@123")
            auth.offline = true
            val viewModel = newViewModel()

            viewModel.changePassword("Senha@123", "Outra@Senha1")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_network, state.errorRes)
            assertFalse(state.changed)
            assertFalse(state.isSubmitting)
            assertEquals(0, auth.passwordUpdateCount)
        }

    @Test
    fun `a valid change succeeds and keeps the session authenticated`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "Senha@123")
            val viewModel = newViewModel()

            viewModel.changePassword("Senha@123", "Outra@Senha1")
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.changed)
            assertNull(state.errorRes)
            assertFalse(state.isSubmitting)
            assertEquals(Session.Authenticated("u1", "a@example.test"), state.session)
            assertEquals(1, auth.passwordUpdateCount)
        }

    @Test
    fun `a second tap while the first is running sends only one request`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "Senha@123")
            auth.latencyMs = 1_000
            val viewModel = newViewModel()

            viewModel.changePassword("Senha@123", "Outra@Senha1")
            runCurrent()
            assertTrue(viewModel.uiState.value.isSubmitting)
            viewModel.changePassword("Senha@123", "Outra@Senha1")
            advanceTimeBy(2_001)
            runCurrent()

            assertEquals(1, auth.passwordUpdateCount)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    private fun TestScope.newViewModel(): ChangePasswordViewModel {
        val viewModel =
            ChangePasswordViewModel(
                AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))),
            )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }
}
