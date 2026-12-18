package com.oncheck.app.domain.repository

/** Copia a foto escolhida para o armazenamento privado do app. Sem upload. */
interface FamilyPhotoStore {
    /** Devolve o caminho absoluto do JPEG guardado para [familyId]. */
    suspend fun save(
        sourceUri: String,
        familyId: String,
    ): String

    suspend fun delete(familyId: String)
}
