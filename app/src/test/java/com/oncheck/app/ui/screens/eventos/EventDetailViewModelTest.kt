package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.testing.FakeEventRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
            assertTrue(content.stages.isEmpty())
            assertTrue(content.canCloseOrCancel)
            assertTrue(content.canEditStages)
            assertFalse(content.refusesNewExpense)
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
            assertEquals("Buffet", listed.stages.single().name)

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

    private fun detailViewModel(
        repository: FakeEventRepository,
        seriesId: String,
    ) = EventDetailViewModel(SavedStateHandle(mapOf("seriesId" to seriesId)), repository)

    private fun TestScope.collectContent(viewModel: EventDetailViewModel): EventDetailContent {
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val state = viewModel.uiState.value
        assertTrue("estado=$state", state is UiState.Success)
        return (state as UiState.Success).data
    }
}
