package com.oncheck.app.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
                    modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            is UiState.Success ->
                if (state.data.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.history_empty),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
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
