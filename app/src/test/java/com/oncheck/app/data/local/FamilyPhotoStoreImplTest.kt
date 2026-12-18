package com.oncheck.app.data.local

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class FamilyPhotoStoreImplTest {
    @Test
    fun `save writes a jpeg and delete removes it`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val store = FamilyPhotoStoreImpl(context)
            val bitmap = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLUE)
            val source = File.createTempFile("family", ".jpg")
            FileOutputStream(source).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()

            val path = store.save(Uri.fromFile(source).toString(), "fam-1")
            val saved = File(path)

            assertTrue(saved.exists())
            assertTrue(saved.length() > 0)
            store.delete("fam-1")
            assertFalse(saved.exists())
            assertTrue(source.delete() || !source.exists())
        }

    @Test
    fun `a blank uri fails with the portuguese message`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val store = FamilyPhotoStoreImpl(context)

            try {
                store.save(" ", "fam-2")
                org.junit.Assert.fail("esperava IOException")
            } catch (exception: IOException) {
                assertEquals("Não foi possível usar esta foto. Escolha outra.", exception.message)
            }
        }
}
