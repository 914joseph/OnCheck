package com.oncheck.app.ui.screens.family.expense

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
import androidx.compose.material3.Checkbox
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
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.SplitMethod
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.screens.auth.SubmitButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyExpenseSplitScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: FamilyExpenseSplitViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val content = (uiState as? UiState.Success)?.data
    var navigated by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(content?.completed) {
        if (content?.completed == true && !navigated) {
            navigated = true
            onSaved()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (content?.mode == RegistrationMode.EACH_PAYS_OWN) {
                                R.string.family_expense_participants_title
                            } else {
                                R.string.family_expense_split_title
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
        when {
            uiState is UiState.Loading ->
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            content != null ->
                SplitBody(
                    content = content,
                    padding = padding,
                    onMethod = viewModel::onMethod,
                    onToggle = viewModel::onToggle,
                    onAmountChange = viewModel::onAmountChange,
                    onPercentChange = viewModel::onPercentChange,
                    onSave = viewModel::save,
                )
            else ->
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(
                        (uiState as? UiState.Error)?.message ?: stringResource(R.string.family_error_load),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(24.dp),
                    )
                }
        }
    }
}

@Composable
private fun SplitBody(
    content: FamilyExpenseSplitContent,
    padding: androidx.compose.foundation.layout.PaddingValues,
    onMethod: (SplitMethod) -> Unit,
    onToggle: (String) -> Unit,
    onAmountChange: (String, String) -> Unit,
    onPercentChange: (String, String) -> Unit,
    onSave: () -> Unit,
) {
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
        Text(content.title, style = MaterialTheme.typography.titleLarge)
        Text(MoneyFormatter.format(content.amountCents))
        if (content.mode == RegistrationMode.EACH_PAYS_OWN) {
            Text(
                stringResource(R.string.family_expense_amount_per_person_label),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = content.method == SplitMethod.EQUAL,
                    onClick = { onMethod(SplitMethod.EQUAL) },
                    label = { Text(stringResource(R.string.family_expense_split_equal)) },
                )
                FilterChip(
                    selected = content.method == SplitMethod.BY_AMOUNT,
                    onClick = { onMethod(SplitMethod.BY_AMOUNT) },
                    label = { Text(stringResource(R.string.family_expense_split_amount)) },
                )
                FilterChip(
                    selected = content.method == SplitMethod.BY_PERCENT,
                    onClick = { onMethod(SplitMethod.BY_PERCENT) },
                    label = { Text(stringResource(R.string.family_expense_split_percent)) },
                )
            }
        }
        Text(stringResource(R.string.family_expense_participants), style = MaterialTheme.typography.titleMedium)
        content.participants.forEach { participant ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = participant.selected,
                        onCheckedChange = { onToggle(participant.memberId) },
                        enabled = !content.isSubmitting,
                    )
                    Text(
                        if (participant.isCurrentUser) {
                            stringResource(R.string.family_you)
                        } else {
                            stringResource(R.string.family_participant)
                        },
                    )
                }
                if (participant.selected && content.method == SplitMethod.BY_AMOUNT) {
                    OutlinedTextField(
                        value = participant.amountInput,
                        onValueChange = { onAmountChange(participant.memberId, it) },
                        label = { Text(stringResource(R.string.family_expense_share_label)) },
                        singleLine = true,
                        enabled = !content.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (participant.selected && content.method == SplitMethod.BY_PERCENT) {
                    OutlinedTextField(
                        value = participant.percentInput,
                        onValueChange = { onPercentChange(participant.memberId, it) },
                        label = { Text(stringResource(R.string.family_expense_percent_label)) },
                        singleLine = true,
                        enabled = !content.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                participant.previewCents?.let { cents ->
                    Text(MoneyFormatter.format(cents), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (content.mode != RegistrationMode.EACH_PAYS_OWN && content.method == SplitMethod.EQUAL) {
            Text(
                stringResource(
                    if (content.remainderNote) {
                        R.string.family_expense_remainder
                    } else {
                        R.string.family_expense_no_remainder
                    },
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content.errorMessage?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error)
        }
        SubmitButton(
            text =
                stringResource(
                    if (content.mode == RegistrationMode.EACH_PAYS_OWN) {
                        R.string.family_expense_participants_save
                    } else {
                        R.string.family_expense_split_save
                    },
                ),
            isSubmitting = content.isSubmitting,
            enabled = true,
            onClick = onSave,
        )
    }
}
