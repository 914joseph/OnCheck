package com.oncheck.app.testing

import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.GoogleAccountProfile
import com.oncheck.app.domain.model.GoogleAccountRules
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteUser
import kotlinx.coroutines.delay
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
    private val googleTokens = mutableMapOf<String, String>()
    private val googleProfiles = mutableMapOf<String, GoogleAccountProfile>()
    private val state = MutableStateFlow(initialStatus)

    override val status: Flow<RemoteAuthStatus> = state

    var signOutCount: Int = 0
        private set

    /** Quantos e-mails de confirmação o servidor aceitou enviar. */
    var resendCount: Int = 0
        private set

    var lastResentEmail: String? = null
        private set

    /** Quantos e-mails de redefinição de senha o servidor aceitou enviar. */
    var resetRequestCount: Int = 0
        private set

    var lastResetEmail: String? = null
        private set

    /** Quantas senhas o link de recuperação chegou a gravar. */
    var recoveryCompleteCount: Int = 0
        private set

    private val recoveryCodes = mutableMapOf<String, String>()
    private var heldRecoveryEmail: String? = null

    /** Quantos pedidos de troca de e-mail o servidor aceitou; o e-mail só muda com [confirmEmailChange]. */
    var emailUpdateCount: Int = 0
        private set

    var lastRequestedEmail: String? = null
        private set

    private var pendingEmailChange: Pair<String, String>? = null

    /** Quantas trocas de senha o servidor aplicou. */
    var passwordUpdateCount: Int = 0
        private set

    /** Quantas reautenticações Google deram certo. */
    var googleReauthCount: Int = 0
        private set

    /** Tempo virtual que cada chamada de entrar, cadastrar e reenviar leva, para testar toques repetidos. */
    var latencyMs: Long = 0

    /** Sem [verified], o servidor recusa o login com [RemoteError.EMAIL_NOT_CONFIRMED]. */
    fun addAccount(
        email: String,
        password: String,
        id: String = "user-${accounts.size + 1}",
        verified: Boolean = true,
    ) {
        accounts[email.normalized()] = Account(id, email.normalized(), password, verified)
    }

    /** Conta que entra com o [idToken]. Sem [password], a única forma de entrar é o Google. */
    fun addGoogleAccount(
        idToken: String,
        email: String,
        id: String = "user-${accounts.size + 1}",
        password: String? = null,
        profile: GoogleAccountProfile? = null,
    ) {
        val normalized = email.normalized()
        val providers =
            if (password == null) {
                setOf(AuthProvider.GOOGLE)
            } else {
                setOf(AuthProvider.EMAIL, AuthProvider.GOOGLE)
            }
        accounts[normalized] =
            Account(
                id = id,
                email = normalized,
                password = password.orEmpty(),
                verified = true,
                providers = providers,
                googleIdentityId = "google-$id",
            )
        googleTokens[idToken] = id
        if (profile != null) googleProfiles[id] = profile
    }

    /** Perfil Google da conta, usado quando ela tem o provedor. `null` tira o que estava guardado. */
    fun setGoogleAccountProfile(
        userId: String,
        profile: GoogleAccountProfile?,
    ) {
        if (profile == null) googleProfiles.remove(userId) else googleProfiles[userId] = profile
    }

    /** O clique no link do e-mail: a sessão aberta só vê a mudança depois de [refreshSession]. */
    fun confirmEmail(email: String) {
        val key = email.normalized()
        accounts[key]?.let { accounts[key] = it.copy(verified = true) }
    }

    /** O clique no link de troca de e-mail: aí sim a conta passa a usar o endereço novo. */
    fun confirmEmailChange() {
        val (userId, newEmail) = pendingEmailChange ?: return
        val account = accounts.values.firstOrNull { it.id == userId } ?: return
        accounts.remove(account.email)
        accounts[newEmail] = account.copy(email = newEmail)
        pendingEmailChange = null
        if (currentUser()?.id == userId) {
            state.value = RemoteAuthStatus.Authenticated(account.copy(email = newEmail).toUser())
        }
    }

    fun setStatus(status: RemoteAuthStatus) {
        state.value = status
    }

    override fun currentUser(): RemoteUser? = (state.value as? RemoteAuthStatus.Authenticated)?.user

    override fun googleAccountProfile(): GoogleAccountProfile? {
        val user = currentUser() ?: return null
        if (AuthProvider.GOOGLE !in user.providers) return null
        return googleProfiles[user.id]
    }

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ) {
        beforeCall()
        delay(latencyMs)
        val account = accounts[email.normalized()]
        if (account == null || AuthProvider.EMAIL !in account.providers || account.password != password) {
            throw RemoteException(RemoteError.INVALID_CREDENTIALS)
        }
        if (!account.verified) throw RemoteException(RemoteError.EMAIL_NOT_CONFIRMED)
        state.value = RemoteAuthStatus.Authenticated(account.toUser())
    }

    override suspend fun signInWithGoogle(
        idToken: String,
        rawNonce: String,
    ) {
        beforeCall()
        delay(latencyMs)
        if (idToken.isBlank() || rawNonce.isBlank()) throw RemoteException(RemoteError.UNKNOWN)
        val accountId = googleTokens[idToken] ?: throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
        val account =
            accounts.values.firstOrNull { it.id == accountId }
                ?: throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
        state.value = RemoteAuthStatus.Authenticated(account.toUser())
    }

    override suspend fun linkGoogle(
        idToken: String,
        rawNonce: String,
    ) {
        beforeCall()
        delay(latencyMs)
        if (idToken.isBlank() || rawNonce.isBlank()) throw RemoteException(RemoteError.UNKNOWN)
        val user = currentUser() ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
        val owner = googleTokens[idToken]
        if (owner != null && owner != user.id) throw RemoteException(RemoteError.IDENTITY_ALREADY_LINKED)
        googleTokens[idToken] = user.id
        val updated =
            user.copy(
                providers = user.providers + AuthProvider.GOOGLE,
                googleIdentityId = user.googleIdentityId ?: "google-${user.id}",
            )
        replaceAccount(updated)
        state.value = RemoteAuthStatus.Authenticated(updated)
    }

    override suspend fun unlinkGoogle(identityId: String) {
        beforeCall()
        delay(latencyMs)
        val user = currentUser() ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
        if (!GoogleAccountRules.canUnlink(user.providers)) {
            throw RemoteException(RemoteError.CANNOT_UNLINK_ONLY_LOGIN)
        }
        if (user.googleIdentityId != identityId) throw RemoteException(RemoteError.NOT_FOUND)
        val updated = user.copy(providers = user.providers - AuthProvider.GOOGLE, googleIdentityId = null)
        replaceAccount(updated)
        googleTokens.entries.removeAll { it.value == user.id }
        state.value = RemoteAuthStatus.Authenticated(updated)
    }

    override suspend fun updateEmail(newEmail: String) {
        beforeCall()
        delay(latencyMs)
        val user = currentUser() ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
        if (AuthProvider.EMAIL !in user.providers) {
            throw RemoteException(RemoteError.EMAIL_PROVIDER_REQUIRED)
        }
        val normalized = newEmail.normalized()
        if (accounts.values.any { it.email == normalized && it.id != user.id }) {
            throw RemoteException(RemoteError.EMAIL_ALREADY_USED)
        }
        emailUpdateCount++
        lastRequestedEmail = normalized
        pendingEmailChange = user.id to normalized
    }

    override suspend fun updatePassword(
        newPassword: String,
        currentPassword: String,
    ) {
        beforeCall()
        delay(latencyMs)
        val user = currentUser() ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
        if (AuthProvider.EMAIL !in user.providers) {
            throw RemoteException(RemoteError.EMAIL_PROVIDER_REQUIRED)
        }
        val account =
            accounts.values.firstOrNull { it.id == user.id }
                ?: throw RemoteException(RemoteError.INVALID_CREDENTIALS)
        if (account.password != currentPassword) throw RemoteException(RemoteError.INVALID_CREDENTIALS)
        if (account.password == newPassword) throw RemoteException(RemoteError.SAME_PASSWORD)
        accounts[account.email] = account.copy(password = newPassword)
        passwordUpdateCount++
    }

    override suspend fun reauthenticateWithGoogle(
        idToken: String,
        rawNonce: String,
    ) {
        beforeCall()
        delay(latencyMs)
        if (idToken.isBlank() || rawNonce.isBlank()) throw RemoteException(RemoteError.UNKNOWN)
        val user = currentUser() ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
        val owner = googleTokens[idToken] ?: throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
        if (owner != user.id) throw RemoteException(RemoteError.GOOGLE_WRONG_ACCOUNT)
        googleReauthCount++
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
    ) {
        beforeCall()
        delay(latencyMs)
        if (accounts.containsKey(email.normalized())) throw RemoteException(RemoteError.EMAIL_ALREADY_USED)
        if (password.length < MIN_PASSWORD_LENGTH) throw RemoteException(RemoteError.WEAK_PASSWORD)
        addAccount(email, password, verified = !requireEmailConfirmation)
        if (!requireEmailConfirmation) signInWithEmail(email, password)
    }

    /** Responde igual exista a conta ou não, como o servidor real. */
    override suspend fun resendConfirmationEmail(email: String) {
        beforeCall()
        delay(latencyMs)
        resendCount++
        lastResentEmail = email
    }

    /** Responde igual exista a conta ou não, como o servidor real. */
    override suspend fun requestPasswordReset(email: String) {
        beforeCall()
        delay(latencyMs)
        resetRequestCount++
        lastResetEmail = email.normalized()
    }

    /** Código que [openRecoveryCode] aceita uma vez, como o link do e-mail. */
    fun issueRecoveryCode(email: String): String {
        val code = "recovery-${recoveryCodes.size + 1}"
        recoveryCodes[code] = email.normalized()
        return code
    }

    override suspend fun openRecoveryCode(code: String) {
        beforeCall()
        delay(latencyMs)
        val email =
            recoveryCodes.remove(code) ?: throw RemoteException(RemoteError.RECOVERY_LINK_INVALID)
        if (accounts[email] == null) throw RemoteException(RemoteError.RECOVERY_LINK_INVALID)
        heldRecoveryEmail = email
    }

    override suspend fun completePasswordRecovery(newPassword: String) {
        beforeCall()
        delay(latencyMs)
        val email = heldRecoveryEmail ?: throw RemoteException(RemoteError.RECOVERY_LINK_INVALID)
        val account = accounts[email] ?: throw RemoteException(RemoteError.RECOVERY_LINK_INVALID)
        if (account.password == newPassword) throw RemoteException(RemoteError.SAME_PASSWORD)
        accounts[email] = account.copy(password = newPassword)
        heldRecoveryEmail = null
        recoveryCompleteCount++
    }

    override suspend fun refreshSession() {
        beforeCall()
        val user = currentUser() ?: throw RemoteException(RemoteError.SESSION_EXPIRED)
        val account = accounts.values.firstOrNull { it.id == user.id }
        if (account != null) {
            state.value = RemoteAuthStatus.Authenticated(account.toUser())
        }
    }

    override suspend fun signOut() {
        signOutCount++
        state.value = RemoteAuthStatus.NotAuthenticated
    }

    private fun String.normalized() = trim().lowercase()

    private fun replaceAccount(user: RemoteUser) {
        val account = accounts.values.firstOrNull { it.id == user.id } ?: return
        accounts[account.email] =
            account.copy(providers = user.providers, googleIdentityId = user.googleIdentityId)
    }

    private fun Account.toUser() =
        RemoteUser(
            id = id,
            email = email,
            emailVerified = verified,
            providers = providers,
            googleIdentityId = googleIdentityId,
        )

    private data class Account(
        val id: String,
        val email: String,
        val password: String,
        val verified: Boolean,
        val providers: Set<AuthProvider> = setOf(AuthProvider.EMAIL),
        val googleIdentityId: String? = null,
    )

    private companion object {
        const val MIN_PASSWORD_LENGTH = 6
    }
}
