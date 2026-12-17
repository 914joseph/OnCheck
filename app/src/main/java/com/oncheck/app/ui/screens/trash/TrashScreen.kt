package com.oncheck.app.ui.screens.trash

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.TrashRetention
import com.oncheck.app.domain.model.TrashedExpense
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    onBack: () -> Unit,
    viewModel: TrashViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val purgeState by viewModel.purgeState.collectAsStateWithLifecycle()
    val selectionMode = selectedIds.isNotEmpty()
    var showConfirm by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = selectionMode) {
        viewModel.clearSelection()
    }

    LaunchedEffect(selectionMode) {
        if (!selectionMode) showConfirm = false
    }

    LaunchedEffect(purgeState) {
        when (purgeState) {
            is UiState.Success -> {
                showConfirm = false
                viewModel.consumePurgeState()
            }
            is UiState.Error -> showConfirm = false
            else -> Unit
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
                title = { Text(stringResource(R.string.trash_title)) },
            )
        },
        bottomBar = {
            if (selectionMode) {
                Button(
                    onClick = { showConfirm = true },
                    enabled = purgeState != UiState.Loading,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Text(stringResource(R.string.trash_delete_permanent))
                }
            }
        },
    ) { padding ->
        when (val state = uiState) {
            UiState.Loading ->
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            is UiState.Error ->
                Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            is UiState.Success ->
                if (state.data.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.trash_empty))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.data, key = { it.expense.id }) { trashed ->
                            TrashedExpenseRow(
                                trashed = trashed,
                                selectionMode = selectionMode,
                                selected = trashed.expense.id in selectedIds,
                                onClick = {
                                    if (selectionMode) viewModel.toggleSelection(trashed.expense.id)
                                },
                                onLongClick = { viewModel.toggleSelection(trashed.expense.id) },
                                onToggleSelection = { viewModel.toggleSelection(trashed.expense.id) },
                            )
                        }
                    }
                }
        }
    }

    if (showConfirm && selectionMode) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = {
                if (purgeState != UiState.Loading) showConfirm = false
            },
            title = { Text(stringResource(R.string.trash_delete_permanent_title)) },
            text = {
                Text(pluralStringResource(R.plurals.trash_delete_permanent_message, count, count))
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::purgeSelected,
                    enabled = purgeState != UiState.Loading,
                ) {
                    Text(stringResource(R.string.trash_delete_permanent))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirm = false },
                    enabled = purgeState != UiState.Loading,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val purgeError = purgeState as? UiState.Error
    if (purgeError != null) {
        AlertDialog(
            onDismissRequest = viewModel::consumePurgeState,
            title = { Text(stringResource(R.string.trash_delete_error_title)) },
            text = { Text(purgeError.message) },
            confirmButton = {
                TextButton(onClick = viewModel::consumePurgeState) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

@Composable
private fun TrashedExpenseRow(
    trashed: TrashedExpense,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelection: () -> Unit,
) {
    val remaining =
        TrashRetention.remainingWholeDays(trashed.deletedAt, System.currentTimeMillis()).let { days ->
            if (days == 0L) {
                stringResource(R.string.trash_remaining_last_day)
            } else {
                pluralStringResource(R.plurals.trash_remaining_days, days.toInt(), days.toInt())
            }
        }
    val deletedOn =
        stringResource(
            R.string.trash_deleted_on,
            formatDate(trashed.deletedAt),
            remaining,
        )
    val selectionDescription = stringResource(R.string.trash_select, trashed.expense.merchantName)
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelection() },
                    modifier = Modifier.padding(end = 4.dp).semantics { contentDescription = selectionDescription },
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(trashed.expense.merchantName, style = MaterialTheme.typography.titleMedium)
                Text(deletedOn, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                MoneyFormatter.format(trashed.expense.amountCents),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
