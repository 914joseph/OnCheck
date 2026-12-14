package com.oncheck.app.ui.common

import androidx.annotation.StringRes
import com.oncheck.app.R
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Contagem regressiva, em segundos inteiros, que impede um novo envio antes da hora. */
class ResendCooldown(
    private val scope: CoroutineScope,
    private val seconds: Int = DEFAULT_SECONDS,
) {
    private val _remaining = MutableStateFlow(0)
    val remaining: StateFlow<Int> = _remaining

    private var job: Job? = null

    /** Começa a contar de [seconds]. Chamar de novo reinicia a contagem. */
    fun start() {
        job?.cancel()
        _remaining.value = seconds
        job =
            scope.launch {
                while (_remaining.value > 0) {
                    delay(ONE_SECOND_MS)
                    _remaining.update { it - 1 }
                }
            }
    }

    companion object {
        /** O provedor de e-mail do servidor também recusa dois envios com menos de 60 s entre eles. */
        const val DEFAULT_SECONDS = 60
        private const val ONE_SECOND_MS = 1_000L
    }
}

/**
 * Reenvio do e-mail de confirmação, com a mesma regra nas três telas que o oferecem: um envio por
 * vez e uma espera depois de cada envio aceito ou recusado por limite. A mensagem de sucesso não diz
 * se a conta existe.
 */
class ConfirmationResender(
    private val scope: CoroutineScope,
    private val authRepository: AuthRepository,
    private val cooldown: ResendCooldown = ResendCooldown(scope),
) {
    data class State(
        val isSending: Boolean = false,
        val waitSeconds: Int = 0,
        @StringRes val messageRes: Int? = null,
        @StringRes val errorRes: Int? = null,
    ) {
        val canResend: Boolean get() = !isSending && waitSeconds == 0
    }

    private val feedback = MutableStateFlow(Feedback())

    val state: Flow<State> =
        combine(feedback, cooldown.remaining) { feedback, remaining ->
            State(
                isSending = feedback.isSending,
                waitSeconds = remaining,
                messageRes = feedback.messageRes,
                errorRes = feedback.errorRes,
            )
        }

    fun resend(email: String) {
        if (!tryStart()) return
        scope.launch {
            try {
                authRepository.resendConfirmationEmail(email)
                feedback.update { it.copy(messageRes = R.string.auth_message_confirmation_resent) }
                cooldown.start()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val limited = e is RemoteException && e.error == RemoteError.RATE_LIMITED
                feedback.update {
                    it.copy(errorRes = if (limited) R.string.auth_error_resend_limit else e.toAccountMessageRes())
                }
                if (limited) cooldown.start()
            } finally {
                feedback.update { it.copy(isSending = false) }
            }
        }
    }

    fun clearFeedback() {
        feedback.update { it.copy(messageRes = null, errorRes = null) }
    }

    /** Reserva o envio de forma atômica: dois toques seguidos nunca chegam ao servidor. */
    private fun tryStart(): Boolean {
        if (cooldown.remaining.value > 0) return false
        while (true) {
            val current = feedback.value
            if (current.isSending) return false
            if (feedback.compareAndSet(current, Feedback(isSending = true))) return true
        }
    }

    private data class Feedback(
        val isSending: Boolean = false,
        @StringRes val messageRes: Int? = null,
        @StringRes val errorRes: Int? = null,
    )
}
