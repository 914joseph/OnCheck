package com.oncheck.app.data.remote

import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Marca o instante em que a sessão de recuperação entra no cliente só para gravar a senha nova.
 * O sync não pode disparar nesse intervalo: a pessoa ainda não entrou de verdade.
 */
@Singleton
class RecoverySessionGuard
    @Inject
    constructor() {
        private val depth = AtomicInteger(0)

        fun isActive(): Boolean = depth.get() > 0

        suspend fun <T> inRecovery(block: suspend () -> T): T {
            depth.incrementAndGet()
            try {
                return block()
            } finally {
                depth.decrementAndGet()
            }
        }
    }
