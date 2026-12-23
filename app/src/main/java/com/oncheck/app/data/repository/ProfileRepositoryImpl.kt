package com.oncheck.app.data.repository

import com.oncheck.app.domain.model.AvatarPath
import com.oncheck.app.domain.model.GoogleProfileClaims
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteProfile
import com.oncheck.app.domain.remote.RemoteStorageDataSource
import com.oncheck.app.domain.repository.GoogleAvatarFetcher
import com.oncheck.app.domain.repository.ProfileDisplayCache
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.validation.ProfileName
import com.oncheck.app.domain.validation.ProfileNameError
import kotlinx.coroutines.CancellationException
import java.util.UUID
import javax.inject.Inject

/**
 * A foto nova sobe antes de a linha mudar. A antiga só é apagada depois que `avatar_path` aponta
 * para a nova. Assim uma falha no meio deixa o perfil como estava.
 */
class ProfileRepositoryImpl
    @Inject
    constructor(
        private val remote: RemoteDataSource,
        private val storage: RemoteStorageDataSource,
        private val sessionManager: SessionManager,
        private val auth: RemoteAuthDataSource,
        private val googleAvatars: GoogleAvatarFetcher,
        private val displayCache: ProfileDisplayCache,
    ) : ProfileRepository {
        override suspend fun load(): UserProfile {
            val userId = requireUserId()
            val row = fillFromGoogle(userId, remote.fetchProfile(userId))
            val path = row?.avatarPath
            val jpeg =
                if (path != null && AvatarPath.belongsTo(userId, path)) {
                    downloadAvatar(path)
                } else {
                    null
                }
            val profile = UserProfile(displayName = row?.displayName, avatarJpeg = jpeg)
            rememberDisplay(userId, profile)
            return profile
        }

        override suspend fun cachedDisplay(): UserProfile? {
            val userId = sessionManager.currentUserId() ?: return null
            return displayCache.read(userId)
        }

        override suspend fun peekCachedDisplay(): UserProfile? = displayCache.peek()

        override suspend fun clearCachedDisplay() {
            displayCache.clear()
        }

        override suspend fun updateDisplayName(raw: String): String {
            val name = ProfileName.normalize(raw)
            when (ProfileName.validate(name)) {
                ProfileNameError.EMPTY -> throw IllegalArgumentException("Informe um nome.")
                ProfileNameError.TOO_LONG -> throw IllegalArgumentException("O nome é longo demais.")
                null -> Unit
            }
            val userId = requireUserId()
            val existing = remote.fetchProfile(userId)
            if (existing == null) {
                remote.insertProfile(RemoteProfile(id = userId, displayName = name, avatarPath = null))
            } else {
                remote.updateProfileDisplayName(userId, name)
            }
            val cached = displayCache.read(userId)
            rememberDisplay(userId, UserProfile(displayName = name, avatarJpeg = cached?.avatarJpeg))
            return name
        }

        override suspend fun updateAvatar(jpeg: ByteArray) {
            if (jpeg.isEmpty() || jpeg.size > ProfilePhoto.MAX_BYTES) throw ProfilePhotoException()
            val userId = requireUserId()
            val existing = remote.fetchProfile(userId)
            storeAvatar(userId, existing, jpeg)
            val cached = displayCache.read(userId)
            rememberDisplay(
                userId,
                UserProfile(displayName = cached?.displayName ?: existing?.displayName, avatarJpeg = jpeg),
            )
        }

        /**
         * Copia só o campo que ainda está vazio. A releitura imediatamente antes de gravar evita
         * trocar um nome ou uma foto que a pessoa salvou enquanto a foto do Google baixava.
         */
        private suspend fun fillFromGoogle(
            userId: String,
            row: RemoteProfile?,
        ): RemoteProfile? {
            val google = auth.googleAccountProfile() ?: return row
            var current = row
            val name = googleName(google.displayName)
            if (current?.displayName.isNullOrBlank() && name != null) {
                current = writeNameIfMissing(userId, name) ?: current
            }
            val picture = google.pictureUrl?.let(GoogleProfileClaims::pictureUrl)
            if (current?.avatarPath.isNullOrBlank() && picture != null) {
                current = writeAvatarIfMissing(userId, picture) ?: current
            }
            return current
        }

        private suspend fun writeNameIfMissing(
            userId: String,
            name: String,
        ): RemoteProfile? =
            try {
                val latest = remote.fetchProfile(userId)
                if (!latest?.displayName.isNullOrBlank()) {
                    latest
                } else if (latest == null) {
                    val created = RemoteProfile(id = userId, displayName = name, avatarPath = null)
                    remote.insertProfile(created)
                    created
                } else {
                    remote.updateProfileDisplayName(userId, name)
                    latest.copy(displayName = name)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }

        private suspend fun writeAvatarIfMissing(
            userId: String,
            pictureUrl: String,
        ): RemoteProfile? {
            val jpeg =
                try {
                    googleAvatars.fetchJpeg(pictureUrl)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            if (jpeg == null || jpeg.isEmpty() || jpeg.size > ProfilePhoto.MAX_BYTES) return null
            return try {
                val latest = remote.fetchProfile(userId)
                if (!latest?.avatarPath.isNullOrBlank()) {
                    latest
                } else {
                    val path = storeAvatar(userId, latest, jpeg)
                    RemoteProfile(id = userId, displayName = latest?.displayName, avatarPath = path)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }

        private suspend fun storeAvatar(
            userId: String,
            existing: RemoteProfile?,
            jpeg: ByteArray,
        ): String {
            val path = AvatarPath.create(userId, "${UUID.randomUUID()}.jpg")
            storage.upload(
                bucket = ProfilePhoto.BUCKET,
                path = path,
                data = jpeg,
                upsert = false,
                mimeType = JPEG_MIME,
            )
            try {
                if (existing == null) {
                    remote.insertProfile(RemoteProfile(id = userId, displayName = null, avatarPath = path))
                } else {
                    remote.updateProfileAvatarPath(userId, path)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                deleteQuietly(path)
                throw e
            }
            val previous = existing?.avatarPath
            if (previous != null && previous != path && AvatarPath.belongsTo(userId, previous)) {
                deleteQuietly(previous)
            }
            return path
        }

        private fun googleName(raw: String?): String? {
            val name = raw?.let(ProfileName::normalize) ?: return null
            return name.takeIf { ProfileName.validate(name) == null }
        }

        private suspend fun downloadAvatar(path: String): ByteArray? =
            try {
                val bytes = storage.download(ProfilePhoto.BUCKET, path)
                if (bytes.size > ProfilePhoto.MAX_BYTES) null else bytes
            } catch (e: RemoteException) {
                if (e.error == RemoteError.NOT_FOUND) null else throw e
            }

        private suspend fun deleteQuietly(path: String) {
            try {
                storage.delete(ProfilePhoto.BUCKET, listOf(path))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A linha já aponta para a foto certa, ou a nova nem chegou a valer. Órfão não desfaz o perfil.
            }
        }

        private suspend fun rememberDisplay(
            userId: String,
            profile: UserProfile,
        ) {
            try {
                displayCache.write(userId, profile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A leitura ou a gravação remota já valeu. Sem cópia, a próxima abertura baixa de novo.
            }
        }

        private fun requireUserId(): String =
            sessionManager.currentUserId() ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)

        private companion object {
            const val JPEG_MIME = "image/jpeg"
        }
    }
