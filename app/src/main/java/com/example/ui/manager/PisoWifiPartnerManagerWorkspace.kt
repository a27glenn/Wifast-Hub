package com.example.ui.manager

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.example.util.LocalAppStrings
import com.example.util.RoleWorkflowFaqs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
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
    onRecordSale: (
        partner: PisoWifiPartner,
        amountCentavos: Long,
        description: String,
        activeUsersCount: Long,
        billsCentavos: Long,
        sharePercentOverride: Double?,
        logDateMillis: Long
    ) -> Unit,
    onUpdateFinancialConfig: (
        partner: PisoWifiPartner,
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        status: String,
        departmentId: String,
        effectiveDateMillis: Long
    ) -> Unit,
    onProcessPayout: (
        partner: PisoWifiPartner,
        amountCentavos: Long,
        method: String,
        referenceNumber: String,
        notes: String,
        paidAtMillis: Long
    ) -> Unit,
    onSavePartnerDepartment: (deptId: String, name: String, description: String, managerEmails: List<String>, active: Boolean) -> Unit,
    onUploadManagerPhoto: (String) -> Unit = {},
    onSaveManagerPhone: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    collectors: List<PartnerCollector> = emptyList(),
    collections: List<PartnerCollectionRecord> = emptyList(),
    currentManagerEmail: String = "",
    onSaveCollector: (
        collectorEmail: String,
        displayName: String,
        phone: String,
        slotNumber: Int,
        departmentId: String,
        status: String,
        notes: String
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteCollector: (PartnerCollector) -> Unit = {},
    onScheduleCollection: (
        partner: PisoWifiPartner,
        collector: PartnerCollector,
        scheduledDateMillis: Long,
        notes: String
    ) -> Unit = { _, _, _, _ -> },
    onResetManagerHistory: (partners: List<PisoWifiPartner>, resetCounters: Boolean) -> Unit = { _, _ -> },
    isAdmin: Boolean = false,
    onAdminReviewCollector: (PartnerCollector, String) -> Unit = { _, _ -> },
    onProcessPayoutWithGross: ((PisoWifiPartner, Long, String, String, String, Long, Long) -> Unit)? = null,
    branches: List<Branch> = emptyList()
) {
    val strings = LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var showCreatePartnerDialog by remember { mutableStateOf(false) }
    var saleDialogTarget by remember { mutableStateOf<PisoWifiPartner?>(null) }
    var configDialogTarget by remember { mutableStateOf<PisoWifiPartner?>(null) }
    var payoutDialogTarget by remember { mutableStateOf<PisoWifiPartner?>(null) }
    var showResetManagerHistoryDialog by remember { mutableStateOf(false) }

    val scopedPartners = remember(partners, currentManagerEmail, isAdmin, partnerDepartments, branches) {
        PisoWifiPartnerHelper.filterPartnersForPartnerManager(
            managerEmail = currentManagerEmail,
            isAdmin = isAdmin,
            partners = partners,
            partnerDepartments = partnerDepartments,
            branches = branches
        )
    }
    val scopedPartnerIds = remember(scopedPartners) { scopedPartners.map { it.id }.toSet() }
    val scopedSalesLogs = remember(salesLogs, scopedPartnerIds, isAdmin) {
        if (isAdmin) salesLogs else salesLogs.filter { it.partnerId in scopedPartnerIds }
    }
    val scopedPayouts = remember(payouts, scopedPartnerIds, isAdmin) {
        if (isAdmin) payouts else payouts.filter { it.partnerId in scopedPartnerIds }
    }
    val scopedCollections = remember(collections, scopedPartnerIds, isAdmin) {
        if (isAdmin) collections else collections.filter { it.partnerId in scopedPartnerIds || it.managerEmail.equals(currentManagerEmail.trim(), ignoreCase = true) }
    }

    val pendingCount = remember(scopedPartners) { scopedPartners.count { it.status.equals("PENDING", ignoreCase = true) } }
    val activeCount = remember(scopedPartners) { scopedPartners.count { it.status.equals("ACTIVE", ignoreCase = true) } }
    val totalLiability = remember(scopedPartners) { scopedPartners.sumOf { it.liabilityBalanceCentavos.coerceAtLeast(0L) } }
    val highRiskCount = remember(scopedPartners) {
        scopedPartners.count { it.liabilityBalanceCentavos >= it.highRiskThresholdCentavos.coerceAtLeast(10_000L) }
    }
    val activeCollectorsCount = remember(collectors) { collectors.count { it.isActive } }
    val pendingCollectorsCount = remember(collectors) { collectors.count { it.isPending } }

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
                text = { Text(if (pendingCount > 0) "Partners ($pendingCount pending)" else "Partners (${scopedPartners.size})") },
                icon = { Icon(Icons.Filled.Router, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_partners")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Text(
                        if (pendingCollectorsCount > 0) {
                            "Collectors ($activeCollectorsCount/${PisoWifiPartnerHelper.MAX_COLLECTORS_PER_PARTNER_MANAGER} • $pendingCollectorsCount pending)"
                        } else {
                            "Collectors ($activeCollectorsCount/${PisoWifiPartnerHelper.MAX_COLLECTORS_PER_PARTNER_MANAGER})"
                        }
                    )
                },
                icon = { Icon(Icons.Filled.Groups, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_collectors")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("History (${scopedSalesLogs.size + scopedCollections.size})") },
                icon = { Icon(Icons.Filled.Assessment, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_sales")
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Payouts (${scopedPayouts.size})") },
                icon = { Icon(Icons.Filled.Payments, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_payouts")
            )
            Tab(
                selected = selectedTab == 4,
                onClick = { selectedTab = 4 },
                text = { Text("Area & Profile (${partnerDepartments.size})") },
                icon = { Icon(Icons.Filled.AccountTree, contentDescription = null) },
                modifier = Modifier.testTag("partner_mgr_tab_depts")
            )
        }

        when (selectedTab) {
            0 -> {
                val filteredPartners = remember(scopedPartners, statusFilter, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    scopedPartners.filter { p ->
                        val matchesStatus = statusFilter == "ALL" || p.status.equals(statusFilter, ignoreCase = true)
                        val matchesQ = q.isEmpty() ||
                            p.customerName.lowercase().contains(q) ||
                            p.partnerCode.lowercase().contains(q) ||
                            p.cityArea.lowercase().contains(q) ||
                            p.branchName.lowercase().contains(q)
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
                        PartnerRevenuePerformanceCard(
                            partners = scopedPartners,
                            salesLogs = scopedSalesLogs,
                            payouts = scopedPayouts
                        )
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
                                            val resolvedBranchLabel = branches.firstOrNull { it.id == partner.branchId }?.name
                                                ?: partner.branchName
                                            if (resolvedBranchLabel.isNotBlank() || partner.assignedManagerEmail.isNotBlank()) {
                                                Text(
                                                    text = listOfNotNull(
                                                        resolvedBranchLabel.takeIf { it.isNotBlank() }?.let { "Branch: $it" },
                                                        partner.assignedManagerName.ifBlank { partner.assignedManagerEmail }
                                                            .takeIf { it.isNotBlank() }?.let { "Mgr: $it" }
                                                    ).joinToString(" • "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = WiFastBlue
                                                )
                                            }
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

                                    if (partner.lastShareDateMillis > 0L) {
                                        Text(
                                            text = "Latest Share: ${CurrencyFormatter.formatCentavos(partner.lastShareAmountCentavos)} (${partner.lastSharePercent.toInt()}%) • ${PisoWifiPartnerHelper.formatShortDate(partner.lastShareDateMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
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

                    item {
                        ExpandableWorkflowFaqCard(
                            title = "PisoWiFi Partner Manager FAQ",
                            items = RoleWorkflowFaqs.partnerManagerFaqs,
                            testTagPrefix = "partner_mgr_faq"
                        )
                    }
                }
            }

            1 -> PartnerCollectorsAndCollectionsTab(
                partners = scopedPartners,
                collectors = collectors,
                collections = scopedCollections,
                partnerDepartments = partnerDepartments,
                currentManagerEmail = currentManagerEmail,
                myManagerRecord = myManagerRecord,
                isBusy = isBusy,
                onSaveCollector = onSaveCollector,
                onDeleteCollector = onDeleteCollector,
                onScheduleCollection = onScheduleCollection,
                isAdmin = isAdmin,
                onAdminReviewCollector = onAdminReviewCollector
            )

            2 -> {
                val managerResetMap = remember(scopedPartners) {
                    scopedPartners.associate { it.id to it.managerHistoryResetAtMillis }
                }
                val unifiedManagerHistory = remember(scopedSalesLogs, scopedPayouts, scopedCollections, managerResetMap) {
                    PisoWifiPartnerHelper.buildUnifiedPartnerHistory(
                        salesLogs = scopedSalesLogs,
                        payouts = scopedPayouts,
                        collections = scopedCollections,
                        resetAtMillis = 0L
                    ).filter { entry ->
                        val resetAt = managerResetMap[entry.partnerId] ?: 0L
                        resetAt <= 0L || entry.dateMillis > resetAt
                    }
                }
                val (mgrTotalGrossC, mgrTotalSharedC) = remember(unifiedManagerHistory) {
                    PisoWifiPartnerHelper.summarizeHistoryTotals(unifiedManagerHistory)
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("partner_mgr_sales_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        PartnerRevenuePerformanceCard(
                            partners = scopedPartners,
                            salesLogs = scopedSalesLogs,
                            payouts = scopedPayouts
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.unifiedHistoryTitle} (${unifiedManagerHistory.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { showResetManagerHistoryDialog = true },
                                enabled = !isBusy && scopedPartners.isNotEmpty(),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("partner_mgr_reset_history_button")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.resetHistory)
                            }
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("partner_mgr_history_totals"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMetricCard(
                                title = strings.totalGrossAmountLabel,
                                value = CurrencyFormatter.formatCentavos(mgrTotalGrossC),
                                icon = Icons.Filled.Payments,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                title = strings.totalAmountSharedLabel,
                                value = CurrencyFormatter.formatCentavos(mgrTotalSharedC),
                                icon = Icons.Filled.Savings,
                                accentColor = WiFastEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (unifiedManagerHistory.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No history logs recorded yet",
                                subtitle = "Use \"Log Sale\" on any partner card or receive collector reports to view history."
                            )
                        }
                    } else {
                        items(unifiedManagerHistory, key = { it.id }) { entry ->
                            val badgeTone = when (entry.kind) {
                                "COLLECTION", "SALES_LOG" -> BadgeTone.SUCCESS
                                "RATE_UPDATE" -> BadgeTone.INFO
                                else -> BadgeTone.WARNING
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = CardDefaults.outlinedCardBorder()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                entry.partnerCode.ifBlank { entry.partnerId },
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                                fontWeight = FontWeight.Bold
                                            )
                                            GenericStatusBadge(entry.label, badgeTone)
                                        }
                                        Text(
                                            PisoWifiPartnerHelper.formatShortDate(entry.dateMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (entry.kind != "RATE_UPDATE") {
                                                Text(
                                                    "${strings.grossAmountField}: ${CurrencyFormatter.formatCentavos(entry.grossSalesCentavos)}" +
                                                        if (entry.billsCentavos > 0L) " • ${strings.billsField}: ${CurrencyFormatter.formatCentavos(entry.billsCentavos)}" else "",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
                                                )
                                            }
                                            if (entry.notes.isNotBlank()) {
                                                Text(entry.notes, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            if (entry.kind != "RATE_UPDATE") {
                                                Text(
                                                    strings.amountSharedField,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                if (entry.kind == "RATE_UPDATE") {
                                                    "${entry.sharePercent.toInt()}% Rate"
                                                } else {
                                                    "${CurrencyFormatter.formatCentavos(entry.shareEarnedCentavos)} (${entry.sharePercent.toInt()}%)"
                                                },
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                                color = WiFastEmerald
                                            )
                                        }
                                    }
                                    if (entry.actorName.isNotBlank()) {
                                        Text(
                                            "By ${entry.actorName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        ExpandableWorkflowFaqCard(
                            title = "PisoWiFi Partner Manager FAQ",
                            items = RoleWorkflowFaqs.partnerManagerFaqs,
                            testTagPrefix = "partner_mgr_sales_faq"
                        )
                    }
                }
            }

            3 -> {
                val payoutSummaryGrossC = remember(scopedPayouts) {
                    scopedPayouts.sumOf { pay ->
                        PisoWifiPartnerHelper.resolvePayoutGrossCentavos(
                            amountCentavos = pay.amountCentavos,
                            sharePercent = pay.sharePercent,
                            explicitGrossCentavos = pay.grossSalesCentavos
                        )
                    }
                }
                val payoutSummarySharedC = remember(scopedPayouts) {
                    scopedPayouts.sumOf { it.amountCentavos.coerceAtLeast(0L) }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("partner_mgr_payouts_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("${strings.payoutHistoryTitle} (${scopedPayouts.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("partner_mgr_payout_totals"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatMetricCard(
                                title = strings.totalGrossAmountLabel,
                                value = CurrencyFormatter.formatCentavos(payoutSummaryGrossC),
                                icon = Icons.Filled.Payments,
                                modifier = Modifier.weight(1f)
                            )
                            StatMetricCard(
                                title = strings.totalAmountSharedLabel,
                                value = CurrencyFormatter.formatCentavos(payoutSummarySharedC),
                                icon = Icons.Filled.Savings,
                                accentColor = WiFastEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (scopedPayouts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No partner payouts recorded",
                                subtitle = "Process payouts from any PisoWiFi Partner card."
                            )
                        }
                    } else {
                        items(scopedPayouts, key = { it.id }) { pay ->
                            val resolvedGrossC = PisoWifiPartnerHelper.resolvePayoutGrossCentavos(
                                amountCentavos = pay.amountCentavos,
                                sharePercent = pay.sharePercent,
                                explicitGrossCentavos = pay.grossSalesCentavos
                            )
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
                                        "${strings.grossAmountField}: ${CurrencyFormatter.formatCentavos(resolvedGrossC)} • ${strings.amountSharedField}: ${CurrencyFormatter.formatCentavos(pay.amountCentavos)} (${pay.sharePercent.toInt()}%)",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        color = WiFastEmerald
                                    )
                                    Text(
                                        "Via ${pay.method} • Ref: ${pay.referenceNumber.ifBlank { "N/A" }}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (pay.notes.isNotBlank()) {
                                        Text(pay.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    val dateText = if (pay.paidAtMillis > 0L) {
                                        PisoWifiPartnerHelper.formatShortDate(pay.paidAtMillis)
                                    } else {
                                        CurrencyFormatter.formatDate(pay.createdAt)
                                    }
                                    Text(
                                        dateText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            4 -> PartnerManagerDepartmentsAndProfileTab(
                partnerDepartments = partnerDepartments,
                branches = branches,
                currentManagerEmail = currentManagerEmail,
                isAdmin = isAdmin,
                myManagerRecord = myManagerRecord,
                isBusy = isBusy,
                onSaveDepartment = onSavePartnerDepartment,
                onUploadPhoto = onUploadManagerPhoto,
                onSavePhone = onSaveManagerPhone
            )
        }
    }

    if (showResetManagerHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showResetManagerHistoryDialog = false },
            title = { Text("Reset Partner Manager History?") },
            text = {
                Text(
                    "Choose whether to clear past history logs only (keeping partner ledger totals), or reset history AND zero out partner gross sales, share, and liability totals."
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onResetManagerHistory(scopedPartners, false)
                            showResetManagerHistoryDialog = false
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("History Only")
                    }
                    Button(
                        onClick = {
                            onResetManagerHistory(scopedPartners, true)
                            showResetManagerHistoryDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("partner_mgr_confirm_reset_all_button")
                    ) {
                        Text("Reset & Totals")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetManagerHistoryDialog = false }) { Text("Cancel") }
            }
        )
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
            onSubmit = { amountC, desc, activeUsers, billsC, sharePct, logDateMs ->
                onRecordSale(saleTarget, amountC, desc, activeUsers, billsC, sharePct, logDateMs)
                saleDialogTarget = null
            }
        )
    }

    val configTarget = configDialogTarget
    if (configTarget != null) {
        PartnerFinancialConfigDialog(
            partner = configTarget,
            partnerDepartments = partnerDepartments,
            isAdmin = isAdmin,
            onDismiss = { configDialogTarget = null },
            onSubmit = { share, fee, cycle, risk, milestone, minRating, status, deptId, effectiveDateMs ->
                onUpdateFinancialConfig(configTarget, share, fee, cycle, risk, milestone, minRating, status, deptId, effectiveDateMs)
                configDialogTarget = null
            }
        )
    }

    val payoutTarget = payoutDialogTarget
    if (payoutTarget != null) {
        PartnerPayoutDialog(
            partner = payoutTarget,
            onDismiss = { payoutDialogTarget = null },
            onSubmit = { amountC, grossC, method, ref, notes, paidAtMs ->
                val handler = onProcessPayoutWithGross
                if (handler != null) {
                    handler(payoutTarget, amountC, method, ref, notes, paidAtMs, grossC)
                } else {
                    onProcessPayout(payoutTarget, amountC, method, ref, notes, paidAtMs)
                }
                payoutDialogTarget = null
            }
        )
    }
}

@Composable
private fun PartnerManagerDepartmentsAndProfileTab(
    partnerDepartments: List<PartnerDepartment>,
    branches: List<Branch>,
    currentManagerEmail: String,
    isAdmin: Boolean,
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
    val normMgrEmail = currentManagerEmail.trim().lowercase()
    val assignedBranches = remember(branches, normMgrEmail, isAdmin) {
        if (isAdmin) branches else branches.filter { b -> b.partnerManagerEmails.any { it.trim().lowercase() == normMgrEmail } }
    }
    val visibleDepts = remember(partnerDepartments, normMgrEmail, isAdmin) {
        if (isAdmin) partnerDepartments else partnerDepartments.filter { d -> d.managerEmails.any { it.trim().lowercase() == normMgrEmail } }
    }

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

        if (isAdmin) {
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
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Assigned Branches & Area Coverage",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Partner Departments and Area Coverage are configured by Admin & Co-Admin. Your workspace only displays PisoWiFi partners assigned to your area coverage or branch.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (assignedBranches.isNotEmpty()) {
                            assignedBranches.forEach { b ->
                                val areas = (listOf(b.cityArea) + b.coverageAreas).filter { it.isNotBlank() }.distinct().joinToString(", ")
                                Text(
                                    "• ${b.name}: $areas",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WiFastBlue
                                )
                            }
                        }
                    }
                }
            }
        }

        items(visibleDepts, key = { it.id }) { dept ->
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
                        if (dept.branchName.isNotBlank()) {
                            Text("Branch: ${dept.branchName}", style = MaterialTheme.typography.labelSmall, color = WiFastBlue)
                        }
                        if (dept.coverageAreas.isNotEmpty()) {
                            Text("Coverage: ${dept.coverageAreas.joinToString(", ")}", style = MaterialTheme.typography.labelSmall)
                        }
                        if (dept.description.isNotBlank()) {
                            Text(dept.description, style = MaterialTheme.typography.bodySmall)
                        }
                        if (dept.managerEmails.isNotEmpty()) {
                            Text("Managers: ${dept.managerEmails.joinToString()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (isAdmin) {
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
    onSubmit: (
        amountCentavos: Long,
        description: String,
        activeUsersCount: Long,
        billsCentavos: Long,
        sharePercentOverride: Double?,
        logDateMillis: Long
    ) -> Unit
) {
    var dateInput by remember { mutableStateOf(PisoWifiPartnerHelper.formatDateIso(System.currentTimeMillis())) }
    var amountInput by remember { mutableStateOf("") }
    var billsInput by remember { mutableStateOf("0") }
    var shareInput by remember { mutableStateOf(partner.sharePercent.toInt().toString()) }
    var descInput by remember { mutableStateOf("PisoWiFi Coin/Voucher Sales") }
    var activeUsersInput by remember { mutableStateOf("0") }

    val grossC = CommissionCalculator.parsePesosToCentavos(amountInput)
    val billsC = CommissionCalculator.parsePesosToCentavos(billsInput).coerceAtLeast(0L)
    val sharePct = shareInput.toDoubleOrNull()?.coerceIn(5.0, 95.0) ?: partner.sharePercent
    val preview = PisoWifiPartnerHelper.computeCollectionBreakdown(grossC, billsC, sharePct)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Dated Sales — ${partner.partnerCode}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Partner: ${partner.customerName.ifBlank { partner.partnerCode }} (${partner.sharePercent.toInt()}% Share)",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = dateInput,
                    onValueChange = { dateInput = it },
                    label = { Text("Date (YYYY-MM-DD) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sale_date_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("Gross Sales (PHP) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = billsInput,
                        onValueChange = { billsInput = it },
                        label = { Text("Bills (PHP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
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
                        value = activeUsersInput,
                        onValueChange = { activeUsersInput = it },
                        label = { Text("Active Users") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Net: ${CurrencyFormatter.formatCentavos(preview.netCollectibleCentavos)} • Customer Share (${sharePct.toInt()}%): ${CurrencyFormatter.formatCentavos(preview.customerShareCentavos)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        color = WiFastEmerald,
                        modifier = Modifier.padding(10.dp)
                    )
                }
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
            Button(
                onClick = {
                    val dateMs = PisoWifiPartnerHelper.parseDateIsoToMillis(dateInput)
                    onSubmit(
                        grossC,
                        descInput,
                        activeUsersInput.toLongOrNull() ?: 0L,
                        billsC,
                        sharePct,
                        dateMs
                    )
                },
                enabled = grossC > 0L,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save Dated Sale")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PartnerFinancialConfigDialog(
    partner: PisoWifiPartner,
    partnerDepartments: List<PartnerDepartment>,
    isAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        status: String,
        departmentId: String,
        effectiveDateMillis: Long
    ) -> Unit
) {
    var effectiveDateInput by remember { mutableStateOf(PisoWifiPartnerHelper.formatDateIso(System.currentTimeMillis())) }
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
                OutlinedTextField(
                    value = effectiveDateInput,
                    onValueChange = { effectiveDateInput = it },
                    label = { Text("Effective Date (YYYY-MM-DD) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("terms_effective_date_input")
                )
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
                if (isAdmin && partnerDepartments.isNotEmpty()) {
                    Text("Department (Admin Segregation)", style = MaterialTheme.typography.labelMedium)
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
                        deptId,
                        PisoWifiPartnerHelper.parseDateIsoToMillis(effectiveDateInput)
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
    onSubmit: (amountCentavos: Long, grossSalesCentavos: Long, method: String, referenceNumber: String, notes: String, paidAtMillis: Long) -> Unit
) {
    val strings = LocalAppStrings.current
    val defaultAmount = partner.liabilityBalanceCentavos.coerceAtLeast(0L)
    val defaultGross = PisoWifiPartnerHelper.resolvePayoutGrossCentavos(
        amountCentavos = defaultAmount,
        sharePercent = partner.sharePercent
    )
    var paidDateInput by remember { mutableStateOf(PisoWifiPartnerHelper.formatDateIso(System.currentTimeMillis())) }
    var amountInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", defaultAmount / 100.0)) }
    var grossInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", defaultGross / 100.0)) }
    var grossEditedManually by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf("GCash") }
    var referenceInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.sendDatedPayout} — ${partner.partnerCode}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Current Liability: ${CurrencyFormatter.formatCentavos(partner.liabilityBalanceCentavos)} (${partner.sharePercent.toInt()}% Share)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = paidDateInput,
                    onValueChange = { paidDateInput = it },
                    label = { Text("Payout Date (YYYY-MM-DD) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payout_date_input")
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { nextAmt ->
                        amountInput = nextAmt
                        if (!grossEditedManually) {
                            val parsedAmt = CommissionCalculator.parsePesosToCentavos(nextAmt)
                            val derivedGross = PisoWifiPartnerHelper.resolvePayoutGrossCentavos(parsedAmt, partner.sharePercent)
                            grossInput = String.format(Locale.US, "%.2f", derivedGross / 100.0)
                        }
                    },
                    label = { Text(strings.payoutAmountLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payout_amount_input")
                )
                OutlinedTextField(
                    value = grossInput,
                    onValueChange = {
                        grossEditedManually = true
                        grossInput = it
                    },
                    label = { Text(strings.payoutGrossLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payout_gross_input")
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
            val grossC = CommissionCalculator.parsePesosToCentavos(grossInput).let {
                if (it > 0L) it else PisoWifiPartnerHelper.resolvePayoutGrossCentavos(amountC, partner.sharePercent)
            }
            Button(
                onClick = {
                    val ms = PisoWifiPartnerHelper.parseDateIsoToMillis(paidDateInput)
                    onSubmit(amountC, grossC, method, referenceInput, notesInput, ms)
                },
                enabled = amountC > 0L,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(strings.sendDatedPayout)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PartnerRevenuePerformanceCard(
    partners: List<PisoWifiPartner>,
    salesLogs: List<PartnerSalesLog>,
    payouts: List<PartnerPayout>
) {
    val totalGrossCentavos = remember(salesLogs, partners) {
        val logSum = salesLogs.sumOf { it.grossSalesCentavos.coerceAtLeast(0L) }
        if (logSum > 0L) logSum else partners.sumOf { it.totalSalesCentavos.coerceAtLeast(0L) }
    }
    val totalShareCentavos = remember(salesLogs, partners) {
        val shareSum = salesLogs.sumOf { it.shareEarnedCentavos.coerceAtLeast(0L) }
        if (shareSum > 0L) shareSum else partners.sumOf { it.totalShareCentavos.coerceAtLeast(0L) }
    }
    val totalPaidOutCentavos = remember(payouts, partners) {
        val paySum = payouts.sumOf { it.amountCentavos.coerceAtLeast(0L) }
        if (paySum > 0L) paySum else partners.sumOf { it.totalPaidOutCentavos.coerceAtLeast(0L) }
    }

    val monthlyBuckets = remember(salesLogs, payouts) {
        val cal = Calendar.getInstance()
        val fmt = SimpleDateFormat("MMM", Locale.US)
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val windows = (5 downTo 0).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -offset) }
            Triple(keyFmt.format(c.time), fmt.format(c.time), c)
        }
        val salesByMonth = mutableMapOf<String, Long>()
        val shareByMonth = mutableMapOf<String, Long>()
        salesLogs.forEach { log ->
            val key = keyFmt.format(log.createdAt?.toDate() ?: Calendar.getInstance().time)
            salesByMonth[key] = (salesByMonth[key] ?: 0L) + log.grossSalesCentavos.coerceAtLeast(0L)
            shareByMonth[key] = (shareByMonth[key] ?: 0L) + log.shareEarnedCentavos.coerceAtLeast(0L)
        }
        payouts.forEach { pay ->
            val key = keyFmt.format(pay.createdAt?.toDate() ?: Calendar.getInstance().time)
            if ((shareByMonth[key] ?: 0L) == 0L) {
                shareByMonth[key] = (shareByMonth[key] ?: 0L) + pay.amountCentavos.coerceAtLeast(0L)
            }
        }
        windows.map { (key, label, _) ->
            Triple(label, salesByMonth[key] ?: 0L, shareByMonth[key] ?: 0L)
        }
    }

    val topPartners = remember(partners) {
        partners.sortedByDescending { it.totalSalesCentavos }.take(4)
    }
    val maxVal = remember(monthlyBuckets) {
        monthlyBuckets.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(100L) ?: 100L
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("partner_revenue_dashboard_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Revenue Performance Dashboard",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "6-Month Gross Machine Sales vs Partner Net Share",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GenericStatusBadge(
                    label = "${partners.size} Sites",
                    tone = BadgeTone.INFO
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Gross Sales", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            CurrencyFormatter.formatCentavos(totalGrossCentavos),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = WiFastBlue
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Partner Share", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            CurrencyFormatter.formatCentavos(totalShareCentavos),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = WiFastEmerald
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Paid Out", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            CurrencyFormatter.formatCentavos(totalPaidOutCentavos),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (totalGrossCentavos <= 0L && totalShareCentavos <= 0L && totalPaidOutCentavos <= 0L) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No PisoWiFi machine sales logged yet. Record a sale on any partner card to visualize monthly revenue bars.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .testTag("partner_revenue_canvas")
                ) {
                    val count = monthlyBuckets.size.coerceAtLeast(1)
                    val groupWidth = size.width / count.toFloat()
                    val barWidth = (groupWidth * 0.28f).coerceAtMost(28.dp.toPx())
                    val gap = (groupWidth * 0.08f).coerceAtLeast(4.dp.toPx())
                    val baselineY = size.height - 6.dp.toPx()
                    val usableHeight = (baselineY - 8.dp.toPx()).coerceAtLeast(24f)

                    drawLine(
                        color = trackColor,
                        start = Offset(0f, baselineY),
                        end = Offset(size.width, baselineY),
                        strokeWidth = 1.5.dp.toPx()
                    )

                    monthlyBuckets.forEachIndexed { idx, (_, grossC, shareC) ->
                        val cx = (idx + 0.5f) * groupWidth
                        val grossH = ((grossC.toFloat() / maxVal.toFloat()) * usableHeight)
                            .coerceAtLeast(if (grossC > 0L) 6.dp.toPx() else 2.dp.toPx())
                        val shareH = ((shareC.toFloat() / maxVal.toFloat()) * usableHeight)
                            .coerceAtLeast(if (shareC > 0L) 6.dp.toPx() else 2.dp.toPx())

                        drawRoundRect(
                            color = WiFastBlue,
                            topLeft = Offset(cx - barWidth - gap * 0.5f, baselineY - grossH),
                            size = Size(barWidth, grossH),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                        drawRoundRect(
                            color = WiFastEmerald,
                            topLeft = Offset(cx + gap * 0.5f, baselineY - shareH),
                            size = Size(barWidth, shareH),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    monthlyBuckets.forEach { (label, _, _) ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("■ Gross Sales", style = MaterialTheme.typography.labelSmall, color = WiFastBlue, fontWeight = FontWeight.SemiBold)
                    Text("■ Partner Share", style = MaterialTheme.typography.labelSmall, color = WiFastEmerald, fontWeight = FontWeight.SemiBold)
                }
            }

            if (topPartners.isNotEmpty()) {
                HorizontalDivider()
                Text("Top PisoWiFi Partner Revenue", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                topPartners.forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${p.customerName.ifBlank { p.partnerCode }} (${p.cityArea})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = CurrencyFormatter.formatCentavos(p.totalSalesCentavos),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

