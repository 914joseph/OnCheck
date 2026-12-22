package com.oncheck.app.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.ExpenseCsvExporter
import com.oncheck.app.domain.model.SyncPhase
import com.oncheck.app.domain.model.SyncSnapshot
import com.oncheck.app.ui.common.UiState
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDataScreen(
    onBack: () -> Unit,
    viewModel: SettingsDataViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val clearState by viewModel.clearState.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val exportSuccess = stringResource(R.string.settings_data_export_success)
    val clearSuccess = stringResource(R.string.settings_data_clear_success)
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) viewModel.exportCsv(uri.toString())
        }

    LaunchedEffect(exportState) {
        when (val state = exportState) {
            is UiState.Success -> {
                snackbarHostState.showSnackbar(exportSuccess)
                viewModel.consumeExportState()
            }
            is UiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.consumeExportState()
            }
            else -> Unit
        }
    }
    LaunchedEffect(clearState) {
        when (val state = clearState) {
            is UiState.Success -> {
                snackbarHostState.showSnackbar(clearSuccess)
                viewModel.consumeClearState()
            }
            is UiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.consumeClearState()
            }
            else -> Unit
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                title = { Text(stringResource(R.string.settings_data)) },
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
                SettingsDataContent(
                    content = state.data,
                    exporting = exportState == UiState.Loading,
                    syncError = syncError,
                    modifier = Modifier.padding(padding),
                    onExport = { exportLauncher.launch(ExpenseCsvExporter.defaultFileName()) },
                    onClear = { confirmClear = true },
                    onSync = viewModel::syncNow,
                )
        }
    }

    if (confirmClear) {
        val clearing = (uiState as? UiState.Success)?.data?.clearing == true
        AlertDialog(
            onDismissRequest = { if (!clearing) confirmClear = false },
            title = { Text(stringResource(R.string.settings_data_clear_title)) },
            text = { Text(stringResource(R.string.settings_data_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        viewModel.clearLocalData()
                    },
                    enabled = !clearing,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.settings_data_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }, enabled = !clearing) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsDataContent(
    content: SettingsDataContent,
    exporting: Boolean,
    syncError: String?,
    onExport: () -> Unit,
    onClear: () -> Unit,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snapshot = content.syncSnapshot
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_sync_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = syncStatusText(snapshot),
            style = MaterialTheme.typography.bodyMedium,
            color =
                if (snapshot.phase == SyncPhase.ERROR || syncError != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
        )
        if (snapshot.signedIn && snapshot.lastSyncAt != null) {
            Text(
                text = lastSyncText(snapshot.lastSyncAt),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (snapshot.signedIn && snapshot.pendingCount > 0) {
            Text(
                text =
                    pluralStringResource(
                        R.plurals.settings_data_pending,
                        snapshot.pendingCount,
                        snapshot.pendingCount,
                    ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        syncError?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (snapshot.signedIn) {
            Button(
                onClick = onSync,
                enabled = !snapshot.running,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (snapshot.running) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        stringResource(
                            if (snapshot.phase == SyncPhase.ERROR || syncError != null) {
                                R.string.sync_retry
                            } else {
                                R.string.profile_sync_now
                            },
                        ),
                    )
                }
            }
        }
        OutlinedButton(
            onClick = onExport,
            enabled = content.canExport && !exporting && !content.clearing,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.settings_data_export))
        }
        OutlinedButton(
            onClick = onClear,
            enabled = !content.clearing && !exporting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.settings_data_clear))
        }
    }
}

@Composable
private fun syncStatusText(snapshot: SyncSnapshot): String {
    if (!snapshot.signedIn) return stringResource(R.string.settings_data_local_only)
    return when (snapshot.phase) {
        SyncPhase.HIDDEN, SyncPhase.NEVER -> stringResource(R.string.profile_sync_never)
        SyncPhase.SYNCING -> stringResource(R.string.sync_status_syncing)
        SyncPhase.SYNCED -> stringResource(R.string.sync_status_synced)
        SyncPhase.PENDING -> stringResource(R.string.sync_status_pending)
        SyncPhase.ERROR -> stringResource(R.string.sync_status_failed)
    }
}

@Composable
private fun lastSyncText(lastSyncAt: Long): String {
    val formatted =
        remember(lastSyncAt) {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(lastSyncAt))
        }
    return stringResource(R.string.profile_sync_last, formatted)
}
