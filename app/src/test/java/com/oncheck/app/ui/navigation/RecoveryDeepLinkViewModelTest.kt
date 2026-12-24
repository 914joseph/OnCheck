package com.oncheck.app.ui.navigation

import app.cash.turbine.test
import com.oncheck.app.domain.model.RecoveryLink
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
class RecoveryDeepLinkViewModelTest {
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
    fun `a recovery url publishes the code`() =
        runTest(dispatcher) {
            val pending = PendingRecoveryLink()
            val viewModel = RecoveryDeepLinkViewModel(pending)

            viewModel.link.test {
                assertNull(awaitItem())
                pending.offer("oncheck://redefinir-senha?code=abc123")
                val published = awaitItem()
                assertTrue(published is RecoveryLink.Code)
                assertEquals("abc123", (published as RecoveryLink.Code).code)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a url that is not recovery leaves the link empty`() =
        runTest(dispatcher) {
            val pending = PendingRecoveryLink()
            val viewModel = RecoveryDeepLinkViewModel(pending)

            pending.offer("oncheck://nota?t=abc")

            assertNull(viewModel.link.value)
        }
}
