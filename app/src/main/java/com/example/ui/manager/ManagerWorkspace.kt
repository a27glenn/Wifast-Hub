package com.example.ui.manager

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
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
import com.example.notifications.SoundAlertPlayer
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastBlue
import com.example.ui.theme.WiFastEmerald
import com.example.ui.theme.WiFastRose
import com.example.util.CommissionCalculator
import com.example.util.CurrencyFormatter
import com.example.util.ImageAttachmentUtils
import com.example.util.LocationHelper
import com.example.viewmodel.MarketplaceViewModel
import java.util.Locale

@Composable
fun ManagerWorkspace(
    users: List<UserProfile>,
    technicians: List<TechnicianProfile>,
    jobs: List<RepairJob>,
    disputes: List<Dispute>,
    onOpenJob: (String) -> Unit,
    modifier: Modifier = Modifier,
    myManagerRecord: ManagerRecord? = null,
    isBusy: Boolean = false,
    onUploadManagerPhoto: (String) -> Unit = {},
    viewModel: MarketplaceViewModel? = null,
    departments: List<Department> = emptyList(),
    managers: List<ManagerRecord> = emptyList(),
    products: List<ProductItem> = emptyList(),
    productOrders: List<ProductOrder> = emptyList(),
    categories: List<RepairCategoryItem> = RepairCategories.DEFAULT_ITEMS,
    platformSettings: PlatformSettings = PlatformSettings(),
    allAffiliatePayoutRequests: List<AffiliatePayoutRequest> = emptyList(),
    banners: List<MarketplaceBanner> = emptyList(),
    payments: List<PaymentRecord> = emptyList(),
    branches: List<Branch> = emptyList(),
    partners: List<PisoWifiPartner> = emptyList()
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Overview, 1=Customers, 2=Technicians, 3=Repairs, 4=Departments, 5=Marketplace, 6=Analytics & Links, 7=Partners & Branches
    val callerEmail = viewModel?.currentUserEmail.orEmpty()
    val isAdminRole = viewModel?.isAdmin?.value == true && viewModel.workspaceMode.value == com.example.viewmodel.WorkspaceMode.ADMIN

    val customerProfiles = remember(users, jobs) {
        val byUid = linkedMapOf<String, UserProfile>()
        users.filter { it.role == UserRole.CUSTOMER.name }
            .forEach { u -> byUid[u.uid.ifBlank { u.id }] = u }
        jobs.forEach { j ->
            if (j.customerId.isNotBlank() && j.customerId !in byUid) {
                val matched = users.firstOrNull { it.uid == j.customerId || it.id == j.customerId }
                byUid[j.customerId] = matched ?: UserProfile(
                    id = j.customerId,
                    uid = j.customerId,
                    displayName = j.customerName.ifBlank { "Customer" },
                    city = j.cityArea,
                    accountNumber = AccountNumberHelper.generateForUid(j.customerId)
                )
            }
        }
        byUid.values.toList()
    }

    val pendingClaimsCount = remember(jobs) {
        jobs.count { it.managerApprovalStatus == "PENDING" && it.requestedTechnicianName.isNotBlank() }
    }
    val pendingReviewCount = remember(jobs) {
        jobs.count { it.status == JobStatus.PENDING.name }
    }
    val pendingPaymentsCount = remember(payments) {
        payments.count { PaymentVerificationStatus.fromRaw(it.verificationStatus) == PaymentVerificationStatus.PENDING_VERIFICATION }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    val alerts = pendingClaimsCount + pendingReviewCount
                    Text(if (alerts > 0) "Overview ($alerts)" else "Overview")
                },
                icon = { Icon(Icons.Filled.Dashboard, contentDescription = null) },
                modifier = Modifier.testTag("manager_tab_overview")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Customers (${customerProfiles.size})") },
                icon = { Icon(Icons.Filled.People, contentDescription = null) },
                modifier = Modifier.testTag("manager_tab_customers")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Technicians (${technicians.size})") },
                icon = { Icon(Icons.Filled.Engineering, contentDescription = null) },
                modifier = Modifier.testTag("manager_tab_technicians")
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Repairs (${jobs.size})") },
                icon = { Icon(Icons.Filled.Build, contentDescription = null) },
                modifier = Modifier.testTag("manager_tab_jobs")
            )
            Tab(
                selected = selectedTab == 4,
                onClick = { selectedTab = 4 },
                text = { Text("Departments (${departments.size})") },
                icon = { Icon(Icons.Filled.AccountTree, contentDescription = null) },
                modifier = Modifier.testTag("manager_tab_departments")
            )
            Tab(
                selected = selectedTab == 5,
                onClick = { selectedTab = 5 },
                text = { Text("Marketplace (${products.size})") },
                icon = { Icon(Icons.Filled.Storefront, contentDescription = null) },
                modifier = Modifier.testTag("manager_tab_marketplace")
            )
            val pendingAnalyticsCount = allAffiliatePayoutRequests.count { it.status == PayoutStatus.PENDING.name } + pendingPaymentsCount
            Tab(
                selected = selectedTab == 6,
                onClick = { selectedTab = 6 },
                text = {
                    Text(if (pendingAnalyticsCount > 0) "Payments & Stats ($pendingAnalyticsCount)" else "Analytics & Links")
                },
                icon = { Icon(Icons.Filled.Analytics, contentDescription = null) },
                modifier = Modifier.testTag("manager_tab_analytics")
            )
            Tab(
                selected = selectedTab == 7,
                onClick = { selectedTab = 7 },
                text = { Text("Branches (${branches.size})") },
                icon = { Icon(Icons.Filled.Storefront, contentDescription = null) },
                modifier = Modifier.testTag("manager_tab_partners_branches")
            )
        }

        when (selectedTab) {
            0 -> ManagerOverviewTab(
                myManagerRecord = myManagerRecord,
                isBusy = isBusy,
                onUploadManagerPhoto = onUploadManagerPhoto,
                onSaveContactPhone = { phone ->
                    viewModel?.updateMyManagerProfile(phone, myManagerRecord?.photoBase64.orEmpty())
                },
                customersCount = customerProfiles.size,
                technicians = technicians,
                jobs = jobs,
                disputes = disputes,
                departments = departments,
                callerEmail = callerEmail,
                isAdmin = isAdminRole,
                pendingPaymentsCount = pendingPaymentsCount,
                onApproveClaim = { job, approve -> viewModel?.managerReviewTechClaim(job, approve) },
                onPublishToOpen = { job -> viewModel?.managerPublishJobToOpen(job) },
                onAssignTech = { job, tech -> viewModel?.adminAssignTechnician(job, tech) },
                onOpenJob = onOpenJob,
                onNavigateTab = { selectedTab = it }
            )
            1 -> ManagerCustomersTab(
                customers = customerProfiles,
                jobs = jobs,
                categories = categories,
                departments = departments,
                isBusy = isBusy,
                onOpenJob = onOpenJob,
                onCreateCustomerRepair = { cust, cat, dev, prob, city, addr, phone, sched, dateMs, deptId ->
                    viewModel?.managerCreateCustomerRepairJob(
                        customer = cust,
                        category = cat,
                        deviceModel = dev,
                        problemDescription = prob,
                        cityArea = city,
                        fullAddress = addr,
                        contactPhone = phone,
                        preferredSchedule = sched,
                        preferredDateMillis = dateMs,
                        departmentId = deptId
                    )
                }
            )
            2 -> ManagerTechniciansTab(
                technicians = technicians,
                jobs = jobs,
                isBusy = isBusy,
                onUpdateTechStatus = { tech, st, reason -> viewModel?.adminSetTechnicianStatus(tech, st, reason) },
                onDeleteTech = { tech -> viewModel?.deleteTechnicianAccount(tech) }
            )
            3 -> ManagerJobsTab(
                jobs = jobs,
                technicians = technicians,
                customers = customerProfiles,
                departments = departments,
                callerEmail = callerEmail,
                isAdmin = isAdminRole,
                isBusy = isBusy,
                onOpenJob = onOpenJob,
                onAssignTech = { job, tech -> viewModel?.adminAssignTechnician(job, tech) },
                onPublishToOpen = { job -> viewModel?.managerPublishJobToOpen(job) },
                onReviewClaim = { job, approve -> viewModel?.managerReviewTechClaim(job, approve) },
                onEditJobInfo = { job, dev, prob, city, sched, dateMs, schSt, rem, notes, deptId ->
                    viewModel?.managerUpdateJobInfoAndRemarks(
                        job = job,
                        deviceModel = dev,
                        problemDescription = prob,
                        cityArea = city,
                        preferredSchedule = sched,
                        preferredDateMillis = dateMs,
                        scheduleStatus = schSt,
                        scheduleRemarks = rem,
                        latestNotes = notes,
                        departmentId = deptId
                    )
                },
                onDeleteJob = { job -> viewModel?.deleteRepairJob(job) },
                onMarkJobCompleted = { job, note -> viewModel?.managerMarkJobCompleted(job, note) }
            )
            4 -> DepartmentsManagementTab(
                departments = departments,
                managers = managers,
                categories = categories,
                isBusy = isBusy,
                onSaveDepartment = { id, name, desc, cats, emails, names, maxMgrs, active ->
                    viewModel?.saveDepartment(id, name, desc, cats, emails, names, maxMgrs, active)
                },
                onDeleteDepartment = { dept -> viewModel?.deleteDepartment(dept) },
                technicians = technicians,
                onSaveDepartmentWithTechs = { id, name, desc, cats, emails, names, maxMgrs, active, techIds, techNames, maxTechs ->
                    viewModel?.saveDepartment(id, name, desc, cats, emails, names, maxMgrs, active, techIds, techNames, maxTechs)
                }
            )
            5 -> ProductMarketplaceManagementTab(
                products = products,
                productOrders = productOrders,
                isBusy = isBusy,
                onSaveProduct = { id, name, cat, desc, brand, price, stock, unit, img, active ->
                    viewModel?.saveProduct(id, name, cat, desc, brand, price, stock, unit, img, active)
                },
                onDeleteProduct = { prod -> viewModel?.deleteProduct(prod) },
                onUpdateOrderStatus = { order, st, notes -> viewModel?.updateProductOrderStatus(order, st, notes) },
                technicians = technicians,
                onAssignTechToOrder = { order, tech -> viewModel?.assignTechnicianToProductOrder(order, tech) },
                banners = banners,
                onSaveBanner = { id, title, subtitle, badge, img, link, order, active ->
                    viewModel?.saveMarketplaceBanner(id, title, subtitle, badge, img, link, order, active)
                },
                onDeleteBanner = { banner -> viewModel?.deleteMarketplaceBanner(banner) }
            )
            6 -> ManagerAnalyticsAndLinksTab(
                jobs = jobs,
                productOrders = productOrders,
                platformSettings = platformSettings,
                affiliatePayoutRequests = allAffiliatePayoutRequests,
                payments = payments,
                isBusy = isBusy,
                onSaveOperationalSettings = { fbUrl, appUrl, prodUrl, baseFee, perKmFee, defaultLabor, defaultInstall, affFlat, beepEn, beepPreset, beepFreq, beepDur, beepRep, beepVol ->
                    viewModel?.saveManagerOperationalSettings(
                        facebookPageUrl = fbUrl,
                        appInviteBaseUrl = appUrl,
                        productShareBaseUrl = prodUrl,
                        deliveryBaseFeeCentavos = baseFee,
                        deliveryPerKmFeeCentavos = perKmFee,
                        defaultLaborCentavos = defaultLabor,
                        defaultInstallationCentavos = defaultInstall,
                        affiliateFlatCommissionCentavos = affFlat,
                        notificationBeepEnabled = beepEn,
                        notificationBeepPreset = beepPreset,
                        notificationBeepFreqHz = beepFreq,
                        notificationBeepDurationMs = beepDur,
                        notificationBeepRepeat = beepRep,
                        notificationBeepVolume = beepVol
                    )
                },
                onProcessAffiliatePayout = { req, status, ref, notes ->
                    viewModel?.processAffiliatePayout(req, status, ref, notes)
                },
                onVerifyPayment = { pay, verify, notes ->
                    viewModel?.adminVerifyPayment(pay, verify, notes)
                }
            )
            7 -> ManagerPartnersAndBranchesTab(
                branches = branches,
                partners = partners,
                isBusy = isBusy,
                onSaveBranch = { id, name, cityArea, coverageAreas, address, phone, active ->
                    viewModel?.saveBranch(
                        existingBranchId = id,
                        name = name,
                        cityArea = cityArea,
                        coverageAreas = coverageAreas,
                        address = address,
                        phone = phone,
                        active = active
                    )
                },
                onDeleteBranch = { branch -> viewModel?.deleteBranch(branch) },
                onUpdatePartnerStatus = { partnerId, status ->
                    viewModel?.updatePartnerStatus(partnerId, status)
                }
            )
        }
    }
}

