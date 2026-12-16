package com.oncheck.app.domain.model

/** Quem ficou com a linha quando os dois lados tinham mudado. */
enum class SyncWinner { LOCAL, REMOTE }

/**
 * Conflito já resolvido pelo `updatedAt` mais recente. Serve para auditoria e teste:
 * a tela não lista estes registros.
 */
data class SyncConflict(
    val entity: String,
    val id: String,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long,
    val winner: SyncWinner,
)
