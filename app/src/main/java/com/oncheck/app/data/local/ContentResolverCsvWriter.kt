package com.oncheck.app.data.local

import android.content.Context
import android.net.Uri
import com.oncheck.app.domain.repository.CsvWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** Grava o conteúdo CSV em UTF-8 usando o ContentResolver do Android. */
class ContentResolverCsvWriter
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : CsvWriter {
        override suspend fun write(
            destinationUri: String,
            content: String,
        ) = withContext(Dispatchers.IO) {
            val uri = Uri.parse(destinationUri)
            val outputStream =
                context.contentResolver.openOutputStream(uri)
                    ?: throw IOException("Não foi possível abrir o arquivo para escrita.")
            outputStream.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            }
        }
    }
