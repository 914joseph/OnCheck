package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class EventRulesTest {
    private val zone = ZoneId.of("America/Sao_Paulo")
    private val category = ExpenseCategory(id = "ALIMENTACAO", label = "Alimentação", isDefault = true)

    @Test
    fun `name and stage name are normalized`() {
        assertEquals("Viagem", EventRules.normalizeName("  Viagem  "))
        assertEquals("Buffet", EventRules.normalizeStageName(" Buffet "))
    }

    @Test
    fun `invalid names explain the problem`() {
        assertMessage("Informe o nome do evento.") { EventRules.normalizeName("  ") }
        assertMessage("O nome do evento deve ter no máximo 60 caracteres.") {
            EventRules.normalizeName("a".repeat(61))
        }
        assertMessage("Informe o nome da etapa.") { EventRules.normalizeStageName(" ") }
        assertMessage("O nome da etapa deve ter no máximo 60 caracteres.") {
            EventRules.normalizeStageName("a".repeat(61))
        }
    }

    @Test
    fun `scope interval and amount follow the rules`() {
        EventRules.validateScope(EventScope.PESSOAL, null)
        EventRules.validateScope(EventScope.FAMILIA, "familia-1")
        EventRules.validateInterval(10, 10)
        EventRules.requireNonNegative(0)
        assertMessage("Evento pessoal não pertence a uma família.") {
            EventRules.validateScope(EventScope.PESSOAL, "familia-1")
        }
        assertMessage("Informe a família do evento.") {
            EventRules.validateScope(EventScope.FAMILIA, null)
        }
        assertMessage("O fim do evento não pode ser antes do começo.") {
            EventRules.validateInterval(20, 10)
        }
        assertMessage("O valor não pode ser negativo.") { EventRules.requireNonNegative(-1) }
    }

    @Test
    fun `closed and cancelled editions refuse a new expense`() {
        assertTrue(EventRules.canAcceptExpense(EventEditionStatus.PLANEJANDO))
        assertTrue(EventRules.canAcceptExpense(EventEditionStatus.EM_ANDAMENTO))
        assertFalse(EventRules.canAcceptExpense(EventEditionStatus.ENCERRADO))
        assertFalse(EventRules.canAcceptExpense(EventEditionStatus.CANCELADO))
        EventRules.requireAcceptsExpense(EventEditionStatus.PLANEJANDO)
        assertMessage("Este evento não aceita nota nova.") {
            EventRules.requireAcceptsExpense(EventEditionStatus.ENCERRADO)
        }
        assertMessage("Este evento não aceita nota nova.") {
            EventRules.requireAcceptsExpense(EventEditionStatus.CANCELADO)
        }
    }

    @Test
    fun `expense enters whole and in at most one edition`() {
        EventRules.requireWholeExpense(1250, 1250)
        EventRules.requireSingleEdition(null, "edicao-1")
        EventRules.requireSingleEdition("edicao-1", "edicao-1")
        assertMessage("A nota entra inteira no evento.") {
            EventRules.requireWholeExpense(1250, 600)
        }
        assertMessage("Esta despesa já está em outro evento.") {
            EventRules.requireSingleEdition("edicao-1", "edicao-2")
        }
    }

    @Test
    fun `ceiling overflow does not block saving`() {
        assertEquals(50L, EventRules.ceilingOverage(150, 100))
        assertEquals(0L, EventRules.ceilingOverage(80, 100))
        assertTrue(EventRules.canSaveDespiteCeiling())
    }

    @Test
    fun `totals use planned raised and spent unless the edition is frozen`() {
        val open = edition(EventEditionStatus.EM_ANDAMENTO)
        val stages =
            listOf(
                stage(planned = 100),
                stage(planned = 50),
            )
        val contributions = listOf(contribution(40))
        val expenses = listOf(expense(70))
        assertEquals(
            EventTotals(plannedCents = 150, raisedCents = 40, spentCents = 70),
            EventRules.totals(open, stages, contributions, expenses),
        )

        val frozen =
            edition(EventEditionStatus.ENCERRADO).copy(
                frozenPlannedCents = 10,
                frozenRaisedCents = 20,
                frozenSpentCents = 30,
            )
        assertEquals(
            EventTotals(plannedCents = 10, raisedCents = 20, spentCents = 30),
            EventRules.totals(frozen, stages, contributions, expenses),
        )
    }

    @Test
    fun `month total ignores contributions and keeps each expense once`() {
        val expenses = listOf(expense(100, id = "a"), expense(50, id = "b"))
        val contributions = listOf(contribution(40))
        assertEquals(150L, EventRules.monthTotalCents(expenses, contributions))
        assertEquals(150L, expenses.sumOf { it.amountCents })
    }

    @Test
    fun `deleting the event or leaving the family does not delete the expense`() {
        assertFalse(EventRules.unlinkDeletesExpense())
    }

    @Test
    fun `monthly shift keeps the local time and clamps the day`() {
        val january31 = localMillis(2026, 1, 31, 15, 30)
        val february = EventRules.shiftInstant(january31, EventRecurrence.MENSAL, zone)
        assertEquals(localMillis(2026, 2, 28, 15, 30), february)

        val leap = localMillis(2024, 1, 31, 8, 0)
        assertEquals(
            localMillis(2024, 2, 29, 8, 0),
            EventRules.shiftInstant(leap, EventRecurrence.MENSAL, zone),
        )
        assertEquals(
            localMillis(2027, 3, 10, 9, 0),
            EventRules.shiftInstant(localMillis(2026, 3, 10, 9, 0), EventRecurrence.ANUAL, zone),
        )
    }

    @Test
    fun `next edition copies stages with shifted dates and without receipts`() {
        val series = series(EventRecurrence.MENSAL)
        val current =
            edition(EventEditionStatus.ENCERRADO).copy(
                startsAt = localMillis(2026, 1, 1, 0, 0),
                endsAt = localMillis(2026, 1, 31, 23, 0),
            )
        val stages =
            listOf(
                stage(planned = 100, dueAt = localMillis(2026, 1, 10, 12, 0), name = "Salão"),
                stage(planned = 50, dueAt = localMillis(2026, 1, 20, 12, 0), name = "Buffet"),
            )

        val plan = EventRules.nextEditionPlan(series, current, stages, zone)

        assertEquals(series.id, plan.edition.seriesId)
        assertEquals(EventEditionStatus.PLANEJANDO, plan.edition.status)
        assertEquals(localMillis(2026, 2, 1, 0, 0), plan.edition.startsAt)
        assertEquals(localMillis(2026, 2, 28, 23, 0), plan.edition.endsAt)
        assertEquals(2, plan.stages.size)
        assertEquals(listOf("Salão", "Buffet"), plan.stages.map { it.name })
        assertEquals(listOf(100L, 50L), plan.stages.map { it.plannedAmountCents })
        assertEquals(
            listOf(localMillis(2026, 2, 10, 12, 0), localMillis(2026, 2, 20, 12, 0)),
            plan.stages.map { it.dueAt },
        )
        plan.stages.forEach { copied ->
            assertEquals(plan.edition.id, copied.editionId)
            assertEquals(EventStageStatus.PLANEJADA, copied.status)
            assertTrue(copied.id != stages[0].id && copied.id != stages[1].id)
        }
        assertTrue(
            plan.stages
                .map { it.id }
                .toSet()
                .size == 2,
        )
    }

    @Test
    fun `unique series and open edition cannot spawn the next one`() {
        assertMessage("Série única não gera outra edição.") {
            EventRules.nextEditionPlan(
                series(EventRecurrence.UNICA),
                edition(EventEditionStatus.ENCERRADO),
                emptyList(),
                zone,
            )
        }
        assertMessage("Encerre a edição atual antes de abrir a próxima.") {
            EventRules.nextEditionPlan(
                series(EventRecurrence.MENSAL),
                edition(EventEditionStatus.EM_ANDAMENTO),
                emptyList(),
                zone,
            )
        }
        assertMessage("Série única não gera outra edição.") {
            EventRules.shiftInstant(1L, EventRecurrence.UNICA, zone)
        }
    }

    @Test
    fun `closing freezes totals and cancelling keeps history status`() {
        val open = edition(EventEditionStatus.PLANEJANDO)
        val closed = EventRules.freeze(open, EventTotals(10, 20, 30))
        assertEquals(EventEditionStatus.ENCERRADO, closed.status)
        assertEquals(10L, closed.frozenPlannedCents)
        assertEquals(20L, closed.frozenRaisedCents)
        assertEquals(30L, closed.frozenSpentCents)

        val cancelled = EventRules.cancel(open)
        assertEquals(EventEditionStatus.CANCELADO, cancelled.status)
        assertEquals(null, cancelled.frozenPlannedCents)
        assertMessage("Este evento não aceita nota nova.") {
            EventRules.freeze(closed, EventTotals(1, 1, 1))
        }
        assertMessage("Este evento não aceita nota nova.") { EventRules.cancel(cancelled) }
    }

    private fun series(recurrence: EventRecurrence) =
        EventSeries(
            id = "serie-1",
            name = "Aluguel",
            scope = EventScope.PESSOAL,
            recurrence = recurrence,
        )

    private fun edition(status: EventEditionStatus) =
        EventEdition(
            id = "edicao-1",
            seriesId = "serie-1",
            startsAt = 1L,
            endsAt = 2L,
            status = status,
        )

    private fun stage(
        planned: Long,
        dueAt: Long = 1L,
        name: String = "Etapa",
    ) = EventStage(
        editionId = "edicao-1",
        name = name,
        plannedAmountCents = planned,
        dueAt = dueAt,
    )

    private fun contribution(amountCents: Long) =
        EventContribution(
            editionId = "edicao-1",
            amountCents = amountCents,
        )

    private fun expense(
        amountCents: Long,
        id: String = "despesa-1",
    ) = Expense(
        id = id,
        merchantName = "Mercado",
        amountCents = amountCents,
        date = 1L,
        category = category,
    )

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        LocalDateTime
            .of(year, month, day, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun assertMessage(
        message: String,
        block: () -> Unit,
    ) {
        val error = assertThrows(IllegalArgumentException::class.java, block)
        assertEquals(message, error.message)
    }
}
