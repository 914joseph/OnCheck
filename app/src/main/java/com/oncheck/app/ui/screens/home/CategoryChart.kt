package com.oncheck.app.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oncheck.app.R
import com.oncheck.app.domain.model.CategoryTotal
import com.oncheck.app.domain.model.MoneyFormatter
import com.oncheck.app.ui.common.formatPercent

private val chartPalette =
    listOf(
        Color(0xFF4F7CAC),
        Color(0xFF2A9D8F),
        Color(0xFFE9C46A),
        Color(0xFFE76F51),
        Color(0xFF9B5DE5),
        Color(0xFF43AA8B),
    )

@Composable
fun CategoryChart(
    totals: List<CategoryTotal>,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                stringResource(R.string.home_chart_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.size(8.dp))
            if (totals.isEmpty()) {
                Text(
                    stringResource(R.string.home_chart_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DonutChart(totals)
                    Spacer(Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        totals.forEachIndexed { index, total ->
                            LegendRow(
                                total = total,
                                color = chartPalette[index % chartPalette.size],
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DonutChart(totals: List<CategoryTotal>) {
    val descriptionItems =
        totals.joinToString(", ") { total ->
            "${total.category.label}: ${formatPercent(total.percentage)}"
        }
    val description = stringResource(R.string.home_chart_description, descriptionItems)

    Canvas(
        modifier =
            Modifier
                .size(128.dp)
                .semantics { contentDescription = description },
    ) {
        val strokeWidth = 24.dp.toPx()
        var startAngle = -90f
        totals.forEachIndexed { index, total ->
            val sweepAngle = (total.percentage * 360.0).toFloat()
            drawArc(
                color = chartPalette[index % chartPalette.size],
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                style = Stroke(width = strokeWidth),
            )
            startAngle += sweepAngle
        }
    }
}

@Composable
private fun LegendRow(
    total: CategoryTotal,
    color: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(10.dp)
                    .background(color, CircleShape),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = total.category.label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                MoneyFormatter.format(total.amountCents),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                formatPercent(total.percentage),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
