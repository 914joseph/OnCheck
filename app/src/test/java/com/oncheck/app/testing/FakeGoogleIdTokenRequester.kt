package com.oncheck.app.testing

import android.content.Context
import com.oncheck.app.data.remote.GoogleCredentialResult
import com.oncheck.app.data.remote.GoogleIdTokenRequester
import kotlinx.coroutines.delay

/** Seletor de contas em memória. Não abre o Credential Manager. */
class FakeGoogleIdTokenRequester : GoogleIdTokenRequester {
    var next: GoogleCredentialResult = GoogleCredentialResult.Token(idToken = "google-token", rawNonce = "nonce-raw")
    var requestCount: Int = 0
        private set
    var latencyMs: Long = 0

    override fun bind(context: Context) = Unit

    override suspend fun request(): GoogleCredentialResult {
        requestCount++
        delay(latencyMs)
        return next
    }
}
