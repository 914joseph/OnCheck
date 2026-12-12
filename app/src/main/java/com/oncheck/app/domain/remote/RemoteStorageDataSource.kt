package com.oncheck.app.domain.remote

/**
 * Buckets privados do backend. As policies exigem que o primeiro segmento de [path] seja o id do
 * usuário (`<uid>/arquivo.jpg`).
 */
interface RemoteStorageDataSource {
    /** Sem [upsert], enviar para um caminho que já existe falha com [RemoteError.CONFLICT]. */
    suspend fun upload(
        bucket: String,
        path: String,
        data: ByteArray,
        upsert: Boolean = false,
    )

    suspend fun download(
        bucket: String,
        path: String,
    ): ByteArray

    suspend fun delete(
        bucket: String,
        paths: List<String>,
    )
}
