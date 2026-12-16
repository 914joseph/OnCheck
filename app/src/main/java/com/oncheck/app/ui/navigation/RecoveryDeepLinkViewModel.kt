package com.oncheck.app.ui.navigation

import androidx.lifecycle.ViewModel
import com.oncheck.app.domain.model.RecoveryLink
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** A navegação observa o link; quem troca o código pela sessão é a tela de nova senha. */
@HiltViewModel
class RecoveryDeepLinkViewModel
    @Inject
    constructor(
        pendingRecoveryLink: PendingRecoveryLink,
    ) : ViewModel() {
        val link: StateFlow<RecoveryLink?> = pendingRecoveryLink.link
    }
