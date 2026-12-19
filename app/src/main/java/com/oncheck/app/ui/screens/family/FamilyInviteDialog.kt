package com.oncheck.app.ui.screens.family

import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.InviteClosedReason

@Composable
fun FamilyInvitePromptHost(
    onSignIn: () -> Unit,
    onJoined: (String) -> Unit,
    viewModel: FamilyInviteViewModel,
    hideAccountPrompt: Boolean = false,
) {
    val prompt by viewModel.prompt.collectAsStateWithLifecycle()
    val submitting by viewModel.submitting.collectAsStateWithLifecycle()
    val acceptedFamilyId by viewModel.acceptedFamilyId.collectAsStateWithLifecycle()
    LaunchedEffect(acceptedFamilyId) {
        val familyId = acceptedFamilyId ?: return@LaunchedEffect
        viewModel.consumeAccepted()
        onJoined(familyId)
    }
    when (val current = prompt) {
        FamilyInvitePrompt.Hidden -> Unit
        FamilyInvitePrompt.Loading ->
            AlertDialog(
                onDismissRequest = { if (!submitting) viewModel.dismiss() },
                title = { Text(stringResource(R.string.family_invite_title)) },
                text = { CircularProgressIndicator() },
                confirmButton = {},
            )
        FamilyInvitePrompt.NeedsAccount ->
            if (!hideAccountPrompt) {
                MessageDialog(
                    text = stringResource(R.string.family_invite_account),
                    confirm = stringResource(R.string.welcome_sign_in),
                    onConfirm = onSignIn,
                    dismiss = stringResource(R.string.action_close),
                    onDismiss = viewModel::dismiss,
                )
            }
        is FamilyInvitePrompt.Open ->
            AlertDialog(
                onDismissRequest = { if (!submitting) viewModel.dismiss() },
                title = { Text(stringResource(R.string.family_invite_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.family_invite_prompt,
                            current.inviterName.ifBlank { stringResource(R.string.profile_name_missing) },
                            current.familyName,
                        ),
                    )
                },
                confirmButton = {
                    TextButton(onClick = viewModel::accept, enabled = !submitting) {
                        Text(stringResource(R.string.family_invite_accept))
                    }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::decline, enabled = !submitting) {
                        Text(stringResource(R.string.family_invite_decline))
                    }
                },
            )
        is FamilyInvitePrompt.Closed ->
            MessageDialog(
                text = stringResource(current.reason.messageRes()),
                confirm = stringResource(R.string.action_ok),
                onConfirm = viewModel::dismiss,
                onDismiss = viewModel::dismiss,
            )
        FamilyInvitePrompt.Declined ->
            MessageDialog(
                text = stringResource(R.string.family_invite_declined_done),
                confirm = stringResource(R.string.action_ok),
                onConfirm = viewModel::dismiss,
                onDismiss = viewModel::dismiss,
            )
        is FamilyInvitePrompt.Failed ->
            MessageDialog(
                text = current.message,
                confirm = stringResource(R.string.action_ok),
                onConfirm = viewModel::dismiss,
                onDismiss = viewModel::dismiss,
            )
    }
}

@Composable
private fun MessageDialog(
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.family_invite_title)) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm) }
        },
        dismissButton = {
            if (dismiss != null) {
                TextButton(onClick = onDismiss) { Text(dismiss) }
            }
        },
    )
}

@StringRes
private fun InviteClosedReason.messageRes(): Int =
    when (this) {
        InviteClosedReason.NOT_FOUND -> R.string.family_invite_missing
        InviteClosedReason.EXPIRED -> R.string.family_invite_expired
        InviteClosedReason.USED -> R.string.family_invite_used
        InviteClosedReason.DECLINED -> R.string.family_invite_declined
        InviteClosedReason.REVOKED -> R.string.family_invite_revoked
        InviteClosedReason.FAMILY_GONE -> R.string.family_error_load
        InviteClosedReason.ALREADY_MEMBER -> R.string.family_invite_already
    }
