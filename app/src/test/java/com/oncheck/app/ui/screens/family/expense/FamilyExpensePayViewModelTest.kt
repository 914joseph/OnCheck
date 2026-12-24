package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.repository.PaymentReceiptRepository
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.ReceiptImage
import com.oncheck.app.domain.repository.SharedExpenseRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyExpensePayViewModelTest {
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
    fun `loading the payment form then confirming records the payment`() =
        runTest(dispatcher) {
            val env = environment()
            val viewModel = env.viewModel()

            assertEquals(UiState.Loading, viewModel.uiState.value)
            runCurrent()

            val loaded = (viewModel.uiState.value as UiState.Success).data
            assertEquals("Aluguel", loaded.title)
            assertEquals(10_000L, loaded.amountCents)
            assertFalse(loaded.completed)

            viewModel.confirm()
            runCurrent()

            val done = (viewModel.uiState.value as UiState.Success).data
            assertTrue(done.completed)
            assertFalse(done.isSubmitting)
            assertEquals(
                1,
                env.expenses
                    .observePayments(env.cycleId)
                    .first()
                    .size,
            )
        }

    @Test
    fun `a guest cannot open the payment form`() =
        runTest(dispatcher) {
            val viewModel =
                FamilyExpensePayViewModel(
                    SavedStateHandle(mapOf("expenseId" to "missing")),
                    FakeSessionManager(),
                    FakeFamilyRepository(),
                    FakeSharedExpenseRepository(),
                    FakeProfiles(),
                    FakeReceipts(),
                )
            runCurrent()

            val state = viewModel.uiState.value as UiState.Error
            assertEquals("Entre na sua conta para dividir com a família.", state.message)
        }

    @Test
    fun `a failed payment keeps the form open with a message`() =
        runTest(dispatcher) {
            val env = environment()
            val viewModel = env.viewModel(FailingExpenses(env.expenses))
            runCurrent()

            viewModel.confirm()
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertFalse(content.completed)
            assertEquals("Não foi possível registrar o pagamento.", content.errorMessage)
            assertTrue(
                env.expenses
                    .observePayments(env.cycleId)
                    .first()
                    .isEmpty(),
            )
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
        return Env(families, expenses, expense.id, cycle.id)
    }

    private data class Env(
        val families: FakeFamilyRepository,
        val expenses: FakeSharedExpenseRepository,
        val expenseId: String,
        val cycleId: String,
    ) {
        fun viewModel(shared: SharedExpenseRepository = expenses) =
            FamilyExpensePayViewModel(
                SavedStateHandle(mapOf("expenseId" to expenseId)),
                FakeSessionManager(authenticatedSession("user-1")),
                families,
                shared,
                FakeProfiles(),
                FakeReceipts(),
            )
    }

    private class FailingExpenses(
        private val delegate: FakeSharedExpenseRepository,
    ) : SharedExpenseRepository by delegate {
        override suspend fun recordOnePaysForAllPayment(
            cycleId: String,
            actorUserId: String,
            payerMemberId: String,
            paidAt: Long,
            receiptPhotoPath: String?,
            payerDisplayName: String,
            paymentId: String,
            now: Long,
        ) = throw IOException("Não foi possível registrar o pagamento.")
    }

    private class FakeProfiles : ProfileRepository {
        override suspend fun load() = UserProfile(displayName = "Ana", avatarJpeg = null)

        override suspend fun cachedDisplay() = null

        override suspend fun peekCachedDisplay() = null

        override suspend fun clearCachedDisplay() = Unit

        override suspend fun updateDisplayName(raw: String) = raw

        override suspend fun updateAvatar(jpeg: ByteArray) = Unit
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
