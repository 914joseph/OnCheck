package com.oncheck.app.domain.repository

/**
 * Publica e puxa o evento da família. Evento pessoal não passa por aqui.
 *
 * A saída de um membro também entra aqui: no servidor é o status dele que desfaz os vínculos das
 * despesas dessa pessoa nas edições da família e revoga as fotos do evento.
 */
interface EventFamilySyncRepository {
    suspend fun syncFamily(
        familyId: String,
        actorUserId: String,
    )

    /** Avisa o servidor que o membro [memberId] saiu da família, sozinho ou removido. */
    suspend fun publishMemberLeft(
        memberId: String,
        updatedAt: Long,
    ) = Unit

    object None : EventFamilySyncRepository {
        override suspend fun syncFamily(
            familyId: String,
            actorUserId: String,
        ) = Unit

        override suspend fun publishMemberLeft(
            memberId: String,
            updatedAt: Long,
        ) = Unit
    }
}
