package com.oncheck.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.oncheck.app.domain.repository.PaymentReceiptStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

/** Guarda o comprovante em filesDir/payments/<id>.jpg, reduzido, fora do Room. */
class PaymentReceiptStoreImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : PaymentReceiptStore {
        override suspend fun save(
            sourceUri: String,
            paymentId: String,
        ): String =
            withContext(Dispatchers.IO) {
                requireSafeId(paymentId)
                if (sourceUri.isBlank()) throw IOException(PHOTO_ERROR)
                val source = copyToCache(sourceUri)
                try {
                    val decoded = decode(source)
                    val oriented =
                        try {
                            applyExif(decoded, source.path)
                        } catch (exception: CancellationException) {
                            decoded.recycle()
                            throw exception
                        } catch (exception: Exception) {
                            decoded.recycle()
                            throw exception
                        }
                    try {
                        write(oriented, paymentId)
                    } finally {
                        oriented.recycle()
                    }
                } finally {
                    source.delete()
                }
            }

        override suspend fun delete(paymentId: String) {
            withContext(Dispatchers.IO) {
                if (!isSafeId(paymentId)) return@withContext
                val directory = File(context.filesDir, DIRECTORY)
                File(directory, "$paymentId.jpg").delete()
                File(directory, "$paymentId.jpg.tmp").delete()
            }
        }

        override suspend fun deleteAll() {
            withContext(Dispatchers.IO) {
                File(context.filesDir, DIRECTORY).listFiles()?.forEach { it.delete() }
            }
        }

        override fun localPath(paymentId: String): String {
            requireSafeId(paymentId)
            return File(File(context.filesDir, DIRECTORY), "$paymentId.jpg").path
        }

        override suspend fun exists(paymentId: String): Boolean =
            withContext(Dispatchers.IO) {
                isSafeId(paymentId) && File(localPath(paymentId)).isFile
            }

        override suspend fun read(paymentId: String): ByteArray? =
            withContext(Dispatchers.IO) {
                if (!isSafeId(paymentId)) return@withContext null
                val file = File(localPath(paymentId))
                if (!file.isFile) null else file.readBytes()
            }

        override suspend fun write(
            paymentId: String,
            bytes: ByteArray,
        ) {
            withContext(Dispatchers.IO) {
                requireSafeId(paymentId)
                if (bytes.isEmpty()) throw IOException(PHOTO_ERROR)
                val directory = File(context.filesDir, DIRECTORY)
                if (!directory.exists() && !directory.mkdirs()) throw IOException(WRITE_ERROR)
                val destination = File(directory, "$paymentId.jpg")
                val temporary = File(directory, "$paymentId.jpg.tmp")
                try {
                    temporary.writeBytes(bytes)
                    if (destination.exists() && !destination.delete()) throw IOException(WRITE_ERROR)
                    if (!temporary.renameTo(destination)) {
                        temporary.copyTo(destination, overwrite = true)
                        temporary.delete()
                    }
                } catch (exception: CancellationException) {
                    temporary.delete()
                    throw exception
                } catch (exception: IOException) {
                    temporary.delete()
                    throw exception
                } catch (exception: Exception) {
                    temporary.delete()
                    throw IOException(WRITE_ERROR, exception)
                }
            }
        }

        private fun copyToCache(uri: String): File {
            val destination = File(context.cacheDir, "payment-src-${UUID.randomUUID()}.img")
            try {
                val input =
                    context.contentResolver.openInputStream(Uri.parse(uri))
                        ?: throw IOException(PHOTO_ERROR)
                input.use { stream ->
                    FileOutputStream(destination).use { output -> stream.copyTo(output) }
                }
                return destination
            } catch (exception: CancellationException) {
                destination.delete()
                throw exception
            } catch (exception: Exception) {
                destination.delete()
                throw IOException(PHOTO_ERROR, exception)
            }
        }

        private fun decode(file: File): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException(PHOTO_ERROR)
            var sampleSize = 1
            while (
                bounds.outWidth / sampleSize > MAX_IMAGE_DIMENSION ||
                bounds.outHeight / sampleSize > MAX_IMAGE_DIMENSION
            ) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            return BitmapFactory.decodeFile(file.path, options) ?: throw IOException(PHOTO_ERROR)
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

        private fun write(
            bitmap: Bitmap,
            paymentId: String,
        ): String {
            val directory = File(context.filesDir, DIRECTORY)
            if (!directory.exists() && !directory.mkdirs()) throw IOException(WRITE_ERROR)
            val destination = File(directory, "$paymentId.jpg")
            val temporary = File(directory, "$paymentId.jpg.tmp")
            try {
                FileOutputStream(temporary).use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                        throw IOException(WRITE_ERROR)
                    }
                }
                if (destination.exists() && !destination.delete()) throw IOException(WRITE_ERROR)
                if (!temporary.renameTo(destination)) {
                    temporary.copyTo(destination, overwrite = true)
                    temporary.delete()
                }
            } catch (exception: CancellationException) {
                temporary.delete()
                throw exception
            } catch (exception: IOException) {
                temporary.delete()
                throw exception
            } catch (exception: Exception) {
                temporary.delete()
                throw IOException(WRITE_ERROR, exception)
            }
            return destination.path
        }

        private fun requireSafeId(paymentId: String) {
            require(isSafeId(paymentId)) { "Informe o pagamento." }
        }

        private fun isSafeId(paymentId: String): Boolean =
            paymentId.isNotBlank() && !paymentId.contains('/') && !paymentId.contains('\\')

        private companion object {
            const val DIRECTORY = "payments"
            const val MAX_IMAGE_DIMENSION = 1024
            const val JPEG_QUALITY = 85
            const val PHOTO_ERROR = "Não foi possível usar este comprovante. Escolha outra foto."
            const val WRITE_ERROR = "Não foi possível guardar o comprovante."
        }
    }
