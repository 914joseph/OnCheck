package com.oncheck.app.domain.receipt

import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.ExtractionWarning
import com.oncheck.app.domain.model.FieldConfidence
import com.oncheck.app.domain.model.ReceiptConfidence
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReceiptValidatorTest {
    @Test
    fun `keeps high confidence when amount appears in OCR`() {
        val result = validate(ocr = recognized("TOTAL R$ 20,97", "A", "B", "C"))

        assertEquals(emptyList<ExtractionWarning>(), result.warnings)
        assertEquals(FieldConfidence.ALTA, result.confidence.amount)
    }

    @Test
    fun `keeps high confidence when OCR writes a space after the decimal comma`() {
        val result = validate(ocr = recognized("TOTAL R$ 20, 97", "A", "B", "C"))

        assertEquals(emptyList<ExtractionWarning>(), result.warnings)
        assertEquals(FieldConfidence.ALTA, result.confidence.amount)
    }

    @Test
    fun `lowers amount confidence when amount is absent from OCR`() {
        val result = validate(ocr = recognized("TOTAL R$ 25,00", "A", "B", "C"))

        assertEquals(listOf(ExtractionWarning.AMOUNT_NOT_IN_TEXT), result.warnings)
        assertEquals(FieldConfidence.BAIXA, result.confidence.amount)
    }

    @Test
    fun `lowers future date confidence`() {
        val data = receipt(date = LocalDate.of(2026, 11, 29))
        val result = ReceiptValidator.validate(data, recognized("20,97", "A", "B", "C"), TODAY, ZONE)

        assertEquals(listOf(ExtractionWarning.DATE_IN_FUTURE), result.warnings)
        assertEquals(FieldConfidence.BAIXA, result.confidence.date)
    }

    @Test
    fun `lowers date confidence when receipt is more than five years old`() {
        val data = receipt(date = LocalDate.of(2020, 8, 12))
        val result = ReceiptValidator.validate(data, recognized("20,97", "A", "B", "C"), TODAY, ZONE)

        assertEquals(listOf(ExtractionWarning.DATE_TOO_OLD), result.warnings)
        assertEquals(FieldConfidence.BAIXA, result.confidence.date)
    }

    @Test
    fun `marks missing OCR without changing confidence`() {
        val result = validate(ocr = null)

        assertEquals(listOf(ExtractionWarning.OCR_UNAVAILABLE), result.warnings)
        assertEquals(ReceiptConfidence(ALTA, ALTA, ALTA, ALTA), result.confidence)
    }

    @Test
    fun `caps every confidence at medium when OCR has fewer than three lines`() {
        val result = validate(ocr = recognized("TOTAL R$ 20,97"))

        assertEquals(listOf(ExtractionWarning.OCR_UNAVAILABLE), result.warnings)
        assertEquals(ReceiptConfidence(MEDIA, MEDIA, MEDIA, MEDIA), result.confidence)
    }

    @Test
    fun `does not raise a confidence that was already low`() {
        val data = receipt(confidence = ReceiptConfidence(amount = BAIXA))
        val result = ReceiptValidator.validate(data, recognized("20,97", "A", "B", "C"), TODAY, ZONE)

        assertEquals(emptyList<ExtractionWarning>(), result.warnings)
        assertEquals(BAIXA, result.confidence.amount)
    }

    private fun validate(ocr: RecognizedReceiptText?) = ReceiptValidator.validate(receipt(), ocr, TODAY, ZONE)

    private fun receipt(
        date: LocalDate = LocalDate.of(2026, 8, 12),
        confidence: ReceiptConfidence = ReceiptConfidence(ALTA, ALTA, ALTA, ALTA),
    ) = ExtractedReceiptData(
        merchantName = "Mercado",
        amountCents = 2097,
        date = date.atStartOfDay(ZONE).toInstant().toEpochMilli(),
        category = ExpenseCategory.ALIMENTACAO,
        confidence = confidence,
    )

    private fun recognized(vararg lines: String) = RecognizedReceiptText(lines.joinToString("\n"), lines.toList())

    private companion object {
        val TODAY = LocalDate.of(2026, 11, 28)
        val ZONE = ZoneId.of("America/Sao_Paulo")
        val ALTA = FieldConfidence.ALTA
        val MEDIA = FieldConfidence.MEDIA
        val BAIXA = FieldConfidence.BAIXA
    }
}
