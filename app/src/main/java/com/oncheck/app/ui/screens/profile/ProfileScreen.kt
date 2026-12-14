package com.oncheck.app.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.GoogleAccountRules
import com.oncheck.app.domain.model.Session
import com.oncheck.app.ui.common.ResendConfirmationButton
import com.oncheck.app.ui.common.ResendFeedback
import com.oncheck.app.ui.screens.auth.PasswordField
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onSignIn: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var signOutStep by rememberSaveable { mutableStateOf(SignOutStep.NONE) }
    var unlinkGoogleOpen by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(state.messageRes) {
        if (state.messageRes == R.string.profile_message_google_unlinked) unlinkGoogleOpen = false
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_profile)) }) },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val session = state.session) {
                Session.Loading ->
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                // Undecided só existe antes do Bem-vindo; se aparecer aqui, a pessoa já está usando o app.
                Session.Undecided,
                Session.Guest,
                -> GuestContent(onSignIn = onSignIn)
                is Session.Authenticated ->
                    SignedInContent(
                        state = state,
                        session = session,
                        onSync = viewModel::syncNow,
                        onResendConfirmation = viewModel::resendConfirmation,
                        onRecheckEmail = viewModel::recheckEmailVerification,
                        onLinkGoogle = {
                            viewModel.prepareGoogleSignIn(context)
                            viewModel.linkGoogle()
                        },
                        onUnlinkGoogle = {
                            viewModel.dismissError()
                            unlinkGoogleOpen = true
                        },
                        onSignOut = { signOutStep = SignOutStep.CHOOSE },
                    )
            }
            Feedback(state)
        }
    }

    when (signOutStep) {
        SignOutStep.NONE -> Unit
        SignOutStep.CHOOSE ->
            SignOutChoiceDialog(
                onKeep = {
                    signOutStep = SignOutStep.NONE
                    viewModel.signOut(keepData = true)
                },
                onErase = { signOutStep = SignOutStep.CONFIRM_ERASE },
                onCancel = { signOutStep = SignOutStep.NONE },
            )
        SignOutStep.CONFIRM_ERASE ->
            EraseConfirmationDialog(
                onConfirm = {
                    signOutStep = SignOutStep.NONE
                    viewModel.signOut(keepData = false)
                },
                onCancel = { signOutStep = SignOutStep.NONE },
            )
    }

    if (unlinkGoogleOpen) {
        UnlinkGoogleDialog(
            isSubmitting = state.isSubmitting,
            errorRes = state.errorRes,
            onConfirm = viewModel::unlinkGoogle,
            onCancel = {
                unlinkGoogleOpen = false
                viewModel.dismissError()
            },
        )
    }
}

/** Passos do diálogo de saída: nada é alterado antes do último botão de cada caminho. */
private enum class SignOutStep {
    NONE,
    CHOOSE,
    CONFIRM_ERASE,
}

@Composable
private fun SignOutChoiceDialog(
    onKeep: () -> Unit,
    onErase: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.profile_sign_out_title)) },
        text = { Text(stringResource(R.string.profile_sign_out_message)) },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onKeep) {
                    Text(stringResource(R.string.profile_sign_out_keep))
                }
                TextButton(
                    onClick = onErase,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.profile_sign_out_erase))
                }
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.profile_cancel))
                }
            }
        },
    )
}

@Composable
private fun EraseConfirmationDialog(
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.profile_erase_title)) },
        text = { Text(stringResource(R.string.profile_erase_message)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.profile_erase_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
    )
}

@Composable
private fun GuestContent(onSignIn: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = stringResource(R.string.profile_guest_badge),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
    Text(
        text = stringResource(R.string.profile_guest_description),
        style = MaterialTheme.typography.bodyMedium,
    )
    Button(
        onClick = onSignIn,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.profile_guest_sign_in))
    }
}

