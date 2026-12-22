package com.oncheck.app.ui.screens.family.expense

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.ui.screens.auth.SubmitButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyExpenseCreateScreen(
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onSignIn: () -> Unit,
    viewModel: FamilyExpenseCreateViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var navigated by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.completedExpenseId) {
        val id = state.completedExpenseId ?: return@LaunchedEffect
        if (!navigated) {
            navigated = true
            onSaved(id)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.family_expense_create_title)) },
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
        when {
            state.isLoading ->
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            state.needsAccount ->
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.family_expense_account))
                    TextButton(onClick = onSignIn) {
                        Text(stringResource(R.string.family_guest_sign_in))
                    }
                }
            else ->
                CreateForm(
                    state = state,
                    padding = padding,
                    onFamilySelected = viewModel::onFamilySelected,
                    onTitleChange = viewModel::onTitleChange,
                    onAmountChange = viewModel::onAmountChange,
                    onModeChange = viewModel::onModeChange,
                    onRecurrenceChange = viewModel::onRecurrenceChange,
                    onDueDayChange = viewModel::onDueDayChange,
                    onPermissionChange = viewModel::onPermissionChange,
                    onRecorderToggled = viewModel::onRecorderToggled,
                    onDateChange = viewModel::onDateChange,
                    onDueDateChange = viewModel::onDueDateChange,
                    onSave = viewModel::save,
                )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateForm(
    state: FamilyExpenseCreateState,
    padding: androidx.compose.foundation.layout.PaddingValues,
    onFamilySelected: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onModeChange: (RegistrationMode) -> Unit,
    onRecurrenceChange: (Recurrence) -> Unit,
    onDueDayChange: (String) -> Unit,
    onPermissionChange: (RecordingPermission) -> Unit,
    onRecorderToggled: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onDueDateChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    var datePicker by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.families.isEmpty()) {
            Text(stringResource(R.string.family_expense_need_family))
        } else if (state.familyId.isBlank() || state.families.size > 1) {
            Text(stringResource(R.string.family_expense_pick_family), style = MaterialTheme.typography.titleMedium)
            state.families.forEach { family ->
                Text(
                    family.name,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { onFamilySelected(family.id) }
                            .padding(vertical = 8.dp),
                    color =
                        if (family.id == state.familyId) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                )
            }
        }
        OutlinedTextField(
            value = state.title,
            onValueChange = onTitleChange,
            label = { Text(stringResource(R.string.family_expense_title_label)) },
            singleLine = true,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.family_expense_mode_label), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.mode == RegistrationMode.ONE_PAYS_FOR_ALL,
                onClick = { onModeChange(RegistrationMode.ONE_PAYS_FOR_ALL) },
                enabled = !state.isSubmitting,
                label = { Text(stringResource(R.string.family_expense_mode_one_pays)) },
            )
            FilterChip(
                selected = state.mode == RegistrationMode.EACH_PAYS_OWN,
                onClick = { onModeChange(RegistrationMode.EACH_PAYS_OWN) },
                enabled = !state.isSubmitting,
                label = { Text(stringResource(R.string.family_expense_mode_each_pays)) },
            )
        }
        OutlinedTextField(
            value = state.amount,
            onValueChange = onAmountChange,
            label = {
                Text(
                    stringResource(
                        if (state.mode == RegistrationMode.EACH_PAYS_OWN) {
                            R.string.family_expense_amount_per_person_label
                        } else {
                            R.string.family_expense_amount_label
                        },
                    ),
                )
            },
            singleLine = true,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.family_expense_recurrence_label), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.recurrence == Recurrence.ONCE,
                onClick = { onRecurrenceChange(Recurrence.ONCE) },
                enabled = !state.isSubmitting,
                label = { Text(stringResource(R.string.family_expense_recurrence_once)) },
            )
            FilterChip(
                selected = state.recurrence == Recurrence.MONTHLY,
                onClick = { onRecurrenceChange(Recurrence.MONTHLY) },
                enabled = !state.isSubmitting,
                label = { Text(stringResource(R.string.family_expense_recurrence_monthly)) },
            )
        }
        if (state.recurrence == Recurrence.MONTHLY) {
            OutlinedTextField(
                value = state.dueDay,
                onValueChange = onDueDayChange,
                label = { Text(stringResource(R.string.family_expense_due_day_label)) },
                singleLine = true,
                enabled = !state.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.mode == RegistrationMode.ONE_PAYS_FOR_ALL) {
                PermissionPicker(
                    state = state,
                    onPermissionChange = onPermissionChange,
                    onRecorderToggled = onRecorderToggled,
                )
            }
        } else {
            DateField(
                label = stringResource(R.string.family_expense_date_label),
                value = state.date,
                enabled = !state.isSubmitting,
                onClick = { datePicker = "date" },
            )
            DateField(
                label = stringResource(R.string.family_expense_due_label),
                value = state.dueDate,
                enabled = !state.isSubmitting,
                onClick = { datePicker = "due" },
            )
        }
        state.errorMessage?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
        }
        SubmitButton(
            text = stringResource(R.string.family_expense_save),
            isSubmitting = state.isSubmitting,
            enabled = state.families.isNotEmpty(),
            onClick = onSave,
        )
    }
    datePicker?.let { target ->
        val current = if (target == "due") state.dueDate else state.date
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = current.toUtcStartOfDayMillis())
        DatePickerDialog(
            onDismissRequest = { datePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val iso = millis.utcMillisToIsoDate()
                            if (target == "due") onDueDateChange(iso) else onDateChange(iso)
                        }
                        datePicker = null
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { datePicker = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionPicker(
    state: FamilyExpenseCreateState,
    onPermissionChange: (RecordingPermission) -> Unit,
    onRecorderToggled: (String) -> Unit,
) {
    Text(stringResource(R.string.family_expense_permission_label), style = MaterialTheme.typography.titleMedium)
    FilterChip(
        selected = state.permission == RecordingPermission.CREATOR_ONLY,
        onClick = { onPermissionChange(RecordingPermission.CREATOR_ONLY) },
        enabled = !state.isSubmitting,
        label = { Text(stringResource(R.string.family_expense_permission_creator)) },
    )
    FilterChip(
        selected = state.permission == RecordingPermission.ALL_MEMBERS,
        onClick = { onPermissionChange(RecordingPermission.ALL_MEMBERS) },
        enabled = !state.isSubmitting,
        label = { Text(stringResource(R.string.family_expense_permission_all)) },
    )
    FilterChip(
        selected = state.permission == RecordingPermission.SPECIFIC_MEMBERS,
        onClick = { onPermissionChange(RecordingPermission.SPECIFIC_MEMBERS) },
        enabled = !state.isSubmitting,
        label = { Text(stringResource(R.string.family_expense_permission_specific)) },
    )
    if (state.permission == RecordingPermission.SPECIFIC_MEMBERS) {
        state.members.forEach { member ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = member.id in state.selectedRecorderIds,
                    onCheckedChange = { onRecorderToggled(member.id) },
                    enabled = !state.isSubmitting,
                )
                Text(
                    stringResource(
                        if (member.isCurrentUser) R.string.family_you else R.string.family_participant,
                    ),
                )
                Text(
                    stringResource(roleLabel(member.role)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

private fun roleLabel(role: FamilyRole): Int =
    when (role) {
        FamilyRole.OWNER -> R.string.family_role_owner
        FamilyRole.ADMIN -> R.string.family_role_admin
        FamilyRole.MEMBER -> R.string.family_role_member
    }

@Composable
private fun DateField(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box {
        OutlinedTextField(
            value = value.toDisplayDate(),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(modifier = Modifier.matchParentSize().clickable(enabled = enabled, onClick = onClick))
    }
}
