package com.oncheck.app.data.local

import android.content.Context
import com.oncheck.app.domain.model.ExpenseShareCard
import com.oncheck.app.domain.repository.ExpenseImageShareStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

/** Grava o JPEG de compartilhamento em cacheDir/share/, fora da foto privada. */
class ExpenseImageShareStoreImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : ExpenseImageShareStore {
        override suspend fun preparePhoto(sourcePath: String): String =
            withContext(Dispatchers.IO) {
                val source = File(sourcePath)
                if (!source.isFile) throw IOException(PHOTO_ERROR)
                writeShareFile(PHOTO_FILE, PHOTO_ERROR) { destination ->
                    source.copyTo(destination, overwrite = true)
                    if (!destination.isFile || destination.length() == 0L) {
                        throw IOException(PHOTO_ERROR)
                    }
                }
            }

        override suspend fun prepareCard(card: ExpenseShareCard): String =
            withContext(Dispatchers.IO) {
                writeShareFile(CARD_FILE, CARD_ERROR) { destination ->
                    ExpenseShareCardRenderer.writeJpeg(card, destination)
                    if (!destination.isFile || destination.length() == 0L) {
                        throw IOException(CARD_ERROR)
                    }
                }
            }

        override suspend fun clearStale(now: Long) {
            withContext(Dispatchers.IO) {
                val cutoff = now - STALE_SHARE_MILLIS
                shareDirectory().listFiles()?.forEach { file ->
                    if (file.isFile && file.lastModified() < cutoff) file.delete()
                }
            }
        }

        private fun writeShareFile(
            fileName: String,
            errorMessage: String,
            writer: (File) -> Unit,
        ): String {
            clearShareDirectory()
            val destination = File(shareDirectory(), fileName)
            try {
                writer(destination)
                return destination.path
            } catch (exception: CancellationException) {
                destination.delete()
                throw exception
            } catch (exception: IOException) {
                destination.delete()
                throw exception
            } catch (exception: Exception) {
                destination.delete()
                throw IOException(errorMessage, exception)
            }
        }

        private fun clearShareDirectory() {
            val directory = shareDirectory()
            directory.listFiles()?.forEach { it.delete() }
        }

        private fun shareDirectory(): File {
            val directory = File(context.cacheDir, SHARE_DIRECTORY)
            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("Não foi possível preparar o compartilhamento.")
            }
            return directory
        }

        private companion object {
            const val SHARE_DIRECTORY = "share"
            const val PHOTO_FILE = "share-photo.jpg"
            const val CARD_FILE = "share-card.jpg"
            const val PHOTO_ERROR = "Não foi possível compartilhar a foto."
            const val CARD_ERROR = "Não foi possível compartilhar o cartão."
            const val STALE_SHARE_MILLIS = 24 * 60 * 60 * 1000L
        }
    }
