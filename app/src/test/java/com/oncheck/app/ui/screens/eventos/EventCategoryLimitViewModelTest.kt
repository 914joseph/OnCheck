package com.oncheck.app.ui.screens.eventos

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.testing.FakeEventRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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

@OptIn(ExperimentalCoroutinesApi::class)
class EventCategoryLimitViewModelTest {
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
            val events = FakeEventRepository()
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = categoryViewModel(events, series.id)

            assertTrue(viewModel.state.value.isLoading)
            runCurrent()
            assertFalse(viewModel.state.value.isLoading)

            val failing = FakeEventRepository()
            failing.readError = java.io.IOException("Não foi possível carregar as categorias.")
            val failedSeries = failing.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val failed = categoryViewModel(failing, failedSeries.id)
            runCurrent()
            assertFalse(failed.state.value.isLoading)
            assertEquals("Não foi possível carregar as categorias.", failed.state.value.errorMessage)
        }

    @Test
    fun `a category ceiling is stored with the category id`() =
        runTest(dispatcher) {
            val events = FakeEventRepository()
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = categoryViewModel(events, series.id)
            runCurrent()
            viewModel.onCategoryChange(ExpenseCategory.ALIMENTACAO.id)
            viewModel.onAmountChange("30,00")

            viewModel.save()
            runCurrent()

            val limit = limitsOf(events, series.id).single()
            assertEquals(EventLimitKind.TETO, limit.kind)
            assertEquals(3000L, limit.amountCents)
            assertEquals("ALIMENTACAO", limit.categoryId)
            assertTrue(viewModel.state.value.saved)
        }

    @Test
    fun `a second ceiling for the same category is refused`() =
        runTest(dispatcher) {
            val events = FakeEventRepository()
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = events.observeEditions(series.id).first().single()
            events.saveLimit(edition.id, EventLimitKind.TETO, 3000, categoryId = "ALIMENTACAO")
            val viewModel = categoryViewModel(events, series.id)
            runCurrent()
            viewModel.onCategoryChange(ExpenseCategory.ALIMENTACAO.id)
            viewModel.onAmountChange("40,00")

            viewModel.save()
            runCurrent()

            assertEquals(
                "Já existe um limite deste tipo neste evento.",
                viewModel.state.value.errorMessage,
            )
            assertEquals(1, limitsOf(events, series.id).size)
        }

    @Test
    fun `an empty amount is refused`() =
        runTest(dispatcher) {
            val events = FakeEventRepository()
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = categoryViewModel(events, series.id)
            runCurrent()
            viewModel.onCategoryChange(ExpenseCategory.ALIMENTACAO.id)

            viewModel.save()
            runCurrent()

            assertEquals("Informe o valor do limite.", viewModel.state.value.errorMessage)
            assertTrue(limitsOf(events, series.id).isEmpty())
        }

    private fun categoryViewModel(
        events: FakeEventRepository,
        seriesId: String,
    ) = EventCategoryLimitViewModel(
        SavedStateHandle(mapOf("seriesId" to seriesId)),
        events,
        FakeCategoriesRepository(),
    )

    private suspend fun limitsOf(
        events: FakeEventRepository,
        seriesId: String,
    ) = events
        .observeLimits(
            events
                .observeEditions(seriesId)
                .first()
                .single()
                .id,
        ).first()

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
