package com.oncheck.app.ui.screens.eventos

import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.testing.FakeEventRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class EventListViewModelTest {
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
    fun `uiState starts loading before the list arrives`() =
        runTest(dispatcher) {
            val viewModel = EventListViewModel(FakeEventRepository())

            assertEquals(UiState.Loading, viewModel.uiState.value)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()
            assertTrue(viewModel.uiState.value is UiState.Success)
        }

    @Test
    fun `an empty list is success, not an error`() =
        runTest(dispatcher) {
            val viewModel = EventListViewModel(FakeEventRepository())
            val items = collectItems(viewModel)

            assertTrue(items.isEmpty())
        }

    @Test
    fun `the list shows personal events with interval and status`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            repository.createPersonalSeries("Aluguel", EventRecurrence.MENSAL, 30L, 40L)
            val viewModel = EventListViewModel(repository)

            val items = collectItems(viewModel)

            assertEquals(listOf("Aluguel", "Viagem"), items.map { it.name })
            assertEquals(EventEditionStatus.PLANEJANDO, items.first().status)
            assertEquals(30L, items.first().startsAt)
            assertEquals(40L, items.first().endsAt)
        }

    @Test
    fun `a read failure becomes an error in portuguese`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            repository.readError = IOException()
            val viewModel = EventListViewModel(repository)
            backgroundScope.launch { viewModel.uiState.collect {} }
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state is UiState.Error)
            assertEquals("Não foi possível carregar os eventos.", (state as UiState.Error).message)
        }

    private fun TestScope.collectItems(viewModel: EventListViewModel): List<EventListItem> {
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val state = viewModel.uiState.value
        assertTrue(state is UiState.Success)
        return (state as UiState.Success).data
    }
}
