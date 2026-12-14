package com.oncheck.app.data.local

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
class AvatarEncoderImplTest {
    @Test
    fun `encode reads a file, crops it and stays within the byte cap`() =
        runTest {
            val bitmap = Bitmap.createBitmap(600, 200, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.MAGENTA)
            val file = File.createTempFile("avatar", ".jpg")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            bitmap.recycle()

            val bytes =
                AvatarEncoderImpl(ApplicationProvider.getApplicationContext()).encode(
                    Uri.fromFile(file).toString(),
                    panX = 0.5f,
                    panY = 0.5f,
                )

            assertTrue(bytes.size <= ProfilePhoto.MAX_BYTES)
            val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertTrue(decoded.width <= ProfilePhoto.MAX_EDGE_PX)
            assertEquals(decoded.width, decoded.height)
            decoded.recycle()
            assertTrue(file.delete() || !file.exists())
        }

    @Test
    fun `a missing file fails without a path in the error`() =
        runTest {
            try {
                AvatarEncoderImpl(ApplicationProvider.getApplicationContext()).encode(
                    "file:///nao-existe-${System.nanoTime()}.jpg",
                    0.5f,
                    0.5f,
                )
                org.junit.Assert.fail("esperava ProfilePhotoException")
            } catch (e: ProfilePhotoException) {
                assertEquals(null, e.message)
            }
        }
}
