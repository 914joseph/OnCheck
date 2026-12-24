package com.oncheck.app.ui.screens.family.expense

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.SplitMethod
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.repository.ProfileRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyExpenseSplitViewModelTest {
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
    fun `uiState starts loading then shows the split and a missing expense is an error`() =
        runTest(dispatcher) {
            val env = environment(amountCents = 3_000, extraMembers = 1)
            val viewModel = env.viewModel()

            assertEquals(UiState.Loading, viewModel.uiState.value)
            runCurrent()
            val content = (viewModel.uiState.value as UiState.Success).data
            assertEquals("Conta", content.title)

            val missing =
                FamilyExpenseSplitViewModel(
                    SavedStateHandle(mapOf("expenseId" to "missing")),
                    FakeSessionManager(authenticatedSession("user-1")),
                    env.families,
                    env.expenses,
                    FakeProfiles(),
                )
            runCurrent()
            assertEquals("Despesa não encontrada.", (missing.uiState.value as UiState.Error).message)
        }

    @Test
    fun `equal split of 100 among three members keeps the leftover cent`() =
        runTest(dispatcher) {
            val env = environment(amountCents = 100, extraMembers = 2)
            val viewModel = env.viewModel()
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertEquals(listOf(34L, 33L, 33L), content.participants.map { it.previewCents })
            assertTrue(content.remainderNote)

            viewModel.save()
            runCurrent()

            val shares = env.expenses.observeShares(env.cycleId).first()
            assertEquals(100L, shares.sumOf { it.amountCents })
            assertEquals(
                SplitMethod.EQUAL,
                env.expenses
                    .observeExpense(env.expenseId)
                    .first()
                    ?.splitMethod,
            )
        }

    @Test
    fun `amount and percent splits must close the total`() =
        runTest(dispatcher) {
            val env = environment(amountCents = 10_000, extraMembers = 1)
            val viewModel = env.viewModel()
            runCurrent()
            val ids = (viewModel.uiState.value as UiState.Success).data.participants.map { it.memberId }

            viewModel.onMethod(SplitMethod.BY_AMOUNT)
            viewModel.onAmountChange(ids[0], "4000")
            viewModel.onAmountChange(ids[1], "5000")
            viewModel.save()
            runCurrent()
            assertEquals(
                "A soma das cotas deve ser igual ao total.",
                (viewModel.uiState.value as UiState.Success).data.errorMessage,
            )

            viewModel.onAmountChange(ids[1], "6000")
            viewModel.save()
            runCurrent()
            assertEquals(
                10_000L,
                env.expenses
                    .observeShares(env.cycleId)
                    .first()
                    .sumOf { it.amountCents },
            )

            val percentViewModel = env.viewModel()
            runCurrent()
            percentViewModel.onMethod(SplitMethod.BY_PERCENT)
            percentViewModel.onPercentChange(ids[0], "40")
            percentViewModel.onPercentChange(ids[1], "60")
            percentViewModel.save()
            runCurrent()
            assertEquals(
                10_000L,
                env.expenses
                    .observeShares(env.cycleId)
                    .first()
                    .sumOf { it.amountCents },
            )
            assertEquals(
                SplitMethod.BY_PERCENT,
                env.expenses
                    .observeExpense(env.expenseId)
                    .first()
                    ?.splitMethod,
            )
        }

    @Test
    fun `removing the last participant is refused`() =
        runTest(dispatcher) {
            val env = environment(amountCents = 100, extraMembers = 0)
            val viewModel = env.viewModel()
            runCurrent()
            val only = (viewModel.uiState.value as UiState.Success).data.participants.single()

            viewModel.onToggle(only.memberId)
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertTrue(content.participants.single().selected)
            assertEquals("Informe ao menos um participante.", content.errorMessage)
        }

    @Test
    fun `each pays own keeps the per person amount on every selected member`() =
        runTest(dispatcher) {
            val env = environment(amountCents = 1_500, extraMembers = 1, mode = RegistrationMode.EACH_PAYS_OWN)
            val viewModel = env.viewModel()
            runCurrent()

            val content = (viewModel.uiState.value as UiState.Success).data
            assertEquals(RegistrationMode.EACH_PAYS_OWN, content.mode)
            assertEquals(listOf(1_500L, 1_500L), content.participants.map { it.previewCents })

            viewModel.save()
            runCurrent()

            val shares = env.expenses.observeShares(env.cycleId).first()
            assertEquals(2, shares.size)
            assertTrue(shares.all { it.amountCents == 1_500L })
        }

    private suspend fun environment(
        amountCents: Long,
        extraMembers: Int,
        mode: RegistrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
    ): Env {
        val families = FakeFamilyRepository()
        val expenses = FakeSharedExpenseRepository()
        val family = families.createFamily("Casa", "user-1")
        repeat(extraMembers) { index ->
            families.saveMember(
                FamilyMember(familyId = family.id, userId = "user-${index + 2}", role = FamilyRole.MEMBER),
            )
        }
        val expense =
            SharedExpense(
                familyId = family.id,
                title = "Conta",
                amountCents = amountCents,
                recurrence = Recurrence.ONCE,
                registrationMode = mode,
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
        return Env(families, expenses, expense.id, cycle.id)
    }

    private data class Env(
        val families: FakeFamilyRepository,
        val expenses: FakeSharedExpenseRepository,
        val expenseId: String,
        val cycleId: String,
    ) {
        fun viewModel() =
            FamilyExpenseSplitViewModel(
                SavedStateHandle(mapOf("expenseId" to expenseId)),
                FakeSessionManager(authenticatedSession("user-1")),
                families,
                expenses,
                FakeProfiles(),
            )
    }
}

private class FakeProfiles : ProfileRepository {
    override suspend fun load() = UserProfile(displayName = "Ana", avatarJpeg = null)

    override suspend fun cachedDisplay() = null

    override suspend fun peekCachedDisplay() = null

    override suspend fun clearCachedDisplay() = Unit

    override suspend fun updateDisplayName(raw: String) = raw

    override suspend fun updateAvatar(jpeg: ByteArray) = Unit
}
