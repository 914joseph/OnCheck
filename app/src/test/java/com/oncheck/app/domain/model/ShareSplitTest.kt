package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ShareSplitTest {
    @Test
    fun `equal split gives leftover cents to the first participants`() {
        assertEquals(
            listOf(part("a", 34), part("b", 33), part("c", 33)),
            ShareSplit.divideEqually(100, listOf("a", "b", "c")),
        )
        assertEquals(listOf(part("a", 5), part("b", 5)), ShareSplit.divideEqually(10, listOf("a", "b")))
        assertEquals(
            listOf(part("a", 1), part("b", 0), part("c", 0)),
            ShareSplit.divideEqually(1, listOf("a", "b", "c")),
        )
        assertEquals(listOf(part("a", 0)), ShareSplit.divideEqually(0, listOf("a")))
    }

    @Test
    fun `equal split of an awkward total still adds up`() {
        val parts = ShareSplit.divideEqually(1_000, List(7) { "p$it" })

        assertEquals(1_000, parts.sumOf(AllocatedShare::amountCents))
        assertEquals(143, parts.first().amountCents)
        assertEquals(142, parts.last().amountCents)
    }

    @Test
    fun `equal split rejects an empty list, a negative total and a repeated participant`() {
        assertMessage("Informe ao menos um participante.") { ShareSplit.divideEqually(10, emptyList()) }
        assertMessage("O valor não pode ser negativo.") { ShareSplit.divideEqually(-1, listOf("a")) }
        assertMessage("Participante repetido na divisão.") { ShareSplit.divideEqually(10, listOf("a", "a")) }
    }

    @Test
    fun `amount split keeps the parts only when they add up to the total`() {
        val parts = listOf(part("a", 40), part("b", 60))

        assertEquals(parts, ShareSplit.divideByAmount(100, parts))
        assertMessage("A soma das cotas deve ser igual ao total.") {
            ShareSplit.divideByAmount(100, listOf(part("a", 40), part("b", 50)))
        }
    }

    @Test
    fun `percent split uses the largest remainder and keeps the original order on a tie`() {
        assertEquals(
            listOf(part("a", 34), part("b", 33), part("c", 33)),
            ShareSplit.divideByPercent(100, listOf(percent("a", 3_334), percent("b", 3_333), percent("c", 3_333))),
        )
        assertEquals(
            listOf(part("a", 0), part("b", 10)),
            ShareSplit.divideByPercent(10, listOf(percent("a", 100), percent("b", 9_900))),
        )
        assertEquals(
            listOf(part("a", 1), part("b", 0)),
            ShareSplit.divideByPercent(1, listOf(percent("a", 5_000), percent("b", 5_000))),
        )
    }

    @Test
    fun `percent split rejects a total that is not 100 percent`() {
        assertMessage("O percentual deve fechar 100%.") {
            ShareSplit.divideByPercent(100, listOf(percent("a", 5_000), percent("b", 4_000)))
        }
    }

    private fun assertMessage(
        message: String,
        block: () -> Unit,
    ) {
        val error = assertThrows(IllegalArgumentException::class.java, block)
        assertEquals(message, error.message)
    }

    private fun part(
        id: String,
        amountCents: Long,
    ) = AllocatedShare(id, amountCents)

    private fun percent(
        id: String,
        basisPoints: Int,
    ) = PercentShare(id, basisPoints)
}
