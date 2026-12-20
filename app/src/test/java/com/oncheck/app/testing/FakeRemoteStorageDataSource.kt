package com.oncheck.app.testing

import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteStorageDataSource

/** Buckets em memória. */
class FakeRemoteStorageDataSource :
    FakeRemote(),
    RemoteStorageDataSource {
    private val files = linkedMapOf<String, ByteArray>()

    /** Caminhos guardados, no formato `bucket/caminho`. */
    val storedPaths: List<String> get() = files.keys.toList()

    /** Ordem das operações que passaram de [beforeCall], no formato `upload:caminho` ou `delete:caminho`. */
    val operations = mutableListOf<String>()

    var lastMimeType: String? = null

    /** Quando não é `null`, a próxima exclusão falha depois de contar a chamada. */
    var failDeleteWith: RemoteError? = null

    override suspend fun upload(
        bucket: String,
        path: String,
        data: ByteArray,
        upsert: Boolean,
        mimeType: String?,
    ) {
        beforeCall()
        operations += "upload:$path"
        lastMimeType = mimeType
        val key = key(bucket, path)
        if (files.containsKey(key) && !upsert) throw RemoteException(RemoteError.CONFLICT)
        files[key] = data.copyOf()
    }

    override suspend fun download(
        bucket: String,
        path: String,
    ): ByteArray {
        beforeCall()
        return files[key(bucket, path)]?.copyOf() ?: throw RemoteException(RemoteError.NOT_FOUND)
    }

    override suspend fun delete(
        bucket: String,
        paths: List<String>,
    ) {
        beforeCall()
        failDeleteWith?.let {
            failDeleteWith = null
            throw RemoteException(it)
        }
        paths.forEach {
            operations += "delete:$it"
            files.remove(key(bucket, it))
        }
    }

    override suspend fun createSignedUrl(
        bucket: String,
        path: String,
        expiresInSeconds: Long,
    ): String {
        beforeCall()
        operations += "sign:$path"
        if (!files.containsKey(key(bucket, path))) throw RemoteException(RemoteError.NOT_FOUND)
        return "https://example.test/sign/$bucket/$path?exp=$expiresInSeconds"
    }

    override suspend fun listPaths(
        bucket: String,
        folder: String,
    ): List<String> {
        beforeCall()
        val prefix = folder.trim('/')
        operations += "list:$prefix"
        val bucketPrefix = "$bucket/$prefix/"
        return files.keys
            .filter { it.startsWith(bucketPrefix) }
            .map { it.removePrefix("$bucket/") }
            .sorted()
    }

    private fun key(
        bucket: String,
        path: String,
    ) = "$bucket/$path"
}
