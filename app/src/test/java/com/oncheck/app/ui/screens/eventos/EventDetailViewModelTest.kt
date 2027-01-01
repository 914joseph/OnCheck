package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventExpenseSnapshot
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventSeries
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.EventExpensePhotoRepository
import com.oncheck.app.domain.repository.EventFamilySyncRepository
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.testing.FakeEventExpensePhotoRepository
import com.oncheck.app.testing.FakeEventRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.FakeSharedExpenseRepository
import com.oncheck.app.testing.authenticatedSession
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class EventDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `uiState starts loading before the detail arrives`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = detailViewModel(repository, series.id)

            assertEquals(UiState.Loading, viewModel.uiState.value)
            val content = collectContent(viewModel)
            assertEquals("Viagem", content.name)
        }

    @Test
    fun `a new event shows zero planned, raised and spent`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertEquals("Viagem", content.name)
            assertEquals(EventEditionStatus.PLANEJANDO, content.status)
            assertEquals(0L, content.plannedCents)
            assertEquals(0L, content.raisedCents)
            assertEquals(0L, content.spentCents)
            assertEquals(0L, content.sumCents)
            assertEquals(0L, content.differenceCents)
            assertTrue(content.stages.isEmpty())
            assertTrue(content.canCloseOrCancel)
            assertTrue(content.canEditStages)
            assertTrue(content.canEditLimits)
            assertEquals(null, content.ceilingCents)
            assertEquals(null, content.goalCents)
            assertTrue(content.categoryLimits.isEmpty())
            assertTrue(content.ceilingWarnings.isEmpty())
            assertTrue(content.contributions.isEmpty())
            assertTrue(content.canAddContribution)
            assertFalse(content.canOpenNextEdition)
            assertFalse(content.refusesNewExpense)
        }

    @Test
    fun `the detail shows ceiling, goal and a category ceiling together`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.saveLimit(edition.id, EventLimitKind.TETO, 10000)
            repository.saveLimit(edition.id, EventLimitKind.META, 5000)
            repository.saveLimit(edition.id, EventLimitKind.TETO, 3000, categoryId = "ALIMENTACAO")
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertEquals(10000L, content.ceilingCents)
            assertEquals(5000L, content.goalCents)
            assertEquals("Alimentação", content.categoryLimits.single().categoryLabel)
            assertEquals(
                3000L,
                content.categoryLimits
                    .single()
                    .limit.amountCents,
            )
        }

    @Test
    fun `removing a category ceiling keeps the event`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            val limit = repository.saveLimit(edition.id, EventLimitKind.TETO, 3000, categoryId = "ALIMENTACAO")
            val viewModel = detailViewModel(repository, series.id)
            collectContent(viewModel)

            viewModel.deleteLimit(limit.id)
            runCurrent()
            val content = collectContent(viewModel)

            assertTrue(content.categoryLimits.isEmpty())
            assertEquals(series.id, repository.observeSeries(series.id).first()?.id)
        }

    @Test
    fun `without a ceiling the detail shows no warning`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.seedExpense(
                Expense(
                    id = "despesa-1",
                    merchantName = "Padaria",
                    amountCents = 15000L,
                    date = 12L,
                    category = ExpenseCategory.ALIMENTACAO,
                ),
            )
            repository.linkExpense("despesa-1", edition.id)
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertTrue(content.ceilingWarnings.isEmpty())
        }

    @Test
    fun `going over the ceiling shows how much passed`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.saveLimit(edition.id, EventLimitKind.TETO, 10000)
            repository.seedExpense(
                Expense(
                    id = "despesa-1",
                    merchantName = "Padaria",
                    amountCents = 15000L,
                    date = 12L,
                    category = ExpenseCategory.ALIMENTACAO,
                ),
            )
            repository.linkExpense("despesa-1", edition.id)
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertEquals(1, content.ceilingWarnings.size)
            assertEquals(null, content.ceilingWarnings.single().categoryId)
            assertEquals(5000L, content.ceilingWarnings.single().overageCents)
        }

    @Test
    fun `a contribution appears on the detail and raises the collected amount`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.saveContribution(
                EventContribution(
                    editionId = edition.id,
                    amountCents = 2000L,
                ),
            )
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertEquals(2000L, content.raisedCents)
            assertEquals(2000L, content.contributions.single().amountCents)
        }

    @Test
    fun `an in progress edition shows that status`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.seedEdition(edition.copy(status = EventEditionStatus.EM_ANDAMENTO))
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertEquals(EventEditionStatus.EM_ANDAMENTO, content.status)
            assertTrue(content.canCloseOrCancel)
        }

    @Test
    fun `closing freezes the totals and refuses a new expense`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.saveStage(
                EventStage(
                    editionId = edition.id,
                    name = "Hotel",
                    plannedAmountCents = 1500L,
                    dueAt = 15L,
                ),
            )
            val viewModel = detailViewModel(repository, series.id)
            collectContent(viewModel)

            viewModel.closeEdition()
            runCurrent()
            val content = collectContent(viewModel)

            assertEquals(EventEditionStatus.ENCERRADO, content.status)
            assertEquals(1500L, content.plannedCents)
            assertEquals(0L, content.raisedCents)
            assertEquals(0L, content.spentCents)
            assertFalse(content.canCloseOrCancel)
            assertFalse(content.canEditStages)
            assertFalse(content.canEditLimits)
            assertFalse(content.canAddContribution)
            assertFalse(content.canOpenNextEdition)
            assertTrue(content.refusesNewExpense)
        }

    @Test
    fun `a closed monthly edition can open the next one`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val startsAt = localMillis(2026, 1, 1, 0, 0)
            val endsAt = localMillis(2026, 1, 31, 23, 0)
            val dueAt = localMillis(2026, 1, 10, 12, 0)
            val series = repository.createPersonalSeries("Aluguel", EventRecurrence.MENSAL, startsAt, endsAt)
            val edition = repository.observeEditions(series.id).first().single()
            repository.saveStage(
                EventStage(
                    editionId = edition.id,
                    name = "Aluguel",
                    plannedAmountCents = 90000L,
                    dueAt = dueAt,
                ),
            )
            repository.seedExpense(
                Expense(
                    id = "despesa-1",
                    merchantName = "Imobiliaria",
                    amountCents = 90000L,
                    date = dueAt,
                    category = ExpenseCategory.ALIMENTACAO,
                ),
            )
            repository.linkExpense("despesa-1", edition.id)
            val viewModel = detailViewModel(repository, series.id)
            collectContent(viewModel)

            viewModel.closeEdition()
            runCurrent()
            val closed = collectContent(viewModel)

            assertEquals(EventEditionStatus.ENCERRADO, closed.status)
            assertEquals(90000L, closed.plannedCents)
            assertEquals(0L, closed.raisedCents)
            assertEquals(90000L, closed.spentCents)
            assertTrue(closed.canOpenNextEdition)
            assertFalse(closed.canCloseOrCancel)

            viewModel.openNextEdition()
            runCurrent()
            val next = collectContent(viewModel)

            assertEquals(EventEditionStatus.PLANEJANDO, next.status)
            assertEquals(EventRules.shiftInstant(startsAt, EventRecurrence.MENSAL), next.startsAt)
            assertEquals(EventRules.shiftInstant(endsAt, EventRecurrence.MENSAL), next.endsAt)
            assertEquals(90000L, next.plannedCents)
            assertEquals(0L, next.raisedCents)
            assertEquals(0L, next.spentCents)
            assertEquals(
                "Aluguel",
                next.stages
                    .single()
                    .stage.name,
            )
            assertEquals(
                EventRules.shiftInstant(dueAt, EventRecurrence.MENSAL),
                next.stages
                    .single()
                    .stage.dueAt,
            )
            assertEquals(null, next.stages.single().noteCents)
            assertFalse(next.canOpenNextEdition)
            assertTrue(next.canCloseOrCancel)
            assertEquals(2, repository.observeEditions(series.id).first().size)
            assertEquals(
                EventEditionStatus.ENCERRADO,
                repository.observeEdition(edition.id).first()?.status,
            )
            assertEquals(90000L, repository.getTotals(edition.id).spentCents)
        }

    @Test
    fun `a cancelled monthly edition cannot open the next one`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Aluguel", EventRecurrence.MENSAL, 10L, 20L)
            val viewModel = detailViewModel(repository, series.id)
            collectContent(viewModel)

            viewModel.cancelEdition()
            runCurrent()
            val content = collectContent(viewModel)

            assertEquals(EventEditionStatus.CANCELADO, content.status)
            assertFalse(content.canOpenNextEdition)
            assertTrue(content.refusesNewExpense)
        }

    @Test
    fun `cancelling keeps the history and refuses a new expense`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = detailViewModel(repository, series.id)
            collectContent(viewModel)

            viewModel.cancelEdition()
            runCurrent()
            val content = collectContent(viewModel)

            assertEquals("Viagem", content.name)
            assertEquals(10L, content.startsAt)
            assertEquals(20L, content.endsAt)
            assertEquals(EventEditionStatus.CANCELADO, content.status)
            assertEquals(0L, content.plannedCents)
            assertFalse(content.canCloseOrCancel)
            assertFalse(content.canEditStages)
            assertFalse(content.canEditLimits)
            assertFalse(content.canAddContribution)
            assertFalse(content.canOpenNextEdition)
            assertTrue(content.refusesNewExpense)
            assertEquals(
                series.id,
                repository
                    .observePersonalSeries()
                    .first()
                    .single()
                    .id,
            )
        }

    @Test
    fun `the detail lists stages and deleting one keeps the linked expense`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            val stage =
                EventStage(
                    editionId = edition.id,
                    name = "Buffet",
                    plannedAmountCents = 5000L,
                    dueAt = 15L,
                )
            repository.saveStage(stage)
            repository.seedExpense(
                Expense(
                    id = "despesa-1",
                    merchantName = "Buffet",
                    amountCents = 4800L,
                    date = 12L,
                    category =
                        ExpenseCategory(
                            id = "ALIMENTACAO",
                            label = "Alimentação",
                            isDefault = true,
                        ),
                ),
            )
            repository.linkExpense("despesa-1", edition.id, stage.id)
            val viewModel = detailViewModel(repository, series.id)
            val listed = collectContent(viewModel)
            val listedStage = listed.stages.single().stage
            assertEquals("Buffet", listedStage.name)

            viewModel.deleteStage(stage.id)
            runCurrent()
            val content = collectContent(viewModel)

            assertTrue(content.stages.isEmpty())
            assertEquals(
                edition.id,
                repository
                    .observeLinks(edition.id)
                    .first()
                    .single()
                    .editionId,
            )
            assertEquals(
                null,
                repository
                    .observeLinks(edition.id)
                    .first()
                    .single()
                    .stageId,
            )
        }

    @Test
    fun `a stage without a note enters the sum by the planned amount`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.saveStage(
                EventStage(
                    editionId = edition.id,
                    name = "Buffet",
                    plannedAmountCents = 5000L,
                    dueAt = 15L,
                ),
            )
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertEquals(5000L, content.plannedCents)
            assertEquals(5000L, content.sumCents)
            assertEquals(0L, content.spentCents)
            assertEquals(0L, content.differenceCents)
            assertEquals(null, content.stages.single().noteCents)
        }

    @Test
    fun `a stage with a note enters the sum by the note amount`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            val hotel =
                EventStage(
                    editionId = edition.id,
                    name = "Hotel",
                    plannedAmountCents = 10000L,
                    dueAt = 15L,
                )
            val food =
                EventStage(
                    editionId = edition.id,
                    name = "Comida",
                    plannedAmountCents = 5000L,
                    dueAt = 16L,
                )
            repository.saveStage(hotel)
            repository.saveStage(food)
            repository.seedExpense(
                Expense(
                    id = "despesa-1",
                    merchantName = "Hotel",
                    amountCents = 7000L,
                    date = 12L,
                    category =
                        ExpenseCategory(
                            id = "ALIMENTACAO",
                            label = "Alimentação",
                            isDefault = true,
                        ),
                ),
            )
            repository.linkExpense("despesa-1", edition.id, hotel.id)
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertEquals(15000L, content.plannedCents)
            assertEquals(7000L, content.spentCents)
            assertEquals(12000L, content.sumCents)
            assertTrue(content.sumCents != 15000L)
            assertEquals(-3000L, content.differenceCents)
            val hotelRow = content.stages.first { it.stage.id == hotel.id }
            assertEquals(7000L, hotelRow.noteCents)
            assertEquals(-3000L, hotelRow.differenceCents)
        }

    @Test
    fun `a missing series shows that the event was not found`() =
        runTest(dispatcher) {
            val viewModel = detailViewModel(FakeEventRepository(), "missing")
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state is UiState.Error)
            assertEquals("Evento não encontrado.", (state as UiState.Error).message)
        }

    @Test
    fun `a read failure becomes an error in portuguese`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.readError = IOException()
            val viewModel = detailViewModel(repository, "series-1")
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state is UiState.Error)
            assertEquals("Não foi possível carregar o evento.", (state as UiState.Error).message)
        }

    @Test
    fun `an active member opens the family event and publishes it`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.seedActiveMember("fam", "owner")
            val series = familySeries(repository, "owner")
            val sync = RecordingSync()
            val viewModel =
                detailViewModel(
                    repository,
                    series.id,
                    FakeSessionManager(authenticatedSession("owner")),
                    sync,
                )

            val content = collectContent(viewModel)

            assertEquals(EventScope.FAMILIA, content.scope)
            assertTrue(content.canCloseOrCancel)
            assertEquals(listOf("fam" to "owner"), sync.calls)
        }

    @Test
    fun `a plain member sees the closed family event without reopening it`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.seedActiveMember("fam", "member", role = FamilyRole.MEMBER)
            val series = familySeries(repository, "member", recurrence = EventRecurrence.MENSAL)
            val edition = repository.observeEditions(series.id).first().single()
            repository.seedEdition(edition.copy(status = EventEditionStatus.ENCERRADO))
            val viewModel =
                detailViewModel(
                    repository,
                    series.id,
                    FakeSessionManager(authenticatedSession("member")),
                )

            val content = collectContent(viewModel)

            assertTrue(content.refusesNewExpense)
            assertFalse(content.canCloseOrCancel)
            assertFalse(content.canOpenNextEdition)
        }

    @Test
    fun `someone outside the family does not see the family event`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.seedActiveMember("fam", "owner")
            val series = familySeries(repository, "owner")
            val outsider =
                detailViewModel(repository, series.id, FakeSessionManager(authenticatedSession("other")))
            val guest = detailViewModel(repository, series.id, FakeSessionManager(Session.Guest))
            backgroundScope.launch { outsider.uiState.collect {} }
            backgroundScope.launch { guest.uiState.collect {} }
            runCurrent()

            assertEquals("Evento não encontrado.", (outsider.uiState.value as UiState.Error).message)
            assertEquals("Evento não encontrado.", (guest.uiState.value as UiState.Error).message)
        }

    @Test
    fun `the family detail lists the included notes with the photo of each one`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.seedActiveMember("fam", "owner")
            val series = familySeries(repository, "owner")
            val edition = repository.observeEditions(series.id).first().single()
            repository.seedExpense(
                Expense(
                    id = "minha",
                    merchantName = "Padaria",
                    amountCents = 1250,
                    date = 20L,
                    category = ExpenseCategory.ALIMENTACAO,
                    receiptPhotoPath = "/data/receipts/minha.jpg",
                ),
            )
            repository.linkExpense("minha", edition.id, actorUserId = "owner")
            val photos = FakeEventExpensePhotoRepository()
            photos.seedForeign(
                edition.id,
                EventExpenseSnapshot("dele", edition.id, "Mercado", 4800, date = 10L, photoPath = "fam/dele.jpg"),
                EventExpenseSnapshot("sem-foto", edition.id, "Feira", 300, date = 30L),
            )
            photos.downloadedPhotos["dele"] = "/data/event-receipts/dele.jpg"
            repository.seedForeignCents(edition.id, 4800, 300)
            val viewModel =
                detailViewModel(
                    repository,
                    series.id,
                    FakeSessionManager(authenticatedSession("owner")),
                    photos = photos,
                )

            val content = collectContent(viewModel)

            assertTrue(content.showsIncludedExpenses)
            assertEquals(
                listOf("Feira", "Padaria", "Mercado"),
                content.includedExpenses.map { it.merchantName },
            )
            assertEquals(
                listOf(null, "/data/receipts/minha.jpg", "/data/event-receipts/dele.jpg"),
                content.includedExpenses.map { it.photoPath },
            )
            assertEquals(6350L, content.spentCents)
            assertEquals(listOf("dele"), photos.downloads.map { it.expenseId })
        }

    @Test
    fun `a personal event does not list included notes`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.seedExpense(
                Expense(
                    id = "nota",
                    merchantName = "Padaria",
                    amountCents = 1250,
                    date = 20L,
                    category = ExpenseCategory.ALIMENTACAO,
                ),
            )
            repository.linkExpense("nota", edition.id)
            val viewModel = detailViewModel(repository, series.id)

            val content = collectContent(viewModel)

            assertFalse(content.showsIncludedExpenses)
            assertTrue(content.includedExpenses.isEmpty())
        }

    private suspend fun familySeries(
        repository: FakeEventRepository,
        userId: String,
        recurrence: EventRecurrence = EventRecurrence.UNICA,
    ): EventSeries = repository.createFamilySeries("fam", userId, "Churrasco", recurrence, 10L, 20L)

    private class RecordingSync : EventFamilySyncRepository {
        val calls = mutableListOf<Pair<String, String>>()

        override suspend fun syncFamily(
            familyId: String,
            actorUserId: String,
        ) {
            calls += familyId to actorUserId
        }
    }

    private fun detailViewModel(
        repository: FakeEventRepository,
        seriesId: String,
        session: FakeSessionManager = FakeSessionManager(),
        familySync: EventFamilySyncRepository = EventFamilySyncRepository.None,
        photos: EventExpensePhotoRepository = EventExpensePhotoRepository.None,
    ) = EventDetailViewModel(
        SavedStateHandle(mapOf("seriesId" to seriesId)),
        repository,
        FakeCategoriesRepository(),
        FakeSharedExpenseRepository(),
        session,
        familySync,
        photos,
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
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    private fun TestScope.collectContent(viewModel: EventDetailViewModel): EventDetailContent {
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val state = viewModel.uiState.value
        assertTrue("estado=$state", state is UiState.Success)
        return (state as UiState.Success).data
    }

    private class FakeCategoriesRepository : ExpenseRepository {
        override fun observeExpenses(): Flow<List<Expense>> = MutableStateFlow(emptyList())

        override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> = MutableStateFlow(emptyList())

        override fun observeExpense(id: String): Flow<Expense?> = MutableStateFlow(null)

        override fun observeCategories(): Flow<List<ExpenseCategory>> =
            MutableStateFlow(ExpenseCategory.DEFAULT_CATEGORIES)

        override suspend fun getExpense(id: String): Expense? = null

        override suspend fun saveExpense(expense: Expense) = error("não usado no teste")

        override suspend fun updateExpense(expense: Expense) = error("não usado no teste")

        override suspend fun deleteExpense(id: String) = error("não usado no teste")

        override suspend fun deleteExpenses(ids: Collection<String>) = error("não usado no teste")

        override suspend fun restoreExpense(id: String) = error("não usado no teste")

        override suspend fun restoreExpenses(ids: Collection<String>) = error("não usado no teste")

        override suspend fun updateReceiptPhoto(
            id: String,
            path: String,
        ) = error("não usado no teste")

        override fun observeTrashed(): Flow<List<TrashedExpense>> = MutableStateFlow(emptyList())

        override suspend fun purgeExpenses(
            ids: Collection<String>,
            scheduleSync: Boolean,
        ) = error("não usado no teste")

        override suspend fun purgeExpired(
            now: Long,
            scheduleSync: Boolean,
        ) = error("não usado no teste")

        override suspend fun addCategory(label: String) = error("não usado no teste")

        override suspend fun updateCategory(
            id: String,
            label: String,
        ) = error("não usado no teste")

        override suspend fun deleteCategory(id: String) = error("não usado no teste")
    }
}
