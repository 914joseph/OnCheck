package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.testing.FakeEventRepository
import com.oncheck.app.testing.FakeFamilyRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.FakeSharedExpenseRepository
import com.oncheck.app.testing.authenticatedSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyExpenseCreateViewModelTest {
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
    fun `session loading keeps the form loading then families arrive or a read fails`() =
        runTest(dispatcher) {
            val families = FakeFamilyRepository()
            val family = families.createFamily("Casa", "user-1")
            val loading =
                FamilyExpenseCreateViewModel(
                    SavedStateHandle(
                        mapOf("familyId" to family.id, "title" to "", "amountCents" to -1L, "date" to ""),
                    ),
                    FakeSessionManager(Session.Loading),
                    families,
                    FakeSharedExpenseRepository(),
                    FakeEventRepository(),
                )
            runCurrent()
            assertTrue(loading.state.value.isLoading)

            val viewModel = createViewModel(families, FakeSharedExpenseRepository(), family.id)
            runCurrent()
            assertFalse(viewModel.state.value.isLoading)
            assertEquals(
                listOf("Casa"),
                viewModel.state.value.families
                    .map { it.name },
            )

            val failing =
                FamilyExpenseCreateViewModel(
                    SavedStateHandle(
                        mapOf("familyId" to family.id, "title" to "", "amountCents" to -1L, "date" to ""),
                    ),
                    FakeSessionManager(authenticatedSession("user-1")),
                    FailingFamilies(families),
                    FakeSharedExpenseRepository(),
                    FakeEventRepository(),
                )
            runCurrent()
            assertFalse(failing.state.value.isLoading)
            assertEquals("Não foi possível carregar a família.", failing.state.value.errorMessage)
        }

    @Test
    fun `saving stores the expense and the cycle`() =
        runTest(dispatcher) {
            val families = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = families.createFamily("Casa", "user-1")
            val viewModel = createViewModel(families, expenses, family.id)
            runCurrent()

            viewModel.onTitleChange("Mercado")
            viewModel.onAmountChange("1000")
            viewModel.onDateChange("2026-12-20")
            viewModel.onDueDateChange("2026-12-25")
            viewModel.save()
            runCurrent()

            val expense = expenses.observeExpenses(family.id).first().single()
            val cycle = expenses.observeCycles(expense.id).first().single()
            assertEquals("Mercado", expense.title)
            assertEquals(1_000L, expense.amountCents)
            assertEquals(2026, cycle.competenceYear)
            assertEquals(12, cycle.competenceMonth)
            assertEquals(expense.id, viewModel.state.value.completedExpenseId)
        }

    @Test
    fun `each pays own stores the per person amount and the cycle`() =
        runTest(dispatcher) {
            val families = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = families.createFamily("Casa", "user-1")
            val viewModel = createViewModel(families, expenses, family.id)
            runCurrent()

            viewModel.onModeChange(RegistrationMode.EACH_PAYS_OWN)
            viewModel.onTitleChange("Internet")
            viewModel.onAmountChange("1500")
            viewModel.onDateChange("2026-12-20")
            viewModel.onDueDateChange("2026-12-25")
            viewModel.save()
            runCurrent()

            val expense = expenses.observeExpenses(family.id).first().single()
            val cycle = expenses.observeCycles(expense.id).first().single()
            assertEquals(RegistrationMode.EACH_PAYS_OWN, expense.registrationMode)
            assertEquals(1_500L, expense.amountCents)
            assertEquals(2026, cycle.competenceYear)
            assertEquals(12, cycle.competenceMonth)
            assertEquals(expense.id, viewModel.state.value.completedExpenseId)
        }

    @Test
    fun `an empty title does not create the expense`() =
        runTest(dispatcher) {
            val families = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = families.createFamily("Casa", "user-1")
            val viewModel = createViewModel(families, expenses, family.id)
            runCurrent()

            viewModel.onAmountChange("1000")
            viewModel.save()
            runCurrent()

            assertEquals("Informe o título da despesa.", viewModel.state.value.errorMessage)
            assertNull(viewModel.state.value.completedExpenseId)
            assertTrue(expenses.observeExpenses(family.id).first().isEmpty())
        }

    @Test
    fun `an invalid due date does not create the expense`() =
        runTest(dispatcher) {
            val families = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = families.createFamily("Casa", "user-1")
            val viewModel = createViewModel(families, expenses, family.id)
            runCurrent()

            viewModel.onModeChange(RegistrationMode.EACH_PAYS_OWN)
            viewModel.onTitleChange("Internet")
            viewModel.onAmountChange("1500")
            viewModel.onDueDateChange("prazo")
            viewModel.save()
            runCurrent()

            assertEquals("Informe um prazo válido.", viewModel.state.value.errorMessage)
            assertTrue(expenses.observeExpenses(family.id).first().isEmpty())
        }

    @Test
    fun `an invalid amount does not create the expense`() =
        runTest(dispatcher) {
            val families = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val family = families.createFamily("Casa", "user-1")
            val viewModel = createViewModel(families, expenses, family.id)
            runCurrent()

            viewModel.onTitleChange("Internet")
            viewModel.onAmountChange("")
            viewModel.save()
            runCurrent()

            assertEquals("Informe o valor da despesa.", viewModel.state.value.errorMessage)
            assertTrue(expenses.observeExpenses(family.id).first().isEmpty())
        }

    @Test
    fun `the review prefill keeps the extracted total`() =
        runTest(dispatcher) {
            val families = FakeFamilyRepository()
            val family = families.createFamily("Casa", "user-1")
            val viewModel =
                FamilyExpenseCreateViewModel(
                    SavedStateHandle(
                        mapOf(
                            "familyId" to family.id,
                            "title" to "Padaria",
                            "amountCents" to 4590L,
                            "date" to "2026-12-18",
                        ),
                    ),
                    FakeSessionManager(authenticatedSession("user-1")),
                    families,
                    FakeSharedExpenseRepository(),
                    FakeEventRepository(),
                )
            runCurrent()

            assertEquals("Padaria", viewModel.state.value.title)
            assertEquals("45,90", viewModel.state.value.amount)
            assertEquals("2026-12-18", viewModel.state.value.date)
        }

    @Test
    fun `an expense born from a family event stage makes the stage point to it`() =
        runTest(dispatcher) {
            val families = FakeFamilyRepository()
            val expenses = FakeSharedExpenseRepository()
            val base = FakeEventRepository()
            val family = families.createFamily("Casa", "user-1")
            base.seedActiveMember(family.id, "user-1")
            // O fake de eventos só aceita apontar para despesa que conhece. A despesa nasce no
            // outro fake, então ela é registrada aqui no momento de apontar.
            val events =
                object : EventRepository by base {
                    override suspend fun attachSharedExpense(
                        stageId: String,
                        sharedExpenseId: String,
                        now: Long,
                    ): EventStage {
                        base.seedSharedExpense(sharedExpenseId, family.id, 0L)
                        return base.attachSharedExpense(stageId, sharedExpenseId, now)
                    }
                }
            val series = events.createFamilySeries(family.id, "user-1", "Churrasco", EventRecurrence.UNICA, 1L, 2L)
            val editionId =
                events
                    .observeEditions(series.id)
                    .first()
                    .single()
                    .id
            events.saveStage(EventStage(editionId = editionId, name = "Carne", plannedAmountCents = 5000, dueAt = 2L))
            val stage = events.observeStages(editionId).first().single()
            val viewModel =
                FamilyExpenseCreateViewModel(
                    SavedStateHandle(
                        mapOf(
                            "familyId" to family.id,
                            "title" to "Carne",
                            "amountCents" to 5000L,
                            "date" to "2026-12-24",
                            "stageId" to stage.id,
                            "seriesId" to series.id,
                            "mode" to "EACH_PAYS_OWN",
                        ),
                    ),
                    FakeSessionManager(authenticatedSession("user-1")),
                    families,
                    expenses,
                    events,
                )
            runCurrent()

            viewModel.save()
            runCurrent()

            val created = expenses.observeExpenses(family.id).first().single()
            assertEquals(RegistrationMode.EACH_PAYS_OWN, created.registrationMode)
            val pointed = events.observeStages(editionId).first().single()
            assertEquals(created.id, pointed.sharedExpenseId)
            // A etapa aponta; o previsto não vira o valor da despesa.
            assertEquals(5000L, pointed.plannedAmountCents)
        }

    private fun createViewModel(
        families: FakeFamilyRepository,
        expenses: FakeSharedExpenseRepository,
        familyId: String,
        events: FakeEventRepository = FakeEventRepository(),
    ) = FamilyExpenseCreateViewModel(
        SavedStateHandle(mapOf("familyId" to familyId, "title" to "", "amountCents" to -1L, "date" to "")),
        FakeSessionManager(authenticatedSession("user-1")),
        families,
        expenses,
        events,
    )
}

private class FailingFamilies(
    private val delegate: FakeFamilyRepository,
) : FamilyRepository by delegate {
    override fun observeFamilies(userId: String): Flow<List<Family>> =
        flow {
            throw IllegalStateException("Não foi possível carregar a família.")
        }
}
