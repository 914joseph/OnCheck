package com.oncheck.app.ui.screens.detail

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.oncheck.app.R
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.common.ExpenseItemsSection
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate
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
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showPhotoInFullScreen by rememberSaveable { mutableStateOf(false) }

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
