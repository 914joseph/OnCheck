package com.oncheck.app.data.remote

import android.graphics.Bitmap
import android.graphics.Color
import com.oncheck.app.domain.model.ProfilePhoto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class GoogleAvatarFetcherImplTest {
    @Test
    fun `a non https address is not downloaded`() =
        runTest {
            val fetcher = GoogleAvatarFetcherImpl()

            assertNull(fetcher.fetchJpeg("http://lh3.googleusercontent.com/a.jpg"))
            assertNull(fetcher.fetchJpeg("https://user:senha@lh3.googleusercontent.com/a.jpg"))
            assertNull(fetcher.fetchJpeg("nao-e-url"))
        }

    @Test
    fun `a wide picture becomes a square jpeg inside the profile cap`() {
        val bitmap = Bitmap.createBitmap(600, 200, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.MAGENTA)
        val bytes =
            ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        bitmap.recycle()

        val jpeg = encodeGooglePicture(bytes)

        assertTrue(jpeg != null && jpeg.size <= ProfilePhoto.MAX_BYTES)
        val decoded = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg!!.size)
        assertTrue(decoded.width <= ProfilePhoto.MAX_EDGE_PX)
        assertEquals(decoded.width, decoded.height)
        decoded.recycle()
    }

    @Test
    fun `empty bytes become no photo`() {
        assertNull(encodeGooglePicture(byteArrayOf()))
    }
}
