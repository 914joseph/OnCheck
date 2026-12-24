package com.oncheck.app.ui.screens.family

import com.oncheck.app.domain.model.FamilyInvite
import com.oncheck.app.domain.model.InviteActionResult
import com.oncheck.app.domain.model.InviteClosedReason
import com.oncheck.app.domain.model.InviteStatus
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.repository.FamilyInviteRepository
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.testing.FakeFamilyInviteRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
import com.oncheck.app.ui.navigation.PendingInviteLink
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyInviteViewModelTest {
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
    fun `opening a code shows who invited and which family`() =
        runTest(dispatcher) {
            val invites = invites()
            val viewModel = viewModel(invites, FakeSessionManager(authenticatedSession("user-2")))

            viewModel.open("Casa12ab")
            runCurrent()

            val prompt = viewModel.prompt.value as FamilyInvitePrompt.Open
            assertEquals("Ana", prompt.inviterName)
            assertEquals("Casa", prompt.familyName)
        }

    @Test
    fun `a guest is asked to sign in and then sees the invite`() =
        runTest(dispatcher) {
            val session = FakeSessionManager(Session.Guest)
            val viewModel = viewModel(invites(), session)

            viewModel.open("Casa12ab")
            runCurrent()
            assertTrue(viewModel.prompt.value is FamilyInvitePrompt.NeedsAccount)

            session.show(authenticatedSession("user-2"))
            runCurrent()

            assertTrue(viewModel.prompt.value is FamilyInvitePrompt.Open)
        }

    @Test
    fun `accept joins once and a repeat stays closed`() =
        runTest(dispatcher) {
            val invites = invites()
            val gate = CompletableDeferred<Unit>()
            val viewModel =
                FamilyInviteViewModel(
                    PendingInviteLink(),
                    FakeSessionManager(authenticatedSession("user-2")),
                    DelayedInvites(invites, gate),
                    Names(),
                )
            viewModel.open("Casa12ab")
            runCurrent()

            viewModel.accept()
            runCurrent()
            assertTrue(viewModel.submitting.value)
            gate.complete(Unit)
            runCurrent()

            assertEquals(FAMILY_ID, viewModel.acceptedFamilyId.value)
            assertTrue(!viewModel.submitting.value)
            viewModel.consumeAccepted()
            viewModel.open("Casa12ab")
            runCurrent()

            assertEquals(
                InviteClosedReason.USED,
                (viewModel.prompt.value as FamilyInvitePrompt.Closed).reason,
            )
        }

    @Test
    fun `decline does not join and the code stays closed`() =
        runTest(dispatcher) {
            val invites = invites()
            val viewModel = viewModel(invites, FakeSessionManager(authenticatedSession("user-2")))
            viewModel.open("Casa12ab")
            runCurrent()

            viewModel.decline()
            runCurrent()

            assertTrue(viewModel.prompt.value is FamilyInvitePrompt.Declined)
            assertNull(viewModel.acceptedFamilyId.value)
            assertEquals(InviteStatus.DECLINED, invites.findByCode("Casa12ab")?.status)
        }

    @Test
    fun `an expired or unknown code explains and does not join`() =
        runTest(dispatcher) {
            val invites = invites(expiresAt = 0)
            val expired = viewModel(invites, FakeSessionManager(authenticatedSession("user-2")))
            expired.open("Casa12ab")
            runCurrent()
            assertEquals(InviteClosedReason.EXPIRED, (expired.prompt.value as FamilyInvitePrompt.Closed).reason)

            val missing = viewModel(invites(), FakeSessionManager(authenticatedSession("user-2")))
            missing.open("sumiu")
            runCurrent()
            assertEquals(InviteClosedReason.NOT_FOUND, (missing.prompt.value as FamilyInvitePrompt.Closed).reason)
        }

    private suspend fun invites(expiresAt: Long = Long.MAX_VALUE): FakeFamilyInviteRepository {
        val repository = FakeFamilyInviteRepository()
        repository.bindFamily(FAMILY_ID, "Casa", "owner")
        repository.saveInvite(
            FamilyInvite(
                familyId = FAMILY_ID,
                code = "Casa12ab",
                expiresAt = expiresAt,
                createdBy = "owner",
                inviterName = "Ana",
            ),
        )
        return repository
    }

    private fun viewModel(
        invites: FakeFamilyInviteRepository,
        session: FakeSessionManager,
    ) = FamilyInviteViewModel(PendingInviteLink(), session, invites, Names())

    private class DelayedInvites(
        private val delegate: FakeFamilyInviteRepository,
        private val gate: CompletableDeferred<Unit>,
    ) : FamilyInviteRepository by delegate {
        override suspend fun accept(
            code: String,
            userId: String,
            memberName: String,
            now: Long,
        ): InviteActionResult {
            gate.await()
            return delegate.accept(code, userId, memberName, now)
        }
    }

    private class Names : ProfileRepository {
        override suspend fun load() = UserProfile(displayName = "Bia", avatarJpeg = null)

        override suspend fun cachedDisplay() = null

        override suspend fun peekCachedDisplay() = null

        override suspend fun clearCachedDisplay() = Unit

        override suspend fun updateDisplayName(raw: String) = raw

        override suspend fun updateAvatar(jpeg: ByteArray) = Unit
    }

    private companion object {
        const val FAMILY_ID = "family-1"
    }
}
