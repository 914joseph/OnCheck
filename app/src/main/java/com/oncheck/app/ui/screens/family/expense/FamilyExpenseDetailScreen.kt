package com.oncheck.app.ui.screens.family.expense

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.oncheck.app.R
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.repository.ReceiptImage
import com.oncheck.app.ui.common.UiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyExpenseDetailScreen(
    onBack: () -> Unit,
    onSplit: () -> Unit,
    onPay: () -> Unit,
    viewModel: FamilyExpenseDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val content = (uiState as? UiState.Success)?.data
    var showOriginal by rememberSaveable { mutableStateOf(false) }
    var originalReceipt by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmEnd by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(content?.deleted) {
        if (content?.deleted == true) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(content?.title ?: stringResource(R.string.family_expense_detail_title)) },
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
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(MoneyFormatter.format(content.amountCents), style = MaterialTheme.typography.headlineSmall)
                    if (content.mode == RegistrationMode.EACH_PAYS_OWN) {
                        Text(stringResource(R.string.family_expense_mode_each_pays))
                        Text(stringResource(R.string.family_expense_amount_per_person_label))
                    } else {
                        Text(stringResource(R.string.family_expense_mode_one_pays))
                    }
                    Text(stringResource(R.string.family_expense_date_value, content.dateLabel))
                    Text(stringResource(R.string.family_expense_due_value, content.dueLabel))
                    if (content.recurrence == Recurrence.MONTHLY) {
                        RecurrenceBlock(
                            content = content,
                            onPause = viewModel::pauseRecurrence,
                            onResume = viewModel::resumeRecurrence,
                            onEnd = { confirmEnd = true },
                            onPermission = viewModel::updatePermission,
                            onRetry = viewModel::retryGeneration,
                        )
                    }
                    Text(stringResource(cycleLabel(content.status)))
                    Text(
                        stringResource(R.string.family_payable, MoneyFormatter.format(content.payableCents)),
                    )
                    Text(
                        stringResource(R.string.family_receivable, MoneyFormatter.format(content.receivableCents)),
                    )
                    if (content.mode == RegistrationMode.EACH_PAYS_OWN && content.participantCount > 0) {
                        Text(
                            stringResource(
                                R.string.family_expense_paid_progress,
                                content.paidCount,
                                content.participantCount,
                            ),
                        )
                    } else if (content.paid) {
                        Text(
                            stringResource(
                                R.string.family_expense_paid_by,
                                stringResource(
                                    if (content.payerLabelCurrentUser == true) {
                                        R.string.family_you
                                    } else {
                                        R.string.family_participant
                                    },
                                ),
                            ),
                        )
                    } else {
                        Text(stringResource(R.string.family_expense_unpaid))
                    }
                    content.receipt?.let { receipt ->
                        Text(stringResource(R.string.family_expense_receipt_label))
                        AsyncImage(
                            model = receipt.imageModel(),
                            contentDescription = stringResource(R.string.family_expense_receipt_thumb),
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clickable {
                                        originalReceipt = receipt.localPath ?: receipt.signedUrl
                                        showOriginal = true
                                    },
                        )
                    }
                    Text(stringResource(R.string.family_expense_shares), style = MaterialTheme.typography.titleMedium)
                    if (content.shares.isEmpty()) {
                        Text(
                            stringResource(
                                if (content.mode == RegistrationMode.EACH_PAYS_OWN) {
                                    R.string.family_expense_need_participants
                                } else {
                                    R.string.family_expense_need_split
                                },
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (content.mode == RegistrationMode.EACH_PAYS_OWN) {
                            Text(
                                stringResource(R.string.family_expense_paid_list),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            content.shares.filter { it.status == ShareStatus.PAID }.forEach { share ->
                                ShareBlock(share) { receipt ->
                                    originalReceipt = receipt.localPath ?: receipt.signedUrl
                                    showOriginal = true
                                }
                            }
                            Text(
                                stringResource(R.string.family_expense_pending_list),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            content.shares.filter { it.status == ShareStatus.PENDING }.forEach { share ->
                                ShareBlock(share) { receipt ->
                                    originalReceipt = receipt.localPath ?: receipt.signedUrl
                                    showOriginal = true
                                }
                            }
                        } else {
                            content.shares.forEach { share ->
                                ShareBlock(share) { receipt ->
                                    originalReceipt = receipt.localPath ?: receipt.signedUrl
                                    showOriginal = true
                                }
                            }
                        }
                    }
                    if (content.needsSplit) {
                        OutlinedButton(onClick = onSplit, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                stringResource(
                                    if (content.mode == RegistrationMode.EACH_PAYS_OWN) {
                                        R.string.family_expense_open_participants
                                    } else {
                                        R.string.family_expense_open_split
                                    },
                                ),
                            )
                        }
                    } else if (content.recordingBlocked) {
                        Text(
                            stringResource(R.string.family_expense_permission_denied),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (content.canPay) {
                        OutlinedButton(onClick = onPay, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.family_expense_pay))
                        }
                    }
                    if (content.canDelete) {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.action_delete))
                        }
                    }
                    content.deleteError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                }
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

    val opened =
        content?.receipt?.takeIf { showOriginal && originalReceipt == null }
            ?: content?.shares?.mapNotNull { it.receipt }?.find { image ->
                showOriginal && (image.localPath == originalReceipt || image.signedUrl == originalReceipt)
            }
            ?: content?.receipt?.takeIf { showOriginal }
    if (showOriginal && opened != null) {
        Dialog(
            onDismissRequest = {
                showOriginal = false
                originalReceipt = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier =
                    Modifier.fillMaxSize().clickable {
                        showOriginal = false
                        originalReceipt = null
                    },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = opened.imageModel(),
                    contentDescription = stringResource(R.string.family_expense_receipt_original),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                )
            }
        }
    }

    if (confirmEnd) {
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text(stringResource(R.string.family_expense_end_confirm_title)) },
            text = { Text(stringResource(R.string.family_expense_end_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmEnd = false
                        viewModel.endRecurrence()
                    },
                ) {
                    Text(stringResource(R.string.family_expense_end))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEnd = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.family_expense_delete_title)) },
            text = { Text(stringResource(R.string.family_expense_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.deleteExpense()
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ShareBlock(
    share: ExpenseShareRow,
    onOpenReceipt: (ReceiptImage) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            if (share.isCurrentUser) {
                stringResource(R.string.family_you)
            } else {
                stringResource(R.string.family_participant)
            },
        )
        Text(MoneyFormatter.format(share.amountCents))
        Text(
            stringResource(
                if (share.status == ShareStatus.PAID) {
                    R.string.family_expense_share_paid
                } else {
                    R.string.family_expense_share_pending
                },
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        share.receipt?.let { receipt ->
            AsyncImage(
                model = receipt.imageModel(),
                contentDescription = stringResource(R.string.family_expense_receipt_thumb),
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clickable { onOpenReceipt(receipt) },
            )
        }
    }
}

private fun ReceiptImage.imageModel(): Any? = localPath?.let(::File) ?: signedUrl

@Composable
private fun RecurrenceBlock(
    content: FamilyExpenseDetailContent,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
    onPermission: (RecordingPermission, Set<String>) -> Unit,
    onRetry: () -> Unit,
) {
    val dueDay = content.dueDay
    Text(
        when (content.recurrenceStatus) {
            RecurrenceStatus.PAUSED -> stringResource(R.string.family_expense_monthly_paused)
            RecurrenceStatus.ENDED -> stringResource(R.string.family_expense_monthly_ended)
            RecurrenceStatus.ACTIVE ->
                stringResource(R.string.family_expense_monthly_summary, dueDay ?: 0)
        },
    )
    if (content.canManageRecurrence) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (content.recurrenceStatus == RecurrenceStatus.ACTIVE) {
                TextButton(onClick = onPause) { Text(stringResource(R.string.family_expense_pause)) }
            }
            if (content.recurrenceStatus == RecurrenceStatus.PAUSED) {
                TextButton(onClick = onResume) { Text(stringResource(R.string.family_expense_resume)) }
            }
            TextButton(onClick = onEnd) { Text(stringResource(R.string.family_expense_end)) }
        }
    }
    content.generationError?.let { message ->
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onRetry) { Text(stringResource(R.string.family_expense_generation_retry)) }
    }
    content.actionError?.let { message ->
        Text(message, color = MaterialTheme.colorScheme.error)
    }
    if (content.history.isNotEmpty()) {
        Text(stringResource(R.string.family_expense_history), style = MaterialTheme.typography.titleMedium)
        content.history.forEach { row ->
            Text("${row.label} · ${stringResource(cycleLabel(row.status))}")
        }
    }
    if (content.mode == RegistrationMode.ONE_PAYS_FOR_ALL) {
        PermissionBlock(content, onPermission)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionBlock(
    content: FamilyExpenseDetailContent,
    onPermission: (RecordingPermission, Set<String>) -> Unit,
) {
    var permission by remember(content.permission) { mutableStateOf(content.permission) }
    var selected by remember(content.recorders) {
        mutableStateOf(
            content.recorders
                .filter { it.selected }
                .map { it.memberId }
                .toSet(),
        )
    }
    Text(stringResource(R.string.family_expense_permission_label), style = MaterialTheme.typography.titleMedium)
    if (!content.canEditPermission) {
        Text(stringResource(permissionLabel(content.permission)))
        return
    }
    FilterChip(
        selected = permission == RecordingPermission.CREATOR_ONLY,
        onClick = { permission = RecordingPermission.CREATOR_ONLY },
        label = { Text(stringResource(R.string.family_expense_permission_creator)) },
    )
    FilterChip(
        selected = permission == RecordingPermission.ALL_MEMBERS,
        onClick = { permission = RecordingPermission.ALL_MEMBERS },
        label = { Text(stringResource(R.string.family_expense_permission_all)) },
    )
    FilterChip(
        selected = permission == RecordingPermission.SPECIFIC_MEMBERS,
        onClick = { permission = RecordingPermission.SPECIFIC_MEMBERS },
        label = { Text(stringResource(R.string.family_expense_permission_specific)) },
    )
    if (permission == RecordingPermission.SPECIFIC_MEMBERS) {
        content.recorders.forEach { member ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = member.memberId in selected,
                    onCheckedChange = {
                        selected =
                            if (member.memberId in selected) {
                                selected - member.memberId
                            } else {
                                selected + member.memberId
                            }
                    },
                )
                Text(
                    stringResource(if (member.isCurrentUser) R.string.family_you else R.string.family_participant),
                )
                Text(
                    stringResource(roleLabel(member.role)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
    TextButton(
        onClick = {
            val members = if (permission == RecordingPermission.SPECIFIC_MEMBERS) selected else emptySet()
            onPermission(permission, members)
        },
    ) {
        Text(stringResource(R.string.family_expense_save_permission))
    }
}

private fun permissionLabel(permission: RecordingPermission): Int =
    when (permission) {
        RecordingPermission.CREATOR_ONLY -> R.string.family_expense_permission_creator
        RecordingPermission.ALL_MEMBERS -> R.string.family_expense_permission_all
        RecordingPermission.SPECIFIC_MEMBERS -> R.string.family_expense_permission_specific
    }

private fun roleLabel(role: FamilyRole): Int =
    when (role) {
        FamilyRole.OWNER -> R.string.family_role_owner
        FamilyRole.ADMIN -> R.string.family_role_admin
        FamilyRole.MEMBER -> R.string.family_role_member
    }

private fun cycleLabel(status: CycleStatus): Int =
    when (status) {
        CycleStatus.OPEN -> R.string.family_cycle_open
        CycleStatus.OVERDUE -> R.string.family_cycle_overdue
        CycleStatus.PAID -> R.string.family_cycle_paid
    }
