package com.oncheck.app.ui.screens.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.DeleteAccountResult
import com.oncheck.app.ui.screens.auth.PasswordField
import com.oncheck.app.ui.screens.auth.SubmitButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteAccountScreen(
    onBack: () -> Unit,
    onContinue: () -> Unit,
    viewModel: DeleteAccountViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = state.session
    var acknowledged by rememberSaveable { mutableStateOf(false) }
    // A senha atual vive só neste composable, nunca em rememberSaveable nem no ViewModel.
    var currentPassword by remember { mutableStateOf("") }
    var confirmOpen by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(state.session, state.result, state.isSubmitting) {
        val session = state.session
        val sessionEnded = session is Session.Guest || session is Session.Undecided
        if (state.result == null && !state.isSubmitting && sessionEnded) onContinue()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (state.result == null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.Default.ChevronLeft,
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    }
                },
                title = { Text(stringResource(R.string.account_delete_heading)) },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val result = state.result
            when {
                result != null ->
                    AccountResultPanel(
                        title =
                            stringResource(
                                if (result == DeleteAccountResult.DELETED) {
                                    R.string.account_delete_done_title
                                } else {
                                    R.string.account_delete_partial_title
                                },
                            ),
                        message =
                            stringResource(
                                if (result == DeleteAccountResult.DELETED) {
                                    R.string.account_delete_done_message
                                } else {
                                    R.string.account_delete_partial_message
                                },
                            ),
                        buttonText = stringResource(R.string.account_continue),
                        isError = result == DeleteAccountResult.SERVER_DELETED_LOCAL_FAILED,
                        onButton = onContinue,
                    )
                session is Session.Authenticated -> {
                    val usesPassword = AuthProvider.EMAIL in session.providers
                    Text(
                        text = stringResource(R.string.account_delete_explanation),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (usesPassword) {
                        PasswordField(
                            value = currentPassword,
                            onValueChange = {
                                currentPassword = it
                                viewModel.dismissError()
                            },
                            label = stringResource(R.string.account_delete_password_label),
                            errorText = null,
                            enabled = !state.isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.account_delete_google_reauth),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = acknowledged,
                                    enabled = !state.isSubmitting,
                                    role = Role.Checkbox,
                                    onValueChange = { acknowledged = it },
                                ),
                    ) {
                        Checkbox(
                            checked = acknowledged,
                            onCheckedChange = null,
                            enabled = !state.isSubmitting,
                        )
                        Text(
                            text = stringResource(R.string.account_delete_ack),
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
                    val canSubmit =
                        acknowledged &&
                            (!usesPassword || currentPassword.isNotEmpty()) &&
                            !state.isSubmitting
                    SubmitButton(
                        text = stringResource(R.string.account_delete_submit),
                        isSubmitting = state.isSubmitting,
                        enabled = canSubmit,
                        onClick = { confirmOpen = true },
                    )
                }
                else ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
            }
        }
    }

    if (confirmOpen && session is Session.Authenticated) {
        AlertDialog(
            onDismissRequest = { confirmOpen = false },
            title = { Text(stringResource(R.string.account_delete_confirm_title)) },
            text = { Text(stringResource(R.string.account_delete_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmOpen = false
                        if (AuthProvider.EMAIL in session.providers) {
                            val password = currentPassword
                            currentPassword = ""
                            viewModel.deleteAccount(password)
                        } else {
                            viewModel.prepareGoogleSignIn(context)
                            viewModel.deleteAccount("")
                        }
                    },
                ) {
                    Text(stringResource(R.string.account_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
