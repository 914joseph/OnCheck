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
fun SignInScreen(
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    onGoToSignUp: () -> Unit,
    viewModel: SignInViewModel = hiltViewModel(),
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
                title = { Text(stringResource(R.string.auth_sign_in_screen_title)) },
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
            SignInForm(state = state, viewModel = viewModel)
            TextButton(
                onClick = onGoToSignUp,
                enabled = !state.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.auth_go_to_sign_up))
            }
            Text(
                text = stringResource(R.string.profile_local_only),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SignInForm(
    state: SignInUiState,
    viewModel: SignInViewModel,
) {
    val fields by viewModel.formFields.collectAsStateWithLifecycle()
    Text(
        text = stringResource(R.string.profile_sign_in_title),
        style = MaterialTheme.typography.headlineSmall,
    )
    Text(
        text = stringResource(R.string.profile_sign_in_description),
        style = MaterialTheme.typography.bodyMedium,
    )
    EmailField(
        value = fields.email,
        onValueChange = viewModel::onEmailChange,
        label = stringResource(R.string.profile_email),
        errorText = state.emailError?.let { stringResource(it.messageRes()) },
        enabled = !state.isSubmitting,
        imeAction = ImeAction.Next,
        modifier = Modifier.fillMaxWidth(),
    )
    PasswordField(
        value = fields.password,
        onValueChange = viewModel::onPasswordChange,
        label = stringResource(R.string.profile_password),
        errorText = state.passwordError?.let { stringResource(it.messageRes()) },
        enabled = !state.isSubmitting,
        onDone = viewModel::signIn,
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
        text = stringResource(R.string.profile_sign_in),
        isSubmitting = state.isSubmitting,
        enabled = true,
        onClick = viewModel::signIn,
    )
    if (state.emailNotConfirmed) {
        ResendConfirmationButton(
            state = state.resend,
            onClick = viewModel::resendConfirmation,
            outlined = true,
        )
        ResendFeedback(state.resend)
    }
}
