package com.oncheck.app.data.local

import android.content.Context
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.repository.ProfileDisplayCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Cópia de exibição em filesDir/profile-display/, fora do Room e fora de cacheDir. */
@Singleton
class ProfileDisplayCacheImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : ProfileDisplayCache {
        private val mutex = Mutex()

        override suspend fun read(userId: String): UserProfile? =
            withContext(Dispatchers.IO) {
                mutex.withLock { readLocked(userId) }
            }

        override suspend fun peek(): UserProfile? =
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    val owner = readUtf8(File(directory(), OWNER_FILE)) ?: return@withLock null
                    readLocked(owner)
                }
            }

        override suspend fun write(
            userId: String,
            profile: UserProfile,
        ) {
            withContext(Dispatchers.IO) {
                mutex.withLock { writeLocked(userId, profile) }
            }
        }

        override suspend fun clear() {
            withContext(Dispatchers.IO) {
                mutex.withLock { clearLocked() }
            }
        }

        private fun readLocked(userId: String): UserProfile? {
            if (!isSafeId(userId)) return null
            val directory = directory()
            val owner = readUtf8(File(directory, OWNER_FILE)) ?: return null
            if (owner != userId) return null
            val nameFile = File(directory, NAME_FILE)
            val displayName = if (nameFile.isFile) readUtf8(nameFile) else null
            val photoFile = File(directory, PHOTO_FILE)
            val jpeg =
                if (photoFile.isFile) {
                    val bytes = photoFile.readBytes()
                    bytes.takeIf { it.isNotEmpty() && it.size <= ProfilePhoto.MAX_BYTES }
                } else {
                    null
                }
            return UserProfile(displayName = displayName, avatarJpeg = jpeg)
        }

        private fun writeLocked(
            userId: String,
            profile: UserProfile,
        ) {
            if (!isSafeId(userId)) return
            val directory = directory()
            if (!directory.exists() && !directory.mkdirs()) return
            try {
                writeUtf8(File(directory, OWNER_FILE), userId)
                val nameFile = File(directory, NAME_FILE)
                val displayName = profile.displayName
                if (displayName == null) {
                    nameFile.delete()
                    File(directory, "$NAME_FILE$TMP_SUFFIX").delete()
                } else {
                    writeUtf8(nameFile, displayName)
                }
                val photoFile = File(directory, PHOTO_FILE)
                val jpeg = profile.avatarJpeg
                if (jpeg == null || jpeg.isEmpty() || jpeg.size > ProfilePhoto.MAX_BYTES) {
                    photoFile.delete()
                    File(directory, "$PHOTO_FILE$TMP_SUFFIX").delete()
                } else {
                    writeBytes(photoFile, jpeg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A tela já tem o valor remoto. Sem cópia, a próxima abertura baixa de novo.
            }
        }

        private fun clearLocked() {
            val directory = directory()
            directory.listFiles()?.forEach { it.delete() }
            directory.delete()
        }

        private fun directory(): File = File(context.filesDir, DIRECTORY)

        private fun readUtf8(file: File): String? {
            if (!file.isFile) return null
            return try {
                file.readText(Charsets.UTF_8)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }

        private fun writeUtf8(
            destination: File,
            value: String,
        ) {
            writeBytes(destination, value.toByteArray(Charsets.UTF_8))
        }

        private fun writeBytes(
            destination: File,
            bytes: ByteArray,
        ) {
            val temporary = File(destination.parentFile, destination.name + TMP_SUFFIX)
            try {
                FileOutputStream(temporary).use { output -> output.write(bytes) }
                if (destination.exists() && !destination.delete()) {
                    temporary.copyTo(destination, overwrite = true)
                    temporary.delete()
                    return
                }
                if (!temporary.renameTo(destination)) {
                    temporary.copyTo(destination, overwrite = true)
                    temporary.delete()
                }
            } catch (e: CancellationException) {
                temporary.delete()
                throw e
            } catch (e: Exception) {
                temporary.delete()
                throw e
            }
        }

        private fun isSafeId(userId: String): Boolean =
            userId.isNotBlank() && !userId.contains('/') && !userId.contains('\\')

        private companion object {
            const val DIRECTORY = "profile-display"
            const val OWNER_FILE = "owner"
            const val NAME_FILE = "name"
            const val PHOTO_FILE = "avatar.jpg"
            const val TMP_SUFFIX = ".tmp"
        }
    }
