package com.oncheck.app.ui.navigation

import androidx.lifecycle.ViewModel
import com.oncheck.app.domain.model.ExpenseShareLink
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class PendingExpenseShareViewModel
    @Inject
    constructor(
        private val pendingExpenseShareLink: PendingExpenseShareLink,
    ) : ViewModel() {
        val link: StateFlow<ExpenseShareLink?> = pendingExpenseShareLink.link

        fun consume(): ExpenseShareLink? = pendingExpenseShareLink.consume()
    }
