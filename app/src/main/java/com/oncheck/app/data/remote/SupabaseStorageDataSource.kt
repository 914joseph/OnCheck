package com.oncheck.app.data.remote

import com.oncheck.app.domain.remote.RemoteStorageDataSource
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import javax.inject.Inject
import javax.inject.Singleton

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

        override suspend fun delete(
            bucket: String,
            paths: List<String>,
        ) {
            if (paths.isEmpty()) return
            remoteCall { storage.from(bucket).delete(paths) }
        }
    }
