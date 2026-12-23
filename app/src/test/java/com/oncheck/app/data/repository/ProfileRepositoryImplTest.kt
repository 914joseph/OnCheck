package com.oncheck.app.data.repository

import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.domain.model.GoogleAccountProfile
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteProfile
import com.oncheck.app.domain.repository.GoogleAvatarFetcher
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeProfileDisplayCache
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
    fun `a linked google account fills an empty name and photo`() =
        runTest {
            val jpeg = byteArrayOf(9, 8, 7)
            val repository =
                googleRepository(
                    GoogleAccountProfile("Ana Silva", "https://lh3.googleusercontent.com/a.jpg"),
                    jpeg,
                )

            val loaded = repository.load()

            assertEquals("Ana Silva", loaded.displayName)
            assertArrayEquals(jpeg, loaded.avatarJpeg)
            val saved = repository.remote.profile(userId)
            assertEquals("Ana Silva", saved?.displayName)
            val path = saved?.avatarPath
            assertTrue(path != null && path.startsWith("$userId/") && path.endsWith(".jpg"))
            assertEquals("image/jpeg", repository.storage.lastMimeType)
            assertEquals(1, repository.avatars.calls)

            val again = repository.load()
            assertEquals("Ana Silva", again.displayName)
            assertArrayEquals(jpeg, again.avatarJpeg)
            assertEquals(1, repository.avatars.calls)
        }

    @Test
    fun `google fills only the field that is still empty`() =
        runTest {
            val jpeg = byteArrayOf(4, 5)
            val repository =
                googleRepository(
                    GoogleAccountProfile("Do Google", "https://lh3.googleusercontent.com/a.jpg"),
                    jpeg,
                )
            val keptPath = "$userId/escolhida.jpg"
            repository.storage.upload(ProfilePhoto.BUCKET, keptPath, byteArrayOf(1))
            repository.remote.seed(RemoteProfile(userId, "Editado", keptPath))
            repository.storage.operations.clear()

            val loaded = repository.load()

            assertEquals("Editado", loaded.displayName)
            assertArrayEquals(byteArrayOf(1), loaded.avatarJpeg)
            assertEquals(keptPath, repository.remote.profile(userId)?.avatarPath)
            assertEquals(0, repository.avatars.calls)
            assertTrue(repository.storage.operations.isEmpty())
        }

    @Test
    fun `a saved name stays and an empty photo comes from google`() =
        runTest {
            val jpeg = byteArrayOf(3, 3, 3)
            val repository =
                googleRepository(
                    GoogleAccountProfile("Do Google", "https://lh3.googleusercontent.com/a.jpg"),
                    jpeg,
                )
            repository.remote.seed(RemoteProfile(userId, "Editado", null))

            val loaded = repository.load()

            assertEquals("Editado", loaded.displayName)
            assertArrayEquals(jpeg, loaded.avatarJpeg)
            assertEquals("Editado", repository.remote.profile(userId)?.displayName)
        }

    @Test
    fun `a saved photo stays and an empty name comes from google`() =
        runTest {
            val repository =
                googleRepository(
                    GoogleAccountProfile("Do Google", "https://lh3.googleusercontent.com/a.jpg"),
                    byteArrayOf(6),
                )
            val keptPath = "$userId/escolhida.jpg"
            repository.storage.upload(ProfilePhoto.BUCKET, keptPath, byteArrayOf(2))
            repository.remote.seed(RemoteProfile(userId, "   ", keptPath))

            val loaded = repository.load()

            assertEquals("Do Google", loaded.displayName)
            assertArrayEquals(byteArrayOf(2), loaded.avatarJpeg)
            assertEquals(keptPath, repository.remote.profile(userId)?.avatarPath)
            assertEquals(0, repository.avatars.calls)
        }

    @Test
    fun `google without a name or a picture leaves the placeholders`() =
        runTest {
            val noName =
                googleRepository(
                    GoogleAccountProfile(null, "https://lh3.googleusercontent.com/a.jpg"),
                    byteArrayOf(1),
                )
            val photoOnly = noName.load()
            assertNull(photoOnly.displayName)
            assertArrayEquals(byteArrayOf(1), photoOnly.avatarJpeg)

            val noPhoto =
                googleRepository(
                    GoogleAccountProfile("Ana", null),
                    byteArrayOf(1),
                )
            val nameOnly = noPhoto.load()
            assertEquals("Ana", nameOnly.displayName)
            assertNull(nameOnly.avatarJpeg)
            assertEquals(0, noPhoto.avatars.calls)
            assertTrue(noPhoto.storage.storedPaths.isEmpty())
        }

    @Test
    fun `an email account ignores a google profile that is not linked`() =
        runTest {
            val email = signedInRepository()
            email.auth.setGoogleAccountProfile(
                userId,
                GoogleAccountProfile("Nao deve entrar", "https://lh3.googleusercontent.com/a.jpg"),
            )
            email.avatars.jpeg = byteArrayOf(1)

            val untouched = email.load()

            assertNull(untouched.displayName)
            assertNull(untouched.avatarJpeg)
            assertEquals(0, email.avatars.calls)
            assertNull(email.remote.profile(userId))
        }

    @Test
    fun `a picture that cannot be copied still saves the name`() =
        runTest {
            val insecure =
                googleRepository(
                    GoogleAccountProfile("Ana", "http://inseguro.example/a.jpg"),
                    byteArrayOf(1),
                )
            val rejectedUrl = insecure.load()
            assertEquals("Ana", rejectedUrl.displayName)
            assertNull(rejectedUrl.avatarJpeg)
            assertEquals(0, insecure.avatars.calls)

            val empty = googleRepository(GoogleAccountProfile("Ana", "https://lh3.googleusercontent.com/a.jpg"))
            empty.avatars.jpeg = null
            val noBytes = empty.load()
            assertEquals("Ana", noBytes.displayName)
            assertNull(noBytes.avatarJpeg)
            assertTrue(empty.storage.storedPaths.isEmpty())

            val failing = googleRepository(GoogleAccountProfile("Ana", "https://lh3.googleusercontent.com/a.jpg"))
            failing.remote.failProfileWrites = true
            val failed = failing.load()
            assertNull(failed.displayName)
            assertNull(failed.avatarJpeg)
            assertTrue(failing.storage.storedPaths.isEmpty())
        }

    @Test
    fun `linking google fills the profile that was still empty`() =
        runTest {
            val repository = signedInRepository()
            repository.auth.setGoogleAccountProfile(
                userId,
                GoogleAccountProfile("Ana", "https://lh3.googleusercontent.com/a.jpg"),
            )
            repository.avatars.jpeg = byteArrayOf(8)

            val before = repository.load()
            assertNull(before.displayName)
            assertEquals(0, repository.avatars.calls)

            kotlinx.coroutines.runBlocking { repository.auth.linkGoogle("token-novo", "nonce-raw") }
            val after = repository.load()

            assertEquals("Ana", after.displayName)
            assertArrayEquals(byteArrayOf(8), after.avatarJpeg)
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

    @Test
    fun `load writes the display cache and a later failure keeps it`() =
        runTest {
            val repository = signedInRepository()
            repository.remote.seed(RemoteProfile(userId, "Ana", "$userId/foto.jpg"))
            repository.storage.upload(ProfilePhoto.BUCKET, "$userId/foto.jpg", byteArrayOf(4, 5))

            val loaded = repository.load()
            assertEquals("Ana", loaded.displayName)
            assertArrayEquals(byteArrayOf(4, 5), loaded.avatarJpeg)
            val cached = repository.cachedDisplay()
            assertEquals("Ana", cached?.displayName)
            assertArrayEquals(byteArrayOf(4, 5), cached?.avatarJpeg)

            repository.remote.failNextWith(RemoteError.NETWORK)
            assertRemote(RemoteError.NETWORK) { repository.load() }
            val kept = repository.cachedDisplay()
            assertEquals("Ana", kept?.displayName)
            assertArrayEquals(byteArrayOf(4, 5), kept?.avatarJpeg)
        }

    @Test
    fun `editing the name or the photo updates the display cache`() =
        runTest {
            val repository = signedInRepository()
            repository.remote.seed(RemoteProfile(userId, "Ana", null))
            repository.load()

            repository.updateDisplayName("Bia")
            assertEquals("Bia", repository.cachedDisplay()?.displayName)

            repository.updateAvatar(byteArrayOf(7, 7))
            assertEquals("Bia", repository.cachedDisplay()?.displayName)
            assertArrayEquals(byteArrayOf(7, 7), repository.cachedDisplay()?.avatarJpeg)
        }

    @Test
    fun `clearCachedDisplay removes the local copy`() =
        runTest {
            val repository = signedInRepository()
            repository.remote.seed(RemoteProfile(userId, "Ana", null))
            repository.load()
            repository.clearCachedDisplay()

            assertNull(repository.cachedDisplay())
        }

    private fun signedInRepository(): Harness = repositoryFor(signedIn = true)

    private fun googleRepository(
        profile: GoogleAccountProfile,
        jpeg: ByteArray = byteArrayOf(1, 2, 3),
    ): Harness {
        val avatars = FakeGoogleAvatarFetcher(jpeg)
        return repositoryFor(signedIn = true, google = profile, avatars = avatars)
    }

    private fun repositoryFor(
        signedIn: Boolean,
        google: GoogleAccountProfile? = null,
        avatars: FakeGoogleAvatarFetcher = FakeGoogleAvatarFetcher(),
    ): Harness {
        val auth = FakeRemoteAuthDataSource()
        if (google == null) {
            auth.addAccount("a@example.test", "senha-boa", id = userId)
            if (signedIn) {
                kotlinx.coroutines.runBlocking { auth.signInWithEmail("a@example.test", "senha-boa") }
            }
        } else {
            auth.addGoogleAccount(
                idToken = "google-token",
                email = "a@example.test",
                id = userId,
                password = "senha-boa",
                profile = google,
            )
            if (signedIn) {
                kotlinx.coroutines.runBlocking { auth.signInWithGoogle("google-token", "nonce-raw") }
            }
        }
        val remote = FakeRemoteDataSource()
        val storage = FakeRemoteStorageDataSource()
        val session = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
        val cache = FakeProfileDisplayCache()
        return Harness(
            ProfileRepositoryImpl(remote, storage, session, auth, avatars, cache),
            remote,
            storage,
            auth,
            avatars,
            cache,
        )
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
        val auth: FakeRemoteAuthDataSource,
        val avatars: FakeGoogleAvatarFetcher,
        val cache: FakeProfileDisplayCache,
    ) {
        suspend fun load() = repository.load()

        suspend fun cachedDisplay() = repository.cachedDisplay()

        suspend fun clearCachedDisplay() = repository.clearCachedDisplay()

        suspend fun updateDisplayName(raw: String) = repository.updateDisplayName(raw)

        suspend fun updateAvatar(jpeg: ByteArray) = repository.updateAvatar(jpeg)
    }

    private class FakeGoogleAvatarFetcher(
        var jpeg: ByteArray? = byteArrayOf(1, 2, 3),
    ) : GoogleAvatarFetcher {
        var calls: Int = 0
            private set

        override suspend fun fetchJpeg(url: String): ByteArray? {
            calls++
            return jpeg?.copyOf()
        }
    }
}
