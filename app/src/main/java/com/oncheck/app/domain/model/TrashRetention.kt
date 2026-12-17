package com.oncheck.app.domain.model

/**
 * Quanto tempo uma despesa excluída fica na lixeira antes de ser apagada de vez.
 * O prazo é contínuo: 30 dias de 24 horas a partir de [deletedAt], não o calendário.
 */
object TrashRetention {
    const val DAYS: Long = 30L
    const val MILLIS: Long = DAYS * 24L * 60L * 60L * 1000L

    fun isExpired(
        deletedAt: Long,
        now: Long,
    ): Boolean = now - deletedAt >= MILLIS

    /**
     * Dias que ainda faltam, arredondados para cima. No instante da exclusão são 30;
     * no último dia incompleto ainda é 1. Zero só quando o prazo já venceu.
     */
    fun remainingWholeDays(
        deletedAt: Long,
        now: Long,
    ): Long {
        val remaining = deletedAt + MILLIS - now
        if (remaining <= 0L) return 0L
        val day = 24L * 60L * 60L * 1000L
        return (remaining + day - 1L) / day
    }
}
