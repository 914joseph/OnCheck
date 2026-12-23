package com.oncheck.app.ui.screens.detail

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.oncheck.app.R
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.common.ExpenseItemsSection
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate
import com.oncheck.app.ui.screens.review.ReviewEventLinkSection
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onDeleted: (String) -> Unit,
    viewModel: ExpenseDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val deleteState by viewModel.deleteState.collectAsStateWithLifecycle()
    val mapError by viewModel.mapError.collectAsStateWithLifecycle()
    val shareDialog by viewModel.shareDialog.collectAsStateWithLifecycle()
    val shareMenu by viewModel.shareMenu.collectAsStateWithLifecycle()
    val eventLink by viewModel.eventLink.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showRevokeConfirmation by remember { mutableStateOf(false) }
    var showUnlinkConfirmation by remember { mutableStateOf(false) }
    var showPhotoInFullScreen by rememberSaveable { mutableStateOf(false) }
    var shareActionError by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(deleteState) {
        if ((deleteState as? UiState.Success)?.data == true) onDeleted(viewModel.expenseId)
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
                title = {
                    Text(
                        (uiState as? UiState.Success)?.data?.merchantName
                            ?: stringResource(R.string.expense_detail_title),
                    )
                },
                actions = {
                    if (uiState is UiState.Success) {
                        IconButton(onClick = viewModel::openShare) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = stringResource(R.string.expense_share),
                            )
                        }
                        IconButton(onClick = { onEdit(viewModel.expenseId) }) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = stringResource(R.string.action_edit),
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirmation = true },
                            enabled = deleteState != UiState.Loading,
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val state = uiState) {
                UiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    state.data.receiptPhotoPath?.let { photoPath ->
                        AsyncImage(
                            model = File(photoPath),
                            contentDescription = stringResource(R.string.expense_detail_photo_description),
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showPhotoInFullScreen = true },
                        )
                    }
                    Text(
                        stringResource(R.string.expense_detail_amount),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(MoneyFormatter.format(state.data.amountCents), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(R.string.expense_detail_date, formatDate(state.data.date)),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        stringResource(R.string.expense_detail_category, state.data.category.label),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    state.data.notes?.takeIf(String::isNotBlank)?.let { notes ->
                        Text(
                            stringResource(R.string.expense_detail_notes, notes),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    state.data.location?.let { location ->
                        val hasCoordinates = location.point != null
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (hasCoordinates) {
                                            Modifier.clickable(
                                                onClickLabel = stringResource(R.string.expense_detail_open_map),
                                                onClick = viewModel::openMap,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null)
                            Text(
                                stringResource(R.string.expense_detail_location, location.address),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            if (hasCoordinates) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null)
                            }
                        }
                        if (mapError) {
                            Text(
                                stringResource(R.string.expense_detail_map_missing),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (state.data.items.isNotEmpty()) {
                        ExpenseItemsSection(state.data.items)
                    }
                    ExpenseEventLinkSection(
                        state = eventLink,
                        onLink = viewModel::openEventPicker,
                        onUnlink = { showUnlinkConfirmation = true },
                    )
                }
            }
            (deleteState as? UiState.Error)?.let { state ->
                Text(state.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    val receiptPhotoPath = (uiState as? UiState.Success)?.data?.receiptPhotoPath
    if (showPhotoInFullScreen && receiptPhotoPath != null) {
        ReceiptPhotoDialog(photoPath = receiptPhotoPath, onDismiss = { showPhotoInFullScreen = false })
    }

    val pendingImagePath = shareMenu.pendingImagePath
    val imageShareError = stringResource(R.string.expense_share_image_error)
    LaunchedEffect(pendingImagePath) {
        val path = pendingImagePath ?: return@LaunchedEffect
        val error = sendShareImage(context, path, imageShareError)
        if (error == null) {
            viewModel.consumeImageShare()
        } else {
            viewModel.reportImageShareError(error)
        }
    }

    if (shareMenu.visible) {
        ExpenseShareMenuDialog(
            state = shareMenu,
            onShareCard = viewModel::shareCard,
            onSharePhoto = viewModel::sharePhoto,
            onShareLink = viewModel::openLinkShare,
            onDismiss = viewModel::dismissShareMenu,
        )
    }

    if (shareDialog.visible) {
        ExpenseShareDialog(
            state = shareDialog,
            actionError = shareActionError,
            onCreate = viewModel::createShare,
            onCopy = { url ->
                shareActionError = copyShareLink(context, url)
            },
            onShare = { url ->
                shareActionError = sendShareLink(context, url)
            },
            onRevoke = { showRevokeConfirmation = true },
            onDismiss = {
                shareActionError = null
                viewModel.dismissShare()
            },
        )
    }

    if (showRevokeConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!shareDialog.loading) showRevokeConfirmation = false },
            title = { Text(stringResource(R.string.expense_share_revoke_title)) },
            text = { Text(stringResource(R.string.expense_share_revoke_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRevokeConfirmation = false
                        viewModel.revokeShare()
                    },
                    enabled = !shareDialog.loading,
                ) {
                    Text(stringResource(R.string.expense_share_revoke))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRevokeConfirmation = false },
                    enabled = !shareDialog.loading,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (eventLink.pickerVisible) {
        AlertDialog(
            onDismissRequest = { if (!eventLink.isSubmitting) viewModel.dismissEventPicker() },
            title = { Text(stringResource(R.string.expense_detail_link_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReviewEventLinkSection(
                        state = eventLink.picker,
                        enabled = !eventLink.isSubmitting,
                        onSelectEvent = viewModel::selectEvent,
                        onSelectStage = viewModel::selectStage,
                    )
                    eventLink.error?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::linkToSelectedEvent,
                    enabled = !eventLink.isSubmitting && eventLink.picker.selectedEditionId != null,
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissEventPicker,
                    enabled = !eventLink.isSubmitting,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showUnlinkConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!eventLink.isSubmitting) showUnlinkConfirmation = false },
            title = { Text(stringResource(R.string.expense_detail_unlink_title)) },
            text = { Text(stringResource(R.string.expense_detail_unlink_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnlinkConfirmation = false
                        viewModel.unlinkFromEvent()
                    },
                    enabled = !eventLink.isSubmitting,
                ) {
                    Text(stringResource(R.string.expense_detail_unlink_event))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showUnlinkConfirmation = false },
                    enabled = !eventLink.isSubmitting,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = {
                if (deleteState != UiState.Loading) showDeleteConfirmation = false
            },
            title = { Text(stringResource(R.string.expense_delete_title)) },
            text = { Text(stringResource(R.string.expense_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = viewModel::deleteExpense,
                    enabled = deleteState != UiState.Loading,
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmation = false },
                    enabled = deleteState != UiState.Loading,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ExpenseEventLinkSection(
    state: ExpenseEventLinkState,
    onLink: () -> Unit,
    onUnlink: () -> Unit,
) {
    if (state.linked) {
        state.seriesName?.let { name ->
            Text(
                stringResource(R.string.expense_detail_event, name),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        state.stageName?.let { name ->
            Text(
                stringResource(R.string.expense_detail_stage, name),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        OutlinedButton(
            onClick = onUnlink,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.expense_detail_unlink_event))
        }
    } else {
        Text(
            stringResource(R.string.expense_detail_no_event),
            style = MaterialTheme.typography.bodyLarge,
        )
        OutlinedButton(
            onClick = onLink,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.expense_detail_link_event))
        }
    }
    if (!state.pickerVisible) {
        state.error?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ExpenseShareMenuDialog(
    state: ExpenseShareMenuState,
    onShareCard: () -> Unit,
    onSharePhoto: () -> Unit,
    onShareLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!state.loading) onDismiss() },
        title = { Text(stringResource(R.string.expense_share_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.loading) {
                    CircularProgressIndicator()
                }
                TextButton(onClick = onShareCard, enabled = !state.loading) {
                    Text(stringResource(R.string.expense_share_card))
                }
                if (state.hasPhoto) {
                    TextButton(onClick = onSharePhoto, enabled = !state.loading) {
                        Text(stringResource(R.string.expense_share_photo))
                    }
                }
                TextButton(onClick = onShareLink, enabled = !state.loading) {
                    Text(stringResource(R.string.expense_share_link))
                }
                state.error?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.loading) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun ExpenseShareDialog(
    state: ExpenseShareDialogState,
    actionError: String?,
    onCreate: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onRevoke: () -> Unit,
    onDismiss: () -> Unit,
) {
    val share = state.share
    AlertDialog(
        onDismissRequest = { if (!state.loading) onDismiss() },
        title = { Text(stringResource(R.string.expense_share_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.loading) {
                    CircularProgressIndicator()
                }
                state.message?.let { Text(it) }
                if (share != null) {
                    Text(stringResource(R.string.expense_share_valid_until, formatDate(share.expiresAt)))
                    SelectionContainer {
                        Text(share.httpsUrl)
                    }
                    TextButton(onClick = { onCopy(share.httpsUrl) }, enabled = !state.loading) {
                        Text(stringResource(R.string.expense_share_copy))
                    }
                    TextButton(onClick = onRevoke, enabled = !state.loading) {
                        Text(stringResource(R.string.expense_share_revoke))
                    }
                } else if (state.message == null && !state.loading) {
                    TextButton(onClick = onCreate, enabled = !state.loading) {
                        Text(stringResource(R.string.expense_share_create))
                    }
                }
                (actionError ?: state.error)?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (share != null) {
                TextButton(
                    onClick = { onShare(share.httpsUrl) },
                    enabled = !state.loading,
                ) {
                    Text(stringResource(R.string.expense_share))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.loading) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

private fun copyShareLink(
    context: Context,
    url: String,
): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.expense_share_title), url))
    return null
}

private fun sendShareLink(
    context: Context,
    url: String,
): String? {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
    return try {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.expense_share)))
        null
    } catch (ignored: ActivityNotFoundException) {
        context.getString(R.string.expense_share_error)
    }
}

private fun sendShareImage(
    context: Context,
    path: String,
    errorMessage: String,
): String? {
    val file = File(path)
    return try {
        val uri: Uri =
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        val chooser =
            Intent.createChooser(send, context.getString(R.string.expense_share)).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        context.startActivity(chooser)
        null
    } catch (ignored: ActivityNotFoundException) {
        errorMessage
    } catch (ignored: IllegalArgumentException) {
        errorMessage
    }
}

@Composable
private fun ReceiptPhotoDialog(
    photoPath: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = File(photoPath),
                contentDescription = stringResource(R.string.expense_detail_photo_fullscreen_description),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(16.dp),
            )
        }
    }
}
