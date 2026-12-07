package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastEmerald
import com.example.util.CommissionCalculator
import com.example.util.CurrencyFormatter
import com.example.util.ImageAttachmentUtils
import java.util.Locale

@Composable
fun DepartmentsManagementTab(
    departments: List<Department>,
    managers: List<ManagerRecord>,
    categories: List<RepairCategoryItem>,
    isBusy: Boolean,
    onSaveDepartment: (
        deptId: String?,
        name: String,
        description: String,
        serviceCategories: List<String>,
        managerEmails: List<String>,
        managerNames: Map<String, String>,
        maxManagers: Long,
        active: Boolean
    ) -> Unit,
    onDeleteDepartment: (Department) -> Unit,
    modifier: Modifier = Modifier,
    technicians: List<TechnicianProfile> = emptyList(),
    onSaveDepartmentWithTechs: ((
        deptId: String?,
        name: String,
        description: String,
        serviceCategories: List<String>,
        managerEmails: List<String>,
        managerNames: Map<String, String>,
        maxManagers: Long,
        active: Boolean,
        technicianIds: List<String>,
        technicianNames: Map<String, String>,
        maxTechnicians: Long
    ) -> Unit)? = null,
    onSaveDepartmentFull: ((
        deptId: String?,
        name: String,
        description: String,
        serviceCategories: List<String>,
        managerEmails: List<String>,
        managerNames: Map<String, String>,
        maxManagers: Long,
        active: Boolean,
        technicianIds: List<String>,
        technicianNames: Map<String, String>,
        maxTechnicians: Long,
        serviceAreas: List<String>
    ) -> Unit)? = null
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingDept by remember { mutableStateOf<Department?>(null) }
    var deleteTarget by remember { mutableStateOf<Department?>(null) }
    val activeManagers = remember(managers) { managers.filter { it.isActive } }
    val selectableTechs = remember(technicians) {
        technicians.filter { it.approvalStatus == TechApprovalStatus.APPROVED.name }
            .ifEmpty { technicians }
            .sortedByDescending { it.isOnline }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("departments_management_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Operations Departments", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Organize WiFast teams by service department. Each department defaults to 2 Managers and can be expanded anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showCreateDialog = true },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("create_department_button")
                    ) {
                        Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Create Department")
                    }
                }
            }
        }

        if (departments.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No departments created yet",
                    subtitle = "Create a department (e.g., PisoWiFi & Networking, Tubig & Appliance Ops) and assign 2 Managers."
                )
            }
        } else {
            items(departments, key = { it.id.ifBlank { it.name } }) { dept ->
                val assignedCount = dept.managerEmails.size
                val capacity = dept.maxManagers.coerceAtLeast(2L)
                val techAssignedCount = dept.technicianIds.size
                val techCapacity = dept.maxTechnicians.coerceAtLeast(1L)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("department_card_${dept.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dept.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                GenericStatusBadge(
                                    label = "$assignedCount / $capacity Managers",
                                    tone = if (assignedCount >= capacity) BadgeTone.SUCCESS else BadgeTone.INFO
                                )
                                GenericStatusBadge(
                                    label = "$techAssignedCount / $techCapacity Techs",
                                    tone = if (techAssignedCount > 0) BadgeTone.SUCCESS else BadgeTone.INFO
                                )
                                GenericStatusBadge(
                                    label = if (dept.active) "Active" else "Inactive",
                                    tone = if (dept.active) BadgeTone.SUCCESS else BadgeTone.DANGER
                                )
                            }
                        }
                        if (dept.description.isNotBlank()) {
                            Text(
                                text = dept.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (dept.serviceCategories.isNotEmpty()) {
                            Text("Covered Categories:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                dept.serviceCategories.forEach { cat ->
                                    GenericStatusBadge(label = cat, tone = BadgeTone.INFO)
                                }
                            }
                        }
                        if (dept.serviceAreas.isNotEmpty()) {
                            Text("Service Cities / Branches:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                dept.serviceAreas.forEach { area ->
                                    GenericStatusBadge(label = area, tone = BadgeTone.SUCCESS)
                                }
                            }
                        }
                        Text("Assigned Managers ($assignedCount / $capacity):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        if (dept.managerEmails.isEmpty()) {
                            Text(
                                text = "No managers assigned yet. Tap Edit to assign up to $capacity managers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            dept.managerEmails.forEach { email ->
                                val matched = managers.firstOrNull { it.email.equals(email, ignoreCase = true) }
                                val labelName = dept.managerNames[email]?.takeIf { it.isNotBlank() }
                                    ?: matched?.displayName?.takeIf { it.isNotBlank() }
                                    ?: email
                                val phoneInfo = matched?.phone?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                                Text(
                                    text = "• $labelName ($email)$phoneInfo",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Text("Assigned Technicians ($techAssignedCount / $techCapacity):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        if (dept.technicianIds.isEmpty()) {
                            Text(
                                text = "No technicians assigned yet. Tap Edit to add technicians to this department.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            dept.technicianIds.forEach { tid ->
                                val matchedTech = technicians.firstOrNull { it.techId == tid }
                                val labelName = dept.technicianNames[tid]?.takeIf { it.isNotBlank() }
                                    ?: matchedTech?.displayName?.takeIf { it.isNotBlank() }
                                    ?: tid
                                val areaInfo = matchedTech?.serviceArea?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                                Text(
                                    text = "• $labelName$areaInfo",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { editingDept = dept },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("edit_department_${dept.id}")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit / Expand")
                            }
                            TextButton(
                                onClick = { deleteTarget = dept },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("delete_department_${dept.id}")
                            ) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingDept != null) {
        val current = editingDept
        val isEdit = current != null
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var description by remember(current) { mutableStateOf(current?.description ?: "") }
        var maxManagers by remember(current) { mutableLongStateOf((current?.maxManagers ?: 2L).coerceIn(2L, 20L)) }
        var maxTechnicians by remember(current) { mutableLongStateOf((current?.maxTechnicians ?: 10L).coerceIn(1L, 50L)) }
        var selectedCategories by remember(current) { mutableStateOf(current?.serviceCategories?.toSet() ?: emptySet()) }
        var serviceAreasInput by remember(current) { mutableStateOf(current?.serviceAreas?.joinToString(", ").orEmpty()) }
        var selectedManagerEmails by remember(current) { mutableStateOf(current?.managerEmails?.toSet() ?: emptySet()) }
        var selectedTechIds by remember(current) { mutableStateOf(current?.technicianIds?.toSet() ?: emptySet()) }
        var active by remember(current) { mutableStateOf(current?.active ?: true) }
        val categoryChoices = remember(categories) {
            categories.filter { it.active }.map { it.name }.ifEmpty { RepairCategories.ALL }
        }

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingDept = null
            },
            modifier = Modifier.testTag("department_editor_dialog"),
            title = { Text(if (isEdit) "Edit Department" else "Create Department") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Department Name *") },
                        placeholder = { Text("e.g., PisoWiFi & Networking Ops") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("department_name_input")
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Department Scope / Notes") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("department_desc_input")
                    )
                    OutlinedTextField(
                        value = serviceAreasInput,
                        onValueChange = { serviceAreasInput = it },
                        label = { Text("Service Cities / Branches (comma-separated)") },
                        placeholder = { Text("e.g., Lapu-Lapu City, Mandaue City") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("department_service_areas_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Manager Slots", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Default 2 managers (expand up to 20)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (maxManagers > 2L) {
                                        maxManagers--
                                        if (selectedManagerEmails.size > maxManagers.toInt()) {
                                            selectedManagerEmails = selectedManagerEmails.take(maxManagers.toInt()).toSet()
                                        }
                                    }
                                },
                                enabled = maxManagers > 2L,
                                modifier = Modifier.testTag("dept_max_managers_minus")
                            ) {
                                Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "Decrease slots")
                            }
                            Text(
                                text = maxManagers.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("dept_max_managers_value")
                            )
                            IconButton(
                                onClick = { if (maxManagers < 20L) maxManagers++ },
                                enabled = maxManagers < 20L,
                                modifier = Modifier.testTag("dept_max_managers_plus")
                            ) {
                                Icon(Icons.Filled.AddCircleOutline, contentDescription = "Increase slots")
                            }
                        }
                    }

                    Text(
                        text = "Assign Managers (${selectedManagerEmails.size} / $maxManagers selected):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (activeManagers.isEmpty()) {
                        Text(
                            text = "No active Managers provisioned yet. Provision or approve Managers in Admin -> Managers first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            activeManagers.forEach { mgr ->
                                val email = mgr.email.trim().lowercase()
                                val checked = email in selectedManagerEmails
                                val canCheck = checked || selectedManagerEmails.size < maxManagers.toInt()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = canCheck,
                                        onCheckedChange = { isChecked ->
                                            selectedManagerEmails = if (isChecked && selectedManagerEmails.size < maxManagers.toInt()) {
                                                selectedManagerEmails + email
                                            } else {
                                                selectedManagerEmails - email
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(mgr.displayName.ifBlank { email }, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = email + if (mgr.phone.isNotBlank()) " • ${mgr.phone}" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Technician Slots", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Assign technicians to this department (up to 50)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (maxTechnicians > 1L) {
                                        maxTechnicians--
                                        if (selectedTechIds.size > maxTechnicians.toInt()) {
                                            selectedTechIds = selectedTechIds.take(maxTechnicians.toInt()).toSet()
                                        }
                                    }
                                },
                                enabled = maxTechnicians > 1L,
                                modifier = Modifier.testTag("dept_max_techs_minus")
                            ) {
                                Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "Decrease technician slots")
                            }
                            Text(
                                text = maxTechnicians.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("dept_max_techs_value")
                            )
                            IconButton(
                                onClick = { if (maxTechnicians < 50L) maxTechnicians++ },
                                enabled = maxTechnicians < 50L,
                                modifier = Modifier.testTag("dept_max_techs_plus")
                            ) {
                                Icon(Icons.Filled.AddCircleOutline, contentDescription = "Increase technician slots")
                            }
                        }
                    }

                    Text(
                        text = "Assign Technicians (${selectedTechIds.size} / $maxTechnicians selected):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (selectableTechs.isEmpty()) {
                        Text(
                            text = "No technicians registered yet. Technicians appear here once registered/approved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            selectableTechs.forEach { tech ->
                                val tid = tech.techId
                                val checked = tid in selectedTechIds
                                val canCheck = checked || selectedTechIds.size < maxTechnicians.toInt()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = canCheck,
                                        onCheckedChange = { isChecked ->
                                            selectedTechIds = if (isChecked && selectedTechIds.size < maxTechnicians.toInt()) {
                                                selectedTechIds + tid
                                            } else {
                                                selectedTechIds - tid
                                            }
                                        },
                                        modifier = Modifier.testTag("dept_tech_checkbox_$tid")
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tech.displayName.ifBlank { tid }, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = listOfNotNull(
                                                tech.serviceArea.takeIf { it.isNotBlank() },
                                                if (tech.isOnline) "ACTIVE" else "Offline"
                                            ).joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text("Service Categories Handled:", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        categoryChoices.forEach { cat ->
                            val checked = cat in selectedCategories
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selectedCategories = if (isChecked) selectedCategories + cat else selectedCategories - cat
                                    }
                                )
                                Text(cat, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Department Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val namesMap = selectedManagerEmails.associateWith { email ->
                            activeManagers.firstOrNull { it.email.equals(email, ignoreCase = true) }?.displayName
                                ?: current?.managerNames?.get(email)
                                ?: email
                        }
                        val techNamesMap = selectedTechIds.associateWith { tid ->
                            selectableTechs.firstOrNull { it.techId == tid }?.displayName
                                ?: current?.technicianNames?.get(tid)
                                ?: tid
                        }
                        val parsedAreas = serviceAreasInput
                            .split(",")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                            .distinct()
                        if (onSaveDepartmentFull != null) {
                            onSaveDepartmentFull(
                                current?.id,
                                name.trim(),
                                description.trim(),
                                selectedCategories.toList(),
                                selectedManagerEmails.toList(),
                                namesMap,
                                maxManagers,
                                active,
                                selectedTechIds.toList(),
                                techNamesMap,
                                maxTechnicians,
                                parsedAreas
                            )
                        } else if (onSaveDepartmentWithTechs != null) {
                            onSaveDepartmentWithTechs(
                                current?.id,
                                name.trim(),
                                description.trim(),
                                selectedCategories.toList(),
                                selectedManagerEmails.toList(),
                                namesMap,
                                maxManagers,
                                active,
                                selectedTechIds.toList(),
                                techNamesMap,
                                maxTechnicians
                            )
                        } else {
                            onSaveDepartment(
                                current?.id,
                                name.trim(),
                                description.trim(),
                                selectedCategories.toList(),
                                selectedManagerEmails.toList(),
                                namesMap,
                                maxManagers,
                                active
                            )
                        }
                        showCreateDialog = false
                        editingDept = null
                    },
                    enabled = name.trim().length >= 2,
                    modifier = Modifier.testTag("save_department_button")
                ) {
                    Text(if (isEdit) "Save Department" else "Create")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDialog = false
                    editingDept = null
                }) { Text("Cancel") }
            }
        )
    }

    val deptToDelete = deleteTarget
    if (deptToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete \"${deptToDelete.name}\"?") },
            text = { Text("This removes the department configuration. Existing job orders keep their recorded data.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDepartment(deptToDelete)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ProductMarketplaceManagementTab(
    products: List<ProductItem>,
    productOrders: List<ProductOrder>,
    isBusy: Boolean,
    onSaveProduct: (
        productId: String?,
        name: String,
        category: String,
        description: String,
        brandModel: String,
        priceCentavos: Long,
        stockCount: Long,
        unitLabel: String,
        imageBase64: String,
        active: Boolean
    ) -> Unit,
    onDeleteProduct: (ProductItem) -> Unit,
    onUpdateOrderStatus: (ProductOrder, ProductOrderStatus, String) -> Unit,
    modifier: Modifier = Modifier,
    technicians: List<TechnicianProfile> = emptyList(),
    onAssignTechToOrder: (ProductOrder, TechnicianProfile) -> Unit = { _, _ -> },
    banners: List<MarketplaceBanner> = emptyList(),
    onSaveBanner: (
        bannerId: String?,
        title: String,
        subtitle: String,
        badgeText: String,
        imageBase64: String,
        linkUrl: String,
        sortOrder: Long,
        active: Boolean
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onDeleteBanner: (MarketplaceBanner) -> Unit = {}
) {
    val context = LocalContext.current
    var subTab by remember { mutableIntStateOf(0) } // 0=Products, 1=Customer Orders, 2=Promo Banners
    var showDeliveredHistory by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var deleteTarget by remember { mutableStateOf<ProductItem?>(null) }
    var assignTechTargetOrder by remember { mutableStateOf<ProductOrder?>(null) }
    var showCreateBannerDialog by remember { mutableStateOf(false) }
    var editingBanner by remember { mutableStateOf<MarketplaceBanner?>(null) }
    var deleteBannerTarget by remember { mutableStateOf<MarketplaceBanner?>(null) }

    val approvedTechs = remember(technicians) {
        technicians.filter { it.approvalStatus == TechApprovalStatus.APPROVED.name }
            .sortedWith(compareByDescending<TechnicianProfile> { it.isOnline }.thenBy { it.displayName })
    }
    val activeOrders = remember(productOrders) {
        productOrders.filter {
            it.status !in listOf(ProductOrderStatus.DELIVERED.name, ProductOrderStatus.CANCELLED.name)
        }
    }
    val deliveredHistoryOrders = remember(productOrders) {
        productOrders.filter {
            it.status in listOf(ProductOrderStatus.DELIVERED.name, ProductOrderStatus.CANCELLED.name)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("marketplace_management_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Product Marketplace Management", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Add and manage WiFast kits, coinslots, routers, and spare parts for Customers, and fulfill product orders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showCreateDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_marketplace_product_button")
                        ) {
                            Icon(Icons.Filled.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Product")
                        }
                        FilledTonalButton(
                            onClick = { showCreateBannerDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_marketplace_banner_button")
                        ) {
                            Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Banner")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = subTab == 0,
                            onClick = { subTab = 0 },
                            label = { Text("Products (${products.size})") },
                            modifier = Modifier.testTag("mgmt_shop_subtab_products")
                        )
                        FilterChip(
                            selected = subTab == 1,
                            onClick = { subTab = 1 },
                            label = { Text("Orders (${productOrders.size})") },
                            modifier = Modifier.testTag("mgmt_shop_subtab_orders")
                        )
                        FilterChip(
                            selected = subTab == 2,
                            onClick = { subTab = 2 },
                            label = { Text("Promo Banners (${banners.size})") },
                            modifier = Modifier.testTag("mgmt_shop_subtab_banners")
                        )
                    }
                }
            }
        }

        if (subTab == 0) {
            if (products.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No marketplace products yet",
                        subtitle = "Tap \"Add Product to Marketplace\" to publish parts and hardware for customers."
                    )
                }
            } else {
                items(products, key = { it.id.ifBlank { it.name } }) { product ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mgmt_product_card_${product.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (product.imageBase64.isNotBlank()) {
                                    Base64ImagePreview(
                                        base64Data = product.imageBase64,
                                        contentDescription = product.name,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${product.category} • ${CurrencyFormatter.formatCentavos(product.priceCentavos)} / ${product.unitLabel}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        color = WiFastEmerald
                                    )
                                }
                                GenericStatusBadge(
                                    label = if (product.active) "Stock: ${product.stockCount}" else "Hidden",
                                    tone = if (product.active && product.stockCount > 0L) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                            if (product.description.isNotBlank()) {
                                Text(product.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { editingProduct = product },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("edit_product_${product.id}")
                                ) {
                                    Text("Edit / Restock")
                                }
                                TextButton(
                                    onClick = { deleteTarget = product },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("delete_product_${product.id}")
                                ) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        } else if (subTab == 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showDeliveredHistory,
                        onClick = { showDeliveredHistory = false },
                        label = { Text("Active & Delivery (${activeOrders.size})") },
                        modifier = Modifier.testTag("mgmt_orders_active_filter")
                    )
                    FilterChip(
                        selected = showDeliveredHistory,
                        onClick = { showDeliveredHistory = true },
                        label = { Text("Delivered History (${deliveredHistoryOrders.size})") },
                        modifier = Modifier.testTag("mgmt_orders_delivered_filter")
                    )
                }
            }
            val displayedOrders = if (showDeliveredHistory) deliveredHistoryOrders else activeOrders
            if (displayedOrders.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = if (showDeliveredHistory) "No delivered orders in history yet" else "No active product orders",
                        subtitle = if (showDeliveredHistory) {
                            "Delivered product orders move here automatically once Technicians complete delivery."
                        } else {
                            "New customer orders from the Shop tab appear here for dispatch assignment."
                        }
                    )
                }
            } else {
                items(displayedOrders, key = { it.id.ifBlank { it.orderCode } }) { order ->
                    val st = ProductOrderStatus.fromRaw(order.status)
                    val tone = when (st) {
                        ProductOrderStatus.DELIVERED, ProductOrderStatus.ARRIVED -> BadgeTone.SUCCESS
                        ProductOrderStatus.CANCELLED -> BadgeTone.DANGER
                        ProductOrderStatus.CONFIRMED, ProductOrderStatus.SHIPPED, ProductOrderStatus.NEAR_LOCATION -> BadgeTone.INFO
                        ProductOrderStatus.PENDING -> BadgeTone.WARNING
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mgmt_order_card_${order.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(order.orderCode, style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.primary)
                                GenericStatusBadge(st.label, tone)
                            }
                            Text("${order.productName} × ${order.quantity} — ${CurrencyFormatter.formatCentavos(order.totalCentavos)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (order.deliveryFeeCentavos > 0L || order.distanceKm > 0L || order.discountCentavos > 0L) {
                                Text(
                                    text = buildString {
                                        if (order.distanceKm > 0L || order.deliveryFeeCentavos > 0L) {
                                            append("Delivery (${order.distanceKm} km): ${CurrencyFormatter.formatCentavos(order.deliveryFeeCentavos)}")
                                        }
                                        if (order.discountCentavos > 0L) {
                                            if (isNotEmpty()) append(" • ")
                                            append("Discount: -${CurrencyFormatter.formatCentavos(order.discountCentavos)}")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("Customer: ${order.customerName} (${order.contactPhone})", style = MaterialTheme.typography.bodySmall)
                            Text("Address: ${order.deliveryAddress}, ${order.cityArea}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Payment: ${order.paymentMethod}" + if (order.paymentReference.isNotBlank()) " • Ref: ${order.paymentReference}" else "", style = MaterialTheme.typography.labelSmall)
                            if (order.assignedTechnicianName.isNotBlank()) {
                                Text(
                                    text = "Delivery Technician: ${order.assignedTechnicianName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (order.deliveryNotes.isNotBlank()) {
                                Text("Delivery Notes: ${order.deliveryNotes}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (order.hasTechReview && order.techRating > 0L) {
                                Text(
                                    text = "Customer Rating: ${order.techRating} ★" +
                                        if (order.techReviewComment.isNotBlank()) " — \"${order.techReviewComment}\"" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WiFastEmerald,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (st in listOf(ProductOrderStatus.PENDING, ProductOrderStatus.CONFIRMED, ProductOrderStatus.SHIPPED, ProductOrderStatus.NEAR_LOCATION)) {
                                    FilledTonalButton(
                                        onClick = { assignTechTargetOrder = order },
                                        enabled = !isBusy && approvedTechs.isNotEmpty(),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("assign_delivery_tech_${order.id}")
                                    ) {
                                        Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (order.assignedTechnicianId.isBlank()) "Assign Delivery Tech" else "Reassign Tech")
                                    }
                                }
                                if (st == ProductOrderStatus.PENDING) {
                                    Button(
                                        onClick = { onUpdateOrderStatus(order, ProductOrderStatus.CONFIRMED, "Confirmed for dispatch") },
                                        enabled = !isBusy
                                    ) { Text("Confirm") }
                                }
                                if (st == ProductOrderStatus.CONFIRMED) {
                                    Button(
                                        onClick = { onUpdateOrderStatus(order, ProductOrderStatus.SHIPPED, "Courier is on the way") },
                                        enabled = !isBusy
                                    ) { Text("On the Way") }
                                }
                                if (st == ProductOrderStatus.SHIPPED) {
                                    Button(
                                        onClick = { onUpdateOrderStatus(order, ProductOrderStatus.NEAR_LOCATION, "Near customer location") },
                                        enabled = !isBusy
                                    ) { Text("Near Location") }
                                }
                                if (st == ProductOrderStatus.NEAR_LOCATION) {
                                    Button(
                                        onClick = { onUpdateOrderStatus(order, ProductOrderStatus.ARRIVED, "Arrived at customer location") },
                                        enabled = !isBusy
                                    ) { Text("Arrived") }
                                }
                                if (st in listOf(ProductOrderStatus.SHIPPED, ProductOrderStatus.NEAR_LOCATION, ProductOrderStatus.ARRIVED)) {
                                    Button(
                                        onClick = { onUpdateOrderStatus(order, ProductOrderStatus.DELIVERED, "Delivered to customer") },
                                        enabled = !isBusy
                                    ) { Text("Mark Delivered") }
                                }
                                if (st == ProductOrderStatus.PENDING || st == ProductOrderStatus.CONFIRMED) {
                                    OutlinedButton(
                                        onClick = { onUpdateOrderStatus(order, ProductOrderStatus.CANCELLED, "Cancelled by operations") },
                                        enabled = !isBusy
                                    ) { Text("Cancel", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (banners.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No promo banners yet",
                        subtitle = "Create clickable marketplace banners with links to highlight featured parts, bundles, or promos.",
                        actionLabel = "Add Banner",
                        onAction = { showCreateBannerDialog = true }
                    )
                }
            } else {
                items(banners.sortedBy { it.sortOrder }, key = { it.id.ifBlank { it.title } }) { banner ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mgmt_banner_card_${banner.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (banner.imageBase64.isNotBlank()) {
                                Base64ImagePreview(
                                    base64Data = banner.imageBase64,
                                    contentDescription = banner.title,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    GenericStatusBadge(
                                        label = banner.badgeText.ifBlank { "PROMO" },
                                        tone = BadgeTone.INFO
                                    )
                                    GenericStatusBadge(
                                        label = if (banner.active) "Active" else "Paused",
                                        tone = if (banner.active) BadgeTone.SUCCESS else BadgeTone.WARNING
                                    )
                                }
                                Text(
                                    text = "Order #${banner.sortOrder}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(banner.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (banner.subtitle.isNotBlank()) {
                                Text(banner.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (banner.linkUrl.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        val normalized = AffiliateCodeHelper.normalizeBrowserUrl(banner.linkUrl, banner.linkUrl)
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
                                        }.onFailure {
                                            Toast.makeText(context, "Unable to open banner link.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(banner.linkUrl, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { editingBanner = banner },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("edit_banner_${banner.id}")
                                ) { Text("Edit") }
                                FilledTonalButton(
                                    onClick = {
                                        onSaveBanner(
                                            banner.id,
                                            banner.title,
                                            banner.subtitle,
                                            banner.badgeText,
                                            banner.imageBase64,
                                            banner.linkUrl,
                                            banner.sortOrder,
                                            !banner.active
                                        )
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("toggle_banner_${banner.id}")
                                ) { Text(if (banner.active) "Pause" else "Activate") }
                                TextButton(
                                    onClick = { deleteBannerTarget = banner },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("delete_banner_${banner.id}")
                                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }

    val orderForTechAssign = assignTechTargetOrder
    if (orderForTechAssign != null) {
        AlertDialog(
            onDismissRequest = { assignTechTargetOrder = null },
            modifier = Modifier.testTag("assign_delivery_tech_dialog"),
            title = { Text("Assign Delivery Tech (${orderForTechAssign.orderCode})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (approvedTechs.isEmpty()) {
                        Text("No approved technicians available.")
                    } else {
                        val onlineCount = approvedTechs.count { it.isOnline }
                        val offlineCount = approvedTechs.size - onlineCount
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GenericStatusBadge("$onlineCount Online", BadgeTone.SUCCESS)
                            GenericStatusBadge("$offlineCount Offline", BadgeTone.WARNING)
                        }
                        approvedTechs.forEach { tech ->
                            OutlinedButton(
                                onClick = {
                                    onAssignTechToOrder(orderForTechAssign, tech)
                                    assignTechTargetOrder = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("delivery_tech_option_${tech.techId}")
                            ) {
                                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(tech.displayName, fontWeight = FontWeight.Bold)
                                        GenericStatusBadge(
                                            label = if (tech.isOnline) "● Online" else "○ Offline",
                                            tone = if (tech.isOnline) BadgeTone.SUCCESS else BadgeTone.WARNING
                                        )
                                    }
                                    Text(
                                        text = listOfNotNull(
                                            tech.serviceArea.takeIf { it.isNotBlank() },
                                            tech.phone.takeIf { it.isNotBlank() }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { assignTechTargetOrder = null }) { Text("Close") }
            }
        )
    }

    if (showCreateDialog || editingProduct != null) {
        val context = LocalContext.current
        val current = editingProduct
        val isEdit = current != null
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var category by remember(current) { mutableStateOf(current?.category?.ifBlank { ProductCategories.ALL.first() } ?: ProductCategories.ALL.first()) }
        var brandModel by remember(current) { mutableStateOf(current?.brandModel ?: "") }
        var description by remember(current) { mutableStateOf(current?.description ?: "") }
        var priceInput by remember(current) {
            mutableStateOf(
                if (current != null) String.format(Locale.US, "%.2f", current.priceCentavos / 100.0) else ""
            )
        }
        var stockInput by remember(current) { mutableStateOf((current?.stockCount ?: 10L).toString()) }
        var unitLabel by remember(current) { mutableStateOf(current?.unitLabel?.ifBlank { "piece" } ?: "piece") }
        var imageBase64 by remember(current) { mutableStateOf(current?.imageBase64 ?: "") }
        var imageError by remember { mutableStateOf<String?>(null) }
        var active by remember(current) { mutableStateOf(current?.active ?: true) }

        val parsedPriceCentavos = CommissionCalculator.parsePesosToCentavos(priceInput)
        val parsedStock = stockInput.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingProduct = null
            },
            modifier = Modifier.testTag("product_editor_dialog"),
            title = { Text(if (isEdit) "Edit Product" else "Add Marketplace Product") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Product Name *") },
                        placeholder = { Text("e.g., Allan Universal Coinslot") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                    )
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProductCategories.ALL.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = brandModel,
                        onValueChange = { brandModel = it },
                        label = { Text("Brand / Model (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_brand_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = priceInput,
                            onValueChange = { priceInput = it },
                            label = { Text("Price (PHP) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("product_price_input")
                        )
                        OutlinedTextField(
                            value = stockInput,
                            onValueChange = { stockInput = it },
                            label = { Text("Stock Qty *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("product_stock_input")
                        )
                    }
                    OutlinedTextField(
                        value = unitLabel,
                        onValueChange = { unitLabel = it },
                        label = { Text("Unit (e.g., piece, set, meter)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description / Specs") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("product_desc_input")
                    )
                    PhotoSourcePickerButton(
                        label = if (imageBase64.isNotBlank()) "Change Product Photo" else "Add Product Photo (Camera / Gallery)",
                        onImageSelected = { uri ->
                            ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                                .onSuccess {
                                    imageBase64 = it
                                    imageError = null
                                }
                                .onFailure { imageError = it.localizedMessage }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "product_photo_picker_button"
                    )
                    if (imageError != null) {
                        Text(imageError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                    if (imageBase64.isNotBlank()) {
                        Base64ImagePreview(
                            base64Data = imageBase64,
                            contentDescription = "Product preview",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Visible in Customer Shop", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveProduct(
                            current?.id,
                            name.trim(),
                            category,
                            description.trim(),
                            brandModel.trim(),
                            parsedPriceCentavos,
                            parsedStock,
                            unitLabel.trim().ifBlank { "piece" },
                            imageBase64,
                            active
                        )
                        showCreateDialog = false
                        editingProduct = null
                    },
                    enabled = name.trim().length >= 2 && parsedPriceCentavos > 0L,
                    modifier = Modifier.testTag("save_product_button")
                ) {
                    Text(if (isEdit) "Save Product" else "Publish Product")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDialog = false
                    editingProduct = null
                }) { Text("Cancel") }
            }
        )
    }

    val prodToDelete = deleteTarget
    if (prodToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete \"${prodToDelete.name}\"?") },
            text = { Text("This removes the product from the marketplace catalog.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProduct(prodToDelete)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreateBannerDialog || editingBanner != null) {
        val currentBanner = editingBanner
        val isBannerEdit = currentBanner != null
        var title by remember(currentBanner) { mutableStateOf(currentBanner?.title ?: "") }
        var subtitle by remember(currentBanner) { mutableStateOf(currentBanner?.subtitle ?: "") }
        var badgeText by remember(currentBanner) { mutableStateOf(currentBanner?.badgeText?.ifBlank { "PROMO" } ?: "PROMO") }
        var linkUrl by remember(currentBanner) { mutableStateOf(currentBanner?.linkUrl ?: "") }
        var sortOrderInput by remember(currentBanner) { mutableStateOf((currentBanner?.sortOrder ?: 0L).toString()) }
        var imageBase64 by remember(currentBanner) { mutableStateOf(currentBanner?.imageBase64 ?: "") }
        var bannerImageError by remember { mutableStateOf<String?>(null) }
        var active by remember(currentBanner) { mutableStateOf(currentBanner?.active ?: true) }

        AlertDialog(
            onDismissRequest = {
                showCreateBannerDialog = false
                editingBanner = null
            },
            modifier = Modifier.testTag("banner_editor_dialog"),
            title = { Text(if (isBannerEdit) "Edit Promo Banner" else "Add Marketplace Banner") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Banner Headline *") },
                        placeholder = { Text("e.g., 10% OFF PisoWiFi Upgrade Bundles") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("banner_title_input")
                    )
                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { subtitle = it },
                        label = { Text("Subtitle / Promo Details") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("banner_subtitle_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = badgeText,
                            onValueChange = { badgeText = it },
                            label = { Text("Badge Label") },
                            placeholder = { Text("PROMO") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("banner_badge_input")
                        )
                        OutlinedTextField(
                            value = sortOrderInput,
                            onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 3) sortOrderInput = raw },
                            label = { Text("Order") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.6f).testTag("banner_sort_input")
                        )
                    }
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        label = { Text("Clickable Target URL (Optional)") },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("banner_link_input")
                    )
                    PhotoSourcePickerButton(
                        label = if (imageBase64.isNotBlank()) "Change Banner Image" else "Add Banner Image (Camera / Gallery)",
                        onImageSelected = { uri ->
                            ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                                .onSuccess {
                                    imageBase64 = it
                                    bannerImageError = null
                                }
                                .onFailure { bannerImageError = it.localizedMessage }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "banner_image_picker_button"
                    )
                    if (bannerImageError != null) {
                        Text(bannerImageError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                    if (imageBase64.isNotBlank()) {
                        Base64ImagePreview(
                            base64Data = imageBase64,
                            contentDescription = "Banner preview",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Visible to Customers", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveBanner(
                            currentBanner?.id,
                            title.trim(),
                            subtitle.trim(),
                            badgeText.trim().ifBlank { "PROMO" },
                            imageBase64,
                            linkUrl.trim(),
                            sortOrderInput.toLongOrNull() ?: 0L,
                            active
                        )
                        showCreateBannerDialog = false
                        editingBanner = null
                    },
                    enabled = title.trim().length >= 2,
                    modifier = Modifier.testTag("save_banner_button")
                ) {
                    Text(if (isBannerEdit) "Save Banner" else "Publish Banner")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateBannerDialog = false
                    editingBanner = null
                }) { Text("Cancel") }
            }
        )
    }

    val bannerToDelete = deleteBannerTarget
    if (bannerToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteBannerTarget = null },
            title = { Text("Delete Banner \"${bannerToDelete.title}\"?") },
            text = { Text("This removes the promotional banner from the customer marketplace.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBanner(bannerToDelete)
                        deleteBannerTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteBannerTarget = null }) { Text("Cancel") }
            }
        )
    }
}
