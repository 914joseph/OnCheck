package com.oncheck.app.ui.screens.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.oncheck.app.domain.model.CategoryRules
import com.oncheck.app.domain.model.ExpenseCategory

@Composable
fun CategoryManagerDialog(
    categories: List<ExpenseCategory>,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (ExpenseCategory) -> Unit,
    onDelete: (ExpenseCategory) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.category_manager_title)) },
        text = {
            Column {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(categories, key = ExpenseCategory::id) { category ->
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(category.label)
                                    if (category.isDefault) {
                                        Text(
                                            stringResource(R.string.category_default_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { onEdit(category) },
                                    enabled = CategoryRules.canEdit(category),
                                ) { Text(stringResource(R.string.action_edit)) }
                                TextButton(onClick = { onDelete(category) }) {
                                    Text(stringResource(R.string.action_delete))
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.category_new))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

@Composable
fun CategoryEditorDialog(
    title: String,
    initialName: String,
    errorMessage: String?,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onNameChanged: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(40)
                    onNameChanged()
                },
                label = { Text(stringResource(R.string.category_name_label)) },
                singleLine = true,
                isError = errorMessage != null,
                supportingText =
                    errorMessage?.let { message ->
                        { Text(message, color = MaterialTheme.colorScheme.error) }
                    },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = enabled,
            ) { Text(stringResource(R.string.action_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = enabled) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun DeleteCategoryDialog(
    category: ExpenseCategory,
    fallbackLabel: String,
    canDelete: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.category_delete_title)) },
        text = {
            Text(
                if (canDelete) {
                    stringResource(R.string.category_delete_message, category.label, fallbackLabel)
                } else {
                    stringResource(R.string.category_delete_last_error)
                },
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = canDelete && enabled,
            ) { Text(stringResource(R.string.action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = enabled) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
