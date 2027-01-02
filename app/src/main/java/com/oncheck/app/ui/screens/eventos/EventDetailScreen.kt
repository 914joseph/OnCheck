package com.oncheck.app.ui.screens.eventos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.oncheck.app.R
import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(
    onBack: () -> Unit,
    onAddStage: (String) -> Unit,
    onEditStage: (String, String) -> Unit,
    onDefineLimits: (String) -> Unit,
    onAddCategoryLimit: (String) -> Unit,
    onAddContribution: (String) -> Unit,
    onOpenSharedExpense: (String) -> Unit = {},
    viewModel: EventDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
    var stageToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    var limitToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val content = (uiState as? UiState.Success)?.data

    if (confirmClose && content != null) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) confirmClose = false },
            title = { Text(stringResource(R.string.event_close_title)) },
            text = { Text(stringResource(R.string.event_close_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClose = false
                        viewModel.closeEdition()
                    },
                    enabled = !isSubmitting,
                ) {
                    Text(stringResource(R.string.event_close))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false }, enabled = !isSubmitting) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    if (confirmCancel && content != null) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) confirmCancel = false },
            title = { Text(stringResource(R.string.event_cancel_title)) },
            text = { Text(stringResource(R.string.event_cancel_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCancel = false
                        viewModel.cancelEdition()
                    },
                    enabled = !isSubmitting,
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }, enabled = !isSubmitting) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    val deletingId = stageToDelete
    if (deletingId != null && content != null) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) stageToDelete = null },
            title = { Text(stringResource(R.string.event_stage_delete_title)) },
            text = { Text(stringResource(R.string.event_stage_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        stageToDelete = null
                        viewModel.deleteStage(deletingId)
                    },
                    enabled = !isSubmitting,
                ) {
                    Text(stringResource(R.string.event_stage_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { stageToDelete = null }, enabled = !isSubmitting) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    val deletingLimitId = limitToDelete
    if (deletingLimitId != null && content != null) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) limitToDelete = null },
            title = { Text(stringResource(R.string.event_limit_delete_title)) },
            text = { Text(stringResource(R.string.event_limit_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        limitToDelete = null
                        viewModel.deleteLimit(deletingLimitId)
                    },
                    enabled = !isSubmitting,
                ) {
                    Text(stringResource(R.string.event_limit_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { limitToDelete = null }, enabled = !isSubmitting) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(content?.name ?: stringResource(R.string.event_detail_title)) },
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
        when (val state = uiState) {
            UiState.Loading ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            is UiState.Error ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            is UiState.Success ->
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(
                            R.string.event_interval,
                            formatDate(state.data.startsAt),
                            formatDate(state.data.endsAt),
                        ),
                    )
                    Text(stringResource(state.data.recurrence.labelRes()))
                    Text(stringResource(state.data.status.labelRes()))
                    Text(
                        stringResource(
                            R.string.event_planned,
                            MoneyFormatter.format(state.data.plannedCents),
                        ),
                    )
                    Text(
                        stringResource(
                            R.string.event_raised,
                            MoneyFormatter.format(state.data.raisedCents),
                        ),
                    )
                    Text(
                        stringResource(
                            R.string.event_spent,
                            MoneyFormatter.format(state.data.spentCents),
                        ),
                    )
                    // No evento da família a leitura é previsto, arrecadado e gasto. Não há conta de acerto.
                    if (EventRules.showsSettlement(state.data.scope)) {
                        Text(
                            stringResource(
                                R.string.event_sum,
                                MoneyFormatter.format(state.data.sumCents),
                            ),
                        )
                        Text(differenceLabel(state.data.differenceCents))
                    }
                    // Só o que foi incluído aparece para a família; a foto vem junto de cada nota.
                    if (state.data.showsIncludedExpenses) {
                        Text(
                            stringResource(R.string.event_included_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (state.data.includedExpenses.isEmpty()) {
                            Text(stringResource(R.string.event_included_empty))
                        } else {
                            state.data.includedExpenses.forEach { expense ->
                                EventIncludedExpenseCard(expense)
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.event_limits_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        state.data.ceilingCents?.let { cents ->
                            stringResource(R.string.event_ceiling, MoneyFormatter.format(cents))
                        } ?: stringResource(R.string.event_no_ceiling),
                    )
                    Text(
                        state.data.goalCents?.let { cents ->
                            stringResource(R.string.event_goal, MoneyFormatter.format(cents))
                        } ?: stringResource(R.string.event_no_goal),
                    )
                    if (state.data.categoryLimits.isEmpty()) {
                        Text(stringResource(R.string.event_category_limit_empty))
                    } else {
                        state.data.categoryLimits.forEach { row ->
                            EventCategoryLimitCard(
                                row = row,
                                canEdit = state.data.canEditLimits,
                                enabled = !isSubmitting,
                                onDelete = { limitToDelete = row.limit.id },
                            )
                        }
                    }
                    if (state.data.canEditLimits) {
                        Button(
                            onClick = { onDefineLimits(state.data.seriesId) },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.event_define_limits))
                        }
                        OutlinedButton(
                            onClick = { onAddCategoryLimit(state.data.seriesId) },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.event_category_limit_add))
                        }
                    }
                    state.data.ceilingWarnings.forEach { warning ->
                        val amount = MoneyFormatter.format(warning.overageCents)
                        val message =
                            if (warning.categoryId == null) {
                                stringResource(R.string.event_ceiling_exceeded, amount)
                            } else {
                                val label =
                                    state.data.categoryLimits
                                        .firstOrNull { it.limit.categoryId == warning.categoryId }
                                        ?.categoryLabel
                                        ?: warning.categoryId
                                stringResource(R.string.event_category_ceiling_exceeded, label, amount)
                            }
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    Text(
                        stringResource(R.string.event_contributions_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (state.data.contributions.isEmpty()) {
                        Text(stringResource(R.string.event_contribution_empty))
                    } else {
                        state.data.contributions.forEach { contribution ->
                            EventContributionCard(contribution)
                        }
                    }
                    if (state.data.canAddContribution) {
                        Button(
                            onClick = { onAddContribution(state.data.seriesId) },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.event_contribution_add))
                        }
                    }
                    if (state.data.refusesNewExpense) {
                        Text(stringResource(R.string.event_refuses_expense))
                    }
                    actionError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    Text(
                        stringResource(R.string.event_stages_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (state.data.stages.isEmpty()) {
                        Text(stringResource(R.string.event_stage_empty))
                    } else {
                        state.data.stages.forEach { row ->
                            EventStageCard(
                                row = row,
                                canEdit = state.data.canEditStages,
                                enabled = !isSubmitting,
                                onEdit = { onEditStage(state.data.seriesId, row.stage.id) },
                                onDelete = { stageToDelete = row.stage.id },
                                onOpen = { row.sharedExpense?.let { onOpenSharedExpense(it.id) } },
                            )
                        }
                    }
                    if (state.data.canEditStages) {
                        Button(
                            onClick = { onAddStage(state.data.seriesId) },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.event_stage_add))
                        }
                    }
                    if (state.data.canCloseOrCancel) {
                        OutlinedButton(
                            onClick = { confirmClose = true },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.event_close))
                        }
                        OutlinedButton(
                            onClick = { confirmCancel = true },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.event_cancel))
                        }
                    }
                    if (state.data.canOpenNextEdition) {
                        Button(
                            onClick = { viewModel.openNextEdition() },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.event_open_next))
                        }
                    }
                }
        }
    }
}

