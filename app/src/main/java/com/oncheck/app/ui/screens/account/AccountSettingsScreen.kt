package com.oncheck.app.ui.screens.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.Session

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsScreen(
    onBack: () -> Unit,
    onChangeEmail: () -> Unit,
    onChangePassword: () -> Unit,
    onDeleteAccount: () -> Unit,
    onSessionEnded: () -> Unit,
    viewModel: AccountSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = state.session

    LaunchedEffect(session) {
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
                title = { Text(stringResource(R.string.account_settings_title)) },
            )
        },
    ) { padding ->
        when (session) {
            is Session.Authenticated -> {
                val hasEmail = AuthProvider.EMAIL in session.providers
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.profile_signed_in, session.email),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    AccountActionCard(
                        title = stringResource(R.string.account_email_title),
                        description = stringResource(R.string.account_email_description),
                        actionText = stringResource(R.string.account_change_email),
                        enabled = hasEmail,
                        unavailableText = stringResource(R.string.account_google_only_email),
                        onClick = onChangeEmail,
                    )
                    AccountActionCard(
                        title = stringResource(R.string.account_password_title),
                        description = stringResource(R.string.account_password_description),
                        actionText = stringResource(R.string.account_change_password),
                        enabled = hasEmail,
                        unavailableText = stringResource(R.string.account_google_only_password),
                        onClick = onChangePassword,
                    )
                    DeleteAccountCard(onClick = onDeleteAccount)
                }
            }
            else ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    if (session is Session.Loading) CircularProgressIndicator()
                }
        }
    }
}

@Composable
private fun AccountActionCard(
    title: String,
    description: String,
    actionText: String,
    enabled: Boolean,
    unavailableText: String,
    onClick: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = description, style = MaterialTheme.typography.bodyMedium)
            if (enabled) {
                OutlinedButton(
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(actionText)
                }
            } else {
                Text(text = unavailableText, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DeleteAccountCard(onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.account_delete_card_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = stringResource(R.string.account_delete_card_description),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = onClick,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.account_delete_open))
            }
        }
    }
}
