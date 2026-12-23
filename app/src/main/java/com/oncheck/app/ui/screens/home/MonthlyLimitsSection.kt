package com.oncheck.app.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oncheck.app.R
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.MonthlyLimitWarning

@Composable
fun MonthlyLimitsSection(
    limits: List<MonthlyLimitRow>,
    warnings: List<MonthlyLimitWarning>,
    enabled: Boolean,
    onDefine: () -> Unit,
    onEdit: (MonthlyLimitRow) -> Unit,
    onRemove: (MonthlyLimitRow) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.home_monthly_limits_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (limits.isEmpty()) {
                Text(
                    stringResource(R.string.home_monthly_limits_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                limits.forEach { row ->
                    MonthlyLimitRowItem(
                        row = row,
                        enabled = enabled,
                        onEdit = { onEdit(row) },
                        onRemove = { onRemove(row) },
                    )
                }
            }
            warnings.forEach { warning ->
                val label =
                    limits.firstOrNull { it.category.id == warning.categoryId }?.category?.label
                        ?: warning.categoryId
                Text(
                    stringResource(
                        R.string.home_monthly_limit_exceeded,
                        label,
                        MoneyFormatter.format(warning.overageCents),
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            OutlinedButton(
                onClick = onDefine,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.home_monthly_limit_define))
            }
        }
    }
}

@Composable
private fun MonthlyLimitRowItem(
    row: MonthlyLimitRow,
    enabled: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .clickable(enabled = enabled, onClick = onEdit),
        ) {
            Text(row.category.label, style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(
                    R.string.home_monthly_limit_progress,
                    MoneyFormatter.format(row.spentCents),
                    MoneyFormatter.format(row.amountCents),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onRemove, enabled = enabled) {
            Text(stringResource(R.string.home_monthly_limit_remove))
        }
    }
}

@Composable
fun MonthlyLimitEditorDialog(
    categories: List<ExpenseCategory>,
    initialCategoryId: String?,
    initialAmountCents: Long?,
    categoryLocked: Boolean,
    errorMessage: String?,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (categoryId: String, amount: String) -> Unit,
) {
    var selectedCategoryId by remember(initialCategoryId) {
        mutableStateOf(initialCategoryId ?: categories.firstOrNull()?.id)
    }
    var amount by remember(initialAmountCents) {
        mutableStateOf(initialAmountCents?.let(MoneyFormatter::formatPlain).orEmpty())
    }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    val selectedLabel =
        categories.firstOrNull { it.id == selectedCategoryId }?.label
            ?: stringResource(R.string.event_category_missing)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (categoryLocked) {
                        R.string.home_monthly_limit_edit_title
                    } else {
                        R.string.home_monthly_limit_define_title
                    },
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.home_monthly_limit_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedLabel,
                        onValueChange = {},
                        readOnly = true,
                        enabled = enabled && !categoryLocked,
                        label = { Text(stringResource(R.string.event_category_label)) },
                        trailingIcon = {
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Box(
                        modifier =
                            Modifier
                                .matchParentSize()
                                .clickable(enabled = enabled && !categoryLocked) {
                                    categoryMenuExpanded = true
                                },
                    )
                    DropdownMenu(
                        expanded = categoryMenuExpanded,
                        onDismissRequest = { categoryMenuExpanded = false },
                    ) {
                        categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category.label) },
                                onClick = {
                                    selectedCategoryId = category.id
                                    categoryMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = MoneyFormatter.maskAmountInput(it) },
                    enabled = enabled,
                    label = { Text(stringResource(R.string.home_monthly_limit_amount_label)) },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText =
                        errorMessage?.let { message ->
                            { Text(message, color = MaterialTheme.colorScheme.error) }
                        },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val categoryId = selectedCategoryId ?: return@TextButton
                    onConfirm(categoryId, amount)
                },
                enabled = enabled && selectedCategoryId != null,
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = enabled) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun DeleteMonthlyLimitDialog(
    categoryLabel: String,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_monthly_limit_delete_title)) },
        text = { Text(stringResource(R.string.home_monthly_limit_delete_message, categoryLabel)) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = enabled) {
                Text(stringResource(R.string.home_monthly_limit_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = enabled) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
