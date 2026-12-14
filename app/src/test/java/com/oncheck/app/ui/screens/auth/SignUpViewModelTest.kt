package com.oncheck.app.ui.screens.auth

import com.oncheck.app.R
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.validation.EmailConfirmationError
import com.oncheck.app.domain.validation.EmailError
import com.oncheck.app.domain.validation.PasswordStrength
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
class SignUpViewModelTest {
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
    fun `a fresh form shows no error and cannot be submitted`() =
        runTest(dispatcher) {
            val state = newViewModel().uiState.value

            assertNull(state.emailError)
            assertNull(state.confirmationError)
            assertNull(state.passwordError)
            assertFalse(state.canSubmit)
            assertEquals(PasswordStrength.NONE, state.passwordCheck.strength)
        }

    @Test
    fun `valid data creates the account and opens the session`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("novo@example.test", "novo@example.test", "Senha@123")
            runCurrent()
            assertTrue(viewModel.uiState.value.canSubmit)
            viewModel.signUp()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Authenticated("user-2", "novo@example.test"), state.session)
            assertEquals("", state.password)
            assertNull(state.errorRes)
            assertNull(state.pendingConfirmationEmail)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `the e-mail is normalized before it reaches the server`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("  Novo@Example.TEST ", "novo@example.test", "Senha@123")
            viewModel.signUp()
            runCurrent()

            assertEquals(Session.Authenticated("user-2", "novo@example.test"), viewModel.uiState.value.session)
        }

    @Test
    fun `a used e-mail shows the e-mail exists error and keeps the visitor mode`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.fill("a@example.test", "a@example.test", "Senha@123")
            viewModel.signUp()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_email_exists, state.errorRes)
            assertEquals(Session.Guest, state.session)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `the server can still refuse a weak password`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()
            auth.failNextWith(RemoteError.WEAK_PASSWORD)

            viewModel.fill("novo@example.test", "novo@example.test", "Senha@123")
            viewModel.signUp()
            runCurrent()

            assertEquals(R.string.profile_error_weak_password, viewModel.uiState.value.errorRes)
        }

    @Test
    fun `offline sign up shows the network error and keeps the typed data`() =
        runTest(dispatcher) {
            auth.offline = true
            val viewModel = newViewModel()

            viewModel.fill("novo@example.test", "novo@example.test", "Senha@123")
            viewModel.signUp()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_network, state.errorRes)
            assertEquals("novo@example.test", state.email)
            assertEquals("Senha@123", state.password)
            assertTrue(state.canSubmit)
        }

    @Test
    fun `typing again clears the server error`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()
            viewModel.fill("a@example.test", "a@example.test", "Senha@123")
            viewModel.signUp()
            runCurrent()

            viewModel.onEmailChange("outro@example.test")
            runCurrent()

            assertNull(viewModel.uiState.value.errorRes)
        }

    @Test
    fun `invalid data never reaches the server and marks every field`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.signUp()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(0, auth.callCount)
            assertEquals(EmailError.EMPTY, state.emailError)
            assertEquals(EmailConfirmationError.EMPTY, state.confirmationError)
            assertEquals(PasswordFieldError.NOT_MET, state.passwordError)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `an empty field shows no error until it loses focus`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.onEmailChange("a")
            viewModel.onEmailChange("")
            runCurrent()
            assertNull(viewModel.uiState.value.emailError)

            viewModel.onFieldBlur(SignUpField.EMAIL)
            runCurrent()
            assertEquals(EmailError.EMPTY, viewModel.uiState.value.emailError)
            assertNull(viewModel.uiState.value.confirmationError)
        }

    @Test
    fun `the e-mail error appears after the blur and goes away when fixed`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.onEmailChange("ana")
            viewModel.onFieldBlur(SignUpField.EMAIL)
            runCurrent()
            assertEquals(EmailError.INVALID, viewModel.uiState.value.emailError)

            viewModel.onEmailChange("ana@exemplo.com")
            runCurrent()
            assertNull(viewModel.uiState.value.emailError)
        }

    @Test
    fun `a different confirmation is a mismatch until it matches`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()
            viewModel.onEmailChange("ana@exemplo.com")

            viewModel.onEmailConfirmationChange("anna@exemplo.com")
            viewModel.onFieldBlur(SignUpField.CONFIRMATION)
            runCurrent()
            assertEquals(EmailConfirmationError.MISMATCH, viewModel.uiState.value.confirmationError)

            viewModel.onEmailConfirmationChange("Ana@Exemplo.com ")
            runCurrent()
            assertNull(viewModel.uiState.value.confirmationError)
        }

    @Test
    fun `changing the e-mail after the confirmation brings the mismatch back`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()
            viewModel.fill("ana@exemplo.com", "ana@exemplo.com", "Senha@123")
            viewModel.onFieldBlur(SignUpField.CONFIRMATION)

            viewModel.onEmailChange("bia@exemplo.com")
            runCurrent()

            assertEquals(EmailConfirmationError.MISMATCH, viewModel.uiState.value.confirmationError)
            assertFalse(viewModel.uiState.value.canSubmit)
        }

    @Test
    fun `the password checklist follows each keystroke`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.onPasswordChange("abc")
            runCurrent()
            assertEquals(1, viewModel.uiState.value.passwordCheck.met.size)
            assertEquals(PasswordStrength.WEAK, viewModel.uiState.value.passwordCheck.strength)

            viewModel.onPasswordChange("Abcdefg1")
            runCurrent()
            assertEquals(4, viewModel.uiState.value.passwordCheck.met.size)
            assertEquals(PasswordStrength.FAIR, viewModel.uiState.value.passwordCheck.strength)

            viewModel.onPasswordChange("Abcdefg1!")
            runCurrent()
            assertEquals(5, viewModel.uiState.value.passwordCheck.met.size)
            assertEquals(PasswordStrength.GOOD, viewModel.uiState.value.passwordCheck.strength)
        }

    @Test
    fun `a password outside the policy blocks the sign up until it is fixed`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()
            viewModel.fill("novo@example.test", "novo@example.test", "senha123")
            viewModel.onFieldBlur(SignUpField.PASSWORD)
            runCurrent()

            assertFalse(viewModel.uiState.value.canSubmit)
            assertEquals(PasswordFieldError.NOT_MET, viewModel.uiState.value.passwordError)

            viewModel.signUp()
            runCurrent()
            assertEquals(0, auth.callCount)

            viewModel.onPasswordChange("Senha@123")
            runCurrent()
            assertTrue(viewModel.uiState.value.canSubmit)
            assertNull(viewModel.uiState.value.passwordError)
        }

    @Test
    fun `a password above 72 bytes shows the too long error`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()
            viewModel.fill("novo@example.test", "novo@example.test", "Aa1!" + "x".repeat(69))
            viewModel.onFieldBlur(SignUpField.PASSWORD)
            runCurrent()

            assertEquals(PasswordFieldError.TOO_LONG, viewModel.uiState.value.passwordError)
            assertFalse(viewModel.uiState.value.canSubmit)
        }

    @Test
    fun `a second tap while the first is running does not reach the server again`() =
        runTest(dispatcher) {
            auth.latencyMs = 1_000
            val viewModel = newViewModel()
            viewModel.fill("novo@example.test", "novo@example.test", "Senha@123")

            viewModel.signUp()
            viewModel.signUp()
            runCurrent()
            assertTrue(viewModel.uiState.value.isSubmitting)
            viewModel.signUp()
            advanceTimeBy(2_001)
            runCurrent()

            // Um cadastro = uma chamada de cadastro e uma de entrada do próprio fake.
            assertEquals(2, auth.callCount)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    @Test
    fun `with e-mail confirmation on the account waits for the link`() =
        runTest(dispatcher) {
            auth.requireEmailConfirmation = true
            val viewModel = newViewModel()

            viewModel.fill("Novo@Example.test", "novo@example.test", "Senha@123")
            viewModel.signUp()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("novo@example.test", state.pendingConfirmationEmail)
            assertEquals(Session.Guest, state.session)
            assertNull(state.errorRes)
            assertEquals("", state.password)
        }

    @Test
    fun `the confirmation e-mail can be resent once and then waits`() =
        runTest(dispatcher) {
            auth.requireEmailConfirmation = true
            val viewModel = newViewModel()
            viewModel.fill("novo@example.test", "novo@example.test", "Senha@123")
            viewModel.signUp()
            runCurrent()

            viewModel.resendConfirmation()
            runCurrent()
            viewModel.resendConfirmation()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(1, auth.resendCount)
            assertEquals("novo@example.test", auth.lastResentEmail)
            assertEquals(R.string.auth_message_confirmation_resent, state.resend.messageRes)
            assertEquals(60, state.resend.waitSeconds)
            assertFalse(state.resend.canResend)
        }

    @Test
    fun `resending is ignored when no account is waiting for confirmation`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.resendConfirmation()
            runCurrent()

            assertEquals(0, auth.resendCount)
        }

    private fun TestScope.newViewModel(): SignUpViewModel {
        val viewModel =
            SignUpViewModel(
                AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))),
            )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun SignUpViewModel.fill(
        email: String,
        confirmation: String,
        password: String,
    ) {
        onEmailChange(email)
        onEmailConfirmationChange(confirmation)
        onPasswordChange(password)
    }
}
