package com.oncheck.app.domain.repository

/** Miniatura local e, quando o arquivo não está no aparelho, a URL assinada de curta duração. */
data class ReceiptImage(
    val localPath: String?,
    val signedUrl: String?,
) {
    val hasImage: Boolean get() = localPath != null || signedUrl != null
}

interface PaymentReceiptRepository {
    suspend fun saveLocal(
        sourceUri: String,
        paymentId: String,
    ): String

    suspend fun deleteLocal(paymentId: String)

    /**
     * Publica família e membros, envia o JPEG e devolve o caminho do objeto.
     * Falha sobe: o pagamento local já foi gravado pelo chamador.
     */
    suspend fun upload(
        familyId: String,
        paymentId: String,
        actorUserId: String,
    ): String

    suspend fun resolveImage(
        familyId: String,
        paymentId: String,
        storedPath: String,
        actorUserId: String,
    ): ReceiptImage

    /** Tenta de novo quando o pagamento ainda aponta para o arquivo local. */
    suspend fun retryUpload(
        familyId: String,
        paymentId: String,
        storedPath: String?,
        actorUserId: String,
    ): String?

    suspend fun deleteForExpense(
        expenseId: String,
        familyId: String,
        actorUserId: String,
    )
}
