package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.repository.PaymentReceiptRepository
import com.oncheck.app.domain.repository.ReceiptImage
import com.oncheck.app.testing.FakeFamilyRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.FakeSharedExpenseRepository
import com.oncheck.app.testing.authenticatedSession
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyExpenseDetailViewModelTest {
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
    fun `the detail stays loading while the session is loading`() =
        runTest(dispatcher) {
            val viewModel =
                FamilyExpenseDetailViewModel(
                    SavedStateHandle(mapOf("expenseId" to "missing")),
                    FakeSessionManager(Session.Loading),
                    FakeFamilyRepository(),
                    FakeSharedExpenseRepository(),
                    FakeReceipts(),
                )

            viewModel.uiState.test {
                assertEquals(UiState.Loading, awaitItem())
                runCurrent()
                assertEquals(UiState.Loading, viewModel.uiState.value)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `an authenticated member sees the shared expense`() =
        runTest(dispatcher) {
            val env = environment()
            val viewModel = env.viewModel()

            viewModel.uiState.test {
                assertEquals(UiState.Loading, awaitItem())
                runCurrent()
                val state = awaitItem() as UiState.Success
                assertEquals("Aluguel", state.data.title)
                assertEquals(10_000L, state.data.amountCents)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a guest is asked to sign in`() =
        runTest(dispatcher) {
            val viewModel =
                FamilyExpenseDetailViewModel(
                    SavedStateHandle(mapOf("expenseId" to "missing")),
                    FakeSessionManager(Session.Guest),
                    FakeFamilyRepository(),
                    FakeSharedExpenseRepository(),
                    FakeReceipts(),
                )

            viewModel.uiState.test {
                skipItems(1)
                runCurrent()
                val state = awaitItem() as UiState.Error
                assertEquals("Entre na sua conta para dividir com a família.", state.message)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a missing expense shows not found`() =
        runTest(dispatcher) {
            val viewModel =
                FamilyExpenseDetailViewModel(
                    SavedStateHandle(mapOf("expenseId" to "missing")),
                    FakeSessionManager(authenticatedSession("user-1")),
                    FakeFamilyRepository(),
                    FakeSharedExpenseRepository(),
                    FakeReceipts(),
                )

            viewModel.uiState.test {
                skipItems(1)
                runCurrent()
                val state = awaitItem() as UiState.Error
                assertEquals("Despesa não encontrada.", state.message)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private suspend fun environment(): Env {
        val families = FakeFamilyRepository()
        val expenses = FakeSharedExpenseRepository()
        val family = families.createFamily("Casa", "user-1")
        val member = families.observeMembers(family.id).first().single()
        val expense =
            SharedExpense(
                familyId = family.id,
                title = "Aluguel",
                amountCents = 10_000,
                recurrence = Recurrence.ONCE,
                registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
                createdBy = "user-1",
            )
        val cycle =
            SharedExpenseCycle(
                sharedExpenseId = expense.id,
                competenceYear = 2026,
                competenceMonth = 12,
                dueAt = 5_000,
            )
        expenses.saveExpenseWithCycle(expense, cycle, "user-1")
        expenses.replaceShares(
            cycle.id,
            listOf(Share(cycleId = cycle.id, memberId = member.id, amountCents = 10_000)),
        )
        return Env(families, expenses, expense.id)
    }

    private data class Env(
        val families: FakeFamilyRepository,
        val expenses: FakeSharedExpenseRepository,
        val expenseId: String,
    ) {
        fun viewModel() =
            FamilyExpenseDetailViewModel(
                SavedStateHandle(mapOf("expenseId" to expenseId)),
                FakeSessionManager(authenticatedSession("user-1")),
                families,
                expenses,
                FakeReceipts(),
            )
    }

    private class FakeReceipts : PaymentReceiptRepository {
        override suspend fun saveLocal(
            sourceUri: String,
            paymentId: String,
        ): String = "/tmp/$paymentId.jpg"

        override suspend fun deleteLocal(paymentId: String) = Unit

        override suspend fun upload(
            familyId: String,
            paymentId: String,
            actorUserId: String,
        ): String = "remote/$paymentId.jpg"

        override suspend fun resolveImage(
            familyId: String,
            paymentId: String,
            storedPath: String,
            actorUserId: String,
        ): ReceiptImage = ReceiptImage(localPath = storedPath, signedUrl = null)

        override suspend fun retryUpload(
            familyId: String,
            paymentId: String,
            storedPath: String?,
            actorUserId: String,
        ): String? = storedPath

        override suspend fun deleteForExpense(
            expenseId: String,
            familyId: String,
            actorUserId: String,
        ) = Unit
    }
}
