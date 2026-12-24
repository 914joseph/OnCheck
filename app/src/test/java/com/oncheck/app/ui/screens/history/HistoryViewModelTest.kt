package com.oncheck.app.ui.screens.history

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseHistoryItem
import com.oncheck.app.domain.model.ExpensePeriod
import com.oncheck.app.domain.model.ExpenseSort
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.CsvWriter
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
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
    fun `uiState starts loading then shows history and a read failure becomes an error`() =
        runTest(dispatcher) {
            val expense =
                Expense(
                    id = "1",
                    merchantName = "Padaria",
                    amountCents = 1_250,
                    date = 1_000,
                    category = ExpenseCategory.ALIMENTACAO,
                )
            val viewModel = HistoryViewModel(FakeExpenseRepository(initialExpenses = listOf(expense)), FakeCsvWriter())

            assertEquals(UiState.Loading, viewModel.uiState.value)
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()

            val success = viewModel.uiState.value as UiState.Success
            assertEquals(
                listOf("Padaria"),
                success.data.mapNotNull { (it as? ExpenseHistoryItem.ExpenseItem)?.expense?.merchantName },
            )

            val failing =
                HistoryViewModel(
                    FakeExpenseRepository(
                        observeError = IllegalStateException("Não foi possível carregar o histórico."),
                    ),
                    FakeCsvWriter(),
                )
            backgroundScope.launch { failing.uiState.collect { } }
            runCurrent()
            val error = failing.uiState.value as UiState.Error
            assertEquals("Não foi possível carregar o histórico.", error.message)
        }

    @Test
    fun `search waits for debounce and only queries the last term`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository()
            val viewModel = HistoryViewModel(repository, FakeCsvWriter())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { }
            }
            runCurrent()

            assertEquals(listOf(""), repository.filters.map { it.query })

            viewModel.updateSearchQuery("m")
            advanceTimeBy(100)
            viewModel.updateSearchQuery("me")
            advanceTimeBy(100)
            viewModel.updateSearchQuery("mer")
            advanceTimeBy(299)

            assertEquals(listOf(""), repository.filters.map { it.query })

            advanceTimeBy(1)
            runCurrent()

            assertEquals("mer", repository.filters.last().query)
            assertTrue(repository.cancellations >= 1)
        }

    @Test
    fun `category filter combines with the current search and clearing search is immediate`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository()
            val viewModel = HistoryViewModel(repository, FakeCsvWriter())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { }
            }
            runCurrent()

            viewModel.updateSearchQuery("mercado")
            advanceTimeBy(300)
            runCurrent()
            viewModel.selectCategory(ExpenseCategory.TRANSPORTE)
            runCurrent()

            assertEquals("mercado", repository.filters.last().query)
            assertEquals(ExpenseCategory.TRANSPORTE.id, repository.filters.last().categoryId)

            viewModel.clearSearch()
            runCurrent()

            assertEquals("", repository.filters.last().query)
            assertEquals(ExpenseCategory.TRANSPORTE.id, repository.filters.last().categoryId)
        }

    @Test
    fun `period and sort combine with the current search`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository()
            val viewModel = HistoryViewModel(repository, FakeCsvWriter())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { }
            }
            runCurrent()

            viewModel.updateSearchQuery("mercado")
            advanceTimeBy(300)
            runCurrent()

            val month = YearMonth.of(2026, 2)
            viewModel.selectMonth(month)
            runCurrent()

            assertEquals(ExpensePeriod.Month(month), repository.filters.last().period)
            assertEquals("mercado", repository.filters.last().query)

            val start = LocalDate.of(2026, 2, 1)
            val end = LocalDate.of(2026, 2, 28)
            viewModel.selectDateRange(start, end)
            runCurrent()

            assertEquals(ExpensePeriod.DateRange(start, end), repository.filters.last().period)

            viewModel.setSort(ExpenseSort.AMOUNT_DESC)
            runCurrent()

            assertEquals(ExpenseSort.AMOUNT_DESC, repository.filters.last().sort)

            viewModel.clearPeriod()
            runCurrent()

            assertNull(repository.filters.last().period)

            viewModel.clearAllFilters()
            runCurrent()

            assertEquals("", repository.filters.last().query)
            assertNull(repository.filters.last().categoryId)
            assertNull(repository.filters.last().period)
            assertEquals(ExpenseSort.DATE_DESC, repository.filters.last().sort)
        }

    @Test
    fun `filter state updates query immediately and ignores blank queries in active filters`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository()
            val viewModel = HistoryViewModel(repository, FakeCsvWriter())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.filterState.collect { }
            }
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { }
            }
            runCurrent()

            viewModel.updateSearchQuery("   ")
            runCurrent()

            assertEquals("   ", viewModel.filterState.value.query)
            assertFalse(viewModel.filterState.value.hasActiveFilters)

            viewModel.updateSearchQuery("padaria")
            runCurrent()

            assertEquals("padaria", viewModel.filterState.value.query)
            assertTrue(viewModel.filterState.value.hasActiveFilters)
        }

    @Test
    fun `deleting the active category resets the category filter`() =
        runTest(dispatcher) {
            val customCategory = ExpenseCategory(id = "custom:1", label = "Assinaturas", isDefault = false)
            val repository =
                FakeExpenseRepository(
                    initialCategories = ExpenseCategory.DEFAULT_CATEGORIES + customCategory,
                )
            val viewModel = HistoryViewModel(repository, FakeCsvWriter())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.filterState.collect { }
            }
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { }
            }
            runCurrent()

            viewModel.selectCategory(customCategory)
            runCurrent()
            assertEquals(customCategory.id, viewModel.filterState.value.categoryId)

            repository.emitCategories(ExpenseCategory.DEFAULT_CATEGORIES)
            runCurrent()

            assertNull(viewModel.filterState.value.categoryId)
            assertNull(repository.filters.last().categoryId)
        }

    @Test
    fun `amount sort emits flat expense items without date headers`() =
        runTest(dispatcher) {
            val low =
                Expense(
                    id = "1",
                    merchantName = "Café",
                    amountCents = 500,
                    date = 2_000,
                    category = ExpenseCategory.ALIMENTACAO,
                )
            val high =
                Expense(
                    id = "2",
                    merchantName = "Mercado",
                    amountCents = 5_000,
                    date = 1_000,
                    category = ExpenseCategory.ALIMENTACAO,
                )
            val repository = FakeExpenseRepository(initialExpenses = listOf(low, high))
            val viewModel = HistoryViewModel(repository, FakeCsvWriter())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { }
            }
            runCurrent()

            viewModel.setSort(ExpenseSort.AMOUNT_DESC)
            runCurrent()

            val state = viewModel.uiState.value as UiState.Success
            assertEquals(
                listOf(
                    ExpenseHistoryItem.ExpenseItem(high),
                    ExpenseHistoryItem.ExpenseItem(low),
                ),
                state.data,
            )
        }

    @Test
    fun `exportCsv writes filtered and sorted expenses to the destination URI`() =
        runTest(dispatcher) {
            val first =
                Expense(
                    id = "1",
                    merchantName = "Café",
                    amountCents = 500,
                    date = 2_000,
                    category = ExpenseCategory.ALIMENTACAO,
                )
            val second =
                Expense(
                    id = "2",
                    merchantName = "Mercado",
                    amountCents = 5_000,
                    date = 1_000,
                    category = ExpenseCategory.ALIMENTACAO,
                )
            val repository = FakeExpenseRepository(initialExpenses = listOf(first, second))
            val csvWriter = FakeCsvWriter()
            val viewModel = HistoryViewModel(repository, csvWriter)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { }
            }
            runCurrent()

            viewModel.setSort(ExpenseSort.AMOUNT_DESC)
            runCurrent()

            viewModel.exportCsv("content://downloads/despesas.csv")
            runCurrent()

            assertEquals("content://downloads/despesas.csv", csvWriter.lastUri)
            val written = csvWriter.lastContent!!
            assertTrue(written.contains("Mercado"))
            assertTrue(written.indexOf("Mercado") < written.indexOf("Café"))
            assertEquals(UiState.Success(Unit), viewModel.exportState.value)

            viewModel.consumeExportState()
            assertNull(viewModel.exportState.value)
        }

    @Test
    fun `exportCsv reports an error in Portuguese when writing fails`() =
        runTest(dispatcher) {
            val expense =
                Expense(
                    id = "1",
                    merchantName = "Café",
                    amountCents = 500,
                    date = 2_000,
                    category = ExpenseCategory.ALIMENTACAO,
                )
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense))
            val csvWriter = FakeCsvWriter(error = IOException("Disk full"))
            val viewModel = HistoryViewModel(repository, csvWriter)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.uiState.collect { }
            }
            runCurrent()

            viewModel.exportCsv("content://downloads/despesas.csv")
            runCurrent()

            val state = viewModel.exportState.value as UiState.Error
            assertEquals("Não foi possível exportar o arquivo CSV.", state.message)
        }

    private class FakeCsvWriter(
        private val error: Exception? = null,
    ) : CsvWriter {
        var lastUri: String? = null
        var lastContent: String? = null

        override suspend fun write(
            destinationUri: String,
            content: String,
        ) {
            error?.let { throw it }
            lastUri = destinationUri
            lastContent = content
        }
    }

    private class FakeExpenseRepository(
        initialExpenses: List<Expense> = emptyList(),
        initialCategories: List<ExpenseCategory> = ExpenseCategory.DEFAULT_CATEGORIES,
        private val observeError: Exception? = null,
    ) : ExpenseRepository {
        val filters = mutableListOf<ExpenseFilter>()
        var cancellations = 0
        private val expenses = MutableStateFlow(initialExpenses)
        private val categories = MutableStateFlow(initialCategories)

        fun emitCategories(updated: List<ExpenseCategory>) {
            categories.value = updated
        }

        override fun observeExpenses(): Flow<List<Expense>> = expenses

        override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> =
            flow {
                observeError?.let { throw it }
                filters += filter
                emitAll(expenses)
            }.onCompletion { cause ->
                if (cause is CancellationException) cancellations += 1
            }

        override fun observeExpense(id: String): Flow<Expense?> = MutableStateFlow(null)

        override fun observeCategories(): Flow<List<ExpenseCategory>> = categories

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
