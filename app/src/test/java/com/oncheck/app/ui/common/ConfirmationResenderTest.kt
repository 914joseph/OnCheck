package com.oncheck.app.ui.common

import com.oncheck.app.R
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConfirmationResenderTest {
    private val auth = FakeRemoteAuthDataSource()

    @Test
    fun `the cooldown counts down from 60 to 0 and restarts`() =
        runTest {
            val cooldown = ResendCooldown(backgroundScope)
            assertEquals(0, cooldown.remaining.value)

            cooldown.start()
            runCurrent()
            assertEquals(60, cooldown.remaining.value)

            advanceTimeBy(1_001)
            assertEquals(59, cooldown.remaining.value)
            advanceTimeBy(58_000)
            assertEquals(1, cooldown.remaining.value)
            advanceTimeBy(1_000)
            assertEquals(0, cooldown.remaining.value)

            advanceTimeBy(5_000)
            assertEquals(0, cooldown.remaining.value)

            cooldown.start()
            advanceTimeBy(10_001)
            assertEquals(50, cooldown.remaining.value)
            cooldown.start()
            assertEquals(60, cooldown.remaining.value)
        }

    @Test
    fun `a new start does not leave two counters running`() =
        runTest {
            val cooldown = ResendCooldown(backgroundScope)

            cooldown.start()
            advanceTimeBy(3_001)
            cooldown.start()
            advanceTimeBy(2_001)

            assertEquals(58, cooldown.remaining.value)
        }

    @Test
    fun `a successful resend sends the e-mail, confirms and waits`() =
        runTest {
            val resender = newResender()

            resender.resend("ana@example.test")
            runCurrent()

            val state = latest(resender)
            assertEquals(1, auth.resendCount)
            assertEquals("ana@example.test", auth.lastResentEmail)
            assertEquals(R.string.auth_message_confirmation_resent, state.messageRes)
            assertNull(state.errorRes)
            assertFalse(state.isSending)
            assertEquals(60, state.waitSeconds)
        }

    @Test
    fun `the wait blocks new sends until it ends`() =
        runTest {
            val resender = newResender()
            resender.resend("ana@example.test")
            runCurrent()

            advanceTimeBy(59_000)
            resender.resend("ana@example.test")
            runCurrent()
            assertEquals(1, auth.resendCount)

            advanceTimeBy(1_001)
            resender.resend("ana@example.test")
            runCurrent()
            assertEquals(2, auth.resendCount)
        }

    @Test
    fun `the provider limit starts the wait and shows the limit message`() =
        runTest {
            val resender = newResender()
            auth.failNextWith(RemoteError.RATE_LIMITED)

            resender.resend("ana@example.test")
            runCurrent()

            val state = latest(resender)
            assertEquals(R.string.auth_error_resend_limit, state.errorRes)
            assertEquals(60, state.waitSeconds)
            assertFalse(state.canResend)
        }

    @Test
    fun `other failures keep the button available`() =
        runTest {
            val resender = newResender()
            auth.failNextWith(RemoteError.SERVER_UNAVAILABLE)

            resender.resend("ana@example.test")
            runCurrent()

            val state = latest(resender)
            assertEquals(R.string.profile_error_generic, state.errorRes)
            assertEquals(0, state.waitSeconds)
            assertTrue(state.canResend)
        }

    @Test
    fun `a new attempt clears the previous feedback`() =
        runTest {
            val resender = newResender()
            auth.failNextWith(RemoteError.SERVER_UNAVAILABLE)
            resender.resend("ana@example.test")
            runCurrent()

            resender.resend("ana@example.test")
            runCurrent()

            val state = latest(resender)
            assertNull(state.errorRes)
            assertEquals(R.string.auth_message_confirmation_resent, state.messageRes)
        }

    @Test
    fun `clearing the feedback keeps the wait`() =
        runTest {
            val resender = newResender()
            resender.resend("ana@example.test")
            runCurrent()

            resender.clearFeedback()
            runCurrent()

            val state = latest(resender)
            assertNull(state.messageRes)
            assertEquals(60, state.waitSeconds)
        }

    private fun TestScope.newResender(): ConfirmationResender =
        ConfirmationResender(
            scope = backgroundScope,
            authRepository = AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))),
        )

    private fun TestScope.latest(resender: ConfirmationResender): ConfirmationResender.State {
        val holder = MutableStateFlow(ConfirmationResender.State())
        val job = backgroundScope.launch { resender.state.collect { holder.value = it } }
        runCurrent()
        job.cancel()
        return holder.value
    }
}
