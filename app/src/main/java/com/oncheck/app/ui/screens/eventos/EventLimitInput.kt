package com.oncheck.app.ui.screens.eventos

import com.oncheck.app.domain.model.MoneyFormatter

internal fun maskedLimitInput(raw: String): String {
    if (raw.isBlank()) return ""
    val masked = MoneyFormatter.maskAmountInput(raw)
    return masked.ifEmpty { raw }
}

/** Aplica a máscara e transforma apagar um caractere em apagar o dígito correspondente. */
internal fun maskEditedLimitInput(
    previous: String,
    newText: String,
): String {
    if (newText.isEmpty() || newText.length >= previous.length) {
        return maskedLimitInput(newText)
    }

    val removedLength = previous.length - newText.length
    var prefixLength = 0
    while (prefixLength < newText.length && previous[prefixLength] == newText[prefixLength]) {
        prefixLength++
    }
    val suffixLength = newText.length - prefixLength
    if (!previous.regionMatches(previous.length - suffixLength, newText, prefixLength, suffixLength)) {
        return maskedLimitInput(newText)
    }

    val removedDigits =
        previous
            .substring(prefixLength, prefixLength + removedLength)
            .filter(Char::isDigit)
    if (removedDigits.isEmpty()) return maskedLimitInput(newText)

    val previousCents = previous.filter(Char::isDigit).toLongOrNull() ?: 0L
    if (previousCents == 0L) return ""

    val digitsBefore = previous.take(prefixLength).count(Char::isDigit)
    val remainingDigits =
        previous
            .filter(Char::isDigit)
            .removeRange(digitsBefore, digitsBefore + removedDigits.length)
    return maskedLimitInput(remainingDigits)
}
