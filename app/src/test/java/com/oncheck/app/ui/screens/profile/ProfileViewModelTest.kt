package com.oncheck.app.ui.screens.profile

import com.oncheck.app.R
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import kotlinx.coroutines.CompletableDeferred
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
    fun `a visitor profile never calls the cloud`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()
            runCurrent()

            assertEquals(Session.Guest, viewModel.uiState.value.session)
            assertEquals(0, auth.callCount)
            assertEquals(0, sync.syncCount)
        }

    @Test
    fun `sign out keeping the data returns to visitor and keeps the local data`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.signOut(keepData = true)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Guest, state.session)
            assertEquals(R.string.profile_message_signed_out_kept, state.messageRes)
            assertTrue(sync.kept)
            assertFalse(sync.cleared)
            assertNull(state.errorRes)
        }

    @Test
    fun `sign out erasing the data returns to visitor and wipes the local data`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.signOut(keepData = false)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Guest, state.session)
            assertEquals(R.string.profile_message_signed_out_erased, state.messageRes)
            assertTrue(sync.cleared)
            assertFalse(sync.kept)
        }

    @Test
    fun `nothing changes until the person confirms`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()
            runCurrent()

            // Abrir e cancelar o diálogo não chama o ViewModel: a sessão e os dados ficam como estão.
            val state = viewModel.uiState.value
            assertEquals(Session.Authenticated("u1", "a@example.test"), state.session)
            assertFalse(sync.kept)
            assertFalse(sync.cleared)
            assertEquals(0, auth.signOutCount)
        }

    @Test
    fun `the data is handled before the session ends`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            sync.onDataHandled = { assertEquals(0, auth.signOutCount) }
            val viewModel = newViewModel()

            viewModel.signOut(keepData = false)
            runCurrent()

            assertEquals(1, auth.signOutCount)
            assertTrue(sync.cleared)
        }

    @Test
    fun `a failure while handling the data keeps the session`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            sync.failure = IllegalStateException("disco cheio")
            val viewModel = newViewModel()

            viewModel.signOut(keepData = false)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Authenticated("u1", "a@example.test"), state.session)
            assertEquals(R.string.profile_error_sync_login, state.errorRes)
            assertEquals(0, auth.signOutCount)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `sign out is ignored while a sync is running`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val gate = CompletableDeferred<Unit>()
            sync.gate = gate
            val viewModel = newViewModel()

            viewModel.syncNow()
            runCurrent()
            assertTrue(viewModel.uiState.value.isSyncing)

            viewModel.signOut(keepData = false)
            runCurrent()

            assertFalse(sync.cleared)
            assertEquals(0, auth.signOutCount)

            gate.complete(Unit)
            runCurrent()
            assertFalse(viewModel.uiState.value.isSyncing)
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
        val sessionManager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
        val viewModel = ProfileViewModel(AuthRepositoryImpl(auth, sessionManager), sync)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private class FakeSyncRepository : SyncRepository {
        var failure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var onDataHandled: () -> Unit = {}
        var cleared = false
        var kept = false
        var syncCount = 0
        private var lastSync: Long? = null

        override suspend fun syncNow() {
            syncCount++
            gate?.await()
            failure?.let { throw it }
            lastSync = SYNCED_AT
        }

        override suspend fun clearLocalData() {
            failure?.let { throw it }
            onDataHandled()
            cleared = true
            lastSync = null
        }

        override suspend fun keepLocalData() {
            failure?.let { throw it }
            onDataHandled()
            kept = true
            lastSync = null
        }

        override fun lastSyncAt(): Long? = lastSync
    }

    private companion object {
        const val SYNCED_AT = 1_800_000_000_000L
    }
}
