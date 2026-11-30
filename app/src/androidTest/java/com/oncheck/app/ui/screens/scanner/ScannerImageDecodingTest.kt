package com.oncheck.app.ui.screens.scanner

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ScannerImageDecodingTest {
    @Test
    fun bitmapFactoryDecodesImageAfterReadingBounds() {
        withLargeImageFile { file ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext

            val bitmap = decodeSampledBitmapWithBitmapFactory(context, Uri.fromFile(file))

            assertEquals(2048, bitmap.width)
            assertEquals(512, bitmap.height)
            bitmap.recycle()
        }
    }

    @Test
    fun decoderLimitsImageDimensions() {
        withLargeImageFile { file ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext

            val bitmap = decodeSampledBitmap(context, Uri.fromFile(file))

            assertTrue(bitmap.width <= 2048)
            assertTrue(bitmap.height <= 2048)
            bitmap.recycle()
        }
    }

    private fun withLargeImageFile(block: (File) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("scanner-test-", ".png", context.cacheDir)
        val source = Bitmap.createBitmap(4096, 1024, Bitmap.Config.ARGB_8888)
        try {
            source.eraseColor(Color.RED)
            file.outputStream().use { output ->
                assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
            block(file)
        } finally {
            source.recycle()
            file.delete()
        }
    }
}
