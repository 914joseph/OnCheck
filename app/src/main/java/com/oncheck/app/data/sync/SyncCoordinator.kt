package com.oncheck.app.data.sync

import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SyncTrigger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncCoordinator
    @Inject
    constructor(
        private val sessionManager: SessionManager,
        private val scheduler: SyncScheduler,
        private val gate: SyncGate,
    ) : SyncTrigger {
        override fun onLocalChange() = scheduleAutomatic()

        fun onForeground() = scheduleAutomatic()

        fun onSessionAvailable() = scheduleAutomatic()

        private fun scheduleAutomatic() {
            if (sessionManager.currentUserId() == null) return
            gate.requestAnotherPass()
            scheduler.ensurePeriodic()
            scheduler.enqueueAutomatic()
        }
    }
