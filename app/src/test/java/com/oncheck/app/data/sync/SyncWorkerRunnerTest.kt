package com.oncheck.app.data.sync

import androidx.work.ListenableWorker.Result
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SyncRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncWorkerRunnerTest {
    @Test
    fun `without a session the run succeeds and does not call the server`() =
        runBlocking {
            var calls = 0
            val runner = runner(userId = null, gate = SyncGate()) { calls++ }

            assertEquals(Result.success(), runner.run())
            assertEquals(0, calls)
        }

    @Test
    fun `a pass requested during the sync runs again without another worker`() =
        runBlocking {
            val gate = SyncGate()
            var calls = 0
            val runner =
                runner(userId = "user-1", gate = gate) {
                    calls++
                    if (calls == 1) gate.requestAnotherPass()
                }

            assertEquals(Result.success(), runner.run())
            assertEquals(2, calls)
        }

    @Test
    fun `a network failure asks WorkManager to retry`() =
        runBlocking {
            val runner =
                runner(userId = "user-1", gate = SyncGate()) {
                    throw RemoteException(RemoteError.NETWORK)
                }

            assertEquals(Result.retry(), runner.run())
        }

    private fun runner(
        userId: String?,
        gate: SyncGate,
        onSync: suspend () -> Unit,
    ) = SyncWorkerRunner(
        repository =
            object : SyncRepository {
                override suspend fun syncNow() = onSync()

                override suspend fun clearLocalData() = Unit

                override suspend fun keepLocalData() = Unit

                override fun lastSyncAt(): Long? = null
            },
        sessionManager =
            object : SessionManager {
                override val session: Flow<Session> = flowOf(Session.Guest)

                override fun currentUserId(): String? = userId

                override suspend fun continueAsGuest() = Unit

                override suspend fun refresh() = Unit

                override suspend fun signOut() = Unit
            },
        gate = gate,
        reminders = com.oncheck.app.domain.repository.NoDeadlineReminderScheduler,
    )
}
