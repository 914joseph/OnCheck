package com.oncheck.app.ui.screens.review

import androidx.lifecycle.SavedStateHandle
import com.oncheck.app.domain.location.LocationException
import com.oncheck.app.domain.location.LocationFailure
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.LocationProvider
import com.oncheck.app.testing.FakeExpenseRepository
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseEditViewModelTest {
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
    fun `loading fills the form and saving updates the expense`() =
        runTest(dispatcher) {
            val expense = expense()
            val repository = FakeExpenseRepository(initialExpenses = listOf(expense))
            val viewModel = viewModel(repository, expense.id)

            assertEquals(UiState.Loading, viewModel.uiState.value)
            runCurrent()

            assertEquals(UiState.Success(false), viewModel.uiState.value)
            assertEquals("Padaria", viewModel.formState.value.merchantName)
            assertEquals("12,50", viewModel.formState.value.amount)
            assertTrue(viewModel.formLoaded.value)

            viewModel.updateForm(viewModel.formState.value.copy(merchantName = "Mercado", amount = "20,00"))
            viewModel.save()
            assertEquals(UiState.Loading, viewModel.uiState.value)
            runCurrent()

            assertEquals(UiState.Success(true), viewModel.uiState.value)
            assertEquals("Mercado", repository.updated.single().merchantName)
            assertEquals(2_000L, repository.updated.single().amountCents)
        }

    @Test
    fun `a missing expense shows an error`() =
        runTest(dispatcher) {
            val viewModel = viewModel(FakeExpenseRepository(), "missing")
            runCurrent()

            val state = viewModel.uiState.value as UiState.Error
            assertEquals("A despesa não existe mais.", state.message)
        }

    @Test
    fun `a failed save shows a portuguese message`() =
        runTest(dispatcher) {
            val expense = expense()
            val repository =
                FakeExpenseRepository(
                    initialExpenses = listOf(expense),
                    updateError = IOException("Não foi possível salvar a despesa."),
                )
            val viewModel = viewModel(repository, expense.id)
            runCurrent()

            viewModel.save()
            runCurrent()

            val state = viewModel.uiState.value as UiState.Error
            assertEquals("Não foi possível salvar a despesa.", state.message)
            assertTrue(repository.updated.isEmpty())
        }

    private fun viewModel(
        repository: FakeExpenseRepository,
        id: String,
    ) = ExpenseEditViewModel(
        SavedStateHandle(mapOf("id" to id)),
        repository,
        FakeLocationProvider(),
        FakeAddressSearch(),
    )

    private fun expense() =
        Expense(
            id = "expense-1",
            merchantName = "Padaria",
            amountCents = 1_250,
            date = 1_700_000_000_000,
            category = ExpenseCategory.ALIMENTACAO,
        )

    private class FakeLocationProvider : LocationProvider {
        override fun hasPermission(): Boolean = false

        override suspend fun currentLocation(): GeoPoint = throw AssertionError("sem GPS no teste")
    }

    private class FakeAddressSearch : AddressSearch {
        override suspend fun addressFor(point: GeoPoint): String =
            throw LocationException(LocationFailure.ADDRESS_UNAVAILABLE)

        override suspend fun search(query: String): List<ExpenseLocation> = emptyList()
    }
}
