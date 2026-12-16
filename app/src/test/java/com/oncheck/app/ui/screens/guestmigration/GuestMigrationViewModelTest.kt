package com.oncheck.app.ui.screens.guestmigration

import com.oncheck.app.R
import com.oncheck.app.domain.repository.SyncMode
import com.oncheck.app.domain.repository.SyncRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class GuestMigrationViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `sign-in with visitor expenses asks with the exact count and does not send`() =
        runTest(dispatcher) {
            val sync = FakeSyncRepository(unowned = 2)
            val viewModel = GuestMigrationViewModel(sync)

            viewModel.onSignedIn()
            runCurrent()

            val prompt = checkNotNull(viewModel.prompt.value)
            assertEquals(2, prompt.count)
            assertFalse(prompt.sending)
            assertNull(prompt.errorRes)
            assertTrue(sync.modes.isEmpty())
            assertEquals(0, sync.clearCalls)
            assertEquals(0, sync.keepCalls)

            viewModel.onSignedIn()
            runCurrent()

            assertEquals(1, sync.countCalls)
            assertEquals(2, viewModel.prompt.value?.count)
        }

    @Test
    fun `sign-in without visitor expenses does not ask or send`() =
        runTest(dispatcher) {
            val sync = FakeSyncRepository(unowned = 0)
            val viewModel = GuestMigrationViewModel(sync)

            viewModel.onSignedIn()
            runCurrent()

            assertNull(viewModel.prompt.value)
            assertTrue(sync.modes.isEmpty())
            assertEquals(0, sync.clearCalls)
        }

    @Test
    fun `declining keeps the data and a later sign-in asks again`() =
        runTest(dispatcher) {
            val sync = FakeSyncRepository(unowned = 1)
            val viewModel = GuestMigrationViewModel(sync)
            viewModel.onSignedIn()
            runCurrent()

            viewModel.decline()

            assertNull(viewModel.prompt.value)
            assertTrue(sync.modes.isEmpty())
            assertEquals(0, sync.clearCalls)
            assertEquals(0, sync.keepCalls)

            viewModel.onSignedIn()
            runCurrent()

            assertEquals(1, viewModel.prompt.value?.count)
            assertEquals(2, sync.countCalls)
            assertTrue(sync.modes.isEmpty())
        }

    @Test
    fun `sending uses a manual sync and closes the prompt without erasing`() =
        runTest(dispatcher) {
            val sync = FakeSyncRepository(unowned = 3)
            val viewModel = GuestMigrationViewModel(sync)
            viewModel.onSignedIn()
            runCurrent()

            viewModel.send()
            runCurrent()

            assertNull(viewModel.prompt.value)
            assertEquals(listOf(SyncMode.MANUAL), sync.modes)
            assertEquals(0, sync.clearCalls)
            assertEquals(0, sync.keepCalls)
        }

    @Test
    fun `a failed send keeps the prompt and a retry sends when the server accepts`() =
        runTest(dispatcher) {
            val sync = FakeSyncRepository(unowned = 2)
            sync.syncFailure = IOException("sem rede")
            val viewModel = GuestMigrationViewModel(sync)
            viewModel.onSignedIn()
            runCurrent()

            viewModel.send()
            runCurrent()

            val failed = checkNotNull(viewModel.prompt.value)
            assertEquals(2, failed.count)
            assertFalse(failed.sending)
            assertEquals(R.string.profile_error_network, failed.errorRes)
            assertEquals(listOf(SyncMode.MANUAL), sync.modes)
            assertEquals(0, sync.clearCalls)

            sync.syncFailure = null
            viewModel.send()
            runCurrent()

            assertNull(viewModel.prompt.value)
            assertEquals(listOf(SyncMode.MANUAL, SyncMode.MANUAL), sync.modes)
            assertEquals(0, sync.clearCalls)
        }

    @Test
    fun `a second tap while sending does not start another sync`() =
        runTest(dispatcher) {
            val sync = FakeSyncRepository(unowned = 1)
            val gate = CompletableDeferred<Unit>()
            sync.syncGate = gate
            val viewModel = GuestMigrationViewModel(sync)
            viewModel.onSignedIn()
            runCurrent()

            viewModel.send()
            viewModel.send()
            viewModel.decline()
            runCurrent()

            assertEquals(listOf(SyncMode.MANUAL), sync.modes)
            assertTrue(checkNotNull(viewModel.prompt.value).sending)
            gate.complete(Unit)
            runCurrent()
            assertNull(viewModel.prompt.value)
        }

    @Test
    fun `a count failure does not ask or send`() =
        runTest(dispatcher) {
            val sync = FakeSyncRepository(unowned = 4)
            sync.countFailure = IOException("banco")
            val viewModel = GuestMigrationViewModel(sync)

            viewModel.onSignedIn()
            runCurrent()

            assertNull(viewModel.prompt.value)
            assertTrue(sync.modes.isEmpty())
            assertEquals(0, sync.clearCalls)
        }

    private class FakeSyncRepository(
        private val unowned: Int,
    ) : SyncRepository {
        var countCalls = 0
        var clearCalls = 0
        var keepCalls = 0
        var countFailure: Exception? = null
        var syncFailure: Exception? = null
        var syncGate: CompletableDeferred<Unit>? = null
        val modes = mutableListOf<SyncMode>()

        override suspend fun countUnownedLiveExpenses(): Int {
            countCalls++
            countFailure?.let { throw it }
            return unowned
        }

        override suspend fun syncNow() = error("o envio do visitante tem de declarar o modo")

        override suspend fun syncNow(mode: SyncMode) {
            modes += mode
            syncGate?.await()
            syncFailure?.let { throw it }
        }

        override suspend fun clearLocalData() {
            clearCalls++
        }

        override suspend fun keepLocalData() {
            keepCalls++
        }

        override fun lastSyncAt(): Long? = null
    }
}
