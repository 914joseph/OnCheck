package com.oncheck.app.ui.screens.share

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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
fun SharedNoteScreen(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onImported: (String) -> Unit,
    viewModel: SharedNoteViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    var showPhotoInFullScreen by rememberSaveable { mutableStateOf(false) }
    var openedImported by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(importState) {
        val imported = (importState as? UiState.Success)?.data
        if (imported != null && !openedImported) {
            openedImported = true
            onImported(imported)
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
                title = {
                    Text(
                        (uiState as? UiState.Success)?.data?.snapshot?.merchantName
                            ?: stringResource(R.string.shared_note_title),
                    )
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
                    val content = state.data
                    val snapshot = content.snapshot
                    content.photoPath?.let { photoPath ->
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
                    content.photoError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    Text(
                        stringResource(R.string.expense_detail_amount),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(MoneyFormatter.format(snapshot.amountCents), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(R.string.expense_detail_date, formatDate(snapshot.date)),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        stringResource(R.string.expense_detail_category, snapshot.categoryLabel),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    snapshot.notes?.takeIf(String::isNotBlank)?.let { notes ->
                        Text(
                            stringResource(R.string.expense_detail_notes, notes),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    snapshot.toLocation()?.let { location ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null)
                            Text(
                                stringResource(R.string.expense_detail_location, location.address),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                    val items = snapshot.toExpenseItems()
                    if (items.isNotEmpty()) {
                        ExpenseItemsSection(items)
                    }
                    Text(
                        stringResource(R.string.shared_note_valid_until, formatDate(content.expiresAt)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (signedIn) {
                        Button(
                            onClick = viewModel::importNote,
                            enabled = importState != UiState.Loading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.shared_note_import))
                        }
                    } else {
                        Text(stringResource(R.string.shared_note_import_guest))
                        Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.shared_note_sign_in))
                        }
                    }
                    (importState as? UiState.Error)?.let { error ->
                        Text(error.message, color = MaterialTheme.colorScheme.error)
                    }
                    if ((importState as? UiState.Success) != null) {
                        Text(stringResource(R.string.shared_note_imported))
                    }
                }
            }
        }
    }

    val photoPath = (uiState as? UiState.Success)?.data?.photoPath
    if (showPhotoInFullScreen && photoPath != null) {
        Dialog(
            onDismissRequest = { showPhotoInFullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable { showPhotoInFullScreen = false },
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
}
