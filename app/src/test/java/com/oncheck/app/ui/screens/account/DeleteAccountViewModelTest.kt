package com.oncheck.app.ui.screens.account

import com.oncheck.app.R
import com.oncheck.app.data.remote.GoogleCredentialResult
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AccountRepositoryImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.DeleteAccountResult
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.testing.FakeGoogleIdTokenRequester
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeProfileDisplayCache
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import com.oncheck.app.testing.FakeRemoteDataSource
import com.oncheck.app.testing.FakeRemoteStorageDataSource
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
class DeleteAccountViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth =
        FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "Senha@123", id = "u1") }
    private val remote = FakeRemoteDataSource(visibleOwnerId = "u1")
    private val storage = FakeRemoteStorageDataSource()
    private val sync = FakeSyncRepository()
    private val sessionManager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
    private val authRepository = AuthRepositoryImpl(auth, sessionManager)
    private val google = FakeGoogleIdTokenRequester()
    private val accountRepository =
        AccountRepositoryImpl(auth, remote, storage, sync, sessionManager, FakeProfileDisplayCache())

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a wrong password shows the credentials error and keeps everything`() =
        runTest(dispatcher) {
            signInWithEmail()
            val viewModel = newViewModel()

            viewModel.deleteAccount("errada")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_credentials, state.errorRes)
            assertNull(state.result)
            assertFalse(state.isSubmitting)
            assertTrue(state.session is Session.Authenticated)
            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
            assertEquals(0, auth.signOutCount)
        }

    @Test
    fun `an empty password never reaches the server`() =
        runTest(dispatcher) {
            signInWithEmail()
            val callsBefore = auth.callCount
            val viewModel = newViewModel()

            viewModel.deleteAccount("")
            runCurrent()

            assertEquals(R.string.auth_error_password_empty, viewModel.uiState.value.errorRes)
            assertEquals(callsBefore, auth.callCount)
            assertEquals(0, sync.clearCount)
        }

    @Test
    fun `a network failure shows the message and keeps the session`() =
        runTest(dispatcher) {
            signInWithEmail()
            auth.offline = true
            val viewModel = newViewModel()

            viewModel.deleteAccount("Senha@123")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_network, state.errorRes)
            assertNull(state.result)
            assertFalse(state.isSubmitting)
            assertTrue(state.session is Session.Authenticated)
            assertEquals(0, sync.clearCount)
        }

    @Test
    fun `a successful deletion shows the result and moves the session to guest`() =
        runTest(dispatcher) {
            signInWithEmail()
            val viewModel = newViewModel()

            viewModel.deleteAccount("Senha@123")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(DeleteAccountResult.DELETED, state.result)
            assertNull(state.errorRes)
            assertFalse(state.isSubmitting)
            assertEquals(Session.Guest, state.session)
            assertEquals(1, remote.deleteAccountCount)
            assertEquals(1, sync.clearCount)
            assertEquals(1, auth.signOutCount)
        }

    @Test
    fun `a local cleanup failure after the server deletion is reported as partial`() =
        runTest(dispatcher) {
            signInWithEmail()
            sync.clearFailure = RemoteException(RemoteError.NETWORK)
            val viewModel = newViewModel()

            viewModel.deleteAccount("Senha@123")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(DeleteAccountResult.SERVER_DELETED_LOCAL_FAILED, state.result)
            assertNull(state.errorRes)
            assertFalse(state.isSubmitting)
            assertEquals(Session.Guest, state.session)
            assertEquals(1, auth.signOutCount)
        }

    @Test
    fun `closing the google picker is not an error and deletes nothing`() =
        runTest(dispatcher) {
            signInWithGoogle()
            google.next = GoogleCredentialResult.Cancelled
            val viewModel = newViewModel()

            viewModel.deleteAccount("")
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.result)
            assertNull(state.errorRes)
            assertFalse(state.isSubmitting)
            assertEquals(1, google.requestCount)
            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
            assertEquals("g1", (state.session as Session.Authenticated).userId)
        }

    @Test
    fun `a google only account deletes after the google picker returns its token`() =
        runTest(dispatcher) {
            signInWithGoogle()
            google.next = GoogleCredentialResult.Token(idToken = "gtok", rawNonce = "nonce")
            val viewModel = newViewModel()

            viewModel.deleteAccount("")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(DeleteAccountResult.DELETED, state.result)
            assertNull(state.errorRes)
            assertEquals(Session.Guest, state.session)
            assertEquals(1, google.requestCount)
            assertEquals(1, remote.deleteAccountCount)
            assertEquals(1, sync.clearCount)
        }

    @Test
    fun `a google token from another account shows the wrong account error`() =
        runTest(dispatcher) {
            auth.addGoogleAccount(idToken = "tok1", email = "g1@example.test", id = "g1")
            auth.addGoogleAccount(idToken = "tok2", email = "g2@example.test", id = "g2")
            auth.signInWithGoogle("tok1", "nonce")
            google.next = GoogleCredentialResult.Token(idToken = "tok2", rawNonce = "nonce")
            val viewModel = newViewModel()

            viewModel.deleteAccount("")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_google_wrong_account, state.errorRes)
            assertNull(state.result)
            assertFalse(state.isSubmitting)
            assertEquals("g1", (state.session as Session.Authenticated).userId)
            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
        }

    @Test
    fun `a second tap while the first is running deletes only once`() =
        runTest(dispatcher) {
            signInWithEmail()
            auth.latencyMs = 1_000
            val viewModel = newViewModel()

            viewModel.deleteAccount("Senha@123")
            runCurrent()
            assertTrue(viewModel.uiState.value.isSubmitting)
            viewModel.deleteAccount("Senha@123")
            advanceTimeBy(2_001)
            runCurrent()

            assertEquals(1, remote.deleteAccountCount)
            assertEquals(1, sync.clearCount)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    private suspend fun signInWithEmail() {
        auth.signInWithEmail("a@example.test", "Senha@123")
    }

    private suspend fun signInWithGoogle() {
        auth.addGoogleAccount(idToken = "gtok", email = "g@example.test", id = "g1")
        auth.signInWithGoogle("gtok", "nonce")
    }

    private fun TestScope.newViewModel(): DeleteAccountViewModel {
        val viewModel = DeleteAccountViewModel(authRepository, accountRepository, google)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private class FakeSyncRepository : SyncRepository {
        var clearCount = 0
        var clearFailure: Exception? = null

        override suspend fun syncNow() = Unit

        override suspend fun clearLocalData() {
            clearCount++
            clearFailure?.let { throw it }
        }

        override suspend fun keepLocalData() = Unit

        override fun lastSyncAt(): Long? = null
    }
}
