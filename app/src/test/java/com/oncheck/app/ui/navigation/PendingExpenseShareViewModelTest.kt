package com.oncheck.app.ui.navigation

import app.cash.turbine.test
import com.oncheck.app.domain.model.ExpenseShareLink
import com.oncheck.app.domain.model.ExpenseShareRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PendingExpenseShareViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val token = "A".repeat(ExpenseShareRules.TOKEN_LENGTH)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `offer publishes the link and consume clears it`() =
        runTest(dispatcher) {
            val pending = PendingExpenseShareLink()
            val viewModel = PendingExpenseShareViewModel(pending)

            viewModel.link.test {
                assertNull(awaitItem())
                pending.offer("oncheck://nota?token=$token")
                val published = awaitItem()
                assertTrue(published is ExpenseShareLink.Token)
                assertEquals(token, (published as ExpenseShareLink.Token).token)
                assertEquals(published, viewModel.consume())
                assertNull(awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a url that is not a note leaves the link empty`() =
        runTest(dispatcher) {
            val pending = PendingExpenseShareLink()
            val viewModel = PendingExpenseShareViewModel(pending)

            pending.offer("https://example.test/outra")

            assertNull(viewModel.link.value)
            assertNull(viewModel.consume())
        }
}
