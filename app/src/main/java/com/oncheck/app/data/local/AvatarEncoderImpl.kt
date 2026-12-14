package com.oncheck.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import com.oncheck.app.domain.repository.AvatarEncoder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject

/** Copia a foto escolhida para o cache, amostra, aplica o EXIF e devolve o JPEG do avatar. */
class AvatarEncoderImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AvatarEncoder {
        override suspend fun encode(
            uri: String,
            panX: Float,
            panY: Float,
        ): ByteArray =
            withContext(Dispatchers.IO) {
                if (uri.isBlank()) throw ProfilePhotoException()
                val source = copyToCache(uri)
                try {
                    val bitmap = decode(source)
                    try {
                        AvatarImage.jpegBytes(bitmap, panX, panY)
                    } finally {
                        bitmap.recycle()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ProfilePhotoException) {
                    throw e
                } catch (e: Exception) {
                    throw ProfilePhotoException()
                } finally {
                    source.delete()
                }
            }

        private fun copyToCache(uri: String): File {
            val destination = File(context.cacheDir, "avatar-src-${UUID.randomUUID()}.img")
            try {
                val input =
                    context.contentResolver.openInputStream(Uri.parse(uri))
                        ?: throw ProfilePhotoException()
                input.use { stream ->
                    FileOutputStream(destination).use { output -> stream.copyTo(output) }
                }
                return destination
            } catch (e: CancellationException) {
                destination.delete()
                throw e
            } catch (e: ProfilePhotoException) {
                destination.delete()
                throw e
            } catch (e: Exception) {
                destination.delete()
                throw ProfilePhotoException()
            }
        }

        private fun decode(file: File): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw ProfilePhotoException()

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > ProfilePhoto.DECODE_MAX_PX ||
                bounds.outHeight / sampleSize > ProfilePhoto.DECODE_MAX_PX
            ) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap =
                BitmapFactory.decodeFile(file.path, options)
                    ?: throw ProfilePhotoException()
            return applyExif(bitmap, file.path)
        }

        private fun applyExif(
            bitmap: Bitmap,
            path: String,
        ): Bitmap {
            val orientation =
                runCatching {
                    ExifInterface(path).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                    matrix.setRotate(180f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.setRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.setRotate(-90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
                else -> return bitmap
            }
            return Bitmap
                .createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                .also { oriented -> if (oriented !== bitmap) bitmap.recycle() }
        }
    }
