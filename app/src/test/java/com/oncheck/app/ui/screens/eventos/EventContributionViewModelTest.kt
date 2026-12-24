package com.oncheck.app.ui.screens.eventos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.oncheck.app.data.local.ContributionPhotoStore
import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.testing.FakeEventRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EventContributionViewModelTest {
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
    fun `loading starts true then finishes and a read failure fills the message`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = contributionViewModel(repository, series.id)

            assertTrue(viewModel.state.value.isLoading)
            runCurrent()
            assertFalse(viewModel.state.value.isLoading)

            val failing = FakeEventRepository()
            failing.readError = java.io.IOException("Não foi possível carregar o aporte.")
            val failedSeries = failing.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val failed = contributionViewModel(failing, failedSeries.id)
            runCurrent()
            assertFalse(failed.state.value.isLoading)
            assertEquals("Não foi possível carregar o aporte.", failed.state.value.errorMessage)
        }

    @Test
    fun `a value without a photo raises the collected amount`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.saveLimit(edition.id, EventLimitKind.META, 5000)
            val viewModel = contributionViewModel(repository, series.id)
            runCurrent()
            viewModel.onAmountChange("20,00")

            viewModel.save()
            runCurrent()

            val contribution = repository.observeContributions(edition.id).first().single()
            assertEquals(2000L, contribution.amountCents)
            assertNull(contribution.photoPath)
            assertEquals(2000L, repository.getTotals(edition.id).raisedCents)
            assertEquals(1, repository.observeLimits(edition.id).first().size)
            assertTrue(viewModel.state.value.saved)
        }

    @Test
    fun `a photo is stored with the contribution`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            val viewModel = contributionViewModel(repository, series.id)
            runCurrent()
            viewModel.onAmountChange("20,00")
            viewModel.onPhotoSelected(samplePhoto().path)

            viewModel.save()
            val contribution = awaitContributionWithPhoto(repository, edition.id, viewModel)
            assertEquals(2000L, contribution.amountCents)
            val photoPath = requireNotNull(contribution.photoPath)
            assertTrue(photoPath.contains("contributions"))
            assertTrue(File(photoPath).exists())
            assertEquals(2000L, repository.getTotals(edition.id).raisedCents)
        }

    @Test
    fun `an empty amount does not create a contribution`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val viewModel = contributionViewModel(repository, series.id)
            runCurrent()

            viewModel.save()
            runCurrent()

            assertEquals("Informe o valor do aporte.", viewModel.state.value.errorMessage)
            val edition = repository.observeEditions(series.id).first().single()
            assertTrue(repository.observeContributions(edition.id).first().isEmpty())
        }

    @Test
    fun `a contribution does not change the month total`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val expenses =
                listOf(
                    Expense(
                        id = "despesa-1",
                        merchantName = "Padaria",
                        amountCents = 150,
                        date = 12L,
                        category = ExpenseCategory.ALIMENTACAO,
                    ),
                )
            val viewModel = contributionViewModel(repository, series.id)
            runCurrent()
            viewModel.onAmountChange("20,00")
            viewModel.save()
            runCurrent()

            val edition = repository.observeEditions(series.id).first().single()
            val contributions = repository.observeContributions(edition.id).first()
            assertEquals(150L, EventRules.monthTotalCents(expenses, contributions))
            assertEquals(2000L, contributions.single().amountCents)
        }

    @Test
    fun `a closed edition refuses a new contribution`() =
        runTest(dispatcher) {
            val repository = FakeEventRepository()
            val series = repository.createPersonalSeries("Viagem", EventRecurrence.UNICA, 10L, 20L)
            val edition = repository.observeEditions(series.id).first().single()
            repository.closeEdition(edition.id)
            val viewModel = contributionViewModel(repository, series.id)
            runCurrent()
            viewModel.onAmountChange("20,00")

            viewModel.save()
            runCurrent()

            assertEquals("Este evento não aceita nota nova.", viewModel.state.value.errorMessage)
            assertTrue(repository.observeContributions(edition.id).first().isEmpty())
            assertEquals(EventEditionStatus.ENCERRADO, repository.observeEdition(edition.id).first()?.status)
        }

    private suspend fun TestScope.awaitContributionWithPhoto(
        repository: FakeEventRepository,
        editionId: String,
        viewModel: EventContributionViewModel,
    ): EventContribution {
        repeat(100) {
            runCurrent()
            val contribution = repository.observeContributions(editionId).first().singleOrNull()
            if (contribution?.photoPath != null) return contribution
            if (viewModel.state.value.errorMessage != null) {
                throw AssertionError(viewModel.state.value.errorMessage)
            }
            Thread.sleep(50)
        }
        throw AssertionError("A foto do aporte não foi gravada.")
    }

    private fun contributionViewModel(
        repository: FakeEventRepository,
        seriesId: String,
    ): EventContributionViewModel {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return EventContributionViewModel(
            SavedStateHandle(mapOf("seriesId" to seriesId)),
            repository,
            ContributionPhotoStore(context),
        )
    }

    private fun samplePhoto(): File {
        val bitmap = Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.GREEN)
        val source = File.createTempFile("aporte", ".jpg")
        FileOutputStream(source).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        return source
    }
}
