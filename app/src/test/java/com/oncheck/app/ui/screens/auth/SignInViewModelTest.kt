package com.oncheck.app.ui.screens.auth

import com.oncheck.app.R
import com.oncheck.app.data.remote.GoogleCredentialResult
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.validation.EmailError
import com.oncheck.app.testing.FakeGoogleIdTokenRequester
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
class SignInViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }
    private val google = FakeGoogleIdTokenRequester()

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
            assertEquals("", state.password)
            assertNull(state.errorRes)
            assertNull(state.emailError)
            assertNull(state.passwordError)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `the e-mail is normalized before it reaches the server`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("  A@Example.TEST ", "senha-boa")
            viewModel.signIn()
            runCurrent()

            assertEquals(Session.Authenticated("u1", "a@example.test"), viewModel.uiState.value.session)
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
            assertFalse(state.emailNotConfirmed)
        }

    @Test
    fun `an unknown e-mail gets the same message as a wrong password`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("ninguem@example.test", "senha-boa")
            viewModel.signIn()
            runCurrent()

            assertEquals(R.string.profile_error_credentials, viewModel.uiState.value.errorRes)
        }

    @Test
    fun `an account created with the old six character rule still signs in`() =
        runTest(dispatcher) {
            auth.addAccount("antiga@example.test", "abc123", id = "u2")
            val viewModel = newViewModel()

            viewModel.fill("antiga@example.test", "abc123")
            viewModel.signIn()
            runCurrent()

            assertEquals(Session.Authenticated("u2", "antiga@example.test"), viewModel.uiState.value.session)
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
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    @Test
    fun `an invalid e-mail never reaches the server and shows the field error`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("sem-arroba", "senha-boa")
            viewModel.signIn()
            runCurrent()

            assertEquals(EmailError.INVALID, viewModel.uiState.value.emailError)
            assertNull(viewModel.uiState.value.passwordError)
            assertEquals(0, auth.callCount)
        }

    @Test
    fun `an empty password never reaches the server and shows the field error`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "")
            viewModel.signIn()
            runCurrent()

            assertEquals(PasswordFieldError.EMPTY, viewModel.uiState.value.passwordError)
            assertNull(viewModel.uiState.value.emailError)
            assertEquals(0, auth.callCount)
        }

    @Test
    fun `field errors only appear after a try and go away when fixed`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("", "")
            assertNull(viewModel.uiState.value.emailError)
            assertNull(viewModel.uiState.value.passwordError)

            viewModel.signIn()
            runCurrent()
            assertEquals(EmailError.EMPTY, viewModel.uiState.value.emailError)
            assertEquals(PasswordFieldError.EMPTY, viewModel.uiState.value.passwordError)

            viewModel.onEmailChange("a@example.test")
            viewModel.onPasswordChange("x")
            runCurrent()
            assertNull(viewModel.uiState.value.emailError)
            assertNull(viewModel.uiState.value.passwordError)
        }

    @Test
    fun `a second tap while the first is running does not reach the server again`() =
        runTest(dispatcher) {
            auth.latencyMs = 1_000
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "senha-boa")
            viewModel.signIn()
            viewModel.signIn()
            runCurrent()
            assertTrue(viewModel.uiState.value.isSubmitting)
            viewModel.signIn()
            advanceTimeBy(1_001)
            runCurrent()

            assertEquals(1, auth.callCount)
            assertFalse(viewModel.uiState.value.isSubmitting)
            assertEquals(Session.Authenticated("u1", "a@example.test"), viewModel.uiState.value.session)
        }

    @Test
    fun `an unconfirmed e-mail offers to resend the confirmation`() =
        runTest(dispatcher) {
            auth.addAccount("novo@example.test", "senha-boa", id = "u3", verified = false)
            val viewModel = newViewModel()

            viewModel.fill("novo@example.test", "senha-boa")
            viewModel.signIn()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_email_not_confirmed, state.errorRes)
            assertTrue(state.emailNotConfirmed)
            assertEquals(Session.Guest, state.session)

            viewModel.resendConfirmation()
            runCurrent()

            assertEquals(1, auth.resendCount)
            assertEquals("novo@example.test", auth.lastResentEmail)
            assertEquals(R.string.auth_message_confirmation_resent, viewModel.uiState.value.resend.messageRes)
        }

    @Test
    fun `resending is refused when the last failure was not an unconfirmed e-mail`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "errada")
            viewModel.signIn()
            runCurrent()
            viewModel.resendConfirmation()
            runCurrent()

            assertEquals(0, auth.resendCount)
        }

    @Test
    fun `google sign in opens the session and clears the password`() =
        runTest(dispatcher) {
            auth.addGoogleAccount(idToken = "google-token", email = "g@example.test", id = "g1")
            val viewModel = newViewModel()
            viewModel.fill("alguem@example.test", "segredo")

            viewModel.signInWithGoogle()
            runCurrent()

            val state = viewModel.uiState.value
            val session = state.session as Session.Authenticated
            assertEquals("g1", session.userId)
            assertEquals("g@example.test", session.email)
            assertEquals(setOf(AuthProvider.GOOGLE), session.providers)
            assertEquals("", state.password)
            assertNull(state.errorRes)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `cancelling the google account picker shows no error`() =
        runTest(dispatcher) {
            google.next = GoogleCredentialResult.Cancelled
            val viewModel = newViewModel()

            viewModel.signInWithGoogle()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Guest, state.session)
            assertNull(state.errorRes)
            assertFalse(state.isSubmitting)
            assertEquals(0, auth.callCount)
        }

    @Test
    fun `a google sign in failure stays on the form with a portuguese message`() =
        runTest(dispatcher) {
            auth.failNextWith(RemoteError.NETWORK)
            auth.addGoogleAccount(idToken = "google-token", email = "g@example.test", id = "g1")
            val viewModel = newViewModel()

            viewModel.signInWithGoogle()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_network, state.errorRes)
            assertEquals(Session.Guest, state.session)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `a second tap on google does not ask for the account again`() =
        runTest(dispatcher) {
            auth.latencyMs = 1_000
            auth.addGoogleAccount(idToken = "google-token", email = "g@example.test", id = "g1")
            val viewModel = newViewModel()

            viewModel.signInWithGoogle()
            viewModel.signInWithGoogle()
            runCurrent()
            advanceTimeBy(1_001)
            runCurrent()

            assertEquals(1, google.requestCount)
            assertEquals(1, auth.callCount)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    @Test
    fun `editing the e-mail hides the resend offer`() =
        runTest(dispatcher) {
            auth.addAccount("novo@example.test", "senha-boa", id = "u3", verified = false)
            val viewModel = newViewModel()
            viewModel.fill("novo@example.test", "senha-boa")
            viewModel.signIn()
            runCurrent()

            viewModel.onEmailChange("outro@example.test")
            runCurrent()

            assertFalse(viewModel.uiState.value.emailNotConfirmed)
            assertNull(viewModel.uiState.value.errorRes)
        }

    private fun TestScope.newViewModel(): SignInViewModel {
        val viewModel =
            SignInViewModel(
                AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))),
                google,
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
