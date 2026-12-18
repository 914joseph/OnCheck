package com.oncheck.app.ui.screens.home

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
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
    fun `toggle selection enters the mode and ends it when the last id is removed`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a"), expense("b")))
            val viewModel = HomeViewModel(repository, IdleSyncRepository)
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
            val viewModel = HomeViewModel(repository, IdleSyncRepository)
            runCurrent()

            viewModel.toggleSelection("a")
            viewModel.selectAll()

            assertEquals(setOf("a", "b"), viewModel.selectedExpenseIds.value)
        }

    @Test
    fun `selection is cleared on filter change and drops ids missing from the list`() =
        runTest(dispatcher) {
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense("a")))
            val viewModel = HomeViewModel(repository, IdleSyncRepository)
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
            val viewModel = HomeViewModel(repository, IdleSyncRepository)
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
            val viewModel = HomeViewModel(repository, IdleSyncRepository)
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
            val viewModel = HomeViewModel(repository, IdleSyncRepository)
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
            val viewModel = HomeViewModel(repository, IdleSyncRepository)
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
            val viewModel = HomeViewModel(repository, IdleSyncRepository)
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
            val viewModel = HomeViewModel(FakeExpenseRepository(), sync)
            runCurrent()

            viewModel.refresh()
            runCurrent()
            assertEquals(0, sync.calls)

            sync.signedIn.value = true
            viewModel.refresh()
            runCurrent()
            assertEquals(1, sync.calls)
        }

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
    ) : ExpenseRepository {
        val deletedBatches = mutableListOf<List<String>>()
        val restoredBatches = mutableListOf<List<String>>()
        private val expenses = MutableStateFlow(initialExpenses)
        private val categories = MutableStateFlow(ExpenseCategory.DEFAULT_CATEGORIES)
        private val removed = mutableMapOf<String, Expense>()

        fun emitExpenses(updated: List<Expense>) {
            expenses.value = updated
        }

        override fun observeExpenses(): Flow<List<Expense>> = expenses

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
