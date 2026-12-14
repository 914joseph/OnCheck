package com.oncheck.app.data.local

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AvatarImageTest {
    @Test
    fun `the crop keeps the chosen side and the jpeg stays square and bounded`() {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        for (x in 0 until 40) {
            for (y in 0 until 20) {
                bitmap.setPixel(x, y, if (x < 20) Color.RED else Color.BLUE)
            }
        }

        val left = AvatarImage.jpegBytes(bitmap, panX = 0f, panY = 0.5f)
        val right = AvatarImage.jpegBytes(bitmap, panX = 1f, panY = 0.5f)

        assertTrue(left.size <= ProfilePhoto.MAX_BYTES)
        assertEquals(0xFF.toByte(), left[0])
        assertEquals(0xD8.toByte(), left[1])
        assertTrue(isMostly(left, Color.RED))
        assertTrue(isMostly(right, Color.BLUE))
        bitmap.recycle()
    }

    @Test
    fun `a wide photo is scaled down to the max edge`() {
        val bitmap = Bitmap.createBitmap(2000, 800, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.GREEN)
        val bytes = AvatarImage.jpegBytes(bitmap, panX = 0.5f, panY = 0.5f)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(ProfilePhoto.MAX_EDGE_PX, decoded.width)
        assertEquals(decoded.width, decoded.height)
        bitmap.recycle()
        decoded.recycle()
    }

    @Test
    fun `bytes above the cap fail instead of being returned`() {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (x in 0 until 64) {
            for (y in 0 until 64) {
                bitmap.setPixel(x, y, Color.rgb(x * 3, y * 3, (x + y) * 2))
            }
        }
        try {
            AvatarImage.jpegBytes(bitmap, panX = 0.5f, panY = 0.5f, maxBytes = 1)
            org.junit.Assert.fail("esperava ProfilePhotoException")
        } catch (e: ProfilePhotoException) {
            assertTrue(e.message == null)
        } finally {
            bitmap.recycle()
        }
    }

    private fun isMostly(
        jpeg: ByteArray,
        color: Int,
    ): Boolean {
        val decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        val pixel = decoded.getPixel(decoded.width / 2, decoded.height / 2)
        decoded.recycle()
        val red = Color.red(pixel)
        val blue = Color.blue(pixel)
        return if (color == Color.RED) red > 200 && blue < 40 else blue > 200 && red < 40
    }
}
