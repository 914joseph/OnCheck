package com.oncheck.app.ui.screens.account

import com.oncheck.app.R
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.validation.NewEmailError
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
class ChangeEmailViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `invalid, current and valid e-mails validate as the field loses focus`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.onNewEmailChange("sem-arroba")
            viewModel.onNewEmailBlur()
            runCurrent()
            assertEquals(NewEmailError.INVALID, viewModel.uiState.value.newEmailError)
            assertFalse(viewModel.uiState.value.canSubmit)

            viewModel.changeEmail("senha-boa")
            runCurrent()
            assertEquals(0, auth.emailUpdateCount)

            viewModel.onNewEmailChange(" A@Example.test ")
            runCurrent()
            assertEquals(NewEmailError.SAME_AS_CURRENT, viewModel.uiState.value.newEmailError)

            viewModel.onNewEmailChange("novo@example.test")
            runCurrent()
            assertNull(viewModel.uiState.value.newEmailError)
            assertTrue(viewModel.uiState.value.canSubmit)
        }

    @Test
    fun `a valid request shows the new address and keeps the session on the old e-mail`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.onNewEmailChange("  Novo@Example.TEST ")
            viewModel.changeEmail("senha-boa")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("novo@example.test", state.changedTo)
            assertNull(state.errorRes)
            assertFalse(state.isSubmitting)
            assertEquals("novo@example.test", auth.lastRequestedEmail)
            assertEquals(1, auth.emailUpdateCount)
            assertEquals("a@example.test", (state.session as Session.Authenticated).email)
        }

    @Test
    fun `an empty current password never reaches the server`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val callsBefore = auth.callCount
            val viewModel = newViewModel()
            viewModel.onNewEmailChange("novo@example.test")
            runCurrent()

            viewModel.changeEmail("")
            runCurrent()

            assertEquals(R.string.auth_error_password_empty, viewModel.uiState.value.errorRes)
            assertEquals(callsBefore, auth.callCount)
        }

    @Test
    fun `a network error shows the message and a retry can succeed`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            auth.offline = true
            val viewModel = newViewModel()
            viewModel.onNewEmailChange("novo@example.test")
            runCurrent()

            viewModel.changeEmail("senha-boa")
            runCurrent()

            assertEquals(R.string.profile_error_network, viewModel.uiState.value.errorRes)
            assertNull(viewModel.uiState.value.changedTo)
            assertFalse(viewModel.uiState.value.isSubmitting)
            assertTrue(viewModel.uiState.value.canSubmit)

            auth.offline = false
            viewModel.changeEmail("senha-boa")
            runCurrent()

            assertNull(viewModel.uiState.value.errorRes)
            assertEquals("novo@example.test", viewModel.uiState.value.changedTo)
        }

    @Test
    fun `typing again clears the server error`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            auth.offline = true
            val viewModel = newViewModel()
            viewModel.onNewEmailChange("novo@example.test")
            runCurrent()
            viewModel.changeEmail("senha-boa")
            runCurrent()
            assertEquals(R.string.profile_error_network, viewModel.uiState.value.errorRes)

            viewModel.onNewEmailChange("outro@example.test")
            runCurrent()

            assertNull(viewModel.uiState.value.errorRes)
        }

    @Test
    fun `a second tap while the first is running sends only one request`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            auth.latencyMs = 1_000
            val viewModel = newViewModel()
            viewModel.onNewEmailChange("novo@example.test")
            runCurrent()

            viewModel.changeEmail("senha-boa")
            runCurrent()
            assertTrue(viewModel.uiState.value.isSubmitting)
            viewModel.changeEmail("senha-boa")
            advanceTimeBy(2_001)
            runCurrent()

            assertEquals(1, auth.emailUpdateCount)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    private fun TestScope.newViewModel(): ChangeEmailViewModel {
        val viewModel =
            ChangeEmailViewModel(
                AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))),
            )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }
}
