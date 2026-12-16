package com.oncheck.app.domain.model

import com.oncheck.app.domain.remote.RemoteError

/** O que a Home e o Perfil mostram sobre a sincronização. */
enum class SyncPhase { HIDDEN, NEVER, SYNCING, SYNCED, PENDING, ERROR }

data class SyncSnapshot(
    val signedIn: Boolean,
    val running: Boolean,
    val pendingCount: Int,
    val lastSyncAt: Long?,
    val failure: RemoteError?,
) {
    val phase: SyncPhase
        get() =
            when {
                !signedIn -> SyncPhase.HIDDEN
                running -> SyncPhase.SYNCING
                failure != null -> SyncPhase.ERROR
                pendingCount > 0 -> SyncPhase.PENDING
                lastSyncAt != null -> SyncPhase.SYNCED
                else -> SyncPhase.NEVER
            }

    companion object {
        val SignedOut =
            SyncSnapshot(
                signedIn = false,
                running = false,
                pendingCount = 0,
                lastSyncAt = null,
                failure = null,
            )
    }
}
