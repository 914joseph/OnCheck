package com.oncheck.app.domain.receipt

import com.oncheck.app.domain.model.ExpenseCategory
import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale

object OfflineReceiptParser {
    data class Parsed(
        val merchantName: String?,
        val amountCents: Long?,
        val date: LocalDate?,
        val category: ExpenseCategory,
    )

    fun parse(
        text: RecognizedReceiptText,
        today: LocalDate,
    ): Parsed {
        val lines = text.normalizedLines
        return Parsed(
            merchantName = findMerchant(lines),
            amountCents = findAmount(lines),
            date = findDate(lines),
            category = findCategory(lines),
        )
    }

    private fun findMerchant(lines: List<String>): String? =
        lines.firstOrNull { line ->
            val normalized = line.normalizedForMatching()
            line.firstOrNull()?.isLetter() == true &&
                line.count(Char::isLetter) >= MINIMUM_MERCHANT_LETTERS &&
                MERCHANT_EXCLUSIONS.none { it in normalized } &&
                MERCHANT_WORD_EXCLUSIONS.none { it.containsMatchIn(normalized) }
        }

    private fun findAmount(lines: List<String>): Long? {
        val candidate =
            lines
                .filter { line ->
                    val normalized = line.normalizedForMatching()
                    (
                        TOTAL_KEYWORDS.any(normalized::contains) &&
                            AMOUNT_EXCLUSIONS.none(normalized::contains)
                    )
                }.lastOrNull()
                ?: return null

        return RECEIPT_AMOUNT_REGEX
            .findAll(candidate)
            .lastOrNull()
            ?.toReceiptAmountCents()
    }

    private fun findDate(lines: List<String>): LocalDate? {
        for (line in lines) {
            for (match in RECEIPT_DATE_REGEX.findAll(line)) {
                val day = match.groupValues[1].toInt()
                val month = match.groupValues[2].toInt()
                val yearValue = match.groupValues[3].toInt()
                val year =
                    if (match.groupValues[3].length ==
                        TWO_DIGIT_YEAR_LENGTH
                    ) {
                        TWO_DIGIT_YEAR_BASE + yearValue
                    } else {
                        yearValue
                    }
                try {
                    return LocalDate.of(year, month, day)
                } catch (_: DateTimeException) {
                    continue
                }
            }
        }
        return null
    }

    private fun findCategory(lines: List<String>): ExpenseCategory {
        for (line in lines) {
            val normalized = line.normalizedForMatching()
            for ((category, keywords) in CATEGORY_KEYWORDS) {
                if (keywords.any { keyword ->
                        if (keyword in WHOLE_WORD_CATEGORY_KEYWORDS) {
                            WHOLE_WORD_REGEXES.getValue(keyword).containsMatchIn(normalized)
                        } else {
                            keyword in normalized
                        }
                    }
                ) {
                    return category
                }
            }
        }
        return ExpenseCategory.OUTROS
    }

    private fun String.normalizedForMatching(): String =
        Normalizer
            .normalize(this, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS_REGEX, "")
            .uppercase(Locale.ROOT)

    private const val MINIMUM_MERCHANT_LETTERS = 4
    private const val TWO_DIGIT_YEAR_LENGTH = 2
    private const val TWO_DIGIT_YEAR_BASE = 2000
    private val TOTAL_KEYWORDS = listOf("TOTAL", "A PAGAR")
    private val AMOUNT_EXCLUSIONS =
        listOf(
            "SUBTOTAL",
            "DESCONTO",
            "ITENS",
            "TRIBUTO",
            "ICMS",
            "ISS",
            "PIS",
            "COFINS",
            "QTDE",
            "QUANTIDADE",
        )
    private val MERCHANT_EXCLUSIONS =
        listOf("CNPJ", "CPF", "CUPOM", "NOTA", "FISCAL", "CF-E", "DOCUMENTO", "SEM VALOR", "EXTRATO")
    private val MERCHANT_WORD_EXCLUSIONS = listOf(Regex("""\b(?:SAT|IE)\b"""))
    private val RECEIPT_DATE_REGEX = Regex("""(?<!\d)(\d{2})[/.-](\d{2})[/.-](\d{2,4})(?!\d)""")
    private val COMBINING_MARKS_REGEX = Regex("\\p{M}+")
    private val WHOLE_WORD_CATEGORY_KEYWORDS = setOf("BAR", "LUZ", "AGUA", "GAS")
    private val WHOLE_WORD_REGEXES =
        WHOLE_WORD_CATEGORY_KEYWORDS.associateWith { keyword -> Regex("""\b$keyword\b""") }
    private val CATEGORY_KEYWORDS =
        listOf(
            ExpenseCategory.ALIMENTACAO to
                listOf(
                    "PADARIA",
                    "MERCADO",
                    "SUPERMERCADO",
                    "RESTAURANTE",
                    "LANCHONETE",
                    "ACAI",
                    "PIZZA",
                    "CAFE",
                    "PANIFICADORA",
                    "SORVETERIA",
                    "ACOUGUE",
                    "CONFEITARIA",
                ),
            ExpenseCategory.TRANSPORTE to
                listOf(
                    "POSTO",
                    "COMBUSTIVEL",
                    "GASOLINA",
                    "ETANOL",
                    "DIESEL",
                    "UBER",
                    "TAXI",
                    "ESTACIONAMENTO",
                    "PEDAGIO",
                ),
            ExpenseCategory.SAUDE to
                listOf("FARMACIA", "DROGARIA", "CLINICA", "HOSPITAL", "LABORATORIO", "ODONTO", "FISIOTERAPIA"),
            ExpenseCategory.LAZER to
                listOf(
                    "CINEMA",
                    "TEATRO",
                    "SHOW",
                    "STREAMING",
                    "NETFLIX",
                    "SPOTIFY",
                    "BAR",
                    "BUFFET",
                    "HOTEL",
                    "LIVRARIA",
                ),
            ExpenseCategory.CASA to
                listOf(
                    "LUZ",
                    "ENERGIA",
                    "AGUA",
                    "INTERNET",
                    "TELEFONE",
                    "ALUGUEL",
                    "CONDOMINIO",
                    "GAS",
                ),
        )
}

internal fun MatchResult.toReceiptAmountCents(): Long? {
    val integerPart = groupValues[1].replace(".", "").toLongOrNull() ?: return null
    val cents = groupValues[2].toLongOrNull() ?: return null
    return try {
        Math.addExact(Math.multiplyExact(integerPart, CENTS_PER_UNIT), cents)
    } catch (_: ArithmeticException) {
        null
    }
}

// O OCR costuma separar os centavos com um espaço em fontes monoespaçadas ("R$ 43, 50").
internal val RECEIPT_AMOUNT_REGEX =
    Regex("""(?<![\d.,])(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*|\d+),\s*(\d{2})(?!\d)""")

private const val CENTS_PER_UNIT = 100L
