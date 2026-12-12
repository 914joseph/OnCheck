package com.oncheck.app.domain.repository

import kotlinx.coroutines.flow.Flow

/** Guarda no aparelho a escolha de usar o app como visitante. Não é uma sessão remota. */
interface GuestModeStore {
    /** `true` depois que a pessoa continuou como visitante ou saiu de uma conta. */
    val chosen: Flow<Boolean>

    /** Grava a escolha de forma durável: ela precisa sobreviver a um `force-stop`. */
    suspend fun markChosen()
}
