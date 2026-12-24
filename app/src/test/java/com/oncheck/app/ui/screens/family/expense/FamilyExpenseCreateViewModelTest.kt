package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.FamilyRepository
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
                )
            runCurrent()

            assertEquals("Padaria", viewModel.state.value.title)
            assertEquals("45,90", viewModel.state.value.amount)
            assertEquals("2026-12-18", viewModel.state.value.date)
        }

    private fun createViewModel(
        families: FakeFamilyRepository,
        expenses: FakeSharedExpenseRepository,
        familyId: String,
    ) = FamilyExpenseCreateViewModel(
        SavedStateHandle(mapOf("familyId" to familyId, "title" to "", "amountCents" to -1L, "date" to "")),
        FakeSessionManager(authenticatedSession("user-1")),
        families,
        expenses,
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
