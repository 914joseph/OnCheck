package com.oncheck.app.data.local

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.oncheck.app.domain.model.ExpenseShareCard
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
class ExpenseImageShareStoreImplTest {
    @Test
    fun `prepare photo copies the jpeg into the share cache`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val store = ExpenseImageShareStoreImpl(context)
            val source = jpegFile(context.cacheDir, "receipt-source.jpg")

            val path = store.preparePhoto(source.path)
            val shared = File(path)

            assertTrue(shared.isFile)
            assertEquals("share-photo.jpg", shared.name)
            assertEquals(File(context.cacheDir, "share").canonicalPath, shared.parentFile?.canonicalPath)
            assertTrue(source.delete() || !source.exists())
        }

    @Test
    fun `prepare card writes a jpeg with the summary`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val store = ExpenseImageShareStoreImpl(context)
            val card =
                ExpenseShareCard(
                    merchantName = "Padaria",
                    amountLabel = "R$ 12,34",
                    dateLabel = "01/01/1970",
                    categoryLabel = "Alimentação",
                )

            val path = store.prepareCard(card)
            val shared = File(path)
            val decoded = BitmapFactory.decodeFile(shared.path)

            assertEquals("share-card.jpg", shared.name)
            assertTrue(shared.length() > 0)
            assertEquals(1080, decoded.width)
            assertEquals(720, decoded.height)
            decoded.recycle()
        }

    @Test
    fun `a second prepare leaves only the new file`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val store = ExpenseImageShareStoreImpl(context)
            val source = jpegFile(context.cacheDir, "receipt-source.jpg")
            store.preparePhoto(source.path)

            val cardPath =
                store.prepareCard(
                    ExpenseShareCard(
                        merchantName = "Padaria",
                        amountLabel = "R$ 12,34",
                        dateLabel = "01/01/1970",
                        categoryLabel = "Alimentação",
                    ),
                )
            val leftovers = File(context.cacheDir, "share").listFiles()?.map { it.name }.orEmpty()

            assertEquals(listOf("share-card.jpg"), leftovers)
            assertTrue(File(cardPath).isFile)
            assertFalse(File(context.cacheDir, "share/share-photo.jpg").exists())
            assertTrue(source.delete() || !source.exists())
        }

    @Test
    fun `clear stale removes files older than a day and keeps the recent ones`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val store = ExpenseImageShareStoreImpl(context)
            val directory = File(context.cacheDir, "share").apply { mkdirs() }
            val stale = File(directory, "share-photo.jpg").apply { writeText("old") }
            val recent = File(directory, "share-card.jpg").apply { writeText("new") }
            val now = 2_000_000_000_000L
            stale.setLastModified(now - 25 * 60 * 60 * 1000L)
            recent.setLastModified(now)

            store.clearStale(now)

            assertFalse(stale.exists())
            assertTrue(recent.exists())
        }

    @Test
    fun `a missing photo fails with the portuguese message`() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val store = ExpenseImageShareStoreImpl(context)

            try {
                store.preparePhoto(File(context.cacheDir, "missing.jpg").path)
                org.junit.Assert.fail("esperava IOException")
            } catch (exception: IOException) {
                assertEquals("Não foi possível compartilhar a foto.", exception.message)
            }
            assertTrue(File(context.cacheDir, "share").listFiles().isNullOrEmpty())
        }

    private fun jpegFile(
        directory: File,
        name: String,
    ): File {
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        val file = File(directory, name)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        return file
    }
}
