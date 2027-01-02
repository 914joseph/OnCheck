package com.oncheck.app.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ReceiptPhotoStoreTest {
    private lateinit var context: Context
    private lateinit var store: ReceiptPhotoStore
    private lateinit var receipts: File
    private lateinit var eventReceipts: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = ReceiptPhotoStore(context)
        receipts = File(context.filesDir, "receipts").apply { mkdirs() }
        eventReceipts = File(context.filesDir, "event-receipts").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        receipts.deleteRecursively()
        eventReceipts.deleteRecursively()
    }

    @Test
    fun `read returns the bytes of a receipt kept by the app`() =
        runBlocking {
            val file = File(receipts, "nota-1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

            assertArrayEquals(byteArrayOf(1, 2, 3), store.read(file.path))
        }

    @Test
    fun `read gives null for a missing photo or for a path outside the app`() =
        runBlocking {
            val outside = File(context.cacheDir, "alheio.jpg").apply { writeBytes(byteArrayOf(9)) }

            assertNull(store.read(File(receipts, "sumida.jpg").path))
            assertNull(store.read(outside.path))
        }

    @Test
    fun `the copy of another member's photo is kept apart from the receipts of this device`() =
        runBlocking {
            assertNull(store.eventReceiptPath("nota-2"))

            store.writeEventReceipt("nota-2", byteArrayOf(4, 5, 6))

            val path = store.eventReceiptPath("nota-2")
            assertEquals(File(eventReceipts, "nota-2.jpg").path, path)
            assertArrayEquals(byteArrayOf(4, 5, 6), File(path!!).readBytes())
            assertFalse(File(receipts, "nota-2.jpg").exists())

            store.deleteEventReceipt("nota-2")

            assertNull(store.eventReceiptPath("nota-2"))
        }

    @Test
    fun `an expense id with a path separator is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { store.writeEventReceipt("../fora", byteArrayOf(1)) }
        }
        assertNull(store.eventReceiptPath("../fora"))
        assertTrue(eventReceipts.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `signing out erases the receipts of this device and the copies of the family`() =
        runBlocking {
            File(receipts, "nota-1.jpg").writeBytes(byteArrayOf(1))
            store.writeEventReceipt("nota-2", byteArrayOf(2))

            store.deleteAll()

            assertTrue(receipts.listFiles().orEmpty().isEmpty())
            assertTrue(eventReceipts.listFiles().orEmpty().isEmpty())
        }
}
