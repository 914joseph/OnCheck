package com.oncheck.app.data.repository

import com.oncheck.app.domain.model.AvatarPath
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteProfile
import com.oncheck.app.domain.remote.RemoteStorageDataSource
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
    ) : ProfileRepository {
        override suspend fun load(): UserProfile {
            val userId = requireUserId()
            val row = remote.fetchProfile(userId)
            val path = row?.avatarPath
            val jpeg =
                if (path != null && AvatarPath.belongsTo(userId, path)) {
                    downloadAvatar(path)
                } else {
                    null
                }
            return UserProfile(displayName = row?.displayName, avatarJpeg = jpeg)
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
            return name
        }

        override suspend fun updateAvatar(jpeg: ByteArray) {
            if (jpeg.isEmpty() || jpeg.size > ProfilePhoto.MAX_BYTES) throw ProfilePhotoException()
            val userId = requireUserId()
            val existing = remote.fetchProfile(userId)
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

        private fun requireUserId(): String =
            sessionManager.currentUserId() ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)

        private companion object {
            const val JPEG_MIME = "image/jpeg"
        }
    }
