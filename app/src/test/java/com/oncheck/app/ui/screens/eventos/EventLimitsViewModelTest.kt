package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRecurrence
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

@OptIn(ExperimentalCoroutinesApi::class)
class EventLimitsViewModelTest {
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
            val viewModel = limitsViewModel(repository, series.id)

            assertTrue(viewModel.state.value.isLoading)
            runCurrent()
            assertFalse(viewModel.state.value.isLoading)

            val failing = FakeEventRepository()
            failing.readError = IOException("Não foi possível carregar os limites.")
            val failedSeries = failing.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val failed = limitsViewModel(failing, failedSeries.id)
            runCurrent()
            assertFalse(failed.state.value.isLoading)
            assertEquals("Não foi possível carregar os limites.", failed.state.value.errorMessage)
        }

    @Test
    fun `empty fields do not create a limit`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()

            viewModel.save()
            runCurrent()

            assertTrue(limitsOf(repository, series.id).isEmpty())
            assertTrue(viewModel.state.value.saved)
        }

    @Test
    fun `ceiling and goal can be saved together`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()
            viewModel.onCeilingChange("100,00")
            viewModel.onGoalChange("50,00")

            viewModel.save()
            runCurrent()

            val limits = limitsOf(repository, series.id)
            val ceiling = limits.single { it.kind == EventLimitKind.TETO }
            val goal = limits.single { it.kind == EventLimitKind.META }
            assertEquals(10000L, ceiling.amountCents)
            assertEquals(5000L, goal.amountCents)
            assertEquals(null, ceiling.categoryId)
            assertEquals(null, goal.categoryId)
        }

    @Test
    fun `a comma amount is stored in cents`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()
            viewModel.onCeilingChange("80,50")

            viewModel.save()
            runCurrent()

            assertEquals(8050L, limitsOf(repository, series.id).single().amountCents)
        }

    @Test
    fun `zero is a real ceiling`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()
            viewModel.onCeilingChange("0,00")

            viewModel.save()
            runCurrent()

            val ceiling = limitsOf(repository, series.id).single()
            assertEquals(EventLimitKind.TETO, ceiling.kind)
            assertEquals(0L, ceiling.amountCents)
        }

    @Test
    fun `clearing the ceiling removes the limit and keeps the event`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.saveLimit(edition.id, EventLimitKind.TETO, 10000)
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()
            viewModel.onCeilingChange("")

            viewModel.save()
            runCurrent()

            assertTrue(limitsOf(repository, series.id).isEmpty())
            assertEquals(series.id, repository.observeSeries(series.id).first()?.id)
        }

    @Test
    fun `an invalid amount is refused`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()
            viewModel.onCeilingChange("abc")

            viewModel.save()
            runCurrent()

            assertEquals("Informe o valor do limite.", viewModel.state.value.errorMessage)
            assertTrue(limitsOf(repository, series.id).isEmpty())
        }

    @Test
    fun `a second save while the first is running does not write twice`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            repository.beforeSaveLimit = {
                started.complete(Unit)
                release.await()
            }
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()
            viewModel.onCeilingChange("100,00")

            viewModel.save()
            runCurrent()
            started.await()
            viewModel.save()
            runCurrent()
            release.complete(Unit)
            runCurrent()

            assertEquals(1, repository.saveLimitCalls)
            assertEquals(1, limitsOf(repository, series.id).size)
        }

    @Test
    fun `a closed edition refuses a new limit`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.closeEdition(edition.id)
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()
            viewModel.onCeilingChange("100,00")

            viewModel.save()
            runCurrent()

            assertEquals("Este evento não aceita nota nova.", viewModel.state.value.errorMessage)
            assertTrue(limitsOf(repository, series.id).isEmpty())
            assertEquals(EventEditionStatus.ENCERRADO, repository.observeEdition(edition.id).first()?.status)
        }

    @Test
    fun `a failed save shows a portuguese message`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            repository.saveLimitError = IOException("disk")
            val viewModel = limitsViewModel(repository, series.id)
            runCurrent()
            viewModel.onCeilingChange("100,00")

            viewModel.save()
            runCurrent()

            assertEquals("Não foi possível salvar os limites.", viewModel.state.value.errorMessage)
            assertFalse(viewModel.state.value.saved)
        }

    private fun limitsViewModel(
        repository: FakeEventRepository,
        seriesId: String,
    ) = EventLimitsViewModel(SavedStateHandle(mapOf("seriesId" to seriesId)), repository)

    private suspend fun limitsOf(
        repository: FakeEventRepository,
        seriesId: String,
    ) = repository
        .observeLimits(
            repository
                .observeEditions(seriesId)
                .first()
                .single()
                .id,
        ).first()
}
