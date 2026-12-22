package com.oncheck.app.ui.navigation

import com.oncheck.app.domain.model.ExpenseShareLink
import com.oncheck.app.domain.model.ExpenseShareLinks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * O último link de nota que o app recebeu. A mesma URL não entra de novo: girar a tela
 * reentrega o intent.
 */
@Singleton
class PendingExpenseShareLink
    @Inject
    constructor() {
        private val state = MutableStateFlow<ExpenseShareLink?>(null)
        private var lastOffered: String? = null

        val link: StateFlow<ExpenseShareLink?> = state.asStateFlow()

        fun offer(raw: String?) {
            if (raw.isNullOrBlank() || raw == lastOffered) return
            val parsed = ExpenseShareLinks.parse(raw)
            if (parsed is ExpenseShareLink.NotShare) return
            lastOffered = raw
            state.value = parsed
        }

        fun consume(): ExpenseShareLink? = state.getAndUpdate { null }
    }
