package com.oncheck.app.ui.screens.family

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.oncheck.app.ui.common.TopBarActions
import com.oncheck.app.ui.common.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyScreen(
    onCreateFamily: () -> Unit,
    onOpenFamily: (String) -> Unit,
    onRedeemInvite: (String) -> Unit,
    onHistory: () -> Unit,
    onTrash: () -> Unit,
    unreadNotifications: Int,
    onNotifications: () -> Unit,
    onSignIn: () -> Unit,
    viewModel: FamilyListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
    val batchDeleteState by viewModel.batchDeleteState.collectAsStateWithLifecycle()
    val selectionMode = selectedIds.isNotEmpty()
    val families = (uiState as? UiState.Success)?.data?.families.orEmpty()
    val selectedFamilies = families.filter { it.id in selectedIds }
    val deletableCount = selectedFamilies.count { it.canDelete }
    val hasBlocked = selectedFamilies.any { !it.canDelete }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showCodeDialog by rememberSaveable { mutableStateOf(false) }
    var inviteCode by rememberSaveable { mutableStateOf("") }
    val activity = LocalActivity.current

    DisposableEffect(Unit) {
        onDispose {
            if (activity?.isChangingConfigurations != true) {
                viewModel.clearSelection()
                viewModel.consumeBatchDeleteState()
            }
        }
    }

    BackHandler(enabled = selectionMode) {
        viewModel.clearSelection()
    }

    LaunchedEffect(selectionMode) {
        if (!selectionMode) showDeleteDialog = false
    }

    LaunchedEffect(batchDeleteState) {
        when (batchDeleteState) {
            is UiState.Success -> {
                showDeleteDialog = false
                viewModel.consumeBatchDeleteState()
            }
            is UiState.Error -> showDeleteDialog = false
            else -> Unit
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_family)) },
                actions = {
                    TopBarActions(
                        unreadNotifications = unreadNotifications,
                        onTrash = onTrash,
                        onHistory = onHistory,
                        onNotifications = onNotifications,
                    )
                },
            )
        },
        bottomBar = {
            if (selectionMode) {
                Button(
                    onClick = {
                        if (deletableCount == 0) {
                            viewModel.deleteSelected()
                        } else {
                            showDeleteDialog = true
                        }
                    },
                    enabled = batchDeleteState != UiState.Loading,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) {
                    Text(stringResource(R.string.family_delete_selected))
                }
            }
        },
    ) { padding ->
        when (val state = uiState) {
            UiState.Loading -> Centered(padding) { CircularProgressIndicator() }
            is UiState.Error ->
                Centered(padding) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            is UiState.Success ->
                if (!state.data.signedIn) {
                    GuestFamily(padding = padding, onSignIn = onSignIn)
                } else {
                    FamilyList(
                        home = state.data,
                        selectedIds = selectedIds,
                        selectionMode = selectionMode,
                        padding = padding,
                        onCreateFamily = onCreateFamily,
                        onOpenFamily = onOpenFamily,
                        onEnterCode = { showCodeDialog = true },
                        onFilter = viewModel::filterBy,
                        onSelectAll = viewModel::selectAll,
                        onToggleSelection = viewModel::toggleSelection,
                    )
                }
        }
    }

    if (showCodeDialog) {
        AlertDialog(
            onDismissRequest = { showCodeDialog = false },
            title = { Text(stringResource(R.string.family_invite_enter)) },
            text = {
                OutlinedTextField(
                    value = inviteCode,
                    onValueChange = { inviteCode = it },
                    label = { Text(stringResource(R.string.family_invite_code_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCodeDialog = false
                        onRedeemInvite(inviteCode)
                        inviteCode = ""
                    },
                    enabled = inviteCode.isNotBlank(),
                ) {
                    Text(stringResource(R.string.family_invite_open))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCodeDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showDeleteDialog && selectionMode && deletableCount > 0) {
        AlertDialog(
            onDismissRequest = {
                if (batchDeleteState != UiState.Loading) showDeleteDialog = false
            },
            title = { Text(stringResource(R.string.family_delete_selected_title)) },
            text = {
                val message =
                    pluralStringResource(
                        R.plurals.family_delete_selected_message,
                        deletableCount,
                        deletableCount,
                    )
                val partial =
                    if (hasBlocked) {
                        " ${stringResource(R.string.family_delete_selected_partial)}"
                    } else {
                        ""
                    }
                Text(message + partial)
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::deleteSelected,
                    enabled = batchDeleteState != UiState.Loading,
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    enabled = batchDeleteState != UiState.Loading,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    (batchDeleteState as? UiState.Error)?.let { state ->
        AlertDialog(
            onDismissRequest = viewModel::consumeBatchDeleteState,
            title = { Text(stringResource(R.string.family_delete_selected_error_title)) },
            text = { Text(state.message) },
            confirmButton = {
                TextButton(onClick = viewModel::consumeBatchDeleteState) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

@Composable
private fun FamilyList(
    home: FamilyHome,
    selectedIds: Set<String>,
    selectionMode: Boolean,
    padding: PaddingValues,
    onCreateFamily: () -> Unit,
    onOpenFamily: (String) -> Unit,
    onEnterCode: () -> Unit,
    onFilter: (FamilyAuthorshipFilter) -> Unit,
    onSelectAll: () -> Unit,
    onToggleSelection: (String) -> Unit,
) {
    val families = home.families
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Button(onClick = onCreateFamily, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.family_create))
            }
        }
        if (!selectionMode) {
            item {
                OutlinedButton(onClick = onEnterCode, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.family_invite_enter))
                }
            }
            item {
                AuthorshipFilters(selected = home.authorshipFilter, onFilter = onFilter)
            }
        }
        if (selectionMode) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onSelectAll) {
                        Text(stringResource(R.string.action_select_all))
                    }
                }
            }
        }
        if (families.isEmpty()) {
            item {
                Text(
                    stringResource(
                        if (home.hasAnyFamily) R.string.family_filter_empty else R.string.family_empty,
                    ),
                )
            }
        }
        items(families, key = { it.id }) { family ->
            FamilyRow(
                family = family,
                selectionMode = selectionMode,
                selected = family.id in selectedIds,
                onClick = {
                    if (selectionMode) onToggleSelection(family.id) else onOpenFamily(family.id)
                },
                onLongClick = { onToggleSelection(family.id) },
                onToggleSelection = { onToggleSelection(family.id) },
            )
        }
    }
}

@Composable
private fun FamilyRow(
    family: FamilySummary,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelection: () -> Unit,
) {
    val selectionDescription = stringResource(R.string.family_select, family.name)
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelection() },
                    modifier = Modifier.semantics { contentDescription = selectionDescription },
                )
            }
            FamilyPhoto(model = familyPhotoFile(family.photoPath), size = 48.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(family.name, style = MaterialTheme.typography.titleMedium)
                if (family.hasOverdue) {
                    Badge {
                        Text(stringResource(R.string.family_cycle_overdue))
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthorshipFilters(
    selected: FamilyAuthorshipFilter,
    onFilter: (FamilyAuthorshipFilter) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == FamilyAuthorshipFilter.ALL,
            onClick = { onFilter(FamilyAuthorshipFilter.ALL) },
            label = { Text(stringResource(R.string.family_filter_all)) },
        )
        FilterChip(
            selected = selected == FamilyAuthorshipFilter.CREATED_BY_ME,
            onClick = { onFilter(FamilyAuthorshipFilter.CREATED_BY_ME) },
            label = { Text(stringResource(R.string.family_filter_created_by_me)) },
        )
        FilterChip(
            selected = selected == FamilyAuthorshipFilter.CREATED_BY_OTHERS,
            onClick = { onFilter(FamilyAuthorshipFilter.CREATED_BY_OTHERS) },
            label = { Text(stringResource(R.string.family_filter_created_by_others)) },
        )
    }
}

@Composable
private fun GuestFamily(
    padding: PaddingValues,
    onSignIn: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.family_guest_description),
            style = MaterialTheme.typography.bodyLarge,
        )
        Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.family_guest_sign_in))
        }
    }
}

@Composable
private fun Centered(
    padding: PaddingValues,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
