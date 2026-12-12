package com.oncheck.app.testing

import com.oncheck.app.domain.repository.GuestModeStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Escolha de visitante em memória. [markCount] mostra se alguém gravou a escolha. */
class FakeGuestModeStore(
    chosen: Boolean = false,
) : GuestModeStore {
    private val state = MutableStateFlow(chosen)

    override val chosen: Flow<Boolean> = state

    var markCount: Int = 0
        private set

    override suspend fun markChosen() {
        markCount++
        state.value = true
    }
}
