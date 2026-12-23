package com.oncheck.app.ui.screens.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.ExtractionWarning
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.common.UiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewExpenseScreen(
    initialReceipt: ExtractedReceiptData?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    onSplitWithFamily: (title: String, amountCents: Long, date: String) -> Unit,
    viewModel: ReviewExpenseViewModel = hiltViewModel(),
) {
    val form by viewModel.formState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val locationState by viewModel.locationState.collectAsStateWithLifecycle()
    val eventLink by viewModel.eventLink.collectAsStateWithLifecycle()
    val ceilingWarnings by viewModel.ceilingWarnings.collectAsStateWithLifecycle()
    val monthlyLimitWarnings by viewModel.monthlyLimitWarnings.collectAsStateWithLifecycle()
    var imageExpanded by rememberSaveable { mutableStateOf(false) }
    var textExpanded by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(initialReceipt) {
        viewModel.initialize(initialReceipt)
    }
    LaunchedEffect(uiState) {
        if ((uiState as? UiState.Success)?.data == true) onSaved()
    }

    val imagePath = initialReceipt?.imagePath
    val recognizedText = initialReceipt?.rawText
    val localFallback = initialReceipt?.warnings?.contains(ExtractionWarning.LOCAL_FALLBACK) == true

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (initialReceipt == null) R.string.review_new_title else R.string.review_title,
                        ),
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (imagePath != null) {
                AsyncImage(
                    model = File(imagePath),
                    contentDescription = stringResource(R.string.review_receipt_image_description),
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { imageExpanded = true },
                )
            }
            if (localFallback) {
                Card(
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(R.string.review_local_fallback_banner),
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (!recognizedText.isNullOrBlank()) {
                TextButton(onClick = { textExpanded = !textExpanded }) {
                    Text(
                        stringResource(
                            if (textExpanded) {
                                R.string.review_hide_recognized_text
                            } else {
                                R.string.review_show_recognized_text
                            },
                        ),
                    )
                }
                if (textExpanded) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        SelectionContainer {
                            Text(
                                recognizedText,
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            ExpenseForm(
                form = form,
                categories = categories,
                confidence = initialReceipt?.confidence,
                onChange = viewModel::updateForm,
                modifier = Modifier.fillMaxWidth(),
                location = locationState,
                onLocationEvent = viewModel::onLocationEvent,
            )
            ReviewEventLinkSection(
                state = eventLink,
                enabled = uiState != UiState.Loading,
                onSelectEvent = viewModel::selectEvent,
                onSelectStage = viewModel::selectStage,
            )
            ceilingWarnings.forEach { warning ->
                val amount = MoneyFormatter.format(warning.overageCents)
                val message =
                    if (warning.categoryId == null) {
                        stringResource(R.string.event_ceiling_exceeded, amount)
                    } else {
                        val label =
                            categories.firstOrNull { it.id == warning.categoryId }?.label
                                ?: warning.categoryId
                        stringResource(R.string.event_category_ceiling_exceeded, label, amount)
                    }
                Text(message, color = MaterialTheme.colorScheme.error)
            }
            monthlyLimitWarnings.forEach { warning ->
                val label =
                    categories.firstOrNull { it.id == warning.categoryId }?.label
                        ?: warning.categoryId
                Text(
                    stringResource(
                        R.string.home_monthly_limit_exceeded,
                        label,
                        MoneyFormatter.format(warning.overageCents),
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            when (val state = uiState) {
                is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                UiState.Loading -> CircularProgressIndicator()
                is UiState.Success -> Unit
            }
            Button(
                onClick = viewModel::saveExpense,
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState != UiState.Loading,
            ) {
                Text(stringResource(R.string.review_confirm))
            }
            TextButton(
                onClick = {
                    val amount = MoneyFormatter.parseToCents(form.amount)
                    if (amount != null) {
                        onSplitWithFamily(form.merchantName, amount, form.date)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState != UiState.Loading,
            ) {
                Text(stringResource(R.string.review_split_family))
            }
            TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_cancel))
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    if (imageExpanded && imagePath != null) {
        ReceiptImageDialog(imagePath = imagePath, onDismiss = { imageExpanded = false })
    }
}

@Composable
internal fun ReviewEventLinkSection(
    state: ReviewEventLinkState,
    enabled: Boolean,
    onSelectEvent: (String?) -> Unit,
    onSelectStage: (String?) -> Unit,
) {
    if (state.events.isEmpty()) {
        Text(stringResource(R.string.review_no_open_event))
        return
    }
    val selectedEvent = state.events.firstOrNull { it.editionId == state.selectedEditionId }
    ReviewChoiceField(
        label = stringResource(R.string.review_include_event),
        value = selectedEvent?.name ?: stringResource(R.string.review_no_event),
        enabled = enabled,
        options =
            listOf(stringResource(R.string.review_no_event) to null) +
                state.events.map { it.name to it.editionId },
        onSelect = onSelectEvent,
    )
    if (state.selectedEditionId != null && state.stages.isNotEmpty()) {
        val selectedStage = state.stages.firstOrNull { it.id == state.selectedStageId }
        ReviewChoiceField(
            label = stringResource(R.string.review_include_stage),
            value = selectedStage?.name ?: stringResource(R.string.review_no_stage),
            enabled = enabled,
            options =
                listOf(stringResource(R.string.review_no_stage) to null) +
                    state.stages.map { it.name to it.id },
            onSelect = onSelectStage,
        )
    }
}

@Composable
private fun ReviewChoiceField(
    label: String,
    value: String,
    enabled: Boolean,
    options: List<Pair<String, String?>>,
    onSelect: (String?) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .clickable(enabled = enabled) { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { (text, id) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ReceiptImageDialog(
    imagePath: String,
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
                model = File(imagePath),
                contentDescription = stringResource(R.string.review_receipt_image_fullscreen_description),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(16.dp),
            )
        }
    }
}
