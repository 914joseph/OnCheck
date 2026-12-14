package com.oncheck.app.data.local

import android.graphics.Bitmap
import com.oncheck.app.domain.model.AvatarCrop
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import java.io.ByteArrayOutputStream

/** Recorta, limita o lado e comprime. Não recicla [source]: quem chamou é dono dele. */
internal object AvatarImage {
    fun jpegBytes(
        source: Bitmap,
        panX: Float,
        panY: Float,
        maxBytes: Int = ProfilePhoto.MAX_BYTES,
    ): ByteArray {
        val rect = AvatarCrop.square(source.width, source.height, panX, panY)
        val cropped =
            if (rect.x == 0 && rect.y == 0 && rect.side == source.width && rect.side == source.height) {
                source
            } else {
                Bitmap.createBitmap(source, rect.x, rect.y, rect.side, rect.side)
            }
        val limited =
            if (cropped.width <= ProfilePhoto.MAX_EDGE_PX) {
                cropped
            } else {
                Bitmap.createScaledBitmap(cropped, ProfilePhoto.MAX_EDGE_PX, ProfilePhoto.MAX_EDGE_PX, true)
            }
        try {
            var quality = INITIAL_QUALITY
            var bytes = compress(limited, quality)
            while (bytes.size > maxBytes && quality > MIN_QUALITY) {
                quality -= QUALITY_STEP
                bytes = compress(limited, quality)
            }
            if (bytes.size > maxBytes) throw ProfilePhotoException()
            return bytes
        } finally {
            if (limited !== cropped && limited !== source) limited.recycle()
            if (cropped !== source) cropped.recycle()
        }
    }

    private fun compress(
        bitmap: Bitmap,
        quality: Int,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) throw ProfilePhotoException()
        return output.toByteArray()
    }

    private const val INITIAL_QUALITY = 85
    private const val MIN_QUALITY = 40
    private const val QUALITY_STEP = 15
}
