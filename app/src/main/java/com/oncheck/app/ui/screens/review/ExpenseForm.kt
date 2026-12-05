package com.oncheck.app.ui.screens.review

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.oncheck.app.R
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.FieldConfidence
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.QuantityFormatter
import com.oncheck.app.domain.model.ReceiptConfidence
import com.oncheck.app.ui.common.formatDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseForm(
    form: ExpenseFormState,
    categories: List<ExpenseCategory>,
    onChange: (ExpenseFormState) -> Unit,
    modifier: Modifier = Modifier,
    confidence: ReceiptConfidence? = null,
) {
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var datePickerVisible by remember { mutableStateOf(false) }

    val merchantFocusRequester = remember { FocusRequester() }
    val amountFocusRequester = remember { FocusRequester() }
    val dateFocusRequester = remember { FocusRequester() }
    val categoryFocusRequester = remember { FocusRequester() }

    val merchantIsLow = confidence?.merchantName == FieldConfidence.BAIXA
    val amountIsLow = confidence?.amount == FieldConfidence.BAIXA
    val dateIsLow = confidence?.date == FieldConfidence.BAIXA
    val categoryIsLow = confidence?.category == FieldConfidence.BAIXA
    val checkFieldMessage = stringResource(R.string.review_check_field)

    val firstLowConfidenceField =
        when {
            merchantIsLow -> merchantFocusRequester
            amountIsLow -> amountFocusRequester
            dateIsLow -> dateFocusRequester
            categoryIsLow -> categoryFocusRequester
            else -> null
        }
    LaunchedEffect(firstLowConfidenceField) {
        firstLowConfidenceField?.requestFocus()
    }

    val formattedDate = remember(form.date) { form.date.toDisplayDate() }
    val initialDateMillis = remember(form.date) { form.date.toUtcStartOfDayMillis() }
    val selectedCategoryLabel =
        categories.firstOrNull { it.id == form.category.id }?.label ?: form.category.label

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = form.merchantName,
            onValueChange = { onChange(form.copy(merchantName = it)) },
            label = { Text(stringResource(R.string.review_merchant_label)) },
            modifier = Modifier.fillMaxWidth().focusRequester(merchantFocusRequester),
            singleLine = true,
            isError = merchantIsLow,
            supportingText =
                if (merchantIsLow) {
                    { Text(checkFieldMessage) }
                } else {
                    null
                },
        )
        AmountField(
            amount = form.amount,
            label = stringResource(R.string.review_amount_label),
            isError = amountIsLow,
            supportingText =
                if (amountIsLow) {
                    { Text(checkFieldMessage) }
                } else {
                    null
                },
            focusRequester = amountFocusRequester,
            onAmountChange = { onChange(form.copy(amount = it)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box {
            OutlinedTextField(
                value = formattedDate,
                onValueChange = {},
                enabled = true,
                readOnly = true,
                label = { Text(stringResource(R.string.review_date_label)) },
                trailingIcon = {
                    Icon(Icons.Filled.DateRange, contentDescription = null)
                },
                modifier = Modifier.fillMaxWidth().focusRequester(dateFocusRequester),
                singleLine = true,
                isError = dateIsLow,
                supportingText =
                    if (dateIsLow) {
                        { Text(checkFieldMessage) }
                    } else {
                        null
                    },
            )
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .clickable { datePickerVisible = true },
            )
        }
        Box {
            OutlinedTextField(
                value = selectedCategoryLabel,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.review_category_label)) },
                trailingIcon = {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                },
                modifier = Modifier.fillMaxWidth().focusRequester(categoryFocusRequester),
                singleLine = true,
                isError = categoryIsLow,
                supportingText =
                    if (categoryIsLow) {
                        { Text(checkFieldMessage) }
                    } else {
                        null
                    },
            )
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .clickable { categoryMenuExpanded = true },
            )
            DropdownMenu(
                expanded = categoryMenuExpanded,
                onDismissRequest = { categoryMenuExpanded = false },
            ) {
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category.label) },
                        onClick = {
                            onChange(form.copy(category = category))
                            categoryMenuExpanded = false
                        },
                    )
                }
            }
        }
        OutlinedTextField(
            value = form.notes,
            onValueChange = { onChange(form.copy(notes = it)) },
            label = { Text(stringResource(R.string.review_notes_label)) },
            modifier = Modifier.fillMaxWidth(),
        )
        ItemsSection(
            items = form.items,
            onChange = { items -> onChange(form.copy(items = items)) },
        )
    }

    if (datePickerVisible) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerVisible = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            onChange(form.copy(date = millis.toIsoDate()))
                        }
                        datePickerVisible = false
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { datePickerVisible = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun ItemsSection(
    items: List<ExpenseItem>,
    onChange: (List<ExpenseItem>) -> Unit,
) {
    var itemBeingEdited by remember { mutableStateOf<ExpenseItem?>(null) }
    var showItemDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.review_items_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(
                onClick = {
                    itemBeingEdited = null
                    showItemDialog = true
                },
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.review_add_item))
            }
        }
        if (items.isEmpty()) {
            Text(
                stringResource(R.string.review_items_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            items.forEach { item ->
                ItemRow(
                    item = item,
                    onEdit = {
                        itemBeingEdited = item
                        showItemDialog = true
                    },
                    onRemove = { onChange(items.filterNot { it.id == item.id }) },
                )
            }
            HorizontalDivider()
            Text(
                stringResource(
                    R.string.review_items_sum,
                    MoneyFormatter.format(ExpenseItem.totalCents(items)),
                ),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                stringResource(R.string.review_items_sum_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    if (showItemDialog) {
        ItemEditorDialog(
            item = itemBeingEdited,
            onDismiss = { showItemDialog = false },
            onConfirm = { item ->
                onChange(
                    if (items.any { it.id == item.id }) {
                        items.map { current -> if (current.id == item.id) item else current }
                    } else {
                        items + item
                    },
                )
                showItemDialog = false
            },
        )
    }
}

@Composable
private fun ItemRow(
    item: ExpenseItem,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(
                    R.string.review_item_quantity_price,
                    QuantityFormatter.format(item.quantity),
                    MoneyFormatter.format(item.unitPriceCents),
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(
                    R.string.review_item_subtotal,
                    MoneyFormatter.format(item.subtotalCents),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        IconButton(onClick = onEdit) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = stringResource(R.string.review_item_edit),
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.review_item_remove),
            )
        }
    }
}

@Composable
private fun ItemEditorDialog(
    item: ExpenseItem?,
    onDismiss: () -> Unit,
    onConfirm: (ExpenseItem) -> Unit,
) {
    var name by remember(item) { mutableStateOf(item?.name.orEmpty()) }
    var quantityText by remember(item) { mutableStateOf(item?.quantity?.let(QuantityFormatter::format).orEmpty()) }
    var unitPriceText by
        remember(item) {
            mutableStateOf(item?.unitPriceCents?.let(MoneyFormatter::formatPlain).orEmpty())
        }

    val normalizedName = name.trim()
    val quantity = QuantityFormatter.parse(quantityText)
    val unitPriceCents = MoneyFormatter.parseToCents(unitPriceText)
    val validQuantity = quantity?.takeIf { it.signum() > 0 }
    val validUnitPrice = unitPriceCents?.takeIf { it > 0 }
    val nameIsValid = normalizedName.isNotEmpty()
    val subtotalCents =
        if (nameIsValid && validQuantity != null && validUnitPrice != null) {
            runCatching {
                ExpenseItem(
                    name = normalizedName,
                    quantity = validQuantity,
                    unitPriceCents = validUnitPrice,
                ).subtotalCents
            }.getOrNull()
        } else {
            null
        }
    val canConfirm = subtotalCents != null
    val quantityIsInvalid = quantityText.isNotBlank() && quantity == null
    val unitPriceIsInvalid = unitPriceText.isNotBlank() && unitPriceCents == null
    val unitPriceIsNotPositive = unitPriceText.isNotBlank() && unitPriceCents != null && unitPriceCents <= 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (item == null) {
                        R.string.review_item_dialog_add_title
                    } else {
                        R.string.review_item_dialog_edit_title
                    },
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.review_item_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = name.isNotEmpty() && !nameIsValid,
                    supportingText =
                        if (name.isNotEmpty() && !nameIsValid) {
                            { Text(stringResource(R.string.review_item_invalid_name)) }
                        } else {
                            null
                        },
                )
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it },
                    label = { Text(stringResource(R.string.review_item_quantity_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = quantityIsInvalid,
                    supportingText =
                        if (quantityIsInvalid) {
                            { Text(stringResource(R.string.review_item_invalid_quantity)) }
                        } else {
                            null
                        },
                )
                AmountField(
                    amount = unitPriceText,
                    label = stringResource(R.string.review_item_unit_price_label),
                    isError = unitPriceIsInvalid || unitPriceIsNotPositive,
                    supportingText =
                        if (unitPriceIsInvalid || unitPriceIsNotPositive) {
                            { Text(stringResource(R.string.review_item_invalid_unit_price)) }
                        } else {
                            null
                        },
                    focusRequester = remember { FocusRequester() },
                    onAmountChange = { unitPriceText = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                subtotalCents?.let { subtotal ->
                    Text(
                        stringResource(
                            R.string.review_item_subtotal,
                            MoneyFormatter.format(subtotal),
                        ),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (canConfirm && validQuantity != null && validUnitPrice != null) {
                        val confirmedItem =
                            item?.copy(
                                name = normalizedName,
                                quantity = validQuantity,
                                unitPriceCents = validUnitPrice,
                            ) ?: ExpenseItem(
                                name = normalizedName,
                                quantity = validQuantity,
                                unitPriceCents = validUnitPrice,
                            )
                        onConfirm(confirmedItem)
                    }
                },
                enabled = canConfirm,
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun AmountField(
    amount: String,
    label: String,
    isError: Boolean,
    supportingText: (@Composable () -> Unit)?,
    focusRequester: FocusRequester,
    onAmountChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var fieldValue by remember { mutableStateOf(TextFieldValue(amount, TextRange(amount.length))) }

    LaunchedEffect(amount) {
        if (fieldValue.text != amount) {
            fieldValue = TextFieldValue(amount, TextRange(amount.length))
        }
    }

    OutlinedTextField(
        value = fieldValue,
        onValueChange = { newValue ->
            val masked = maskEditedAmount(fieldValue.text, newValue.text)
            fieldValue = TextFieldValue(masked, TextRange(masked.length))
            if (masked != amount) onAmountChange(masked)
        },
        label = { Text(label) },
        modifier = modifier.focusRequester(focusRequester),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        isError = isError,
        supportingText = supportingText,
    )
}

/** Aplica a máscara e transforma apagar um caractere em apagar o dígito correspondente. */
private fun maskEditedAmount(
    previous: String,
    newText: String,
): String {
    if (newText.isEmpty() || newText.length >= previous.length) {
        return MoneyFormatter.maskAmountInput(newText)
    }

    val removedLength = previous.length - newText.length
    var prefixLength = 0
    while (prefixLength < newText.length && previous[prefixLength] == newText[prefixLength]) {
        prefixLength++
    }
    val suffixLength = newText.length - prefixLength
    if (!previous.regionMatches(previous.length - suffixLength, newText, prefixLength, suffixLength)) {
        return MoneyFormatter.maskAmountInput(newText)
    }

    val removedDigits =
        previous
            .substring(prefixLength, prefixLength + removedLength)
            .filter(Char::isDigit)
    if (removedDigits.isEmpty()) return MoneyFormatter.maskAmountInput(newText)

    val previousCents = previous.filter(Char::isDigit).toLongOrNull() ?: 0L
    if (previousCents == 0L) return ""

    val digitsBefore = previous.take(prefixLength).count(Char::isDigit)
    val remainingDigits =
        previous
            .filter(Char::isDigit)
            .removeRange(digitsBefore, digitsBefore + removedDigits.length)
    return MoneyFormatter.maskAmountInput(remainingDigits)
}

private fun String.toDisplayDate(): String =
    runCatching {
        formatDate(
            LocalDate
                .parse(this)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli(),
        )
    }.getOrDefault(this)

private fun String.toUtcStartOfDayMillis(): Long? =
    runCatching {
        LocalDate
            .parse(this)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
    }.getOrNull()

private fun Long.toIsoDate(): String =
    Instant
        .ofEpochMilli(this)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toString()
