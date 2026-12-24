package com.oncheck.app.ui.screens.welcome

import com.oncheck.app.R
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.GuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class WelcomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = FakeRemoteAuthDataSource()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `continuing as guest stores the choice and releases the screen`() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val chosen = MutableStateFlow(false)
            val store =
                object : GuestModeStore {
                    override val chosen = chosen

                    override suspend fun markChosen() {
                        gate.await()
                        chosen.value = true
                    }
                }
            val sessionManager = SessionManagerImpl(auth, store)
            val viewModel = WelcomeViewModel(sessionManager)
            assertFalse(viewModel.uiState.value.guestReady)

            viewModel.continueAsGuest()
            runCurrent()
            assertTrue(viewModel.uiState.value.isWorking)
            gate.complete(Unit)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.guestReady)
            assertFalse(state.isWorking)
            assertNull(state.errorRes)
            assertEquals(Session.Guest, sessionManager.session.first())
            assertEquals(0, auth.callCount)
        }

    @Test
    fun `a failure to store the choice shows an error and keeps the screen`() =
        runTest(dispatcher) {
            val failing =
                object : GuestModeStore {
                    override val chosen = flowOf(false)

                    override suspend fun markChosen() = throw IOException("disco cheio")
                }
            val viewModel = WelcomeViewModel(SessionManagerImpl(auth, failing))

            viewModel.continueAsGuest()
            runCurrent()

            val state = viewModel.uiState.value
            assertFalse(state.guestReady)
            assertFalse(state.isWorking)
            assertEquals(R.string.welcome_error_guest, state.errorRes)
        }
}
