package com.oncheck.app.ui.screens.scanner

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

/**
 * Copia a imagem escolhida para o cache do app antes que o acesso ao [Uri] original expire.
 */
class ReceiptImageCache(
    private val context: Context,
) {
    suspend fun copyToCache(uri: Uri): File =
        withContext(Dispatchers.IO) {
            val cachedFile = File(context.cacheDir, "receipt-${System.currentTimeMillis()}.jpg")
            val source =
                context.contentResolver.openInputStream(uri)
                    ?: throw FileNotFoundException(uri.toString())
            source.use { input ->
                cachedFile.outputStream().use { output -> input.copyTo(output) }
            }
            cachedFile
        }
}
