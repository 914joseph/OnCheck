package com.oncheck.app.ui.screens.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.ui.common.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewExpenseScreen(
    initialReceipt: ExtractedReceiptData?,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: ReviewExpenseViewModel = hiltViewModel(),
) {
    val form by viewModel.formState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var categoryMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(initialReceipt) {
        viewModel.initialize(initialReceipt)
    }
    LaunchedEffect(uiState) {
        if ((uiState as? UiState.Success)?.data == true) onSaved()
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.review_title)) }) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = form.merchantName,
                onValueChange = { viewModel.updateForm(form.copy(merchantName = it)) },
                label = { Text(stringResource(R.string.review_merchant_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = form.amount,
                onValueChange = { viewModel.updateForm(form.copy(amount = it)) },
                label = { Text(stringResource(R.string.review_amount_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = form.date,
                onValueChange = { viewModel.updateForm(form.copy(date = it)) },
                label = { Text(stringResource(R.string.review_date_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Column {
                Text(stringResource(R.string.review_category_label), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = { categoryMenuExpanded = true }) {
                    Text(categories.firstOrNull { it.id == form.category.id }?.label ?: form.category.label)
                }
                DropdownMenu(
                    expanded = categoryMenuExpanded,
                    onDismissRequest = { categoryMenuExpanded = false },
                ) {
                    categories.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(category.label) },
                            onClick = {
                                viewModel.updateForm(form.copy(category = category))
                                categoryMenuExpanded = false
                            },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = form.notes,
                onValueChange = { viewModel.updateForm(form.copy(notes = it)) },
                label = { Text(stringResource(R.string.review_notes_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            when (val state = uiState) {
                is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                UiState.Loading -> CircularProgressIndicator()
                is UiState.Success -> Unit
            }
            Button(
                onClick = viewModel::saveExpense,
                modifier = Modifier.fillMaxWidth(),
                enabled = uiState != UiState.Loading,
            ) {
                Text(stringResource(R.string.review_confirm))
            }
            TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_cancel))
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
