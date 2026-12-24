package com.oncheck.app.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.CategoryRules
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseSource
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.MonthSummary
import com.oncheck.app.domain.model.SyncPhase
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.ui.common.TopBarActions
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate
import com.oncheck.app.ui.common.formatMonthName
import com.oncheck.app.ui.common.formatPercent
import com.oncheck.app.ui.common.toAccountMessageRes
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddManually: () -> Unit,
    onEvents: () -> Unit,
    onHistory: () -> Unit,
    onTrash: () -> Unit,
    unreadNotifications: Int,
    onNotifications: () -> Unit,
    onExpenseClick: (String) -> Unit,
    deletedExpenseId: String?,
    onUndoConsumed: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sync by viewModel.syncStatus.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val selectedCategoryId by viewModel.selectedCategoryIdState.collectAsStateWithLifecycle()
    val categoryMutationState by viewModel.categoryMutationState.collectAsStateWithLifecycle()
    val monthlyLimitMutationState by viewModel.monthlyLimitMutationState.collectAsStateWithLifecycle()
    val undoDeleteState by viewModel.undoDeleteState.collectAsStateWithLifecycle()
    val selectedExpenseIds by viewModel.selectedExpenseIds.collectAsStateWithLifecycle()
    val batchDeleteState by viewModel.batchDeleteState.collectAsStateWithLifecycle()
    val batchRestoreError by viewModel.batchRestoreError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val deletedMessage = stringResource(R.string.expense_deleted)
    val undoLabel = stringResource(R.string.expense_undo)
    val selectionMode = selectedExpenseIds.isNotEmpty()
    val batchDeletedCount = (batchDeleteState as? UiState.Success)?.data?.size ?: 0
    val batchDeletedMessage =
        pluralStringResource(R.plurals.home_expenses_deleted, batchDeletedCount, batchDeletedCount)
    var lastHandledDeletedExpenseId by rememberSaveable { mutableStateOf<String?>(null) }
    var showDeleteSelectedDialog by rememberSaveable { mutableStateOf(false) }
    var showCategoryManager by remember { mutableStateOf(false) }
    var showCategoryEditor by remember { mutableStateOf(false) }
    var categoryBeingEdited by remember { mutableStateOf<ExpenseCategory?>(null) }
    var categoryToDelete by remember { mutableStateOf<ExpenseCategory?>(null) }
    var categoryActionError by remember { mutableStateOf<String?>(null) }
    var showMonthlyLimitEditor by remember { mutableStateOf(false) }
    var monthlyLimitBeingEdited by remember { mutableStateOf<MonthlyLimitRow?>(null) }
    var monthlyLimitToDelete by remember { mutableStateOf<MonthlyLimitRow?>(null) }
    var monthlyLimitActionError by remember { mutableStateOf<String?>(null) }

    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        onDispose {
            if (activity?.isChangingConfigurations != true) {
                viewModel.clearSelection()
                viewModel.consumeBatchDeleteState()
                viewModel.consumeBatchRestoreError()
            }
        }
    }

    BackHandler(enabled = selectionMode) {
        viewModel.clearSelection()
    }

    LaunchedEffect(selectionMode) {
        if (!selectionMode) showDeleteSelectedDialog = false
    }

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

    LaunchedEffect(monthlyLimitMutationState) {
        when (val state = monthlyLimitMutationState) {
            is UiState.Success -> {
                showMonthlyLimitEditor = false
                monthlyLimitBeingEdited = null
                monthlyLimitToDelete = null
                monthlyLimitActionError = null
                viewModel.consumeMonthlyLimitMutationState()
            }
            is UiState.Error -> {
                monthlyLimitActionError = state.message
                viewModel.consumeMonthlyLimitMutationState()
            }
            else -> Unit
        }
    }

    val actionInProgress =
        categoryMutationState == UiState.Loading || monthlyLimitMutationState == UiState.Loading
    LaunchedEffect(deletedExpenseId) {
        val id = deletedExpenseId
        if (id == null) {
            lastHandledDeletedExpenseId = null
            return@LaunchedEffect
        }
        if (lastHandledDeletedExpenseId == id) {
            onUndoConsumed()
            return@LaunchedEffect
        }
        lastHandledDeletedExpenseId = id
        val result =
            snackbarHostState.showSnackbar(
                message = deletedMessage,
                actionLabel = undoLabel,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(id)
        onUndoConsumed()
    }

    LaunchedEffect(undoDeleteState) {
        if (undoDeleteState is UiState.Success) viewModel.consumeUndoDeleteState()
    }

    LaunchedEffect(batchDeleteState) {
        when (val state = batchDeleteState) {
            is UiState.Success -> {
                showDeleteSelectedDialog = false
                val result =
                    snackbarHostState.showSnackbar(
                        message = batchDeletedMessage,
                        actionLabel = undoLabel,
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                if (result == SnackbarResult.ActionPerformed) viewModel.restoreDeletedExpenses(state.data)
                viewModel.consumeBatchDeleteState()
            }
            is UiState.Error -> showDeleteSelectedDialog = false
            else -> Unit
        }
    }

    Scaffold(
        // O Scaffold principal já aplica os insets do sistema; repeti-los aqui desalinharia os FABs.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 72.dp),
            )
        },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    TopBarActions(
                        unreadNotifications = unreadNotifications,
                        onTrash = onTrash,
                        onHistory = onHistory,
                        onNotifications = onNotifications,
                    )
                },
            )
        },
        floatingActionButton = {
            if (selectionMode) {
                FloatingActionButton(
                    onClick = { showDeleteSelectedDialog = true },
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.home_delete_selected),
                    )
                }
            }
        },
        floatingActionButtonPosition = FabPosition.End,
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = sync.running && sync.signedIn,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            ) {
                if (sync.phase != SyncPhase.HIDDEN) {
                    SyncStatusBanner(
                        phase = sync.phase,
                        failure = sync.failure,
                        onRetry = viewModel::refresh,
                    )
                }
                when (val state = uiState) {
                    UiState.Loading ->
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                    is UiState.Success -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item {
                                MonthSummaryCard(
                                    summary = state.data.summary,
                                    canGoNextMonth = state.data.canGoNextMonth,
                                    onPreviousMonth = viewModel::previousMonth,
                                    onNextMonth = viewModel::nextMonth,
                                )
                            }
                            item {
                                CategoryChart(totals = state.data.categoryTotals)
                            }
                            item {
                                MonthlyLimitsSection(
                                    limits = state.data.monthlyLimits,
                                    warnings = state.data.monthlyLimitWarnings,
                                    enabled = !actionInProgress && !selectionMode,
                                    onDefine = {
                                        monthlyLimitBeingEdited = null
                                        monthlyLimitActionError = null
                                        showMonthlyLimitEditor = true
                                    },
                                    onEdit = { row ->
                                        monthlyLimitBeingEdited = row
                                        monthlyLimitActionError = null
                                        showMonthlyLimitEditor = true
                                    },
                                    onRemove = { row ->
                                        monthlyLimitActionError = null
                                        monthlyLimitToDelete = row
                                    },
                                )
                            }
                            item {
                                OutlinedButton(
                                    onClick = onAddManually,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.home_add_manually))
                                }
                            }
                            item {
                                OutlinedButton(
                                    onClick = onEvents,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.home_events))
                                }
                            }
                            item {
                                Column {
                                    Text(
                                        stringResource(R.string.home_filter_by_category),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Spacer(Modifier.height(4.dp))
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
                                }
                            }
                            if (selectionMode) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(onClick = viewModel::selectAll) {
                                            Text(stringResource(R.string.action_select_all))
                                        }
                                    }
                                }
                            }
                            if (state.data.expenses.isEmpty()) {
                                item {
                                    Text(
                                        stringResource(
                                            if (state.data.hasMonthExpenses) {
                                                R.string.home_empty_category
                                            } else {
                                                R.string.home_empty_month
                                            },
                                        ),
                                    )
                                }
                            } else {
                                items(state.data.expenses, key = Expense::id) { expense ->
                                    ExpenseRow(
                                        expense = expense,
                                        selectionMode = selectionMode,
                                        selected = expense.id in selectedExpenseIds,
                                        onClick = {
                                            if (selectionMode) {
                                                viewModel.toggleSelection(expense.id)
                                            } else {
                                                onExpenseClick(expense.id)
                                            }
                                        },
                                        onLongClick = { viewModel.toggleSelection(expense.id) },
                                        onToggleSelection = { viewModel.toggleSelection(expense.id) },
                                    )
                                }
                            }
                            item { Spacer(Modifier.height(72.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showMonthlyLimitEditor) {
        val editing = monthlyLimitBeingEdited
        val availableCategories =
            if (editing == null) {
                val limitedIds =
                    (uiState as? UiState.Success)
                        ?.data
                        ?.monthlyLimits
                        ?.map { it.category.id }
                        .orEmpty()
                categories.filterNot { it.id in limitedIds }
            } else {
                categories.filter { it.id == editing.category.id }.ifEmpty { listOf(editing.category) }
            }
        MonthlyLimitEditorDialog(
            categories = availableCategories.ifEmpty { categories },
            initialCategoryId = editing?.category?.id,
            initialAmountCents = editing?.amountCents,
            categoryLocked = editing != null,
            errorMessage = monthlyLimitActionError,
            enabled = !actionInProgress,
            onDismiss = {
                showMonthlyLimitEditor = false
                monthlyLimitBeingEdited = null
                monthlyLimitActionError = null
            },
            onConfirm = { categoryId, amount ->
                monthlyLimitActionError = null
                viewModel.saveMonthlyLimit(categoryId, amount, editing?.id)
            },
        )
    }

    monthlyLimitToDelete?.let { row ->
        DeleteMonthlyLimitDialog(
            categoryLabel = row.category.label,
            enabled = !actionInProgress,
            onDismiss = {
                monthlyLimitToDelete = null
                monthlyLimitActionError = null
            },
            onConfirm = {
                monthlyLimitActionError = null
                viewModel.deleteMonthlyLimit(row.id)
            },
        )
    }

    if (monthlyLimitActionError != null && !showMonthlyLimitEditor) {
        AlertDialog(
            onDismissRequest = { monthlyLimitActionError = null },
            title = { Text(stringResource(R.string.home_monthly_limit_error_title)) },
            text = { Text(monthlyLimitActionError.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { monthlyLimitActionError = null }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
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

    if (showDeleteSelectedDialog && selectionMode) {
        val count = selectedExpenseIds.size
        AlertDialog(
            onDismissRequest = {
                if (batchDeleteState != UiState.Loading) showDeleteSelectedDialog = false
            },
            title = { Text(stringResource(R.string.home_delete_selected_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.home_delete_selected_message,
                        count,
                        count,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::deleteSelectedExpenses,
                    enabled = batchDeleteState != UiState.Loading,
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteSelectedDialog = false },
                    enabled = batchDeleteState != UiState.Loading,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    (batchDeleteState as? UiState.Error)?.let { state ->
        AlertDialog(
            onDismissRequest = viewModel::consumeBatchDeleteState,
            title = { Text(stringResource(R.string.home_delete_selected_error_title)) },
            text = { Text(state.message) },
            confirmButton = {
                TextButton(onClick = viewModel::consumeBatchDeleteState) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }

    batchRestoreError?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::consumeBatchRestoreError,
            title = { Text(stringResource(R.string.home_restore_selected_error_title)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::consumeBatchRestoreError) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }

    (undoDeleteState as? UiState.Error)?.let { state ->
        AlertDialog(
            onDismissRequest = viewModel::consumeUndoDeleteState,
            title = { Text(stringResource(R.string.expense_restore_error_title)) },
            text = { Text(state.message) },
            confirmButton = {
                TextButton(onClick = viewModel::consumeUndoDeleteState) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

@Composable
private fun MonthSummaryCard(
    summary: MonthSummary,
    canGoNextMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(
                        Icons.Default.ChevronLeft,
                        contentDescription = stringResource(R.string.home_previous_month),
                    )
                }
                Text(
                    text =
                        stringResource(
                            R.string.home_month_header,
                            formatMonthName(summary.month),
                            summary.month.year.toString(),
                        ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                IconButton(
                    onClick = onNextMonth,
                    enabled = canGoNextMonth,
                ) {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = stringResource(R.string.home_next_month),
                    )
                }
            }
            Text(
                stringResource(R.string.home_month_total),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                MoneyFormatter.format(summary.totalCents),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                comparisonText(summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun comparisonText(summary: MonthSummary): String {
    val previousMonthName = formatMonthName(summary.month.minusMonths(1), capitalized = false)
    return when {
        summary.previousMonthTotalCents == 0L && summary.totalCents == 0L ->
            stringResource(R.string.home_compare_empty)
        summary.previousMonthTotalCents == 0L ->
            stringResource(R.string.home_compare_no_previous, previousMonthName)
        summary.differenceCents > 0L ->
            stringResource(
                R.string.home_compare_more,
                MoneyFormatter.format(summary.differenceCents),
                previousMonthName,
                formatPercent(summary.changePercent ?: 0.0),
            )
        summary.differenceCents < 0L ->
            stringResource(
                R.string.home_compare_less,
                MoneyFormatter.format(-summary.differenceCents),
                previousMonthName,
                formatPercent(abs(summary.changePercent ?: 0.0)),
            )
        else ->
            stringResource(R.string.home_compare_same, previousMonthName)
    }
}

@Composable
private fun ExpenseRow(
    expense: Expense,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelection: () -> Unit,
) {
    val selectionDescription = stringResource(R.string.home_select_expense, expense.merchantName)
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelection() },
                    modifier =
                        Modifier
                            .padding(end = 4.dp)
                            .semantics { contentDescription = selectionDescription },
                )
            }
            Icon(
                imageVector =
                    if (expense.source == ExpenseSource.SCANNED) {
                        Icons.AutoMirrored.Filled.ReceiptLong
                    } else {
                        Icons.Default.Edit
                    },
                contentDescription =
                    stringResource(
                        if (expense.source == ExpenseSource.SCANNED) {
                            R.string.expense_source_scanned
                        } else {
                            R.string.expense_source_manual
                        },
                    ),
                modifier = Modifier.padding(end = 12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

@Composable
private fun SyncStatusBanner(
    phase: SyncPhase,
    failure: RemoteError?,
    onRetry: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = syncStatusText(phase, failure),
            style = MaterialTheme.typography.bodyMedium,
            color =
                if (phase == SyncPhase.ERROR) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        if (phase == SyncPhase.ERROR) {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.sync_retry))
            }
        }
    }
}

@Composable
private fun syncStatusText(
    phase: SyncPhase,
    failure: RemoteError?,
): String =
    when (phase) {
        SyncPhase.HIDDEN -> ""
        SyncPhase.NEVER -> stringResource(R.string.profile_sync_never)
        SyncPhase.SYNCING -> stringResource(R.string.sync_status_syncing)
        SyncPhase.SYNCED -> stringResource(R.string.sync_status_synced)
        SyncPhase.PENDING -> stringResource(R.string.sync_status_pending)
        SyncPhase.ERROR ->
            stringResource(
                R.string.sync_status_error,
                stringResource(
                    failure?.let { RemoteException(it).toAccountMessageRes() } ?: R.string.profile_error_generic,
                ),
            )
    }
