package com.oncheck.app.ui.screens.profile

import com.oncheck.app.R
import com.oncheck.app.data.remote.GoogleCredentialResult
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.ProfilePhotoException
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteUser
import com.oncheck.app.domain.repository.AvatarEncoder
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.testing.FakeGoogleIdTokenRequester
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }
    private val google = FakeGoogleIdTokenRequester()
    private val sync = FakeSyncRepository()
    private val profiles = FakeProfileRepository()
    private val avatars = FakeAvatarEncoder()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `starts as visitor`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            assertEquals(Session.Guest, viewModel.uiState.value.session)
        }

    @Test
    fun `a visitor profile never calls the cloud`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()
            runCurrent()

            assertEquals(Session.Guest, viewModel.uiState.value.session)
            assertTrue(viewModel.uiState.value.details is ProfileDetails.Loading)
            assertEquals(0, auth.callCount)
            assertEquals(0, sync.syncCount)
            assertEquals(0, profiles.loadCount)
        }

    @Test
    fun `sign out keeping the data returns to visitor and keeps the local data`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.signOut(keepData = true)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Guest, state.session)
            assertEquals(R.string.profile_message_signed_out_kept, state.messageRes)
            assertTrue(sync.kept)
            assertFalse(sync.cleared)
            assertNull(state.errorRes)
        }

    @Test
    fun `sign out erasing the data returns to visitor and wipes the local data`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.signOut(keepData = false)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Guest, state.session)
            assertEquals(R.string.profile_message_signed_out_erased, state.messageRes)
            assertTrue(sync.cleared)
            assertFalse(sync.kept)
        }

    @Test
    fun `nothing changes until the person confirms`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()
            runCurrent()

            // Abrir e cancelar o diálogo não chama o ViewModel: a sessão e os dados ficam como estão.
            val state = viewModel.uiState.value
            assertEquals(Session.Authenticated("u1", "a@example.test"), state.session)
            assertFalse(sync.kept)
            assertFalse(sync.cleared)
            assertEquals(0, auth.signOutCount)
        }

    @Test
    fun `the data is handled before the session ends`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            sync.onDataHandled = { assertEquals(0, auth.signOutCount) }
            val viewModel = newViewModel()

            viewModel.signOut(keepData = false)
            runCurrent()

            assertEquals(1, auth.signOutCount)
            assertTrue(sync.cleared)
        }

    @Test
    fun `a failure while handling the data keeps the session`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            sync.failure = IllegalStateException("disco cheio")
            val viewModel = newViewModel()

            viewModel.signOut(keepData = false)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Authenticated("u1", "a@example.test"), state.session)
            assertEquals(R.string.profile_error_sync_login, state.errorRes)
            assertEquals(0, auth.signOutCount)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `sign out is ignored while a sync is running`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val gate = CompletableDeferred<Unit>()
            sync.gate = gate
            val viewModel = newViewModel()

            viewModel.syncNow()
            runCurrent()
            assertTrue(viewModel.uiState.value.isSyncing)

            viewModel.signOut(keepData = false)
            runCurrent()

            assertFalse(sync.cleared)
            assertEquals(0, auth.signOutCount)

            gate.complete(Unit)
            runCurrent()
            assertFalse(viewModel.uiState.value.isSyncing)
        }

    @Test
    fun `signing in after leaving does not show the previous sync time`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.syncNow()
            runCurrent()
            assertEquals(SYNCED_AT, viewModel.uiState.value.lastSyncAt)

            viewModel.signOut(keepData = false)
            runCurrent()
            assertEquals(Session.Guest, viewModel.uiState.value.session)
            assertNull(viewModel.uiState.value.lastSyncAt)

            auth.signInWithEmail("a@example.test", "senha-boa")
            runCurrent()
            assertNull(viewModel.uiState.value.lastSyncAt)
        }

    @Test
    fun `sync success updates the last sync time`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            viewModel.syncNow()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_message_synced, state.messageRes)
            assertEquals(SYNCED_AT, state.lastSyncAt)
            assertFalse(state.isSyncing)
        }

    @Test
    fun `sync errors become portuguese resources`() =
        runTest(dispatcher) {
            val viewModel = newViewModel()

            sync.failure = RemoteException(RemoteError.NETWORK)
            viewModel.syncNow()
            runCurrent()
            assertEquals(R.string.profile_error_network, viewModel.uiState.value.errorRes)

            sync.failure = RemoteException(RemoteError.SERVER_UNAVAILABLE)
            viewModel.syncNow()
            runCurrent()
            assertEquals(R.string.profile_error_generic, viewModel.uiState.value.errorRes)

            sync.failure = IllegalStateException("Entre na sua conta para sincronizar.")
            viewModel.syncNow()
            runCurrent()
            assertEquals(R.string.profile_error_sync_login, viewModel.uiState.value.errorRes)
            assertFalse(viewModel.uiState.value.isSyncing)
        }

    @Test
    fun `the profile exposes whether the e-mail is verified`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val verified = newViewModel()
            assertEquals(
                Session.Authenticated("u1", "a@example.test", emailVerified = true),
                verified.uiState.value.session,
            )

            signInUnverified()
            val unverified = newViewModel()
            assertEquals(
                Session.Authenticated("u9", "b@example.test", emailVerified = false),
                unverified.uiState.value.session,
            )
        }

    @Test
    fun `resending the confirmation gives feedback and starts the wait`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()

            viewModel.resendConfirmation()
            runCurrent()

            val resend = viewModel.uiState.value.resend
            assertEquals(1, auth.resendCount)
            assertEquals("b@example.test", auth.lastResentEmail)
            assertEquals(R.string.auth_message_confirmation_resent, resend.messageRes)
            assertEquals(60, resend.waitSeconds)
            assertFalse(resend.canResend)
        }

    @Test
    fun `a second resend during the wait never reaches the server`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()
            viewModel.resendConfirmation()
            runCurrent()

            advanceTimeBy(30_000)
            viewModel.resendConfirmation()
            runCurrent()

            assertEquals(1, auth.resendCount)
            assertEquals(30, viewModel.uiState.value.resend.waitSeconds)
        }

    @Test
    fun `the resend is allowed again after the wait`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()
            viewModel.resendConfirmation()
            runCurrent()

            advanceTimeBy(61_000)
            runCurrent()
            assertTrue(viewModel.uiState.value.resend.canResend)
            viewModel.resendConfirmation()
            runCurrent()

            assertEquals(2, auth.resendCount)
        }

    @Test
    fun `two quick taps send only one e-mail`() =
        runTest(dispatcher) {
            auth.latencyMs = 500
            signInUnverified()
            val viewModel = newViewModel()

            viewModel.resendConfirmation()
            viewModel.resendConfirmation()
            runCurrent()
            assertTrue(viewModel.uiState.value.resend.isSending)
            advanceTimeBy(501)
            runCurrent()

            assertEquals(1, auth.callCount)
            assertEquals(1, auth.resendCount)
        }

    @Test
    fun `the provider limit shows its own message and starts the wait`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()
            auth.failNextWith(RemoteError.RATE_LIMITED)

            viewModel.resendConfirmation()
            runCurrent()

            val resend = viewModel.uiState.value.resend
            assertEquals(R.string.auth_error_resend_limit, resend.errorRes)
            assertNull(resend.messageRes)
            assertEquals(60, resend.waitSeconds)
            assertEquals(0, auth.resendCount)
        }

    @Test
    fun `a network failure on resend does not force a wait`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()
            auth.offline = true

            viewModel.resendConfirmation()
            runCurrent()

            val resend = viewModel.uiState.value.resend
            assertEquals(R.string.profile_error_network, resend.errorRes)
            assertEquals(0, resend.waitSeconds)
            assertTrue(resend.canResend)
        }

    @Test
    fun `a verified account has nothing to resend`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.resendConfirmation()
            runCurrent()

            assertEquals(0, auth.resendCount)
        }

    @Test
    fun `checking after the e-mail was confirmed turns the profile verified`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()
            auth.confirmEmail("b@example.test")

            viewModel.recheckEmailVerification()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(Session.Authenticated("u9", "b@example.test", emailVerified = true), state.session)
            assertEquals(R.string.profile_message_email_verified, state.messageRes)
            assertFalse(state.isCheckingEmail)
        }

    @Test
    fun `checking before the confirmation keeps the profile unverified`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()

            viewModel.recheckEmailVerification()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(false, (state.session as Session.Authenticated).emailVerified)
            assertEquals(R.string.profile_message_email_still_unverified, state.messageRes)
        }

    @Test
    fun `checking offline shows the network error`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()
            auth.offline = true

            viewModel.recheckEmailVerification()
            runCurrent()

            assertEquals(R.string.profile_error_network, viewModel.uiState.value.errorRes)
            assertFalse(viewModel.uiState.value.isCheckingEmail)
        }

    @Test
    fun `an unverified e-mail never blocks syncing or signing out`() =
        runTest(dispatcher) {
            signInUnverified()
            val viewModel = newViewModel()

            viewModel.syncNow()
            runCurrent()
            assertEquals(1, sync.syncCount)
            assertEquals(R.string.profile_message_synced, viewModel.uiState.value.messageRes)

            viewModel.signOut(keepData = true)
            runCurrent()
            assertEquals(Session.Guest, viewModel.uiState.value.session)
            assertTrue(sync.kept)
        }

    @Test
    fun `linking google shows it on the session and cancelling does not`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            google.next = GoogleCredentialResult.Cancelled
            viewModel.linkGoogle()
            runCurrent()
            val cancelled = viewModel.uiState.value
            assertNull(cancelled.errorRes)
            assertNull(cancelled.messageRes)
            assertFalse(AuthProvider.GOOGLE in (cancelled.session as Session.Authenticated).providers)
            assertEquals(1, google.requestCount)

            google.next = GoogleCredentialResult.Token(idToken = "google-token", rawNonce = "nonce-raw")
            viewModel.linkGoogle()
            runCurrent()

            val linked = viewModel.uiState.value.session as Session.Authenticated
            assertEquals(setOf(AuthProvider.EMAIL, AuthProvider.GOOGLE), linked.providers)
            assertEquals(R.string.profile_message_google_linked, viewModel.uiState.value.messageRes)
            assertFalse(viewModel.uiState.value.isSubmitting)
        }

    @Test
    fun `linking google reloads the profile already on screen`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.current = UserProfile(displayName = null, avatarJpeg = null)
            val viewModel = newViewModel()
            runCurrent()
            assertNull((viewModel.uiState.value.details as ProfileDetails.Ready).displayName)

            profiles.current = UserProfile(displayName = "Ana Google", avatarJpeg = byteArrayOf(4, 5))
            google.next = GoogleCredentialResult.Token(idToken = "google-token", rawNonce = "nonce-raw")
            viewModel.linkGoogle()
            runCurrent()

            val state = viewModel.uiState.value
            val ready = state.details as ProfileDetails.Ready
            assertEquals("Ana Google", ready.displayName)
            assertArrayEquals(byteArrayOf(4, 5), ready.avatarJpeg)
            assertEquals(R.string.profile_message_google_linked, state.messageRes)
            assertFalse(state.isSubmitting)
        }

    @Test
    fun `a wrong password does not unlink google and the right one does`() =
        runTest(dispatcher) {
            auth.addGoogleAccount(
                idToken = "google-token",
                email = "a@example.test",
                id = "u1",
                password = "senha-boa",
            )
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()

            viewModel.unlinkGoogle("errada")
            runCurrent()
            val stillLinked = viewModel.uiState.value
            assertEquals(R.string.profile_error_credentials, stillLinked.errorRes)
            assertTrue(AuthProvider.GOOGLE in (stillLinked.session as Session.Authenticated).providers)

            viewModel.unlinkGoogle("senha-boa")
            runCurrent()
            val unlinked = viewModel.uiState.value.session as Session.Authenticated
            assertFalse(AuthProvider.GOOGLE in unlinked.providers)
            assertEquals(R.string.profile_message_google_unlinked, viewModel.uiState.value.messageRes)
        }

    @Test
    fun `a google only account cannot be unlinked`() =
        runTest(dispatcher) {
            auth.addGoogleAccount(idToken = "google-token", email = "g@example.test", id = "g1")
            auth.signInWithGoogle("google-token", "nonce-raw")
            val calls = auth.callCount
            val viewModel = newViewModel()

            viewModel.unlinkGoogle("qualquer")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_google_only_login, state.errorRes)
            assertEquals(setOf(AuthProvider.GOOGLE), (state.session as Session.Authenticated).providers)
            assertEquals(calls, auth.callCount)
        }

    @Test
    fun `an empty password does not reach the server`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val viewModel = newViewModel()
            val calls = auth.callCount

            viewModel.unlinkGoogle("")
            runCurrent()

            assertEquals(calls, auth.callCount)
            assertNull(viewModel.uiState.value.errorRes)
        }

    @Test
    fun `a signed-in profile shows the name and the photo, and blanks stay empty`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.current = UserProfile(displayName = null, avatarJpeg = null)
            val missing = newViewModel()
            val missingDetails = missing.uiState.value.details as ProfileDetails.Ready
            assertNull(missingDetails.displayName)
            assertNull(missingDetails.avatarJpeg)
            assertEquals("a@example.test", (missing.uiState.value.session as Session.Authenticated).email)

            profiles.current = UserProfile("Ana", byteArrayOf(1, 2, 3))
            auth.signOut()
            runCurrent()
            auth.signInWithEmail("a@example.test", "senha-boa")
            val filled = newViewModel()
            val ready = filled.uiState.value.details as ProfileDetails.Ready
            assertEquals("Ana", ready.displayName)
            assertArrayEquals(byteArrayOf(1, 2, 3), ready.avatarJpeg)
            assertNull(filled.uiState.value.lastSyncAt)
        }

    @Test
    fun `an empty name is rejected and the previous name stays`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.current = UserProfile("Ana", byteArrayOf(4))
            val viewModel = newViewModel()

            viewModel.saveDisplayName("   ")
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(R.string.profile_error_name_empty, state.errorRes)
            assertEquals("Ana", (state.details as ProfileDetails.Ready).displayName)
            assertEquals(0, profiles.nameWrites)

            viewModel.saveDisplayName("  Bia  ")
            runCurrent()

            assertEquals("Bia", (viewModel.uiState.value.details as ProfileDetails.Ready).displayName)
            assertEquals(R.string.profile_message_name_saved, viewModel.uiState.value.messageRes)
            assertEquals(1, profiles.nameWrites)
        }

    @Test
    fun `a failed photo upload keeps the previous photo and can be retried`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val previous = byteArrayOf(7, 7)
            profiles.current = UserProfile("Ana", previous)
            val viewModel = newViewModel()
            profiles.updateFailure = RemoteException(RemoteError.NETWORK)

            viewModel.saveAvatar("content://foto", 0.25f, 0.75f)
            runCurrent()

            val failed = viewModel.uiState.value
            val ready = failed.details as ProfileDetails.Ready
            assertEquals("Ana", ready.displayName)
            assertArrayEquals(previous, ready.avatarJpeg)
            assertEquals(R.string.profile_error_network, failed.errorRes)
            assertEquals(1, profiles.avatarAttempts)
            assertEquals(0.25f, avatars.lastPanX)

            profiles.updateFailure = null
            avatars.bytes = byteArrayOf(8, 8)
            viewModel.saveAvatar("content://foto", 0.5f, 0.5f)
            runCurrent()

            val saved = viewModel.uiState.value.details as ProfileDetails.Ready
            assertArrayEquals(byteArrayOf(8, 8), saved.avatarJpeg)
            assertEquals("Ana", saved.displayName)
            assertEquals(R.string.profile_message_photo_saved, viewModel.uiState.value.messageRes)
        }

    @Test
    fun `a photo that cannot be encoded does not replace the current one`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            val previous = byteArrayOf(3)
            profiles.current = UserProfile("Ana", previous)
            val viewModel = newViewModel()
            avatars.error = ProfilePhotoException()

            viewModel.saveAvatar("content://foto", 0f, 1f)
            runCurrent()

            val ready = viewModel.uiState.value.details as ProfileDetails.Ready
            assertArrayEquals(previous, ready.avatarJpeg)
            assertEquals(0, profiles.avatarAttempts)
            assertEquals(R.string.profile_error_photo, viewModel.uiState.value.errorRes)
        }

    @Test
    fun `loading the profile fails on its own state and retry replaces it`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.loadFailure = RemoteException(RemoteError.NETWORK)
            val viewModel = newViewModel()

            val failed = viewModel.uiState.value
            assertTrue(failed.session is Session.Authenticated)
            assertEquals(
                R.string.profile_error_network,
                (failed.details as ProfileDetails.Failed).messageRes,
            )

            profiles.loadFailure = null
            profiles.current = UserProfile("Ana", null)
            viewModel.retryProfile()
            runCurrent()

            assertEquals("Ana", (viewModel.uiState.value.details as ProfileDetails.Ready).displayName)
        }

    @Test
    fun `switching accounts shows loading instead of the previous name`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.current = UserProfile("Ana", byteArrayOf(9))
            val viewModel = newViewModel()
            assertEquals("Ana", (viewModel.uiState.value.details as ProfileDetails.Ready).displayName)

            profiles.loadGate = CompletableDeferred()
            profiles.current = UserProfile("Bia", null)
            profiles.sessionUserId = "u2"
            auth.setStatus(
                RemoteAuthStatus.Authenticated(
                    RemoteUser("u2", "c@example.test"),
                ),
            )
            runCurrent()

            val during = viewModel.uiState.value
            assertEquals("u2", (during.session as Session.Authenticated).userId)
            assertTrue(during.details is ProfileDetails.Loading)

            profiles.loadGate?.complete(Unit)
            runCurrent()
            assertEquals("Bia", (viewModel.uiState.value.details as ProfileDetails.Ready).displayName)
        }

    @Test
    fun `cached name and photo appear before the remote load finishes`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.cached = UserProfile("Ana", byteArrayOf(1, 2))
            profiles.cacheOwner = "u1"
            profiles.loadGate = CompletableDeferred()
            profiles.current = UserProfile("Bia", byteArrayOf(3))
            val viewModel = newViewModel()

            val waiting = viewModel.uiState.value.details as ProfileDetails.Ready
            assertEquals("Ana", waiting.displayName)
            assertArrayEquals(byteArrayOf(1, 2), waiting.avatarJpeg)
            assertEquals(1, profiles.loadCount)

            profiles.loadGate?.complete(Unit)
            runCurrent()
            val updated = viewModel.uiState.value.details as ProfileDetails.Ready
            assertEquals("Bia", updated.displayName)
            assertArrayEquals(byteArrayOf(3), updated.avatarJpeg)
        }

    @Test
    fun `offline with cache keeps the name and the photo`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.cached = UserProfile("Ana", byteArrayOf(8))
            profiles.cacheOwner = "u1"
            profiles.loadFailure = RemoteException(RemoteError.NETWORK)
            val viewModel = newViewModel()

            val ready = viewModel.uiState.value.details as ProfileDetails.Ready
            assertEquals("Ana", ready.displayName)
            assertArrayEquals(byteArrayOf(8), ready.avatarJpeg)
        }

    @Test
    fun `while the session is still loading the cached profile is already visible`() =
        runTest(dispatcher) {
            auth.setStatus(RemoteAuthStatus.Initializing)
            profiles.cached = UserProfile("Ana", byteArrayOf(6))
            profiles.cacheOwner = "u1"
            profiles.loadGate = CompletableDeferred()
            profiles.current = UserProfile("Ana", byteArrayOf(6))
            val viewModel = newViewModel()

            assertEquals(Session.Loading, viewModel.uiState.value.session)
            val cached = viewModel.uiState.value.details as ProfileDetails.Ready
            assertEquals("Ana", cached.displayName)
            assertArrayEquals(byteArrayOf(6), cached.avatarJpeg)
            assertEquals(0, profiles.loadCount)

            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.sessionUserId = "u1"
            runCurrent()
            assertEquals(1, profiles.loadCount)
            profiles.loadGate?.complete(Unit)
            runCurrent()
            assertEquals("Ana", (viewModel.uiState.value.details as ProfileDetails.Ready).displayName)
        }

    @Test
    fun `session loading keeps the cached profile of the same account`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.current = UserProfile("Ana", byteArrayOf(5))
            val viewModel = newViewModel()
            assertEquals("Ana", (viewModel.uiState.value.details as ProfileDetails.Ready).displayName)

            auth.setStatus(RemoteAuthStatus.Initializing)
            runCurrent()

            assertEquals(Session.Loading, viewModel.uiState.value.session)
            assertEquals("Ana", (viewModel.uiState.value.details as ProfileDetails.Ready).displayName)
            assertEquals(0, profiles.clearCount)
        }

    @Test
    fun `signing out clears the display cache`() =
        runTest(dispatcher) {
            auth.signInWithEmail("a@example.test", "senha-boa")
            profiles.current = UserProfile("Ana", byteArrayOf(2))
            val viewModel = newViewModel()
            assertEquals("Ana", profiles.cached?.displayName)

            viewModel.signOut(keepData = true)
            runCurrent()

            assertEquals(Session.Guest, viewModel.uiState.value.session)
            assertNull(profiles.cached)
            assertTrue(profiles.clearCount >= 1)
        }

    @Test
    fun `a visitor does not keep the previous account cache`() =
        runTest(dispatcher) {
            profiles.cached = UserProfile("Ana", byteArrayOf(1))
            profiles.cacheOwner = "u1"
            val viewModel = newViewModel()
            runCurrent()

            assertEquals(Session.Guest, viewModel.uiState.value.session)
            assertTrue(viewModel.uiState.value.details is ProfileDetails.Loading)
            assertNull(profiles.cached)
            assertEquals(0, profiles.loadCount)
        }

    private fun signInUnverified() {
        auth.setStatus(RemoteAuthStatus.Authenticated(RemoteUser("u9", "b@example.test", emailVerified = false)))
        auth.addAccount("b@example.test", "senha-boa", id = "u9", verified = false)
    }

    private fun TestScope.newViewModel(): ProfileViewModel {
        val sessionManager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
        val viewModel =
            ProfileViewModel(
                AuthRepositoryImpl(auth, sessionManager),
                sync,
                google,
                profiles,
                avatars,
            )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private class FakeSyncRepository : SyncRepository {
        var failure: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var onDataHandled: () -> Unit = {}
        var cleared = false
        var kept = false
        var syncCount = 0
        private var lastSync: Long? = null

        override suspend fun syncNow() {
            syncCount++
            gate?.await()
            failure?.let { throw it }
            lastSync = SYNCED_AT
        }

        override suspend fun clearLocalData() {
            failure?.let { throw it }
            onDataHandled()
            cleared = true
            lastSync = null
        }

        override suspend fun keepLocalData() {
            failure?.let { throw it }
            onDataHandled()
            kept = true
            lastSync = null
        }

        override fun lastSyncAt(): Long? = lastSync
    }

    private class FakeProfileRepository : ProfileRepository {
        var current = UserProfile(displayName = null, avatarJpeg = null)
        var cached: UserProfile? = null
        var cacheOwner: String? = null
        var sessionUserId: String? = "u1"
        var loadFailure: Exception? = null
        var updateFailure: Exception? = null
        var loadGate: CompletableDeferred<Unit>? = null
        var loadCount = 0
        var nameWrites = 0
        var avatarAttempts = 0
        var clearCount = 0

        override suspend fun load(): UserProfile {
            loadCount++
            loadGate?.await()
            loadFailure?.let { throw it }
            val profile = UserProfile(current.displayName, current.avatarJpeg?.copyOf())
            cached = profile
            cacheOwner = sessionUserId
            return profile
        }

        override suspend fun cachedDisplay(): UserProfile? {
            val userId = sessionUserId ?: return null
            val stored = cached ?: return null
            if (cacheOwner != userId) return null
            return UserProfile(stored.displayName, stored.avatarJpeg?.copyOf())
        }

        override suspend fun peekCachedDisplay(): UserProfile? {
            val stored = cached ?: return null
            return UserProfile(stored.displayName, stored.avatarJpeg?.copyOf())
        }

        override suspend fun clearCachedDisplay() {
            clearCount++
            cached = null
            cacheOwner = null
        }

        override suspend fun updateDisplayName(raw: String): String {
            nameWrites++
            updateFailure?.let { throw it }
            val name = raw.trim()
            current = UserProfile(name, current.avatarJpeg)
            cached = current
            cacheOwner = sessionUserId
            return name
        }

        override suspend fun updateAvatar(jpeg: ByteArray) {
            avatarAttempts++
            updateFailure?.let { throw it }
            current = UserProfile(current.displayName, jpeg.copyOf())
            cached = current
            cacheOwner = sessionUserId
        }
    }

    private class FakeAvatarEncoder : AvatarEncoder {
        var bytes = byteArrayOf(9)
        var error: Exception? = null
        var lastPanX = 0f

        override suspend fun encode(
            uri: String,
            panX: Float,
            panY: Float,
        ): ByteArray {
            lastPanX = panX
            error?.let { throw it }
            return bytes.copyOf()
        }
    }

    private companion object {
        const val SYNCED_AT = 1_800_000_000_000L
    }
}
