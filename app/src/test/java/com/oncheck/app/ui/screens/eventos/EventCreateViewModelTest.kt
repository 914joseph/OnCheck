package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.EventFamilySyncRepository
import com.oncheck.app.testing.FakeEventRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class EventCreateViewModelTest {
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
    fun `an empty name does not create an event`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val viewModel = createViewModel(repository)
            viewModel.onNameChange("   ")

            viewModel.save()
            runCurrent()

            assertEquals("Informe o nome do evento.", viewModel.state.value.errorMessage)
            assertNull(viewModel.state.value.createdSeriesId)
            assertTrue(repository.observePersonalSeries().first().isEmpty())
        }

    @Test
    fun `a name longer than 60 characters is refused`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val viewModel = createViewModel(repository)
            viewModel.onNameChange("a".repeat(61))

            viewModel.save()
            runCurrent()

            assertEquals(
                "O nome do evento deve ter no máximo 60 caracteres.",
                viewModel.state.value.errorMessage,
            )
            assertTrue(repository.observePersonalSeries().first().isEmpty())
        }

    @Test
    fun `an end before the start is refused`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val viewModel = createViewModel(repository)
            val today = LocalDate.now()
            viewModel.onNameChange("Viagem")
            viewModel.onStartsOnChange(today)
            viewModel.onEndsOnChange(today.minusDays(1))

            viewModel.save()
            runCurrent()

            assertEquals(
                "O fim do evento não pode ser antes do começo.",
                viewModel.state.value.errorMessage,
            )
            assertTrue(repository.observePersonalSeries().first().isEmpty())
        }

    @Test
    fun `saving a unique event stores a personal series and a planning edition`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val viewModel = createViewModel(repository)
            val today = LocalDate.now()
            viewModel.onNameChange("  Viagem  ")
            viewModel.onStartsOnChange(today)
            viewModel.onEndsOnChange(today)
            viewModel.onRecurrenceChange(EventRecurrence.UNICA)

            viewModel.save()
            runCurrent()

            val series = repository.observePersonalSeries().first().single()
            assertEquals(viewModel.state.value.createdSeriesId, series.id)
            assertEquals("Viagem", series.name)
            assertEquals(EventScope.PESSOAL, series.scope)
            assertEquals(EventRecurrence.UNICA, series.recurrence)
            val edition = repository.observeEditions(series.id).first().single()
            assertEquals(EventEditionStatus.PLANEJANDO, edition.status)
            assertEquals(today.startOfDayMillis(), edition.startsAt)
            assertEquals(today.endOfDayMillis(), edition.endsAt)
        }

    @Test
    fun `saving a monthly event stores the monthly recurrence`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val viewModel = createViewModel(repository)
            viewModel.onNameChange("Aluguel")
            viewModel.onRecurrenceChange(EventRecurrence.MENSAL)

            viewModel.save()
            runCurrent()

            assertEquals(
                EventRecurrence.MENSAL,
                repository
                    .observePersonalSeries()
                    .first()
                    .single()
                    .recurrence,
            )
        }

    @Test
    fun `saving a yearly event stores the yearly recurrence`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val viewModel = createViewModel(repository)
            viewModel.onNameChange("Formatura")
            viewModel.onRecurrenceChange(EventRecurrence.ANUAL)

            viewModel.save()
            runCurrent()

            assertEquals(
                EventRecurrence.ANUAL,
                repository
                    .observePersonalSeries()
                    .first()
                    .single()
                    .recurrence,
            )
        }

    @Test
    fun `a second save while the first is running does not create another event`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            repository.beforeCreate = {
                started.complete(Unit)
                release.await()
            }
            val viewModel = createViewModel(repository)
            viewModel.onNameChange("Viagem")

            viewModel.save()
            runCurrent()
            started.await()
            assertTrue(viewModel.state.value.isSubmitting)
            viewModel.save()
            runCurrent()
            release.complete(Unit)
            runCurrent()

            assertFalse(viewModel.state.value.isSubmitting)
            assertEquals(1, repository.createCalls)
            assertEquals(1, repository.observePersonalSeries().first().size)
        }

    @Test
    fun `a failed save shows a portuguese message and does not navigate`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.createError = IOException("disk")
            val viewModel = createViewModel(repository)
            viewModel.onNameChange("Viagem")

            viewModel.save()
            runCurrent()

            assertEquals("Não foi possível salvar o evento.", viewModel.state.value.errorMessage)
            assertNull(viewModel.state.value.createdSeriesId)
        }

    @Test
    fun `a family member creates a family series`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.seedActiveMember("fam", "owner")
            val viewModel =
                createViewModel(
                    repository,
                    familyId = "fam",
                    session = FakeSessionManager(authenticatedSession("owner")),
                )
            viewModel.onNameChange("Churrasco")

            viewModel.save()
            runCurrent()

            val series = repository.observeFamilySeries("fam").first().single()
            assertEquals("Churrasco", series.name)
            assertEquals(EventScope.FAMILIA, series.scope)
            assertTrue(repository.observePersonalSeries().first().isEmpty())
        }

    @Test
    fun `a guest cannot create a family event`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val viewModel =
                createViewModel(
                    repository,
                    familyId = "fam",
                    session = FakeSessionManager(Session.Guest),
                )
            viewModel.onNameChange("Churrasco")

            viewModel.save()
            runCurrent()

            assertEquals(
                "Só um membro da família pode criar este evento.",
                viewModel.state.value.errorMessage,
            )
            assertTrue(repository.observeFamilySeries("fam").first().isEmpty())
        }

    private fun createViewModel(
        repository: FakeEventRepository,
        familyId: String = "",
        session: FakeSessionManager = FakeSessionManager(),
    ) = EventCreateViewModel(
        SavedStateHandle(mapOf("familyId" to familyId)),
        repository,
        session,
        EventFamilySyncRepository.None,
    )
}
