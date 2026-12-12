package com.oncheck.app.ui.screens.signin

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
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {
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
    fun `starts as a visitor who already chose the guest mode`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            assertEquals(Session.Guest, viewModel.uiState.value.session)
        }

    @Test
    fun `sign in opens the session and clears the password`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "senha-boa")
            viewModel.signIn()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Authenticated("u1", "a@example.test"), state.session)
            assertEquals(R.string.profile_message_signed_in, state.messageRes)
            assertEquals("", state.password)
            assertNull(state.errorRes)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `a wrong password shows the credentials error and stays visitor`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "errada")
            viewModel.signIn()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_credentials, state.errorRes)
            assertEquals(Session.Guest, state.session)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `a used e-mail shows the e-mail exists error`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "senha-boa")
            viewModel.signUp()
            runCurrent()

            assertEquals(R.string.profile_error_email_exists, viewModel.uiState.value.errorRes)
        }

    @Test
    fun `sign up opens the session`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("novo@example.test", "senha-boa")
            viewModel.signUp()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_message_signed_up, state.messageRes)
            assertEquals(Session.Authenticated("user-2", "novo@example.test"), state.session)
        }

    @Test
    fun `sign up with e-mail confirmation asks to confirm`() =
        runTest(dispatcher) {
            auth.requireEmailConfirmation = true
            val viewModel = newViewModel()

            viewModel.fill("novo@example.test", "senha-boa")
            viewModel.signUp()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_message_confirm_email, state.messageRes)
            assertEquals(Session.Guest, state.session)
        }

    @Test
    fun `offline sign in shows the network error`() =
        runTest(dispatcher) {
            auth.offline = true
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "senha-boa")
            viewModel.signIn()
            runCurrent()

            assertEquals(R.string.profile_error_network, viewModel.uiState.value.errorRes)
        }

    @Test
    fun `an invalid e-mail never reaches the server`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("sem-arroba", "senha-boa")
            viewModel.signIn()
            runCurrent()

            assertEquals(R.string.profile_error_email, viewModel.uiState.value.errorRes)
            assertEquals(0, auth.callCount)
        }

    @Test
    fun `a short password never reaches the server`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "123")
            viewModel.signUp()
            runCurrent()

            assertEquals(R.string.profile_error_password, viewModel.uiState.value.errorRes)
            assertEquals(0, auth.callCount)
        }

    private fun TestScope.newViewModel(): SignInViewModel {
        val viewModel =
            SignInViewModel(
                AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))),
            )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun SignInViewModel.fill(
        email: String,
        password: String,
    ) {
        onEmailChange(email)
        onPasswordChange(password)
    }
}
