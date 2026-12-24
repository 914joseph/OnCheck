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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.EventStageStatus
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.screens.auth.SubmitButton
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventStageFormScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onCreateSharedExpense: (StageExpenseRequest) -> Unit = {},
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
    LaunchedEffect(state.createSharedExpense) {
        val request = state.createSharedExpense ?: return@LaunchedEffect
        if (!navigated) {
            navigated = true
            onCreateSharedExpense(request)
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

    if (state.pickingExisting) {
        ExistingExpenseDialog(state = state, onPick = viewModel::onPickExisting)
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
                if (state.isFamily) {
                    StageDivisionSection(state = state, onDivisionChange = viewModel::onDivisionChange)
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

/** Só no evento da família: a etapa usa a divisão que já existe, ou só o previsto. */
@Composable
private fun StageDivisionSection(
    state: EventStageFormState,
    onDivisionChange: (StageDivision) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.event_stage_division_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.event_stage_division_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        StageDivision.values().forEach { division ->
            val selected = state.division == division
            FilterChip(
                selected = selected,
                onClick = { onDivisionChange(division) },
                enabled = !state.isSubmitting,
                label = {
                    val title = division.title()
                    val expense = state.choices.find { it.id == state.sharedExpenseId }
                    Text(
                        if (selected && division == StageDivision.EXISTING && expense != null) {
                            stringResource(R.string.event_stage_division_picked, expense.title)
                        } else {
                            title
                        },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun StageDivision.title(): String =
    when (this) {
        StageDivision.NONE -> stringResource(R.string.event_stage_division_none)
        StageDivision.ONE_PAYS_FOR_ALL -> stringResource(R.string.event_stage_division_one_pays)
        StageDivision.EACH_PAYS_OWN -> stringResource(R.string.event_stage_division_each_own)
        StageDivision.EXISTING -> stringResource(R.string.event_stage_division_existing)
    }

@Composable
private fun ExistingExpenseDialog(
    state: EventStageFormState,
    onPick: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onPick(null) },
        title = { Text(stringResource(R.string.event_stage_division_pick_title)) },
        text = {
            if (state.choices.isEmpty()) {
                Text(stringResource(R.string.event_stage_division_pick_empty))
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    state.choices.forEach { expense ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = expense.id == state.sharedExpenseId,
                                        onClick = { onPick(expense.id) },
                                    ).padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(selected = expense.id == state.sharedExpenseId, onClick = null)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(expense.title, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    MoneyFormatter.format(expense.amountCents),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(null) }) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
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
