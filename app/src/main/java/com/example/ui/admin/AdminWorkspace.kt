package com.example.ui.admin

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.*
import com.example.notifications.SoundAlertPlayer
import com.example.ui.components.*
import com.example.ui.manager.ManagerPartnersAndBranchesTab
import com.example.ui.theme.*
import com.example.util.CommissionCalculator
import com.example.util.CurrencyFormatter
import com.example.util.WorkflowEngine
import com.example.viewmodel.MarketplaceViewModel
import com.example.viewmodel.ReportPeriod
import java.util.Locale

@Composable
fun AdminWorkspace(
    viewModel: MarketplaceViewModel,
    users: List<UserProfile>,
    technicians: List<TechnicianProfile>,
    jobs: List<RepairJob>,
    payments: List<PaymentRecord>,
    ledger: List<CommissionEntry>,
    payouts: List<PayoutRequest>,
    disputes: List<Dispute>,
    auditLogs: List<AuditLog>,
    settings: PlatformSettings,
    isBusy: Boolean,
    onOpenJob: (String) -> Unit,
    modifier: Modifier = Modifier,
    managers: List<ManagerRecord> = emptyList(),
    categories: List<RepairCategoryItem> = RepairCategories.DEFAULT_ITEMS,
    departments: List<Department> = emptyList(),
    products: List<ProductItem> = emptyList(),
    productOrders: List<ProductOrder> = emptyList(),
    affiliateReferrals: List<AffiliateReferral> = emptyList(),
    banners: List<MarketplaceBanner> = emptyList(),
    partnerCollectors: List<PartnerCollector> = emptyList(),
    onReviewPartnerCollector: (PartnerCollector, String) -> Unit = { _, _ -> },
    onDeletePartnerCollector: (PartnerCollector) -> Unit = {},
    branches: List<Branch> = emptyList(),
    pisoWifiPartners: List<PisoWifiPartner> = emptyList(),
    partnerDepartments: List<PartnerDepartment> = emptyList(),
    visitorSessions: List<VisitorSession> = emptyList(),
    onClearOfflineVisitors: () -> Unit = {},
    announcements: List<Announcement> = emptyList(),
    onSendAnnouncement: (title: String, message: String, targetRoles: List<String>) -> Unit = { _, _, _ -> },
    onDeleteAnnouncement: (String) -> Unit = {},
    onSaveAdSenseConfig: (enabled: Boolean, clientId: String, slotId: String) -> Unit = { _, _, _ -> }
) {
    val completedStatuses = listOf(
        JobStatus.COMPLETED.name,
        JobStatus.CUSTOMER_CONFIRMED.name,
        JobStatus.CLOSED.name
    )
    val activeJobs = remember(jobs) { jobs.filter { it.status !in completedStatuses } }
    val completedJobs = remember(jobs) { jobs.filter { it.status in completedStatuses } }
    val deliveredOrders = remember(productOrders) {
        productOrders.filter { it.status == ProductOrderStatus.DELIVERED.name }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Overview..8=History, 9=Departments, 10=Marketplace

    Column(modifier = modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Overview") }, icon = { Icon(Icons.Filled.Dashboard, null) })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Technicians (${technicians.size})") }, icon = { Icon(Icons.Filled.Engineering, null) })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Repairs (${activeJobs.size})") }, icon = { Icon(Icons.Filled.Build, null) })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Finance") }, icon = { Icon(Icons.Filled.AccountBalance, null) })
            Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Reports") }, icon = { Icon(Icons.Filled.Analytics, null) })
            Tab(selected = selectedTab == 5, onClick = { selectedTab = 5 }, text = { Text("Disputes & Logs") }, icon = { Icon(Icons.Filled.Gavel, null) })
            Tab(
                selected = selectedTab == 6,
                onClick = { selectedTab = 6 },
                text = { Text("Managers (${managers.size})") },
                icon = { Icon(Icons.Filled.SupervisedUserCircle, null) },
                modifier = Modifier.testTag("admin_tab_managers")
            )
            Tab(
                selected = selectedTab == 7,
                onClick = { selectedTab = 7 },
                text = { Text("Categories (${categories.size})") },
                icon = { Icon(Icons.Filled.Category, null) },
                modifier = Modifier.testTag("admin_tab_categories")
            )
            Tab(
                selected = selectedTab == 8,
                onClick = { selectedTab = 8 },
                text = { Text("History (${completedJobs.size + deliveredOrders.size})") },
                icon = { Icon(Icons.Filled.History, null) },
                modifier = Modifier.testTag("admin_tab_history")
            )
            Tab(
                selected = selectedTab == 9,
                onClick = { selectedTab = 9 },
                text = { Text("Departments (${departments.size})") },
                icon = { Icon(Icons.Filled.AccountTree, null) },
                modifier = Modifier.testTag("admin_tab_departments")
            )
            Tab(
                selected = selectedTab == 10,
                onClick = { selectedTab = 10 },
                text = { Text("Marketplace (${products.size})") },
                icon = { Icon(Icons.Filled.Storefront, null) },
                modifier = Modifier.testTag("admin_tab_marketplace")
            )
            Tab(
                selected = selectedTab == 11,
                onClick = { selectedTab = 11 },
                text = { Text("Branches (${branches.size})") },
                icon = { Icon(Icons.Filled.LocationCity, null) },
                modifier = Modifier.testTag("admin_tab_branches")
            )
            Tab(
                selected = selectedTab == 12,
                onClick = { selectedTab = 12 },
                text = { Text("Partners (${pisoWifiPartners.size})") },
                icon = { Icon(Icons.Filled.Router, null) },
                modifier = Modifier.testTag("admin_tab_pisowifi_partners")
            )
        }

        val coAdmins by viewModel.allCoAdmins.collectAsStateWithLifecycle(initialValue = emptyList())
        val affiliatePayoutRequests by viewModel.allAffiliatePayoutRequests.collectAsStateWithLifecycle(initialValue = emptyList())

        when (selectedTab) {
            0 -> AdminOverviewTab(
                users = users,
                technicians = technicians,
                jobs = jobs,
                ledger = ledger,
                payouts = payouts,
                disputes = disputes,
                managersCount = managers.size,
                pendingCollectorsCount = partnerCollectors.count { it.isPending },
                visitorSessions = visitorSessions,
                isBusy = isBusy,
                onClearOfflineVisitors = onClearOfflineVisitors,
                settings = settings,
                announcements = announcements,
                onSendAnnouncement = onSendAnnouncement,
                onDeleteAnnouncement = onDeleteAnnouncement,
                onSaveAdSenseConfig = onSaveAdSenseConfig
            )
            1 -> AdminTechniciansTab(viewModel, technicians, jobs, ledger, isBusy)
            2 -> AdminRepairsTab(viewModel, activeJobs, technicians, departments, isBusy, onOpenJob)
            3 -> AdminFinanceTab(viewModel, payments, payouts, settings, isBusy, affiliateReferrals, affiliatePayoutRequests)
            4 -> AdminReportsTab(viewModel, jobs, technicians, ledger, payments, payouts)
            5 -> AdminDisputesAndAuditTab(viewModel, disputes, auditLogs, isBusy, onOpenJob)
            6 -> AdminManagersTab(
                managers = managers,
                isBusy = isBusy,
                onSaveManager = { email, name, notes, status ->
                    viewModel.adminSaveManager(email, name, "", notes, status)
                },
                onSaveManagerWithPhone = { email, name, phone, notes, status ->
                    viewModel.adminSaveManager(email, name, phone, notes, status)
                },
                onSaveManagerTyped = { email, name, phone, notes, status, mgrType ->
                    viewModel.adminSaveManager(email, name, phone, notes, status, mgrType)
                },
                onDeleteManager = { viewModel.adminDeleteManager(it) },
                coAdmins = coAdmins,
                isPrimaryAdmin = viewModel.isPrimaryAdmin,
                onSaveCoAdmin = { email, name, notes, status ->
                    viewModel.adminSaveCoAdmin(email, name, notes, status)
                },
                onDeleteCoAdmin = { viewModel.adminDeleteCoAdmin(it) },
                partnerCollectors = partnerCollectors,
                onReviewPartnerCollector = onReviewPartnerCollector,
                onDeletePartnerCollector = onDeletePartnerCollector
            )
            7 -> AdminCategoriesTab(
                categories = categories,
                isBusy = isBusy,
                onSaveCategory = { id, name, desc, type, active, order ->
                    viewModel.adminSaveRepairCategory(id, name, desc, type, active, order)
                },
                onDeleteCategory = { viewModel.adminDeleteRepairCategory(it) },
                onResetStandardCategories = { viewModel.adminResetStandardCategories() }
            )
            8 -> AdminHistoryTab(
                completedJobs = completedJobs,
                onOpenJob = onOpenJob,
                isBusy = isBusy,
                onResetHistory = { viewModel.adminResetHistory() },
                deliveredOrders = deliveredOrders
            )
            9 -> DepartmentsManagementTab(
                departments = departments,
                managers = managers,
                categories = categories,
                isBusy = isBusy,
                onSaveDepartment = { id, name, desc, cats, emails, names, maxMgrs, active ->
                    viewModel.saveDepartment(id, name, desc, cats, emails, names, maxMgrs, active)
                },
                onDeleteDepartment = { viewModel.deleteDepartment(it) },
                technicians = technicians,
                onSaveDepartmentWithTechs = { id, name, desc, cats, emails, names, maxMgrs, active, techIds, techNames, maxTechs ->
                    viewModel.saveDepartment(id, name, desc, cats, emails, names, maxMgrs, active, techIds, techNames, maxTechs)
                },
                onSaveDepartmentFull = { id, name, desc, cats, emails, names, maxMgrs, active, techIds, techNames, maxTechs, areas ->
                    viewModel.saveDepartment(id, name, desc, cats, emails, names, maxMgrs, active, techIds, techNames, maxTechs, areas)
                }
            )
            10 -> ProductMarketplaceManagementTab(
                products = products,
                productOrders = productOrders,
                isBusy = isBusy,
                onSaveProduct = { id, name, cat, desc, brand, price, stock, unit, img, active ->
                    viewModel.saveProduct(id, name, cat, desc, brand, price, stock, unit, img, active)
                },
                onDeleteProduct = { viewModel.deleteProduct(it) },
                onUpdateOrderStatus = { order, st, notes -> viewModel.updateProductOrderStatus(order, st, notes) },
                technicians = technicians,
                onAssignTechToOrder = { order, tech -> viewModel.assignTechnicianToProductOrder(order, tech) },
                banners = banners,
                onSaveBanner = { id, title, subtitle, badge, img, link, order, active ->
                    viewModel.saveMarketplaceBanner(id, title, subtitle, badge, img, link, order, active)
                },
                onDeleteBanner = { viewModel.deleteMarketplaceBanner(it) }
            )
            11 -> ManagerPartnersAndBranchesTab(
                branches = branches,
                partners = pisoWifiPartners,
                isBusy = isBusy,
                onSaveBranch = { id, name, city, coverage, addr, phone, active ->
                    viewModel.saveBranch(id, name, city, coverage, addr, phone, active)
                },
                onDeleteBranch = { viewModel.deleteBranch(it) },
                onUpdatePartnerStatus = { partnerId, status -> viewModel.updatePartnerStatus(partnerId, status) },
                managers = managers,
                onSaveBranchFull = { id, name, city, coverage, addr, phone, active, mgrEmails ->
                    viewModel.saveBranch(id, name, city, coverage, addr, phone, active, mgrEmails)
                }
            )
            12 -> AdminPartnerSegregationTab(
                partners = pisoWifiPartners,
                partnerDepartments = partnerDepartments,
                branches = branches,
                managers = managers,
                isBusy = isBusy,
                onSavePartnerDepartment = { deptId, name, desc, mgrEmails, active, areas, bId, bName ->
                    viewModel.savePartnerDepartment(deptId, name, desc, mgrEmails, active, areas, bId, bName)
                },
                onSegregatePartner = { partner, mgrEmail, mgrName, bId, bName, dId, city ->
                    viewModel.adminSegregatePisoWifiPartner(partner, mgrEmail, mgrName, bId, bName, dId, city)
                },
                onUpdatePartnerStatus = { partnerId, newStatus ->
                    viewModel.updatePartnerStatus(partnerId, newStatus)
                }
            )
        }
    }
}

