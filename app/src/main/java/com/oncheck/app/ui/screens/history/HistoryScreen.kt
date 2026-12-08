package com.oncheck.app.ui.screens.history

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseCsvExporter
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseHistoryItem
import com.oncheck.app.domain.model.ExpensePeriod
import com.oncheck.app.domain.model.ExpenseSort
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate
import com.oncheck.app.ui.common.formatMonthName
import com.oncheck.app.ui.common.formatWeekday
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onExpenseClick: (String) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val exportSuccessMessage = stringResource(R.string.history_export_success)
    var showPeriodDialog by rememberSaveable { mutableStateOf(false) }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) {
                viewModel.exportCsv(uri.toString())
            }
        }

    LaunchedEffect(exportState) {
        when (val state = exportState) {
            is UiState.Success -> {
                snackbarHostState.showSnackbar(exportSuccessMessage)
                viewModel.consumeExportState()
            }
            is UiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.consumeExportState()
            }
            else -> Unit
        }
    }

    val hasExpenses =
        (uiState as? UiState.Success)
            ?.data
            ?.any { it is ExpenseHistoryItem.ExpenseItem } == true
    val isExporting = exportState == UiState.Loading

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = { Text(stringResource(R.string.history_title)) },
                actions = {
                    IconButton(
                        onClick = { exportLauncher.launch(ExpenseCsvExporter.defaultFileName()) },
                        enabled = hasExpenses && !isExporting,
                    ) {
                        Icon(
                            Icons.Default.FileDownload,
                            contentDescription = stringResource(R.string.history_export_csv),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            HistoryFilters(
                filterState = filterState,
                categories = categories,
                onSearchChange = viewModel::updateSearchQuery,
                onClearSearch = viewModel::clearSearch,
                onSelectCategory = viewModel::selectCategory,
                onOpenPeriod = { showPeriodDialog = true },
                onSelectSort = viewModel::setSort,
            )
            ActiveFilterChips(
                filterState = filterState,
                categories = categories,
                onRemoveSearch = viewModel::clearSearch,
                onRemoveCategory = { viewModel.selectCategory(null) },
                onRemovePeriod = viewModel::clearPeriod,
                onClearAll = viewModel::clearAllFilters,
            )
            when (val state = uiState) {
                UiState.Loading ->
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                is UiState.Error ->
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                    }
                is UiState.Success ->
                    if (state.data.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f).padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(
                                    if (filterState.hasActiveFilters) {
                                        R.string.history_empty_filters
                                    } else {
                                        R.string.history_empty
                                    },
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    } else {
                        val keyedItems = remember(state.data) { state.data.withStableKeys() }
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            state = listState,
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(keyedItems, key = { it.key }) { keyedItem ->
                                val item = keyedItem.item
                                when (item) {
                                    is ExpenseHistoryItem.MonthHeader ->
                                        SectionHeader(
                                            text =
                                                stringResource(
                                                    R.string.history_month_header,
                                                    formatMonthName(item.month),
                                                    item.month.year.toString(),
                                                ),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            lineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                            lineThickness = 4.dp,
                                            modifier = Modifier.padding(top = 16.dp),
                                        )
                                    is ExpenseHistoryItem.WeekHeader ->
                                        Text(
                                            stringResource(R.string.history_week_header, item.number),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    is ExpenseHistoryItem.DayHeader ->
                                        SectionHeader(
                                            text =
                                                stringResource(
                                                    R.string.history_day_header,
                                                    formatWeekday(item.date),
                                                    formatDate(item.date),
                                                ),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineColor = MaterialTheme.colorScheme.outlineVariant,
                                        )
                                    is ExpenseHistoryItem.ExpenseItem ->
                                        HistoryExpenseRow(
                                            expense = item.expense,
                                            onClick = { onExpenseClick(item.expense.id) },
                                        )
                                }
                            }
                        }
                    }
            }
        }
    }

    if (showPeriodDialog) {
        PeriodFilterDialog(
            current = filterState.period,
            onDismiss = { showPeriodDialog = false },
            onApplyMonth = { month ->
                viewModel.selectMonth(month)
                showPeriodDialog = false
            },
            onApplyRange = { start, end ->
                viewModel.selectDateRange(start, end)
                showPeriodDialog = false
            },
        )
    }
}

@Composable
private fun HistoryFilters(
    filterState: ExpenseFilter,
    categories: List<ExpenseCategory>,
    onSearchChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectCategory: (ExpenseCategory?) -> Unit,
    onOpenPeriod: () -> Unit,
    onSelectSort: (ExpenseSort) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = filterState.query,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    stringResource(R.string.history_search_hint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                )
            },
            trailingIcon = {
                if (filterState.query.isNotEmpty()) {
                    IconButton(onClick = onClearSearch) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.history_search_clear),
                        )
                    }
                }
            },
            singleLine = true,
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryFilterButton(
                categories = categories,
                selectedCategoryId = filterState.categoryId,
                onSelectCategory = onSelectCategory,
            )
            PeriodFilterButton(
                period = filterState.period,
                onClick = onOpenPeriod,
            )
            SortFilterButton(
                selectedSort = filterState.sort,
                onSelectSort = onSelectSort,
            )
        }
    }
}

