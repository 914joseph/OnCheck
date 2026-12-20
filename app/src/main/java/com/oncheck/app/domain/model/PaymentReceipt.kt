package com.oncheck.app.domain.model

/** Bucket privado dos comprovantes da família. O banco guarda só o caminho do objeto. */
object PaymentReceipt {
    const val BUCKET = "receipts"
    const val SIGNED_URL_SECONDS = 300L
    const val MAX_BYTES = 2 * 1024 * 1024
    const val JPEG_MIME = "image/jpeg"

    fun objectPath(
        familyId: String,
        paymentId: String,
    ): String {
        val path = "$familyId/$paymentId.jpg"
        require(isObjectPath(path)) { "O caminho do comprovante é inválido." }
        return path
    }

    fun isObjectPath(path: String): Boolean {
        val parts = path.split('/')
        if (parts.size != 2) return false
        val familyId = parts[0]
        val fileName = parts[1]
        return isSafeId(familyId) && fileName.endsWith(".jpg") && isSafeId(fileName.removeSuffix(".jpg"))
    }

    fun isLocalPath(path: String): Boolean =
        path.isNotBlank() &&
            !path.contains("://") &&
            (path.contains('/') || path.contains('\\')) &&
            !isObjectPath(path)

    fun isStoredPath(path: String): Boolean = isObjectPath(path) || isLocalPath(path)

    private fun isSafeId(value: String): Boolean =
        value.isNotBlank() &&
            value != "." &&
            value != ".." &&
            !value.contains('/') &&
            !value.contains('\\')
}
