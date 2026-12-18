package com.oncheck.app.ui.screens.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.NotificationNavigation
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDateTime
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onOpenExpense: (String) -> Unit,
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.filter.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val removedNotification by viewModel.removedNotification.collectAsStateWithLifecycle()
    val retryingSync by viewModel.retryingSync.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    val removedMessage = stringResource(R.string.notifications_removed)
    val undoLabel = stringResource(R.string.notifications_undo)
    val canClear = (uiState as? UiState.Success)?.data?.hasAny == true

    LaunchedEffect(removedNotification) {
        val removed = removedNotification ?: return@LaunchedEffect
        val result =
            snackbarHostState.showSnackbar(
                message = removedMessage,
                actionLabel = undoLabel,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
        if (result == SnackbarResult.ActionPerformed) viewModel.restore(removed)
        viewModel.consumeRemovedNotification()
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
                title = { Text(stringResource(R.string.notifications_title)) },
                actions = {
                    TextButton(
                        onClick = { showClearDialog = true },
                        enabled = canClear,
                    ) {
                        Text(stringResource(R.string.notifications_clear_all))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (uiState is UiState.Success) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NotificationFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { viewModel.selectFilter(filter) },
                            label = { Text(stringResource(filter.labelRes())) },
                        )
                    }
                }
            }
            when (val state = uiState) {
                UiState.Loading ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                is UiState.Error ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }
                is UiState.Success ->
                    if (state.data.notifications.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        if (state.data.hasAny) {
                                            R.string.notifications_empty_filter
                                        } else {
                                            R.string.notifications_empty
                                        },
                                    ),
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.data.notifications, key = AppNotification::id) { notification ->
                                SwipeableNotificationRow(
                                    notification = notification,
                                    retryingSync = retryingSync,
                                    onClick = {
                                        viewModel.markAsRead(notification.id)
                                        NotificationNavigation.expenseIdToOpen(notification)?.let(onOpenExpense)
                                    },
                                    onRemove = { viewModel.remove(notification) },
                                    onRetrySync = viewModel::retrySync,
                                )
                            }
                        }
                    }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.notifications_clear_title)) },
            text = { Text(stringResource(R.string.notifications_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearAll()
                    },
                ) {
                    Text(stringResource(R.string.notifications_clear_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    actionError?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::consumeActionError,
            title = { Text(stringResource(R.string.notifications_action_error_title)) },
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
private fun SwipeableNotificationRow(
    notification: AppNotification,
    retryingSync: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onRetrySync: () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        onDismiss = { direction ->
            if (direction == SwipeToDismissBoxValue.EndToStart) {
                onRemove()
                scope.launch { dismissState.reset() }
            }
        },
        backgroundContent = {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(CardDefaults.shape)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.notifications_remove),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) {
        NotificationCard(
            notification = notification,
            retryingSync = retryingSync,
            onClick = onClick,
            onRetrySync = onRetrySync,
        )
    }
}

@Composable
private fun NotificationCard(
    notification: AppNotification,
    retryingSync: Boolean,
    onClick: () -> Unit,
    onRetrySync: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = notification.type.icon(),
                contentDescription = stringResource(notification.type.labelRes()),
                tint =
                    if (notification.isRead) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                modifier = Modifier.padding(top = 2.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = notification.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (notification.isRead) FontWeight.Normal else FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (!notification.isRead) {
                        val unreadDescription = stringResource(R.string.notifications_unread_indicator)
                        Box(
                            modifier =
                                Modifier
                                    .size(10.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                                    .semantics { contentDescription = unreadDescription },
                        )
                    }
                }
                Text(
                    text = notification.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatDateTime(notification.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (notification.type == NotificationType.SYNC_FAILURE) {
                    OutlinedButton(
                        onClick = onRetrySync,
                        enabled = !retryingSync,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text(
                            stringResource(
                                if (retryingSync) R.string.sync_status_syncing else R.string.sync_retry,
                            ),
                        )
                    }
                }
            }
        }
    }
}

private fun NotificationType.icon(): ImageVector =
    when (this) {
        NotificationType.INVITE -> Icons.Outlined.Email
        NotificationType.DEADLINE -> Icons.Outlined.DateRange
        NotificationType.EXPENSE_ACTIVITY -> Icons.AutoMirrored.Outlined.ReceiptLong
        NotificationType.SYNC_FAILURE -> Icons.Outlined.Warning
    }

private fun NotificationType.labelRes(): Int =
    when (this) {
        NotificationType.INVITE -> R.string.notifications_type_invite
        NotificationType.DEADLINE -> R.string.notifications_type_deadline
        NotificationType.EXPENSE_ACTIVITY -> R.string.notifications_type_activity
        NotificationType.SYNC_FAILURE -> R.string.notifications_type_sync
    }

private fun NotificationFilter.labelRes(): Int =
    when (this) {
        NotificationFilter.ALL -> R.string.notifications_filter_all
        NotificationFilter.INVITE -> R.string.notifications_filter_invite
        NotificationFilter.DEADLINE -> R.string.notifications_filter_deadline
        NotificationFilter.EXPENSE_ACTIVITY -> R.string.notifications_filter_activity
        NotificationFilter.SYNC_FAILURE -> R.string.notifications_filter_sync
    }
