package com.oncheck.app.ui.navigation

import com.oncheck.app.domain.model.FamilyInviteLink
import com.oncheck.app.domain.model.FamilyInviteLinks
import com.oncheck.app.domain.model.FamilyRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * O último convite que o app recebeu. A mesma URL não entra de novo: girar a tela reentrega o
 * intent. Um código digitado entra mesmo que a URL anterior fosse igual.
 */
@Singleton
class PendingInviteLink
    @Inject
    constructor() {
        private val state = MutableStateFlow<FamilyInviteLink?>(null)
        private var lastOffered: String? = null

        val link: StateFlow<FamilyInviteLink?> = state.asStateFlow()

        fun offer(raw: String?) {
            if (raw.isNullOrBlank() || raw == lastOffered) return
            val parsed = FamilyInviteLinks.parse(raw)
            if (parsed is FamilyInviteLink.NotInvite) return
            lastOffered = raw
            state.value = parsed
        }

        fun offerCode(raw: String) {
            val parsed =
                try {
                    FamilyInviteLink.Code(FamilyRules.normalizeInviteCode(raw))
                } catch (ignored: IllegalArgumentException) {
                    FamilyInviteLink.Invalid
                }
            state.value = parsed
        }

        fun consume(): FamilyInviteLink? = state.getAndUpdate { null }
    }
