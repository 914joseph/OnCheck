package com.oncheck.app.ui.screens.family.expense

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.screens.auth.SubmitButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyExpensePayScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: FamilyExpensePayViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val content = (uiState as? UiState.Success)?.data
    var confirm by rememberSaveable { mutableStateOf(false) }
    var navigated by rememberSaveable { mutableStateOf(false) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) viewModel.onReceipt(uri.toString())
        }
    LaunchedEffect(content?.completed) {
        if (content?.completed == true && !navigated) {
            navigated = true
            onSaved()
        }
    }
    if (confirm && content != null) {
        AlertDialog(
            onDismissRequest = { if (!content.isSubmitting) confirm = false },
            title = { Text(stringResource(R.string.family_expense_pay_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        if (content.mode == RegistrationMode.EACH_PAYS_OWN) {
                            R.string.family_expense_pay_confirm_own
                        } else {
                            R.string.family_expense_pay_confirm
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = false
                        viewModel.confirm()
                    },
                    enabled = !content.isSubmitting,
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }, enabled = !content.isSubmitting) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.family_expense_pay_title)) },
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
                    Text(content.title, style = MaterialTheme.typography.titleLarge)
                    Text(MoneyFormatter.format(content.amountCents))
                    if (content.mode == RegistrationMode.EACH_PAYS_OWN) {
                        Text(stringResource(R.string.family_expense_own_share))
                    } else {
                        Text(
                            stringResource(R.string.family_expense_payer),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        content.participants.forEach { participant ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = participant.memberId == content.payerMemberId,
                                    onClick = { viewModel.onPayer(participant.memberId) },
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
                        }
                    }
                    Text(stringResource(R.string.family_expense_receipt))
                    TextButton(
                        onClick = {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = !content.isSubmitting,
                    ) {
                        Text(stringResource(R.string.family_expense_receipt_add))
                    }
                    if (content.receiptUri != null) {
                        TextButton(
                            onClick = { viewModel.onReceipt(null) },
                            enabled = !content.isSubmitting,
                        ) {
                            Text(stringResource(R.string.family_expense_receipt_remove))
                        }
                    }
                    content.errorMessage?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                    }
                    SubmitButton(
                        text = stringResource(R.string.family_expense_pay),
                        isSubmitting = content.isSubmitting,
                        enabled = true,
                        onClick = { confirm = true },
                    )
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
}
