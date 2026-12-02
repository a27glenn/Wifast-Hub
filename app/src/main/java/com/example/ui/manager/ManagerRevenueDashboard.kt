package com.example.ui.manager

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ProductOrder
import com.example.model.RepairJob
import com.example.util.CurrencyFormatter
import com.example.util.RevenueAnalyticsHelper
import com.example.util.RevenueBucket
import com.example.util.RevenuePeriod

@Composable
fun ManagerRevenueDashboard(
    jobs: List<RepairJob>,
    orders: List<ProductOrder>,
    modifier: Modifier = Modifier
) {
    var selectedPeriod by remember { mutableStateOf(RevenuePeriod.DAILY) }
    val summary = remember(jobs, orders, selectedPeriod) {
        RevenueAnalyticsHelper.buildSummary(
            jobs = jobs,
            orders = orders,
            period = selectedPeriod
        )
    }
    var selectedBucketIndex by remember(selectedPeriod, summary.buckets.size) {
        mutableIntStateOf((summary.buckets.size - 1).coerceAtLeast(0))
    }
    val selectedBucket: RevenueBucket? = summary.buckets.getOrNull(selectedBucketIndex)

    val repairColor = MaterialTheme.colorScheme.primary
    val deliveryColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val selectedHighlight = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("manager_revenue_dashboard"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Assessment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Revenue Analytics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Completed repairs & delivered marketplace orders",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RevenuePeriod.entries.forEach { period ->
                        FilterChip(
                            selected = selectedPeriod == period,
                            onClick = { selectedPeriod = period },
                            label = { Text(period.label) },
                            modifier = Modifier.testTag("revenue_period_${period.name.lowercase()}")
                        )
                    }
                }

                // KPI Summary Cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RevenueKpiTile(
                        title = "Total Revenue",
                        amount = CurrencyFormatter.formatCentavos(summary.grandTotalCentavos),
                        subtitle = "${summary.totalCompletedRepairs + summary.totalDeliveredOrders} txns",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    RevenueKpiTile(
                        title = "Completed Repairs",
                        amount = CurrencyFormatter.formatCentavos(summary.totalRepairCentavos),
                        subtitle = "${summary.totalCompletedRepairs} jobs",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    RevenueKpiTile(
                        title = "Deliveries",
                        amount = CurrencyFormatter.formatCentavos(summary.totalDeliveryCentavos),
                        subtitle = "${summary.totalDeliveredOrders} orders",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Legend
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = repairColor, label = "Completed Repairs")
                    LegendDot(color = deliveryColor, label = "Product Deliveries")
                }

                // Native Jetpack Compose Canvas Grouped Bar Chart
                val maxBucketValue = remember(summary.buckets) {
                    summary.buckets.maxOfOrNull { maxOf(it.repairCentavos, it.deliveryCentavos) }
                        ?.coerceAtLeast(100L) ?: 100L
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("revenue_bar_chart_canvas")
                        ) {
                            val buckets = summary.buckets
                            if (buckets.isEmpty()) return@Canvas
                            val horizontalGridLines = 4
                            for (line in 0..horizontalGridLines) {
                                val y = size.height * (line.toFloat() / horizontalGridLines.toFloat())
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            val groupWidth = size.width / buckets.size.toFloat()
                            val barWidth = (groupWidth * 0.28f).coerceIn(6.dp.toPx(), 24.dp.toPx())
                            val gap = (barWidth * 0.28f).coerceAtLeast(3.dp.toPx())

                            buckets.forEachIndexed { idx, bucket ->
                                val groupLeft = idx * groupWidth
                                if (idx == selectedBucketIndex) {
                                    drawRoundRect(
                                        color = selectedHighlight,
                                        topLeft = Offset(groupLeft + 2.dp.toPx(), 0f),
                                        size = Size(groupWidth - 4.dp.toPx(), size.height),
                                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                    )
                                }
                                val centerX = groupLeft + groupWidth / 2f
                                val repairHeight = if (bucket.repairCentavos > 0L) {
                                    ((bucket.repairCentavos.toFloat() / maxBucketValue.toFloat()) * (size.height - 12.dp.toPx()))
                                        .coerceAtLeast(6.dp.toPx())
                                } else 0f
                                val deliveryHeight = if (bucket.deliveryCentavos > 0L) {
                                    ((bucket.deliveryCentavos.toFloat() / maxBucketValue.toFloat()) * (size.height - 12.dp.toPx()))
                                        .coerceAtLeast(6.dp.toPx())
                                } else 0f

                                if (repairHeight > 0f) {
                                    drawRoundRect(
                                        color = repairColor,
                                        topLeft = Offset(centerX - gap / 2f - barWidth, size.height - repairHeight),
                                        size = Size(barWidth, repairHeight),
                                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                    )
                                }
                                if (deliveryHeight > 0f) {
                                    drawRoundRect(
                                        color = deliveryColor,
                                        topLeft = Offset(centerX + gap / 2f, size.height - deliveryHeight),
                                        size = Size(barWidth, deliveryHeight),
                                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // Interactive period bucket selector labels under each bar group
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        summary.buckets.forEachIndexed { idx, bucket ->
                            val isSelected = idx == selectedBucketIndex
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clickable { selectedBucketIndex = idx }
                                    .testTag("revenue_bucket_tab_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = bucket.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Selected bucket detail card
                if (selectedBucket != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${selectedPeriod.label} Breakdown • ${selectedBucket.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = CurrencyFormatter.formatCentavos(selectedBucket.totalCentavos),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Build,
                                        contentDescription = null,
                                        tint = repairColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Repairs (${selectedBucket.completedRepairCount})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Text(
                                    text = CurrencyFormatter.formatCentavos(selectedBucket.repairCentavos),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalShipping,
                                        contentDescription = null,
                                        tint = deliveryColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Deliveries (${selectedBucket.deliveredOrderCount})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Text(
                                    text = CurrencyFormatter.formatCentavos(selectedBucket.deliveryCentavos),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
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
private fun RevenueKpiTile(
    title: String,
    amount: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = amount,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.8f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color = color, shape = CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
