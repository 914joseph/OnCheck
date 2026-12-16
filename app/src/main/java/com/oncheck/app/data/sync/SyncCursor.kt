package com.oncheck.app.data.sync

/**
 * O próximo pull pede `updated_at` estritamente maior que este valor.
 * A string guardada é a que o servidor devolveu, não um relógio local.
 */
fun laterCursor(
    current: String?,
    stamps: List<String?>,
): String? {
    var bestMillis = current?.let { runCatching { parseSyncTimestamp(it) }.getOrNull() }
    var bestRaw = if (bestMillis != null) current else null
    for (raw in stamps) {
        if (raw == null) continue
        val millis = runCatching { parseSyncTimestamp(raw) }.getOrNull() ?: continue
        if (bestMillis == null || millis > bestMillis) {
            bestMillis = millis
            bestRaw = raw
        }
    }
    return bestRaw
}