@Composable
private fun ActiveFilterChips(
    filterState: ExpenseFilter,
    categories: List<ExpenseCategory>,
    onRemoveSearch: () -> Unit,
    onRemoveCategory: () -> Unit,
    onRemovePeriod: () -> Unit,
    onClearAll: () -> Unit,
) {
    if (!filterState.hasActiveFilters) return

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val query = filterState.normalizedQuery
        if (query.isNotEmpty()) {
            RemovableFilterChip(
                label = stringResource(R.string.history_filter_search_chip, query),
                onRemove = onRemoveSearch,
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
        val selectedCategory = categories.firstOrNull { it.id == filterState.categoryId }
        if (selectedCategory != null) {
            RemovableFilterChip(
                label = stringResource(R.string.history_filter_category_chip, selectedCategory.label),
                onRemove = onRemoveCategory,
            )
        }
        filterState.period?.let { period ->
            RemovableFilterChip(
                label = periodLabel(period, R.string.history_filter_month_chip),
                onRemove = onRemovePeriod,
            )
        }
        TextButton(onClick = onClearAll) {
            Text(stringResource(R.string.history_filter_clear_all))
        }
    }
}

@Composable
private fun RemovableFilterChip(
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = {
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingIcon = {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.history_filter_remove),
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun CategoryFilterButton(
    categories: List<ExpenseCategory>,
    selectedCategoryId: String?,
    onSelectCategory: (ExpenseCategory?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedCategory = categories.firstOrNull { it.id == selectedCategoryId }

    Box {
        HistoryFilterDropdownButton(
            icon = Icons.Default.FilterList,
            iconContentDescription = null,
            label = selectedCategory?.label ?: stringResource(R.string.history_filter_category),
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.history_filter_category_all)) },
                onClick = {
                    expanded = false
                    onSelectCategory(null)
                },
                leadingIcon = {
                    if (selectedCategoryId == null) {
                        Icon(Icons.Default.Check, contentDescription = null)
                    }
                },
            )
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.label) },
                    onClick = {
                        expanded = false
                        onSelectCategory(category)
                    },
                    leadingIcon = {
                        if (category.id == selectedCategoryId) {
                            Icon(Icons.Default.Check, contentDescription = null)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun PeriodFilterButton(
    period: ExpensePeriod?,
    onClick: () -> Unit,
) {
    HistoryFilterDropdownButton(
        icon = Icons.Default.DateRange,
        iconContentDescription = null,
        label = period?.let { periodLabel(it) } ?: stringResource(R.string.history_filter_period),
        onClick = onClick,
    )
}

@Composable
private fun SortFilterButton(
    selectedSort: ExpenseSort,
    onSelectSort: (ExpenseSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        HistoryFilterDropdownButton(
            icon = Icons.AutoMirrored.Filled.Sort,
            iconContentDescription = stringResource(R.string.history_filter_sort),
            label = sortLabel(selectedSort),
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            ExpenseSort.entries.forEach { sort ->
                DropdownMenuItem(
                    text = { Text(sortLabel(sort)) },
                    onClick = {
                        expanded = false
                        onSelectSort(sort)
                    },
                    leadingIcon = {
                        if (sort == selectedSort) {
                            Icon(Icons.Default.Check, contentDescription = null)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun HistoryFilterDropdownButton(
    icon: ImageVector,
    iconContentDescription: String?,
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(icon, contentDescription = iconContentDescription)
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
}

@Composable
private fun sortLabel(sort: ExpenseSort): String =
    stringResource(
        when (sort) {
            ExpenseSort.DATE_DESC -> R.string.history_sort_date
            ExpenseSort.AMOUNT_DESC -> R.string.history_sort_amount
        },
    )

@Composable
private fun periodLabel(
    period: ExpensePeriod,
    @StringRes monthStringRes: Int = R.string.history_month_header,
): String =
    when (period) {
        is ExpensePeriod.Month ->
            stringResource(
                monthStringRes,
                formatMonthName(period.month),
                period.month.year.toString(),
            )
        is ExpensePeriod.DateRange ->
            stringResource(
                R.string.history_filter_range_chip,
                formatDate(period.start),
                formatDate(period.end),
            )
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodFilterDialog(
    current: ExpensePeriod?,
    onDismiss: () -> Unit,
    onApplyMonth: (YearMonth) -> Unit,
    onApplyRange: (LocalDate, LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    var mode by rememberSaveable {
        mutableStateOf(if (current is ExpensePeriod.DateRange) PeriodMode.RANGE else PeriodMode.MONTH)
    }
    var selectedMonth by rememberSaveable {
        mutableStateOf((current as? ExpensePeriod.Month)?.month ?: YearMonth.now())
    }
    var rangeStart by rememberSaveable {
        mutableStateOf((current as? ExpensePeriod.DateRange)?.start ?: today.withDayOfMonth(1))
    }
    var rangeEnd by rememberSaveable {
        mutableStateOf((current as? ExpensePeriod.DateRange)?.end ?: today)
    }
    var dateField by rememberSaveable { mutableStateOf<DateField?>(null) }
    val invalidRange = rangeEnd.isBefore(rangeStart)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.history_period_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == PeriodMode.MONTH,
                        onClick = { mode = PeriodMode.MONTH },
                        label = { Text(stringResource(R.string.history_period_mode_month)) },
                    )
                    FilterChip(
                        selected = mode == PeriodMode.RANGE,
                        onClick = { mode = PeriodMode.RANGE },
                        label = { Text(stringResource(R.string.history_period_mode_range)) },
                    )
                }
                if (mode == PeriodMode.MONTH) {
                    MonthPicker(
                        selectedMonth = selectedMonth,
                        onPreviousYear = { selectedMonth = selectedMonth.minusYears(1) },
                        onNextYear = {
                            val todayMonth = YearMonth.now()
                            if (selectedMonth.year < todayMonth.year) {
                                val nextYear = selectedMonth.plusYears(1)
                                selectedMonth = if (nextYear > todayMonth) todayMonth else nextYear
                            }
                        },
                        onSelectMonth = { selectedMonth = it },
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateFieldButton(
                            label = stringResource(R.string.history_period_start),
                            date = rangeStart,
                            modifier = Modifier.weight(1f),
                            onClick = { dateField = DateField.START },
                        )
                        DateFieldButton(
                            label = stringResource(R.string.history_period_end),
                            date = rangeEnd,
                            modifier = Modifier.weight(1f),
                            onClick = { dateField = DateField.END },
                        )
                    }
                    if (invalidRange) {
                        Text(
                            stringResource(R.string.history_period_invalid_range),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (mode == PeriodMode.MONTH) {
                        onApplyMonth(selectedMonth)
                    } else {
                        onApplyRange(rangeStart, rangeEnd)
                    }
                },
                enabled = mode == PeriodMode.MONTH || !invalidRange,
            ) {
                Text(stringResource(R.string.history_period_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

    dateField?.let { field ->
        ExpenseDatePickerDialog(
            initialDate = if (field == DateField.START) rangeStart else rangeEnd,
            onDismiss = { dateField = null },
            onConfirm = { date ->
                if (field == DateField.START) {
                    rangeStart = date
                } else {
                    rangeEnd = date
                }
                dateField = null
            },
        )
    }
}

@Composable
private fun MonthPicker(
    selectedMonth: YearMonth,
    onPreviousYear: () -> Unit,
    onNextYear: () -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
) {
    val todayMonth = YearMonth.now()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onPreviousYear) {
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = stringResource(R.string.history_period_year_previous),
                )
            }
            Text(
                selectedMonth.year.toString(),
                style = MaterialTheme.typography.titleMedium,
            )
            IconButton(
                onClick = onNextYear,
                enabled = selectedMonth.year < todayMonth.year,
            ) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = stringResource(R.string.history_period_year_next),
                )
            }
        }
        for (row in 0 until 6) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (column in 0 until 2) {
                    val month = YearMonth.of(selectedMonth.year, row * 2 + column + 1)
                    FilterChip(
                        selected = month == selectedMonth,
                        onClick = { onSelectMonth(month) },
                        enabled = month <= todayMonth,
                        label = {
                            Text(
                                formatMonthName(month),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DateFieldButton(
    label: String,
    date: LocalDate,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(formatDate(date))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val datePickerState =
        rememberDatePickerState(
            initialSelectedDateMillis =
                initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        onConfirm(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
                enabled = datePickerState.selectedDateMillis != null,
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

@Composable
private fun SectionHeader(
    text: String,
    style: TextStyle,
    color: Color,
    lineColor: Color,
    modifier: Modifier = Modifier,
    lineThickness: Dp = 1.dp,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = style, color = color)
        HorizontalDivider(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            thickness = lineThickness,
            color = lineColor,
        )
    }
}

@Composable
private fun HistoryExpenseRow(
    expense: Expense,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(expense.merchantName, style = MaterialTheme.typography.titleMedium)
                Text(
                    expense.category.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                MoneyFormatter.format(expense.amountCents),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

private enum class PeriodMode {
    MONTH,
    RANGE,
}

private enum class DateField {
    START,
    END,
}

private data class KeyedHistoryItem(
    val key: String,
    val item: ExpenseHistoryItem,
)

private fun List<ExpenseHistoryItem>.withStableKeys(): List<KeyedHistoryItem> {
    var month: YearMonth? = null
    return map { item ->
        val key =
            when (item) {
                is ExpenseHistoryItem.MonthHeader -> {
                    month = item.month
                    "month-${item.month}"
                }
                is ExpenseHistoryItem.WeekHeader -> "week-$month-${item.number}"
                is ExpenseHistoryItem.DayHeader -> "day-${item.date}"
                is ExpenseHistoryItem.ExpenseItem -> "expense-${item.expense.id}"
            }
        KeyedHistoryItem(key, item)
    }
}
