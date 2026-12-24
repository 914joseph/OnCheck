package com.oncheck.app.ui.screens.family

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.IssuedFamilyInvite
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate
import com.oncheck.app.ui.screens.eventos.labelRes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyManageScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
    onCreateExpense: () -> Unit,
    onOpenExpense: (String) -> Unit,
    onCreateEvent: () -> Unit,
    onOpenEvent: (String) -> Unit,
    viewModel: FamilyManageViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val closed by viewModel.closed.collectAsStateWithLifecycle()
    val issuedInvite by viewModel.issuedInvite.collectAsStateWithLifecycle()
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var shareError by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(closed) {
        if (closed) onClose()
    }

    val content = (uiState as? UiState.Success)?.data
    if (confirmLeave && content != null) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) confirmLeave = false },
            title = { Text(stringResource(R.string.family_leave_title)) },
            text = {
                Text(
                    stringResource(
                        if (content.leaveNeedsWarning) {
                            R.string.family_leave_pending
                        } else {
                            R.string.family_leave_message
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLeave = false
                        viewModel.leave()
                    },
                    enabled = !isSubmitting,
                ) {
                    Text(stringResource(R.string.family_leave))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }, enabled = !isSubmitting) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    issuedInvite?.let { issued ->
        AlertDialog(
            onDismissRequest = {
                if (!isSubmitting) {
                    shareError = null
                    viewModel.dismissInvite()
                }
            },
            title = { Text(stringResource(R.string.family_invite_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.family_invite_valid))
                    SelectionContainer {
                        Text(issued.invite.code, style = MaterialTheme.typography.titleLarge)
                    }
                    shareError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        shareError = shareInvite(context, issued)
                    },
                ) {
                    Text(stringResource(R.string.family_invite_share))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        shareError = null
                        viewModel.dismissInvite()
                    },
                ) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) confirmDelete = false },
            title = { Text(stringResource(R.string.family_delete_title)) },
            text = { Text(stringResource(R.string.family_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.delete()
                    },
                    enabled = !isSubmitting,
                ) {
                    Text(stringResource(R.string.family_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, enabled = !isSubmitting) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(content?.name ?: stringResource(R.string.tab_family)) },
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
            closed || uiState is UiState.Loading ->
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            content != null ->
                ManageBody(
                    content = content,
                    isSubmitting = isSubmitting,
                    actionError = actionError,
                    padding = padding,
                    onEdit = onEdit,
                    onPromote = viewModel::promote,
                    onDemote = viewModel::demote,
                    onRemove = viewModel::remove,
                    onLeave = { confirmLeave = true },
                    onDelete = { confirmDelete = true },
                    onInvite = viewModel::invite,
                    onCreateExpense = onCreateExpense,
                    onOpenExpense = onOpenExpense,
                    onCreateEvent = onCreateEvent,
                    onOpenEvent = onOpenEvent,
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
private fun ManageBody(
    content: FamilyManageContent,
    isSubmitting: Boolean,
    actionError: String?,
    padding: PaddingValues,
    onEdit: () -> Unit,
    onPromote: (String) -> Unit,
    onDemote: (String) -> Unit,
    onRemove: (String) -> Unit,
    onLeave: () -> Unit,
    onDelete: () -> Unit,
    onInvite: () -> Unit,
    onCreateExpense: () -> Unit,
    onOpenExpense: (String) -> Unit,
    onCreateEvent: () -> Unit,
    onOpenEvent: (String) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FamilyPhoto(model = familyPhotoFile(content.photoPath), size = 96.dp)
        Text(content.name, style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.family_payable, MoneyFormatter.format(content.payableCents)),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.family_receivable, MoneyFormatter.format(content.receivableCents)),
            modifier = Modifier.fillMaxWidth(),
        )
        if (content.canEdit) {
            OutlinedButton(onClick = onEdit, enabled = !isSubmitting, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_edit))
            }
        }
        if (content.canInvite) {
            OutlinedButton(onClick = onInvite, enabled = !isSubmitting, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.family_invite))
            }
        }
        if (isSubmitting) {
            CircularProgressIndicator()
        }
        actionError?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
        }
        Text(
            stringResource(R.string.family_members),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        content.members.forEach { member ->
            MemberRow(
                member = member,
                isSubmitting = isSubmitting,
                onPromote = onPromote,
                onDemote = onDemote,
                onRemove = onRemove,
            )
        }
        Text(
            stringResource(R.string.family_expenses),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = onCreateExpense, enabled = !isSubmitting, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.family_expense_create))
        }
        if (content.expenses.isEmpty()) {
            Text(
                stringResource(R.string.family_expenses_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            content.expenses.forEach { expense ->
                ExpenseRow(expense, onOpen = onOpenExpense)
            }
        }
        Text(
            stringResource(R.string.family_events),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = onCreateEvent, enabled = !isSubmitting, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.family_event_create))
        }
        if (content.events.isEmpty()) {
            Text(
                stringResource(R.string.family_events_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            content.events.forEach { event ->
                FamilyEventRowItem(event, onOpen = onOpenEvent)
            }
        }
        OutlinedButton(
            onClick = onLeave,
            enabled = content.canLeave && !isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.family_leave))
        }
        if (content.leaveBlocked) {
            Text(
                stringResource(R.string.family_leave_blocked),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (content.canDelete) {
            OutlinedButton(
                onClick = onDelete,
                enabled = !isSubmitting,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.family_delete))
            }
        }
    }
}

