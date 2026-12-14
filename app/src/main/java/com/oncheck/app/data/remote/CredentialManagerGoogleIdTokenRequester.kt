package com.oncheck.app.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * Fluxo de botão do Credential Manager: o toque em "Entrar com Google" abre o seletor de contas.
 * O ID token segue para o Supabase; nada dele é escrito em log.
 */
class CredentialManagerGoogleIdTokenRequester
    @Inject
    constructor(
        private val webClientId: GoogleWebClientId,
    ) : GoogleIdTokenRequester {
        @Volatile
        private var bound: Context? = null

        override fun bind(context: Context) {
            bound = context
        }

        override suspend fun request(): GoogleCredentialResult {
            if (webClientId.value.isBlank()) throw RemoteException(RemoteError.GOOGLE_NOT_CONFIGURED)
            val context = bound ?: throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
            val (rawNonce, hashedNonce) = GoogleNonce.create()
            val option =
                GetSignInWithGoogleOption
                    .Builder(webClientId.value)
                    .setNonce(hashedNonce)
                    .build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            return try {
                val result =
                    CredentialManager.create(context).getCredential(
                        context = context.findActivity() ?: context,
                        request = request,
                    )
                val credential = result.credential
                if (credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
                }
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                if (idToken.isBlank()) throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
                GoogleCredentialResult.Token(idToken = idToken, rawNonce = rawNonce)
            } catch (e: GetCredentialCancellationException) {
                // O Google devolve "cancelado pelo usuário" quando o token não sai por falta de rede.
                if (!context.hasUsableNetwork()) throw RemoteException(RemoteError.NETWORK)
                GoogleCredentialResult.Cancelled
            } catch (e: GetCredentialInterruptedException) {
                GoogleCredentialResult.Cancelled
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoCredentialException) {
                throw RemoteException(RemoteError.GOOGLE_NO_ACCOUNT)
            } catch (e: GetCredentialProviderConfigurationException) {
                throw RemoteException(RemoteError.GOOGLE_NOT_CONFIGURED)
            } catch (e: GoogleIdTokenParsingException) {
                throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
            } catch (e: GetCredentialException) {
                throw RemoteException(RemoteError.GOOGLE_UNAVAILABLE)
            }
        }
    }

private fun Context.hasUsableNetwork(): Boolean {
    val manager = getSystemService(ConnectivityManager::class.java) ?: return true
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
