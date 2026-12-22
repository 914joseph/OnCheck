package com.oncheck.app.domain.remote

/**
 * Buckets privados do backend. As policies exigem que o primeiro segmento de [path] seja o id do
 * usuário (`<uid>/arquivo.jpg`).
 */
interface RemoteStorageDataSource {
    /**
     * Sem [upsert], enviar para um caminho que já existe falha com [RemoteError.CONFLICT].
     * [mimeType] vazio deixa o servidor escolher o tipo.
     */
    suspend fun upload(
        bucket: String,
        path: String,
        data: ByteArray,
        upsert: Boolean = false,
        mimeType: String? = null,
    )

    suspend fun download(
        bucket: String,
        path: String,
    ): ByteArray

    /**
     * Lê um objeto de bucket privado com o papel atual, inclusive `anon`.
     * [download] exige sessão autenticada no Storage.
     */
    suspend fun downloadPublic(
        bucket: String,
        path: String,
    ): ByteArray = download(bucket, path)

    suspend fun delete(
        bucket: String,
        paths: List<String>,
    )

    /**
     * Caminhos completos (`<pasta>/<arquivo>`) dos arquivos da pasta, sem as subpastas. Pagina
     * internamente; a policy de select só devolve os objetos do próprio usuário.
     */
    suspend fun listPaths(
        bucket: String,
        folder: String,
    ): List<String>

    /**
     * URL temporária para ler um objeto de bucket privado. [expiresInSeconds] é o prazo em
     * segundos. Não grave o retorno no banco: a URL vence.
     */
    suspend fun createSignedUrl(
        bucket: String,
        path: String,
        expiresInSeconds: Long,
    ): String
}
