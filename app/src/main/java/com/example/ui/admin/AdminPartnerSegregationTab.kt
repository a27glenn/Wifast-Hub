package com.example.ui.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastBlue
import com.example.ui.theme.WiFastEmerald

@Composable
fun AdminPartnerSegregationTab(
    partners: List<PisoWifiPartner>,
    partnerDepartments: List<PartnerDepartment>,
    branches: List<Branch>,
    managers: List<ManagerRecord>,
    isBusy: Boolean,
    onSavePartnerDepartment: (
        deptId: String,
        name: String,
        description: String,
        managerEmails: List<String>,
        active: Boolean,
        coverageAreas: List<String>,
        branchId: String,
        branchName: String
    ) -> Unit,
    onSegregatePartner: (
        partner: PisoWifiPartner,
        assignedManagerEmail: String,
        assignedManagerName: String,
        branchId: String,
        branchName: String,
        departmentId: String,
        cityArea: String
    ) -> Unit,
    onUpdatePartnerStatus: (partnerId: String, newStatus: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val partnerManagers = remember(managers) {
        managers.filter { it.isActive && it.isPartnerManager }
            .ifEmpty { managers.filter { it.isActive } }
    }
    var filterMode by remember { mutableStateOf("ALL") } // ALL, UNASSIGNED, or manager email
    var editingDeptId by remember { mutableStateOf("") }
    var deptName by remember { mutableStateOf("") }
    var deptDesc by remember { mutableStateOf("") }
    var deptAreas by remember { mutableStateOf("") }
    var deptBranchId by remember { mutableStateOf("") }
    var selectedMgrEmails by remember { mutableStateOf(setOf<String>()) }
    var deptActive by remember { mutableStateOf(true) }
    var segregateTarget by remember { mutableStateOf<PisoWifiPartner?>(null) }

    val unassignedCount = remember(partners, partnerDepartments, branches) {
        partners.count { p ->
            p.assignedManagerEmail.isBlank() && p.departmentId.isBlank() && p.branchId.isBlank()
        }
    }
    val filteredPartners = remember(partners, filterMode) {
        when (filterMode) {
            "ALL" -> partners
            "UNASSIGNED" -> partners.filter {
                it.assignedManagerEmail.isBlank() && it.departmentId.isBlank() && it.branchId.isBlank()
            }
            else -> partners.filter { it.assignedManagerEmail.equals(filterMode, ignoreCase = true) }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_partner_segregation_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Partner Departments, Area Coverage & Segregation",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Only Admin & Co-Admin can define Partner Area Coverage and segregate PisoWiFi Partners to their respective Partner Manager and Branch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatMetricCard("Total Partners", partners.size.toString(), Icons.Filled.Router, WiFastBlue, Modifier.weight(1f))
                        StatMetricCard("Unassigned", unassignedCount.toString(), Icons.Filled.PendingActions, WiFastAmber, Modifier.weight(1f))
                        StatMetricCard("Partner Mgrs", partnerManagers.size.toString(), Icons.Filled.SupervisorAccount, WiFastEmerald, Modifier.weight(1f))
                    }
                }
            }
        }

        // Create / Edit Partner Department & Area Coverage
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (editingDeptId.isBlank()) "Create Partner Department & Area Coverage" else "Edit Partner Department & Area Coverage",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = deptName,
                        onValueChange = { deptName = it },
                        label = { Text("Partner Department Name *") },
                        placeholder = { Text("e.g., Lapu-Lapu & Mactan Partners") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_pdept_name_input")
                    )
                    OutlinedTextField(
                        value = deptAreas,
                        onValueChange = { deptAreas = it },
                        label = { Text("Area Coverage Cities / Barangays (comma-separated)") },
                        placeholder = { Text("e.g., Lapu-Lapu City, Mactan, Cordova") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_pdept_areas_input")
                    )
                    OutlinedTextField(
                        value = deptDesc,
                        onValueChange = { deptDesc = it },
                        label = { Text("Description / Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (branches.isNotEmpty()) {
                        Text("Link Branch (Optional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = deptBranchId.isBlank(),
                                onClick = { deptBranchId = "" },
                                label = { Text("No Branch") }
                            )
                            branches.filter { it.active }.forEach { b ->
                                FilterChip(
                                    selected = deptBranchId == b.id,
                                    onClick = {
                                        deptBranchId = b.id
                                        if (deptAreas.isBlank()) {
                                            deptAreas = (listOf(b.cityArea) + b.coverageAreas)
                                                .filter { it.isNotBlank() }
                                                .distinctBy { it.lowercase() }
                                                .joinToString(", ")
                                        }
                                    },
                                    label = { Text("${b.name} (${b.cityArea})") }
                                )
                            }
                        }
                    }
                    if (partnerManagers.isNotEmpty()) {
                        Text("Assign Partner Managers", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            partnerManagers.forEach { mgr ->
                                val norm = mgr.email.trim().lowercase()
                                val selected = norm in selectedMgrEmails
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedMgrEmails = if (selected) {
                                            selectedMgrEmails - norm
                                        } else {
                                            selectedMgrEmails + norm
                                        }
                                    },
                                    label = { Text(mgr.displayName.ifBlank { norm }) }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = deptActive, onCheckedChange = { deptActive = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (editingDeptId.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    editingDeptId = ""
                                    deptName = ""
                                    deptDesc = ""
                                    deptAreas = ""
                                    deptBranchId = ""
                                    selectedMgrEmails = emptySet()
                                    deptActive = true
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Cancel")
                            }
                        }
                        Button(
                            onClick = {
                                val linkedBranch = branches.firstOrNull { it.id == deptBranchId }
                                val areas = deptAreas.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                onSavePartnerDepartment(
                                    editingDeptId,
                                    deptName.trim(),
                                    deptDesc.trim(),
                                    selectedMgrEmails.toList(),
                                    deptActive,
                                    areas,
                                    linkedBranch?.id.orEmpty(),
                                    linkedBranch?.name.orEmpty()
                                )
                                editingDeptId = ""
                                deptName = ""
                                deptDesc = ""
                                deptAreas = ""
                                deptBranchId = ""
                                selectedMgrEmails = emptySet()
                                deptActive = true
                            },
                            enabled = !isBusy && deptName.trim().length >= 2,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_save_partner_dept_button")
                        ) {
                            Text(if (editingDeptId.isBlank()) "Save Partner Department" else "Update Partner Department")
                        }
                    }
                }
            }
        }

        if (partnerDepartments.isNotEmpty()) {
            item {
                Text("Partner Departments (${partnerDepartments.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(partnerDepartments, key = { "pdept_${it.id}" }) { dept ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(dept.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (dept.branchName.isNotBlank()) {
                                Text("Branch: ${dept.branchName}", style = MaterialTheme.typography.labelSmall, color = WiFastBlue)
                            }
                            if (dept.coverageAreas.isNotEmpty()) {
                                Text("Coverage: ${dept.coverageAreas.joinToString(", ")}", style = MaterialTheme.typography.labelSmall)
                            }
                            if (dept.managerEmails.isNotEmpty()) {
                                Text("Partner Managers: ${dept.managerEmails.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = WiFastEmerald)
                            }
                        }
                        TextButton(
                            onClick = {
                                editingDeptId = dept.id
                                deptName = dept.name
                                deptDesc = dept.description
                                deptAreas = dept.coverageAreas.joinToString(", ")
                                deptBranchId = dept.branchId
                                selectedMgrEmails = dept.managerEmails.map { it.trim().lowercase() }.toSet()
                                deptActive = dept.active
                            }
                        ) {
                            Text("Edit")
                        }
                    }
                }
            }
        }

        item {
            Text("Segregate PisoWiFi Partners (${filteredPartners.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(selected = filterMode == "ALL", onClick = { filterMode = "ALL" }, label = { Text("All (${partners.size})") })
                FilterChip(selected = filterMode == "UNASSIGNED", onClick = { filterMode = "UNASSIGNED" }, label = { Text("Unassigned ($unassignedCount)") })
                partnerManagers.forEach { mgr ->
                    val norm = mgr.email.trim().lowercase()
                    FilterChip(
                        selected = filterMode.equals(norm, ignoreCase = true),
                        onClick = { filterMode = norm },
                        label = { Text(mgr.displayName.ifBlank { norm }) }
                    )
                }
            }
        }

        if (filteredPartners.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No PisoWiFi partners in this filter",
                    subtitle = "Partner applications and existing partners appear here for Admin / Co-Admin segregation."
                )
            }
        } else {
            items(filteredPartners, key = { "seg_${it.id}" }) { partner ->
                val matchedDept = partnerDepartments.firstOrNull { it.id == partner.departmentId }
                val matchedBranch = branches.firstOrNull { it.id == partner.branchId }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("admin_partner_card_${partner.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${partner.customerName.ifBlank { partner.partnerCode }} (${partner.partnerCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Area: ${partner.cityArea.ifBlank { "Unspecified" }} • ${partner.machineCount} unit(s) • ${partner.sharePercent.toInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GenericStatusBadge(
                                label = partner.status,
                                tone = when (partner.status.uppercase()) {
                                    "ACTIVE" -> BadgeTone.SUCCESS
                                    "SUSPENDED" -> BadgeTone.DANGER
                                    else -> BadgeTone.WARNING
                                }
                            )
                        }
                        Text(
                            text = "Partner Manager: ${partner.assignedManagerName.ifBlank { partner.assignedManagerEmail.ifBlank { "Unassigned" } }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (partner.assignedManagerEmail.isBlank()) WiFastAmber else WiFastEmerald,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Branch: ${matchedBranch?.name ?: partner.branchName.ifBlank { "Unassigned" }} • Dept: ${matchedDept?.name ?: "None"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { segregateTarget = partner },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("admin_segregate_partner_${partner.id}")
                            ) {
                                Icon(Icons.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Segregate / Assign")
                            }
                            if (partner.status.equals("PENDING", ignoreCase = true)) {
                                OutlinedButton(
                                    onClick = { onUpdatePartnerStatus(partner.id, "ACTIVE") },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Approve Active")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    segregateTarget?.let { partner ->
        SegregatePartnerDialog(
            partner = partner,
            partnerManagers = partnerManagers,
            branches = branches,
            partnerDepartments = partnerDepartments,
            onDismiss = { segregateTarget = null },
            onConfirm = { mgrEmail, mgrName, bId, bName, dId, city ->
                onSegregatePartner(partner, mgrEmail, mgrName, bId, bName, dId, city)
                segregateTarget = null
            }
        )
    }
}

@Composable
private fun SegregatePartnerDialog(
    partner: PisoWifiPartner,
    partnerManagers: List<ManagerRecord>,
    branches: List<Branch>,
    partnerDepartments: List<PartnerDepartment>,
    onDismiss: () -> Unit,
    onConfirm: (
        assignedManagerEmail: String,
        assignedManagerName: String,
        branchId: String,
        branchName: String,
        departmentId: String,
        cityArea: String
    ) -> Unit
) {
    var selectedMgrEmail by remember { mutableStateOf(partner.assignedManagerEmail.trim().lowercase()) }
    var selectedBranchId by remember { mutableStateOf(partner.branchId) }
    var selectedDeptId by remember { mutableStateOf(partner.departmentId) }
    var cityInput by remember { mutableStateOf(partner.cityArea) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Segregate Partner — ${partner.partnerCode}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Assign ${partner.customerName.ifBlank { partner.partnerCode }} to its Partner Manager, Branch, and Area Coverage.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = cityInput,
                    onValueChange = { cityInput = it },
                    label = { Text("Partner City / Area Coverage") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("segregate_city_input")
                )
                Text("Partner Manager *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedMgrEmail.isBlank(),
                        onClick = { selectedMgrEmail = "" },
                        label = { Text("Unassigned") }
                    )
                    partnerManagers.forEach { mgr ->
                        val norm = mgr.email.trim().lowercase()
                        FilterChip(
                            selected = selectedMgrEmail == norm,
                            onClick = { selectedMgrEmail = norm },
                            label = { Text(mgr.displayName.ifBlank { norm }) }
                        )
                    }
                }
                if (branches.isNotEmpty()) {
                    Text("Branch / Area Coverage", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedBranchId.isBlank(),
                            onClick = { selectedBranchId = "" },
                            label = { Text("None") }
                        )
                        branches.filter { it.active }.forEach { b ->
                            FilterChip(
                                selected = selectedBranchId == b.id,
                                onClick = {
                                    selectedBranchId = b.id
                                    if (cityInput.isBlank()) cityInput = b.cityArea
                                    if (selectedMgrEmail.isBlank() && b.partnerManagerEmails.isNotEmpty()) {
                                        selectedMgrEmail = b.partnerManagerEmails.first().trim().lowercase()
                                    }
                                },
                                label = { Text("${b.name} (${b.cityArea})") }
                            )
                        }
                    }
                }
                if (partnerDepartments.isNotEmpty()) {
                    Text("Partner Department", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedDeptId.isBlank(),
                            onClick = { selectedDeptId = "" },
                            label = { Text("None") }
                        )
                        partnerDepartments.filter { it.active }.forEach { d ->
                            FilterChip(
                                selected = selectedDeptId == d.id,
                                onClick = {
                                    selectedDeptId = d.id
                                    if (selectedBranchId.isBlank() && d.branchId.isNotBlank()) selectedBranchId = d.branchId
                                    if (selectedMgrEmail.isBlank() && d.managerEmails.isNotEmpty()) {
                                        selectedMgrEmail = d.managerEmails.first().trim().lowercase()
                                    }
                                },
                                label = { Text(d.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val mgrObj = partnerManagers.firstOrNull { it.email.equals(selectedMgrEmail, ignoreCase = true) }
            val branchObj = branches.firstOrNull { it.id == selectedBranchId }
            Button(
                onClick = {
                    onConfirm(
                        selectedMgrEmail,
                        mgrObj?.displayName?.ifBlank { selectedMgrEmail } ?: selectedMgrEmail,
                        branchObj?.id.orEmpty(),
                        branchObj?.name.orEmpty(),
                        selectedDeptId,
                        cityInput.trim()
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("admin_confirm_segregate_button")
            ) {
                Text("Save Segregation")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
