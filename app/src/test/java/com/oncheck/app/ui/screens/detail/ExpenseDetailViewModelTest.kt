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
import com.oncheck.app.testing.FakeExpenseImageShareStore
import com.oncheck.app.testing.FakeExpenseShareRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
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

    @Test
    fun `guest is asked to sign in before sharing the link`() =
        runTest {
            val shares = FakeExpenseShareRepository()
            val viewModel = viewModel(null, FakeMapOpener(), shares, FakeSessionManager())
            awaitExpense(viewModel)

            viewModel.openShare()
            viewModel.openLinkShare()

            assertEquals("Entre para compartilhar esta nota.", viewModel.shareDialog.value.message)
            assertEquals(0, shares.createCount)
        }

    @Test
    fun `guest can prepare the summary card without signing in`() =
        runTest {
            val images = FakeExpenseImageShareStore()
            val viewModel =
                viewModel(
                    location = null,
                    opener = FakeMapOpener(),
                    shares = FakeExpenseShareRepository(),
                    session = FakeSessionManager(),
                    images = images,
                )
            awaitExpense(viewModel)

            viewModel.openShare()
            viewModel.shareCard()
            runCurrent()

            assertEquals("Padaria", images.lastCard?.merchantName)
            assertEquals("R$ 12,34", images.lastCard?.amountLabel)
            assertEquals(images.cardPath, viewModel.shareMenu.value.pendingImagePath)
            assertEquals(null, viewModel.shareMenu.value.error)
        }

    @Test
    fun `sharing the photo without a receipt shows the portuguese error`() =
        runTest {
            val viewModel = viewModel(null, FakeMapOpener())
            awaitExpense(viewModel)

            viewModel.openShare()
            viewModel.sharePhoto()

            assertFalse(viewModel.shareMenu.value.hasPhoto)
            assertEquals("Não foi possível compartilhar a foto.", viewModel.shareMenu.value.error)
        }

    @Test
    fun `cancelling the share sheet does not set an error`() =
        runTest {
            val viewModel = viewModel(null, FakeMapOpener())
            awaitExpense(viewModel)

            viewModel.openShare()
            viewModel.shareCard()
            runCurrent()
            viewModel.consumeImageShare()

            assertFalse(viewModel.shareMenu.value.visible)
            assertEquals(null, viewModel.shareMenu.value.error)
            assertEquals(null, viewModel.shareMenu.value.pendingImagePath)
        }

    @Test
    fun `owner creates and revokes the share link`() =
        runTest {
            val shares = FakeExpenseShareRepository()
            val viewModel =
                viewModel(
                    null,
                    FakeMapOpener(),
                    shares,
                    FakeSessionManager(authenticatedSession("user-1")),
                )
            awaitExpense(viewModel)

            viewModel.openLinkShare()
            runCurrent()
            viewModel.createShare()
            runCurrent()

            val created = viewModel.shareDialog.value.share
            assertEquals(1, shares.createCount)
            assertTrue(created?.httpsUrl?.startsWith("https://914joseph.github.io/OnCheck/n/?t=") == true)
            assertFalse(created?.httpsUrl?.contains(viewModel.expenseId) == true)

            viewModel.revokeShare()
            runCurrent()
            assertEquals(1, shares.revokeCount)
            assertEquals(null, viewModel.shareDialog.value.share)
        }

    private fun TestScope.awaitExpense(viewModel: ExpenseDetailViewModel) {
        backgroundScope.launch { viewModel.uiState.collect { } }
        runCurrent()
    }

    private fun viewModel(
        location: ExpenseLocation?,
        opener: MapOpener,
    ): ExpenseDetailViewModel =
        viewModel(
            location,
            opener,
            FakeExpenseShareRepository(),
            FakeSessionManager(),
            FakeExpenseImageShareStore(),
        )

    private fun viewModel(
        location: ExpenseLocation?,
        opener: MapOpener,
        shares: FakeExpenseShareRepository,
        session: FakeSessionManager,
        images: FakeExpenseImageShareStore = FakeExpenseImageShareStore(),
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
            sessionManager = session,
            shares = shares,
            imageShareStore = images,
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
