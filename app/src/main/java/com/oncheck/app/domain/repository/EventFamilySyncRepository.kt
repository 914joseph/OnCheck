package com.oncheck.app.domain.repository

/** Publica e puxa o evento da família. Evento pessoal não passa por aqui. */
interface EventFamilySyncRepository {
    suspend fun syncFamily(
        familyId: String,
        actorUserId: String,
    )

    object None : EventFamilySyncRepository {
        override suspend fun syncFamily(
            familyId: String,
            actorUserId: String,
        ) = Unit
    }
}
