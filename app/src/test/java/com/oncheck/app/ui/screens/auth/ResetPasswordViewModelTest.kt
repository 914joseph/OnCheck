package com.oncheck.app.ui.screens.auth

import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import com.oncheck.app.ui.navigation.PendingRecoveryLink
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ResetPasswordViewModelTest {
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
    fun `a valid link opens the form and a weak or mismatched password does not call the server`() =
        runTest(dispatcher) {
            val code = auth.issueRecoveryCode("a@example.test")
            val viewModel = newViewModel("oncheck://redefinir-senha?code=$code")

            assertEquals(ResetPasswordPhase.Ready, viewModel.uiState.value.phase)

            viewModel.submit("fraca", "fraca")
            assertEquals(PasswordFieldError.NOT_MET, viewModel.uiState.value.passwordError)
            assertEquals(0, auth.recoveryCompleteCount)

            viewModel.submit("NovaSenha@1", "OutraSenha@2")
            assertTrue(viewModel.uiState.value.confirmationMismatch)
            assertEquals(0, auth.recoveryCompleteCount)
            assertEquals(ResetPasswordPhase.Ready, viewModel.uiState.value.phase)
        }

    @Test
    fun `a valid new password is saved and then signs in`() =
        runTest(dispatcher) {
            val repository = repository()
            val code = auth.issueRecoveryCode("a@example.test")
            val viewModel = newViewModel("oncheck://redefinir-senha?code=$code", repository)

            viewModel.submit("NovaSenha@1", "NovaSenha@1")
            runCurrent()

            assertEquals(ResetPasswordPhase.Saved, viewModel.uiState.value.phase)
            repository.signIn("a@example.test", "NovaSenha@1")
            assertEquals("u1", repository.currentUserId())
        }

    @Test
    fun `an error link and an unknown code are invalid`() =
        runTest(dispatcher) {
            val expired = newViewModel("oncheck://redefinir-senha?error_code=otp_expired")
            assertEquals(ResetPasswordPhase.Invalid, expired.uiState.value.phase)
            assertEquals(0, auth.callCount)

            val unknown = newViewModel("oncheck://redefinir-senha?code=nao-existe")
            assertEquals(ResetPasswordPhase.Invalid, unknown.uiState.value.phase)
        }

    @Test
    fun `a second submit changes the password once`() =
        runTest(dispatcher) {
            val code = auth.issueRecoveryCode("a@example.test")
            val viewModel = newViewModel("oncheck://redefinir-senha?code=$code")
            auth.latencyMs = 1_000

            viewModel.submit("NovaSenha@1", "NovaSenha@1")
            assertTrue(viewModel.uiState.value.isSubmitting)
            viewModel.submit("NovaSenha@1", "NovaSenha@1")
            runCurrent()
            advanceTimeBy(1_001)
            runCurrent()

            assertEquals(1, auth.recoveryCompleteCount)
            assertEquals(ResetPasswordPhase.Saved, viewModel.uiState.value.phase)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    private fun TestScope.repository() =
        AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true)))

    private fun TestScope.newViewModel(
        url: String,
        repository: AuthRepositoryImpl = repository(),
    ): ResetPasswordViewModel {
        val pending = PendingRecoveryLink()
        pending.offer(url)
        val viewModel = ResetPasswordViewModel(repository, pending)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }
}
