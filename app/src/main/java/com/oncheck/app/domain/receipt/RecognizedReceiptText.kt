package com.oncheck.app.domain.receipt

import java.io.Serializable

/** Texto que o OCR leu na imagem. */
data class RecognizedReceiptText(
    val text: String,
    val lines: List<String>,
) : Serializable {
    /** Na ordem original, sem espaços sobrando e sem linhas vazias. */
    val normalizedLines: List<String>
        get() = lines.map { it.trim().replace(WHITESPACE, " ") }.filter { it.isNotEmpty() }

    private companion object {
        val WHITESPACE = Regex("\\s+")
    }
}
