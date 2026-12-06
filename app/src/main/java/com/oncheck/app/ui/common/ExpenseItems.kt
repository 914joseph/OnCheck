package com.oncheck.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oncheck.app.R
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.domain.model.QuantityFormatter

/** Nome, quantidade × valor unitário e subtotal de um item. */
@Composable
fun ExpenseItemTexts(
    item: ExpenseItem,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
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
}

/** Soma dos itens e o aviso de que ela é só referência para o total da nota. */
@Composable
fun ExpenseItemsTotal(items: List<ExpenseItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

/** Lista só para leitura dos itens de uma despesa. Chame só com a lista não vazia. */
@Composable
fun ExpenseItemsSection(items: List<ExpenseItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.review_items_title),
            style = MaterialTheme.typography.titleMedium,
        )
        items.forEach { item -> ExpenseItemTexts(item) }
        ExpenseItemsTotal(items)
    }
}
