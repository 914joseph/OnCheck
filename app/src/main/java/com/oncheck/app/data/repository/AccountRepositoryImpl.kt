package com.oncheck.app.data.repository

import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.AvatarPath
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ReauthenticationProof
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteStorageDataSource
import com.oncheck.app.domain.repository.AccountRepository
import com.oncheck.app.domain.repository.DeleteAccountResult
import com.oncheck.app.domain.repository.ProfileDisplayCache
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.domain.validation.EmailValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * A exclusão é destrutiva e não tem volta. Por isso a ordem é: reautenticar, limpar o Storage,
 * excluir a conta no servidor e só então apagar os dados locais e encerrar a sessão. Uma falha
 * antes da RPC não toca no aparelho; uma falha depois dela não finge sucesso.
 */
class AccountRepositoryImpl
    @Inject
    constructor(
        private val auth: RemoteAuthDataSource,
        private val remoteData: RemoteDataSource,
        private val storage: RemoteStorageDataSource,
        private val syncRepository: SyncRepository,
        private val sessionManager: SessionManager,
        private val profileDisplayCache: ProfileDisplayCache,
    ) : AccountRepository {
        override suspend fun deleteAccount(proof: ReauthenticationProof): DeleteAccountResult {
            val session =
                sessionManager.session.first() as? Session.Authenticated
                    ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)

            reauthenticate(session, proof)
            val afterReauthentication =
                sessionManager.session.first() as? Session.Authenticated
                    ?: throw RemoteException(RemoteError.NOT_AUTHENTICATED)
            if (afterReauthentication.userId != session.userId) {
                throw RemoteException(RemoteError.GOOGLE_WRONG_ACCOUNT)
            }

            deleteStorageObjects(session.userId)
            remoteData.deleteAccount()

            // A conta já sumiu no servidor: nem cancelamento pode deixar a sessão aberta apontando
            // para uma conta inexistente.
            return withContext(NonCancellable) {
                var localFailed = false
                try {
                    syncRepository.clearLocalData()
                } catch (e: CancellationException) {
                    localFailed = true
                } catch (e: Exception) {
                    localFailed = true
                }
                try {
                    profileDisplayCache.clear()
                } catch (e: CancellationException) {
                    localFailed = true
                } catch (e: Exception) {
                    localFailed = true
                }
                try {
                    sessionManager.signOut()
                } catch (e: CancellationException) {
                    localFailed = true
                } catch (e: Exception) {
                    localFailed = true
                }
                if (localFailed) {
                    DeleteAccountResult.SERVER_DELETED_LOCAL_FAILED
                } else {
                    DeleteAccountResult.DELETED
                }
            }
        }

        private suspend fun reauthenticate(
            session: Session.Authenticated,
            proof: ReauthenticationProof,
        ) {
            when (proof) {
                is ReauthenticationProof.Password -> {
                    if (AuthProvider.EMAIL !in session.providers) {
                        throw RemoteException(RemoteError.EMAIL_PROVIDER_REQUIRED)
                    }
                    require(proof.value.isNotEmpty()) { "Informe sua senha atual." }
                    auth.signInWithEmail(EmailValidator.normalize(session.email), proof.value)
                }
                is ReauthenticationProof.Google -> {
                    require(AuthProvider.GOOGLE in session.providers) {
                        "Esta conta não tem login com Google."
                    }
                    auth.reauthenticateWithGoogle(proof.idToken, proof.rawNonce)
                }
            }
        }

        /** Lista e apaga só os caminhos do dono, mesmo que o servidor devolva algo inesperado. */
        private suspend fun deleteStorageObjects(userId: String) {
            val paths =
                storage
                    .listPaths(ProfilePhoto.BUCKET, userId)
                    .filter { AvatarPath.belongsTo(userId, it) }
            if (paths.isNotEmpty()) storage.delete(ProfilePhoto.BUCKET, paths)
        }
    }
