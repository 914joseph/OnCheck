package com.oncheck.app.testing

import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteUser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Autenticação em memória. O logout nunca falha, como na implementação real. */
class FakeRemoteAuthDataSource(
    initialStatus: RemoteAuthStatus = RemoteAuthStatus.NotAuthenticated,
    /** Com `true`, o cadastro cria a conta mas não abre sessão (confirmação de e-mail ligada). */
    var requireEmailConfirmation: Boolean = false,
) : FakeRemote(),
    RemoteAuthDataSource {
    private val accounts = mutableMapOf<String, Account>()
    private val state = MutableStateFlow(initialStatus)

    override val status: Flow<RemoteAuthStatus> = state

    var signOutCount: Int = 0
        private set

    fun addAccount(
        email: String,
        password: String,
        id: String = "user-${accounts.size + 1}",
    ) {
        accounts[email.normalized()] = Account(id, email.normalized(), password)
    }

    fun setStatus(status: RemoteAuthStatus) {
        state.value = status
    }

    override fun currentUser(): RemoteUser? = (state.value as? RemoteAuthStatus.Authenticated)?.user

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ) {
        beforeCall()
        val account = accounts[email.normalized()]
        if (account == null || account.password != password) {
            throw RemoteException(RemoteError.INVALID_CREDENTIALS)
        }
        state.value = RemoteAuthStatus.Authenticated(RemoteUser(account.id, account.email))
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
    ) {
        beforeCall()
        if (accounts.containsKey(email.normalized())) throw RemoteException(RemoteError.EMAIL_ALREADY_USED)
        if (password.length < MIN_PASSWORD_LENGTH) throw RemoteException(RemoteError.WEAK_PASSWORD)
        addAccount(email, password)
        if (!requireEmailConfirmation) signInWithEmail(email, password)
    }

    override suspend fun refreshSession() {
        beforeCall()
        if (currentUser() == null) throw RemoteException(RemoteError.SESSION_EXPIRED)
    }

    override suspend fun signOut() {
        signOutCount++
        state.value = RemoteAuthStatus.NotAuthenticated
    }

    private fun String.normalized() = trim().lowercase()

    private data class Account(
        val id: String,
        val email: String,
        val password: String,
    )

    private companion object {
        const val MIN_PASSWORD_LENGTH = 6
    }
}
