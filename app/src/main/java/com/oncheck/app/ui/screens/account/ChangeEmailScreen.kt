package com.oncheck.app.ui.screens.account

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.validation.NewEmailError
import com.oncheck.app.ui.screens.auth.EmailField
import com.oncheck.app.ui.screens.auth.PasswordField
import com.oncheck.app.ui.screens.auth.SubmitButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeEmailScreen(
    onBack: () -> Unit,
    onSessionEnded: () -> Unit,
    viewModel: ChangeEmailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // A senha atual vive só neste composable, nunca em rememberSaveable nem no ViewModel.
    var currentPassword by remember { mutableStateOf("") }

    LaunchedEffect(state.session) {
        val session = state.session
        if (session is Session.Guest || session is Session.Undecided) onSessionEnded()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = { Text(stringResource(R.string.account_change_email_heading)) },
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
            val session = state.session
            val changedTo = state.changedTo
            when {
                changedTo != null ->
                    AccountResultPanel(
                        title = stringResource(R.string.account_change_email_success_title),
                        message = stringResource(R.string.account_change_email_success_message, changedTo),
                        buttonText = stringResource(R.string.account_back),
                        onButton = onBack,
                    )
                session is Session.Authenticated && AuthProvider.EMAIL !in session.providers ->
                    AccountResultPanel(
                        title = stringResource(R.string.account_change_email_heading),
                        message = stringResource(R.string.account_google_only_email),
                        buttonText = stringResource(R.string.account_back),
                        onButton = onBack,
                    )
                session is Session.Authenticated -> {
                    val newEmailErrorText =
                        state.newEmailError?.let { error -> stringResource(error.messageRes()) }
                    val canSubmit =
                        state.canSubmit && currentPassword.isNotEmpty() && !state.isSubmitting
                    val submit = {
                        if (canSubmit) {
                            viewModel.dismissError()
                            viewModel.changeEmail(currentPassword)
                            currentPassword = ""
                        }
                    }
                    Text(
                        text = stringResource(R.string.account_change_email_description),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    EmailField(
                        value = state.newEmail,
                        onValueChange = viewModel::onNewEmailChange,
                        label = stringResource(R.string.account_change_email_new_label),
                        errorText = newEmailErrorText,
                        enabled = !state.isSubmitting,
                        imeAction = ImeAction.Next,
                        onBlur = viewModel::onNewEmailBlur,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PasswordField(
                        value = currentPassword,
                        onValueChange = {
                            currentPassword = it
                            viewModel.dismissError()
                        },
                        label = stringResource(R.string.account_current_password),
                        errorText = null,
                        enabled = !state.isSubmitting,
                        onDone = submit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.errorRes?.let { error ->
                        Text(
                            text = stringResource(error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    SubmitButton(
                        text = stringResource(R.string.account_change_email_submit),
                        isSubmitting = state.isSubmitting,
                        enabled = state.canSubmit && currentPassword.isNotEmpty(),
                        onClick = submit,
                    )
                }
            }
        }
    }
}

@StringRes
internal fun NewEmailError.messageRes(): Int =
    when (this) {
        NewEmailError.EMPTY -> R.string.auth_error_email_empty
        NewEmailError.INVALID -> R.string.auth_error_email_invalid
        NewEmailError.SAME_AS_CURRENT -> R.string.account_error_email_same
    }
