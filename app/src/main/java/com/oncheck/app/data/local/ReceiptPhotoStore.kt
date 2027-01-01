package com.oncheck.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject

/** Guarda a foto do recibo no armazenamento privado do app, fora do Room. */
class ReceiptPhotoStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        /** Copia a foto para filesDir/receipts/<expenseId>.jpg, limitada e comprimida. Devolve o caminho. */
        suspend fun save(
            sourcePath: String,
            expenseId: String,
        ): String =
            withContext(Dispatchers.IO) {
                val bitmap = decodeSampledBitmap(sourcePath)
                val orientedBitmap = applyExifOrientation(bitmap, sourcePath)
                val receiptsDirectory = File(context.filesDir, RECEIPTS_DIRECTORY)
                if (!receiptsDirectory.exists() && !receiptsDirectory.mkdirs()) {
                    orientedBitmap.recycle()
                    throw IOException("Não foi possível criar a pasta das fotos dos recibos.")
                }

                val destination = File(receiptsDirectory, "$expenseId.jpg")
                try {
                    FileOutputStream(destination).use { output ->
                        if (!orientedBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                            throw IOException("Não foi possível guardar a foto do recibo.")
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

        fun delete(expenseId: String) {
            File(File(context.filesDir, RECEIPTS_DIRECTORY), "$expenseId.jpg").delete()
        }

        /** Bytes de uma foto guardada por [save]. Null se ela não existe mais ou está fora do app. */
        suspend fun read(path: String): ByteArray? =
            withContext(Dispatchers.IO) {
                val file = File(path)
                val insideApp = file.canonicalPath.startsWith(context.filesDir.canonicalPath)
                if (!insideApp || !file.isFile) return@withContext null
                file.readBytes()
            }

        /** A cópia baixada da foto de outro membro, se já está neste aparelho. */
        fun eventReceiptPath(expenseId: String): String? {
            if (!isSafeId(expenseId)) return null
            val file = eventReceiptFile(expenseId)
            return file.path.takeIf { file.isFile }
        }

        /** Guarda em filesDir/event-receipts/<expenseId>.jpg a foto baixada do evento da família. */
        suspend fun writeEventReceipt(
            expenseId: String,
            bytes: ByteArray,
        ) {
            withContext(Dispatchers.IO) {
                require(isSafeId(expenseId)) { "Despesa não encontrada." }
                val directory = File(context.filesDir, EVENT_RECEIPTS_DIRECTORY)
                if (bytes.isEmpty() || (!directory.exists() && !directory.mkdirs())) {
                    throw IOException(WRITE_ERROR)
                }
                val destination = eventReceiptFile(expenseId)
                val temporary = File(directory, "$expenseId.jpg.tmp")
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
                } catch (exception: Exception) {
                    temporary.delete()
                    throw exception
                }
            }
        }

        /** Apaga só a cópia local. A despesa e a foto do dono não mudam. */
        fun deleteEventReceipt(expenseId: String) {
            if (!isSafeId(expenseId)) return
            eventReceiptFile(expenseId).delete()
        }

        /** Apaga as fotos dos recibos ao sair da conta, junto com os dados locais. */
        suspend fun deleteAll() =
            withContext(Dispatchers.IO) {
                File(context.filesDir, RECEIPTS_DIRECTORY).listFiles()?.forEach { it.delete() }
                // As fotos dos outros membros são dado da conta que saiu também.
                File(context.filesDir, EVENT_RECEIPTS_DIRECTORY).listFiles()?.forEach { it.delete() }
            }

        /** Apaga do cache as fotos de escaneamento com mais de um dia. */
        suspend fun clearStaleCache(now: Long = System.currentTimeMillis()) =
            withContext(Dispatchers.IO) {
                val cutoff = now - STALE_CACHE_MILLIS
                context.cacheDir.listFiles()?.forEach { file ->
                    val isReceiptPhoto = file.isFile && file.name.startsWith(CACHE_PREFIX) && file.name.endsWith(".jpg")
                    if (isReceiptPhoto && file.lastModified() < cutoff) file.delete()
                }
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

        private fun eventReceiptFile(expenseId: String): File =
            File(File(context.filesDir, EVENT_RECEIPTS_DIRECTORY), "$expenseId.jpg")

        private fun isSafeId(expenseId: String): Boolean =
            expenseId.isNotBlank() &&
                expenseId != "." &&
                expenseId != ".." &&
                !expenseId.contains('/') &&
                !expenseId.contains('\\')

        private companion object {
            const val RECEIPTS_DIRECTORY = "receipts"
            const val EVENT_RECEIPTS_DIRECTORY = "event-receipts"
            const val MAX_IMAGE_DIMENSION = 1600
            const val JPEG_QUALITY = 85
            const val STALE_CACHE_MILLIS = 24 * 60 * 60 * 1000L
            const val CACHE_PREFIX = "receipt-"
            const val WRITE_ERROR = "Não foi possível guardar a foto do recibo."
        }
    }
