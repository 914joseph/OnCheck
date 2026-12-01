package com.oncheck.app.ui.screens.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.CategoryRules
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.common.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddManually: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val selectedCategoryId by viewModel.selectedCategoryIdState.collectAsStateWithLifecycle()
    val categoryMutationState by viewModel.categoryMutationState.collectAsStateWithLifecycle()
    var showCategoryManager by remember { mutableStateOf(false) }
    var showCategoryEditor by remember { mutableStateOf(false) }
    var categoryBeingEdited by remember { mutableStateOf<ExpenseCategory?>(null) }
    var categoryToDelete by remember { mutableStateOf<ExpenseCategory?>(null) }
    var categoryActionError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(categoryMutationState) {
        when (val state = categoryMutationState) {
            is UiState.Success -> {
                showCategoryEditor = false
                categoryToDelete = null
                categoryActionError = null
                viewModel.consumeCategoryMutationState()
            }
            is UiState.Error -> {
                categoryActionError = state.message
                viewModel.consumeCategoryMutationState()
            }
            else -> Unit
        }
    }

    val actionInProgress = categoryMutationState == UiState.Loading

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
        ) {
            when (val state = uiState) {
                UiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    Text(stringResource(R.string.home_month_total), style = MaterialTheme.typography.titleMedium)
                    Text(
                        MoneyFormatter.format(state.data.monthTotal),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedButton(
                        onClick = onAddManually,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.home_add_manually))
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(stringResource(R.string.home_filter_by_category), style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = selectedCategoryId == null,
                                onClick = { viewModel.filterBy(null) },
                                label = { Text(stringResource(R.string.home_filter_all)) },
                            )
                            categories.forEach { category ->
                                FilterChip(
                                    selected = selectedCategoryId == category.id,
                                    onClick = { viewModel.filterBy(category) },
                                    label = { Text(category.label) },
                                )
                            }
                        }
                        IconButton(
                            onClick = { showCategoryManager = true },
                            enabled = !actionInProgress,
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = stringResource(R.string.category_add),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (state.data.expenses.isEmpty()) {
                        Text(stringResource(R.string.home_empty_list))
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.data.expenses, key = Expense::id) { expense ->
                                ExpenseRow(expense)
                            }
                            item { Spacer(Modifier.height(72.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showCategoryManager) {
        CategoryManagerDialog(
            categories = categories,
            onDismiss = { showCategoryManager = false },
            onAdd = {
                categoryBeingEdited = null
                categoryActionError = null
                showCategoryEditor = true
            },
            onEdit = { category ->
                categoryBeingEdited = category
                categoryActionError = null
                showCategoryEditor = true
            },
            onDelete = { category ->
                categoryActionError = null
                categoryToDelete = category
            },
        )
    }

    if (showCategoryEditor) {
        CategoryEditorDialog(
            title =
                stringResource(
                    if (categoryBeingEdited == null) {
                        R.string.category_editor_new_title
                    } else {
                        R.string.category_editor_edit_title
                    },
                ),
            initialName = categoryBeingEdited?.label.orEmpty(),
            errorMessage = categoryActionError,
            enabled = !actionInProgress,
            onDismiss = {
                showCategoryEditor = false
                categoryActionError = null
            },
            onNameChanged = { categoryActionError = null },
            onConfirm = { label ->
                categoryActionError = null
                val category = categoryBeingEdited
                if (category == null) {
                    viewModel.addCategory(label)
                } else {
                    viewModel.updateCategory(category.id, label)
                }
            },
        )
    }

    categoryToDelete?.let { category ->
        DeleteCategoryDialog(
            category = category,
            fallbackLabel = CategoryRules.fallbackCategory(categories, category.id)?.label.orEmpty(),
            canDelete = CategoryRules.canDelete(categories, category.id),
            enabled = !actionInProgress,
            onDismiss = {
                categoryToDelete = null
                categoryActionError = null
            },
            onConfirm = {
                categoryActionError = null
                viewModel.deleteCategory(category.id)
            },
        )
    }

    if (categoryActionError != null && !showCategoryEditor) {
        AlertDialog(
            onDismissRequest = { categoryActionError = null },
            title = { Text(stringResource(R.string.category_action_error_title)) },
            text = { Text(categoryActionError.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { categoryActionError = null }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

@Composable
private fun ExpenseRow(expense: Expense) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(expense.merchantName, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.expense_subtitle, expense.category.label, formatDate(expense.date)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                MoneyFormatter.format(expense.amountCents),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(timestamp))
