package com.oncheck.app.ui.screens.share

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.oncheck.app.domain.model.ExpenseShareClosedReason
import com.oncheck.app.domain.model.ExpenseShareLookup
import com.oncheck.app.domain.model.ExpenseShareRules
import com.oncheck.app.domain.model.ExpenseShareSnapshot
import com.oncheck.app.testing.FakeExpenseShareRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
import com.oncheck.app.ui.common.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedNoteViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val token = "A".repeat(ExpenseShareRules.TOKEN_LENGTH)
    private val snapshot =
        ExpenseShareSnapshot(
            merchantName = "Padaria",
            amountCents = 1_250,
            date = 1L,
            categoryLabel = "Alimentação",
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `uiState starts loading before the link opens`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val shares = FakeExpenseShareRepository().also { it.openShare(token, snapshot) }
            val viewModel = viewModel(shares, FakeSessionManager())

            assertEquals(UiState.Loading, viewModel.uiState.value)
            runCurrent()
            assertEquals("Padaria", (viewModel.uiState.value as UiState.Success).data.snapshot.merchantName)
            Dispatchers.setMain(dispatcher)
        }

    @Test
    fun `open link shows the snapshot without requiring a session`() =
        runTest {
            val shares = FakeExpenseShareRepository().also { it.openShare(token, snapshot) }
            val viewModel = viewModel(shares, FakeSessionManager())

            val state = viewModel.uiState.value as UiState.Success
            assertEquals("Padaria", state.data.snapshot.merchantName)
            assertEquals(1_250L, state.data.snapshot.amountCents)
        }

    @Test
    fun `invalid expired and revoked links have a message`() =
        runTest {
            val invalid = viewModel(FakeExpenseShareRepository(), FakeSessionManager(), invalid = true)
            assertEquals("Este link não é válido.", (invalid.uiState.value as UiState.Error).message)

            val expiredShares =
                FakeExpenseShareRepository().also {
                    it.lookup = ExpenseShareLookup.Closed(ExpenseShareClosedReason.EXPIRED)
                }
            val expired = viewModel(expiredShares, FakeSessionManager())
            assertEquals("Este link expirou.", (expired.uiState.value as UiState.Error).message)

            val revokedShares =
                FakeExpenseShareRepository().also {
                    it.lookup = ExpenseShareLookup.Closed(ExpenseShareClosedReason.REVOKED)
                }
            val revoked = viewModel(revokedShares, FakeSessionManager())
            assertEquals("Este link foi revogado.", (revoked.uiState.value as UiState.Error).message)
        }

    @Test
    fun `guest cannot import and signed in user imports once`() =
        runTest {
            val shares = FakeExpenseShareRepository().also { it.openShare(token, snapshot) }
            val signed =
                viewModel(shares, FakeSessionManager(authenticatedSession("user-2")))
            signed.importNote()
            assertEquals(1, shares.importCount)
            signed.importNote()
            assertEquals(1, shares.importCount)
            assertEquals("imported-1", (signed.importState.value as UiState.Success).data)

            val restored =
                viewModel(
                    shares,
                    FakeSessionManager(authenticatedSession("user-2")),
                    saved =
                        SavedStateHandle(
                            mapOf(
                                "token" to token,
                                "invalid" to false,
                                SharedNoteViewModel.IMPORTED_ID_KEY to "already",
                            ),
                        ),
                )
            restored.importNote()
            assertEquals(1, shares.importCount)
            assertEquals("already", (restored.importState.value as UiState.Success).data)
        }

    @Test
    fun `import failure keeps the button available`() =
        runTest {
            val shares =
                FakeExpenseShareRepository().also {
                    it.openShare(token, snapshot)
                    it.importError = "Não foi possível importar a nota."
                }
            val viewModel = viewModel(shares, FakeSessionManager(authenticatedSession("user-2")))
            viewModel.importNote()
            assertTrue(viewModel.importState.value is UiState.Error)
            shares.importError = null
            viewModel.importNote()
            assertEquals(2, shares.importCount)
            assertEquals("imported-1", (viewModel.importState.value as UiState.Success).data)
        }

    private fun viewModel(
        shares: FakeExpenseShareRepository,
        session: FakeSessionManager,
        invalid: Boolean = false,
        saved: SavedStateHandle =
            SavedStateHandle(
                mapOf(
                    "token" to token,
                    "invalid" to invalid,
                ),
            ),
    ): SharedNoteViewModel {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return SharedNoteViewModel(saved, shares, session, context)
    }
}
