package com.oncheck.app.ui.navigation

import com.oncheck.app.domain.model.RecoveryLink
import com.oncheck.app.domain.model.RecoveryLinkParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * O último link de redefinição que o app recebeu. A mesma URL não entra de novo: girar a tela
 * reentrega o intent e não pode tratar o código, que é de uso único, como um link novo.
 */
@Singleton
class PendingRecoveryLink
    @Inject
    constructor() {
        private val state = MutableStateFlow<RecoveryLink?>(null)
        private var lastOffered: String? = null

        val link: StateFlow<RecoveryLink?> = state.asStateFlow()

        fun offer(raw: String?) {
            if (raw.isNullOrBlank() || raw == lastOffered) return
            val parsed = RecoveryLinkParser.parse(raw)
            if (parsed is RecoveryLink.NotRecovery) return
            lastOffered = raw
            state.value = parsed
        }

        fun consume(): RecoveryLink? = state.getAndUpdate { null }
    }
