package com.oncheck.app.ui.screens.settings

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.repository.CsvWriter
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsDataViewModelTest {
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
    fun `uiState starts loading then shows the data and a read failure becomes an error`() =
        runTest(dispatcher) {
            val viewModel = viewModel(expenses = listOf(expense("a", "Padaria", 1_000)))

            assertEquals(UiState.Loading, viewModel.uiState.value)
            collect(viewModel)
            assertEquals(listOf("Padaria"), viewModel.content().expenses.map { it.merchantName })

            val failing =
                SettingsDataViewModel(
                    FakeSettingsExpenseRepository(
                        emptyList(),
                        observeError = IllegalStateException("Não foi possível carregar os dados."),
                    ),
                    FakeSettingsCsvWriter(),
                    FakeSettingsSyncRepository(),
                )
            backgroundScope.launch { failing.uiState.collect {} }
            runCurrent()
            assertEquals(
                "Não foi possível carregar os dados.",
                (failing.uiState.value as UiState.Error).message,
            )
        }

    @Test
    fun `exportCsv writes every live expense newest first`() =
        runTest(dispatcher) {
            val older = expense("old", "Padaria", 1_000)
            val newer = expense("new", "Mercado", 2_000)
            val csv = FakeSettingsCsvWriter()
            val viewModel = viewModel(expenses = listOf(older, newer), csv = csv)
            collect(viewModel)

            viewModel.exportCsv("content://downloads/despesas.csv")
            runCurrent()

            assertEquals("content://downloads/despesas.csv", csv.lastUri)
            val written = checkNotNull(csv.lastContent)
            assertTrue(written.startsWith("\uFEFF"))
            assertTrue(written.contains(";"))
            assertTrue(written.indexOf("Mercado") < written.indexOf("Padaria"))
            assertEquals(UiState.Success(Unit), viewModel.exportState.value)
        }

    @Test
    fun `empty list cannot be exported from the content`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            collect(viewModel)

            assertFalse(viewModel.content().canExport)
        }

    @Test
    fun `exportCsv reports a Portuguese error when writing fails`() =
        runTest(dispatcher) {
            val csv = FakeSettingsCsvWriter(error = IOException("disk"))
            val viewModel = viewModel(expenses = listOf(expense("1", "Café", 1)), csv = csv)
            collect(viewModel)

            viewModel.exportCsv("content://downloads/despesas.csv")
            runCurrent()

            assertEquals(
                "Não foi possível exportar o arquivo CSV.",
                (viewModel.exportState.value as UiState.Error).message,
            )
        }

    @Test
    fun `a second export while one is running is ignored`() =
        runTest(dispatcher) {
            val csv = FakeSettingsCsvWriter()
            val viewModel = viewModel(expenses = listOf(expense("1", "Café", 1)), csv = csv)
            collect(viewModel)

            viewModel.exportCsv("content://one")
            viewModel.exportCsv("content://two")
            runCurrent()

            assertEquals(1, csv.writes)
            assertEquals("content://one", csv.lastUri)
        }

    @Test
    fun `clearing local data asks the repository once`() =
        runTest(dispatcher) {
            val sync = FakeSettingsSyncRepository(signedIn())
            val viewModel = viewModel(sync = sync)
            collect(viewModel)

            viewModel.clearLocalData()
            viewModel.clearLocalData()
            runCurrent()

            assertEquals(1, sync.clearCalls)
            assertEquals(UiState.Success(Unit), viewModel.clearState.value)
        }

    @Test
    fun `clear failure is reported in Portuguese`() =
        runTest(dispatcher) {
            val sync = FakeSettingsSyncRepository(signedIn(), clearError = IllegalStateException("boom"))
            val viewModel = viewModel(sync = sync)
            collect(viewModel)

            viewModel.clearLocalData()
            runCurrent()

            assertEquals(
                "Não foi possível apagar os dados deste aparelho.",
                (viewModel.clearState.value as UiState.Error).message,
            )
        }

    @Test
    fun `guest has no signed-in sync and can still export`() =
        runTest(dispatcher) {
            val viewModel = viewModel(expenses = listOf(expense("1", "Café", 1)))
            collect(viewModel)

            assertFalse(viewModel.content().syncSnapshot.signedIn)
            assertTrue(viewModel.content().canExport)
        }

    @Test
    fun `retry calls syncNow`() =
        runTest(dispatcher) {
            val sync =
                FakeSettingsSyncRepository(
                    signedIn().copy(failure = RemoteError.NETWORK),
                )
            val viewModel = viewModel(sync = sync)
            collect(viewModel)

            viewModel.syncNow()
            runCurrent()

            assertEquals(1, sync.syncCalls)
            assertNull(viewModel.syncError.value)
        }

    private fun TestScope.collect(viewModel: SettingsDataViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        runCurrent()
    }

    private fun viewModel(
        expenses: List<Expense> = emptyList(),
        csv: CsvWriter = FakeSettingsCsvWriter(),
        sync: SyncRepository = FakeSettingsSyncRepository(),
    ) = SettingsDataViewModel(FakeSettingsExpenseRepository(expenses), csv, sync)

    private fun SettingsDataViewModel.content(): SettingsDataContent = (uiState.value as UiState.Success).data

    private fun expense(
        id: String,
        merchant: String,
        date: Long,
    ) = Expense(
        id = id,
        merchantName = merchant,
        amountCents = 100,
        date = date,
        category = ExpenseCategory.ALIMENTACAO,
    )

    private fun signedIn() =
        SyncSnapshot(
            signedIn = true,
            running = false,
            pendingCount = 1,
            lastSyncAt = 10L,
            failure = null,
        )
}

