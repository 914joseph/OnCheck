package com.oncheck.app.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.oncheck.app.data.local.AvatarImage
import com.oncheck.app.domain.model.GoogleProfileClaims
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ProfilePhotoException
import com.oncheck.app.domain.repository.GoogleAvatarFetcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

/**
 * Copia a foto do Google para um JPEG de avatar. Endereço que não seja https, rede ruim ou
 * imagem ilegível viram ausência: o Perfil fica no ícone de pessoa.
 */
class GoogleAvatarFetcherImpl
    @Inject
    constructor() : GoogleAvatarFetcher {
        override suspend fun fetchJpeg(url: String): ByteArray? =
            withContext(Dispatchers.IO) {
                val accepted = GoogleProfileClaims.pictureUrl(url) ?: return@withContext null
                val bytes =
                    try {
                        download(accepted)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (!coroutineContext.isActive) {
                            throw CancellationException("Leitura da foto cancelada.")
                        }
                        null
                    } ?: return@withContext null
                if (!isActive) throw CancellationException("Leitura da foto cancelada.")
                encodeGooglePicture(bytes)
            }
    }

internal fun encodeGooglePicture(bytes: ByteArray): ByteArray? {
    if (bytes.isEmpty()) return null
    return try {
        val bitmap = decodeSampled(bytes)
        try {
            AvatarImage.jpegBytes(bitmap, panX = CENTER, panY = CENTER)
        } finally {
            bitmap.recycle()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

private fun download(startUrl: String): ByteArray? {
    var current = startUrl
    var redirects = 0
    while (true) {
        val connection = open(current) ?: return null
        try {
            val code = connection.responseCode
            if (code in REDIRECT_START..REDIRECT_END) {
                if (redirects == MAX_REDIRECTS) return null
                val next = connection.getHeaderField("Location")?.let { resolveHttps(current, it) } ?: return null
                current = next
                redirects++
                continue
            }
            if (code != HttpURLConnection.HTTP_OK) return null
            val length = connection.contentLengthLong
            if (length == 0L || length > MAX_DOWNLOAD_BYTES) return null
            val stream = connection.inputStream ?: return null
            return stream.use { readCapped(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        } finally {
            connection.disconnect()
        }
    }
}

private fun open(url: String): HttpURLConnection? =
    try {
        val connection = (URI(url).toURL().openConnection() as? HttpURLConnection) ?: return null
        connection.instanceFollowRedirects = false
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.requestMethod = "GET"
        connection
    } catch (e: Exception) {
        null
    }

private fun resolveHttps(
    current: String,
    location: String,
): String? {
    val resolved =
        try {
            URI(current).resolve(location.trim()).toASCIIString()
        } catch (e: Exception) {
            return null
        }
    return GoogleProfileClaims.pictureUrl(resolved)
}

private fun readCapped(input: InputStream): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_BYTES)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        if (total > MAX_DOWNLOAD_BYTES) return null
        output.write(buffer, 0, read)
    }
    if (total == 0) return null
    return output.toByteArray()
}

private fun decodeSampled(bytes: ByteArray): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw ProfilePhotoException()

    var sampleSize = 1
    while (
        bounds.outWidth / sampleSize > ProfilePhoto.DECODE_MAX_PX ||
        bounds.outHeight / sampleSize > ProfilePhoto.DECODE_MAX_PX
    ) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: throw ProfilePhotoException()
}

private const val CENTER = 0.5f
private const val TIMEOUT_MS = 10_000
private const val MAX_REDIRECTS = 3
private const val REDIRECT_START = 300
private const val REDIRECT_END = 399
private const val MAX_DOWNLOAD_BYTES = 2 * 1024 * 1024
private const val BUFFER_BYTES = 8 * 1024
