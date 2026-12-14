package com.oncheck.app.data.repository

import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteProfile
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import com.oncheck.app.testing.FakeRemoteDataSource
import com.oncheck.app.testing.FakeRemoteStorageDataSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProfileRepositoryImplTest {
    private val userId = "11111111-1111-1111-1111-111111111111"

    @Test
    fun `load without a row or a missing file keeps the placeholders`() =
        runTest {
            val repository = signedInRepository()
            val empty = repository.load()
            assertNull(empty.displayName)
            assertNull(empty.avatarJpeg)

            repository.remote.seed(RemoteProfile(id = userId, displayName = "   ", avatarPath = "$userId/sumiu.jpg"))
            val missingFile = repository.load()
            assertEquals("   ", missingFile.displayName)
            assertNull(missingFile.avatarJpeg)
        }

    @Test
    fun `a visitor cannot load or edit the profile`() =
        runTest {
            val repository = repositoryFor(signedIn = false)
            assertRemote(RemoteError.NOT_AUTHENTICATED) { repository.load() }
            assertRemote(RemoteError.NOT_AUTHENTICATED) { repository.updateDisplayName("Ana") }
            assertEquals(0, repository.remote.callCount)
        }

    @Test
    fun `updating the name inserts or keeps the current photo path`() =
        runTest {
            val repository = signedInRepository()
            assertEquals("Ana", repository.updateDisplayName("  Ana  "))
            assertEquals(RemoteProfile(userId, "Ana", null), repository.remote.profile(userId))
            assertTrue(repository.storage.operations.isEmpty())

            repository.storage.upload(ProfilePhoto.BUCKET, "$userId/antiga.jpg", byteArrayOf(1))
            repository.remote.seed(RemoteProfile(userId, "Ana", "$userId/antiga.jpg"))
            repository.storage.operations.clear()

            assertEquals("Bia", repository.updateDisplayName("Bia"))
            assertEquals("$userId/antiga.jpg", repository.remote.profile(userId)?.avatarPath)
            assertTrue(repository.storage.operations.isEmpty())
        }

    @Test
    fun `an empty name never reaches the server`() =
        runTest {
            val repository = signedInRepository()
            try {
                repository.updateDisplayName("  ")
                fail("esperava nome vazio")
            } catch (e: IllegalArgumentException) {
                assertEquals("Informe um nome.", e.message)
            }
            assertEquals(0, repository.remote.callCount)
        }

    @Test
    fun `a new photo is uploaded before the old one is deleted`() =
        runTest {
            val repository = signedInRepository()
            val oldPath = "$userId/antiga.jpg"
            repository.storage.upload(ProfilePhoto.BUCKET, oldPath, byteArrayOf(1))
            repository.remote.seed(RemoteProfile(userId, "Ana", oldPath))
            repository.storage.operations.clear()

            val jpeg = byteArrayOf(9, 8, 7)
            repository.updateAvatar(jpeg)

            val saved = repository.remote.profile(userId)
            val newPath = saved?.avatarPath
            assertEquals("Ana", saved?.displayName)
            assertTrue(newPath != null && newPath.startsWith("$userId/") && newPath.endsWith(".jpg"))
            assertTrue(newPath != oldPath)
            assertEquals("image/jpeg", repository.storage.lastMimeType)
            assertArrayEquals(jpeg, repository.storage.download(ProfilePhoto.BUCKET, newPath!!))
            assertEquals(listOf("upload:$newPath", "delete:$oldPath"), repository.storage.operations)
            assertTrue(repository.storage.storedPaths.none { it.endsWith(oldPath) })
        }

    @Test
    fun `a failed upload keeps the previous photo`() =
        runTest {
            val repository = signedInRepository()
            val oldPath = "$userId/antiga.jpg"
            repository.storage.upload(ProfilePhoto.BUCKET, oldPath, byteArrayOf(1))
            repository.remote.seed(RemoteProfile(userId, "Ana", oldPath))
            repository.storage.failNextWith(RemoteError.NETWORK)

            assertRemote(RemoteError.NETWORK) { repository.updateAvatar(byteArrayOf(2)) }

            assertEquals(oldPath, repository.remote.profile(userId)?.avatarPath)
            assertArrayEquals(byteArrayOf(1), repository.storage.download(ProfilePhoto.BUCKET, oldPath))
        }

    @Test
    fun `a failed profile write deletes the new file and keeps the old path`() =
        runTest {
            val repository = signedInRepository()
            val oldPath = "$userId/antiga.jpg"
            repository.storage.upload(ProfilePhoto.BUCKET, oldPath, byteArrayOf(1))
            repository.remote.seed(RemoteProfile(userId, "Ana", oldPath))
            repository.storage.operations.clear()
            repository.remote.failProfileWrites = true

            assertRemote(RemoteError.NETWORK) { repository.updateAvatar(byteArrayOf(4, 5)) }

            assertEquals(oldPath, repository.remote.profile(userId)?.avatarPath)
            assertArrayEquals(byteArrayOf(1), repository.storage.download(ProfilePhoto.BUCKET, oldPath))
            assertTrue(repository.storage.operations.any { it.startsWith("upload:") })
            assertTrue(repository.storage.operations.none { it == "delete:$oldPath" })
            assertEquals(1, repository.storage.storedPaths.size)
        }

    @Test
    fun `an oversized jpeg is rejected before upload`() =
        runTest {
            val repository = signedInRepository()
            try {
                repository.updateAvatar(ByteArray(ProfilePhoto.MAX_BYTES + 1))
                fail("esperava ProfilePhotoException")
            } catch (e: ProfilePhotoException) {
                assertEquals(null, e.message)
            }
            assertTrue(repository.storage.storedPaths.isEmpty())
        }

    private fun signedInRepository(): Harness = repositoryFor(signedIn = true)

    private fun repositoryFor(signedIn: Boolean): Harness {
        val auth = FakeRemoteAuthDataSource()
        auth.addAccount("a@example.test", "senha-boa", id = userId)
        val remote = FakeRemoteDataSource()
        val storage = FakeRemoteStorageDataSource()
        val session = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
        if (signedIn) {
            kotlinx.coroutines.runBlocking { auth.signInWithEmail("a@example.test", "senha-boa") }
        }
        return Harness(ProfileRepositoryImpl(remote, storage, session), remote, storage)
    }

    private suspend fun assertRemote(
        expected: RemoteError,
        block: suspend () -> Unit,
    ) {
        try {
            block()
            fail("esperava RemoteException($expected)")
        } catch (e: RemoteException) {
            assertEquals(expected, e.error)
        }
    }

    private class Harness(
        val repository: ProfileRepositoryImpl,
        val remote: FakeRemoteDataSource,
        val storage: FakeRemoteStorageDataSource,
    ) {
        suspend fun load() = repository.load()

        suspend fun updateDisplayName(raw: String) = repository.updateDisplayName(raw)

        suspend fun updateAvatar(jpeg: ByteArray) = repository.updateAvatar(jpeg)
    }
}
