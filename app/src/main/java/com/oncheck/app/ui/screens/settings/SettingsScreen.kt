package com.oncheck.app.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.SyncPhase
import com.oncheck.app.domain.model.ThemeMode
import com.oncheck.app.ui.common.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onManageAccount: () -> Unit,
    onSignIn: () -> Unit,
    onAppearance: () -> Unit,
    onNotifications: () -> Unit,
    onData: () -> Unit,
    onAbout: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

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
                title = { Text(stringResource(R.string.settings_title)) },
            )
        },
    ) { padding ->
        when (val state = uiState) {
            UiState.Loading ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            is UiState.Error ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            is UiState.Success ->
                SettingsContentList(
                    content = state.data,
                    modifier = Modifier.padding(padding),
                    onAccount = {
                        if (state.data.isGuest) onSignIn() else onManageAccount()
                    },
                    onAppearance = onAppearance,
                    onNotifications = onNotifications,
                    onData = onData,
                    onAbout = onAbout,
                )
        }
    }
}

@Composable
private fun SettingsContentList(
    content: SettingsContent,
    onAccount: () -> Unit,
    onAppearance: () -> Unit,
    onNotifications: () -> Unit,
    onData: () -> Unit,
    onAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
    ) {
        SettingsRow(
            title = stringResource(R.string.settings_account),
            subtitle = accountSubtitle(content),
            onClick = onAccount,
        )
        HorizontalDivider()
        SettingsRow(
            title = stringResource(R.string.settings_appearance),
            subtitle = themeSubtitle(content.themeMode),
            onClick = onAppearance,
        )
        HorizontalDivider()
        SettingsRow(
            title = stringResource(R.string.settings_notifications),
            subtitle = remindersSubtitle(content),
            onClick = onNotifications,
        )
        HorizontalDivider()
        SettingsRow(
            title = stringResource(R.string.settings_data),
            subtitle = dataSubtitle(content),
            onClick = onData,
        )
        HorizontalDivider()
        SettingsRow(
            title = stringResource(R.string.settings_about),
            subtitle = stringResource(R.string.settings_about_version, content.versionName),
            onClick = onAbout,
        )
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = {
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
            )
        },
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
    )
}

@Composable
private fun accountSubtitle(content: SettingsContent): String {
    val email = content.accountEmail
    return if (content.isGuest || email.isNullOrBlank()) {
        stringResource(R.string.settings_account_guest)
    } else {
        email
    }
}

@Composable
private fun themeSubtitle(mode: ThemeMode): String =
    stringResource(
        when (mode) {
            ThemeMode.SYSTEM -> R.string.appearance_theme_system
            ThemeMode.LIGHT -> R.string.appearance_theme_light
            ThemeMode.DARK -> R.string.appearance_theme_dark
        },
    )

@Composable
private fun remindersSubtitle(content: SettingsContent): String {
    val days = content.reminderSettings.leadDays
    return if (content.remindersEnabled) {
        stringResource(R.string.settings_notifications_on, days)
    } else {
        stringResource(R.string.settings_notifications_off, days)
    }
}

@Composable
internal fun dataSubtitle(content: SettingsContent): String {
    if (content.isGuest || !content.syncSnapshot.signedIn) {
        return stringResource(R.string.settings_data_local_only)
    }
    return when (content.syncSnapshot.phase) {
        SyncPhase.HIDDEN, SyncPhase.NEVER -> stringResource(R.string.profile_sync_never)
        SyncPhase.SYNCING -> stringResource(R.string.sync_status_syncing)
        SyncPhase.SYNCED -> stringResource(R.string.sync_status_synced)
        SyncPhase.PENDING -> stringResource(R.string.sync_status_pending)
        SyncPhase.ERROR -> stringResource(R.string.sync_status_failed)
    }
}
