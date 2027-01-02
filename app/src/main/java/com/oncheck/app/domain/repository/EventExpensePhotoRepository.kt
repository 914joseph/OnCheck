package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.EventExpenseSnapshot
import com.oncheck.app.domain.model.EventLink
import com.oncheck.app.domain.model.Expense
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Foto do recibo no evento da família. A foto só sai do aparelho quando a despesa é incluída
 * numa edição da família, e volta a ficar invisível quando o vínculo é desfeito ou o dono sai.
 */
interface EventExpensePhotoRepository {
    /**
     * Publica o instantâneo da despesa incluída e sobe a foto, se ela existir no aparelho e
     * couber no bucket. Falha de rede não desfaz o vínculo: a próxima sincronização tenta de novo.
     */
    suspend fun publish(
        link: EventLink,
        expense: Expense,
        familyId: String,
        actorUserId: String,
    )

    /** Apaga da nuvem a foto e o instantâneo desta despesa. A despesa e o arquivo local ficam. */
    suspend fun retract(
        expenseId: String,
        familyId: String,
    )

    /**
     * Põe a nuvem de acordo com os vínculos deste aparelho: sobe a foto que ficou para trás,
     * apaga o instantâneo de vínculo desfeito e a foto de quem saiu da família, e relê o que os
     * outros membros incluíram.
     */
    suspend fun sync(
        familyId: String,
        actorUserId: String,
    )

    /** Centavos das notas de outros membros incluídas nesta edição. Vazio se nada chegou ainda. */
    suspend fun foreignCents(editionId: String): List<Long>

    /** Despesas de outros membros incluídas nesta edição. A despesa em si não vem. */
    fun observeForeign(editionId: String): Flow<List<EventExpenseSnapshot>>

    /** A cópia da foto de outro membro que já está neste aparelho, ou null. */
    suspend fun cachedPhotoPath(snapshot: EventExpenseSnapshot): String?

    /** Baixa a foto de outro membro. Devolve o caminho da cópia, ou null se não foi possível. */
    suspend fun downloadPhoto(snapshot: EventExpenseSnapshot): String?

    object None : EventExpensePhotoRepository {
        override suspend fun publish(
            link: EventLink,
            expense: Expense,
            familyId: String,
            actorUserId: String,
        ) = Unit

        override suspend fun retract(
            expenseId: String,
            familyId: String,
        ) = Unit

        override suspend fun sync(
            familyId: String,
            actorUserId: String,
        ) = Unit

        override suspend fun foreignCents(editionId: String): List<Long> = emptyList()

        override fun observeForeign(editionId: String): Flow<List<EventExpenseSnapshot>> = flowOf(emptyList())

        override suspend fun cachedPhotoPath(snapshot: EventExpenseSnapshot): String? = null

        override suspend fun downloadPhoto(snapshot: EventExpenseSnapshot): String? = null
    }
}
