package com.oncheck.app.ui.screens.detail

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.MapOpenResult
import com.oncheck.app.domain.repository.MapOpener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
class ExpenseDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `open map uses the expense location`() =
        runTest {
            val location =
                ExpenseLocation(
                    address = "Rua A, 10",
                    point = GeoPoint(latitude = -23.5505, longitude = -46.6333),
                )
            val opener = FakeMapOpener()
            val viewModel = viewModel(location, opener)
            awaitExpense(viewModel)

            viewModel.openMap()

            assertEquals(listOf(location), opener.opened)
            assertFalse(viewModel.mapError.value)
        }

    @Test
    fun `open map without coordinates does not call the opener`() =
        runTest {
            val opener = FakeMapOpener()
            val viewModel = viewModel(ExpenseLocation(address = "Rua A, 10"), opener)
            awaitExpense(viewModel)

            viewModel.openMap()

            assertTrue(opener.opened.isEmpty())
            assertFalse(viewModel.mapError.value)
        }

    @Test
    fun `open map without a map app shows the error and clears it on the next attempt`() =
        runTest {
            val opener = FakeMapOpener(MapOpenResult.NO_MAP_APP)
            val viewModel =
                viewModel(
                    ExpenseLocation(
                        address = "Rua A, 10",
                        point = GeoPoint(latitude = -23.5505, longitude = -46.6333),
                    ),
                    opener,
                )
            awaitExpense(viewModel)

            viewModel.openMap()
            assertTrue(viewModel.mapError.value)

            opener.result = MapOpenResult.OPENED
            viewModel.openMap()
            assertFalse(viewModel.mapError.value)
        }

    private fun TestScope.awaitExpense(viewModel: ExpenseDetailViewModel) {
        backgroundScope.launch { viewModel.uiState.collect { } }
        runCurrent()
    }

    private fun viewModel(
        location: ExpenseLocation?,
        opener: MapOpener,
    ): ExpenseDetailViewModel {
        val expense =
            Expense(
                merchantName = "Padaria",
                amountCents = 1_234,
                date = 0L,
                category = ExpenseCategory.ALIMENTACAO,
                location = location,
            )
        return ExpenseDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("id" to expense.id)),
            repository = FakeExpenseRepository(expense),
            mapOpener = opener,
        )
    }

    private class FakeMapOpener(
        var result: MapOpenResult = MapOpenResult.OPENED,
    ) : MapOpener {
        val opened = mutableListOf<ExpenseLocation>()

        override fun open(location: ExpenseLocation): MapOpenResult {
            opened += location
            return result
        }
    }

    private class FakeExpenseRepository(
        private val expense: Expense,
    ) : ExpenseRepository {
        override fun observeExpenses(): Flow<List<Expense>> = flowOf(listOf(expense))

        override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> = flowOf(listOf(expense))

        override fun observeExpense(id: String): Flow<Expense?> = flowOf(expense.takeIf { it.id == id })

        override fun observeCategories(): Flow<List<ExpenseCategory>> = flowOf(ExpenseCategory.DEFAULT_CATEGORIES)

        override suspend fun getExpense(id: String): Expense? = expense.takeIf { it.id == id }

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

        override fun observeTrashed(): Flow<List<TrashedExpense>> = flowOf(emptyList())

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
