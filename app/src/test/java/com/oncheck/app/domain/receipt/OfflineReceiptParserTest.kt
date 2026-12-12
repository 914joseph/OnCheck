package com.oncheck.app.domain.receipt

import com.oncheck.app.domain.model.ExpenseCategory
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class OfflineReceiptParserTest {
    @Test
    fun `parses receipt A`() {
        val result = parse(RECEIPT_A)

        assertEquals("MERCADO BOM DIA LTDA", result.merchantName)
        assertEquals(2097L, result.amountCents)
        assertEquals(LocalDate.of(2026, 8, 12), result.date)
        assertEquals(ExpenseCategory.ALIMENTACAO, result.category)
    }

    @Test
    fun `parses receipt B without accepting quantities as totals`() {
        val result = parse(RECEIPT_B)

        assertEquals("POSTO ESTRELA", result.merchantName)
        assertEquals(12690L, result.amountCents)
        assertEquals(LocalDate.of(2026, 3, 5), result.date)
        assertEquals(ExpenseCategory.TRANSPORTE, result.category)
    }

    @Test
    fun `parses receipt C with noise`() {
        val result = parse(RECEIPT_C)

        assertEquals("BAR DO ZE", result.merchantName)
        assertEquals(8050L, result.amountCents)
        assertEquals(LocalDate.of(2025, 12, 25), result.date)
        assertEquals(ExpenseCategory.LAZER, result.category)
    }

    @Test
    fun `keeps merchant and category when no total is legible`() {
        val result = parse(listOf("FARMACIA SAUDE", "ITEM X 10,00"))

        assertEquals("FARMACIA SAUDE", result.merchantName)
        assertEquals(null, result.amountCents)
        assertEquals(null, result.date)
        assertEquals(ExpenseCategory.SAUDE, result.category)
    }

    @Test
    fun `does not mistake subtotal for total`() {
        val lines =
            RECEIPT_A.toMutableList().apply {
                this[this.indexOf("TOTAL R$ 20,97")] = "SUBTOTAL R$ 999,99"
            }

        assertEquals(null, parse(lines).amountCents)
    }

    @Test
    fun `does not accept three decimal digits as cents`() {
        assertEquals(null, parse(listOf("MERCADO", "TOTAL 20,000")).amountCents)
        assertEquals(null, parse(listOf("MERCADO", "TOTAL 6,345")).amountCents)
        assertEquals(null, parse(listOf("MERCADO", "TOTAL 20, 000")).amountCents)
        assertEquals(null, parse(listOf("MERCADO", "TOTAL 6, 345")).amountCents)
    }

    @Test
    fun `accepts the space after the decimal comma that OCR writes`() {
        val lines =
            listOf(
                "PADARIA PAO QUENTE LTDA",
                "ITEM QTD UNIT TOTAL",
                "6 UN x R$ 1, 25 R$ 7,50",
                "SUBTOTAL R$ 43, 50",
                "TOTAL R$ 43, 50",
            )
        val result = parse(lines)

        assertEquals("PADARIA PAO QUENTE LTDA", result.merchantName)
        assertEquals(4350L, result.amountCents)
        assertEquals(125L, "x R$ 1, 25".let { RECEIPT_AMOUNT_REGEX.find(it)!!.toReceiptAmountCents() })
    }

    @Test
    fun `ignores invalid dates and returns the valid receipt amount`() {
        val result = parse(listOf("32/13/2026 TOTAL 10,00"))

        assertEquals(null, result.merchantName)
        assertEquals(1000L, result.amountCents)
        assertEquals(null, result.date)
        assertEquals(ExpenseCategory.OUTROS, result.category)
    }

    @Test
    fun `returns empty result for no lines`() {
        val result = parse(emptyList())

        assertEquals(null, result.merchantName)
        assertEquals(null, result.amountCents)
        assertEquals(null, result.date)
        assertEquals(ExpenseCategory.OUTROS, result.category)
    }

    @Test
    fun `does not match whole word category keywords inside other words`() {
        val result = parse(listOf("VIEIRA BARBEARIA", "TOTAL 10,00"))

        assertEquals("VIEIRA BARBEARIA", result.merchantName)
        assertEquals(ExpenseCategory.OUTROS, result.category)
    }

    private fun parse(lines: List<String>) =
        OfflineReceiptParser.parse(
            RecognizedReceiptText(lines.joinToString("\n"), lines),
            TODAY,
        )

    private companion object {
        val TODAY = LocalDate.of(2026, 11, 28)
        val RECEIPT_A =
            listOf(
                "MERCADO BOM DIA LTDA",
                "RUA DAS FLORES, 100 - SAO PAULO - SP",
                "CNPJ: 12.345.678/0001-90",
                "CUPOM FISCAL ELETRONICO - CF-e-S",
                "001 7891234567890 ARROZ BRANCO 5KG 1 UN 5,99 5,99",
                "002 7891234567891 FEIJAO CARIOCA 2KG 2 UN 7,49 14,98",
                "SUBTOTAL 20,97",
                "DESCONTO 0,00",
                "TOTAL R$ 20,97",
                "DINHEIRO 20,97",
                "12/08/2026 14:32:43",
            )
        val RECEIPT_B =
            listOf(
                "POSTO ESTRELA",
                "AV. BRASIL, 2000",
                "CNPJ 23.456.789/0001-01",
                "COMBUSTIVEL GASOLINA COMUM",
                "20,000 LITROS X 6,345",
                "GASOLINA R$ 126,90",
                "TOTAL 126,90",
                "CARTAO DEBITO",
                "05/03/26 18:05",
            )
        val RECEIPT_C =
            listOf(
                "BAR DO ZE",
                "RUA A, 10",
                "CERVEJA LATA 6X 7,50",
                "PORCAO FRITAS 28,00",
                "SERVICO 10% 7,50",
                "A PAGAR 80,50",
                "25/12/2025",
            )
    }
}