@Composable
private fun AdminOverviewTab(
    users: List<UserProfile>,
    technicians: List<TechnicianProfile>,
    jobs: List<RepairJob>,
    ledger: List<CommissionEntry>,
    payouts: List<PayoutRequest>,
    disputes: List<Dispute>,
    managersCount: Int = 0,
    pendingCollectorsCount: Int = 0,
    visitorSessions: List<VisitorSession> = emptyList(),
    isBusy: Boolean = false,
    onClearOfflineVisitors: () -> Unit = {},
    settings: PlatformSettings = PlatformSettings(),
    announcements: List<Announcement> = emptyList(),
    onSendAnnouncement: (title: String, message: String, targetRoles: List<String>) -> Unit = { _, _, _ -> },
    onDeleteAnnouncement: (String) -> Unit = {},
    onSaveAdSenseConfig: (enabled: Boolean, clientId: String, slotId: String) -> Unit = { _, _, _ -> }
) {
    val totalCustomers = users.count { it.role == UserRole.CUSTOMER.name }
    val pendingTechs = technicians.count { it.approvalStatus == TechApprovalStatus.PENDING.name }
    val activeJobs = jobs.count { it.status !in listOf(JobStatus.CLOSED.name, JobStatus.CANCELLED.name, JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name) }
    val completedJobs = jobs.count { it.status in listOf(JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name, JobStatus.CLOSED.name) }
    val totalRevenue = ledger.sumOf { it.totalCustomerChargeCentavos }
    val totalCommissions = ledger.sumOf { it.commissionCentavos }
    val payableBalances = ledger.filter { it.settlementStatus != SettlementStatus.PAID_OUT.name }.sumOf { it.technicianTotalPayableCentavos }
    val pendingPayouts = payouts.count { it.status == PayoutStatus.PENDING.name }
    val pendingDisputes = disputes.count { it.status in listOf(DisputeStatus.OPEN.name, DisputeStatus.UNDER_REVIEW.name) }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val visitorSummary = remember(visitorSessions, nowMillis) {
        VisitorMonitorHelper.summarize(visitorSessions, nowMillis)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("admin_overview_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("WiFast Operations Dashboard", style = MaterialTheme.typography.headlineSmall)
            Text("Real-time marketplace metrics, live visitors, broadcast announcements, Google AdSense control, and governance.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard("Live Visitors", visitorSummary.liveTotal.toString(), Icons.Filled.Visibility, WiFastEmerald, Modifier.weight(1f))
                StatMetricCard("Customers", totalCustomers.toString(), Icons.Filled.People, modifier = Modifier.weight(1f))
                StatMetricCard("Technicians", technicians.size.toString(), Icons.Filled.Engineering, modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard("Managers", managersCount.toString(), Icons.Filled.SupervisedUserCircle, WiFastBlue, Modifier.weight(1f))
                StatMetricCard("Pending Techs", pendingTechs.toString(), Icons.Filled.PendingActions, WiFastAmber, Modifier.weight(1f))
                StatMetricCard("Active Jobs", activeJobs.toString(), Icons.Filled.Handyman, WiFastBlue, Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard("Completed", completedJobs.toString(), Icons.Filled.CheckCircle, WiFastEmerald, Modifier.weight(1f))
                StatMetricCard("Pending Collectors", pendingCollectorsCount.toString(), Icons.Filled.HowToReg, WiFastAmber, Modifier.weight(1f))
                StatMetricCard("Pending Payouts", pendingPayouts.toString(), Icons.Filled.Payments, WiFastAmber, Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard("Total Revenue", CurrencyFormatter.formatCentavos(totalRevenue), Icons.AutoMirrored.Filled.TrendingUp, WiFastBlue, Modifier.weight(1f))
                StatMetricCard("WiFast Commissions", CurrencyFormatter.formatCentavos(totalCommissions), Icons.Filled.Percent, WiFastEmerald, Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard("Open Disputes", pendingDisputes.toString(), Icons.Filled.Gavel, WiFastRose, Modifier.weight(1f))
                StatMetricCard("Payable Balances", CurrencyFormatter.formatCentavos(payableBalances), Icons.Filled.AccountBalanceWallet, WiFastAmber, Modifier.weight(1f))
            }
        }
        item {
            AdminAnnouncementBroadcastCard(
                announcements = announcements,
                isBusy = isBusy,
                onSendAnnouncement = onSendAnnouncement,
                onDeleteAnnouncement = onDeleteAnnouncement
            )
        }
        item {
            AdminGoogleAdSenseControlCard(
                settings = settings,
                isBusy = isBusy,
                onSaveAdSenseConfig = onSaveAdSenseConfig
            )
        }
        item {
            RealtimeVisitorsMonitorCard(
                visitorSessions = visitorSessions,
                nowMillis = nowMillis,
                isBusy = isBusy,
                onClearOffline = onClearOfflineVisitors
            )
        }
    }
}

@Composable
fun AdminAnnouncementBroadcastCard(
    announcements: List<Announcement>,
    isBusy: Boolean,
    onSendAnnouncement: (title: String, message: String, targetRoles: List<String>) -> Unit,
    onDeleteAnnouncement: (String) -> Unit
) {
    var titleInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }
    var targetCustomer by remember { mutableStateOf(true) }
    var targetTech by remember { mutableStateOf(true) }
    var targetManager by remember { mutableStateOf(true) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_announcement_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Campaign, contentDescription = null, tint = WiFastBlue)
                Column {
                    Text(
                        text = "Broadcast Announcement Pop-Up",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pops up on Customer, Technician & Manager screens within 5s and disappears automatically after 5s.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it.take(120) },
                label = { Text("Announcement Title *") },
                placeholder = { Text("e.g., System Notice / Holiday Promo") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_ann_title_input")
            )
            OutlinedTextField(
                value = messageInput,
                onValueChange = { messageInput = it.take(600) },
                label = { Text("Announcement Message *") },
                placeholder = { Text("Write a clear broadcast message for Customers, Technicians & Managers...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_ann_message_input")
            )
            Text(
                text = "Select Workspaces to Receive Pop-Up:",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AnnouncementTargetCheckboxRow(
                    label = "Customers Workspace",
                    checked = targetCustomer,
                    onCheckedChange = { targetCustomer = it },
                    tag = "ann_target_customer"
                )
                AnnouncementTargetCheckboxRow(
                    label = "Technicians Workspace",
                    checked = targetTech,
                    onCheckedChange = { targetTech = it },
                    tag = "ann_target_technician"
                )
                AnnouncementTargetCheckboxRow(
                    label = "Managers Workspace",
                    checked = targetManager,
                    onCheckedChange = { targetManager = it },
                    tag = "ann_target_manager"
                )
            }
            val selectedTargets = buildList {
                if (targetCustomer) add("CUSTOMER")
                if (targetTech) add("TECHNICIAN")
                if (targetManager) add("MANAGER")
            }
            if (selectedTargets.isEmpty()) {
                Text(
                    text = "Check at least one workspace checkbox above (Customers, Technicians, or Managers).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(
                onClick = {
                    val t = titleInput.trim()
                    val m = messageInput.trim()
                    if (t.length >= 2 && m.length >= 2 && selectedTargets.isNotEmpty()) {
                        onSendAnnouncement(t, m, selectedTargets)
                        titleInput = ""
                        messageInput = ""
                    }
                },
                enabled = !isBusy && titleInput.trim().length >= 2 && messageInput.trim().length >= 2 && selectedTargets.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_ann_send_button")
            ) {
                Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send 5s Pop-Up Announcement")
            }

            if (announcements.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Recent Announcements (${announcements.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                announcements.take(5).forEach { ann ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ann.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(ann.message, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "Targets: ${ann.targetRoles.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeleteAnnouncement(ann.id) },
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete announcement", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementTargetCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Checkbox
            )
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
fun AdminGoogleAdSenseControlCard(
    settings: PlatformSettings,
    isBusy: Boolean,
    onSaveAdSenseConfig: (enabled: Boolean, clientId: String, slotId: String) -> Unit
) {
    var clientInput by remember(settings.adsenseClientId) { mutableStateOf(settings.adsenseClientId) }
    var slotInput by remember(settings.adsenseSlotId) { mutableStateOf(settings.adsenseSlotId) }
    val normalizedClient = AnnouncementHelper.normalizeAdSenseClientId(clientInput)
    val isCurrentlyActive = settings.adsenseEnabled && settings.adsenseClientId.isNotBlank()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_adsense_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = WiFastEmerald)
                    Column {
                        Text(
                            text = "Google AdSense (Web Hub Control)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Remove or return Google AdSense ads on wifast-hub.web.app immediately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                GenericStatusBadge(
                    label = if (isCurrentlyActive) "ACTIVE / SHOWN" else "REMOVED",
                    tone = if (isCurrentlyActive) BadgeTone.SUCCESS else BadgeTone.WARNING
                )
            }
            OutlinedTextField(
                value = clientInput,
                onValueChange = { clientInput = it.take(64) },
                label = { Text("Google AdSense Client ID") },
                placeholder = { Text("ca-pub-XXXXXXXXXXXXXXXX") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_adsense_client_input")
            )
            OutlinedTextField(
                value = slotInput,
                onValueChange = { slotInput = it.filter { ch -> ch.isDigit() }.take(32) },
                label = { Text("Ad Unit Slot ID (Optional)") },
                placeholder = { Text("e.g., 1234567890") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_adsense_slot_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onSaveAdSenseConfig(true, clientInput.trim(), slotInput.trim()) },
                    enabled = !isBusy && normalizedClient.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_adsense_return_button")
                ) {
                    Text("Return / Enable AdSense")
                }
                OutlinedButton(
                    onClick = { onSaveAdSenseConfig(false, clientInput.trim(), slotInput.trim()) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_adsense_remove_button")
                ) {
                    Text("Remove AdSense")
                }
            }
        }
    }
}

@Composable
fun RealtimeVisitorsMonitorCard(
    visitorSessions: List<VisitorSession>,
    nowMillis: Long = System.currentTimeMillis(),
    isBusy: Boolean = false,
    onClearOffline: () -> Unit = {}
) {
    var platformFilter by remember { mutableStateOf("ALL_LIVE") }
    var includeOffline by remember { mutableStateOf(false) }

    val summary = remember(visitorSessions, nowMillis) {
        VisitorMonitorHelper.summarize(visitorSessions, nowMillis)
    }
    val filteredSessions = remember(visitorSessions, platformFilter, includeOffline, nowMillis) {
        VisitorMonitorHelper.filterSessions(
            sessions = visitorSessions,
            filter = platformFilter,
            includeOffline = includeOffline,
            nowMillis = nowMillis
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_realtime_visitors_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (summary.liveTotal > 0) WiFastEmerald else MaterialTheme.colorScheme.outline)
                    )
                    Column {
                        Text(
                            text = "Realtime Visitors Monitor",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${summary.liveTotal} live now (${summary.onlineCount} active, ${summary.idleCount} idle) • Web ${summary.webCount} • Android ${summary.androidCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (summary.offlineCount > 0) {
                    TextButton(
                        onClick = onClearOffline,
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_clear_offline_visitors_button")
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear (${summary.offlineCount})")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = WiFastEmerald.copy(alpha = 0.12f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${summary.onlineCount}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = WiFastEmerald)
                    }
                }
                Surface(
                    color = WiFastAmber.copy(alpha = 0.12f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Idle", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${summary.idleCount}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = WiFastAmber)
                    }
                }
                Surface(
                    color = WiFastBlue.copy(alpha = 0.12f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Guests", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${summary.guestCount}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = WiFastBlue)
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Offline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${summary.offlineCount}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (summary.topSurfaces.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    summary.topSurfaces.forEach { (surfaceName, count) ->
                        AssistChip(
                            onClick = {},
                            label = { Text("$surfaceName: $count", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val filterChips = listOf(
                    "ALL_LIVE" to "All (${summary.liveTotal})",
                    "WEB" to "Web (${summary.webCount})",
                    "ANDROID" to "Android (${summary.androidCount})",
                    "GUESTS" to "Guests (${summary.guestCount})"
                )
                filterChips.forEach { (key, label) ->
                    FilterChip(
                        selected = platformFilter == key,
                        onClick = { platformFilter = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("visitor_filter_$key")
                    )
                }
                FilterChip(
                    selected = includeOffline,
                    onClick = { includeOffline = !includeOffline },
                    label = { Text("Show Offline") },
                    modifier = Modifier.testTag("visitor_toggle_offline")
                )
            }

            if (filteredSessions.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("No matching live visitors right now", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Visitors browsing the Web storefront or signed into Android and Web appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                filteredSessions.take(25).forEach { session ->
                    val state = VisitorMonitorHelper.effectiveState(session, nowMillis)
                    val dotColor = when (state) {
                        "ONLINE" -> WiFastEmerald
                        "IDLE" -> WiFastAmber
                        else -> MaterialTheme.colorScheme.outline
                    }
                    val statusTone = when (state) {
                        "ONLINE" -> BadgeTone.SUCCESS
                        "IDLE" -> BadgeTone.WARNING
                        else -> BadgeTone.DANGER
                    }
                    val rowId = session.id.ifBlank { session.sessionId }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("visitor_session_row_$rowId")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = session.visitorName.ifBlank { "Guest Visitor" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    GenericStatusBadge(
                                        label = session.platform.uppercase(),
                                        tone = BadgeTone.INFO
                                    )
                                    GenericStatusBadge(
                                        label = session.visitorRole.uppercase(),
                                        tone = statusTone
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append(VisitorMonitorHelper.formatSurfaceLabel(session.surface, session.activeTab))
                                        if (session.cityArea.isNotBlank()) append(" • ${session.cityArea}")
                                        if (session.language.isNotBlank()) append(" • ${session.language.uppercase()}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = state,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = dotColor
                                )
                                Text(
                                    text = VisitorMonitorHelper.formatRelativeLastSeen(session.lastSeenAtMillis, nowMillis),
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
}

@Composable
private fun AdminTechniciansTab(
    viewModel: MarketplaceViewModel,
    technicians: List<TechnicianProfile>,
    jobs: List<RepairJob>,
    ledger: List<CommissionEntry>,
    isBusy: Boolean
) {
    val context = LocalContext.current
    var rejectDialogTech by remember { mutableStateOf<TechnicianProfile?>(null) }
    var deleteDialogTech by remember { mutableStateOf<TechnicianProfile?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (technicians.isEmpty()) {
            item {
                EmptyStateCard("No registered technicians", "Technician applications will appear here for verification.")
            }
        } else {
            items(technicians, key = { it.techId }) { tech ->
                val status = TechApprovalStatus.fromRaw(tech.approvalStatus)
                val techCompleted = jobs.count { it.technicianId == tech.techId && it.status in listOf(JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name, JobStatus.CLOSED.name) }
                val techEarnings = ledger.filter { it.technicianId == tech.techId }.sumOf { it.technicianTotalPayableCentavos }
                val tone = when (status) {
                    TechApprovalStatus.APPROVED -> BadgeTone.SUCCESS
                    TechApprovalStatus.PENDING -> BadgeTone.WARNING
                    TechApprovalStatus.REJECTED, TechApprovalStatus.SUSPENDED -> BadgeTone.DANGER
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatar(
                                displayName = tech.displayName,
                                photoBase64 = tech.photoBase64,
                                size = 42.dp,
                                modifier = Modifier.testTag("admin_tech_avatar_${tech.techId}")
                            )
                            Text(tech.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (status == TechApprovalStatus.APPROVED) {
                                GenericStatusBadge(
                                    label = if (tech.isOnline) "Online" else "Offline",
                                    tone = if (tech.isOnline) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                            GenericStatusBadge(status.label, tone)
                        }
                        Text("Area: ${tech.serviceArea}", style = MaterialTheme.typography.bodySmall)
                        if (tech.phone.isNotBlank()) {
                            Text("Contact: ${tech.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("Specialties: ${tech.specialties.joinToString()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Rating: ${String.format(java.util.Locale.US, "%.1f", tech.ratingAvg)} ★ (${tech.ratingCount}) • Completed: $techCompleted • Earnings: ${CurrencyFormatter.formatCentavos(techEarnings)}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            "Performance Rewards: ${tech.rewardTier.ifBlank { TechnicianRewardHelper.tierForPoints(tech.rewardPoints) }} Tier (${tech.rewardPoints} pts)",
                            style = MaterialTheme.typography.labelMedium,
                            color = WiFastAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (status != TechApprovalStatus.APPROVED) {
                                Button(
                                    onClick = { viewModel.adminSetTechnicianStatus(tech, TechApprovalStatus.APPROVED, "Verified by administrator.") },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("approve_tech_${tech.techId}")
                                ) {
                                    Text(if (status == TechApprovalStatus.SUSPENDED) "Reactivate" else "Approve")
                                }
                            }
                            if (status == TechApprovalStatus.PENDING) {
                                OutlinedButton(onClick = { rejectDialogTech = tech }, enabled = !isBusy) {
                                    Text("Reject", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (status == TechApprovalStatus.APPROVED) {
                                OutlinedButton(
                                    onClick = { viewModel.adminSetTechnicianStatus(tech, TechApprovalStatus.SUSPENDED, "Suspended by administrator.") },
                                    enabled = !isBusy
                                ) {
                                    Text("Suspend", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (tech.phone.isNotBlank()) {
                                FilledTonalIconButton(
                                    onClick = {
                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${tech.phone.trim()}")))
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_call_tech_${tech.techId}")
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = "Call ${tech.displayName}")
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${tech.phone.trim()}")))
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_text_tech_${tech.techId}")
                                ) {
                                    Icon(Icons.Filled.Sms, contentDescription = "Text ${tech.displayName}")
                                }
                            }
                            OutlinedButton(
                                onClick = { deleteDialogTech = tech },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("delete_tech_${tech.techId}")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    val target = rejectDialogTech
    if (target != null) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectDialogTech = null },
            title = { Text("Reject ${target.displayName}") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Rejection Reason *") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.adminSetTechnicianStatus(target, TechApprovalStatus.REJECTED, reason)
                        rejectDialogTech = null
                    },
                    enabled = reason.trim().isNotBlank()
                ) { Text("Confirm Reject") }
            },
            dismissButton = { TextButton(onClick = { rejectDialogTech = null }) { Text("Cancel") } }
        )
    }

    val delTarget = deleteDialogTech
    if (delTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteDialogTech = null },
            title = { Text("Delete Technician Account?") },
            text = { Text("Permanently remove ${delTarget.displayName}'s technician profile and verification records? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTechnicianAccount(delTarget)
                        deleteDialogTech = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_admin_delete_tech_button")
                ) { Text("Delete Account") }
            },
            dismissButton = { TextButton(onClick = { deleteDialogTech = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminRepairsTab(
    viewModel: MarketplaceViewModel,
    jobs: List<RepairJob>,
    technicians: List<TechnicianProfile>,
    departments: List<Department>,
    isBusy: Boolean,
    onOpenJob: (String) -> Unit
) {
    var assignTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    var statusTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    var editTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    var completeTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    var deleteTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    val approvedTechs = remember(technicians) {
        technicians.filter { it.approvalStatus == TechApprovalStatus.APPROVED.name }
            .sortedWith(compareByDescending<TechnicianProfile> { it.isOnline }.thenBy { it.displayName })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (jobs.isEmpty()) {
            item { EmptyStateCard("No repair jobs yet", "Customer requests will appear here.") }
        } else {
            items(jobs, key = { it.id }) { job ->
                RepairJobCard(
                    job = job,
                    onClick = { onOpenJob(job.id) },
                    trailingAction = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (job.managerApprovalStatus == "PENDING" && job.requestedTechnicianName.isNotBlank()) {
                                Text(
                                    text = "Tech Claim Pending Approval: ${job.requestedTechnicianName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WiFastAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (job.managerApprovalStatus == "PENDING" && job.requestedTechnicianName.isNotBlank()) {
                                    Button(
                                        onClick = { viewModel.managerReviewTechClaim(job, true) },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                        modifier = Modifier.testTag("admin_approve_claim_${job.id}")
                                    ) { Text("Approve Claim") }
                                    OutlinedButton(
                                        onClick = { viewModel.managerReviewTechClaim(job, false) },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("admin_decline_claim_${job.id}")
                                    ) { Text("Decline Claim", color = MaterialTheme.colorScheme.error) }
                                }
                                if (WorkflowEngine.canAdminApproveJob(job)) {
                                    Button(
                                        onClick = { viewModel.adminApproveJobRequest(job) },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_approve_job_${job.id}")
                                    ) {
                                        Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Approve Request")
                                    }
                                }
                                if (job.status == JobStatus.PENDING.name) {
                                    FilledTonalButton(
                                        onClick = { viewModel.managerPublishJobToOpen(job) },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("admin_open_job_${job.id}")
                                    ) { Text("Open to Techs") }
                                }
                                OutlinedButton(onClick = { assignTargetJob = job }, enabled = !isBusy && approvedTechs.isNotEmpty()) {
                                    Text(if (job.technicianId.isBlank()) "Assign Tech" else "Reassign Tech")
                                }
                                OutlinedButton(
                                    onClick = { editTargetJob = job },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("admin_edit_job_${job.id}")
                                ) {
                                    Text("Edit / Remarks")
                                }
                                OutlinedButton(onClick = { statusTargetJob = job }, enabled = !isBusy) {
                                    Text("Change Status")
                                }
                                if (job.status !in listOf(
                                        JobStatus.COMPLETED.name,
                                        JobStatus.CUSTOMER_CONFIRMED.name,
                                        JobStatus.CLOSED.name,
                                        JobStatus.CANCELLED.name
                                    )
                                ) {
                                    Button(
                                        onClick = { completeTargetJob = job },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                        modifier = Modifier.testTag("admin_complete_job_${job.id}")
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mark Completed")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { deleteTargetJob = job },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("admin_delete_job_${job.id}")
                                ) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error)
                                }
                                TextButton(onClick = { onOpenJob(job.id) }) {
                                    Text("Inspect")
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    val jobToAssign = assignTargetJob
    if (jobToAssign != null) {
        val onlineCount = approvedTechs.count { it.isOnline }
        val offlineCount = approvedTechs.size - onlineCount
        AlertDialog(
            onDismissRequest = { assignTargetJob = null },
            title = { Text("Assign Technician to ${jobToAssign.jobCode}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GenericStatusBadge("$onlineCount Online", BadgeTone.SUCCESS)
                        GenericStatusBadge("$offlineCount Offline", BadgeTone.WARNING)
                    }
                    approvedTechs.forEach { tech ->
                        OutlinedButton(
                            onClick = {
                                viewModel.adminAssignTechnician(jobToAssign, tech)
                                assignTargetJob = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${tech.displayName} (${tech.serviceArea})", modifier = Modifier.weight(1f))
                                GenericStatusBadge(
                                    label = if (tech.isOnline) "● Online" else "○ Offline",
                                    tone = if (tech.isOnline) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { assignTargetJob = null }) { Text("Close") } }
        )
    }

    val jobToComplete = completeTargetJob
    if (jobToComplete != null) {
        var note by remember(jobToComplete.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { completeTargetJob = null },
            title = { Text("Mark ${jobToComplete.jobCode} Completed?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Mark this repair job completed and notify customer & technician.")
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Completion Note (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.managerMarkJobCompleted(jobToComplete, note.trim())
                        completeTargetJob = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                    modifier = Modifier.testTag("confirm_admin_complete_job_button")
                ) { Text("Mark Completed") }
            },
            dismissButton = { TextButton(onClick = { completeTargetJob = null }) { Text("Cancel") } }
        )
    }

    val jobToEdit = editTargetJob
    if (jobToEdit != null) {
        var deviceModel by remember(jobToEdit.id) { mutableStateOf(jobToEdit.deviceModel) }
        var problemDescription by remember(jobToEdit.id) { mutableStateOf(jobToEdit.problemDescription) }
        var cityArea by remember(jobToEdit.id) { mutableStateOf(jobToEdit.cityArea) }
        var preferredSchedule by remember(jobToEdit.id) { mutableStateOf(jobToEdit.preferredSchedule) }
        var scheduleStatus by remember(jobToEdit.id) { mutableStateOf(JobScheduleStatus.fromRaw(jobToEdit.scheduleStatus)) }
        var scheduleRemarks by remember(jobToEdit.id) { mutableStateOf(jobToEdit.scheduleRemarks) }
        var latestNotes by remember(jobToEdit.id) { mutableStateOf(jobToEdit.latestNotes) }
        var departmentId by remember(jobToEdit.id) { mutableStateOf(jobToEdit.departmentId) }
        AlertDialog(
            onDismissRequest = { editTargetJob = null },
            title = { Text("Edit Job Info (${jobToEdit.jobCode})") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = deviceModel, onValueChange = { deviceModel = it }, label = { Text("Device / Equipment Model *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = problemDescription, onValueChange = { problemDescription = it }, label = { Text("Problem Description *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cityArea, onValueChange = { cityArea = it }, label = { Text("City / Area") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = preferredSchedule, onValueChange = { preferredSchedule = it }, label = { Text("Preferred Schedule") }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        JobScheduleStatus.entries.forEach { st ->
                            FilterChip(selected = scheduleStatus == st, onClick = { scheduleStatus = st }, label = { Text(st.label) })
                        }
                    }
                    if (departments.isNotEmpty()) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            departments.filter { it.active }.forEach { dept ->
                                FilterChip(selected = departmentId == dept.id, onClick = { departmentId = dept.id }, label = { Text(dept.name) })
                            }
                        }
                    }
                    OutlinedTextField(value = scheduleRemarks, onValueChange = { scheduleRemarks = it }, label = { Text("Admin / Manager Remarks") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = latestNotes, onValueChange = { latestNotes = it }, label = { Text("Latest Note") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.managerUpdateJobInfoAndRemarks(
                            job = jobToEdit,
                            deviceModel = deviceModel.trim(),
                            problemDescription = problemDescription.trim(),
                            cityArea = cityArea.trim(),
                            preferredSchedule = preferredSchedule.trim(),
                            preferredDateMillis = jobToEdit.preferredDateMillis,
                            scheduleStatus = scheduleStatus,
                            scheduleRemarks = scheduleRemarks.trim(),
                            latestNotes = latestNotes.trim(),
                            departmentId = departmentId
                        )
                        editTargetJob = null
                    },
                    enabled = deviceModel.trim().isNotBlank() && problemDescription.trim().isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editTargetJob = null }) { Text("Cancel") } }
        )
    }

    val jobForStatus = statusTargetJob
    if (jobForStatus != null) {
        var selectedStatus by remember { mutableStateOf(JobStatus.fromRaw(jobForStatus.status)) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { statusTargetJob = null },
            title = { Text("Override Status (${jobForStatus.jobCode})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        JobStatus.entries.forEach { st ->
                            FilterChip(selected = selectedStatus == st, onClick = { selectedStatus = st }, label = { Text(st.label) })
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Audit Trail Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.adminOverrideJobStatus(jobForStatus, selectedStatus, note)
                    statusTargetJob = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { statusTargetJob = null }) { Text("Cancel") } }
        )
    }

    val jobToDelete = deleteTargetJob
    if (jobToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTargetJob = null },
            title = { Text("Delete Job Order ${jobToDelete.jobCode}?") },
            text = { Text("Permanently remove ${jobToDelete.jobCode} (${jobToDelete.deviceModel})? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteRepairJob(jobToDelete)
                        deleteTargetJob = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_admin_delete_job_button")
                ) { Text("Delete Job Order") }
            },
            dismissButton = { TextButton(onClick = { deleteTargetJob = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminFinanceTab(
    viewModel: MarketplaceViewModel,
    payments: List<PaymentRecord>,
    payouts: List<PayoutRequest>,
    settings: PlatformSettings,
    isBusy: Boolean,
    affiliateReferrals: List<AffiliateReferral> = emptyList(),
    affiliatePayoutRequests: List<AffiliatePayoutRequest> = emptyList()
) {
    var rateInput by remember(settings) { mutableStateOf(settings.commissionRatePercent.toString()) }
    var methodsInput by remember(settings) { mutableStateOf(settings.paymentMethods.joinToString(", ")) }
    var requireApproval by remember(settings) { mutableStateOf(settings.requireCustomerQuotationApproval) }
    var gcashName by remember(settings) { mutableStateOf(settings.gcashMerchantName) }
    var gcashNumber by remember(settings) { mutableStateOf(settings.gcashMerchantNumber) }
    var facebookUrl by remember(settings) { mutableStateOf(settings.facebookPageUrl) }
    var appInviteUrl by remember(settings) { mutableStateOf(settings.appInviteBaseUrl) }
    var productShareUrl by remember(settings) { mutableStateOf(settings.productShareBaseUrl) }
    var deliveryBaseFeeInput by remember(settings) {
        mutableStateOf(String.format(Locale.US, "%.2f", settings.deliveryBaseFeeCentavos / 100.0))
    }
    var deliveryPerKmFeeInput by remember(settings) {
        mutableStateOf(String.format(Locale.US, "%.2f", settings.deliveryPerKmFeeCentavos / 100.0))
    }
    var defaultLaborInput by remember(settings) {
        mutableStateOf(String.format(Locale.US, "%.2f", settings.defaultLaborCentavos / 100.0))
    }
    var defaultInstallInput by remember(settings) {
        mutableStateOf(String.format(Locale.US, "%.2f", settings.defaultInstallationCentavos / 100.0))
    }
    var affiliateFlatBonusInput by remember(settings) {
        mutableStateOf(String.format(Locale.US, "%.2f", settings.affiliateFlatCommissionCentavos / 100.0))
    }
    var affiliateRepairRateInput by remember(settings) { mutableStateOf(settings.affiliateRepairPercent.toString()) }
    var affiliateProductRateInput by remember(settings) { mutableStateOf(settings.affiliateProductPercent.toString()) }
    var affiliateBonusPesosInput by remember(settings) {
        mutableStateOf(String.format(Locale.US, "%.2f", settings.affiliateAppBonusCentavos / 100.0))
    }
    var beepEnabled by remember(settings.notificationBeepEnabled) { mutableStateOf(settings.notificationBeepEnabled) }
    var beepPreset by remember(settings.notificationBeepPreset) { mutableStateOf(settings.notificationBeepPreset) }
    var beepFreqInput by remember(settings.notificationBeepFreqHz) { mutableStateOf(settings.notificationBeepFreqHz.toString()) }
    var beepDurationInput by remember(settings.notificationBeepDurationMs) { mutableStateOf(settings.notificationBeepDurationMs.toString()) }
    var beepRepeatInput by remember(settings.notificationBeepRepeat) { mutableStateOf(settings.notificationBeepRepeat.toString()) }
    var beepVolumeInput by remember(settings.notificationBeepVolume) { mutableStateOf(settings.notificationBeepVolume.toString()) }
    var payoutDialogTarget by remember { mutableStateOf<PayoutRequest?>(null) }
    var affiliatePayoutDialogTarget by remember { mutableStateOf<AffiliatePayoutRequest?>(null) }
    var showResetEarningsConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Commission & Payment Configuration", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = rateInput,
                        onValueChange = { rateInput = it },
                        label = { Text("WiFast Labor Commission Rate (%) [Default 20]") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_commission_rate_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = affiliateRepairRateInput,
                            onValueChange = { affiliateRepairRateInput = it },
                            label = { Text("Affiliate Repair %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_affiliate_repair_input")
                        )
                        OutlinedTextField(
                            value = affiliateProductRateInput,
                            onValueChange = { affiliateProductRateInput = it },
                            label = { Text("Affiliate Shop %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_affiliate_product_input")
                        )
                    }
                    OutlinedTextField(
                        value = affiliateBonusPesosInput,
                        onValueChange = { affiliateBonusPesosInput = it },
                        label = { Text("Affiliate App Download Bonus (PHP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_affiliate_app_bonus_input")
                    )
                    OutlinedTextField(
                        value = methodsInput,
                        onValueChange = { methodsInput = it },
                        label = { Text("Payment Methods (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gcashName,
                        onValueChange = { gcashName = it },
                        label = { Text("GCash Merchant Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gcashNumber,
                        onValueChange = { gcashNumber = it },
                        label = { Text("GCash Merchant Number (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = facebookUrl,
                        onValueChange = { facebookUrl = it },
                        label = { Text("Admin Facebook / Messenger Page URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_facebook_url_input")
                    )
                    OutlinedTextField(
                        value = appInviteUrl,
                        onValueChange = { appInviteUrl = it },
                        label = { Text("Affiliate App Invite URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_app_invite_url_input")
                    )
                    OutlinedTextField(
                        value = productShareUrl,
                        onValueChange = { productShareUrl = it },
                        label = { Text("Affiliate Product Link URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_product_share_url_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = deliveryBaseFeeInput,
                            onValueChange = { deliveryBaseFeeInput = it },
                            label = { Text("Delivery Base Fee (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = deliveryPerKmFeeInput,
                            onValueChange = { deliveryPerKmFeeInput = it },
                            label = { Text("Delivery Fee / Km (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = defaultLaborInput,
                            onValueChange = { defaultLaborInput = it },
                            label = { Text("Repair Service Amount (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_default_labor_input")
                        )
                        OutlinedTextField(
                            value = defaultInstallInput,
                            onValueChange = { defaultInstallInput = it },
                            label = { Text("Installation Service (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_default_installation_input")
                        )
                    }
                    OutlinedTextField(
                        value = affiliateFlatBonusInput,
                        onValueChange = { affiliateFlatBonusInput = it },
                        label = { Text("Affiliate Flat Bonus (PHP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Require Customer Quotation Approval", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = requireApproval, onCheckedChange = { requireApproval = it })
                    }
                    NotificationBeepSettingsSection(
                        enabled = beepEnabled,
                        onEnabledChange = { beepEnabled = it },
                        presetRaw = beepPreset,
                        onPresetSelect = { preset ->
                            beepPreset = preset.name
                            if (preset != NotificationBeepPreset.CUSTOM) {
                                beepFreqInput = preset.defaultFreqHz.toString()
                                beepDurationInput = preset.defaultDurationMs.toString()
                                beepRepeatInput = "1"
                            }
                        },
                        freqInput = beepFreqInput,
                        onFreqChange = { beepFreqInput = it },
                        durationInput = beepDurationInput,
                        onDurationChange = { beepDurationInput = it },
                        repeatInput = "1",
                        onRepeatChange = { beepRepeatInput = "1" },
                        volumeInput = beepVolumeInput,
                        onVolumeChange = { beepVolumeInput = it },
                        onTestBeep = {
                            SoundAlertPlayer.testBeep(
                                preset = NotificationBeepPreset.fromRaw(beepPreset),
                                freqHz = beepFreqInput.toIntOrNull() ?: 880,
                                durationMs = beepDurationInput.toIntOrNull() ?: 280,
                                repeat = 1,
                                volumePercent = beepVolumeInput.toIntOrNull() ?: 80
                            )
                        }
                    )
                    Button(
                        onClick = {
                            val rate = rateInput.toLongOrNull()?.coerceIn(0L, 50L) ?: 20L
                            val methods = methodsInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
                            val affRepair = affiliateRepairRateInput.toLongOrNull()?.coerceIn(0L, 50L) ?: settings.affiliateRepairPercent
                            val affProduct = affiliateProductRateInput.toLongOrNull()?.coerceIn(0L, 50L) ?: settings.affiliateProductPercent
                            val affBonus = CommissionCalculator.parsePesosToCentavos(affiliateBonusPesosInput)
                                .takeIf { it >= 0L } ?: settings.affiliateAppBonusCentavos
                            val delBase = CommissionCalculator.parsePesosToCentavos(deliveryBaseFeeInput).coerceAtLeast(0L)
                            val delPerKm = CommissionCalculator.parsePesosToCentavos(deliveryPerKmFeeInput).coerceAtLeast(0L)
                            val defLabor = CommissionCalculator.parsePesosToCentavos(defaultLaborInput).coerceAtLeast(0L)
                            val defInstall = CommissionCalculator.parsePesosToCentavos(defaultInstallInput).coerceAtLeast(0L)
                            val affFlat = CommissionCalculator.parsePesosToCentavos(affiliateFlatBonusInput).coerceAtLeast(0L)
                            viewModel.adminSaveSettings(
                                commissionRatePercent = rate,
                                paymentMethods = methods,
                                requireApproval = requireApproval,
                                gcashName = gcashName,
                                gcashNumber = gcashNumber,
                                facebookPageUrl = facebookUrl.trim(),
                                affiliateRepairPercent = affRepair,
                                affiliateProductPercent = affProduct,
                                affiliateAppBonusCentavos = affBonus,
                                appInviteBaseUrl = appInviteUrl.trim(),
                                productShareBaseUrl = productShareUrl.trim(),
                                deliveryBaseFeeCentavos = delBase,
                                deliveryPerKmFeeCentavos = delPerKm,
                                defaultLaborCentavos = defLabor,
                                defaultInstallationCentavos = defInstall,
                                affiliateFlatCommissionCentavos = affFlat,
                                notificationBeepEnabled = beepEnabled,
                                notificationBeepPreset = beepPreset,
                                notificationBeepFreqHz = (beepFreqInput.toLongOrNull() ?: 880L).coerceIn(220L, 2400L),
                                notificationBeepDurationMs = (beepDurationInput.toLongOrNull() ?: 280L).coerceIn(80L, 1500L),
                                notificationBeepRepeat = 1L,
                                notificationBeepVolume = (beepVolumeInput.toLongOrNull() ?: 80L).coerceIn(10L, 100L)
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().testTag("save_platform_settings_button")
                    ) {
                        Text("Save Settings")
                    }
                    OutlinedButton(
                        onClick = { showResetEarningsConfirm = true },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().testTag("admin_reset_earnings_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset All Earnings & Ledger", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item { Text("Customer Payments (${payments.size})", style = MaterialTheme.typography.titleMedium) }
        items(payments, key = { it.id }) { pay ->
            val st = PaymentVerificationStatus.fromRaw(pay.verificationStatus)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${pay.jobCode} • ${CurrencyFormatter.formatCentavos(pay.amountCentavos)}", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                        GenericStatusBadge(
                            st.label,
                            when (st) {
                                PaymentVerificationStatus.VERIFIED -> BadgeTone.SUCCESS
                                PaymentVerificationStatus.REJECTED -> BadgeTone.DANGER
                                PaymentVerificationStatus.PENDING_VERIFICATION -> BadgeTone.WARNING
                            }
                        )
                    }
                    Text("${pay.customerName} • ${pay.method} • Ref: ${pay.referenceNumber.ifBlank { "None" }}", style = MaterialTheme.typography.bodySmall)
                    if (st == PaymentVerificationStatus.PENDING_VERIFICATION) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.adminVerifyPayment(pay, true, "Verified by admin") },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("verify_payment_${pay.id}")
                            ) { Text("Verify Payment") }
                            OutlinedButton(
                                onClick = { viewModel.adminVerifyPayment(pay, false, "Reference mismatch") },
                                enabled = !isBusy
                            ) { Text("Reject", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }

        item { Text("Technician Payout Requests (${payouts.size})", style = MaterialTheme.typography.titleMedium) }
        items(payouts, key = { it.id }) { payout ->
            val st = PayoutStatus.fromRaw(payout.status)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${payout.technicianName} • ${CurrencyFormatter.formatCentavos(payout.amountCentavos)}", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                        GenericStatusBadge(
                            st.label,
                            when (st) {
                                PayoutStatus.PAID, PayoutStatus.APPROVED -> BadgeTone.SUCCESS
                                PayoutStatus.REJECTED -> BadgeTone.DANGER
                                PayoutStatus.PENDING -> BadgeTone.WARNING
                            }
                        )
                    }
                    Text("${payout.method} • ${payout.accountDetails}", style = MaterialTheme.typography.bodySmall)
                    if (st == PayoutStatus.PENDING || st == PayoutStatus.APPROVED) {
                        Button(onClick = { payoutDialogTarget = payout }, enabled = !isBusy) {
                            Text("Process Payout")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Affiliate Referrals & Commissions (${affiliateReferrals.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (affiliateReferrals.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No affiliate referrals yet",
                    subtitle = "Customer and Technician affiliate commissions will appear here."
                )
            }
        } else {
            items(affiliateReferrals, key = { "aff_${it.id}" }) { ref ->
                val st = AffiliateReferralStatus.fromRaw(ref.status)
                val typeEnum = AffiliateReferralType.fromRaw(ref.referralType)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${ref.referrerName.ifBlank { ref.referrerCode }} (${ref.referrerCode})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            GenericStatusBadge(
                                label = st.label,
                                tone = if (st == AffiliateReferralStatus.PAID || st == AffiliateReferralStatus.APPROVED) BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                        }
                        Text(
                            text = "${typeEnum.label} • Referred: ${ref.referredName} • Amount: ${CurrencyFormatter.formatCentavos(ref.transactionAmountCentavos)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Commission: ${CurrencyFormatter.formatCentavos(ref.commissionCentavos)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                color = WiFastEmerald
                            )
                            if (st != AffiliateReferralStatus.PAID) {
                                Button(
                                    onClick = { viewModel.adminUpdateAffiliateReferralStatus(ref, AffiliateReferralStatus.PAID) },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_mark_affiliate_paid_${ref.id}")
                                ) {
                                    Text("Mark Paid")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Affiliate Payout Requests (${affiliatePayoutRequests.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }
        items(affiliatePayoutRequests, key = { "aff_pay_${it.id}" }) { req ->
            val st = PayoutStatus.fromRaw(req.status)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${req.affiliateName} (${req.affiliateCode}) • ${CurrencyFormatter.formatCentavos(req.amountCentavos)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono)
                        )
                        GenericStatusBadge(
                            st.label,
                            when (st) {
                                PayoutStatus.PAID, PayoutStatus.APPROVED -> BadgeTone.SUCCESS
                                PayoutStatus.REJECTED -> BadgeTone.DANGER
                                PayoutStatus.PENDING -> BadgeTone.WARNING
                            }
                        )
                    }
                    Text("${req.method} • ${req.accountDetails}", style = MaterialTheme.typography.bodySmall)
                    if (st == PayoutStatus.PENDING || st == PayoutStatus.APPROVED) {
                        Button(onClick = { affiliatePayoutDialogTarget = req }, enabled = !isBusy) {
                            Text("Process Affiliate Payout")
                        }
                    }
                }
            }
        }
    }

    val targetAffPayout = affiliatePayoutDialogTarget
    if (targetAffPayout != null) {
        var ref by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { affiliatePayoutDialogTarget = null },
            title = { Text("Process Affiliate Payout (${CurrencyFormatter.formatCentavos(targetAffPayout.amountCentavos)})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${targetAffPayout.affiliateName} • ${targetAffPayout.method}: ${targetAffPayout.accountDetails}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("Transfer Reference # *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Admin Notes") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.processAffiliatePayout(targetAffPayout, PayoutStatus.PAID, ref, notes)
                        affiliatePayoutDialogTarget = null
                    },
                    enabled = ref.isNotBlank()
                ) { Text("Mark as Paid") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.processAffiliatePayout(targetAffPayout, PayoutStatus.REJECTED, "", notes)
                    affiliatePayoutDialogTarget = null
                }) { Text("Reject", color = MaterialTheme.colorScheme.error) }
            }
        )
    }

    val targetPayout = payoutDialogTarget
    if (targetPayout != null) {
        var ref by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payoutDialogTarget = null },
            title = { Text("Process Payout (${CurrencyFormatter.formatCentavos(targetPayout.amountCentavos)})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("Transfer Reference # *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Admin Notes") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.adminProcessPayout(targetPayout, PayoutStatus.PAID, ref, notes)
                        payoutDialogTarget = null
                    },
                    enabled = ref.isNotBlank()
                ) { Text("Mark as Paid") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.adminProcessPayout(targetPayout, PayoutStatus.REJECTED, "", notes)
                    payoutDialogTarget = null
                }) { Text("Reject", color = MaterialTheme.colorScheme.error) }
            }
        )
    }

    if (showResetEarningsConfirm) {
        AlertDialog(
            onDismissRequest = { showResetEarningsConfirm = false },
            modifier = Modifier.testTag("reset_earnings_confirm_dialog"),
            title = { Text("Reset All Earnings & Ledger?") },
            text = {
                Text("This permanently clears all commission ledger entries, payout requests, and customer payment records across WiFast Repair Hub. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.adminResetEarnings()
                        showResetEarningsConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_reset_earnings_button")
                ) { Text("Reset Earnings") }
            },
            dismissButton = {
                TextButton(onClick = { showResetEarningsConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AdminReportsTab(
    viewModel: MarketplaceViewModel,
    jobs: List<RepairJob>,
    technicians: List<TechnicianProfile>,
    ledger: List<CommissionEntry>,
    payments: List<PaymentRecord>,
    payouts: List<PayoutRequest>
) {
    val context = LocalContext.current
    var period by remember { mutableStateOf(ReportPeriod.MONTHLY) }
    val filteredJobs = remember(period, jobs) { viewModel.filterJobsByPeriod(period, jobs) }
    val jobIds = remember(filteredJobs) { filteredJobs.map { it.id }.toSet() }
    val filteredLedger = remember(jobIds, ledger) { ledger.filter { it.jobId in jobIds } }

    val laborTotal = filteredLedger.sumOf { it.laborCentavos }
    val partsTotal = filteredLedger.sumOf { it.partsCentavos }
    val travelTotal = filteredLedger.sumOf { it.travelCentavos }
    val commissionTotal = filteredLedger.sumOf { it.commissionCentavos }
    val techEarnTotal = filteredLedger.sumOf { it.technicianTotalPayableCentavos }
    val pendingPaymentsTotal = payments.filter { it.verificationStatus == PaymentVerificationStatus.PENDING_VERIFICATION.name }.sumOf { it.amountCentavos }
    val verifiedPaymentsTotal = payments.filter { it.verificationStatus == PaymentVerificationStatus.VERIFIED.name }.sumOf { it.amountCentavos }
    val paidOutTotal = payouts.filter { it.status == PayoutStatus.PAID.name }.sumOf { it.amountCentavos }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Reports & Analytics", style = MaterialTheme.typography.headlineSmall)
                FilledTonalButton(
                    onClick = {
                        val csv = viewModel.exportCsvReport(period)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "WiFast Repair Hub Report (${period.label})")
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        context.startActivity(Intent.createChooser(intent, "Export CSV Report"))
                    },
                    modifier = Modifier.testTag("export_csv_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export CSV")
                }
            }
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportPeriod.entries.forEach { p ->
                    FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = CardDefaults.outlinedCardBorder()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Financial Summary (${filteredJobs.size} jobs)", style = MaterialTheme.typography.titleMedium)
                    ReportRow("Labor Revenue", CurrencyFormatter.formatCentavos(laborTotal))
                    ReportRow("Parts Revenue", CurrencyFormatter.formatCentavos(partsTotal))
                    ReportRow("Travel Charges", CurrencyFormatter.formatCentavos(travelTotal))
                    ReportRow("Total WiFast Commissions", CurrencyFormatter.formatCentavos(commissionTotal))
                    ReportRow("Total Technician Earnings", CurrencyFormatter.formatCentavos(techEarnTotal))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReportRow("Pending Payment Verification", CurrencyFormatter.formatCentavos(pendingPaymentsTotal))
                    ReportRow("Verified Payments", CurrencyFormatter.formatCentavos(verifiedPaymentsTotal))
                    ReportRow("Total Paid Out to Technicians", CurrencyFormatter.formatCentavos(paidOutTotal))
                }
            }
        }
        item {
            Text("Repair Category Statistics", style = MaterialTheme.typography.titleMedium)
        }
        val byCategory = filteredJobs.groupBy { it.category }
        items(byCategory.entries.toList(), key = { it.key }) { (cat, catJobs) ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = CardDefaults.outlinedCardBorder()) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cat, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${catJobs.size} jobs", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            Text("Technician Performance", style = MaterialTheme.typography.titleMedium)
        }
        items(technicians, key = { it.techId }) { tech ->
            val techJobs = filteredJobs.count { it.technicianId == tech.techId }
            val techRev = filteredLedger.filter { it.technicianId == tech.techId }.sumOf { it.technicianTotalPayableCentavos }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = CardDefaults.outlinedCardBorder()) {
                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tech.displayName, style = MaterialTheme.typography.titleSmall)
                        Text("${String.format(java.util.Locale.US, "%.1f", tech.ratingAvg)} ★ • $techJobs jobs in period", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(CurrencyFormatter.formatCentavos(techRev), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = WiFastEmerald)
                }
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AdminDisputesAndAuditTab(
    viewModel: MarketplaceViewModel,
    disputes: List<Dispute>,
    auditLogs: List<AuditLog>,
    isBusy: Boolean,
    onOpenJob: (String) -> Unit
) {
    var resolveTarget by remember { mutableStateOf<Dispute?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Disputes (${disputes.size})", style = MaterialTheme.typography.titleMedium) }
        if (disputes.isEmpty()) {
            item { Text("No disputes filed.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(disputes, key = { it.id }) { d ->
                val st = DisputeStatus.fromRaw(d.status)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = CardDefaults.outlinedCardBorder()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${d.jobCode} • ${d.reason}", style = MaterialTheme.typography.titleSmall)
                            GenericStatusBadge(st.label, if (st == DisputeStatus.RESOLVED || st == DisputeStatus.CLOSED) BadgeTone.SUCCESS else BadgeTone.DANGER)
                        }
                        Text("Opened by ${d.openedByName}: ${d.details}", style = MaterialTheme.typography.bodySmall)
                        if (d.resolutionNotes.isNotBlank()) {
                            Text("Resolution: ${d.resolutionNotes}", style = MaterialTheme.typography.bodySmall, color = WiFastEmerald)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onOpenJob(d.jobId) }) { Text("Open Job Details") }
                            if (st != DisputeStatus.RESOLVED && st != DisputeStatus.CLOSED) {
                                Button(onClick = { resolveTarget = d }, enabled = !isBusy) { Text("Resolve Dispute") }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Immutable Audit Logs (${auditLogs.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(auditLogs.take(50), key = { it.id }) { log ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = CardDefaults.outlinedCardBorder()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(log.action, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.primary)
                        Text(CurrencyFormatter.formatDate(log.createdAt), style = MaterialTheme.typography.labelSmall)
                    }
                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    Text("Actor: ${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    val target = resolveTarget
    if (target != null) {
        var resolution by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resolveTarget = null },
            title = { Text("Resolve Dispute (${target.jobCode})") },
            text = {
                OutlinedTextField(
                    value = resolution,
                    onValueChange = { resolution = it },
                    label = { Text("Resolution Decision *") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.adminResolveDispute(target, DisputeStatus.RESOLVED, resolution)
                        resolveTarget = null
                    },
                    enabled = resolution.trim().isNotBlank()
                ) { Text("Mark Resolved") }
            },
            dismissButton = { TextButton(onClick = { resolveTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AdminManagersTab(
    managers: List<ManagerRecord>,
    isBusy: Boolean,
    onSaveManager: (email: String, displayName: String, notes: String, status: ManagerStatus) -> Unit,
    onDeleteManager: (ManagerRecord) -> Unit,
    coAdmins: List<CoAdminRecord> = emptyList(),
    isPrimaryAdmin: Boolean = false,
    onSaveCoAdmin: (email: String, displayName: String, notes: String, status: ManagerStatus) -> Unit = { _, _, _, _ -> },
    onDeleteCoAdmin: (CoAdminRecord) -> Unit = {},
    onSaveManagerWithPhone: ((email: String, displayName: String, phone: String, notes: String, status: ManagerStatus) -> Unit)? = null,
    onSaveManagerTyped: ((email: String, displayName: String, phone: String, notes: String, status: ManagerStatus, managerType: ManagerType) -> Unit)? = null,
    partnerCollectors: List<PartnerCollector> = emptyList(),
    onReviewPartnerCollector: (PartnerCollector, String) -> Unit = { _, _ -> },
    onDeletePartnerCollector: (PartnerCollector) -> Unit = {}
) {
    val context = LocalContext.current
    var editingManager by remember { mutableStateOf<ManagerRecord?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var createDefaultType by remember { mutableStateOf(ManagerType.OPERATIONS) }
    var typeFilter by remember { mutableStateOf("ALL") }
    var deleteTarget by remember { mutableStateOf<ManagerRecord?>(null) }

    var editingCoAdmin by remember { mutableStateOf<CoAdminRecord?>(null) }
    var showCreateCoAdminDialog by remember { mutableStateOf(false) }
    var deleteCoAdminTarget by remember { mutableStateOf<CoAdminRecord?>(null) }

    fun saveMgr(email: String, name: String, phone: String, notes: String, status: ManagerStatus, mgrType: ManagerType) {
        when {
            onSaveManagerTyped != null -> onSaveManagerTyped(email, name, phone, notes, status, mgrType)
            onSaveManagerWithPhone != null -> onSaveManagerWithPhone(email, name, phone, notes, status)
            else -> onSaveManager(email, name, notes, status)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("admin_managers_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Co-Administrators", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        GenericStatusBadge(
                            label = if (isPrimaryAdmin) "Primary Admin Control" else "Read-Only",
                            tone = if (isPrimaryAdmin) BadgeTone.SUCCESS else BadgeTone.INFO
                        )
                    }
                    Text(
                        if (isPrimaryAdmin) {
                            "Primary Admin (a27glenn@gmail.com) can appoint or revoke Co-Admins with full operational admin permissions."
                        } else {
                            "Only Primary Admin (a27glenn@gmail.com) can create or modify Co-Admins."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isPrimaryAdmin) {
                        Button(
                            onClick = { showCreateCoAdminDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_create_coadmin_button")
                        ) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create Co-Admin")
                        }
                    }
                }
            }
        }

        if (coAdmins.isNotEmpty()) {
            items(coAdmins, key = { "coadmin_${it.id.ifBlank { it.email }}" }) { coAdmin ->
                val coStatus = ManagerStatus.fromRaw(coAdmin.status)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("coadmin_card_${coAdmin.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                coAdmin.displayName.ifBlank { coAdmin.email },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            GenericStatusBadge(
                                label = "Co-Admin • ${coStatus.label}",
                                tone = if (coStatus == ManagerStatus.ACTIVE) BadgeTone.SUCCESS else BadgeTone.DANGER
                            )
                        }
                        Text(coAdmin.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        if (coAdmin.notes.isNotBlank()) {
                            Text(coAdmin.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isPrimaryAdmin) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val nextStatus = if (coStatus == ManagerStatus.ACTIVE) ManagerStatus.SUSPENDED else ManagerStatus.ACTIVE
                                        onSaveCoAdmin(coAdmin.email, coAdmin.displayName, coAdmin.notes, nextStatus)
                                    },
                                    enabled = !isBusy
                                ) {
                                    Text(if (coStatus == ManagerStatus.ACTIVE) "Suspend" else "Activate")
                                }
                                OutlinedButton(
                                    onClick = { editingCoAdmin = coAdmin },
                                    enabled = !isBusy
                                ) {
                                    Text("Edit")
                                }
                                TextButton(
                                    onClick = { deleteCoAdminTarget = coAdmin },
                                    enabled = !isBusy
                                ) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Operations & PisoWiFi Partner Managers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Provision Operations Managers (repairs, technicians & shop) separately from PisoWiFi Partner Managers (who manage ONLY PisoWiFi Business Partners).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            createDefaultType = ManagerType.OPERATIONS
                            showCreateDialog = true
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_create_manager_button")
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Create Operations Manager")
                    }
                    FilledTonalButton(
                        onClick = {
                            createDefaultType = ManagerType.PISOWIFI_PARTNER
                            showCreateDialog = true
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_create_partner_manager_button")
                    ) {
                        Icon(Icons.Filled.Router, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Create PisoWiFi Partner Manager")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All (${managers.size})",
                    ManagerType.OPERATIONS.name to "Operations (${managers.count { it.isOperationsManager }})",
                    ManagerType.PISOWIFI_PARTNER.name to "PisoWiFi Partners (${managers.count { it.isPartnerManager }})"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = typeFilter == key,
                        onClick = { typeFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        val displayedManagers = managers.filter { mgr ->
            when (typeFilter) {
                ManagerType.OPERATIONS.name -> mgr.isOperationsManager
                ManagerType.PISOWIFI_PARTNER.name -> mgr.isPartnerManager
                else -> true
            }
        }

        if (displayedManagers.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No managers in this group",
                    subtitle = "Tap \"Create Operations Manager\" or \"Create PisoWiFi Partner Manager\" above to add a manager account."
                )
            }
        } else {
            items(displayedManagers, key = { it.id.ifBlank { it.email } }) { mgr ->
                val status = ManagerStatus.fromRaw(mgr.status)
                val mgrType = mgr.resolvedManagerType
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("manager_card_${mgr.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatar(
                                displayName = mgr.displayName.ifBlank { mgr.email },
                                photoBase64 = mgr.photoBase64,
                                size = 42.dp,
                                modifier = Modifier.testTag("admin_manager_avatar_${mgr.id}")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    mgr.displayName.ifBlank { mgr.email },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                GenericStatusBadge(
                                    label = mgrType.label,
                                    tone = BadgeTone.INFO
                                )
                            }
                            GenericStatusBadge(
                                label = status.label,
                                tone = when (status) {
                                    ManagerStatus.ACTIVE -> BadgeTone.SUCCESS
                                    ManagerStatus.PENDING -> BadgeTone.WARNING
                                    ManagerStatus.SUSPENDED, ManagerStatus.REJECTED -> BadgeTone.DANGER
                                }
                            )
                        }
                        Text(mgr.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        if (mgr.phone.isNotBlank()) {
                            Text("Contact: ${mgr.phone}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (mgr.notes.isNotBlank()) {
                            Text(mgr.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (status == ManagerStatus.PENDING) {
                                Button(
                                    onClick = { saveMgr(mgr.email, mgr.displayName, mgr.phone, mgr.notes, ManagerStatus.ACTIVE, mgrType) },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                    modifier = Modifier.testTag("approve_manager_${mgr.id}")
                                ) {
                                    Text("Approve")
                                }
                                OutlinedButton(
                                    onClick = { saveMgr(mgr.email, mgr.displayName, mgr.phone, mgr.notes, ManagerStatus.REJECTED, mgrType) },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("reject_manager_${mgr.id}")
                                ) {
                                    Text("Reject", color = MaterialTheme.colorScheme.error)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        val nextStatus = if (status == ManagerStatus.ACTIVE) ManagerStatus.SUSPENDED else ManagerStatus.ACTIVE
                                        saveMgr(mgr.email, mgr.displayName, mgr.phone, mgr.notes, nextStatus, mgrType)
                                    },
                                    enabled = !isBusy
                                ) {
                                    Text(if (status == ManagerStatus.ACTIVE) "Suspend" else "Activate")
                                }
                            }
                            if (mgr.phone.isNotBlank()) {
                                FilledTonalIconButton(
                                    onClick = {
                                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${mgr.phone.trim()}")))
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_call_manager_${mgr.id}")
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = "Call ${mgr.displayName}")
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${mgr.phone.trim()}")))
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_text_manager_${mgr.id}")
                                ) {
                                    Icon(Icons.Filled.Sms, contentDescription = "Text ${mgr.displayName}")
                                }
                            }
                            OutlinedButton(
                                onClick = { editingManager = mgr },
                                enabled = !isBusy
                            ) {
                                Text("Edit")
                            }
                            TextButton(
                                onClick = { deleteTarget = mgr },
                                enabled = !isBusy
                            ) {
                                Text("Remove", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        item {
            val pendingCollectorsCount = partnerCollectors.count { it.isPending }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("admin_collectors_header")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Partner Collector Hiring Requests & Roster",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        GenericStatusBadge(
                            label = if (pendingCollectorsCount > 0) "$pendingCollectorsCount Pending" else "${partnerCollectors.size} Total",
                            tone = if (pendingCollectorsCount > 0) BadgeTone.WARNING else BadgeTone.INFO
                        )
                    }
                    Text(
                        "Partner Managers can hire up to 2 collectors (max 2 slots per manager). Review pending hires to Approve or Reject collector access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        val sortedCollectors = partnerCollectors.sortedWith(
            compareBy<PartnerCollector> {
                when {
                    it.isPending -> 0
                    it.isActive -> 1
                    it.isRejected -> 2
                    else -> 3
                }
            }.thenBy { it.managerEmail }.thenBy { it.slotNumber }
        )

        if (sortedCollectors.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No collector hires yet",
                    subtitle = "Partner Collector requests hired by PisoWiFi Partner Managers will appear here for Admin approval."
                )
            }
        } else {
            items(sortedCollectors, key = { "adm_col_${it.id.ifBlank { it.resolvedEmail }}" }) { col ->
                val badgeTone = when {
                    col.isActive -> BadgeTone.SUCCESS
                    col.isPending -> BadgeTone.WARNING
                    else -> BadgeTone.DANGER
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("admin_collector_card_${col.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Slot ${col.slotNumber}: ${col.displayName.ifBlank { col.resolvedEmail }}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    col.resolvedEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Manager: ${col.managerName.ifBlank { col.managerEmail }} (${col.managerEmail})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (col.phone.isNotBlank()) {
                                    Text(
                                        "Phone: ${col.phone}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            GenericStatusBadge(label = col.status, tone = badgeTone)
                        }
                        if (col.notes.isNotBlank()) {
                            Text(
                                col.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!col.isActive) {
                                Button(
                                    onClick = { onReviewPartnerCollector(col, "ACTIVE") },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_approve_collector_${col.id}")
                                ) {
                                    Text("Approve")
                                }
                            }
                            if (col.isPending) {
                                OutlinedButton(
                                    onClick = { onReviewPartnerCollector(col, "REJECTED") },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_reject_collector_${col.id}")
                                ) {
                                    Text("Reject", color = MaterialTheme.colorScheme.error)
                                }
                            } else if (col.isActive) {
                                OutlinedButton(
                                    onClick = { onReviewPartnerCollector(col, "SUSPENDED") },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Suspend")
                                }
                            }
                            TextButton(
                                onClick = { onDeletePartnerCollector(col) },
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
    }

    if (showCreateDialog || editingManager != null) {
        val current = editingManager
        val isEdit = current != null
        var email by remember(current) { mutableStateOf(current?.email ?: "") }
        var displayName by remember(current) { mutableStateOf(current?.displayName ?: "") }
        var phone by remember(current) { mutableStateOf(current?.phone ?: "") }
        var notes by remember(current) { mutableStateOf(current?.notes ?: "") }
        var mgrType by remember(current, createDefaultType) { mutableStateOf(current?.resolvedManagerType ?: createDefaultType) }
        var isActive by remember(current) { mutableStateOf(current?.isActive ?: true) }

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingManager = null
            },
            title = {
                Text(
                    when {
                        isEdit -> "Edit Manager"
                        mgrType == ManagerType.PISOWIFI_PARTNER -> "Create PisoWiFi Partner Manager"
                        else -> "Create Operations Manager"
                    }
                )
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Manager Workspace Scope", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ManagerType.entries.forEach { t ->
                            FilterChip(
                                selected = mgrType == t,
                                onClick = { mgrType = t },
                                label = { Text(if (t == ManagerType.PISOWIFI_PARTNER) "PisoWiFi Partners Only" else "Operations") },
                                modifier = Modifier.testTag("manager_type_chip_${t.name}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { if (!isEdit) email = it },
                        readOnly = isEdit,
                        label = { Text("Manager Google Email *") },
                        placeholder = { Text("manager@gmail.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manager_email_input")
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manager_name_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Contact Mobile Number") },
                        placeholder = { Text("0917 123 4567") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        trailingIcon = {
                            ContactPhonePickerButton(
                                onPhonePicked = { phone = it },
                                testTag = "admin_mgr_pick_contact_button"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("manager_phone_input")
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Area / Department Notes") },
                        placeholder = {
                            Text(
                                if (mgrType == ManagerType.PISOWIFI_PARTNER) "e.g., Cebu PisoWiFi Partner Hub"
                                else "e.g., Metro Manila Operations"
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("manager_notes_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Account Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = isActive,
                            onCheckedChange = { isActive = it },
                            modifier = Modifier.testTag("manager_active_switch")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val nextStatus = if (isActive) ManagerStatus.ACTIVE else ManagerStatus.SUSPENDED
                        saveMgr(email.trim(), displayName.trim(), phone.trim(), notes.trim(), nextStatus, mgrType)
                        showCreateDialog = false
                        editingManager = null
                    },
                    enabled = email.trim().contains("@") && displayName.trim().isNotBlank(),
                    modifier = Modifier.testTag("save_manager_button")
                ) {
                    Text(if (isEdit) "Save Changes" else "Create Manager")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDialog = false
                    editingManager = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    val toDelete = deleteTarget
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove Manager?") },
            text = { Text("Remove ${toDelete.displayName} (${toDelete.email}) from Manager monitoring access?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteManager(toDelete)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreateCoAdminDialog || editingCoAdmin != null) {
        val current = editingCoAdmin
        val isEdit = current != null
        var email by remember(current) { mutableStateOf(current?.email ?: "") }
        var displayName by remember(current) { mutableStateOf(current?.displayName ?: "") }
        var notes by remember(current) { mutableStateOf(current?.notes ?: "") }
        var isActive by remember(current) { mutableStateOf(current?.isActive ?: true) }

        AlertDialog(
            onDismissRequest = {
                showCreateCoAdminDialog = false
                editingCoAdmin = null
            },
            title = { Text(if (isEdit) "Edit Co-Admin" else "Create Co-Admin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { if (!isEdit) email = it },
                        readOnly = isEdit,
                        label = { Text("Co-Admin Google Email *") },
                        placeholder = { Text("coadmin@gmail.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("coadmin_email_input")
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("coadmin_name_input")
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Responsibility Notes") },
                        placeholder = { Text("e.g., National Ops Co-Admin") },
                        modifier = Modifier.fillMaxWidth().testTag("coadmin_notes_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Co-Admin Active", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = isActive,
                            onCheckedChange = { isActive = it },
                            modifier = Modifier.testTag("coadmin_active_switch")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveCoAdmin(
                            email.trim(),
                            displayName.trim(),
                            notes.trim(),
                            if (isActive) ManagerStatus.ACTIVE else ManagerStatus.SUSPENDED
                        )
                        showCreateCoAdminDialog = false
                        editingCoAdmin = null
                    },
                    enabled = email.trim().contains("@") && displayName.trim().isNotBlank(),
                    modifier = Modifier.testTag("save_coadmin_button")
                ) {
                    Text(if (isEdit) "Save Changes" else "Create Co-Admin")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateCoAdminDialog = false
                    editingCoAdmin = null
                }) { Text("Cancel") }
            }
        )
    }

    val coAdminToDelete = deleteCoAdminTarget
    if (coAdminToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteCoAdminTarget = null },
            title = { Text("Remove Co-Admin?") },
            text = { Text("Remove ${coAdminToDelete.displayName} (${coAdminToDelete.email}) from Co-Admin access?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCoAdmin(coAdminToDelete)
                        deleteCoAdminTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCoAdminTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AdminCategoriesTab(
    categories: List<RepairCategoryItem>,
    isBusy: Boolean,
    onSaveCategory: (
        categoryId: String?,
        name: String,
        description: String,
        serviceType: ServiceType,
        active: Boolean,
        sortOrder: Long
    ) -> Unit,
    onDeleteCategory: (RepairCategoryItem) -> Unit,
    onResetStandardCategories: (() -> Unit)? = null
) {
    var filterType by remember { mutableStateOf("ALL") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<RepairCategoryItem?>(null) }
    var deleteTarget by remember { mutableStateOf<RepairCategoryItem?>(null) }

    val filtered = remember(categories, filterType) {
        when (filterType) {
            ServiceType.REPAIR_CATEGORY.name -> categories.filter { it.serviceType != ServiceType.OTHER_SERVICE.name }
            ServiceType.OTHER_SERVICE.name -> categories.filter { it.serviceType == ServiceType.OTHER_SERVICE.name }
            else -> categories
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("admin_categories_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Repair Categories & Other Services", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Create or edit repair categories and additional technical services shown in Customer booking and Technician specialty profiles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showCreateDialog = true },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_add_category_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add Category / Service")
                    }
                    if (onResetStandardCategories != null) {
                        OutlinedButton(
                            onClick = onResetStandardCategories,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_reset_categories_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Restore 8 Standard Categories")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = filterType == "ALL", onClick = { filterType = "ALL" }, label = { Text("All (${categories.size})") })
                FilterChip(
                    selected = filterType == ServiceType.REPAIR_CATEGORY.name,
                    onClick = { filterType = ServiceType.REPAIR_CATEGORY.name },
                    label = { Text("Repair Categories") }
                )
                FilterChip(
                    selected = filterType == ServiceType.OTHER_SERVICE.name,
                    onClick = { filterType = ServiceType.OTHER_SERVICE.name },
                    label = { Text("Other Services") }
                )
            }
        }

        items(filtered, key = { it.id.ifBlank { it.name } }) { cat ->
            val typeEnum = ServiceType.fromRaw(cat.serviceType)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder(),
                modifier = Modifier.fillMaxWidth().testTag("category_card_${cat.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(cat.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GenericStatusBadge(
                                label = typeEnum.label,
                                tone = if (typeEnum == ServiceType.OTHER_SERVICE) BadgeTone.WARNING else BadgeTone.INFO
                            )
                            GenericStatusBadge(
                                label = if (cat.active) "Active" else "Inactive",
                                tone = if (cat.active) BadgeTone.SUCCESS else BadgeTone.DANGER
                            )
                        }
                    }
                    if (cat.description.isNotBlank()) {
                        Text(cat.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Order #${cat.sortOrder}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = {
                                onSaveCategory(cat.id, cat.name, cat.description, typeEnum, !cat.active, cat.sortOrder)
                            },
                            enabled = !isBusy
                        ) {
                            Text(if (cat.active) "Disable" else "Enable")
                        }
                        OutlinedButton(
                            onClick = { editingCategory = cat },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("edit_category_${cat.id}")
                        ) {
                            Text("Edit")
                        }
                        TextButton(
                            onClick = { deleteTarget = cat },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("delete_category_${cat.id}")
                        ) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingCategory != null) {
        val current = editingCategory
        val isEdit = current != null
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var desc by remember(current) { mutableStateOf(current?.description ?: "") }
        var serviceType by remember(current) { mutableStateOf(ServiceType.fromRaw(current?.serviceType)) }
        var active by remember(current) { mutableStateOf(current?.active ?: true) }
        var sortOrderText by remember(current) {
            mutableStateOf((current?.sortOrder ?: (categories.size + 1L)).toString())
        }

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingCategory = null
            },
            title = { Text(if (isEdit) "Edit Category / Service" else "Add Category / Service") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Category or Service Name *") },
                        placeholder = { Text("e.g., Solar Inverter Setup") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("category_name_input")
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description") },
                        placeholder = { Text("Scope of repair or technical service") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("category_desc_input")
                    )
                    Text("Service Classification", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = serviceType == ServiceType.REPAIR_CATEGORY,
                            onClick = { serviceType = ServiceType.REPAIR_CATEGORY },
                            label = { Text("Repair Category") },
                            modifier = Modifier.testTag("category_type_repair")
                        )
                        FilterChip(
                            selected = serviceType == ServiceType.OTHER_SERVICE,
                            onClick = { serviceType = ServiceType.OTHER_SERVICE },
                            label = { Text("Other Service") },
                            modifier = Modifier.testTag("category_type_other")
                        )
                    }
                    OutlinedTextField(
                        value = sortOrderText,
                        onValueChange = { sortOrderText = it },
                        label = { Text("Display Order") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Visible to Customers & Techs", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = active,
                            onCheckedChange = { active = it },
                            modifier = Modifier.testTag("category_active_switch")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val order = sortOrderText.toLongOrNull() ?: (categories.size + 1L)
                        onSaveCategory(current?.id, name.trim(), desc.trim(), serviceType, active, order)
                        showCreateDialog = false
                        editingCategory = null
                    },
                    enabled = name.trim().isNotBlank(),
                    modifier = Modifier.testTag("save_category_button")
                ) {
                    Text(if (isEdit) "Save" else "Create")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDialog = false
                    editingCategory = null
                }) { Text("Cancel") }
            }
        )
    }

    val catToDelete = deleteTarget
    if (catToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete \"${catToDelete.name}\"?") },
            text = { Text("Existing repair jobs keep their recorded category name, while new bookings will no longer list it.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(catToDelete)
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
fun AdminHistoryTab(
    completedJobs: List<RepairJob>,
    onOpenJob: (String) -> Unit,
    modifier: Modifier = Modifier,
    isBusy: Boolean = false,
    onResetHistory: (() -> Unit)? = null,
    deliveredOrders: List<ProductOrder> = emptyList()
) {
    val totalBilledCentavos = remember(completedJobs) {
        completedJobs.sumOf { it.quotedTotalCentavos }
    }
    val totalDeliveredCentavos = remember(deliveredOrders) {
        deliveredOrders.sumOf { it.totalCentavos }
    }
    var showResetHistoryConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_history_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Completed Repairs & Delivered Orders",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        GenericStatusBadge(
                            label = "${completedJobs.size + deliveredOrders.size} Archived",
                            tone = BadgeTone.SUCCESS
                        )
                    }
                    Text(
                        text = "Repairs completed by technicians (${CurrencyFormatter.formatCentavos(totalBilledCentavos)}) and delivered product orders (${CurrencyFormatter.formatCentavos(totalDeliveredCentavos)}) move here automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onResetHistory != null) {
                        OutlinedButton(
                            onClick = { showResetHistoryConfirm = true },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("admin_reset_history_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset History", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        if (completedJobs.isEmpty() && deliveredOrders.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No completed jobs or delivered products yet",
                    subtitle = "Completed repairs and delivered marketplace orders transfer here automatically."
                )
            }
        } else {
            if (deliveredOrders.isNotEmpty()) {
                item {
                    Text(
                        text = "Delivered Product Orders (${deliveredOrders.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(deliveredOrders, key = { "delivered_order_${it.id.ifBlank { it.orderCode }}" }) { order ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier.fillMaxWidth().testTag("history_delivered_order_${order.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(order.orderCode, style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.primary)
                                GenericStatusBadge("Delivered", BadgeTone.SUCCESS)
                            }
                            Text("${order.productName} × ${order.quantity} — ${CurrencyFormatter.formatCentavos(order.totalCentavos)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Customer: ${order.customerName} • ${order.cityArea}", style = MaterialTheme.typography.bodySmall)
                            if (order.assignedTechnicianName.isNotBlank()) {
                                Text("Delivered by Tech: ${order.assignedTechnicianName}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            if (order.deliveryNotes.isNotBlank()) {
                                Text("Notes: ${order.deliveryNotes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (order.hasTechReview && order.techRating > 0L) {
                                Text(
                                    text = "Customer Delivery Rating: ${order.techRating} ★" +
                                        if (order.techReviewComment.isNotBlank()) " — \"${order.techReviewComment}\"" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WiFastEmerald
                                )
                            }
                        }
                    }
                }
            }

            if (completedJobs.isNotEmpty()) {
                item {
                    Text(
                        text = "Completed Repair Jobs (${completedJobs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(completedJobs, key = { it.id }) { job ->
                    RepairJobCard(
                        job = job,
                        onClick = { onOpenJob(job.id) },
                        trailingAction = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Invoice #INV-${job.jobCode} • ${CurrencyFormatter.formatCentavos(job.quotedTotalCentavos)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                        color = WiFastEmerald
                                    )
                                    if (job.extraPartsCentavos > 0L) {
                                        Text(
                                            text = "Includes extra parts: ${CurrencyFormatter.formatCentavos(job.extraPartsCentavos)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onOpenJob(job.id) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("history_inspect_job_${job.id}")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Inspect")
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showResetHistoryConfirm && onResetHistory != null) {
        AlertDialog(
            onDismissRequest = { showResetHistoryConfirm = false },
            modifier = Modifier.testTag("reset_history_confirm_dialog"),
            title = { Text("Reset Completed Job History?") },
            text = {
                Text("This permanently clears all completed, customer-confirmed, and closed job orders from Administrator History. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetHistory()
                        showResetHistoryConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_reset_history_button")
                ) { Text("Reset History") }
            },
            dismissButton = {
                TextButton(onClick = { showResetHistoryConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
