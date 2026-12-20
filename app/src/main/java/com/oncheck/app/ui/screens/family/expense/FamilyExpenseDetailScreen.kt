package com.oncheck.app.ui.screens.family.expense

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.AlertDialog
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
import com.oncheck.app.domain.model.MoneyFormatter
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

private fun cycleLabel(status: CycleStatus): Int =
    when (status) {
        CycleStatus.OPEN -> R.string.family_cycle_open
        CycleStatus.OVERDUE -> R.string.family_cycle_overdue
        CycleStatus.PAID -> R.string.family_cycle_paid
    }
