package com.oncheck.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject

/** Guarda a foto do aporte no armazenamento privado do app, fora das fotos de recibo. */
class ContributionPhotoStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        suspend fun save(
            sourcePath: String,
            contributionId: String,
        ): String =
            withContext(Dispatchers.IO) {
                val bitmap = decodeSampledBitmap(sourcePath)
                val orientedBitmap = applyExifOrientation(bitmap, sourcePath)
                val directory = File(context.filesDir, CONTRIBUTIONS_DIRECTORY)
                if (!directory.exists() && !directory.mkdirs()) {
                    orientedBitmap.recycle()
                    throw IOException("Não foi possível criar a pasta das fotos dos aportes.")
                }

                val destination = File(directory, "$contributionId.jpg")
                try {
                    FileOutputStream(destination).use { output ->
                        if (!orientedBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                            throw IOException("Não foi possível guardar a foto do aporte.")
                        }
                    }
                } catch (exception: Exception) {
                    destination.delete()
                    throw exception
                } finally {
                    orientedBitmap.recycle()
                }
                destination.path
            }

        private fun decodeSampledBitmap(sourcePath: String): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourcePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IOException("O arquivo não contém uma imagem válida.")
            }

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_IMAGE_DIMENSION ||
                bounds.outHeight / sampleSize > MAX_IMAGE_DIMENSION
            ) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            return BitmapFactory.decodeFile(sourcePath, options)
                ?: throw IOException("O formato da imagem não é compatível.")
        }

        private fun applyExifOrientation(
            bitmap: Bitmap,
            sourcePath: String,
        ): Bitmap {
            val orientation =
                runCatching {
                    ExifInterface(sourcePath).getAttributeInt(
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

        private companion object {
            const val CONTRIBUTIONS_DIRECTORY = "contributions"
            const val MAX_IMAGE_DIMENSION = 1600
            const val JPEG_QUALITY = 85
        }
    }
