package com.oncheck.app.domain.model

import java.math.BigInteger

data class AllocatedShare(
    val participantId: String,
    val amountCents: Long,
)

data class PercentShare(
    val participantId: String,
    val basisPoints: Int,
)

object ShareSplit {
    const val FULL_PERCENT_BASIS_POINTS = 10_000

    private val BASIS = BigInteger.valueOf(FULL_PERCENT_BASIS_POINTS.toLong())

    /** Os centavos que sobram vão para os primeiros ids, na ordem recebida. */
    fun divideEqually(
        totalCents: Long,
        participantIds: List<String>,
    ): List<AllocatedShare> {
        requireParticipants(participantIds)
        require(totalCents >= 0) { NEGATIVE_AMOUNT }
        val count = participantIds.size
        val base = totalCents / count
        val remainder = (totalCents % count).toInt()
        return participantIds.mapIndexed { index, participantId ->
            AllocatedShare(
                participantId = participantId,
                amountCents = base + if (index < remainder) 1 else 0,
            )
        }
    }

    fun divideByAmount(
        totalCents: Long,
        parts: List<AllocatedShare>,
    ): List<AllocatedShare> {
        requireParticipants(parts.map(AllocatedShare::participantId))
        require(totalCents >= 0 && parts.all { it.amountCents >= 0 }) { NEGATIVE_AMOUNT }
        require(parts.sumOf(AllocatedShare::amountCents) == totalCents) { SUM_MUST_MATCH_TOTAL }
        return parts
    }

    /**
     * Percentual em basis points (10.000 = 100%). O centavo extra vai para o maior resto;
     * empate fica com quem veio antes na lista.
     */
    fun divideByPercent(
        totalCents: Long,
        parts: List<PercentShare>,
    ): List<AllocatedShare> {
        requireParticipants(parts.map(PercentShare::participantId))
        require(totalCents >= 0) { NEGATIVE_AMOUNT }
        require(parts.all { it.basisPoints >= 0 }) { NEGATIVE_PERCENT }
        require(parts.sumOf(PercentShare::basisPoints) == FULL_PERCENT_BASIS_POINTS) { PERCENT_MUST_CLOSE }
        val total = totalCents.toBigInteger()
        val rows =
            parts.map { part ->
                val product = total * part.basisPoints.toBigInteger()
                val base = (product / BASIS).longValueExact()
                val remainder = (product % BASIS).toInt()
                SplitRow(part.participantId, base, remainder)
            }
        val shortfall = totalCents - rows.sumOf(SplitRow::amountCents)
        require(shortfall in 0..rows.size) { CANNOT_SPLIT }
        val extra =
            rows.indices
                .sortedWith(compareByDescending<Int> { rows[it].remainder }.thenBy { it })
                .take(shortfall.toInt())
                .toSet()
        return rows.mapIndexed { index, row ->
            AllocatedShare(
                participantId = row.participantId,
                amountCents = row.amountCents + if (index in extra) 1 else 0,
            )
        }
    }

    private fun requireParticipants(participantIds: List<String>) {
        require(participantIds.isNotEmpty() && participantIds.all(String::isNotBlank)) {
            "Informe ao menos um participante."
        }
        require(participantIds.distinct().size == participantIds.size) {
            "Participante repetido na divisão."
        }
    }

    private data class SplitRow(
        val participantId: String,
        val amountCents: Long,
        val remainder: Int,
    )

    private const val NEGATIVE_AMOUNT = "O valor não pode ser negativo."
    private const val NEGATIVE_PERCENT = "O percentual não pode ser negativo."
    private const val SUM_MUST_MATCH_TOTAL = "A soma das cotas deve ser igual ao total."
    private const val PERCENT_MUST_CLOSE = "O percentual deve fechar 100%."
    private const val CANNOT_SPLIT = "Não foi possível dividir o valor."
}
