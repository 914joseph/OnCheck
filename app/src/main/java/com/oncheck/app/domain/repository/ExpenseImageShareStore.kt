package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.ExpenseShareCard

/** Prepara o JPEG temporário que o FileProvider entrega à folha do sistema. */
interface ExpenseImageShareStore {
    /** Copia a foto do recibo para o cache de compartilhamento. Devolve o caminho absoluto. */
    suspend fun preparePhoto(sourcePath: String): String

    /** Desenha o cartão e grava o JPEG no cache de compartilhamento. Devolve o caminho absoluto. */
    suspend fun prepareCard(card: ExpenseShareCard): String

    /** Apaga arquivos de compartilhamento com mais de um dia. */
    suspend fun clearStale(now: Long = System.currentTimeMillis())
}
