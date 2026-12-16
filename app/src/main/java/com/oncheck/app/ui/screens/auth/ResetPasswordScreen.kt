package com.oncheck.app.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.validation.PasswordPolicy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResetPasswordScreen(
    onBack: () -> Unit,
    onFinished: () -> Unit,
    onRequestAgain: () -> Unit,
    viewModel: ResetPasswordViewModel = hiltViewModel(),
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
                title = { Text(stringResource(R.string.auth_reset_password_title)) },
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
            when (state.phase) {
                ResetPasswordPhase.Checking -> CheckingLink(state = state, onRetry = viewModel::retry)
                ResetPasswordPhase.Invalid ->
                    InvalidLink(onRequestAgain = onRequestAgain)
                ResetPasswordPhase.Saved ->
                    SavedPassword(onFinished = onFinished)
                ResetPasswordPhase.Ready ->
                    NewPasswordForm(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun CheckingLink(
    state: ResetPasswordUiState,
    onRetry: () -> Unit,
) {
    if (state.errorRes == null) {
        CircularProgressIndicator(modifier = Modifier.size(32.dp))
        Text(
            text = stringResource(R.string.auth_reset_password_checking),
            style = MaterialTheme.typography.bodyLarge,
        )
    } else {
        Text(
            text = stringResource(state.errorRes),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
private fun InvalidLink(onRequestAgain: () -> Unit) {
    Text(
        text = stringResource(R.string.auth_error_recovery_link),
        style = MaterialTheme.typography.bodyLarge,
    )
    Button(onClick = onRequestAgain, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.auth_reset_password_request_again))
    }
}

@Composable
private fun SavedPassword(onFinished: () -> Unit) {
    Text(
        text = stringResource(R.string.auth_reset_password_done),
        style = MaterialTheme.typography.bodyLarge,
    )
    Button(onClick = onFinished, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.auth_confirm_go_to_sign_in))
    }
}

@Composable
private fun NewPasswordForm(
    state: ResetPasswordUiState,
    viewModel: ResetPasswordViewModel,
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var passwordTouched by remember { mutableStateOf(false) }
    var confirmationTouched by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val check = PasswordPolicy.evaluate(password)
    val passwordErrorText =
        state.passwordError?.let { stringResource(it.messageRes()) }
            ?: when {
                !passwordTouched -> null
                check.tooLong -> stringResource(R.string.auth_error_password_too_long)
                password.isNotEmpty() && !check.isValid -> stringResource(R.string.auth_error_password_policy)
                else -> null
            }
    val confirmationErrorText =
        if (state.confirmationMismatch ||
            (confirmationTouched && confirmation.isNotEmpty() && confirmation != password)
        ) {
            stringResource(R.string.auth_error_password_mismatch)
        } else {
            null
        }
    val canSubmit = check.isValid && password == confirmation && !state.isSubmitting
    val submit = {
        passwordTouched = true
        confirmationTouched = true
        viewModel.submit(password, confirmation)
    }
    Text(
        text = stringResource(R.string.auth_reset_password_description),
        style = MaterialTheme.typography.bodyMedium,
    )
    PasswordField(
        value = password,
        onValueChange = {
            password = it
            viewModel.clearFeedback()
        },
        label = stringResource(R.string.account_change_password_new),
        errorText = passwordErrorText,
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Next,
        onBlur = { passwordTouched = true },
        onDone = { focusManager.moveFocus(FocusDirection.Down) },
        modifier = Modifier.fillMaxWidth(),
    )
    PasswordStrengthMeter(strength = check.strength)
    PasswordChecklist(check = check)
    PasswordField(
        value = confirmation,
        onValueChange = {
            confirmation = it
            viewModel.clearFeedback()
        },
        label = stringResource(R.string.auth_reset_password_confirm_label),
        errorText = confirmationErrorText,
        enabled = !state.isSubmitting,
        onBlur = { confirmationTouched = true },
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
        text = stringResource(R.string.auth_reset_password_save),
        isSubmitting = state.isSubmitting,
        enabled = canSubmit,
        onClick = submit,
    )
}
