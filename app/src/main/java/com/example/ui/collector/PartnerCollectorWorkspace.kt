package com.example.ui.collector

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastEmerald
import com.example.util.CommissionCalculator
import com.example.util.CurrencyFormatter
import com.example.util.LocalAppStrings

@Composable
fun PartnerCollectorWorkspace(
    partners: List<PisoWifiPartner>,
    collections: List<PartnerCollectionRecord>,
    myCollectorRecord: PartnerCollector?,
    currentUserName: String,
    currentUserEmail: String,
    isBusy: Boolean,
    onSubmitCollectionReport: (
        partner: PisoWifiPartner,
        scheduleRecord: PartnerCollectionRecord?,
        scheduledDateMillis: Long,
        collectedDateMillis: Long,
        grossSalesCentavos: Long,
        billsCentavos: Long,
        sharePercentOverride: Double?,
        notes: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val activeEmail = remember(currentUserEmail, myCollectorRecord) {
        currentUserEmail.ifBlank { myCollectorRecord?.resolvedEmail.orEmpty() }.trim().lowercase()
    }
    val scheduledList = remember(collections, activeEmail) {
        collections.filter { rec ->
            rec.status.equals("SCHEDULED", ignoreCase = true) &&
                (activeEmail.isBlank() || rec.collectorEmail.isBlank() || rec.collectorEmail.equals(activeEmail, ignoreCase = true))
        }.sortedBy { it.scheduledDateMillis }
    }
    val collectedList = remember(collections, activeEmail) {
        collections.filter { rec ->
            rec.status.equals("COLLECTED", ignoreCase = true) &&
                (activeEmail.isBlank() || rec.collectorEmail.isBlank() || rec.collectorEmail.equals(activeEmail, ignoreCase = true))
        }.sortedByDescending { maxOf(it.collectedDateMillis, it.scheduledDateMillis) }
    }
    val collectorTotalGrossC = remember(collectedList) {
        collectedList.sumOf { it.grossSalesCentavos.coerceAtLeast(0L) }
    }
    val collectorTotalSharedC = remember(collectedList) {
        collectedList.sumOf { it.customerShareCentavos.coerceAtLeast(0L) }
    }

    var selectedSchedule by remember { mutableStateOf<PartnerCollectionRecord?>(null) }
    var selectedPartnerId by remember(partners) { mutableStateOf(partners.firstOrNull()?.id.orEmpty()) }
    val selectedPartner = remember(partners, selectedPartnerId, selectedSchedule) {
        val fromSchedule = selectedSchedule?.partnerId?.let { id -> partners.firstOrNull { it.id == id } }
        fromSchedule ?: partners.firstOrNull { it.id == selectedPartnerId } ?: partners.firstOrNull()
    }

    var scheduledDateInput by remember { mutableStateOf(PisoWifiPartnerHelper.formatDateIso(System.currentTimeMillis())) }
    var collectedDateInput by remember { mutableStateOf(PisoWifiPartnerHelper.formatDateIso(System.currentTimeMillis())) }
    var grossInput by remember { mutableStateOf("") }
    var billsInput by remember { mutableStateOf("0") }
    var shareInput by remember(selectedPartner?.id) {
        mutableStateOf((selectedPartner?.sharePercent ?: 60.0).toInt().toString())
    }
    var notesInput by remember { mutableStateOf("") }

    val grossC = CommissionCalculator.parsePesosToCentavos(grossInput)
    val billsC = CommissionCalculator.parsePesosToCentavos(billsInput).coerceAtLeast(0L)
    val sharePct = shareInput.toDoubleOrNull()?.coerceIn(5.0, 95.0) ?: (selectedPartner?.sharePercent ?: 60.0)
    val breakdown = PisoWifiPartnerHelper.computeCollectionBreakdown(grossC, billsC, sharePct)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("partner_collector_workspace"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PisoWiFi Coin Collector Staff",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${myCollectorRecord?.displayName?.ifBlank { currentUserName } ?: currentUserName} • " +
                                    if (myCollectorRecord != null) "Slot ${myCollectorRecord.slotNumber}" else "Collector Workspace",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val mgrLabel = myCollectorRecord?.managerName?.ifBlank { myCollectorRecord.managerEmail }.orEmpty()
                            if (mgrLabel.isNotBlank()) {
                                Text(
                                    text = "Partner Manager: $mgrLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        GenericStatusBadge(
                            label = if (myCollectorRecord?.isActive != false) "ACTIVE" else "SUSPENDED",
                            tone = if (myCollectorRecord?.isActive != false) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatMetricCard(
                            title = "Scheduled",
                            value = scheduledList.size.toString(),
                            icon = Icons.Filled.Schedule,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            title = "Submitted",
                            value = collectedList.size.toString(),
                            icon = Icons.Filled.CheckCircle,
                            accentColor = WiFastEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Assigned Collection Schedules (${scheduledList.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (scheduledList.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No pending coin collection schedules",
                    subtitle = "Scheduled collections from your Partner Manager will appear here. You can also submit an ad-hoc collection report below."
                )
            }
        } else {
            items(scheduledList, key = { it.id }) { rec ->
                val isSelected = selectedSchedule?.id == rec.id
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.testTag("collector_schedule_card_${rec.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${rec.partnerName.ifBlank { rec.partnerCode }} (${rec.partnerCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${rec.cityArea} • Scheduled: ${PisoWifiPartnerHelper.formatShortDate(rec.scheduledDateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GenericStatusBadge(label = "SCHEDULED", tone = BadgeTone.WARNING)
                        }
                        if (rec.notes.isNotBlank()) {
                            Text(
                                text = rec.notes,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                selectedSchedule = rec
                                selectedPartnerId = rec.partnerId
                                scheduledDateInput = PisoWifiPartnerHelper.formatDateIso(rec.scheduledDateMillis)
                                collectedDateInput = PisoWifiPartnerHelper.formatDateIso(System.currentTimeMillis())
                                val matchedPartner = partners.firstOrNull { it.id == rec.partnerId }
                                if (matchedPartner != null) {
                                    shareInput = matchedPartner.sharePercent.toInt().toString()
                                }
                                if (rec.notes.isNotBlank() && notesInput.isBlank()) {
                                    notesInput = rec.notes
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("collector_pick_schedule_${rec.id}")
                        ) {
                            Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isSelected) "Selected for Collection Report" else "Collect Coins & Report")
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder(),
                modifier = Modifier.testTag("collector_report_form_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedSchedule != null) {
                                "Submit Scheduled Collection Report"
                            } else {
                                "Submit Coin Collection Report"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (selectedSchedule != null) {
                            TextButton(onClick = { selectedSchedule = null }) {
                                Text("Clear Schedule")
                            }
                        }
                    }

                    if (partners.isEmpty()) {
                        Text(
                            text = "No PisoWiFi partners available yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text("PisoWiFi Partner *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            partners.forEach { p ->
                                FilterChip(
                                    selected = selectedPartner?.id == p.id,
                                    onClick = {
                                        selectedSchedule = null
                                        selectedPartnerId = p.id
                                        shareInput = p.sharePercent.toInt().toString()
                                    },
                                    label = { Text("${p.customerName.ifBlank { p.partnerCode }} (${p.partnerCode})") }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = scheduledDateInput,
                            onValueChange = { scheduledDateInput = it },
                            label = { Text("Scheduled Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("collector_scheduled_date_input")
                        )
                        OutlinedTextField(
                            value = collectedDateInput,
                            onValueChange = { collectedDateInput = it },
                            label = { Text("Collection Date (YYYY-MM-DD) *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("collector_collected_date_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = grossInput,
                            onValueChange = { grossInput = it },
                            label = { Text("Gross Sales (PHP) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("collector_gross_input")
                        )
                        OutlinedTextField(
                            value = billsInput,
                            onValueChange = { billsInput = it },
                            label = { Text("Bills Deducted (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("collector_bills_input")
                        )
                    }

                    OutlinedTextField(
                        value = shareInput,
                        onValueChange = { shareInput = it },
                        label = { Text("Partner Share %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("collector_share_percent_input")
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Net Collectible: ${CurrencyFormatter.formatCentavos(breakdown.netCollectibleCentavos)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                            )
                            Text(
                                text = "Customer Partner Share (${sharePct.toInt()}%): ${CurrencyFormatter.formatCentavos(breakdown.customerShareCentavos)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = WiFastEmerald
                            )
                            Text(
                                text = "Company Share: ${CurrencyFormatter.formatCentavos(breakdown.companyShareCentavos)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Coin Breakdown & Remarks") },
                        placeholder = { Text("e.g., 1-peso/5-peso/10-peso coins verified") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("collector_notes_input")
                    )

                    Button(
                        onClick = {
                            val targetPartner = selectedPartner ?: return@Button
                            val schedMs = PisoWifiPartnerHelper.parseDateIsoToMillis(scheduledDateInput)
                            val colMs = PisoWifiPartnerHelper.parseDateIsoToMillis(collectedDateInput)
                            onSubmitCollectionReport(
                                targetPartner,
                                selectedSchedule,
                                schedMs,
                                colMs,
                                grossC,
                                billsC,
                                sharePct,
                                notesInput.trim()
                            )
                            selectedSchedule = null
                            grossInput = ""
                            billsInput = "0"
                            notesInput = ""
                        },
                        enabled = !isBusy && selectedPartner != null && grossC > 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("collector_submit_report_button")
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Submit Collection Report to Manager & History")
                    }
                }
            }
        }

        item {
            Text(
                text = "${strings.collectorHistoryTitle} (${collectedList.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collector_history_totals"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMetricCard(
                    title = strings.totalGrossAmountLabel,
                    value = CurrencyFormatter.formatCentavos(collectorTotalGrossC),
                    icon = Icons.Filled.Payments,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    title = strings.totalAmountSharedLabel,
                    value = CurrencyFormatter.formatCentavos(collectorTotalSharedC),
                    icon = Icons.Filled.Savings,
                    accentColor = WiFastEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (collectedList.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No submitted collection reports yet",
                    subtitle = "Reports submitted here are recorded to the Partner Manager and Customer Partner history."
                )
            }
        } else {
            items(collectedList, key = { it.id }) { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${rec.partnerName.ifBlank { rec.partnerCode }} (${rec.partnerCode})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            GenericStatusBadge(label = "COLLECTED", tone = BadgeTone.SUCCESS)
                        }
                        Text(
                            text = "Collected: ${PisoWifiPartnerHelper.formatShortDate(rec.collectedDateMillis)} • Scheduled: ${PisoWifiPartnerHelper.formatShortDate(rec.scheduledDateMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${strings.grossAmountField}: ${CurrencyFormatter.formatCentavos(rec.grossSalesCentavos)} • ${strings.billsField}: ${CurrencyFormatter.formatCentavos(rec.billsCentavos)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                            )
                            Text(
                                text = "${strings.amountSharedField} (${rec.sharePercent.toInt()}%): ${CurrencyFormatter.formatCentavos(rec.customerShareCentavos)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = WiFastEmerald
                            )
                        }
                        if (rec.notes.isNotBlank()) {
                            Text(
                                text = rec.notes,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
