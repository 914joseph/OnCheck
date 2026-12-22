package com.oncheck.app.data.remote

import com.oncheck.app.domain.remote.RemoteStorageDataSource
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

@Singleton
class SupabaseStorageDataSource
    @Inject
    constructor(
        private val provider: SupabaseClientProvider,
    ) : RemoteStorageDataSource {
        private val storage get() = provider.client.storage

        override suspend fun upload(
            bucket: String,
            path: String,
            data: ByteArray,
            upsert: Boolean,
            mimeType: String?,
        ) {
            require(path.isNotBlank()) { "O caminho do arquivo não pode ficar vazio." }
            remoteCall {
                storage.from(bucket).upload(path, data) {
                    this.upsert = upsert
                    if (mimeType != null) contentType = ContentType.parse(mimeType)
                }
            }
        }

        override suspend fun download(
            bucket: String,
            path: String,
        ): ByteArray = remoteCall { storage.from(bucket).downloadAuthenticated(path) }

        override suspend fun downloadPublic(
            bucket: String,
            path: String,
        ): ByteArray =
            remoteCall {
                // Bucket privado: /object/public exige bucket público. O papel anon ainda
                // manda a chave publicável em /object/authenticated e o RLS decide.
                storage.from(bucket).downloadAuthenticated(path)
            }

        override suspend fun delete(
            bucket: String,
            paths: List<String>,
        ) {
            if (paths.isEmpty()) return
            remoteCall { storage.from(bucket).delete(paths) }
        }

        override suspend fun listPaths(
            bucket: String,
            folder: String,
        ): List<String> {
            val prefix = folder.trim('/')
            require(prefix.isNotEmpty()) { "A pasta do Storage não pode ficar vazia." }
            return remoteCall {
                val paths = mutableListOf<String>()
                var offset = 0
                while (true) {
                    val page =
                        storage.from(bucket).list(prefix) {
                            limit = PAGE_SIZE
                            this.offset = offset
                        }
                    page.forEach { file ->
                        // Subpastas vêm com id nulo; só os arquivos entram na lista.
                        val fileId: String? = file.id
                        if (fileId != null && file.name.isNotBlank()) paths += "$prefix/${file.name}"
                    }
                    if (page.size < PAGE_SIZE) break
                    offset += PAGE_SIZE
                }
                paths
            }
        }

        override suspend fun createSignedUrl(
            bucket: String,
            path: String,
            expiresInSeconds: Long,
        ): String {
            require(path.isNotBlank()) { "O caminho do arquivo não pode ficar vazio." }
            require(expiresInSeconds > 0L) { "A validade da URL assinada deve ser positiva." }
            return remoteCall { storage.from(bucket).createSignedUrl(path, expiresInSeconds.seconds) }
        }

        private companion object {
            const val PAGE_SIZE = 100
        }
    }
