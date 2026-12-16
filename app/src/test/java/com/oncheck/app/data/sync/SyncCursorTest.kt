package com.oncheck.app.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncCursorTest {
    @Test
    fun `the cursor stays on the newest server stamp and ignores ties`() {
        assertNull(laterCursor(null, listOf(null, "not-a-date")))

        val first = laterCursor(null, listOf("2026-01-01T00:00:00Z", "2026-06-01T00:00:00Z"))
        assertEquals("2026-06-01T00:00:00Z", first)

        val tied = laterCursor(first, listOf("2026-06-01T00:00:00Z"))
        assertEquals("2026-06-01T00:00:00Z", tied)

        val newer = laterCursor(first, listOf("2026-05-01T00:00:00Z", "2026-12-01T00:00:00Z"))
        assertEquals("2026-12-01T00:00:00Z", newer)
    }
}
