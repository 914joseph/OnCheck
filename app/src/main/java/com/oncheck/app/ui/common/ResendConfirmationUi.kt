package com.oncheck.app.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.oncheck.app.R

/** Botão de reenviar o e-mail de confirmação; durante a espera mostra os segundos que faltam. */
@Composable
fun ResendConfirmationButton(
    state: ConfirmationResender.State,
    onClick: () -> Unit,
    outlined: Boolean = true,
) {
    val label =
        if (state.waitSeconds > 0) {
            stringResource(R.string.auth_resend_wait, state.waitSeconds)
        } else {
            stringResource(R.string.auth_resend)
        }
    if (outlined) {
        OutlinedButton(onClick = onClick, enabled = state.canResend, modifier = Modifier.fillMaxWidth()) {
            Text(label)
        }
    } else {
        Button(onClick = onClick, enabled = state.canResend, modifier = Modifier.fillMaxWidth()) {
            Text(label)
        }
    }
}

/** Resultado do último reenvio: aviso de sucesso ou o erro em português. */
@Composable
fun ResendFeedback(state: ConfirmationResender.State) {
    state.messageRes?.let { message ->
        Text(
            text = stringResource(message),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    state.errorRes?.let { error ->
        Text(
            text = stringResource(error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
