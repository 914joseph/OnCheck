package com.oncheck.app.ui.screens.profile

import com.oncheck.app.R
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.SyncRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }
    private val sync = FakeSyncRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `starts as visitor`() =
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
    fun `sign out returns to visitor and wipes the local data`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.signOut()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Guest, state.session)
            assertEquals(R.string.profile_message_signed_out, state.messageRes)
            assertTrue(sync.cleared)
        }

    @Test
    fun `sync success updates the last sync time`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.syncNow()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_message_synced, state.messageRes)
            assertEquals(SYNCED_AT, state.lastSyncAt)
            assertFalse(state.isSyncing)
        }

    @Test
    fun `sync errors become portuguese resources`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            sync.failure = RemoteException(RemoteError.NETWORK)
            viewModel.syncNow()
            runCurrent()
            assertEquals(R.string.profile_error_network, viewModel.uiState.value.errorRes)

            sync.failure = RemoteException(RemoteError.SERVER_UNAVAILABLE)
            viewModel.syncNow()
            runCurrent()
            assertEquals(R.string.profile_error_generic, viewModel.uiState.value.errorRes)

            sync.failure = IllegalStateException("Entre na sua conta para sincronizar.")
            viewModel.syncNow()
            runCurrent()
            assertEquals(R.string.profile_error_sync_login, viewModel.uiState.value.errorRes)
            assertFalse(viewModel.uiState.value.isSyncing)
        }

    private fun TestScope.newViewModel(): ProfileViewModel {
        val viewModel = ProfileViewModel(AuthRepositoryImpl(auth, SessionManagerImpl(auth)), sync)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun ProfileViewModel.fill(
        email: String,
        password: String,
    ) {
        onEmailChange(email)
        onPasswordChange(password)
    }

    private class FakeSyncRepository : SyncRepository {
        var failure: Exception? = null
        var cleared = false
        private var lastSync: Long? = null

        override suspend fun syncNow() {
            failure?.let { throw it }
            lastSync = SYNCED_AT
        }

        override suspend fun clearLocalData() {
            cleared = true
            lastSync = null
        }

        override fun lastSyncAt(): Long? = lastSync
    }

    private companion object {
        const val SYNCED_AT = 1_800_000_000_000L
    }
}
