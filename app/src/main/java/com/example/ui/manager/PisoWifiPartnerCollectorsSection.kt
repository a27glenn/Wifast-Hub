package com.example.ui.manager

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastEmerald
import com.example.ui.theme.WiFastRose
import com.example.util.CurrencyFormatter

@Composable
fun PartnerCollectorsAndCollectionsTab(
    partners: List<PisoWifiPartner>,
    collectors: List<PartnerCollector>,
    collections: List<PartnerCollectionRecord>,
    partnerDepartments: List<PartnerDepartment>,
    currentManagerEmail: String,
    myManagerRecord: ManagerRecord?,
    isBusy: Boolean,
    onSaveCollector: (
        collectorEmail: String,
        displayName: String,
        phone: String,
        slotNumber: Int,
        departmentId: String,
        status: String,
        notes: String
    ) -> Unit,
    onDeleteCollector: (PartnerCollector) -> Unit,
    onScheduleCollection: (
        partner: PisoWifiPartner,
        collector: PartnerCollector,
        scheduledDateMillis: Long,
        notes: String
    ) -> Unit,
    modifier: Modifier = Modifier,
    isAdmin: Boolean = false,
    onAdminReviewCollector: (PartnerCollector, String) -> Unit = { _, _ -> }
) {
    val activeMgrEmail = remember(currentManagerEmail, myManagerRecord) {
        currentManagerEmail.ifBlank { myManagerRecord?.email.orEmpty() }.trim().lowercase()
    }
    val scopedCollectors = remember(collectors, activeMgrEmail) {
        if (activeMgrEmail.isBlank()) collectors
        else collectors.filter { it.managerEmail.equals(activeMgrEmail, ignoreCase = true) }
    }
    val myCollectors = remember(collectors, scopedCollectors, isAdmin) {
        if (isAdmin && scopedCollectors.isEmpty()) collectors else scopedCollectors
    }
    val usedSlots = remember(scopedCollectors) { scopedCollectors.map { it.slotNumber.toInt() }.toSet() }
    val hasOpenSlot = scopedCollectors.size < PisoWifiPartnerHelper.MAX_COLLECTORS_PER_PARTNER_MANAGER

    var showCollectorDialog by remember { mutableStateOf(false) }
    var editingCollector by remember { mutableStateOf<PartnerCollector?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var collectionStatusFilter by remember { mutableStateOf("ALL") }

    val filteredCollections = remember(collections, collectionStatusFilter) {
        collections.filter { rec ->
            collectionStatusFilter == "ALL" || rec.status.equals(collectionStatusFilter, ignoreCase = true)
        }
    }
    val scheduledCount = remember(collections) { collections.count { it.status.equals("SCHEDULED", ignoreCase = true) } }
    val collectedCount = remember(collections) { collections.count { it.status.equals("COLLECTED", ignoreCase = true) } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("partner_mgr_collectors_list"),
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dedicated Collectors (${scopedCollectors.size}/${PisoWifiPartnerHelper.MAX_COLLECTORS_PER_PARTNER_MANAGER})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isAdmin) {
                                    "Create or approve up to 2 dedicated collectors per Partner Manager to collect coins and submit Gross Sales, Bills & Customer Share."
                                } else {
                                    "Hire up to 2 staff collectors (new hires start PENDING for Admin approval) to collect coins and submit Gross Sales, Bills & Customer Share."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GenericStatusBadge(
                            label = if (hasOpenSlot) "SLOT OPEN" else "2/2 FULL",
                            tone = if (hasOpenSlot) BadgeTone.SUCCESS else BadgeTone.INFO
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                editingCollector = null
                                showCollectorDialog = true
                            },
                            enabled = !isBusy && hasOpenSlot,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("partner_mgr_add_collector_button")
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (hasOpenSlot) {
                                    if (isAdmin) "Add Collector" else "Hire Collector"
                                } else {
                                    "Max 2 Full"
                                }
                            )
                        }
                        FilledTonalButton(
                            onClick = { showScheduleDialog = true },
                            enabled = !isBusy && partners.isNotEmpty() && myCollectors.any { it.isActive },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("partner_mgr_schedule_collection_button")
                        ) {
                            Icon(Icons.Filled.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Schedule Date")
                        }
                    }
                }
            }
        }

        if (myCollectors.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No dedicated collectors hired yet",
                    subtitle = "Tap Hire Collector to submit up to 2 collection staff for Admin approval."
                )
            }
        } else {
            items(myCollectors, key = { it.id }) { col ->
                val badgeTone = when {
                    col.isActive -> BadgeTone.SUCCESS
                    col.isPending -> BadgeTone.WARNING
                    else -> BadgeTone.DANGER
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.testTag("partner_collector_card_${col.slotNumber}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Slot ${col.slotNumber}: ${col.displayName.ifBlank { col.resolvedEmail }}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = col.resolvedEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (col.phone.isNotBlank()) {
                                    Text(
                                        text = "Phone: ${col.phone}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            GenericStatusBadge(
                                label = col.status,
                                tone = badgeTone
                            )
                        }
                        if (col.isPending) {
                            Text(
                                text = "Awaiting Admin approval before this collector can access collection tasks.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WiFastAmber
                            )
                        } else if (col.isRejected) {
                            Text(
                                text = "Rejected by Admin. You may update details and resubmit or remove.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WiFastRose
                            )
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isAdmin && !col.isActive) {
                                Button(
                                    onClick = { onAdminReviewCollector(col, "ACTIVE") },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("partner_mgr_approve_collector_${col.id}")
                                ) {
                                    Text("Approve")
                                }
                            }
                            if (isAdmin && col.isPending) {
                                OutlinedButton(
                                    onClick = { onAdminReviewCollector(col, "REJECTED") },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("partner_mgr_reject_collector_${col.id}")
                                ) {
                                    Text("Reject", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (!isAdmin && (col.isRejected || col.status.equals("SUSPENDED", ignoreCase = true))) {
                                FilledTonalButton(
                                    onClick = {
                                        onSaveCollector(
                                            col.resolvedEmail,
                                            col.displayName,
                                            col.phone,
                                            col.slotNumber.toInt().coerceIn(1, 2),
                                            col.departmentId,
                                            "PENDING",
                                            col.notes
                                        )
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("partner_mgr_resubmit_collector_${col.id}")
                                ) {
                                    Text("Resubmit")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    editingCollector = col
                                    showCollectorDialog = true
                                },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Edit")
                            }
                            OutlinedButton(
                                onClick = { onDeleteCollector(col) },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Remove", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Coin Collection Schedules & Reports ($scheduledCount scheduled • $collectedCount collected)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "All", "SCHEDULED" to "Scheduled", "COLLECTED" to "Collected").forEach { (key, label) ->
                    FilterChip(
                        selected = collectionStatusFilter == key,
                        onClick = { collectionStatusFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (filteredCollections.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No coin collection schedules yet",
                    subtitle = "Schedule a collection date so your collector staff can submit coin reports."
                )
            }
        } else {
            items(filteredCollections, key = { it.id }) { rec ->
                val isCollected = rec.status.equals("COLLECTED", ignoreCase = true)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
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
                                    text = "Collector: ${rec.collectorName.ifBlank { rec.collectorEmail }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GenericStatusBadge(
                                label = rec.status,
                                tone = if (isCollected) BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                        }
                        Text(
                            text = "Scheduled: ${PisoWifiPartnerHelper.formatShortDate(rec.scheduledDateMillis)}" +
                                if (rec.collectedDateMillis > 0L) " • Collected: ${PisoWifiPartnerHelper.formatShortDate(rec.collectedDateMillis)}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isCollected) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Gross: ${CurrencyFormatter.formatCentavos(rec.grossSalesCentavos)} • Bills: ${CurrencyFormatter.formatCentavos(rec.billsCentavos)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                                )
                                Text(
                                    text = "Partner (${rec.sharePercent.toInt()}%): ${CurrencyFormatter.formatCentavos(rec.customerShareCentavos)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = WiFastEmerald
                                )
                            }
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

    if (showCollectorDialog) {
        val defaultSlot = editingCollector?.slotNumber?.toInt()
            ?: (1..PisoWifiPartnerHelper.MAX_COLLECTORS_PER_PARTNER_MANAGER).firstOrNull { it !in usedSlots }
            ?: 1
        ManageCollectorDialog(
            existing = editingCollector,
            defaultSlot = defaultSlot,
            usedSlots = usedSlots,
            partnerDepartments = partnerDepartments,
            isAdmin = isAdmin,
            onDismiss = { showCollectorDialog = false },
            onSubmit = { email, name, phone, slot, deptId, status, notes ->
                onSaveCollector(email, name, phone, slot, deptId, status, notes)
                showCollectorDialog = false
            }
        )
    }

    if (showScheduleDialog) {
        ScheduleCollectionDialog(
            partners = partners,
            collectors = myCollectors.filter { it.isActive },
            onDismiss = { showScheduleDialog = false },
            onSubmit = { partner, collector, scheduledMillis, notes ->
                onScheduleCollection(partner, collector, scheduledMillis, notes)
                showScheduleDialog = false
            }
        )
    }
}

@Composable
private fun ManageCollectorDialog(
    existing: PartnerCollector?,
    defaultSlot: Int,
    usedSlots: Set<Int>,
    partnerDepartments: List<PartnerDepartment>,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        collectorEmail: String,
        displayName: String,
        phone: String,
        slotNumber: Int,
        departmentId: String,
        status: String,
        notes: String
    ) -> Unit
) {
    var emailInput by remember(existing) { mutableStateOf(existing?.resolvedEmail.orEmpty()) }
    var nameInput by remember(existing) { mutableStateOf(existing?.displayName.orEmpty()) }
    var phoneInput by remember(existing) { mutableStateOf(existing?.phone.orEmpty()) }
    var slotNumber by remember(existing, defaultSlot) { mutableIntStateOf(defaultSlot) }
    val initialStatus = remember(existing, isAdmin) {
        PisoWifiPartnerHelper.resolveCollectorSaveStatus(
            requestedStatus = if (existing == null) (if (isAdmin) "ACTIVE" else "PENDING") else existing.status,
            isAdmin = isAdmin,
            existingStatus = existing?.status.orEmpty()
        )
    }
    var status by remember(existing, isAdmin) { mutableStateOf(initialStatus) }
    var deptId by remember(existing, partnerDepartments) {
        mutableStateOf(existing?.departmentId?.ifBlank { partnerDepartments.firstOrNull()?.id.orEmpty() }.orEmpty())
    }
    var notesInput by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existing == null) {
                    if (isAdmin) "Add Collector Staff (Max 2)" else "Hire Collector Staff (Max 2)"
                } else {
                    "Edit Collector Staff"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Staff Slot *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2).forEach { slot ->
                        val occupiedByOther = slot in usedSlots && existing?.slotNumber?.toInt() != slot
                        FilterChip(
                            selected = slotNumber == slot,
                            onClick = { if (!occupiedByOther) slotNumber = slot },
                            enabled = !occupiedByOther,
                            label = { Text(if (occupiedByOther) "Slot $slot (In Use)" else "Collector Slot $slot") }
                        )
                    }
                }
                OutlinedTextField(
                    value = emailInput,
                    onValueChange = { if (existing == null) emailInput = it },
                    readOnly = existing != null,
                    label = { Text("Collector Google Email *") },
                    placeholder = { Text("collector1@gmail.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("collector_email_input")
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("collector_name_input")
                )
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text("Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isAdmin && existing == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "New collector hires start as PENDING and are activated once an Admin approves them.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else if (isAdmin) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ACTIVE", "PENDING", "SUSPENDED", "REJECTED").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                } else if (existing != null) {
                    val managerOptions = if (existing.isActive) {
                        listOf("ACTIVE", "SUSPENDED")
                    } else {
                        listOf(existing.status.uppercase().ifBlank { "PENDING" }, "PENDING").distinct()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        managerOptions.forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                }
                if (partnerDepartments.isNotEmpty()) {
                    Text("Department", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        partnerDepartments.forEach { d ->
                            FilterChip(
                                selected = deptId == d.id,
                                onClick = { deptId = d.id },
                                label = { Text(d.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text("Route / Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val validEmail = emailInput.trim().contains("@")
            Button(
                onClick = {
                    onSubmit(
                        emailInput.trim().lowercase(),
                        nameInput.trim(),
                        phoneInput.trim(),
                        slotNumber,
                        deptId,
                        status,
                        notesInput.trim()
                    )
                },
                enabled = validEmail && nameInput.trim().length >= 2,
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_collector_confirm_button")
            ) {
                Text(if (existing == null && !isAdmin) "Submit Hire (Pending)" else "Save Collector")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ScheduleCollectionDialog(
    partners: List<PisoWifiPartner>,
    collectors: List<PartnerCollector>,
    onDismiss: () -> Unit,
    onSubmit: (
        partner: PisoWifiPartner,
        collector: PartnerCollector,
        scheduledDateMillis: Long,
        notes: String
    ) -> Unit
) {
    var selectedPartner by remember(partners) { mutableStateOf(partners.firstOrNull()) }
    var selectedCollector by remember(collectors) { mutableStateOf(collectors.firstOrNull()) }
    var scheduledDateInput by remember { mutableStateOf(PisoWifiPartnerHelper.formatDateIso(System.currentTimeMillis())) }
    var notesInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Coin Collection") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Select PisoWiFi Partner *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    partners.forEach { p ->
                        FilterChip(
                            selected = selectedPartner?.id == p.id,
                            onClick = { selectedPartner = p },
                            label = { Text("${p.customerName.ifBlank { p.partnerCode }} (${p.partnerCode})") }
                        )
                    }
                }
                Text("Assign Collector *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    collectors.forEach { c ->
                        FilterChip(
                            selected = selectedCollector?.id == c.id,
                            onClick = { selectedCollector = c },
                            label = { Text("Slot ${c.slotNumber}: ${c.displayName.ifBlank { c.resolvedEmail }}") }
                        )
                    }
                }
                OutlinedTextField(
                    value = scheduledDateInput,
                    onValueChange = { scheduledDateInput = it },
                    label = { Text("Scheduled Collection Date (YYYY-MM-DD) *") },
                    placeholder = { Text("2026-12-15") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("schedule_collection_date_input")
                )
                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text("Collection Instructions / Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val partner = selectedPartner
            val collector = selectedCollector
            Button(
                onClick = {
                    if (partner != null && collector != null) {
                        val ms = PisoWifiPartnerHelper.parseDateIsoToMillis(scheduledDateInput)
                        onSubmit(partner, collector, ms, notesInput.trim())
                    }
                },
                enabled = partner != null && collector != null && scheduledDateInput.trim().length >= 8,
                modifier = Modifier.heightIn(min = 48.dp).testTag("schedule_collection_confirm_button")
            ) {
                Text("Schedule Collection")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