@Composable
private fun EventStageCard(
    row: EventStageRow,
    canEdit: Boolean,
    enabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = canEdit && enabled, onClick = onEdit),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(row.stage.name, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(row.stage.status.labelRes()))
            Text(
                stringResource(
                    R.string.event_stage_planned,
                    MoneyFormatter.format(row.stage.plannedAmountCents),
                ),
            )
            Text(stringResource(R.string.event_stage_due, formatDate(row.stage.dueAt)))
            row.noteCents?.let { noteCents ->
                Text(stringResource(R.string.event_stage_note, MoneyFormatter.format(noteCents)))
            }
            row.differenceCents?.let { difference ->
                Text(differenceLabel(difference))
            }
            row.sharedExpense?.let { expense ->
                StageSharedExpense(expense = expense, enabled = enabled, onOpen = onOpen)
            }
            if (canEdit) {
                TextButton(onClick = onDelete, enabled = enabled) {
                    Text(stringResource(R.string.event_stage_remove))
                }
            }
        }
    }
}

/** Cotas e pagamentos ficam na despesa compartilhada. Aqui só o valor atual e o atalho. */
@Composable
private fun StageSharedExpense(
    expense: SharedExpense,
    enabled: Boolean,
    onOpen: () -> Unit,
) {
    val mode =
        stringResource(
            when (expense.registrationMode) {
                RegistrationMode.ONE_PAYS_FOR_ALL -> R.string.event_shared_mode_one_pays
                RegistrationMode.EACH_PAYS_OWN -> R.string.event_shared_mode_each_own
            },
        )
    Text(
        stringResource(R.string.event_stage_shared_expense, MoneyFormatter.format(expense.amountCents), mode),
    )
    TextButton(onClick = onOpen, enabled = enabled) {
        Text(stringResource(R.string.event_stage_shared_open))
    }
}

@Composable
private fun EventIncludedExpenseCard(expense: EventIncludedExpense) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            expense.photoPath?.let { photoPath ->
                AsyncImage(
                    model = File(photoPath),
                    contentDescription =
                        stringResource(
                            R.string.event_included_photo_description,
                            expense.merchantName,
                        ),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp),
                )
            }
            Column(
                modifier = Modifier.padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(expense.merchantName, style = MaterialTheme.typography.titleSmall)
                Text(MoneyFormatter.format(expense.amountCents))
                Text(
                    stringResource(R.string.event_included_date, formatDate(expense.date)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun EventContributionCard(contribution: EventContribution) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(
                    R.string.event_contribution_amount,
                    MoneyFormatter.format(contribution.amountCents),
                ),
            )
            contribution.photoPath?.let { photoPath ->
                AsyncImage(
                    model = File(photoPath),
                    contentDescription = stringResource(R.string.event_contribution_photo_description),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(96.dp),
                )
            }
        }
    }
}

@Composable
private fun EventCategoryLimitCard(
    row: EventCategoryLimitRow,
    canEdit: Boolean,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(row.categoryLabel, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    R.string.event_ceiling,
                    MoneyFormatter.format(row.limit.amountCents),
                ),
            )
            if (canEdit) {
                TextButton(onClick = onDelete, enabled = enabled) {
                    Text(stringResource(R.string.event_limit_remove))
                }
            }
        }
    }
}

@Composable
private fun differenceLabel(differenceCents: Long): String =
    when {
        differenceCents > 0L ->
            stringResource(R.string.event_difference_more, MoneyFormatter.format(differenceCents))
        differenceCents < 0L ->
            stringResource(R.string.event_difference_less, MoneyFormatter.format(-differenceCents))
        else -> stringResource(R.string.event_difference, MoneyFormatter.format(0L))
    }

private fun EventRecurrence.labelRes(): Int =
    when (this) {
        EventRecurrence.UNICA -> R.string.event_recurrence_once
        EventRecurrence.MENSAL -> R.string.event_recurrence_monthly
        EventRecurrence.ANUAL -> R.string.event_recurrence_yearly
    }
