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
    fun `ceiling warnings stay empty without a ceiling and report how much passed`() {
        val food = expense(40, id = "comida")
        val transport =
            expense(10, id = "taxi").copy(
                category = ExpenseCategory(id = "TRANSPORTE", label = "Transporte", isDefault = true),
            )
        assertTrue(EventRules.ceilingWarnings(emptyList(), listOf(expense(150))).isEmpty())
        assertTrue(
            EventRules.ceilingWarnings(listOf(limit(EventLimitKind.TETO, 100)), listOf(expense(80))).isEmpty(),
        )
        assertEquals(
            listOf(EventCeilingWarning(categoryId = null, overageCents = 50)),
            EventRules.ceilingWarnings(listOf(limit(EventLimitKind.TETO, 100)), listOf(expense(150))),
        )
        assertTrue(
            EventRules.ceilingWarnings(listOf(limit(EventLimitKind.TETO, 100)), listOf(expense(100))).isEmpty(),
        )
        assertEquals(
            listOf(EventCeilingWarning(categoryId = null, overageCents = 1)),
            EventRules.ceilingWarnings(listOf(limit(EventLimitKind.TETO, 0)), listOf(expense(1))),
        )
        assertEquals(
            listOf(EventCeilingWarning(categoryId = "ALIMENTACAO", overageCents = 10)),
            EventRules.ceilingWarnings(
                listOf(
                    limit(EventLimitKind.TETO, 30, categoryId = "ALIMENTACAO"),
                    limit(EventLimitKind.TETO, 30, categoryId = "TRANSPORTE"),
                ),
                listOf(food, transport),
            ),
        )
        assertEquals(
            listOf(EventCeilingWarning(categoryId = null, overageCents = 30)),
            EventRules.ceilingWarnings(
                listOf(limit(EventLimitKind.TETO, 100)),
                listOf(expense(80)),
                pendingExpense = expense(50, id = "nova"),
            ),
        )
        assertEquals(
            2,
            EventRules
                .ceilingWarnings(
                    listOf(
                        limit(EventLimitKind.TETO, 100),
                        limit(EventLimitKind.TETO, 30, categoryId = "ALIMENTACAO"),
                    ),
                    listOf(expense(150)),
                ).size,
        )
        assertTrue(
            EventRules
                .ceilingWarnings(
                    listOf(limit(EventLimitKind.META, 10)),
                    listOf(expense(150)),
                ).isEmpty(),
        )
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
    fun `edition sum uses the planned amount until a stage has a note`() {
        val hotel = stage(planned = 100, id = "etapa-hotel")
        val food = stage(planned = 50, id = "etapa-comida")
        assertEquals(0L, EventRules.editionSum(emptyList(), emptyList(), emptyList()))
        assertEquals(150L, EventRules.editionSum(listOf(hotel, food), emptyList(), emptyList()))
        assertEquals(0L, EventRules.editionDifference(listOf(hotel, food), emptyList(), emptyList()))
    }

    @Test
    fun `edition sum uses the note amount and the difference can be more or less`() {
        val hotel = stage(planned = 100, id = "etapa-hotel")
        val food = stage(planned = 50, id = "etapa-comida")
        val cheaper = expense(70, id = "nota-hotel")
        val links = listOf(EventLink(expenseId = cheaper.id, editionId = "edicao-1", stageId = hotel.id))

        val sum = EventRules.editionSum(listOf(hotel, food), links, listOf(cheaper))
        assertEquals(120L, sum)
        assertTrue(sum != 150L)
        assertEquals(-30L, EventRules.stageDifferenceCents(100, 70))
        assertEquals(-30L, EventRules.editionDifference(listOf(hotel, food), links, listOf(cheaper)))

        val dearer = expense(130, id = "nota-hotel")
        assertEquals(30L, EventRules.stageDifferenceCents(100, 130))
        assertEquals(
            30L,
            EventRules.editionDifference(
                listOf(hotel, food),
                links,
                listOf(dearer),
            ),
        )
    }

    @Test
    fun `a note without a stage still enters the edition sum`() {
        val food = stage(planned = 50, id = "etapa-comida")
        val taxi = expense(40, id = "nota-taxi")
        val links = listOf(EventLink(expenseId = taxi.id, editionId = "edicao-1", stageId = null))
        assertEquals(90L, EventRules.editionSum(listOf(food), links, listOf(taxi)))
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
        assertEquals(
            localMillis(2025, 2, 28, 9, 0),
            EventRules.shiftInstant(localMillis(2024, 2, 29, 9, 0), EventRecurrence.ANUAL, zone),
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

    @Test
    fun `family spent adds linked notes and each pointed shared expense once`() {
        val stages =
            listOf(
                stage(100),
                stage(50, id = "etapa-2", shared = "aluguel"),
                stage(10, id = "etapa-3", shared = "aluguel"),
            )

        val spent = EventRules.familySpentCents(listOf(expense(2000)), mapOf("aluguel" to 150000L))

        assertEquals(152000L, spent)
        assertEquals(
            152000L,
            EventRules
                .totals(
                    edition(EventEditionStatus.PLANEJANDO),
                    stages,
                    emptyList(),
                    listOf(expense(2000)),
                    mapOf(
                        "aluguel" to 150000L,
                    ),
                ).spentCents,
        )
        assertEquals(0L, EventRules.familySpentCents(emptyList(), emptyMap()))
    }

    @Test
    fun `the notes of other members enter the spent amount once`() {
        val total =
            EventRules.familySpentCents(
                linkedExpenses = listOf(expense(2000)),
                sharedAmountsById = mapOf("aluguel" to 150000L),
                foreignCents = listOf(700L, 0L),
            )

        assertEquals(152700L, total)
    }

    @Test
    fun `a personal stage never points to a family expense`() {
        EventRules.requireStageSharedExpense(EventScope.PESSOAL, null, null, null)
        assertMessage("Etapa pessoal não aponta para despesa da família.") {
            EventRules.requireStageSharedExpense(EventScope.PESSOAL, null, "aluguel", "fam")
        }
    }

    @Test
    fun `a family stage points only to an expense of the same family`() {
        EventRules.requireStageSharedExpense(EventScope.FAMILIA, "fam", null, null)
        EventRules.requireStageSharedExpense(EventScope.FAMILIA, "fam", "aluguel", "fam")
        assertMessage("A despesa não pertence a esta família.") {
            EventRules.requireStageSharedExpense(EventScope.FAMILIA, "fam", "aluguel", "outra")
        }
        assertMessage("A despesa não pertence a esta família.") {
            EventRules.requireStageSharedExpense(EventScope.FAMILIA, "fam", "sumida", null)
        }
    }

    @Test
    fun `only owner or admin closes a family edition and the family detail shows no settlement`() {
        assertTrue(EventRules.canCloseFamilyEdition(FamilyRole.OWNER))
        assertTrue(EventRules.canCloseFamilyEdition(FamilyRole.ADMIN))
        assertFalse(EventRules.canCloseFamilyEdition(FamilyRole.MEMBER))
        assertTrue(EventRules.showsSettlement(EventScope.PESSOAL))
        assertFalse(EventRules.showsSettlement(EventScope.FAMILIA))
        // No evento da família o detalhe lista as notas incluídas com a foto; no pessoal não.
        assertTrue(EventRules.showsIncludedExpenses(EventScope.FAMILIA))
        assertFalse(EventRules.showsIncludedExpenses(EventScope.PESSOAL))
    }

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
        id: String = "etapa-1",
        shared: String? = null,
    ) = EventStage(
        id = id,
        editionId = "edicao-1",
        name = name,
        plannedAmountCents = planned,
        dueAt = dueAt,
        sharedExpenseId = shared,
    )

    private fun contribution(amountCents: Long) =
        EventContribution(
            editionId = "edicao-1",
            amountCents = amountCents,
        )

    private fun limit(
        kind: EventLimitKind,
        amountCents: Long,
        categoryId: String? = null,
    ) = EventLimit(
        editionId = "edicao-1",
        kind = kind,
        amountCents = amountCents,
        categoryId = categoryId,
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
