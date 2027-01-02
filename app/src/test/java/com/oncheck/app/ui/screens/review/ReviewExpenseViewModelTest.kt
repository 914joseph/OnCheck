package com.oncheck.app.ui.screens.review

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.model.MonthlyCategoryLimit
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.LocationProvider
import com.oncheck.app.testing.FakeEventRepository
import com.oncheck.app.testing.FakeMonthlyLimitRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReviewExpenseViewModelTest {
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
    fun `the review lists open personal events and hides closed ones`() =
        runTest(dispatcher) {
            val events = FakeEventRepository()
            val open = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val closed = events.createPersonalSeries("Formatura", EventRecurrence.UNICA, 1L, 2L)
            val cancelled = events.createPersonalSeries("Festa", EventRecurrence.UNICA, 1L, 2L)
            events.closeEdition(editionId(events, closed.id))
            events.cancelEdition(editionId(events, cancelled.id))
            val viewModel = viewModel(events = events)
            runCurrent()

            assertEquals(
                listOf(open.id),
                viewModel.eventLink.value.events
                    .map { it.seriesId },
            )
        }

    @Test
    fun `the review lists the open family events of the user and includes the note as the user`() =
        runTest(dispatcher) {
            val events = FakeEventRepository()
            events.seedActiveMember("fam-1", "user-1", FamilyRole.MEMBER)
            val series =
                events.createFamilySeries(
                    "fam-1",
                    "user-1",
                    "Churrasco",
                    EventRecurrence.UNICA,
                    1L,
                    2L,
                )
            val editionId = editionId(events, series.id)
            val expenses = FakeExpenseRepository()
            expenses.onSaved = events::seedExpense
            val viewModel =
                viewModel(
                    expenses,
                    events,
                    session = FakeSessionManager(authenticatedSession("user-1")),
                )
            fillForm(viewModel)
            runCurrent()

            assertEquals(
                listOf(series.id),
                viewModel.eventLink.value.events
                    .map { it.seriesId },
            )

            viewModel.selectEvent(editionId)
            runCurrent()
            viewModel.saveExpense()
            runCurrent()

            assertEquals("user-1", events.lastLinkActorUserId)
        }

    @Test
    fun `the review does not list a family event of a family the user is not in`() =
        runTest(dispatcher) {
            val events = FakeEventRepository()
            events.seedActiveMember("fam-1", "other-user")
            events.createFamilySeries("fam-1", "other-user", "Churrasco", EventRecurrence.UNICA, 1L, 2L)
            val personal = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val viewModel =
                viewModel(
                    events = events,
                    session = FakeSessionManager(authenticatedSession("user-1")),
                )
            runCurrent()

            assertEquals(
                listOf(personal.id),
                viewModel.eventLink.value.events
                    .map { it.seriesId },
            )
        }

    @Test
    fun `choosing an event loads its stages`() =
        runTest(dispatcher) {
            val events = FakeEventRepository()
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val editionId = editionId(events, series.id)
            events.saveStage(
                EventStage(
                    editionId = editionId,
                    name = "Buffet",
                    plannedAmountCents = 5_000,
                    dueAt = 1L,
                ),
            )
            val viewModel = viewModel(events = events)
            runCurrent()

            viewModel.selectEvent(editionId)
            runCurrent()

            assertEquals(
                listOf("Buffet"),
                viewModel.eventLink.value.stages
                    .map { it.name },
            )
        }

    @Test
    fun `without a ceiling the review shows no warning`() =
        runTest(dispatcher) {
            val events = FakeEventRepository()
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val viewModel = viewModel(events = events)
            fillForm(viewModel)
            runCurrent()
            viewModel.selectEvent(editionId(events, series.id))
            runCurrent()

            assertTrue(viewModel.ceilingWarnings.value.isEmpty())
        }

    @Test
    fun `the review warns how much the note would pass the ceiling and still saves`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            val events = FakeEventRepository()
            expenses.onSaved = events::seedExpense
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val editionId = editionId(events, series.id)
            events.saveLimit(editionId, EventLimitKind.TETO, 1000)
            val viewModel = viewModel(expenses, events)
            fillForm(viewModel)
            runCurrent()
            viewModel.selectEvent(editionId)
            runCurrent()

            assertEquals(
                250L,
                viewModel.ceilingWarnings.value
                    .single()
                    .overageCents,
            )

            viewModel.saveExpense()
            runCurrent()

            assertEquals(1, expenses.saved.size)
            assertEquals(editionId, events.observeLinkByExpenseId(expenses.saved.single().id).first()?.editionId)
            assertTrue((viewModel.uiState.value as UiState.Success).data)
        }

    @Test
    fun `without a monthly limit the review shows no monthly warning`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            fillForm(viewModel)
            runCurrent()

            assertTrue(viewModel.monthlyLimitWarnings.value.isEmpty())
        }

    @Test
    fun `the review warns how much the note would pass the monthly limit and still saves`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            val limits =
                FakeMonthlyLimitRepository(
                    initial = listOf(MonthlyCategoryLimit(categoryId = "ALIMENTACAO", amountCents = 1_000)),
                )
            val viewModel = viewModel(expenses, limits = limits)
            viewModel.updateForm(
                viewModel.formState.value.copy(
                    merchantName = "Padaria",
                    amount = "12,50",
                    category = ExpenseCategory.ALIMENTACAO,
                ),
            )
            runCurrent()

            assertEquals(
                250L,
                viewModel.monthlyLimitWarnings.value
                    .single()
                    .overageCents,
            )

            viewModel.saveExpense()
            runCurrent()

            assertEquals(1, expenses.saved.size)
            assertTrue((viewModel.uiState.value as UiState.Success).data)
        }

    @Test
    fun `saving without an event does not create a link`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            val events = FakeEventRepository()
            events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val viewModel = viewModel(expenses, events)
            fillForm(viewModel)
            runCurrent()

            viewModel.saveExpense()
            runCurrent()

            assertEquals(1, expenses.saved.size)
            assertEquals(0, events.linkCalls)
            assertTrue((viewModel.uiState.value as UiState.Success).data)
        }

    @Test
    fun `saving with an event and a stage links the whole note`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            val events = FakeEventRepository()
            expenses.onSaved = events::seedExpense
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val editionId = editionId(events, series.id)
            val stage =
                EventStage(
                    editionId = editionId,
                    name = "Buffet",
                    plannedAmountCents = 5_000,
                    dueAt = 1L,
                )
            events.saveStage(stage)
            val viewModel = viewModel(expenses, events)
            fillForm(viewModel)
            runCurrent()
            viewModel.selectEvent(editionId)
            runCurrent()
            viewModel.selectStage(stage.id)

            viewModel.saveExpense()
            runCurrent()

            val expense = expenses.saved.single()
            val link = events.observeLinkByExpenseId(expense.id).first()
            assertEquals(editionId, link?.editionId)
            assertEquals(stage.id, link?.stageId)
            assertEquals(1_250L, events.lastLinkedAmountCents)
        }

    @Test
    fun `saving with an event and no stage links only the edition`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            val events = FakeEventRepository()
            expenses.onSaved = events::seedExpense
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val editionId = editionId(events, series.id)
            val viewModel = viewModel(expenses, events)
            fillForm(viewModel)
            runCurrent()
            viewModel.selectEvent(editionId)
            runCurrent()

            viewModel.saveExpense()
            runCurrent()

            val link = events.observeLinkByExpenseId(expenses.saved.single().id).first()
            assertEquals(editionId, link?.editionId)
            assertNull(link?.stageId)
        }

    @Test
    fun `receipt items stay on the expense and the note is linked once`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            val events = FakeEventRepository()
            expenses.onSaved = events::seedExpense
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val editionId = editionId(events, series.id)
            val viewModel = viewModel(expenses, events)
            viewModel.initialize(
                ExtractedReceiptData(
                    merchantName = "Padaria",
                    amountCents = 1_250,
                    date = 1L,
                    category = ExpenseCategory.ALIMENTACAO,
                    items =
                        listOf(
                            ExpenseItem(name = "Pão", quantity = BigDecimal.ONE, unitPriceCents = 500),
                            ExpenseItem(name = "Leite", quantity = BigDecimal.ONE, unitPriceCents = 750),
                        ),
                ),
            )
            runCurrent()
            viewModel.selectEvent(editionId)
            runCurrent()

            viewModel.saveExpense()
            runCurrent()

            val expense = expenses.saved.single()
            assertEquals(2, expense.items.size)
            assertEquals(1, events.observeLinks(editionId).first().size)
        }

    @Test
    fun `a double tap saves one expense`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            expenses.beforeSave = {
                started.complete(Unit)
                release.await()
            }
            val viewModel = viewModel(expenses)
            fillForm(viewModel)
            runCurrent()

            viewModel.saveExpense()
            runCurrent()
            started.await()
            assertEquals(UiState.Loading, viewModel.uiState.value)
            viewModel.saveExpense()
            runCurrent()
            release.complete(Unit)
            runCurrent()

            assertEquals(1, expenses.saved.size)
        }

    @Test
    fun `a failed link keeps the expense and retry does not save another`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            val events = FakeEventRepository()
            expenses.onSaved = events::seedExpense
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val editionId = editionId(events, series.id)
            events.linkError = IOException("disk")
            val viewModel = viewModel(expenses, events)
            fillForm(viewModel)
            runCurrent()
            viewModel.selectEvent(editionId)
            runCurrent()

            viewModel.saveExpense()
            runCurrent()

            assertEquals(1, expenses.saved.size)
            assertEquals("disk", (viewModel.uiState.value as UiState.Error).message)

            events.linkError = null
            viewModel.saveExpense()
            runCurrent()

            assertEquals(1, expenses.saved.size)
            assertEquals(editionId, events.observeLinkByExpenseId(expenses.saved.single().id).first()?.editionId)
        }

    @Test
    fun `a failed expense save shows a portuguese message and does not link`() =
        runTest(dispatcher) {
            val expenses = FakeExpenseRepository()
            expenses.saveError = IOException("Não foi possível salvar a despesa.")
            val events = FakeEventRepository()
            val series = events.createPersonalSeries("Viagem", EventRecurrence.UNICA, 1L, 2L)
            val viewModel = viewModel(expenses, events)
            fillForm(viewModel)
            runCurrent()
            viewModel.selectEvent(editionId(events, series.id))
            runCurrent()

            viewModel.saveExpense()
            runCurrent()

            assertEquals("Não foi possível salvar a despesa.", (viewModel.uiState.value as UiState.Error).message)
            assertEquals(0, events.linkCalls)
        }

    private fun viewModel(
        expenses: FakeExpenseRepository = FakeExpenseRepository(),
        events: FakeEventRepository = FakeEventRepository(),
        limits: FakeMonthlyLimitRepository = FakeMonthlyLimitRepository(),
        session: FakeSessionManager = FakeSessionManager(),
    ): ReviewExpenseViewModel {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return ReviewExpenseViewModel(
            repository = expenses,
            events = events,
            monthlyLimits = limits,
            photoStore = ReceiptPhotoStore(context),
            locationProvider = IdleLocationProvider,
            addressSearch = IdleAddressSearch,
            sessionManager = session,
        )
    }

    private fun fillForm(viewModel: ReviewExpenseViewModel) {
        viewModel.updateForm(
            viewModel.formState.value.copy(
                merchantName = "Padaria",
                amount = "12,50",
            ),
        )
    }

    private suspend fun editionId(
        events: FakeEventRepository,
        seriesId: String,
    ): String =
        events
            .observeEditions(seriesId)
            .first()
            .single()
            .id

    private class FakeExpenseRepository : ExpenseRepository {
        val saved = mutableListOf<Expense>()
        var saveError: Exception? = null
        var beforeSave: suspend () -> Unit = {}
        var onSaved: (Expense) -> Unit = {}
        private val expenses = MutableStateFlow<List<Expense>>(emptyList())
        private val categories = MutableStateFlow(ExpenseCategory.DEFAULT_CATEGORIES)

        override fun observeExpenses(): Flow<List<Expense>> = expenses

        override fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>> = expenses

        override fun observeExpense(id: String): Flow<Expense?> = expenses.map { rows -> rows.find { it.id == id } }

        override fun observeCategories(): Flow<List<ExpenseCategory>> = categories

        override suspend fun getExpense(id: String): Expense? = saved.find { it.id == id }

        override suspend fun saveExpense(expense: Expense) {
            beforeSave()
            saveError?.let { throw it }
            saved += expense
            expenses.value = saved.toList()
            onSaved(expense)
        }

        override suspend fun updateExpense(expense: Expense) = error("não usado no teste")

        override suspend fun deleteExpense(id: String) = error("não usado no teste")

        override suspend fun deleteExpenses(ids: Collection<String>) = error("não usado no teste")

        override suspend fun restoreExpense(id: String) = error("não usado no teste")

        override suspend fun restoreExpenses(ids: Collection<String>) = error("não usado no teste")

        override suspend fun updateReceiptPhoto(
            id: String,
            path: String,
        ) = Unit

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

    private object IdleLocationProvider : LocationProvider {
        override fun hasPermission(): Boolean = false

        override suspend fun currentLocation(): GeoPoint = error("não usado no teste")
    }

    private object IdleAddressSearch : AddressSearch {
        override suspend fun addressFor(point: GeoPoint): String = error("não usado no teste")

        override suspend fun search(query: String) = emptyList<com.oncheck.app.domain.model.ExpenseLocation>()
    }
}
