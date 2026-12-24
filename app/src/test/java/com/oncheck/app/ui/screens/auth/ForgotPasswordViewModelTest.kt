package com.oncheck.app.ui.screens.auth

import com.oncheck.app.R
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.validation.EmailError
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
class ForgotPasswordViewModelTest {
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
    fun `a valid e-mail shows the same confirmation whether or not the account exists`() =
        runTest(dispatcher) {
            val known = newViewModel()
            known.onEmailChange("  A@Example.TEST ")
            known.send()
            runCurrent()
            assertEquals("a@example.test", auth.lastResetEmail)

            val unknown = newViewModel()
            unknown.onEmailChange("ninguem@example.test")
            unknown.send()
            runCurrent()

            assertTrue(known.uiState.value.sent)
            assertTrue(unknown.uiState.value.sent)
            assertNull(known.uiState.value.errorRes)
            assertNull(unknown.uiState.value.errorRes)
            assertEquals(2, auth.resetRequestCount)
        }

    @Test
    fun `an invalid e-mail stays on the form and does not call the server`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.send()
            runCurrent()

            assertEquals(EmailError.EMPTY, viewModel.uiState.value.emailError)
            assertFalse(viewModel.uiState.value.sent)
            assertEquals(0, auth.callCount)

            viewModel.onEmailChange("ana")
            viewModel.send()
            runCurrent()

            assertEquals(EmailError.INVALID, viewModel.uiState.value.emailError)
            assertEquals(0, auth.callCount)
        }

    @Test
    fun `offline shows the network message and does not claim the e-mail was sent`() =
        runTest(dispatcher) {
            auth.offline = true
            val viewModel = newViewModel()

            viewModel.onEmailChange("a@example.test")
            viewModel.send()
            runCurrent()

            assertEquals(R.string.profile_error_network, viewModel.uiState.value.errorRes)
            assertFalse(viewModel.uiState.value.sent)
        }

    @Test
    fun `a second tap sends the e-mail once`() =
        runTest(dispatcher) {
            auth.latencyMs = 1_000
            val viewModel = newViewModel()

            viewModel.onEmailChange("a@example.test")
            viewModel.send()
            runCurrent()
            assertTrue(viewModel.uiState.value.isSubmitting)
            viewModel.send()
            runCurrent()
            advanceTimeBy(1_001)
            runCurrent()

            assertEquals(1, auth.resetRequestCount)
            assertTrue(viewModel.uiState.value.sent)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    private fun TestScope.newViewModel(): ForgotPasswordViewModel {
        val viewModel =
            ForgotPasswordViewModel(
                AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))),
            )
        backgroundScope.launch { viewModel.uiState.collect {} }
        return viewModel
    }
}
