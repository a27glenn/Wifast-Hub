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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastBlue
import com.example.ui.theme.WiFastEmerald
import com.example.ui.theme.WiFastRose
import com.example.util.CommissionCalculator
import com.example.util.CurrencyFormatter
import com.example.util.ImageAttachmentUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun PisoWifiPartnerManagerWorkspace(
    partners: List<PisoWifiPartner>,
    salesLogs: List<PartnerSalesLog>,
    payouts: List<PartnerPayout>,
    partnerDepartments: List<PartnerDepartment>,
    users: List<UserProfile>,
    myManagerRecord: ManagerRecord?,
    isBusy: Boolean,
    onUpdatePartnerStatus: (partnerId: String, newStatus: String) -> Unit,
    onCreateOrGrantPartner: (
        ownerUid: String,
        ownerName: String,
        ownerEmail: String,
        cityArea: String,
        departmentId: String,
        machineCount: Long,
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        notes: String
    ) -> Unit,
    onRecordSale: (partner: PisoWifiPartner, amountCentavos: Long, description: String, activeUsersCount: Long) -> Unit,
    onUpdateFinancialConfig: (
        partner: PisoWifiPartner,
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        status: String,
        departmentId: String
    ) -> Unit,
    onProcessPayout: (partner: PisoWifiPartner, amountCentavos: Long, method: String, referenceNumber: String, notes: String) -> Unit,
    onSavePartnerDepartment: (deptId: String, name: String, description: String, managerEmails: List<String>, active: Boolean) -> Unit,
    onUploadManagerPhoto: (String) -> Unit = {},
    onSaveManagerPhone: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var showCreatePartnerDialog by remember { mutableStateOf(false) }
    var saleDialogTarget by remember { mutableStateOf<PisoWifiPartner?>(null) }
    var configDialogTarget by remember { mutableStateOf<PisoWifiPartner?>(null) }
    var payoutDialogTarget by remember { mutableStateOf<PisoWifiPartner?>(null) }

    val pendingCount = remember(partners) { partners.count { it.status.equals("PENDING", ignoreCase = true) } }
    val activeCount = remember(partners) { partners.count { it.status.equals("ACTIVE", ignoreCase = true) } }
    val totalLiability = remember(partners) { partners.sumOf { it.liabilityBalanceCentavos.coerceAtLeast(0L) } }
    val highRiskCount = remember(partners) {
        partners.count { it.liabilityBalanceCentavos >= it.highRiskThresholdCentavos.coerceAtLeast(10_000L) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("partner_manager_workspace")
    ) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(if (pendingCount > 0) "Partners ($pendingCount pending)" else "Partners (${partners.size})") },
                icon = { Icon(Icons.Filled.Router, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_partners")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Sales Logs (${salesLogs.size})") },
                icon = { Icon(Icons.Filled.Assessment, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_sales")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Payouts (${payouts.size})") },
                icon = { Icon(Icons.Filled.Payments, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_payouts")
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Partner Depts (${partnerDepartments.size})") },
                icon = { Icon(Icons.Filled.AccountTree, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_depts")
            )
        }

        when (selectedTab) {
            0 -> {
                val filteredPartners = remember(partners, statusFilter, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    partners.filter { p ->
                        val matchesStatus = statusFilter == "ALL" || p.status.equals(statusFilter, ignoreCase = true)
                        val matchesQ = q.isEmpty() ||
                            p.customerName.lowercase().contains(q) ||
                            p.partnerCode.lowercase().contains(q) ||
                            p.cityArea.lowercase().contains(q)
                        matchesStatus && matchesQ
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("partner_mgr_partners_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                            border = CardDefaults.outlinedCardBorder()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "PisoWiFi Business Partner Hub",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Dedicated workspace for PisoWiFi partner onboarding, sales logs, liability alerts & payouts.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    GenericStatusBadge("PARTNER MGR", BadgeTone.INFO)
                                }
                                Button(
                                    onClick = { showCreatePartnerDialog = true },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("partner_mgr_add_partner_button")
                                ) {
                                    Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Add / Configure PisoWiFi Partner")
                                }
                            }
                        }
                    }

                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatMetricCard("Active", activeCount.toString(), Icons.Filled.CheckCircle, WiFastEmerald, Modifier.weight(1f))
                            StatMetricCard("Pending", pendingCount.toString(), Icons.Filled.PendingActions, WiFastAmber, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatMetricCard("Liability", CurrencyFormatter.formatCentavos(totalLiability), Icons.Filled.AccountBalanceWallet, WiFastBlue, Modifier.weight(1f))
                            StatMetricCard("High Risk", highRiskCount.toString(), Icons.Filled.Warning, WiFastRose, Modifier.weight(1f))
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search partner name, WFP code, or city...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("partner_mgr_search_input")
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("ALL" to "All", "PENDING" to "Pending", "ACTIVE" to "Active", "SUSPENDED" to "Suspended").forEach { (key, label) ->
                                FilterChip(
                                    selected = statusFilter == key,
                                    onClick = { statusFilter = key },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    if (filteredPartners.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No PisoWiFi partners found",
                                subtitle = "Customer PisoWiFi Partner applications or granted partner accounts will appear here."
                            )
                        }
                    } else {
                        items(filteredPartners, key = { it.id }) { partner ->
                            val isHighRisk = partner.liabilityBalanceCentavos >= partner.highRiskThresholdCentavos.coerceAtLeast(10_000L)
                            val tone = when (partner.status.uppercase()) {
                                "ACTIVE" -> BadgeTone.SUCCESS
                                "SUSPENDED" -> BadgeTone.DANGER
                                else -> BadgeTone.WARNING
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = CardDefaults.outlinedCardBorder(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("partner_mgr_card_${partner.id}")
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                                text = "${partner.cityArea} • ${partner.machineCount} unit(s) • ${partner.sharePercent.toInt()}% Share • ${partner.tier}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            GenericStatusBadge(label = partner.status, tone = tone)
                                            if (isHighRisk) {
                                                GenericStatusBadge(label = "HIGH RISK", tone = BadgeTone.DANGER)
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Sales: ${CurrencyFormatter.formatCentavos(partner.totalSalesCentavos)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono)
                                        )
                                        Text(
                                            text = "Liability: ${CurrencyFormatter.formatCentavos(partner.liabilityBalanceCentavos)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                            color = if (isHighRisk) WiFastRose else WiFastEmerald
                                        )
                                    }

                                    if (partner.machineSerials.isNotEmpty()) {
                                        Text(
                                            text = "Serials: ${partner.machineSerials.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (partner.status.equals("PENDING", ignoreCase = true)) {
                                            Button(
                                                onClick = { onUpdatePartnerStatus(partner.id, "ACTIVE") },
                                                enabled = !isBusy,
                                                colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("partner_mgr_approve_${partner.id}")
                                            ) {
                                                Text("Approve Partner")
                                            }
                                        } else if (partner.status.equals("ACTIVE", ignoreCase = true)) {
                                            OutlinedButton(
                                                onClick = { onUpdatePartnerStatus(partner.id, "SUSPENDED") },
                                                enabled = !isBusy,
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Suspend", color = MaterialTheme.colorScheme.error)
                                            }
                                        } else {
                                            Button(
                                                onClick = { onUpdatePartnerStatus(partner.id, "ACTIVE") },
                                                enabled = !isBusy,
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Reactivate")
                                            }
                                        }

                                        FilledTonalButton(
                                            onClick = { saleDialogTarget = partner },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("partner_mgr_log_sale_${partner.id}")
                                        ) {
                                            Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Log Sale")
                                        }

                                        FilledTonalButton(
                                            onClick = { payoutDialogTarget = partner },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("partner_mgr_payout_${partner.id}")
                                        ) {
                                            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Payout")
                                        }

                                        OutlinedButton(
                                            onClick = { configDialogTarget = partner },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("partner_mgr_config_${partner.id}")
                                        ) {
                                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Terms")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("partner_mgr_sales_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("PisoWiFi Sales Logs (${salesLogs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (salesLogs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No sales logs recorded yet",
                                subtitle = "Use \"Log Sale\" on any PisoWiFi partner card to record machine sales."
                            )
                        }
                    } else {
                        items(salesLogs, key = { it.id }) { log ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = CardDefaults.outlinedCardBorder()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            log.partnerCode.ifBlank { log.partnerId },
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Gross: ${CurrencyFormatter.formatCentavos(log.grossSalesCentavos)}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono)
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            log.notes.ifBlank { log.description.ifBlank { "Machine sales entry" } },
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "Share: ${CurrencyFormatter.formatCentavos(log.shareEarnedCentavos)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = WiFastEmerald
                                        )
                                    }
                                    Text(
                                        "${CurrencyFormatter.formatDate(log.createdAt)} • ${log.recordedByName.ifBlank { "Partner Manager" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("partner_mgr_payouts_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("Partner Payout History (${payouts.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (payouts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No partner payouts recorded",
                                subtitle = "Process payouts from any PisoWiFi Partner card."
                            )
                        }
                    } else {
                        items(payouts, key = { it.id }) { pay ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = CardDefaults.outlinedCardBorder()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "${pay.partnerName.ifBlank { pay.partnerCode }} (${pay.partnerCode})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        GenericStatusBadge(pay.status, if (pay.status == "PAID") BadgeTone.SUCCESS else BadgeTone.WARNING)
                                    }
                                    Text(
                                        "${CurrencyFormatter.formatCentavos(pay.amountCentavos)} via ${pay.method} • Ref: ${pay.referenceNumber.ifBlank { "N/A" }}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (pay.notes.isNotBlank()) {
                                        Text(pay.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        CurrencyFormatter.formatDate(pay.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            3 -> PartnerManagerDepartmentsAndProfileTab(
                partnerDepartments = partnerDepartments,
                myManagerRecord = myManagerRecord,
                isBusy = isBusy,
                onSaveDepartment = onSavePartnerDepartment,
                onUploadPhoto = onUploadManagerPhoto,
                onSavePhone = onSaveManagerPhone
            )
        }
    }

    if (showCreatePartnerDialog) {
        CreatePisoWifiPartnerDialog(
            users = users,
            partnerDepartments = partnerDepartments,
            onDismiss = { showCreatePartnerDialog = false },
            onSubmit = { uid, name, email, city, deptId, units, share, fee, cycle, risk, milestone, minRating, notes ->
                onCreateOrGrantPartner(uid, name, email, city, deptId, units, share, fee, cycle, risk, milestone, minRating, notes)
                showCreatePartnerDialog = false
            }
        )
    }

    val saleTarget = saleDialogTarget
    if (saleTarget != null) {
        RecordPartnerSaleDialog(
            partner = saleTarget,
            onDismiss = { saleDialogTarget = null },
            onSubmit = { amountC, desc, activeUsers ->
                onRecordSale(saleTarget, amountC, desc, activeUsers)
                saleDialogTarget = null
            }
        )
    }

    val configTarget = configDialogTarget
    if (configTarget != null) {
        PartnerFinancialConfigDialog(
            partner = configTarget,
            partnerDepartments = partnerDepartments,
            onDismiss = { configDialogTarget = null },
            onSubmit = { share, fee, cycle, risk, milestone, minRating, status, deptId ->
                onUpdateFinancialConfig(configTarget, share, fee, cycle, risk, milestone, minRating, status, deptId)
                configDialogTarget = null
            }
        )
    }

    val payoutTarget = payoutDialogTarget
    if (payoutTarget != null) {
        PartnerPayoutDialog(
            partner = payoutTarget,
            onDismiss = { payoutDialogTarget = null },
            onSubmit = { amountC, method, ref, notes ->
                onProcessPayout(payoutTarget, amountC, method, ref, notes)
                payoutDialogTarget = null
            }
        )
    }
}

@Composable
private fun PartnerManagerDepartmentsAndProfileTab(
    partnerDepartments: List<PartnerDepartment>,
    myManagerRecord: ManagerRecord?,
    isBusy: Boolean,
    onSaveDepartment: (deptId: String, name: String, description: String, managerEmails: List<String>, active: Boolean) -> Unit,
    onUploadPhoto: (String) -> Unit,
    onSavePhone: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editingDeptId by remember { mutableStateOf("") }
    var deptName by remember { mutableStateOf("") }
    var deptDesc by remember { mutableStateOf("") }
    var deptEmails by remember { mutableStateOf(myManagerRecord?.email.orEmpty()) }
    var deptActive by remember { mutableStateOf(true) }
    var phoneInput by remember(myManagerRecord?.phone) { mutableStateOf(myManagerRecord?.phone.orEmpty()) }
    var photoStatus by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("partner_mgr_depts_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (myManagerRecord != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatar(
                                displayName = myManagerRecord.displayName,
                                photoBase64 = myManagerRecord.photoBase64,
                                size = 48.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(myManagerRecord.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(myManagerRecord.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text("Role: PisoWiFi Partner Manager", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                label = { Text("Manager Contact #") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onSavePhone(phoneInput) },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Save")
                            }
                        }
                        PhotoSourcePickerButton(
                            label = "Update Profile Photo",
                            onImageSelected = { uri ->
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                                    }
                                    res.onSuccess {
                                        onUploadPhoto(it)
                                        photoStatus = "Profile photo updated."
                                    }.onFailure {
                                        photoStatus = it.localizedMessage
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (photoStatus != null) {
                            Text(photoStatus ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (editingDeptId.isBlank()) "Create Partner Department" else "Edit Partner Department",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = deptName,
                        onValueChange = { deptName = it },
                        label = { Text("Partner Department Name *") },
                        placeholder = { Text("e.g., Cebu North PisoWiFi Partners") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("partner_dept_name_input")
                    )
                    OutlinedTextField(
                        value = deptDesc,
                        onValueChange = { deptDesc = it },
                        label = { Text("Coverage / Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = deptEmails,
                        onValueChange = { deptEmails = it },
                        label = { Text("Manager Emails (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = deptActive, onCheckedChange = { deptActive = it })
                    }
                    Button(
                        onClick = {
                            val emails = deptEmails.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
                            onSaveDepartment(editingDeptId, deptName.trim(), deptDesc.trim(), emails, deptActive)
                            editingDeptId = ""
                            deptName = ""
                            deptDesc = ""
                        },
                        enabled = !isBusy && deptName.trim().length >= 2,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_partner_dept_button")
                    ) {
                        Text(if (editingDeptId.isBlank()) "Save Partner Department" else "Update Partner Department")
                    }
                }
            }
        }

        items(partnerDepartments, key = { it.id }) { dept ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dept.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (dept.description.isNotBlank()) {
                            Text(dept.description, style = MaterialTheme.typography.bodySmall)
                        }
                        if (dept.managerEmails.isNotEmpty()) {
                            Text("Managers: ${dept.managerEmails.joinToString()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    TextButton(
                        onClick = {
                            editingDeptId = dept.id
                            deptName = dept.name
                            deptDesc = dept.description
                            deptEmails = dept.managerEmails.joinToString(", ")
                            deptActive = dept.active
                        }
                    ) {
                        Text("Edit")
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatePisoWifiPartnerDialog(
    users: List<UserProfile>,
    partnerDepartments: List<PartnerDepartment>,
    onDismiss: () -> Unit,
    onSubmit: (
        ownerUid: String,
        ownerName: String,
        ownerEmail: String,
        cityArea: String,
        departmentId: String,
        machineCount: Long,
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        notes: String
    ) -> Unit
) {
    val selectableUsers = remember(users) { users.filter { it.uid.isNotBlank() || it.id.isNotBlank() } }
    var selectedUser by remember { mutableStateOf(selectableUsers.firstOrNull()) }
    var ownerNameInput by remember { mutableStateOf(selectableUsers.firstOrNull()?.displayName.orEmpty()) }
    var cityInput by remember { mutableStateOf(selectableUsers.firstOrNull()?.city.orEmpty().ifBlank { "Metro Manila" }) }
    var selectedDeptId by remember { mutableStateOf(partnerDepartments.firstOrNull()?.id.orEmpty()) }
    var unitsInput by remember { mutableStateOf("1") }
    var shareInput by remember { mutableStateOf("60") }
    var feeInput by remember { mutableStateOf("500.00") }
    var cycle by remember { mutableStateOf("MONTHLY") }
    var riskInput by remember { mutableStateOf("10000.00") }
    var milestoneInput by remember { mutableStateOf("5000.00") }
    var notesInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add / Configure PisoWiFi Partner") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (selectableUsers.isNotEmpty()) {
                    Text("Select Registered User *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        selectableUsers.take(15).forEach { u ->
                            val uid = u.uid.ifBlank { u.id }
                            FilterChip(
                                selected = (selectedUser?.uid?.ifBlank { selectedUser?.id } == uid),
                                onClick = {
                                    selectedUser = u
                                    ownerNameInput = u.displayName.ifBlank { u.email }
                                    if (u.city.isNotBlank()) cityInput = u.city
                                },
                                label = { Text(u.displayName.ifBlank { u.email }) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = ownerNameInput,
                    onValueChange = { ownerNameInput = it },
                    label = { Text("Partner Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cityInput,
                    onValueChange = { cityInput = it },
                    label = { Text("City / Barangay *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unitsInput,
                        onValueChange = { unitsInput = it },
                        label = { Text("Machines") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = shareInput,
                        onValueChange = { shareInput = it },
                        label = { Text("Share %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = feeInput,
                        onValueChange = { feeInput = it },
                        label = { Text("Service Fee (PHP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = riskInput,
                        onValueChange = { riskInput = it },
                        label = { Text("Risk Limit (PHP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = milestoneInput,
                    onValueChange = { milestoneInput = it },
                    label = { Text("Auto-Payout Milestone (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WEEKLY", "BIWEEKLY", "MONTHLY").forEach { c ->
                        FilterChip(selected = cycle == c, onClick = { cycle = c }, label = { Text(c) })
                    }
                }
                if (partnerDepartments.isNotEmpty()) {
                    Text("Partner Department", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        partnerDepartments.filter { it.active }.forEach { dept ->
                            FilterChip(
                                selected = selectedDeptId == dept.id,
                                onClick = { selectedDeptId = dept.id },
                                label = { Text(dept.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val targetUid = selectedUser?.uid?.ifBlank { selectedUser?.id }.orEmpty()
            Button(
                onClick = {
                    onSubmit(
                        targetUid,
                        ownerNameInput.trim(),
                        selectedUser?.email.orEmpty(),
                        cityInput.trim(),
                        selectedDeptId,
                        unitsInput.toLongOrNull()?.coerceIn(1L, 100L) ?: 1L,
                        shareInput.toDoubleOrNull()?.coerceIn(5.0, 95.0) ?: 60.0,
                        CommissionCalculator.parsePesosToCentavos(feeInput).coerceAtLeast(0L),
                        cycle,
                        CommissionCalculator.parsePesosToCentavos(riskInput).coerceAtLeast(10_000L),
                        CommissionCalculator.parsePesosToCentavos(milestoneInput).coerceAtLeast(10_000L),
                        4.2,
                        notesInput.trim()
                    )
                },
                enabled = targetUid.isNotBlank() && cityInput.trim().length >= 2,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save Partner")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecordPartnerSaleDialog(
    partner: PisoWifiPartner,
    onDismiss: () -> Unit,
    onSubmit: (amountCentavos: Long, description: String, activeUsersCount: Long) -> Unit
) {
    var amountInput by remember { mutableStateOf("") }
    var descInput by remember { mutableStateOf("PisoWiFi Coin/Voucher Sales") }
    var activeUsersInput by remember { mutableStateOf("0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Sales — ${partner.partnerCode}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Partner: ${partner.customerName.ifBlank { partner.partnerCode }} (${partner.sharePercent.toInt()}% Share)",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Gross Sales Amount (PHP) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = activeUsersInput,
                    onValueChange = { activeUsersInput = it },
                    label = { Text("Active Users Count") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = descInput,
                    onValueChange = { descInput = it },
                    label = { Text("Description / Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val amountC = CommissionCalculator.parsePesosToCentavos(amountInput)
            Button(
                onClick = { onSubmit(amountC, descInput, activeUsersInput.toLongOrNull() ?: 0L) },
                enabled = amountC > 0L,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save Sale")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PartnerFinancialConfigDialog(
    partner: PisoWifiPartner,
    partnerDepartments: List<PartnerDepartment>,
    onDismiss: () -> Unit,
    onSubmit: (
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        status: String,
        departmentId: String
    ) -> Unit
) {
    var shareInput by remember { mutableStateOf(partner.sharePercent.toInt().toString()) }
    var feeInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", partner.baseServiceFeeCentavos / 100.0)) }
    var cycle by remember { mutableStateOf(partner.paymentCycle.ifBlank { "MONTHLY" }) }
    var riskInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", partner.highRiskThresholdCentavos / 100.0)) }
    var milestoneInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", partner.autoPayoutMilestoneCentavos / 100.0)) }
    var status by remember { mutableStateOf(partner.status.ifBlank { "ACTIVE" }) }
    var deptId by remember { mutableStateOf(partner.departmentId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Terms — ${partner.partnerCode}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shareInput,
                        onValueChange = { shareInput = it },
                        label = { Text("Share %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = feeInput,
                        onValueChange = { feeInput = it },
                        label = { Text("Base Fee (PHP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = riskInput,
                        onValueChange = { riskInput = it },
                        label = { Text("High-Risk Limit") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = milestoneInput,
                        onValueChange = { milestoneInput = it },
                        label = { Text("Milestone") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Payment Cycle", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WEEKLY", "BIWEEKLY", "MONTHLY").forEach { c ->
                        FilterChip(selected = cycle == c, onClick = { cycle = c }, label = { Text(c) })
                    }
                }
                Text("Account Status", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ACTIVE", "PENDING", "SUSPENDED").forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                    }
                }
                if (partnerDepartments.isNotEmpty()) {
                    Text("Department", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        partnerDepartments.forEach { d ->
                            FilterChip(selected = deptId == d.id, onClick = { deptId = d.id }, label = { Text(d.name) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        shareInput.toDoubleOrNull()?.coerceIn(5.0, 95.0) ?: partner.sharePercent,
                        CommissionCalculator.parsePesosToCentavos(feeInput).coerceAtLeast(0L),
                        cycle,
                        CommissionCalculator.parsePesosToCentavos(riskInput).coerceAtLeast(10_000L),
                        CommissionCalculator.parsePesosToCentavos(milestoneInput).coerceAtLeast(10_000L),
                        4.2,
                        status,
                        deptId
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Update Terms")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PartnerPayoutDialog(
    partner: PisoWifiPartner,
    onDismiss: () -> Unit,
    onSubmit: (amountCentavos: Long, method: String, referenceNumber: String, notes: String) -> Unit
) {
    val defaultAmount = partner.liabilityBalanceCentavos.coerceAtLeast(0L)
    var amountInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", defaultAmount / 100.0)) }
    var method by remember { mutableStateOf("GCash") }
    var referenceInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payout — ${partner.partnerCode}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Current Liability: ${CurrencyFormatter.formatCentavos(partner.liabilityBalanceCentavos)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Payout Amount (PHP) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("GCash", "Bank Transfer", "Cash").forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
                OutlinedTextField(
                    value = referenceInput,
                    onValueChange = { referenceInput = it },
                    label = { Text("Reference #") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val amountC = CommissionCalculator.parsePesosToCentavos(amountInput)
            Button(
                onClick = { onSubmit(amountC, method, referenceInput, notesInput) },
                enabled = amountC > 0L,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Record Payout")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
