package com.oncheck.app.ui.navigation

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import javax.inject.Inject
import javax.inject.Singleton

/** Id da despesa compartilhada que a notificação de prazo pediu para abrir. */
@Singleton
class PendingSharedExpense
    @Inject
    constructor() {
        private val state = MutableStateFlow<String?>(null)

        val expenseId: StateFlow<String?> = state.asStateFlow()

        fun offer(id: String?) {
            if (id.isNullOrBlank()) return
            state.value = id
        }

        fun consume(): String? = state.getAndUpdate { null }
    }

@HiltViewModel
class PendingSharedExpenseViewModel
    @Inject
    constructor(
        private val pending: PendingSharedExpense,
    ) : ViewModel() {
        val expenseId = pending.expenseId

        fun consume(): String? = pending.consume()
    }
