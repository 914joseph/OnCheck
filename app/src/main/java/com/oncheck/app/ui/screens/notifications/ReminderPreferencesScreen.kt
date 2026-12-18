package com.oncheck.app.ui.screens.notifications

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.SystemNotificationChannel
import com.oncheck.app.ui.common.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderPreferencesScreen(
    onBack: () -> Unit,
    viewModel: ReminderPreferencesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissionRequest =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onPermissionResult(
                granted = granted,
                canAskAgain = shouldShowNotificationRationale(context),
            )
        }

    LaunchedEffect(Unit) { viewModel.refreshPermission() }
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermission()
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                title = { Text(stringResource(R.string.reminders_title)) },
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
                ReminderPreferencesContent(
                    content = state.data,
                    modifier = Modifier.padding(padding),
                    onLeadDays = viewModel::setLeadDays,
                    onChannelChecked = { channel, enabled ->
                        viewModel.onChannelChecked(
                            channel = channel,
                            enabled = enabled,
                            runtimeRequestAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                            shouldShowRationale = shouldShowNotificationRationale(context),
                        )
                    },
                    onOpenSettings = { context.openAppNotificationSettings() },
                )
        }
    }

    val prompt = (uiState as? UiState.Success)?.data?.prompt
    if (prompt != null) {
        val settingsOnly = prompt == ReminderPrompt.SETTINGS
        AlertDialog(
            onDismissRequest = viewModel::dismissPrompt,
            title = {
                Text(
                    stringResource(
                        if (settingsOnly) {
                            R.string.reminders_permission_denied_title
                        } else {
                            R.string.reminders_permission_title
                        },
                    ),
                )
            },
            text = {
                Text(
                    stringResource(
                        if (settingsOnly) {
                            R.string.reminders_permission_denied_message
                        } else {
                            R.string.reminders_permission_message
                        },
                    ),
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (!settingsOnly) {
                        TextButton(
                            onClick = {
                                viewModel.onRuntimeRequestLaunched()
                                permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                        ) {
                            Text(stringResource(R.string.reminders_permission_allow))
                        }
                    }
                    TextButton(
                        onClick = {
                            viewModel.dismissPrompt()
                            context.openAppNotificationSettings()
                        },
                    ) {
                        Text(stringResource(R.string.reminders_system_settings))
                    }
                    TextButton(onClick = viewModel::dismissPrompt) {
                        Text(stringResource(R.string.reminders_permission_not_now))
                    }
                }
            },
        )
    }

    actionError?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::consumeActionError,
            title = { Text(stringResource(R.string.reminders_error_title)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::consumeActionError) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderPreferencesContent(
    content: ReminderPreferencesContent,
    onLeadDays: (Int) -> Unit,
    onChannelChecked: (SystemNotificationChannel, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.reminders_lead_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.reminders_lead_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LeadOption.entries.forEach { option ->
                FilterChip(
                    selected = content.leadDays == option.days,
                    onClick = { onLeadDays(option.days) },
                    label = { Text(stringResource(option.labelRes)) },
                )
            }
        }
        Text(
            text = stringResource(R.string.reminders_channels_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.reminders_channels_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SystemNotificationChannel.entries.forEach { channel ->
            ChannelRow(
                channel = channel,
                enabled = content.channels[channel] == true,
                onCheckedChange = { checked -> onChannelChecked(channel, checked) },
            )
        }
        if (!content.permissionGranted) {
            Text(
                text = stringResource(R.string.reminders_permission_status),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.reminders_system_settings))
        }
    }
}

@Composable
private fun ChannelRow(
    channel: SystemNotificationChannel,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = stringResource(channel.titleRes()), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(channel.descriptionRes()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = enabled, onCheckedChange = onCheckedChange)
    }
}

private enum class LeadOption(
    val days: Int,
    val labelRes: Int,
) {
    ONE(1, R.string.reminders_lead_one),
    THREE(3, R.string.reminders_lead_three),
    SEVEN(7, R.string.reminders_lead_seven),
}

private fun SystemNotificationChannel.titleRes(): Int =
    when (this) {
        SystemNotificationChannel.DEADLINES -> R.string.notification_channel_deadlines_name
        SystemNotificationChannel.FAMILY -> R.string.notification_channel_family_name
        SystemNotificationChannel.ACTIVITY -> R.string.notification_channel_activity_name
    }

private fun SystemNotificationChannel.descriptionRes(): Int =
    when (this) {
        SystemNotificationChannel.DEADLINES -> R.string.notification_channel_deadlines_description
        SystemNotificationChannel.FAMILY -> R.string.notification_channel_family_description
        SystemNotificationChannel.ACTIVITY -> R.string.notification_channel_activity_description
    }

private fun shouldShowNotificationRationale(context: Context): Boolean {
    val activity = context.findActivity() ?: return false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    return ActivityCompat.shouldShowRequestPermissionRationale(
        activity,
        Manifest.permission.POST_NOTIFICATIONS,
    )
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private fun Context.openAppNotificationSettings() {
    startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        },
    )
}
