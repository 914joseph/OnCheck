package com.oncheck.app.domain.repository

/** Copia o comprovante do pagamento para o armazenamento privado. Sem upload. */
interface PaymentReceiptStore {
    suspend fun save(
        sourceUri: String,
        paymentId: String,
    ): String

    suspend fun delete(paymentId: String)
}
