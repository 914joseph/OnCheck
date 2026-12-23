package com.oncheck.app.ui.screens.eventos

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.ui.common.formatDate
import com.oncheck.app.ui.screens.auth.SubmitButton
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventCreateScreen(
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: EventCreateViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var navigated by rememberSaveable { mutableStateOf(false) }
    var pickingStart by rememberSaveable { mutableStateOf(false) }
    var pickingEnd by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.createdSeriesId) {
        val id = state.createdSeriesId ?: return@LaunchedEffect
        if (!navigated) {
            navigated = true
            onSaved(id)
        }
    }

    if (pickingStart) {
        EventDatePickerDialog(
            initialDate = state.startsOn ?: LocalDate.now(),
            onDismiss = { pickingStart = false },
            onConfirm = { date ->
                pickingStart = false
                viewModel.onStartsOnChange(date)
            },
        )
    }
    if (pickingEnd) {
        EventDatePickerDialog(
            initialDate = state.endsOn ?: LocalDate.now(),
            onDismiss = { pickingEnd = false },
            onConfirm = { date ->
                pickingEnd = false
                viewModel.onEndsOnChange(date)
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.event_create_title)) },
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
                label = { Text(stringResource(R.string.event_name_label)) },
                singleLine = true,
                enabled = !state.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            )
            EventDateField(
                label = stringResource(R.string.event_start_label),
                date = state.startsOn,
                enabled = !state.isSubmitting,
                onClick = { pickingStart = true },
            )
            EventDateField(
                label = stringResource(R.string.event_end_label),
                date = state.endsOn,
                enabled = !state.isSubmitting,
                onClick = { pickingEnd = true },
            )
            Text(stringResource(R.string.event_recurrence_label), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecurrenceChip(
                    selected = state.recurrence == EventRecurrence.UNICA,
                    label = stringResource(R.string.event_recurrence_once),
                    enabled = !state.isSubmitting,
                    onClick = { viewModel.onRecurrenceChange(EventRecurrence.UNICA) },
                )
                RecurrenceChip(
                    selected = state.recurrence == EventRecurrence.MENSAL,
                    label = stringResource(R.string.event_recurrence_monthly),
                    enabled = !state.isSubmitting,
                    onClick = { viewModel.onRecurrenceChange(EventRecurrence.MENSAL) },
                )
                RecurrenceChip(
                    selected = state.recurrence == EventRecurrence.ANUAL,
                    label = stringResource(R.string.event_recurrence_yearly),
                    enabled = !state.isSubmitting,
                    onClick = { viewModel.onRecurrenceChange(EventRecurrence.ANUAL) },
                )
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

@Composable
internal fun EventDateField(
    label: String,
    date: LocalDate?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(date?.let(::formatDate) ?: stringResource(R.string.event_date_missing))
        }
    }
}

@Composable
private fun RecurrenceChip(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val datePickerState =
        rememberDatePickerState(
            initialSelectedDateMillis = initialDate.toUtcStartOfDayMillis(),
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        onConfirm(millis.utcMillisToLocalDate())
                    }
                },
                enabled = datePickerState.selectedDateMillis != null,
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}
