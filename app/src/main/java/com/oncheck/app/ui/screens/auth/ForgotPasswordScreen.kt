package com.oncheck.app.ui.screens.auth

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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgotPasswordScreen(
    onBack: () -> Unit,
    onGoToSignIn: () -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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
                title = { Text(stringResource(R.string.auth_forgot_password_title)) },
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
            if (state.sent) {
                Text(
                    text = stringResource(R.string.auth_forgot_password_sent),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Button(onClick = onGoToSignIn, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.auth_forgot_password_back_to_sign_in))
                }
            } else {
                ForgotPasswordForm(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ForgotPasswordForm(
    state: ForgotPasswordUiState,
    viewModel: ForgotPasswordViewModel,
) {
    val fields by viewModel.formFields.collectAsStateWithLifecycle()
    Text(
        text = stringResource(R.string.auth_forgot_password_heading),
        style = MaterialTheme.typography.headlineSmall,
    )
    Text(
        text = stringResource(R.string.auth_forgot_password_description),
        style = MaterialTheme.typography.bodyMedium,
    )
    EmailField(
        value = fields.email,
        onValueChange = viewModel::onEmailChange,
        label = stringResource(R.string.profile_email),
        errorText = state.emailError?.let { stringResource(it.messageRes()) },
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Done,
        onImeAction = viewModel::send,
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
        text = stringResource(R.string.auth_forgot_password_send),
        isSubmitting = state.isSubmitting,
        enabled = true,
        onClick = viewModel::send,
    )
}
