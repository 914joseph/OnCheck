package com.oncheck.app.ui.screens.history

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseHistoryItem
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate
import com.oncheck.app.ui.common.formatMonthName
import com.oncheck.app.ui.common.formatWeekday

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onExpenseClick: (String) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchText by viewModel.searchText.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val selectedCategoryId by viewModel.selectedCategoryIdState.collectAsStateWithLifecycle()
    val hasFilters = searchText.isNotBlank() || selectedCategoryId != null

    Scaffold(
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
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            HistoryFilters(
                searchText = searchText,
                onSearchChange = viewModel::updateSearchQuery,
                onClearSearch = viewModel::clearSearch,
                categories = categories,
                selectedCategoryId = selectedCategoryId,
                onSelectCategory = viewModel::selectCategory,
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
                                    if (hasFilters) R.string.history_empty_filters else R.string.history_empty,
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.data) { item ->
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
}

@Composable
private fun HistoryFilters(
    searchText: String,
    onSearchChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    categories: List<ExpenseCategory>,
    selectedCategoryId: String?,
    onSelectCategory: (ExpenseCategory?) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = searchText,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.history_search_hint)) },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                )
            },
            trailingIcon = {
                if (searchText.isNotEmpty()) {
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
                selectedCategoryId = selectedCategoryId,
                onSelectCategory = onSelectCategory,
            )
        }
    }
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
        OutlinedButton(onClick = { expanded = true }) {
            Icon(
                Icons.Default.FilterList,
                contentDescription = null,
            )
            Spacer(Modifier.width(8.dp))
            Text(selectedCategory?.label ?: stringResource(R.string.history_filter_category))
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = null,
            )
        }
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
