package com.oncheck.app.data.sync

/** Agenda o sync automático. A implementação real usa um único work por nome. */
interface SyncScheduler {
    fun enqueueAutomatic()

    fun ensurePeriodic()
}
