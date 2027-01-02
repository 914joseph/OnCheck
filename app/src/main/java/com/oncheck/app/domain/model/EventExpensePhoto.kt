package com.oncheck.app.domain.model

/** Foto do recibo que sai do aparelho só porque a despesa entrou num evento da família. */
object EventExpensePhoto {
    const val BUCKET = "event-receipts"
    const val JPEG_MIME = "image/jpeg"
    const val MAX_BYTES = 2 * 1024 * 1024

    /** Um objeto por despesa, dentro da pasta da família: `<familyId>/<expenseId>.jpg`. */
    fun objectPath(
        familyId: String,
        expenseId: String,
    ): String {
        val path = "$familyId/$expenseId.jpg"
        require(isObjectPath(path)) { "O caminho da foto do evento é inválido." }
        return path
    }

    /** A foto só vai se existir neste aparelho e couber no limite do bucket. */
    fun canSend(
        existsLocally: Boolean,
        sizeBytes: Int,
    ): Boolean = existsLocally && sizeBytes in 1..MAX_BYTES

    private fun isObjectPath(path: String): Boolean {
        val parts = path.split('/')
        if (parts.size != 2) return false
        val fileName = parts[1]
        return isSafeId(parts[0]) && fileName.endsWith(".jpg") && isSafeId(fileName.removeSuffix(".jpg"))
    }

    private fun isSafeId(value: String): Boolean =
        value.isNotBlank() &&
            value != "." &&
            value != ".." &&
            !value.contains('/') &&
            !value.contains('\\')
}

/** O que os outros membros veem de uma despesa incluída no evento da família. A despesa não vem. */
data class EventExpenseSnapshot(
    val expenseId: String,
    val editionId: String,
    val merchantName: String,
    val amountCents: Long,
    val date: Long,
    /** Caminho do objeto no bucket; null quando o dono não tinha foto para enviar. */
    val photoPath: String? = null,
)

/** Evento com edição aberta, pronto para receber uma nota. */
data class OpenEvent(
    val seriesId: String,
    val editionId: String,
    val name: String,
    val scope: EventScope,
)
