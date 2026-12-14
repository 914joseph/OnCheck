package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarCropTest {
    @Test
    fun `pan picks the square along the longer side and a square ignores it`() {
        assertEquals(AvatarCropRect(0, 0, 20), AvatarCrop.square(40, 20, panX = 0f, panY = 1f))
        assertEquals(AvatarCropRect(20, 0, 20), AvatarCrop.square(40, 20, panX = 1f, panY = 0f))
        assertEquals(AvatarCropRect(10, 0, 20), AvatarCrop.square(40, 20, panX = 0.5f, panY = 0.5f))
        assertEquals(AvatarCropRect(0, 0, 20), AvatarCrop.square(20, 40, panX = 1f, panY = 0f))
        assertEquals(AvatarCropRect(0, 20, 20), AvatarCrop.square(20, 40, panX = 0f, panY = 1f))
        assertEquals(AvatarCropRect(0, 0, 20), AvatarCrop.square(20, 20, panX = 0f, panY = 1f))
    }

    @Test
    fun `pan outside the range stays inside the image`() {
        val rect = AvatarCrop.square(30, 10, panX = -2f, panY = 4f)
        assertEquals(0, rect.x)
        assertEquals(0, rect.y)
        assertEquals(10, rect.side)
    }
}

class AvatarPathTest {
    @Test
    fun `a path belongs only to the user folder`() {
        assertEquals("u1/foto.jpg", AvatarPath.create("u1", "foto.jpg"))
        assertTrue(AvatarPath.belongsTo("u1", "u1/foto.jpg"))
        assertFalse(AvatarPath.belongsTo("u1", "u1/../segredo.jpg"))
        assertFalse(AvatarPath.belongsTo("u1", "u2/foto.jpg"))
        assertFalse(AvatarPath.belongsTo("u1", "u1/"))
        assertFalse(AvatarPath.belongsTo("u1/extra", "u1/extra/foto.jpg"))
    }
}
