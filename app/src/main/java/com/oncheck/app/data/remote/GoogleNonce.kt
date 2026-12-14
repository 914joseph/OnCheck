package com.oncheck.app.data.remote

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/**
 * O Google recebe o hash e o Supabase recebe o valor cru: o servidor faz o SHA-256 de novo e
 * compara com o que veio dentro do ID token. Inverter os dois faz o login ser recusado.
 */
internal object GoogleNonce {
    fun create(random: SecureRandom = SecureRandom()): Pair<String, String> {
        val raw = ByteArray(RAW_BYTES).also(random::nextBytes).toHex()
        return raw to hash(raw)
    }

    fun hash(raw: String): String = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8)).toHex()

    private fun ByteArray.toHex(): String =
        joinToString("") { byte -> "%02x".format(Locale.ROOT, byte.toInt() and 0xff) }

    private const val RAW_BYTES = 32
}
