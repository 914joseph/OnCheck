package com.oncheck.app.data.local

import androidx.test.core.app.ApplicationProvider
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.UserProfile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProfileDisplayCacheImplTest {
    private val cache =
        ProfileDisplayCacheImpl(ApplicationProvider.getApplicationContext())

    @Test
    fun `write then read returns the same account`() =
        runTest {
            cache.write("u1", UserProfile("Ana", byteArrayOf(1, 2, 3)))

            val stored = cache.read("u1")
            assertEquals("Ana", stored?.displayName)
            assertArrayEquals(byteArrayOf(1, 2, 3), stored?.avatarJpeg)
        }

    @Test
    fun `peek returns the stored copy before the session is known`() =
        runTest {
            cache.write("u1", UserProfile("Ana", byteArrayOf(1, 2, 3)))

            val stored = cache.peek()
            assertEquals("Ana", stored?.displayName)
            assertArrayEquals(byteArrayOf(1, 2, 3), stored?.avatarJpeg)
        }

    @Test
    fun `read of another account returns nothing`() =
        runTest {
            cache.write("u1", UserProfile("Ana", byteArrayOf(9)))

            assertNull(cache.read("u2"))
        }

    @Test
    fun `clear removes the copy`() =
        runTest {
            cache.write("u1", UserProfile("Ana", byteArrayOf(4)))
            cache.clear()

            assertNull(cache.read("u1"))
        }

    @Test
    fun `a missing name stays missing and a blank photo is treated as absent`() =
        runTest {
            cache.write("u1", UserProfile(displayName = null, avatarJpeg = null))

            val stored = cache.read("u1")
            assertNull(stored?.displayName)
            assertNull(stored?.avatarJpeg)
        }

    @Test
    fun `an oversized jpeg is ignored on read`() =
        runTest {
            cache.write("u1", UserProfile("Ana", ByteArray(ProfilePhoto.MAX_BYTES + 1) { 1 }))

            val stored = cache.read("u1")
            assertEquals("Ana", stored?.displayName)
            assertNull(stored?.avatarJpeg)
        }
}
