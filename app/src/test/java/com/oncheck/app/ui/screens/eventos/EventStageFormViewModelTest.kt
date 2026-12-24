package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.EventStageStatus
import com.oncheck.app.testing.FakeEventRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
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
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class EventStageFormViewModelTest {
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
    fun `loading starts true then finishes and a read failure fills the message`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = createViewModel(repository, series.id)

            assertTrue(viewModel.state.value.isLoading)
            runCurrent()
            assertFalse(viewModel.state.value.isLoading)

            val failing = FakeEventRepository()
            failing.readError = IOException("Não foi possível carregar a etapa.")
            val failedSeries = failing.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val failed = createViewModel(failing, failedSeries.id)
            runCurrent()
            assertFalse(failed.state.value.isLoading)
            assertEquals("Não foi possível carregar a etapa.", failed.state.value.errorMessage)
        }

    @Test
    fun `an empty name does not create a stage`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = createViewModel(repository, series.id)
            runCurrent()
            viewModel.onNameChange("   ")
            viewModel.onAmountChange("50,00")
            viewModel.onDueOnChange(LocalDate.now())

            viewModel.save()
            runCurrent()

            assertEquals("Informe o nome da etapa.", viewModel.state.value.errorMessage)
            assertTrue(stagesOf(repository, series.id).isEmpty())
        }

    @Test
    fun `a name longer than 60 characters is refused`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = createViewModel(repository, series.id)
            runCurrent()
            viewModel.onNameChange("a".repeat(61))
            viewModel.onAmountChange("50,00")
            viewModel.onDueOnChange(LocalDate.now())

            viewModel.save()
            runCurrent()

            assertEquals(
                "O nome da etapa deve ter no máximo 60 caracteres.",
                viewModel.state.value.errorMessage,
            )
            assertTrue(stagesOf(repository, series.id).isEmpty())
        }

    @Test
    fun `an empty amount does not create a stage`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = createViewModel(repository, series.id)
            runCurrent()
            viewModel.onNameChange("Buffet")
            viewModel.onDueOnChange(LocalDate.now())

            viewModel.save()
            runCurrent()

            assertEquals("Informe o valor previsto da etapa.", viewModel.state.value.errorMessage)
            assertTrue(stagesOf(repository, series.id).isEmpty())
        }

    @Test
    fun `a missing due date does not create a stage`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = createViewModel(repository, series.id)
            runCurrent()
            viewModel.onNameChange("Buffet")
            viewModel.onAmountChange("50,00")

            viewModel.save()
            runCurrent()

            assertEquals("Informe o prazo da etapa.", viewModel.state.value.errorMessage)
            assertTrue(stagesOf(repository, series.id).isEmpty())
        }

    @Test
    fun `saving with a comma amount stores cents and planned status`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = createViewModel(repository, series.id)
            runCurrent()
            val due = LocalDate.now()
            viewModel.onNameChange("  Buffet  ")
            viewModel.onAmountChange("50,00")
            viewModel.onDueOnChange(due)

            viewModel.save()
            runCurrent()

            val stage = stagesOf(repository, series.id).single()
            assertEquals("Buffet", stage.name)
            assertEquals(5000L, stage.plannedAmountCents)
            assertEquals(due.endOfDayMillis(), stage.dueAt)
            assertEquals(EventStageStatus.PLANEJADA, stage.status)
            assertTrue(viewModel.state.value.saved)
        }

    @Test
    fun `editing can move the status to paid`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            val stage =
                EventStage(
                    editionId = edition.id,
                    name = "Buffet",
                    plannedAmountCents = 5000,
                    dueAt = LocalDate.now().endOfDayMillis(),
                )
            repository.saveStage(stage)
            val viewModel = editViewModel(repository, series.id, stage.id)
            runCurrent()

            viewModel.onStatusChange(EventStageStatus.PAGA)
            viewModel.save()
            runCurrent()

            assertEquals(EventStageStatus.PAGA, stagesOf(repository, series.id).single().status)
            assertTrue(viewModel.state.value.saved)
        }

    @Test
    fun `a second save while the first is running does not create another stage`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            repository.beforeSaveStage = {
                started.complete(Unit)
                release.await()
            }
            val viewModel = createViewModel(repository, series.id)
            runCurrent()
            viewModel.onNameChange("Buffet")
            viewModel.onAmountChange("50,00")
            viewModel.onDueOnChange(LocalDate.now())

            viewModel.save()
            runCurrent()
            started.await()
            viewModel.save()
            runCurrent()
            release.complete(Unit)
            runCurrent()

            assertEquals(1, repository.saveStageCalls)
            assertEquals(1, stagesOf(repository, series.id).size)
        }

    @Test
    fun `a closed edition refuses a new stage`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.closeEdition(edition.id)
            val viewModel = createViewModel(repository, series.id)
            runCurrent()
            viewModel.onNameChange("Buffet")
            viewModel.onAmountChange("50,00")
            viewModel.onDueOnChange(LocalDate.now())

            viewModel.save()
            runCurrent()

            assertEquals("Este evento não aceita nota nova.", viewModel.state.value.errorMessage)
            assertTrue(stagesOf(repository, series.id).isEmpty())
            assertEquals(EventEditionStatus.ENCERRADO, repository.observeEdition(edition.id).first()?.status)
        }

    @Test
    fun `a failed save shows a portuguese message`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            repository.saveStageError = IOException("disk")
            val viewModel = createViewModel(repository, series.id)
            runCurrent()
            viewModel.onNameChange("Buffet")
            viewModel.onAmountChange("50,00")
            viewModel.onDueOnChange(LocalDate.now())

            viewModel.save()
            runCurrent()

            assertEquals("Não foi possível salvar a etapa.", viewModel.state.value.errorMessage)
            assertFalse(viewModel.state.value.saved)
        }

    private fun createViewModel(
        repository: FakeEventRepository,
        seriesId: String,
    ) = EventStageFormViewModel(SavedStateHandle(mapOf("seriesId" to seriesId)), repository)

    private fun editViewModel(
        repository: FakeEventRepository,
        seriesId: String,
        stageId: String,
    ) = EventStageFormViewModel(
        SavedStateHandle(mapOf("seriesId" to seriesId, "stageId" to stageId)),
        repository,
    )

    private suspend fun stagesOf(
        repository: FakeEventRepository,
        seriesId: String,
    ): List<EventStage> {
        val edition = repository.observeEditions(seriesId).first().single()
        return repository.observeStages(edition.id).first()
    }
}
