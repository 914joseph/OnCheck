package com.oncheck.app.ui.screens.review

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import com.oncheck.app.domain.model.FieldConfidence
import com.oncheck.app.domain.model.MoneyFormatter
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
private fun AmountField(
    amount: String,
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
        label = { Text(stringResource(R.string.review_amount_label)) },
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
