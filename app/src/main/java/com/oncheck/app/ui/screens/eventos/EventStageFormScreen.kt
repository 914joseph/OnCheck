package com.oncheck.app.ui.screens.eventos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.EventStageStatus
import com.oncheck.app.ui.screens.auth.SubmitButton
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventStageFormScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: EventStageFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var navigated by rememberSaveable { mutableStateOf(false) }
    var pickingDue by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.saved) {
        if (state.saved && !navigated) {
            navigated = true
            onSaved()
        }
    }

    if (pickingDue) {
        EventDatePickerDialog(
            initialDate = state.dueOn ?: LocalDate.now(),
            onDismiss = { pickingDue = false },
            onConfirm = { date ->
                pickingDue = false
                viewModel.onDueOnChange(date)
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (state.isEditing) {
                                R.string.event_stage_edit_title
                            } else {
                                R.string.event_stage_create_title
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Filled.ChevronLeft,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                    label = { Text(stringResource(R.string.event_stage_name_label)) },
                    singleLine = true,
                    enabled = !state.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.amount,
                    onValueChange = viewModel::onAmountChange,
                    label = { Text(stringResource(R.string.event_stage_amount_label)) },
                    singleLine = true,
                    enabled = !state.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                )
                EventDateField(
                    label = stringResource(R.string.event_stage_due_label),
                    date = state.dueOn,
                    enabled = !state.isSubmitting,
                    onClick = { pickingDue = true },
                )
                if (state.isEditing) {
                    Text(
                        stringResource(R.string.event_stage_status_label),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StageStatusChip(
                            selected = state.status == EventStageStatus.PLANEJADA,
                            label = stringResource(R.string.event_stage_status_planned),
                            enabled = !state.isSubmitting,
                            onClick = { viewModel.onStatusChange(EventStageStatus.PLANEJADA) },
                        )
                        StageStatusChip(
                            selected = state.status == EventStageStatus.COM_NOTA,
                            label = stringResource(R.string.event_stage_status_with_note),
                            enabled = !state.isSubmitting,
                            onClick = { viewModel.onStatusChange(EventStageStatus.COM_NOTA) },
                        )
                        StageStatusChip(
                            selected = state.status == EventStageStatus.PAGA,
                            label = stringResource(R.string.event_stage_status_paid),
                            enabled = !state.isSubmitting,
                            onClick = { viewModel.onStatusChange(EventStageStatus.PAGA) },
                        )
                    }
                }
                state.errorMessage?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
                }
                SubmitButton(
                    text = stringResource(R.string.event_save),
                    isSubmitting = state.isSubmitting,
                    enabled = true,
                    onClick = viewModel::save,
                )
            }
        }
    }
}

@Composable
private fun StageStatusChip(
    selected: Boolean,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
    )
}

internal fun EventStageStatus.labelRes(): Int =
    when (this) {
        EventStageStatus.PLANEJADA -> R.string.event_stage_status_planned
        EventStageStatus.COM_NOTA -> R.string.event_stage_status_with_note
        EventStageStatus.PAGA -> R.string.event_stage_status_paid
    }
