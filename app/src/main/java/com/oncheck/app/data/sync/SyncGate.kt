package com.oncheck.app.data.sync

import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * O unique work com KEEP não entra de novo enquanto o passe atual roda.
 * A flag pede outro passe para a escrita que chegou no meio não ficar para trás.
 */
@Singleton
class SyncGate
    @Inject
    constructor() {
        private val again = AtomicBoolean(false)

        fun requestAnotherPass() {
            again.set(true)
        }

        /** Lê e zera. `true` quando chegou pedido desde a última leitura. */
        fun consume(): Boolean = again.getAndSet(false)
    }