@Composable
private fun SignedInContent(
    state: ProfileUiState,
    session: Session.Authenticated,
    onSync: () -> Unit,
    onResendConfirmation: () -> Unit,
    onRecheckEmail: () -> Unit,
    onLinkGoogle: () -> Unit,
    onUnlinkGoogle: () -> Unit,
    onSignOut: () -> Unit,
) {
    Text(
        text = stringResource(R.string.profile_signed_in, session.email),
        style = MaterialTheme.typography.headlineSmall,
    )
    EmailVerificationStatus(
        state = state,
        session = session,
        onResend = onResendConfirmation,
        onRecheck = onRecheckEmail,
    )
    GoogleAccountCard(
        session = session,
        isSubmitting = state.isSubmitting || state.isSyncing,
        onLink = onLinkGoogle,
        onUnlink = onUnlinkGoogle,
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.profile_sync_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = lastSyncText(state.lastSyncAt),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = onSync,
                enabled = !state.isSyncing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.profile_sync_now))
                }
            }
            Text(
                text = stringResource(R.string.profile_cloud_note),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    OutlinedButton(
        onClick = onSignOut,
        enabled = !state.isSubmitting && !state.isSyncing,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.profile_sign_out))
    }
}

/** Estado de verificação do e-mail. Só informa e oferece o reenvio: nada no app depende dele. */
@Composable
private fun EmailVerificationStatus(
    state: ProfileUiState,
    session: Session.Authenticated,
    onResend: () -> Unit,
    onRecheck: () -> Unit,
) {
    if (session.emailVerified) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.profile_email_verified),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.profile_email_unverified),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.profile_email_unverified_hint, session.email),
                style = MaterialTheme.typography.bodyMedium,
            )
            ResendConfirmationButton(state = state.resend, onClick = onResend, outlined = false)
            ResendFeedback(state.resend)
            OutlinedButton(
                onClick = onRecheck,
                enabled = !state.isCheckingEmail,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.isCheckingEmail) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.profile_email_check))
                }
            }
        }
    }
}

@Composable
private fun GoogleAccountCard(
    session: Session.Authenticated,
    isSubmitting: Boolean,
    onLink: () -> Unit,
    onUnlink: () -> Unit,
) {
    val linked = AuthProvider.GOOGLE in session.providers
    val canUnlink = GoogleAccountRules.canUnlink(session.providers)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.profile_google_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text =
                    stringResource(
                        if (linked) R.string.profile_google_linked else R.string.profile_google_not_linked,
                    ),
                style = MaterialTheme.typography.bodyMedium,
            )
            when {
                !linked ->
                    OutlinedButton(
                        onClick = onLink,
                        enabled = !isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.profile_google_link))
                    }
                canUnlink ->
                    OutlinedButton(
                        onClick = onUnlink,
                        enabled = !isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.profile_google_unlink))
                    }
                else ->
                    Text(
                        text = stringResource(R.string.profile_google_only_method),
                        style = MaterialTheme.typography.bodySmall,
                    )
            }
        }
    }
}

@Composable
private fun UnlinkGoogleDialog(
    isSubmitting: Boolean,
    @androidx.annotation.StringRes errorRes: Int?,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onCancel() },
        title = { Text(stringResource(R.string.profile_google_unlink_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.profile_google_unlink_message))
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.profile_password),
                    errorText = null,
                    enabled = !isSubmitting,
                    onDone = { if (password.isNotEmpty() && !isSubmitting) onConfirm(password) },
                )
                errorRes?.let { error ->
                    Text(
                        text = stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty() && !isSubmitting,
            ) {
                Text(stringResource(R.string.profile_google_unlink_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isSubmitting) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
    )
}

@Composable
private fun lastSyncText(lastSyncAt: Long?): String {
    if (lastSyncAt == null) return stringResource(R.string.profile_sync_never)
    val formatted =
        remember(lastSyncAt) {
            DateFormat
                .getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(lastSyncAt))
        }
    return stringResource(R.string.profile_sync_last, formatted)
}

@Composable
private fun Feedback(state: ProfileUiState) {
    state.errorRes?.let { error ->
        Text(
            text = stringResource(error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    state.messageRes?.let { message ->
        Text(
            text = stringResource(message),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
