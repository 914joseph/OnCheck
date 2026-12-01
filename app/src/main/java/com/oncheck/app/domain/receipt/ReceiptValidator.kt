package com.oncheck.app.domain.receipt

import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.ExtractionWarning
import com.oncheck.app.domain.model.FieldConfidence
import com.oncheck.app.domain.model.ReceiptConfidence
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object ReceiptValidator {
    /** Devolve uma cópia de [data] com as confianças ajustadas e os avisos preenchidos. */
    fun validate(
        data: ExtractedReceiptData,
        ocr: RecognizedReceiptText?,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ExtractedReceiptData {
        if (ocr == null) {
            return data.copy(warnings = data.warnings.withWarning(ExtractionWarning.OCR_UNAVAILABLE))
        }

        val lines = ocr.normalizedLines
        val warnings = data.warnings.toMutableList()
        var confidence = data.confidence

        if (lines.size < MINIMUM_OCR_LINES) {
            confidence = confidence.atMost(FieldConfidence.MEDIA)
            warnings.addIfMissing(ExtractionWarning.OCR_UNAVAILABLE)
        }

        val recognizedAmounts =
            lines
                .flatMap { RECEIPT_AMOUNT_REGEX.findAll(it).toList() }
                .mapNotNull { it.toReceiptAmountCents() }
        if (data.amountCents !in recognizedAmounts) {
            confidence = confidence.copy(amount = confidence.amount.atMost(FieldConfidence.BAIXA))
            warnings.addIfMissing(ExtractionWarning.AMOUNT_NOT_IN_TEXT)
        }

        val receiptDate = Instant.ofEpochMilli(data.date).atZone(zone).toLocalDate()
        if (receiptDate.isAfter(today)) {
            confidence = confidence.copy(date = confidence.date.atMost(FieldConfidence.BAIXA))
            warnings.addIfMissing(ExtractionWarning.DATE_IN_FUTURE)
        } else if (receiptDate.isBefore(today.minusYears(MAXIMUM_RECEIPT_AGE_YEARS))) {
            confidence = confidence.copy(date = confidence.date.atMost(FieldConfidence.BAIXA))
            warnings.addIfMissing(ExtractionWarning.DATE_TOO_OLD)
        }

        return data.copy(confidence = confidence, warnings = warnings)
    }

    private fun ReceiptConfidence.atMost(maximum: FieldConfidence): ReceiptConfidence =
        copy(
            merchantName = merchantName.atMost(maximum),
            amount = amount.atMost(maximum),
            date = date.atMost(maximum),
            category = category.atMost(maximum),
        )

    private fun FieldConfidence.atMost(maximum: FieldConfidence): FieldConfidence =
        if (ordinal < maximum.ordinal) maximum else this

    private fun MutableList<ExtractionWarning>.addIfMissing(warning: ExtractionWarning) {
        if (warning !in this) add(warning)
    }

    private fun List<ExtractionWarning>.withWarning(warning: ExtractionWarning): List<ExtractionWarning> =
        if (warning in this) this else this + warning

    private const val MINIMUM_OCR_LINES = 3
    private const val MAXIMUM_RECEIPT_AGE_YEARS = 5L
}
