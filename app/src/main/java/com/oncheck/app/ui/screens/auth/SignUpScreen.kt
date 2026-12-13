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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.Session
import com.oncheck.app.ui.common.ResendConfirmationButton
import com.oncheck.app.ui.common.ResendFeedback

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignUpScreen(
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    onGoToSignIn: () -> Unit,
    viewModel: SignUpViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.session) {
        if (state.session is Session.Authenticated) onSignedIn()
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
                title = { Text(stringResource(R.string.auth_sign_up_screen_title)) },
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
            val pendingEmail = state.pendingConfirmationEmail
            if (pendingEmail != null) {
                ConfirmEmailPanel(
                    state = state,
                    email = pendingEmail,
                    onResend = viewModel::resendConfirmation,
                    onGoToSignIn = onGoToSignIn,
                )
            } else {
                SignUpForm(state = state, viewModel = viewModel, onGoToSignIn = onGoToSignIn)
            }
        }
    }
}

@Composable
private fun SignUpForm(
    state: SignUpUiState,
    viewModel: SignUpViewModel,
    onGoToSignIn: () -> Unit,
) {
    val fields by viewModel.formFields.collectAsStateWithLifecycle()
    Text(
        text = stringResource(R.string.auth_sign_up_heading),
        style = MaterialTheme.typography.headlineSmall,
    )
    Text(
        text = stringResource(R.string.auth_sign_up_description),
        style = MaterialTheme.typography.bodyMedium,
    )
    EmailField(
        value = fields.email,
        onValueChange = viewModel::onEmailChange,
        label = stringResource(R.string.profile_email),
        errorText = state.emailError?.let { stringResource(it.messageRes()) },
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Next,
        onBlur = { viewModel.onFieldBlur(SignUpField.EMAIL) },
        modifier = Modifier.fillMaxWidth(),
    )
    EmailField(
        value = fields.emailConfirmation,
        onValueChange = viewModel::onEmailConfirmationChange,
        label = stringResource(R.string.auth_email_confirmation_label),
        errorText = state.confirmationError?.let { stringResource(it.messageRes()) },
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Next,
        onBlur = { viewModel.onFieldBlur(SignUpField.CONFIRMATION) },
        modifier = Modifier.fillMaxWidth(),
    )
    PasswordField(
        value = fields.password,
        onValueChange = viewModel::onPasswordChange,
        label = stringResource(R.string.profile_password),
        errorText = state.passwordError?.let { stringResource(it.messageRes()) },
        enabled = !state.isSubmitting,
        onBlur = { viewModel.onFieldBlur(SignUpField.PASSWORD) },
        onDone = viewModel::signUp,
        modifier = Modifier.fillMaxWidth(),
    )
    PasswordStrengthMeter(strength = state.passwordCheck.strength)
    PasswordChecklist(check = state.passwordCheck)
    state.errorRes?.let { error ->
        Text(
            text = stringResource(error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    SubmitButton(
        text = stringResource(R.string.profile_sign_up),
        isSubmitting = state.isSubmitting,
        enabled = state.canSubmit,
        onClick = viewModel::signUp,
    )
    TextButton(
        onClick = onGoToSignIn,
        enabled = !state.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.auth_go_to_sign_in))
    }
}

@Composable
private fun ConfirmEmailPanel(
    state: SignUpUiState,
    email: String,
    onResend: () -> Unit,
    onGoToSignIn: () -> Unit,
) {
    Text(
        text = stringResource(R.string.auth_confirm_title),
        style = MaterialTheme.typography.headlineSmall,
    )
    Text(
        text = stringResource(R.string.auth_confirm_message, email),
        style = MaterialTheme.typography.bodyMedium,
    )
    Button(onClick = onGoToSignIn, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.auth_confirm_go_to_sign_in))
    }
    ResendConfirmationButton(state = state.resend, onClick = onResend)
    ResendFeedback(state.resend)
}