@Composable
private fun MemberRow(
    member: FamilyMemberRow,
    isSubmitting: Boolean,
    onPromote: (String) -> Unit,
    onDemote: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (member.isCurrentUser) {
                stringResource(R.string.family_you)
            } else {
                stringResource(R.string.family_participant)
            },
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(roleLabel(member.role)), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (member.canPromote) {
            TextButton(onClick = { onPromote(member.id) }, enabled = !isSubmitting) {
                Text(stringResource(R.string.family_promote))
            }
        }
        if (member.canDemote) {
            TextButton(onClick = { onDemote(member.id) }, enabled = !isSubmitting) {
                Text(stringResource(R.string.family_demote))
            }
        }
        if (member.canRemove) {
            TextButton(onClick = { onRemove(member.id) }, enabled = !isSubmitting) {
                Text(stringResource(R.string.family_remove), color = MaterialTheme.colorScheme.error)
            }
        }
        if (member.removalBlockedByPendingShare) {
            Text(
                stringResource(R.string.family_remove_blocked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun ExpenseRow(
    expense: FamilyExpenseRow,
    onOpen: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable { onOpen(expense.id) },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(expense.title, style = MaterialTheme.typography.titleMedium)
        if (expense.recurrence == Recurrence.MONTHLY) {
            Text(
                when (expense.recurrenceStatus) {
                    RecurrenceStatus.PAUSED -> stringResource(R.string.family_expense_monthly_paused)
                    RecurrenceStatus.ENDED -> stringResource(R.string.family_expense_monthly_ended)
                    RecurrenceStatus.ACTIVE ->
                        stringResource(R.string.family_expense_monthly_summary, expense.dueDay ?: 0)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(MoneyFormatter.format(expense.amountCents), color = MaterialTheme.colorScheme.onSurfaceVariant)
        expense.status?.let { status ->
            if (status == CycleStatus.OVERDUE) {
                Badge { Text(stringResource(R.string.family_cycle_overdue)) }
            } else {
                Text(stringResource(cycleLabel(status)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FamilyEventRowItem(
    event: FamilyEventRow,
    onOpen: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable { onOpen(event.seriesId) },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(event.name, style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(
                R.string.event_interval,
                formatDate(event.startsAt),
                formatDate(event.endsAt),
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(event.status.labelRes()),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun cycleLabel(status: CycleStatus): Int =
    when (status) {
        CycleStatus.OPEN -> R.string.family_cycle_open
        CycleStatus.OVERDUE -> R.string.family_cycle_overdue
        CycleStatus.PAID -> R.string.family_cycle_paid
    }

private fun shareInvite(
    context: Context,
    issued: IssuedFamilyInvite,
): String? {
    val text =
        context.getString(
            R.string.family_invite_share_text,
            issued.invite.code,
            issued.link,
        )
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
    return try {
        context.startActivity(Intent.createChooser(send, context.getString(R.string.family_invite_share)))
        null
    } catch (ignored: ActivityNotFoundException) {
        context.getString(R.string.family_invite_share_error)
    }
}

private fun roleLabel(role: FamilyRole): Int =
    when (role) {
        FamilyRole.OWNER -> R.string.family_role_owner
        FamilyRole.ADMIN -> R.string.family_role_admin
        FamilyRole.MEMBER -> R.string.family_role_member
    }
