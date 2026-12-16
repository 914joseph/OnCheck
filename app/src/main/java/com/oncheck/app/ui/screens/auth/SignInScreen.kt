package com.oncheck.app.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
    onForgotPassword: () -> Unit,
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
            SignInForm(state = state, viewModel = viewModel, onForgotPassword = onForgotPassword)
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
    onForgotPassword: () -> Unit,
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
    TextButton(
        onClick = onForgotPassword,
        enabled = !state.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.auth_forgot_password))
    }
    state.errorRes?.let { error ->
        Text(
            text = stringResource(error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    SubmitButton(
        text = stringResource(R.string.profile_sign_in),
        isSubmitting = state.isSubmitting && !state.submittingWithGoogle,
        enabled = true,
        onClick = viewModel::signIn,
    )
    GoogleSignInButton(state = state, viewModel = viewModel)
    if (state.emailNotConfirmed) {
        ResendConfirmationButton(
            state = state.resend,
            onClick = viewModel::resendConfirmation,
            outlined = true,
        )
        ResendFeedback(state.resend)
    }
}

@Composable
private fun GoogleSignInButton(
    state: SignInUiState,
    viewModel: SignInViewModel,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.auth_or),
            style = MaterialTheme.typography.bodySmall,
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
    }
    OutlinedButton(
        onClick = {
            viewModel.prepareGoogleSignIn(context)
            viewModel.signInWithGoogle()
        },
        enabled = !state.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (state.submittingWithGoogle) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(stringResource(R.string.auth_sign_in_google))
        }
    }
}
