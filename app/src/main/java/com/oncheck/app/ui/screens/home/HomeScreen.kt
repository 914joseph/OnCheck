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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.ui.common.UiState
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onScanReceipt: () -> Unit,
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
        topBar = { TopAppBar(title = { Text("OnCheck") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onScanReceipt) {
                Text("Escanear", modifier = Modifier.padding(horizontal = 12.dp))
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
        ) {
            when (val state = uiState) {
                UiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    Text("Total deste mês", style = MaterialTheme.typography.titleMedium)
                    Text(
                        formatCurrency(state.data.monthTotal),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(20.dp))
                    Text("Filtrar por categoria", style = MaterialTheme.typography.titleMedium)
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
                                label = { Text("Todas") },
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
                            Text("+", style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (state.data.expenses.isEmpty()) {
                        Text("Nenhuma despesa encontrada. Escaneie um recibo para começar.")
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
            title = if (categoryBeingEdited == null) "Nova Categoria" else "Editar Categoria",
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
                if (category == null) viewModel.addCategory(label)
                else viewModel.updateCategory(category.id, label)
            },
        )
    }

    categoryToDelete?.let { category ->
        val fallbackCategory = categories.firstOrNull {
            it.id == ExpenseCategory.OUTROS.id && it.id != category.id
        } ?: categories.firstOrNull { it.id != category.id }
        DeleteCategoryDialog(
            category = category,
            fallbackLabel = fallbackCategory?.label.orEmpty(),
            canDelete = categories.size > 1,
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
            title = { Text("Não foi possível atualizar as categorias") },
            text = { Text(categoryActionError.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { categoryActionError = null }) { Text("OK") }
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
                    "${expense.category.label} · ${formatDate(expense.date)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(formatCurrency(expense.amount), style = MaterialTheme.typography.titleMedium)
        }
    }
}

private fun formatCurrency(amount: Double): String =
    NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(amount)

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(timestamp))