private class FakeSettingsCsvWriter(
    private val error: Exception? = null,
) : CsvWriter {
    var lastUri: String? = null
    var lastContent: String? = null
    var writes = 0

    override suspend fun write(
        destinationUri: String,
        content: String,
    ) {
        writes += 1
        error?.let { throw it }
        lastUri = destinationUri
        lastContent = content
    }
}

private class FakeSettingsExpenseRepository(
    initial: List<Expense>,
    private val observeError: Exception? = null,
) : ExpenseRepository {
    private val expenses = MutableStateFlow(initial)

    override fun observeExpenses(): Flow<List<Expense>> =
        flow {
            observeError?.let { throw it }
            expenses.collect { emit(it) }
        }

    override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> = expenses

    override fun observeExpense(id: String): Flow<Expense?> = MutableStateFlow(null)

    override fun observeCategories(): Flow<List<ExpenseCategory>> = MutableStateFlow(emptyList())

    override suspend fun getExpense(id: String): Expense? = null

    override suspend fun saveExpense(expense: Expense) = Unit

    override suspend fun updateExpense(expense: Expense) = Unit

    override suspend fun deleteExpense(id: String) = Unit

    override suspend fun deleteExpenses(ids: Collection<String>) = Unit

    override suspend fun restoreExpense(id: String) = Unit

    override suspend fun restoreExpenses(ids: Collection<String>) = Unit

    override suspend fun updateReceiptPhoto(
        id: String,
        path: String,
    ) = Unit

    override suspend fun addCategory(label: String) = Unit

    override suspend fun updateCategory(
        id: String,
        label: String,
    ) = Unit

    override suspend fun deleteCategory(id: String) = Unit

    override fun observeTrashed(): Flow<List<TrashedExpense>> = MutableStateFlow(emptyList())

    override suspend fun purgeExpenses(
        ids: Collection<String>,
        scheduleSync: Boolean,
    ) = Unit

    override suspend fun purgeExpired(
        now: Long,
        scheduleSync: Boolean,
    ) = Unit
}

private class FakeSettingsSyncRepository(
    initial: SyncSnapshot = SyncSnapshot.SignedOut,
    private val clearError: Exception? = null,
) : SyncRepository {
    var clearCalls = 0
    var syncCalls = 0
    private val status = MutableStateFlow(initial)

    override suspend fun syncNow() {
        syncCalls += 1
    }

    override fun observeStatus(): Flow<SyncSnapshot> = status

    override suspend fun clearLocalData() {
        clearCalls += 1
        clearError?.let { throw it }
    }

    override suspend fun keepLocalData() = Unit

    override fun lastSyncAt(): Long? = status.value.lastSyncAt
}
