package com.oncheck.app.ui.screens.family

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oncheck.app.domain.model.FamilyInviteLink
import com.oncheck.app.domain.model.InviteActionResult
import com.oncheck.app.domain.model.InviteClosedReason
import com.oncheck.app.domain.model.InviteLookup
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.FamilyInviteRepository
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.ui.navigation.PendingInviteLink
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface FamilyInvitePrompt {
    data object Hidden : FamilyInvitePrompt

    data object Loading : FamilyInvitePrompt

    data object NeedsAccount : FamilyInvitePrompt

    data class Open(
        val inviterName: String,
        val familyName: String,
    ) : FamilyInvitePrompt

    data class Closed(
        val reason: InviteClosedReason,
    ) : FamilyInvitePrompt

    data object Declined : FamilyInvitePrompt

    data class Failed(
        val message: String,
    ) : FamilyInvitePrompt
}

@HiltViewModel
class FamilyInviteViewModel
    @Inject
    constructor(
        private val pendingInviteLink: PendingInviteLink,
        private val sessionManager: SessionManager,
        private val invites: FamilyInviteRepository,
        private val profiles: ProfileRepository,
    ) : ViewModel() {
        private val _prompt = MutableStateFlow<FamilyInvitePrompt>(FamilyInvitePrompt.Hidden)
        val prompt = _prompt.asStateFlow()

        private val _acceptedFamilyId = MutableStateFlow<String?>(null)
        val acceptedFamilyId = _acceptedFamilyId.asStateFlow()

        private val _submitting = MutableStateFlow(false)
        val submitting = _submitting.asStateFlow()

        private var activeCode: String? = null

        init {
            viewModelScope.launch {
                combine(pendingInviteLink.link, sessionManager.session) { link, session -> link to session }
                    .collect { (link, session) -> present(link, session) }
            }
        }

        fun open(code: String) {
            pendingInviteLink.offerCode(code)
        }

        fun accept() {
            val code = activeCode ?: return
            if (_submitting.value) return
            viewModelScope.launch {
                _submitting.value = true
                try {
                    val userId = sessionManager.currentUserId()
                    if (userId == null) {
                        _prompt.value = FamilyInvitePrompt.NeedsAccount
                        return@launch
                    }
                    when (val result = invites.accept(code, userId, memberName(), System.currentTimeMillis())) {
                        is InviteActionResult.Joined -> {
                            pendingInviteLink.consume()
                            _acceptedFamilyId.value = result.familyId
                        }
                        InviteActionResult.Declined -> _prompt.value = FamilyInvitePrompt.Declined
                        is InviteActionResult.Closed -> _prompt.value = FamilyInvitePrompt.Closed(result.reason)
                        is InviteActionResult.Unavailable -> _prompt.value = FamilyInvitePrompt.Failed(result.message)
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _prompt.value = FamilyInvitePrompt.Failed(exception.message ?: ACTION_ERROR)
                } finally {
                    _submitting.value = false
                }
            }
        }

        fun decline() {
            val code = activeCode ?: return
            if (_submitting.value) return
            viewModelScope.launch {
                _submitting.value = true
                try {
                    val userId = sessionManager.currentUserId()
                    if (userId == null) {
                        _prompt.value = FamilyInvitePrompt.NeedsAccount
                        return@launch
                    }
                    when (val result = invites.decline(code, userId)) {
                        InviteActionResult.Declined -> _prompt.value = FamilyInvitePrompt.Declined
                        is InviteActionResult.Joined -> Unit
                        is InviteActionResult.Closed -> _prompt.value = FamilyInvitePrompt.Closed(result.reason)
                        is InviteActionResult.Unavailable -> _prompt.value = FamilyInvitePrompt.Failed(result.message)
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    _prompt.value = FamilyInvitePrompt.Failed(exception.message ?: ACTION_ERROR)
                } finally {
                    _submitting.value = false
                }
            }
        }

        fun dismiss() {
            activeCode = null
            _prompt.value = FamilyInvitePrompt.Hidden
            pendingInviteLink.consume()
        }

        fun consumeAccepted() {
            _acceptedFamilyId.value = null
        }

        private suspend fun present(
            link: FamilyInviteLink?,
            session: Session,
        ) {
            when (link) {
                null -> {
                    activeCode = null
                    if (_prompt.value !is FamilyInvitePrompt.Declined) {
                        _prompt.value = FamilyInvitePrompt.Hidden
                    }
                }
                FamilyInviteLink.Invalid -> {
                    activeCode = null
                    _prompt.value = FamilyInvitePrompt.Closed(InviteClosedReason.NOT_FOUND)
                }
                is FamilyInviteLink.Code -> {
                    val sameCode = activeCode == link.code
                    activeCode = link.code
                    when (session) {
                        Session.Loading ->
                            if (!sameCode) _prompt.value = FamilyInvitePrompt.Loading
                        Session.Guest, Session.Undecided -> _prompt.value = FamilyInvitePrompt.NeedsAccount
                        is Session.Authenticated -> {
                            val waiting =
                                _prompt.value is FamilyInvitePrompt.NeedsAccount ||
                                    _prompt.value is FamilyInvitePrompt.Loading
                            if (!sameCode || waiting) resolve(link.code, session.userId)
                        }
                    }
                }
                FamilyInviteLink.NotInvite -> Unit
            }
        }

        private suspend fun resolve(
            code: String,
            userId: String,
        ) {
            if (activeCode != code) return
            _prompt.value = FamilyInvitePrompt.Loading
            try {
                when (val lookup = invites.lookup(code, userId)) {
                    is InviteLookup.Open ->
                        _prompt.value =
                            FamilyInvitePrompt.Open(
                                inviterName = lookup.preview.inviterName,
                                familyName = lookup.preview.familyName,
                            )
                    is InviteLookup.Closed -> _prompt.value = FamilyInvitePrompt.Closed(lookup.reason)
                    is InviteLookup.Unavailable -> _prompt.value = FamilyInvitePrompt.Failed(lookup.message)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _prompt.value = FamilyInvitePrompt.Failed(exception.message ?: ACTION_ERROR)
            }
        }

        private suspend fun memberName(): String =
            try {
                profiles.load().displayName.orEmpty()
            } catch (exception: CancellationException) {
                throw exception
            } catch (ignored: Exception) {
                ""
            }

        private companion object {
            const val ACTION_ERROR = "Não foi possível abrir o convite."
        }
    }
