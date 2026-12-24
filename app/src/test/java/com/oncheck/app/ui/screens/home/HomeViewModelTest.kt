package com.oncheck.app.ui.screens.home

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.MonthlyCategoryLimit
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.testing.FakeMonthlyLimitRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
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
    fun `uiState starts loading then shows the month and a read failure becomes an error`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a")))
            val viewModel = homeViewModel(repository)

            assertEquals(UiState.Loading, viewModel.uiState.value)
            collectHome(viewModel)
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertEquals(listOf("a"), content.expenses.map { it.id })

            val failing = homeViewModel(FakeExpenseRepository(observeError = IllegalStateException("falhou")))
            collectHome(failing)
            runCurrent()
            val error = failing.uiState.value as UiState.Error
            assertEquals("falhou", error.message)
        }

    @Test
    fun `toggle selection enters the mode and ends it when the last id is removed`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a"), expense("b")))
            val viewModel = homeViewModel(repository)
            runCurrent()

            assertTrue(viewModel.selectedExpenseIds.value.isEmpty())

            viewModel.toggleSelection("a")
            assertEquals(setOf("a"), viewModel.selectedExpenseIds.value)

            viewModel.toggleSelection("b")
            assertEquals(setOf("a", "b"), viewModel.selectedExpenseIds.value)

            viewModel.toggleSelection("a")
            assertEquals(setOf("b"), viewModel.selectedExpenseIds.value)

            viewModel.toggleSelection("b")
            assertTrue(viewModel.selectedExpenseIds.value.isEmpty())

            viewModel.toggleSelection("a")
            viewModel.clearSelection()
            assertTrue(viewModel.selectedExpenseIds.value.isEmpty())
        }

    @Test
    fun `select all marks every visible expense`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a"), expense("b")))
            val viewModel = homeViewModel(repository)
            runCurrent()

            viewModel.toggleSelection("a")
            viewModel.selectAll()

            assertEquals(setOf("a", "b"), viewModel.selectedExpenseIds.value)
        }

    @Test
    fun `selection is cleared on filter change and drops ids missing from the list`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a")))
            val viewModel = homeViewModel(repository)
            runCurrent()

            viewModel.toggleSelection("a")
            viewModel.filterBy(ExpenseCategory.TRANSPORTE)
            assertTrue(viewModel.selectedExpenseIds.value.isEmpty())

            viewModel.toggleSelection("a")
            repository.emitExpenses(listOf(expense("b")))
            runCurrent()

            assertTrue(viewModel.selectedExpenseIds.value.isEmpty())
        }

    @Test
    fun `deleteSelectedExpenses deletes only visible ids and clears the mode on success`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a"), expense("b")))
            val viewModel = homeViewModel(repository)
            runCurrent()

            viewModel.toggleSelection("a")
            viewModel.toggleSelection("b")
            viewModel.toggleSelection("missing")
            viewModel.deleteSelectedExpenses()
            runCurrent()

            assertEquals(setOf("a", "b"), repository.deletedBatches.single().toSet())
            assertTrue(viewModel.selectedExpenseIds.value.isEmpty())
            val state = viewModel.batchDeleteState.value as UiState.Success
            assertEquals(setOf("a", "b"), state.data.toSet())

            viewModel.consumeBatchDeleteState()
            assertNull(viewModel.batchDeleteState.value)
        }

    @Test
    fun `deleteSelectedExpenses with no visible id is a no-op that clears the selection`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a")))
            val viewModel = homeViewModel(repository)
            runCurrent()

            viewModel.toggleSelection("missing")
            viewModel.deleteSelectedExpenses()
            runCurrent()

            assertTrue(repository.deletedBatches.isEmpty())
            assertTrue(viewModel.selectedExpenseIds.value.isEmpty())
            assertNull(viewModel.batchDeleteState.value)
        }

    @Test
    fun `delete failure keeps the selection and reports the message`() =
        runTest(dispatcher) {
            val repository =
                FakeExpenseRepository(
                    initialExpenses = listOf(expense("a")),
                    deleteError = IllegalStateException("Banco indisponível"),
                )
            val viewModel = homeViewModel(repository)
            runCurrent()

            viewModel.toggleSelection("a")
            viewModel.deleteSelectedExpenses()
            runCurrent()

            assertEquals(setOf("a"), viewModel.selectedExpenseIds.value)
            val state = viewModel.batchDeleteState.value as UiState.Error
            assertEquals("Banco indisponível", state.message)
        }

    @Test
    fun `undo restores the whole deleted batch`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a"), expense("b")))
            val viewModel = homeViewModel(repository)
            runCurrent()

            viewModel.toggleSelection("a")
            viewModel.toggleSelection("b")
            viewModel.deleteSelectedExpenses()
            runCurrent()

            val ids = (viewModel.batchDeleteState.value as UiState.Success).data
            viewModel.consumeBatchDeleteState()
            viewModel.restoreDeletedExpenses(ids)
            runCurrent()

            assertEquals(setOf("a", "b"), repository.restoredBatches.single().toSet())
            assertNull(viewModel.batchRestoreError.value)
        }

    @Test
    fun `restore failure reports the message in Portuguese`() =
        runTest(dispatcher) {
            val repository =
                FakeExpenseRepository(
                    initialExpenses = listOf(expense("a")),
                    restoreError = IllegalStateException("Não foi possível restaurar as despesas."),
                )
            val viewModel = homeViewModel(repository)
            runCurrent()

            viewModel.restoreDeletedExpenses(listOf("a"))
            runCurrent()

            assertEquals("Não foi possível restaurar as despesas.", viewModel.batchRestoreError.value)

            viewModel.consumeBatchRestoreError()
            assertNull(viewModel.batchRestoreError.value)
        }

    @Test
    fun `pull to refresh asks for a manual sync only when signed in`() =
        runTest(dispatcher) {
            val sync = RecordingSyncRepository()
            val viewModel = homeViewModel(FakeExpenseRepository(), sync)
            runCurrent()

            viewModel.refresh()
            runCurrent()
            assertEquals(0, sync.calls)

            sync.signedIn.value = true
            viewModel.refresh()
            runCurrent()
            assertEquals(1, sync.calls)
        }

    @Test
    fun `without a monthly limit the home shows no warning`() =
        runTest(dispatcher) {
            val expenses =
                FakeExpenseRepository(
                    initialExpenses = listOf(expense("a").copy(amountCents = 15_000)),
                )
            val viewModel = homeViewModel(expenses)
            collectHome(viewModel)
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertTrue(content.monthlyLimits.isEmpty())
            assertTrue(content.monthlyLimitWarnings.isEmpty())
        }

    @Test
    fun `saving a monthly limit shows the spent amount and warns without blocking`() =
        runTest(dispatcher) {
            val expenses =
                FakeExpenseRepository(
                    initialExpenses = listOf(expense("a").copy(amountCents = 15_000)),
                )
            val limits = FakeMonthlyLimitRepository()
            val viewModel = homeViewModel(expenses, limits = limits)
            collectHome(viewModel)
            runCurrent()

            viewModel.saveMonthlyLimit("ALIMENTACAO", "100,00", existingId = null)
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertEquals(10_000L, content.monthlyLimits.single().amountCents)
            assertEquals(15_000L, content.monthlyLimits.single().spentCents)
            assertEquals(5_000L, content.monthlyLimitWarnings.single().overageCents)
            assertEquals(UiState.Success(Unit), viewModel.monthlyLimitMutationState.value)
        }

    @Test
    fun `the same expense counts once in the monthly limit`() =
        runTest(dispatcher) {
            val note = expense("nota").copy(amountCents = 5_000)
            val expenses = FakeExpenseRepository(initialExpenses = listOf(note, note))
            val limits =
                FakeMonthlyLimitRepository(
                    initial = listOf(MonthlyCategoryLimit(categoryId = "ALIMENTACAO", amountCents = 4_000)),
                )
            val viewModel = homeViewModel(expenses, limits = limits)
            collectHome(viewModel)
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertEquals(5_000L, content.monthlyLimits.single().spentCents)
            assertEquals(1_000L, content.monthlyLimitWarnings.single().overageCents)
        }

    @Test
    fun `blank amount removes the monthly limit and keeps the category`() =
        runTest(dispatcher) {
            val limits =
                FakeMonthlyLimitRepository(
                    initial =
                        listOf(
                            MonthlyCategoryLimit(
                                id = "limite",
                                categoryId = "ALIMENTACAO",
                                amountCents = 3_000,
                            ),
                        ),
                )
            val viewModel = homeViewModel(FakeExpenseRepository(), limits = limits)
            collectHome(viewModel)
            runCurrent()

            viewModel.saveMonthlyLimit("ALIMENTACAO", "", existingId = "limite")
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertTrue(content.monthlyLimits.isEmpty())
            assertEquals(
                ExpenseCategory.ALIMENTACAO.id,
                viewModel.categories.value
                    .first { it.id == "ALIMENTACAO" }
                    .id,
            )
        }

    @Test
    fun `invalid monthly limit amount explains the problem`() =
        runTest(dispatcher) {
            val viewModel = homeViewModel(FakeExpenseRepository())
            runCurrent()

            viewModel.saveMonthlyLimit("ALIMENTACAO", "abc", existingId = null)
            runCurrent()

            val state = viewModel.monthlyLimitMutationState.value as UiState.Error
            assertEquals("Informe o valor do limite.", state.message)
        }

    @Test
    fun `a double tap saves one monthly limit`() =
        runTest(dispatcher) {
            val limits = FakeMonthlyLimitRepository()
            val viewModel = homeViewModel(FakeExpenseRepository(), limits = limits)
            runCurrent()

            viewModel.saveMonthlyLimit("ALIMENTACAO", "30,00", existingId = null)
            viewModel.saveMonthlyLimit("ALIMENTACAO", "30,00", existingId = null)
            runCurrent()

            assertEquals(1, limits.saveCalls)
        }

    private fun TestScope.collectHome(viewModel: HomeViewModel) {
        backgroundScope.launch { viewModel.uiState.collect {} }
        backgroundScope.launch { viewModel.categories.collect {} }
    }

    private fun homeViewModel(
        repository: FakeExpenseRepository,
        sync: SyncRepository = IdleSyncRepository,
        limits: FakeMonthlyLimitRepository = FakeMonthlyLimitRepository(),
    ) = HomeViewModel(repository, sync, limits)

    private fun expense(id: String) =
        Expense(
            id = id,
            merchantName = "Despesa $id",
            amountCents = 1_000,
            date = System.currentTimeMillis(),
            category = ExpenseCategory.ALIMENTACAO,
        )

    private class FakeExpenseRepository(
        initialExpenses: List<Expense> = emptyList(),
        private val deleteError: Exception? = null,
        private val restoreError: Exception? = null,
        private val observeError: Exception? = null,
    ) : ExpenseRepository {
        val deletedBatches = mutableListOf<List<String>>()
        val restoredBatches = mutableListOf<List<String>>()
        private val expenses = MutableStateFlow(initialExpenses)
        private val categories = MutableStateFlow(ExpenseCategory.DEFAULT_CATEGORIES)
        private val removed = mutableMapOf<String, Expense>()

        fun emitExpenses(updated: List<Expense>) {
            expenses.value = updated
        }

        override fun observeExpenses(): Flow<List<Expense>> =
            flow {
                observeError?.let { throw it }
                emitAll(expenses)
            }

        override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> = expenses

        override fun observeExpense(id: String): Flow<Expense?> = MutableStateFlow(null)

        override fun observeCategories(): Flow<List<ExpenseCategory>> = categories

        override suspend fun getExpense(id: String): Expense? = null

        override suspend fun saveExpense(expense: Expense) = error("não usado no teste")

        override suspend fun updateExpense(expense: Expense) = error("não usado no teste")

        override suspend fun deleteExpense(id: String) = error("não usado no teste")

        override suspend fun deleteExpenses(ids: Collection<String>) {
            deleteError?.let { throw it }
            deletedBatches += ids.toList()
            ids.forEach { id -> expenses.value.firstOrNull { it.id == id }?.let { removed[id] = it } }
            expenses.value = expenses.value.filterNot { it.id in ids }
        }

        override suspend fun restoreExpense(id: String) = error("não usado no teste")

        override suspend fun restoreExpenses(ids: Collection<String>) {
            restoreError?.let { throw it }
            restoredBatches += ids.toList()
            expenses.value = expenses.value + ids.mapNotNull { removed.remove(it) }
        }

        override suspend fun updateReceiptPhoto(
            id: String,
            path: String,
        ) = error("não usado no teste")

        override fun observeTrashed(): Flow<List<TrashedExpense>> = MutableStateFlow(emptyList())

        override suspend fun purgeExpenses(
            ids: Collection<String>,
            scheduleSync: Boolean,
        ) = Unit

        override suspend fun purgeExpired(
            now: Long,
            scheduleSync: Boolean,
        ) = Unit

        override suspend fun addCategory(label: String) = error("não usado no teste")

        override suspend fun updateCategory(
            id: String,
            label: String,
        ) = error("não usado no teste")

        override suspend fun deleteCategory(id: String) = error("não usado no teste")
    }
}

private object IdleSyncRepository : SyncRepository {
    override suspend fun syncNow() = Unit

    override suspend fun clearLocalData() = Unit

    override suspend fun keepLocalData() = Unit

    override fun lastSyncAt(): Long? = null
}

private class RecordingSyncRepository : SyncRepository {
    val signedIn = MutableStateFlow(false)
    var calls: Int = 0

    override fun observeStatus(): Flow<SyncSnapshot> =
        signedIn.map { on ->
            SyncSnapshot(
                signedIn = on,
                running = false,
                pendingCount = 0,
                lastSyncAt = null,
                failure = null,
            )
        }

    override suspend fun syncNow() {
        calls++
    }

    override suspend fun clearLocalData() = Unit

    override suspend fun keepLocalData() = Unit

    override fun lastSyncAt(): Long? = null
}
