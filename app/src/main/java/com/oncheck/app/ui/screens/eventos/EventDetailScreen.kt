package com.oncheck.app.ui.screens.eventos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(
    onBack: () -> Unit,
    viewModel: EventDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }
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
                    if (state.data.refusesNewExpense) {
                        Text(stringResource(R.string.event_refuses_expense))
                    }
                    actionError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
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
                }
        }
    }
}

private fun EventRecurrence.labelRes(): Int =
    when (this) {
        EventRecurrence.UNICA -> R.string.event_recurrence_once
        EventRecurrence.MENSAL -> R.string.event_recurrence_monthly
        EventRecurrence.ANUAL -> R.string.event_recurrence_yearly
    }
