package com.oncheck.app.ui.screens.account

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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.validation.PasswordPolicy
import com.oncheck.app.ui.screens.auth.PasswordChecklist
import com.oncheck.app.ui.screens.auth.PasswordField
import com.oncheck.app.ui.screens.auth.PasswordStrengthMeter
import com.oncheck.app.ui.screens.auth.SubmitButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePasswordScreen(
    onBack: () -> Unit,
    onSessionEnded: () -> Unit,
    viewModel: ChangePasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // As senhas vivem só neste composable, nunca em rememberSaveable nem no ViewModel.
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newPasswordTouched by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val check = PasswordPolicy.evaluate(newPassword)

    LaunchedEffect(state.session) {
        val session = state.session
        if (session is Session.Guest || session is Session.Undecided) onSessionEnded()
    }
    LaunchedEffect(state.changed) {
        if (state.changed) {
            currentPassword = ""
            newPassword = ""
            newPasswordTouched = false
        }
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
                title = { Text(stringResource(R.string.account_change_password_heading)) },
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
            when {
                state.changed ->
                    AccountResultPanel(
                        title = stringResource(R.string.account_change_password_success_title),
                        message = stringResource(R.string.account_change_password_success_message),
                        buttonText = stringResource(R.string.account_back),
                        onButton = onBack,
                    )
                session is Session.Authenticated && AuthProvider.EMAIL !in session.providers ->
                    AccountResultPanel(
                        title = stringResource(R.string.account_change_password_heading),
                        message = stringResource(R.string.account_google_only_password),
                        buttonText = stringResource(R.string.account_back),
                        onButton = onBack,
                    )
                session is Session.Authenticated -> {
                    val sameAsCurrent =
                        currentPassword.isNotEmpty() && newPassword.isNotEmpty() && currentPassword == newPassword
                    val newPasswordErrorText =
                        when {
                            sameAsCurrent -> stringResource(R.string.profile_error_same_password)
                            !newPasswordTouched -> null
                            check.tooLong -> stringResource(R.string.auth_error_password_too_long)
                            !check.isValid -> stringResource(R.string.auth_error_password_policy)
                            else -> null
                        }
                    val canSubmit =
                        currentPassword.isNotEmpty() &&
                            check.isValid &&
                            !sameAsCurrent &&
                            !state.isSubmitting
                    val submit = {
                        if (canSubmit) {
                            newPasswordTouched = true
                            viewModel.changePassword(currentPassword, newPassword)
                        }
                    }
                    Text(
                        text = stringResource(R.string.account_change_password_description),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    PasswordField(
                        value = currentPassword,
                        onValueChange = {
                            currentPassword = it
                            viewModel.clearFeedback()
                        },
                        label = stringResource(R.string.account_current_password),
                        errorText = null,
                        enabled = !state.isSubmitting,
                        imeAction = ImeAction.Next,
                        onDone = { focusManager.moveFocus(FocusDirection.Down) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PasswordField(
                        value = newPassword,
                        onValueChange = {
                            newPassword = it
                            viewModel.clearFeedback()
                        },
                        label = stringResource(R.string.account_change_password_new),
                        errorText = newPasswordErrorText,
                        enabled = !state.isSubmitting,
                        onBlur = { newPasswordTouched = true },
                        onDone = submit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PasswordStrengthMeter(strength = check.strength)
                    PasswordChecklist(check = check)
                    state.errorRes?.let { error ->
                        Text(
                            text = stringResource(error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    SubmitButton(
                        text = stringResource(R.string.account_change_password_submit),
                        isSubmitting = state.isSubmitting,
                        enabled = canSubmit,
                        onClick = submit,
                    )
                }
            }
        }
    }
}
