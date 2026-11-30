package com.oncheck.app.ui.screens.scanner

import com.oncheck.app.R
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException

class ScannerImageReadErrorTest {
    @Test
    fun `missing image selects a clear resource without exposing system details`() {
        assertEquals(
            R.string.scanner_image_file_not_found,
            scannerImageReadErrorResource(FileNotFoundException("raw system detail")),
        )
    }

    @Test
    fun `invalid image selects a clear resource without exposing decoder details`() {
        assertEquals(
            R.string.scanner_image_invalid,
            scannerImageReadErrorResource(IOException("raw decoder detail")),
        )
    }

    @Test
    fun `unexpected errors select a Portuguese fallback`() {
        assertEquals(
            R.string.scanner_image_read_failed,
            scannerImageReadErrorResource(IllegalStateException("raw decoder detail")),
        )
    }
}
