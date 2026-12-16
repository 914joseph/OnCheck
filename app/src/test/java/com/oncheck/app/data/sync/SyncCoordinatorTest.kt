package com.oncheck.app.data.sync

import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.SessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncCoordinatorTest {
    @Test
    fun `without a session nothing is scheduled`() {
        val scheduler = RecordingScheduler()
        val coordinator = SyncCoordinator(session(userId = null), scheduler, SyncGate())

        coordinator.onForeground()
        coordinator.onLocalChange()
        coordinator.onSessionAvailable()

        assertEquals(0, scheduler.automatic)
        assertEquals(0, scheduler.periodic)
    }

    @Test
    fun `foreground, write and session each schedule one automatic sync`() {
        val scheduler = RecordingScheduler()
        val coordinator = SyncCoordinator(session(userId = "user-1"), scheduler, SyncGate())

        coordinator.onForeground()
        coordinator.onLocalChange()
        coordinator.onSessionAvailable()

        assertEquals(3, scheduler.automatic)
        assertEquals(3, scheduler.periodic)
    }

    private fun session(userId: String?) =
        object : SessionManager {
            override val session: Flow<Session> = MutableStateFlow(Session.Guest)

            override fun currentUserId(): String? = userId

            override suspend fun continueAsGuest() = Unit

            override suspend fun refresh() = Unit

            override suspend fun signOut() = Unit
        }

    private class RecordingScheduler : SyncScheduler {
        var automatic: Int = 0
        var periodic: Int = 0

        override fun enqueueAutomatic() {
            automatic++
        }

        override fun ensurePeriodic() {
            periodic++
        }
    }
}
