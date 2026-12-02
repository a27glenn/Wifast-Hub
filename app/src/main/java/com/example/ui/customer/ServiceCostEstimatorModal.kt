package com.example.ui.customer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.CurrencyFormatter
import com.example.util.ServiceCostEstimator
import com.example.util.ServiceEstimate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceCostEstimatorModal(
    initialCategory: String = "",
    onDismiss: () -> Unit,
    onApplyEstimate: (ServiceEstimate) -> Unit
) {
    val catalogs = ServiceCostEstimator.DEVICE_CATALOG
    val initialDevice = remember(initialCategory) {
        catalogs.firstOrNull { it.repairCategory.equals(initialCategory, ignoreCase = true) }?.deviceType
            ?: catalogs.first().deviceType
    }
    var selectedDevice by remember { mutableStateOf(initialDevice) }
    val issues = remember(selectedDevice) { ServiceCostEstimator.issuesForDevice(selectedDevice) }
    var selectedIssue by remember(selectedDevice) { mutableStateOf(issues.first().issueTitle) }
    val estimate = remember(selectedDevice, selectedIssue) {
        ServiceCostEstimator.estimateFor(selectedDevice, selectedIssue)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("service_cost_estimator_dialog"),
        icon = {
            Icon(
                Icons.Rounded.Calculate,
                contentDescription = "Service Cost Estimator",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                "Repair Cost Estimator",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Select your device type and issue to preview standard Philippines technician rates before booking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    "1. Device / Equipment Type",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    catalogs.forEach { cat ->
                        val tag = cat.deviceType.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                        FilterChip(
                            selected = selectedDevice == cat.deviceType,
                            onClick = { selectedDevice = cat.deviceType },
                            label = { Text(cat.deviceType, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("estimator_device_$tag")
                        )
                    }
                }

                Text(
                    "2. Common Issue",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    issues.forEachIndexed { idx, opt ->
                        val selected = selectedIssue == opt.issueTitle
                        Surface(
                            onClick = { selectedIssue = opt.issueTitle },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            border = if (selected) {
                                ButtonDefaults.outlinedButtonBorder(enabled = true)
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("estimator_issue_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = null
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        opt.issueTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        opt.descriptionHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("estimator_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Estimated Total Cost",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            estimate.formattedTotalRange(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("estimator_total_range")
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        EstimateBreakdownRow("Labor Estimate", estimate.formattedLaborRange())
                        EstimateBreakdownRow("Parts Estimate", estimate.formattedPartsRange())
                        EstimateBreakdownRow(
                            "Standard Travel",
                            CurrencyFormatter.formatCentavos(estimate.standardTravelCentavos)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                "Turnaround: ${estimate.turnaround}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            estimate.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApplyEstimate(estimate) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("apply_cost_estimate_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Use in Booking")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun EstimateBreakdownRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}
