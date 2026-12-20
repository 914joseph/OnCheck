package com.oncheck.app.domain.repository

/** Copia o comprovante do pagamento para o armazenamento privado. Sem upload. */
interface PaymentReceiptStore {
    suspend fun save(
        sourceUri: String,
        paymentId: String,
    ): String

    suspend fun delete(paymentId: String)

    fun localPath(paymentId: String): String

    suspend fun exists(paymentId: String): Boolean

    suspend fun read(paymentId: String): ByteArray?

    suspend fun write(
        paymentId: String,
        bytes: ByteArray,
    )
}