@Composable
private fun ManagerOverviewTab(
    myManagerRecord: ManagerRecord?,
    isBusy: Boolean,
    onUploadManagerPhoto: (String) -> Unit,
    onSaveContactPhone: (String) -> Unit,
    customersCount: Int,
    technicians: List<TechnicianProfile>,
    jobs: List<RepairJob>,
    disputes: List<Dispute>,
    departments: List<Department>,
    callerEmail: String,
    isAdmin: Boolean,
    pendingPaymentsCount: Int,
    onApproveClaim: (RepairJob, Boolean) -> Unit,
    onPublishToOpen: (RepairJob) -> Unit,
    onAssignTech: (RepairJob, TechnicianProfile) -> Unit,
    onOpenJob: (String) -> Unit,
    onNavigateTab: (Int) -> Unit
) {
    val context = LocalContext.current
    var photoError by remember { mutableStateOf<String?>(null) }
    var phoneInput by remember(myManagerRecord?.phone) { mutableStateOf(myManagerRecord?.phone ?: "") }
    var assignTargetJob by remember { mutableStateOf<RepairJob?>(null) }

    val approvedTechsList = remember(technicians) {
        technicians.filter { it.approvalStatus == TechApprovalStatus.APPROVED.name }
    }
    val approvedTechs = approvedTechsList.size
    val onlineTechs = approvedTechsList.count { it.isOnline }
    val pendingTechs = technicians.count { it.approvalStatus == TechApprovalStatus.PENDING.name }
    val activeJobs = jobs.count {
        it.status !in listOf(JobStatus.CLOSED.name, JobStatus.CANCELLED.name, JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name)
    }
    val completedJobs = jobs.count {
        it.status in listOf(JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name, JobStatus.CLOSED.name)
    }
    val openDisputes = disputes.count { it.status in listOf(DisputeStatus.OPEN.name, DisputeStatus.UNDER_REVIEW.name) }

    val pendingClaims = remember(jobs) {
        jobs.filter { it.managerApprovalStatus == "PENDING" && it.requestedTechnicianName.isNotBlank() }
    }
    val pendingReviewJobs = remember(jobs) {
        jobs.filter { it.status == JobStatus.PENDING.name }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("manager_overview_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatar(
                            displayName = myManagerRecord?.displayName?.ifBlank { "Manager" } ?: "Manager",
                            photoBase64 = myManagerRecord?.photoBase64.orEmpty(),
                            size = 56.dp,
                            modifier = Modifier.testTag("manager_profile_avatar")
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = myManagerRecord?.displayName?.ifBlank { "WiFast Operations Manager" } ?: "WiFast Operations Manager",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = myManagerRecord?.email?.ifBlank { "Operations Monitoring Profile" } ?: "Operations Monitoring Profile",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (photoError != null) {
                                Text(
                                    text = photoError ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        PhotoSourcePickerButton(
                            label = if (myManagerRecord?.photoBase64?.isNotBlank() == true) "Change" else "Photo",
                            onImageSelected = { uri ->
                                ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                                    .onSuccess { encoded ->
                                        photoError = null
                                        onUploadManagerPhoto(encoded)
                                    }
                                    .onFailure { photoError = it.localizedMessage }
                            },
                            enabled = !isBusy,
                            outlined = true,
                            testTag = "manager_pick_profile_photo_button"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            label = { Text("Manager Contact Number") },
                            placeholder = { Text("0917 123 4567") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            trailingIcon = {
                                ContactPhonePickerButton(
                                    onPhonePicked = { phoneInput = it },
                                    testTag = "manager_pick_contact_button"
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("manager_self_phone_input")
                        )
                        FilledTonalButton(
                            onClick = { onSaveContactPhone(phoneInput.trim()) },
                            enabled = !isBusy && myManagerRecord != null && phoneInput.trim().length >= 5,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("manager_save_contact_button")
                        ) {
                            Text("Save Contact")
                        }
                    }
                }
            }
        }

        if (pendingClaims.isNotEmpty()) {
            item {
                Text(
                    text = "Technician Job Claims Awaiting Manager Approval (${pendingClaims.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WiFastAmber
                )
            }
            items(pendingClaims, key = { "claim_${it.id}" }) { job ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("manager_claim_card_${job.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${job.jobCode} • ${job.category} (${job.deviceModel})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Requested by Technician: ${job.requestedTechnicianName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("Customer: ${job.customerName} • ${job.cityArea}", style = MaterialTheme.typography.bodySmall)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onApproveClaim(job, true) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_approve_claim_${job.id}")
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Approve Claim")
                            }
                            OutlinedButton(
                                onClick = { onApproveClaim(job, false) },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_decline_claim_${job.id}")
                            ) {
                                Text("Decline", color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(
                                onClick = { onOpenJob(job.id) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Inspect") }
                        }
                    }
                }
            }
        }

        if (pendingReviewJobs.isNotEmpty()) {
            item {
                Text(
                    text = "New Job Orders Awaiting First Review (${pendingReviewJobs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(pendingReviewJobs, key = { "review_${it.id}" }) { job ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("manager_pending_job_card_${job.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${job.jobCode} • ${job.category} (${job.deviceModel})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text("${job.customerName} • ${job.cityArea}", style = MaterialTheme.typography.bodySmall)
                        Text(job.problemDescription, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { assignTargetJob = job },
                                enabled = !isBusy && approvedTechsList.isNotEmpty(),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_overview_assign_${job.id}")
                            ) {
                                Text("Assign Tech")
                            }
                            FilledTonalButton(
                                onClick = { onPublishToOpen(job) },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_overview_open_job_${job.id}")
                            ) {
                                Text("Open to Techs")
                            }
                            TextButton(
                                onClick = { onOpenJob(job.id) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Inspect") }
                        }
                    }
                }
            }
        }

        item {
            Text("Manager Operations Monitor", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Review new job orders first, assign active technicians, approve claims, and manage departments & marketplace.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard("Customers", customersCount.toString(), Icons.Filled.People, modifier = Modifier.weight(1f))
                StatMetricCard("Verified (Online)", "$approvedTechs ($onlineTechs)", Icons.Filled.VerifiedUser, WiFastEmerald, Modifier.weight(1f))
                StatMetricCard("Pending Techs", pendingTechs.toString(), Icons.Filled.PendingActions, WiFastAmber, Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard("Total Jobs", jobs.size.toString(), Icons.AutoMirrored.Filled.Assignment, modifier = Modifier.weight(1f))
                StatMetricCard("Active", activeJobs.toString(), Icons.Filled.Handyman, WiFastBlue, Modifier.weight(1f))
                StatMetricCard("Completed", completedJobs.toString(), Icons.Filled.CheckCircle, WiFastEmerald, Modifier.weight(1f))
            }
        }
        item {
            StatMetricCard(
                "Open / Under-Review Disputes",
                openDisputes.toString(),
                Icons.Filled.Gavel,
                WiFastRose,
                Modifier.fillMaxWidth()
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = { onNavigateTab(1) }) {
                    Icon(Icons.Filled.People, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Monitor Customers")
                }
                FilledTonalButton(onClick = { onNavigateTab(2) }) {
                    Icon(Icons.Filled.Engineering, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Manage Technicians")
                }
                FilledTonalButton(onClick = { onNavigateTab(3) }) {
                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Manage Repairs")
                }
                FilledTonalButton(onClick = { onNavigateTab(4) }) {
                    Icon(Icons.Filled.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Departments")
                }
                FilledTonalButton(onClick = { onNavigateTab(5) }) {
                    Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Marketplace")
                }
                FilledTonalButton(onClick = { onNavigateTab(6) }) {
                    Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pendingPaymentsCount > 0) "Verify Payments ($pendingPaymentsCount)" else "Payments & Stats")
                }
            }
        }
    }

    val jobToAssign = assignTargetJob
    if (jobToAssign != null) {
        AssignTechnicianDialog(
            job = jobToAssign,
            approvedTechs = approvedTechsList,
            departments = departments,
            callerEmail = callerEmail,
            isAdmin = isAdmin,
            onDismiss = { assignTargetJob = null },
            onSelectTech = { tech ->
                onAssignTech(jobToAssign, tech)
                assignTargetJob = null
            }
        )
    }
}

@Composable
private fun ManagerCustomersTab(
    customers: List<UserProfile>,
    jobs: List<RepairJob>,
    categories: List<RepairCategoryItem>,
    departments: List<Department>,
    isBusy: Boolean,
    onOpenJob: (String) -> Unit,
    onCreateCustomerRepair: (
        customer: UserProfile,
        category: String,
        deviceModel: String,
        problemDescription: String,
        cityArea: String,
        fullAddress: String,
        contactPhone: String,
        preferredSchedule: String,
        preferredDateMillis: Long,
        departmentId: String
    ) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var onlyActiveCustomers by remember { mutableStateOf(false) }
    var createRepairCustomer by remember { mutableStateOf<UserProfile?>(null) }

    val filtered = remember(customers, jobs, searchQuery, onlyActiveCustomers) {
        val q = searchQuery.trim().lowercase()
        customers.filter { customer ->
            val uid = customer.uid.ifBlank { customer.id }
            val custJobs = jobs.filter { it.customerId == uid }
            val acctNum = customer.accountNumber.ifBlank { AccountNumberHelper.generateForUid(uid) }
            val hasActive = custJobs.any {
                it.status !in listOf(JobStatus.CLOSED.name, JobStatus.CANCELLED.name)
            }
            val matchesFilter = !onlyActiveCustomers || hasActive
            val matchesQuery = q.isEmpty() ||
                acctNum.lowercase().contains(q) ||
                customer.displayName.lowercase().contains(q) ||
                customer.email.lowercase().contains(q) ||
                customer.city.lowercase().contains(q) ||
                customer.phone.lowercase().contains(q) ||
                custJobs.any { it.jobCode.lowercase().contains(q) }
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("manager_customers_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search account #, job order #, name, phone, email...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("manager_customer_search")
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !onlyActiveCustomers,
                    onClick = { onlyActiveCustomers = false },
                    label = { Text("All Customers (${customers.size})") }
                )
                FilterChip(
                    selected = onlyActiveCustomers,
                    onClick = { onlyActiveCustomers = true },
                    label = { Text("With Active Repairs") }
                )
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No matching customers",
                    subtitle = "Customer account numbers, profiles, and repair requests appear here."
                )
            }
        } else {
            items(filtered, key = { it.uid.ifBlank { it.id } }) { customer ->
                val uid = customer.uid.ifBlank { customer.id }
                val acctNum = customer.accountNumber.ifBlank { AccountNumberHelper.generateForUid(uid) }
                val custJobs = jobs.filter { it.customerId == uid }
                val activeCount = custJobs.count {
                    it.status !in listOf(JobStatus.CLOSED.name, JobStatus.CANCELLED.name, JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name)
                }
                var expanded by remember(uid) { mutableStateOf(false) }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("manager_customer_card_$uid")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatar(
                                displayName = customer.displayName.ifBlank { "Customer" },
                                photoBase64 = customer.photoBase64,
                                size = 44.dp,
                                modifier = Modifier.testTag("manager_customer_avatar_$uid")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = customer.displayName.ifBlank { "Customer" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Acct: $acctNum",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            GenericStatusBadge(
                                label = "${custJobs.size} jobs ($activeCount active)",
                                tone = if (activeCount > 0) BadgeTone.SUCCESS else BadgeTone.INFO
                            )
                        }
                        if (customer.email.isNotBlank()) {
                            Text(customer.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (customer.city.isNotBlank() || customer.phone.isNotBlank() || customer.address.isNotBlank()) {
                            Text(
                                text = listOfNotNull(
                                    customer.phone.takeIf { it.isNotBlank() },
                                    customer.city.takeIf { it.isNotBlank() },
                                    customer.address.takeIf { it.isNotBlank() }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = { createRepairCustomer = customer },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_create_repair_$uid")
                            ) {
                                Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Create Repair")
                            }
                            if (custJobs.isNotEmpty()) {
                                TextButton(
                                    onClick = { expanded = !expanded },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(if (expanded) "Hide History" else "Inspect ${custJobs.size} Repair(s)")
                                }
                            }
                        }
                        if (expanded && custJobs.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                custJobs.take(6).forEach { job ->
                                    OutlinedButton(
                                        onClick = { onOpenJob(job.id) },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text("${job.jobCode} • ${job.category} (${JobStatus.fromRaw(job.status).label})")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetCustomer = createRepairCustomer
    if (targetCustomer != null) {
        ManagerCreateRepairDialog(
            customer = targetCustomer,
            categories = categories,
            departments = departments,
            onDismiss = { createRepairCustomer = null },
            onSubmit = { cat, dev, prob, city, addr, phone, sched, dateMs, deptId ->
                onCreateCustomerRepair(targetCustomer, cat, dev, prob, city, addr, phone, sched, dateMs, deptId)
                createRepairCustomer = null
            }
        )
    }
}

@Composable
private fun ManagerCreateRepairDialog(
    customer: UserProfile,
    categories: List<RepairCategoryItem>,
    departments: List<Department>,
    onDismiss: () -> Unit,
    onSubmit: (
        category: String,
        deviceModel: String,
        problemDescription: String,
        cityArea: String,
        fullAddress: String,
        contactPhone: String,
        preferredSchedule: String,
        preferredDateMillis: Long,
        departmentId: String
    ) -> Unit
) {
    val activeCats = remember(categories) {
        categories.filter { it.active }.map { it.name }.ifEmpty { RepairCategories.ALL }
    }
    var category by remember(customer.uid) { mutableStateOf(activeCats.first()) }
    var deviceModel by remember(customer.uid) { mutableStateOf("") }
    var problemDescription by remember(customer.uid) { mutableStateOf("") }
    var contactPhone by remember(customer.uid) { mutableStateOf(customer.phone) }
    var cityArea by remember(customer.uid) { mutableStateOf(customer.city) }
    var fullAddress by remember(customer.uid) { mutableStateOf(customer.address) }
    var preferredSchedule by remember(customer.uid) { mutableStateOf("Morning (9AM-12PM)") }
    var departmentId by remember(customer.uid) {
        mutableStateOf(
            departments.firstOrNull { d -> d.active && d.serviceCategories.any { it.equals(activeCats.first(), ignoreCase = true) } }?.id ?: ""
        )
    }
    val schedSlots = listOf("Morning (9AM-12PM)", "Afternoon (1PM-5PM)", "Evening (5PM-8PM)", "Flexible")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Repair for ${customer.displayName.ifBlank { customer.accountNumber }}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Acct: ${customer.accountNumber.ifBlank { AccountNumberHelper.generateForUid(customer.uid) }}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.primary
                )
                Text("Category", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeCats.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                departmentId = departments.firstOrNull { d ->
                                    d.active && d.serviceCategories.any { it.equals(cat, ignoreCase = true) }
                                }?.id ?: departmentId
                            },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = deviceModel,
                    onValueChange = { deviceModel = it },
                    label = { Text("Device / Equipment *") },
                    placeholder = { Text("e.g., PisoWiFi OrangePi Box") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mgr_create_repair_device")
                )
                OutlinedTextField(
                    value = problemDescription,
                    onValueChange = { problemDescription = it },
                    label = { Text("Problem Description (SMS / Call notes) *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("mgr_create_repair_problem")
                )
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = { contactPhone = it },
                    label = { Text("Customer Contact Phone *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cityArea,
                    onValueChange = { cityArea = it },
                    label = { Text("City / Area *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fullAddress,
                    onValueChange = { fullAddress = it },
                    label = { Text("Full Address / Landmark *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Preferred Visit Window", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    schedSlots.forEach { slot ->
                        FilterChip(
                            selected = preferredSchedule == slot,
                            onClick = { preferredSchedule = slot },
                            label = { Text(slot) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        category,
                        deviceModel.trim(),
                        problemDescription.trim(),
                        cityArea.trim(),
                        fullAddress.trim(),
                        contactPhone.trim(),
                        preferredSchedule,
                        System.currentTimeMillis(),
                        departmentId
                    )
                },
                enabled = deviceModel.trim().isNotEmpty() &&
                    problemDescription.trim().length >= 5 &&
                    cityArea.trim().length >= 2 &&
                    fullAddress.trim().length >= 3 &&
                    contactPhone.trim().length >= 5,
                modifier = Modifier.testTag("mgr_submit_customer_repair_button")
            ) { Text("Create Repair Order") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ManagerTechniciansTab(
    technicians: List<TechnicianProfile>,
    jobs: List<RepairJob>,
    isBusy: Boolean = false,
    onUpdateTechStatus: (TechnicianProfile, TechApprovalStatus, String) -> Unit = { _, _, _ -> },
    onDeleteTech: (TechnicianProfile) -> Unit = {}
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var deleteTechTarget by remember { mutableStateOf<TechnicianProfile?>(null) }

    val filtered = remember(technicians, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        technicians.filter { tech ->
            val matchesStatus = when (statusFilter) {
                "ONLINE" -> tech.approvalStatus == TechApprovalStatus.APPROVED.name && tech.isOnline
                "ALL" -> true
                else -> tech.approvalStatus == statusFilter
            }
            val matchesQuery = q.isEmpty() ||
                tech.displayName.lowercase().contains(q) ||
                tech.serviceArea.lowercase().contains(q) ||
                tech.phone.lowercase().contains(q) ||
                tech.specialties.any { it.lowercase().contains(q) }
            matchesStatus && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("manager_technicians_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search technician, city, phone, or specialty...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("manager_tech_search")
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All",
                    "ONLINE" to "Active (Online)",
                    TechApprovalStatus.APPROVED.name to "Approved",
                    TechApprovalStatus.PENDING.name to "Pending",
                    TechApprovalStatus.SUSPENDED.name to "Suspended"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { statusFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No technicians match",
                    subtitle = "Try another filter or search query."
                )
            }
        } else {
            items(filtered, key = { it.techId.ifBlank { it.id } }) { tech ->
                val status = TechApprovalStatus.fromRaw(tech.approvalStatus)
                val tone = when (status) {
                    TechApprovalStatus.APPROVED -> BadgeTone.SUCCESS
                    TechApprovalStatus.PENDING -> BadgeTone.WARNING
                    TechApprovalStatus.REJECTED, TechApprovalStatus.SUSPENDED -> BadgeTone.DANGER
                }
                val activeTechJobs = jobs.count {
                    it.technicianId == tech.techId && it.status !in listOf(JobStatus.CLOSED.name, JobStatus.CANCELLED.name)
                }
                var showMap by remember(tech.techId) { mutableStateOf(false) }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("manager_tech_card_${tech.techId}")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatar(
                                displayName = tech.displayName,
                                photoBase64 = tech.photoBase64,
                                size = 42.dp,
                                modifier = Modifier.testTag("manager_tech_avatar_${tech.techId}")
                            )
                            Text(
                                tech.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            if (status == TechApprovalStatus.APPROVED) {
                                GenericStatusBadge(
                                    label = if (tech.isOnline) "Online" else "Offline",
                                    tone = if (tech.isOnline) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                            GenericStatusBadge(status.label, tone)
                        }
                        Text("Service Area: ${tech.serviceArea}", style = MaterialTheme.typography.bodySmall)
                        if (tech.phone.isNotBlank()) {
                            Text("Contact: ${tech.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            "Specialties: ${tech.specialties.joinToString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Rating: %.1f ★ (%d) • Active Jobs: %d • Completed: %d",
                                tech.ratingAvg,
                                tech.ratingCount,
                                activeTechJobs,
                                tech.completedJobsCount
                            ),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = "Rewards: ${tech.rewardTier.ifBlank { TechnicianRewardHelper.tierForPoints(tech.rewardPoints) }} Tier (${tech.rewardPoints} pts)",
                            style = MaterialTheme.typography.labelMedium,
                            color = WiFastAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showMap = !showMap },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (showMap) "Hide Live Map" else "Track Live Map")
                            }
                            if (tech.phone.isNotBlank()) {
                                FilledTonalIconButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${tech.phone.trim()}"))
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("mgr_call_tech_${tech.techId}")
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = "Call ${tech.displayName}")
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${tech.phone.trim()}"))
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("mgr_text_tech_${tech.techId}")
                                ) {
                                    Icon(Icons.Filled.Sms, contentDescription = "Text ${tech.displayName}")
                                }
                            }
                            if (status != TechApprovalStatus.APPROVED) {
                                Button(
                                    onClick = {
                                        onUpdateTechStatus(
                                            tech,
                                            TechApprovalStatus.APPROVED,
                                            if (status == TechApprovalStatus.SUSPENDED) "Reactivated by Manager" else "Approved by Manager"
                                        )
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_approve_tech_${tech.techId}")
                                ) {
                                    Text(if (status == TechApprovalStatus.SUSPENDED) "Reactivate" else "Approve")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onUpdateTechStatus(tech, TechApprovalStatus.SUSPENDED, "Suspended by Manager") },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_suspend_tech_${tech.techId}")
                                ) {
                                    Text("Suspend", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            OutlinedButton(
                                onClick = { deleteTechTarget = tech },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_delete_tech_${tech.techId}")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (showMap) {
                            TechnicianLocationMapCard(
                                technicianName = tech.displayName,
                                technician = tech,
                                customerAreaLabel = tech.serviceArea,
                                isAssignedTechnician = false
                            )
                        }
                    }
                }
            }
        }
    }

    val techToDelete = deleteTechTarget
    if (techToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTechTarget = null },
            title = { Text("Delete Technician Account?") },
            text = {
                Text("Permanently remove ${techToDelete.displayName}'s technician profile and verification records? This cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTech(techToDelete)
                        deleteTechTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_tech_button")
                ) { Text("Delete Account") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTechTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ManagerJobsTab(
    jobs: List<RepairJob>,
    technicians: List<TechnicianProfile>,
    customers: List<UserProfile>,
    departments: List<Department>,
    callerEmail: String,
    isAdmin: Boolean,
    isBusy: Boolean,
    onOpenJob: (String) -> Unit,
    onAssignTech: (RepairJob, TechnicianProfile) -> Unit,
    onPublishToOpen: (RepairJob) -> Unit,
    onReviewClaim: (RepairJob, Boolean) -> Unit,
    onEditJobInfo: (
        job: RepairJob,
        deviceModel: String,
        problemDescription: String,
        cityArea: String,
        preferredSchedule: String,
        preferredDateMillis: Long,
        scheduleStatus: JobScheduleStatus,
        scheduleRemarks: String,
        latestNotes: String,
        departmentId: String
    ) -> Unit,
    onDeleteJob: (RepairJob) -> Unit,
    onMarkJobCompleted: (RepairJob, String) -> Unit = { _, _ -> }
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterGroup by remember { mutableStateOf("ALL") }
    var assignTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    var editTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    var completeTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    var deleteTargetJob by remember { mutableStateOf<RepairJob?>(null) }

    val approvedTechs = remember(technicians) {
        technicians.filter { it.approvalStatus == TechApprovalStatus.APPROVED.name }
    }
    val accountByUid = remember(customers) {
        customers.associate { (it.uid.ifBlank { it.id }) to (it.accountNumber.ifBlank { AccountNumberHelper.generateForUid(it.uid.ifBlank { it.id }) }) }
    }

    val filtered = remember(jobs, searchQuery, filterGroup, accountByUid) {
        val q = searchQuery.trim().lowercase()
        jobs.filter { job ->
            val matchesGroup = when (filterGroup) {
                "PENDING" -> job.status == JobStatus.PENDING.name
                "CLAIMS" -> job.managerApprovalStatus == "PENDING" && job.requestedTechnicianName.isNotBlank()
                "OPEN" -> job.status == JobStatus.OPEN.name
                "ACTIVE" -> job.status !in listOf(JobStatus.CLOSED.name, JobStatus.CANCELLED.name, JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name)
                "DONE" -> job.status in listOf(JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name, JobStatus.CLOSED.name)
                "DISPUTED" -> job.status == JobStatus.DISPUTED.name
                else -> true
            }
            val acctNum = accountByUid[job.customerId].orEmpty().lowercase()
            val matchesQuery = q.isEmpty() ||
                acctNum.contains(q) ||
                job.jobCode.lowercase().contains(q) ||
                job.customerName.lowercase().contains(q) ||
                job.technicianName.lowercase().contains(q) ||
                job.category.lowercase().contains(q)
            matchesGroup && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("manager_jobs_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search job #, account #, customer, tech, category...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("manager_job_search_input")
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All",
                    "PENDING" to "Pending Review",
                    "CLAIMS" to "Tech Claims",
                    "OPEN" to "Open",
                    "ACTIVE" to "Active",
                    "DONE" to "Completed",
                    "DISPUTED" to "Disputed"
                ).forEach { (k, label) ->
                    FilterChip(selected = filterGroup == k, onClick = { filterGroup = k }, label = { Text(label) })
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No repair jobs found",
                    subtitle = "Submitted customer repair jobs appear here in real time."
                )
            }
        } else {
            items(filtered, key = { it.id }) { job ->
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
                                        onClick = { onReviewClaim(job, true) },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_approve_claim_${job.id}")
                                    ) { Text("Approve Claim") }
                                    OutlinedButton(
                                        onClick = { onReviewClaim(job, false) },
                                        enabled = !isBusy,
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_decline_claim_${job.id}")
                                    ) { Text("Decline Claim", color = MaterialTheme.colorScheme.error) }
                                }
                                if (job.status == JobStatus.PENDING.name) {
                                    FilledTonalButton(
                                        onClick = { onPublishToOpen(job) },
                                        enabled = !isBusy,
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_open_job_${job.id}")
                                    ) { Text("Open to Techs") }
                                }
                                OutlinedButton(
                                    onClick = { assignTargetJob = job },
                                    enabled = !isBusy && approvedTechs.isNotEmpty(),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_assign_tech_${job.id}")
                                ) {
                                    Text(if (job.technicianId.isBlank()) "Assign Tech" else "Reassign Tech")
                                }
                                OutlinedButton(
                                    onClick = { editTargetJob = job },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_edit_job_${job.id}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit / Remarks")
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
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_complete_job_${job.id}")
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mark Completed")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { deleteTargetJob = job },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_delete_job_${job.id}")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete", color = MaterialTheme.colorScheme.error)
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
        AssignTechnicianDialog(
            job = jobToAssign,
            approvedTechs = approvedTechs,
            departments = departments,
            callerEmail = callerEmail,
            isAdmin = isAdmin,
            onDismiss = { assignTargetJob = null },
            onSelectTech = { tech ->
                onAssignTech(jobToAssign, tech)
                assignTargetJob = null
            }
        )
    }

    val jobToEdit = editTargetJob
    if (jobToEdit != null) {
        ManagerEditJobDialog(
            job = jobToEdit,
            departments = departments,
            onDismiss = { editTargetJob = null },
            onSave = { dev, prob, city, sched, dateMs, schSt, rem, notes, deptId ->
                onEditJobInfo(jobToEdit, dev, prob, city, sched, dateMs, schSt, rem, notes, deptId)
                editTargetJob = null
            }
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
                    Text("Mark this job completed on behalf of the technician and notify customer & technician.")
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
                        onMarkJobCompleted(jobToComplete, note.trim())
                        completeTargetJob = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                    modifier = Modifier.testTag("confirm_mgr_complete_job_button")
                ) { Text("Mark Completed") }
            },
            dismissButton = {
                TextButton(onClick = { completeTargetJob = null }) { Text("Cancel") }
            }
        )
    }

    val jobToDelete = deleteTargetJob
    if (jobToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTargetJob = null },
            title = { Text("Delete Job Order ${jobToDelete.jobCode}?") },
            text = {
                Text("This permanently deletes ${jobToDelete.jobCode} (${jobToDelete.deviceModel}). This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteJob(jobToDelete)
                        deleteTargetJob = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_job_button")
                ) { Text("Delete Job Order") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargetJob = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AssignTechnicianDialog(
    job: RepairJob,
    approvedTechs: List<TechnicianProfile>,
    departments: List<Department> = emptyList(),
    callerEmail: String = "",
    isAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onSelectTech: (TechnicianProfile) -> Unit
) {
    val targetDept = remember(job, departments) {
        when {
            job.departmentId.isNotBlank() -> departments.firstOrNull { it.id == job.departmentId }
            job.category.isNotBlank() -> departments.firstOrNull { dept ->
                dept.active && dept.serviceCategories.any { it.equals(job.category, ignoreCase = true) }
            }
            else -> null
        }
    }
    val isAuthorizedManager = remember(targetDept, callerEmail, isAdmin) {
        if (isAdmin || targetDept == null || targetDept.managerEmails.isEmpty()) {
            true
        } else {
            val cleanCaller = callerEmail.trim().lowercase()
            val callerKey = if (cleanCaller.isNotBlank()) RepairCategories.normalizeEmailId(cleanCaller) else ""
            cleanCaller.isNotBlank() && targetDept.managerEmails.any { m ->
                val cleanM = m.trim().lowercase()
                cleanM == cleanCaller || RepairCategories.normalizeEmailId(cleanM) == callerKey
            }
        }
    }
    val sortedTechs = remember(approvedTechs, targetDept) {
        val scoped = if (targetDept != null && targetDept.technicianIds.isNotEmpty()) {
            approvedTechs.filter { it.techId in targetDept.technicianIds }
        } else {
            approvedTechs
        }
        scoped.sortedByDescending { it.isOnline }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Technician to ${job.jobCode}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (targetDept != null) {
                    Text(
                        text = "Department: ${targetDept.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!isAuthorizedManager && targetDept != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Department restriction: Only managers assigned to ${targetDept.name} can assign technicians for this job.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else if (sortedTechs.isEmpty()) {
                    Text(
                        if (targetDept != null && targetDept.technicianIds.isNotEmpty()) {
                            "No approved technicians are assigned to ${targetDept.name} yet."
                        } else {
                            "No approved technicians available yet."
                        }
                    )
                } else {
                    val onlineCount = sortedTechs.count { it.isOnline }
                    val offlineCount = sortedTechs.size - onlineCount
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GenericStatusBadge("$onlineCount Online", BadgeTone.SUCCESS)
                        GenericStatusBadge("$offlineCount Offline", BadgeTone.WARNING)
                    }
                    sortedTechs.forEach { tech ->
                        OutlinedButton(
                            onClick = { onSelectTech(tech) },
                            modifier = Modifier.fillMaxWidth().testTag("assign_tech_option_${tech.techId}")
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun ManagerEditJobDialog(
    job: RepairJob,
    departments: List<Department>,
    onDismiss: () -> Unit,
    onSave: (
        deviceModel: String,
        problemDescription: String,
        cityArea: String,
        preferredSchedule: String,
        preferredDateMillis: Long,
        scheduleStatus: JobScheduleStatus,
        scheduleRemarks: String,
        latestNotes: String,
        departmentId: String
    ) -> Unit
) {
    var deviceModel by remember(job.id) { mutableStateOf(job.deviceModel) }
    var problemDescription by remember(job.id) { mutableStateOf(job.problemDescription) }
    var cityArea by remember(job.id) { mutableStateOf(job.cityArea) }
    var preferredSchedule by remember(job.id) { mutableStateOf(job.preferredSchedule) }
    var scheduleStatus by remember(job.id) { mutableStateOf(JobScheduleStatus.fromRaw(job.scheduleStatus)) }
    var scheduleRemarks by remember(job.id) { mutableStateOf(job.scheduleRemarks) }
    var latestNotes by remember(job.id) { mutableStateOf(job.latestNotes) }
    var departmentId by remember(job.id) { mutableStateOf(job.departmentId) }
    val preferredDateMillis = job.preferredDateMillis.takeIf { it > 0L } ?: System.currentTimeMillis()

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("manager_edit_job_dialog"),
        title = { Text("Edit Job & Remarks (${job.jobCode})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = deviceModel,
                    onValueChange = { deviceModel = it },
                    label = { Text("Device / Equipment Model *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mgr_edit_device_input")
                )
                OutlinedTextField(
                    value = problemDescription,
                    onValueChange = { problemDescription = it },
                    label = { Text("Problem Description / Details *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("mgr_edit_problem_input")
                )
                OutlinedTextField(
                    value = cityArea,
                    onValueChange = { cityArea = it },
                    label = { Text("City / Area") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = preferredSchedule,
                    onValueChange = { preferredSchedule = it },
                    label = { Text("Schedule Window") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Schedule Status", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    JobScheduleStatus.entries.forEach { st ->
                        FilterChip(
                            selected = scheduleStatus == st,
                            onClick = { scheduleStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                if (departments.isNotEmpty()) {
                    Text("Department", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        departments.filter { it.active }.forEach { dept ->
                            FilterChip(
                                selected = departmentId == dept.id,
                                onClick = { departmentId = dept.id },
                                label = { Text(dept.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = scheduleRemarks,
                    onValueChange = { scheduleRemarks = it },
                    label = { Text("Manager Remarks / Dispatch Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("mgr_edit_remarks_input")
                )
                OutlinedTextField(
                    value = latestNotes,
                    onValueChange = { latestNotes = it },
                    label = { Text("Timeline Update Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
                Button(
                    onClick = {
                        onSave(
                            deviceModel.trim(),
                            problemDescription.trim(),
                            cityArea.trim(),
                            preferredSchedule.trim(),
                            preferredDateMillis,
                            scheduleStatus,
                            scheduleRemarks.trim(),
                            latestNotes.trim(),
                            departmentId
                        )
                    },
                    enabled = deviceModel.trim().isNotBlank() && problemDescription.trim().isNotBlank(),
                    modifier = Modifier.testTag("mgr_save_edit_job_button")
                ) { Text("Save Updates") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        )
    }

@Composable
private fun ManagerAnalyticsAndLinksTab(
    jobs: List<RepairJob>,
    productOrders: List<ProductOrder>,
    platformSettings: PlatformSettings,
    affiliatePayoutRequests: List<AffiliatePayoutRequest>,
    payments: List<PaymentRecord> = emptyList(),
    isBusy: Boolean,
    onSaveOperationalSettings: (
        facebookPageUrl: String,
        appInviteBaseUrl: String,
        productShareBaseUrl: String,
        deliveryBaseFeeCentavos: Long,
        deliveryPerKmFeeCentavos: Long,
        defaultLaborCentavos: Long,
        defaultInstallationCentavos: Long,
        affiliateFlatCommissionCentavos: Long,
        notificationBeepEnabled: Boolean,
        notificationBeepPreset: String,
        notificationBeepFreqHz: Long,
        notificationBeepDurationMs: Long,
        notificationBeepRepeat: Long,
        notificationBeepVolume: Long
    ) -> Unit,
    onProcessAffiliatePayout: (AffiliatePayoutRequest, PayoutStatus, String, String) -> Unit,
    onVerifyPayment: (PaymentRecord, Boolean, String) -> Unit = { _, _, _ -> }
) {
    var appLinkInput by remember(platformSettings.appInviteBaseUrl) { mutableStateOf(platformSettings.appInviteBaseUrl) }
    var productLinkInput by remember(platformSettings.productShareBaseUrl) { mutableStateOf(platformSettings.productShareBaseUrl) }
    var facebookUrlInput by remember(platformSettings.facebookPageUrl) { mutableStateOf(platformSettings.facebookPageUrl) }
    var baseFeeInput by remember(platformSettings.deliveryBaseFeeCentavos) {
        mutableStateOf(String.format(Locale.US, "%.2f", platformSettings.deliveryBaseFeeCentavos / 100.0))
    }
    var perKmFeeInput by remember(platformSettings.deliveryPerKmFeeCentavos) {
        mutableStateOf(String.format(Locale.US, "%.2f", platformSettings.deliveryPerKmFeeCentavos / 100.0))
    }
    var defaultLaborInput by remember(platformSettings.defaultLaborCentavos) {
        mutableStateOf(String.format(Locale.US, "%.2f", platformSettings.defaultLaborCentavos / 100.0))
    }
    var defaultInstallInput by remember(platformSettings.defaultInstallationCentavos) {
        mutableStateOf(String.format(Locale.US, "%.2f", platformSettings.defaultInstallationCentavos / 100.0))
    }
    var affFlatInput by remember(platformSettings.affiliateFlatCommissionCentavos) {
        mutableStateOf(String.format(Locale.US, "%.2f", platformSettings.affiliateFlatCommissionCentavos / 100.0))
    }
    var beepEnabled by remember(platformSettings.notificationBeepEnabled) { mutableStateOf(platformSettings.notificationBeepEnabled) }
    var beepPreset by remember(platformSettings.notificationBeepPreset) { mutableStateOf(platformSettings.notificationBeepPreset) }
    var beepFreqInput by remember(platformSettings.notificationBeepFreqHz) { mutableStateOf(platformSettings.notificationBeepFreqHz.toString()) }
    var beepDurationInput by remember(platformSettings.notificationBeepDurationMs) { mutableStateOf(platformSettings.notificationBeepDurationMs.toString()) }
    var beepRepeatInput by remember(platformSettings.notificationBeepRepeat) { mutableStateOf(platformSettings.notificationBeepRepeat.toString()) }
    var beepVolumeInput by remember(platformSettings.notificationBeepVolume) { mutableStateOf(platformSettings.notificationBeepVolume.toString()) }
    var payoutDialogTarget by remember { mutableStateOf<AffiliatePayoutRequest?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("manager_analytics_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ManagerRevenueDashboard(
                jobs = jobs,
                orders = productOrders
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Links, Delivery Fees & Standard Rates",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Update App/Product/Facebook links, per-km delivery pricing, default ₱700 repair labor, and ₱50 affiliate commission.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = appLinkInput,
                        onValueChange = { appLinkInput = it },
                        label = { Text("Editable App Invite Link") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mgr_app_link_input")
                    )
                    OutlinedTextField(
                        value = productLinkInput,
                        onValueChange = { productLinkInput = it },
                        label = { Text("Editable Product Shop Link") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mgr_product_link_input")
                    )
                    OutlinedTextField(
                        value = facebookUrlInput,
                        onValueChange = { facebookUrlInput = it },
                        label = { Text("Facebook Page / Messenger Link") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mgr_facebook_link_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = baseFeeInput,
                            onValueChange = { baseFeeInput = it },
                            label = { Text("Delivery Base Fee (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("mgr_delivery_base_fee_input")
                        )
                        OutlinedTextField(
                            value = perKmFeeInput,
                            onValueChange = { perKmFeeInput = it },
                            label = { Text("Delivery Fee / Km (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("mgr_delivery_per_km_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = defaultLaborInput,
                            onValueChange = { defaultLaborInput = it },
                            label = { Text("Repair Service Amount (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("mgr_default_labor_input")
                        )
                        OutlinedTextField(
                            value = defaultInstallInput,
                            onValueChange = { defaultInstallInput = it },
                            label = { Text("Installation Service (PHP)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("mgr_default_installation_input")
                        )
                    }
                    OutlinedTextField(
                        value = affFlatInput,
                        onValueChange = { affFlatInput = it },
                        label = { Text("Affiliate Flat Bonus (PHP)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mgr_affiliate_flat_input")
                    )
                    NotificationBeepSettingsSection(
                        enabled = beepEnabled,
                        onEnabledChange = { beepEnabled = it },
                        presetRaw = beepPreset,
                        onPresetSelect = { preset ->
                            beepPreset = preset.name
                            if (preset != NotificationBeepPreset.CUSTOM) {
                                beepFreqInput = preset.defaultFreqHz.toString()
                                beepDurationInput = preset.defaultDurationMs.toString()
                                beepRepeatInput = preset.defaultRepeat.toString()
                            }
                        },
                        freqInput = beepFreqInput,
                        onFreqChange = { beepFreqInput = it },
                        durationInput = beepDurationInput,
                        onDurationChange = { beepDurationInput = it },
                        repeatInput = beepRepeatInput,
                        onRepeatChange = { beepRepeatInput = it },
                        volumeInput = beepVolumeInput,
                        onVolumeChange = { beepVolumeInput = it },
                        onTestBeep = {
                            SoundAlertPlayer.testBeep(
                                preset = NotificationBeepPreset.fromRaw(beepPreset),
                                freqHz = beepFreqInput.toIntOrNull() ?: 880,
                                durationMs = beepDurationInput.toIntOrNull() ?: 280,
                                repeat = beepRepeatInput.toIntOrNull() ?: 2,
                                volumePercent = beepVolumeInput.toIntOrNull() ?: 80
                            )
                        }
                    )
                    Button(
                        onClick = {
                            onSaveOperationalSettings(
                                facebookUrlInput.trim(),
                                appLinkInput.trim(),
                                productLinkInput.trim(),
                                CommissionCalculator.parsePesosToCentavos(baseFeeInput).coerceAtLeast(0L),
                                CommissionCalculator.parsePesosToCentavos(perKmFeeInput).coerceAtLeast(0L),
                                CommissionCalculator.parsePesosToCentavos(defaultLaborInput).coerceAtLeast(0L),
                                CommissionCalculator.parsePesosToCentavos(defaultInstallInput).coerceAtLeast(0L),
                                CommissionCalculator.parsePesosToCentavos(affFlatInput).coerceAtLeast(0L),
                                beepEnabled,
                                beepPreset,
                                (beepFreqInput.toLongOrNull() ?: 880L).coerceIn(220L, 2400L),
                                (beepDurationInput.toLongOrNull() ?: 280L).coerceIn(80L, 1500L),
                                (beepRepeatInput.toLongOrNull() ?: 2L).coerceIn(1L, 5L),
                                (beepVolumeInput.toLongOrNull() ?: 80L).coerceIn(10L, 100L)
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("mgr_save_operational_settings_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Links, Rates & Beep Sound")
                    }
                }
            }
        }

        item {
            Text(
                text = "Customer Payment Verifications (${payments.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        if (payments.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No payment submissions yet",
                    subtitle = "Customer GCash, cash, and bank payments appear here for verification."
                )
            }
        } else {
            items(payments, key = { "mgr_pay_${it.id}" }) { pay ->
                val st = PaymentVerificationStatus.fromRaw(pay.verificationStatus)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("mgr_payment_card_${pay.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${pay.jobCode} • ${CurrencyFormatter.formatCentavos(pay.amountCentavos)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold
                            )
                            GenericStatusBadge(
                                label = st.label,
                                tone = when (st) {
                                    PaymentVerificationStatus.VERIFIED -> BadgeTone.SUCCESS
                                    PaymentVerificationStatus.REJECTED -> BadgeTone.DANGER
                                    PaymentVerificationStatus.PENDING_VERIFICATION -> BadgeTone.WARNING
                                }
                            )
                        }
                        Text(
                            text = "${pay.customerName} • ${pay.method} • Ref: ${pay.referenceNumber.ifBlank { "None" }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (pay.notes.isNotBlank()) {
                            Text(
                                text = "Notes: ${pay.notes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (st == PaymentVerificationStatus.PENDING_VERIFICATION) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onVerifyPayment(pay, true, "Verified by manager") },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_verify_payment_${pay.id}")
                                ) {
                                    Text("Verify Payment")
                                }
                                OutlinedButton(
                                    onClick = { onVerifyPayment(pay, false, "Reference mismatch") },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_reject_payment_${pay.id}")
                                ) {
                                    Text("Reject", color = MaterialTheme.colorScheme.error)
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        if (affiliatePayoutRequests.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No affiliate payout requests yet",
                    subtitle = "When affiliates request payout of their earned commissions, their requests appear here for your action."
                )
            }
        } else {
            items(affiliatePayoutRequests, key = { it.id.ifBlank { "${it.affiliateCode}_${it.amountCentavos}" } }) { req ->
                val st = PayoutStatus.fromRaw(req.status)
                val tone = when (st) {
                    PayoutStatus.PAID, PayoutStatus.APPROVED -> BadgeTone.SUCCESS
                    PayoutStatus.REJECTED -> BadgeTone.DANGER
                    PayoutStatus.PENDING -> BadgeTone.WARNING
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth().testTag("mgr_affiliate_payout_card_${req.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${req.affiliateName} (${req.affiliateCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = CurrencyFormatter.formatCentavos(req.amountCentavos),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    color = WiFastEmerald
                                )
                            }
                            GenericStatusBadge(st.label, tone)
                        }
                        Text("${req.method} • ${req.accountDetails}", style = MaterialTheme.typography.bodySmall)
                        if (req.payoutReference.isNotBlank()) {
                            Text("Ref: ${req.payoutReference}", style = MaterialTheme.typography.labelSmall)
                        }
                        if (req.managerNotes.isNotBlank()) {
                            Text("Notes: ${req.managerNotes}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (st == PayoutStatus.PENDING || st == PayoutStatus.APPROVED) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (st == PayoutStatus.PENDING) {
                                    OutlinedButton(
                                        onClick = { onProcessAffiliatePayout(req, PayoutStatus.APPROVED, "", "Approved by manager") },
                                        enabled = !isBusy,
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_approve_aff_payout_${req.id}")
                                    ) {
                                        Text("Approve")
                                    }
                                }
                                Button(
                                    onClick = { payoutDialogTarget = req },
                                    enabled = !isBusy,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("mgr_pay_aff_payout_${req.id}")
                                ) {
                                    Text("Mark Paid / Process")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val target = payoutDialogTarget
    if (target != null) {
        var reference by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payoutDialogTarget = null },
            modifier = Modifier.testTag("mgr_process_aff_payout_dialog"),
            title = { Text("Process Affiliate Payout (${CurrencyFormatter.formatCentavos(target.amountCentavos)})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${target.affiliateName} • ${target.method}: ${target.accountDetails}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = reference,
                        onValueChange = { reference = it },
                        label = { Text("Payment Reference # *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mgr_aff_payout_ref_input")
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Manager Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onProcessAffiliatePayout(target, PayoutStatus.PAID, reference.trim(), notes.trim())
                        payoutDialogTarget = null
                    },
                    enabled = reference.trim().isNotBlank(),
                    modifier = Modifier.testTag("mgr_confirm_aff_payout_paid_button")
                ) {
                    Text("Mark Paid")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onProcessAffiliatePayout(target, PayoutStatus.REJECTED, "", notes.trim())
                        payoutDialogTarget = null
                    }
                ) {
                    Text("Reject", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}
