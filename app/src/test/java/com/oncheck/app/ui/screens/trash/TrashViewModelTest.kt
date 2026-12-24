package com.oncheck.app.ui.screens.trash

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
class TrashViewModelTest {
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
    fun `uiState starts loading then lists the trash and a read failure becomes an error`() =
        runTest(dispatcher) {
            val viewModel = TrashViewModel(FakeExpenseRepository(listOf(trashed("a"))))

            assertEquals(UiState.Loading, viewModel.uiState.value)
            backgroundScope.launch { viewModel.uiState.collect { } }
            runCurrent()
            assertEquals(listOf("a"), (viewModel.uiState.value as UiState.Success).data.map { it.expense.id })

            val failing =
                TrashViewModel(
                    FakeExpenseRepository(
                        emptyList(),
                        observeError = IllegalStateException("Não foi possível carregar a lixeira."),
                    ),
                )
            backgroundScope.launch { failing.uiState.collect { } }
            runCurrent()
            assertEquals(
                "Não foi possível carregar a lixeira.",
                (failing.uiState.value as UiState.Error).message,
            )
        }

    @Test
    fun `opening the trash purges expired rows and lists what is still there`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(listOf(trashed("a", deletedAt = 20L), trashed("b", deletedAt = 10L)))
            val viewModel = TrashViewModel(repository)
            runCurrent()

            assertEquals(1, repository.expiredCalls)
            val listed = (viewModel.uiState.value as UiState.Success).data
            assertEquals(listOf("a", "b"), listed.map { it.expense.id })
            assertEquals(20L, listed.first().deletedAt)
        }

    @Test
    fun `permanent delete sends only the visible selection and clears it`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(listOf(trashed("a"), trashed("b")))
            val viewModel = TrashViewModel(repository)
            runCurrent()

            viewModel.toggleSelection("a")
            viewModel.toggleSelection("b")
            viewModel.toggleSelection("missing")
            assertTrue(repository.purged.isEmpty())

            viewModel.purgeSelected()
            runCurrent()

            assertEquals(setOf("a", "b"), repository.purged.single().toSet())
            assertTrue(viewModel.selectedIds.value.isEmpty())
            assertTrue(viewModel.purgeState.value is UiState.Success)
        }

    @Test
    fun `a failed permanent delete keeps the selection and the rows`() =
        runTest(dispatcher) {
            val repository =
                FakeExpenseRepository(
                    listOf(trashed("a")),
                    purgeError = IllegalStateException("Sem conexão com a internet."),
                )
            val viewModel = TrashViewModel(repository)
            runCurrent()

            viewModel.toggleSelection("a")
            viewModel.purgeSelected()
            runCurrent()

            val error = viewModel.purgeState.value as UiState.Error
            assertEquals("Sem conexão com a internet.", error.message)
            assertEquals(setOf("a"), viewModel.selectedIds.value)
            assertEquals(listOf("a"), (viewModel.uiState.value as UiState.Success).data.map { it.expense.id })

            viewModel.consumePurgeState()
            assertNull(viewModel.purgeState.value)
        }

    private fun trashed(
        id: String,
        deletedAt: Long = 1L,
    ) = TrashedExpense(
        expense =
            Expense(
                id = id,
                merchantName = "Despesa $id",
                amountCents = 1_000,
                date = deletedAt,
                category = ExpenseCategory.ALIMENTACAO,
            ),
        deletedAt = deletedAt,
    )

    private class FakeExpenseRepository(
        initial: List<TrashedExpense>,
        private val purgeError: Exception? = null,
        private val observeError: Exception? = null,
    ) : ExpenseRepository {
        val purged = mutableListOf<List<String>>()
        var expiredCalls = 0
        private val trashed = MutableStateFlow(initial)

        override fun observeTrashed(): Flow<List<TrashedExpense>> =
            flow {
                observeError?.let { throw it }
                emitAll(trashed)
            }

        override suspend fun purgeExpenses(
            ids: Collection<String>,
            scheduleSync: Boolean,
        ) {
            purgeError?.let { throw it }
            purged += ids.toList()
            val removed = ids.toSet()
            trashed.value = trashed.value.filterNot { it.expense.id in removed }
        }

        override suspend fun purgeExpired(
            now: Long,
            scheduleSync: Boolean,
        ) {
            expiredCalls += 1
        }

        override fun observeExpenses(): Flow<List<Expense>> = MutableStateFlow(emptyList())

        override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> = MutableStateFlow(emptyList())

        override fun observeExpense(id: String): Flow<Expense?> = MutableStateFlow(null)

        override fun observeCategories(): Flow<List<ExpenseCategory>> = MutableStateFlow(emptyList())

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

        override suspend fun addCategory(label: String) = error("não usado no teste")

        override suspend fun updateCategory(
            id: String,
            label: String,
        ) = error("não usado no teste")

        override suspend fun deleteCategory(id: String) = error("não usado no teste")
    }
}
