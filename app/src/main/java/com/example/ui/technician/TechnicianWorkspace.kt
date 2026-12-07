package com.example.ui.technician

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastEmerald
import com.example.ui.theme.WiFastEmeraldContainer
import com.example.util.CurrencyFormatter
import com.example.util.ImageAttachmentUtils
import com.example.util.RoleWorkflowFaqs
import com.example.util.WorkflowEngine
import com.example.viewmodel.MarketplaceViewModel

@Composable
fun TechnicianWorkspace(
    viewModel: MarketplaceViewModel,
    techProfile: TechnicianProfile?,
    techVerification: TechnicianVerification?,
    openJobsState: UiState<List<RepairJob>>,
    assignedJobsState: UiState<List<RepairJob>>,
    ledger: List<CommissionEntry>,
    payouts: List<PayoutRequest>,
    reviews: List<Review>,
    platformSettings: PlatformSettings,
    isBusy: Boolean,
    onOpenJob: (String) -> Unit,
    modifier: Modifier = Modifier,
    categories: List<RepairCategoryItem> = RepairCategories.DEFAULT_ITEMS,
    deliveries: List<ProductOrder> = emptyList(),
    affiliateReferrals: List<AffiliateReferral> = emptyList(),
    myAffiliateCode: String = "",
    myAffiliateLink: String = "",
    userProfile: UserProfile? = null,
    myAffiliateProfile: AffiliateProfile? = null,
    myAffiliatePayoutRequests: List<AffiliatePayoutRequest> = emptyList()
) {
    if (techProfile == null || techProfile.approvalStatus != TechApprovalStatus.APPROVED.name) {
        TechnicianRegistrationAndStatusView(
            viewModel = viewModel,
            techProfile = techProfile,
            techVerification = techVerification,
            isBusy = isBusy,
            categories = categories,
            modifier = modifier
        )
        return
    }

    val activeDeliveryCount = remember(deliveries) {
        deliveries.count {
            it.status !in listOf(ProductOrderStatus.DELIVERED.name, ProductOrderStatus.CANCELLED.name)
        }
    }
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Available, 1=Assigned, 2=Deliveries, 3=Earnings, 4=Affiliate, 5=Profile
    var showPayoutDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Available Jobs") },
                icon = { Icon(Icons.Filled.WorkOutline, contentDescription = null) },
                modifier = Modifier.testTag("tech_tab_available")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("My Jobs") },
                icon = { Icon(Icons.Filled.Handyman, contentDescription = null) },
                modifier = Modifier.testTag("tech_tab_assigned")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text(if (activeDeliveryCount > 0) "Deliveries ($activeDeliveryCount)" else "Deliveries") },
                icon = { Icon(Icons.Filled.LocalShipping, contentDescription = null) },
                modifier = Modifier.testTag("tech_tab_deliveries")
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Earnings") },
                icon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
                modifier = Modifier.testTag("tech_tab_earnings")
            )
            Tab(
                selected = selectedTab == 4,
                onClick = { selectedTab = 4 },
                text = { Text("Affiliate") },
                icon = { Icon(Icons.Filled.CardGiftcard, contentDescription = null) },
                modifier = Modifier.testTag("tech_tab_affiliate")
            )
            Tab(
                selected = selectedTab == 5,
                onClick = { selectedTab = 5 },
                text = { Text("My Profile") },
                icon = { Icon(Icons.Filled.Badge, contentDescription = null) },
                modifier = Modifier.testTag("tech_tab_profile")
            )
        }

        if (techProfile.approvalStatus == TechApprovalStatus.APPROVED.name) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (techProfile.isOnline) WiFastEmeraldContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("tech_online_toggle_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (techProfile.isOnline) Icons.Filled.WifiTethering else Icons.Filled.PortableWifiOff,
                        contentDescription = null,
                        tint = if (techProfile.isOnline) WiFastEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (techProfile.isOnline) "Active (Online)" else "Offline",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (techProfile.isOnline) WiFastEmerald else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (techProfile.isOnline) {
                                "Visible to Managers & Customers for new job orders."
                            } else {
                                "Switch on when ready to receive and accept repair orders."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = techProfile.isOnline,
                        onCheckedChange = { online -> viewModel.toggleTechnicianOnline(online) },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("tech_online_switch")
                    )
                }
            }
            TechnicianRewardsCard(
                tech = techProfile,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        when (selectedTab) {
            0 -> AvailableJobsList(
                openJobsState = openJobsState,
                isBusy = isBusy,
                onAcceptJob = { viewModel.acceptOpenJob(it) },
                onOpenJob = onOpenJob,
                currentTechId = viewModel.currentUserId,
                categories = categories
            )
            1 -> AssignedJobsList(
                assignedJobsState = assignedJobsState,
                isBusy = isBusy,
                onOpenJob = onOpenJob,
                onStartRepair = { job ->
                    val jobStatus = JobStatus.fromRaw(job.status)
                    if (JobStatus.IN_PROGRESS in WorkflowEngine.allowedNextStatusesForTechnician(jobStatus)) {
                        viewModel.technicianUpdateStatus(
                            job,
                            JobStatus.IN_PROGRESS,
                            "Repair started by technician."
                        )
                    } else {
                        onOpenJob(job.id)
                    }
                },
                onMarkCompleted = { job ->
                    viewModel.technicianUpdateStatus(
                        job,
                        JobStatus.COMPLETED,
                        "Repair work completed by technician."
                    )
                },
                onUpdateFieldTracking = { job, trackingStatus, note ->
                    viewModel.technicianUpdateFieldTracking(job, trackingStatus, note)
                }
            )
            2 -> TechnicianDeliveriesTab(
                deliveries = deliveries,
                isBusy = isBusy,
                onUpdateDeliveryStatus = { order, newStatus, note ->
                    viewModel.technicianUpdateProductDeliveryStatus(order, newStatus, note)
                }
            )
            3 -> TechnicianEarningsScreen(
                techProfile = techProfile,
                ledger = ledger,
                payouts = payouts,
                reviews = reviews,
                commissionRatePercent = platformSettings.commissionRatePercent,
                onRequestPayoutClick = { showPayoutDialog = true }
            )
            4 -> AffiliateDashboardPanel(
                affiliateCode = myAffiliateCode.ifBlank {
                    userProfile?.affiliateCode.orEmpty().ifBlank {
                        AffiliateCodeHelper.generateCodeForUid(viewModel.currentUserId)
                    }
                },
                inviteLink = myAffiliateLink.ifBlank {
                    AffiliateCodeHelper.buildInviteLink(
                        myAffiliateCode.ifBlank {
                            userProfile?.affiliateCode.orEmpty().ifBlank {
                                AffiliateCodeHelper.generateCodeForUid(viewModel.currentUserId)
                            }
                        }
                    )
                },
                referrals = affiliateReferrals,
                referredByCode = userProfile?.referredByCode.orEmpty(),
                platformSettings = platformSettings,
                isBusy = isBusy,
                onRedeemReferral = { code -> viewModel.redeemAppDownloadReferral(code) },
                affiliateProfile = myAffiliateProfile,
                payoutRequests = myAffiliatePayoutRequests,
                onOpenLinkInBrowser = { code, _ -> viewModel.recordAffiliateLinkClick(code) },
                onRequestPayout = { method, acct -> viewModel.requestAffiliatePayout(method, acct) }
            )
            5 -> TechnicianRegistrationAndStatusView(
                viewModel = viewModel,
                techProfile = techProfile,
                techVerification = techVerification,
                isBusy = isBusy,
                categories = categories
            )
        }
    }

    if (showPayoutDialog) {
        val eligible = ledger.filter {
            it.settlementStatus != SettlementStatus.PAID_OUT.name && it.payoutRequestId.isBlank()
        }
        val availableAmount = eligible.sumOf { it.technicianTotalPayableCentavos }
        PayoutRequestDialog(
            availableCentavos = availableAmount,
            paymentMethods = platformSettings.paymentMethods,
            onDismiss = { showPayoutDialog = false },
            onConfirm = { method, account ->
                viewModel.requestPayout(method, account)
                showPayoutDialog = false
            }
        )
    }
}

@Composable
private fun TechnicianRegistrationAndStatusView(
    viewModel: MarketplaceViewModel,
    techProfile: TechnicianProfile?,
    techVerification: TechnicianVerification?,
    isBusy: Boolean,
    categories: List<RepairCategoryItem> = RepairCategories.DEFAULT_ITEMS,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val selectableItems = remember(categories, techProfile) {
        val active = categories.filter { it.active }.ifEmpty { RepairCategories.DEFAULT_ITEMS }
        val existingNames = active.map { it.name }.toSet()
        val preserved = (techProfile?.specialties ?: emptyList())
            .filter { it.isNotBlank() && it !in existingNames }
            .map { RepairCategoryItem(id = RepairCategories.normalizeCategoryId(it), name = it) }
        active + preserved
    }
    var displayName by remember(techProfile) {
        mutableStateOf(techProfile?.displayName ?: viewModel.currentUserName)
    }
    var phone by remember(techVerification) { mutableStateOf(techVerification?.phone ?: "") }
    var address by remember(techVerification) { mutableStateOf(techVerification?.address ?: "") }
    var serviceArea by remember(techProfile) { mutableStateOf(techProfile?.serviceArea ?: "") }
    var bio by remember(techProfile) { mutableStateOf(techProfile?.bio ?: "") }
    var govIdType by remember(techVerification) { mutableStateOf(techVerification?.govIdType ?: "PhilSys / UMID / Driver's License") }
    var govIdNumber by remember(techVerification) { mutableStateOf(techVerification?.govIdNumber ?: "") }
    var selectedSpecialties by remember(techProfile, selectableItems) {
        mutableStateOf(techProfile?.specialties?.toSet() ?: setOf(selectableItems.first().name))
    }
    var docBase64 by remember(techVerification) { mutableStateOf(techVerification?.verificationDocBase64 ?: "") }
    var docError by remember { mutableStateOf<String?>(null) }
    var profilePhotoBase64 by remember(techProfile) { mutableStateOf(techProfile?.photoBase64 ?: "") }
    var profilePhotoError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (techProfile != null) {
            item {
                val status = TechApprovalStatus.fromRaw(techProfile.approvalStatus)
                val (container, msg) = when (status) {
                    TechApprovalStatus.PENDING -> MaterialTheme.colorScheme.secondaryContainer to
                        "Your technician application is awaiting administrator verification. You cannot accept repair jobs until approved."
                    TechApprovalStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer to
                        "Application rejected: ${techVerification?.rejectionReason?.ifBlank { "Please update your verification details." } ?: ""}"
                    TechApprovalStatus.SUSPENDED -> MaterialTheme.colorScheme.errorContainer to
                        "Your technician account is currently suspended. Contact WiFast Network support."
                    TechApprovalStatus.APPROVED -> MaterialTheme.colorScheme.tertiaryContainer to
                        "Verified Technician Account (${techProfile.ratingAvg} ★ • ${techProfile.ratingCount} reviews)"
                }
                Surface(
                    color = container,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("tech_approval_banner")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Account Status: ${status.label}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (status == TechApprovalStatus.APPROVED) {
                                GenericStatusBadge(
                                    label = if (techProfile.isOnline) "Online" else "Offline",
                                    tone = if (techProfile.isOnline) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                        }
                        Text(text = msg, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (techProfile.approvalStatus == TechApprovalStatus.APPROVED.name) {
                item {
                    TechnicianLocationMapCard(
                        technicianName = techProfile.displayName,
                        technician = techProfile,
                        customerAreaLabel = techProfile.serviceArea,
                        isAssignedTechnician = true,
                        isBusy = isBusy,
                        onUpdateTechnicianLocation = { lat, lng, label ->
                            viewModel.updateMyTechnicianLocation(lat, lng, label)
                        }
                    )
                }
            }
        } else {
            item {
                Text("Register as a WiFast Technician", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Submit your specialties, service area, and government ID for administrator approval.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileAvatar(
                        displayName = displayName.ifBlank { viewModel.currentUserName },
                        photoBase64 = profilePhotoBase64,
                        size = 64.dp,
                        modifier = Modifier.testTag("tech_profile_avatar")
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Technician Profile Photo",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Displayed to customers on Verified Techs & live dispatch maps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (profilePhotoError != null) {
                            Text(
                                text = profilePhotoError ?: "",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    PhotoSourcePickerButton(
                        label = if (profilePhotoBase64.isNotBlank()) "Change" else "Upload",
                        onImageSelected = { uri ->
                            ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                                .onSuccess { encoded ->
                                    profilePhotoBase64 = encoded
                                    profilePhotoError = null
                                    if (techProfile != null) {
                                        viewModel.updateMyTechnicianPhoto(encoded)
                                    }
                                }
                                .onFailure { profilePhotoError = it.localizedMessage }
                        },
                        enabled = !isBusy,
                        outlined = true,
                        testTag = "tech_pick_profile_photo_button"
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Full Name / Trade Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tech_name_input")
            )
        }
        item {
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Mobile Number *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                trailingIcon = {
                    ContactPhonePickerButton(
                        onPhonePicked = { phone = it },
                        testTag = "tech_pick_contact_button"
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tech_phone_input")
            )
        }
        item {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Home / Shop Address *") },
                modifier = Modifier.fillMaxWidth().testTag("tech_address_input")
            )
        }
        item {
            OutlinedTextField(
                value = serviceArea,
                onValueChange = { serviceArea = it },
                label = { Text("Service Area (Cities / Barangays) *") },
                placeholder = { Text("e.g., Quezon City, Caloocan, Marikina") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tech_area_input")
            )
        }
        item {
            Text("Repair Specialties & Services *", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                selectableItems.forEach { catItem ->
                    val cat = catItem.name
                    val checked = cat in selectedSpecialties
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                selectedSpecialties = if (it) selectedSpecialties + cat else selectedSpecialties - cat
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = cat, style = MaterialTheme.typography.bodyMedium)
                            if (catItem.serviceType == ServiceType.OTHER_SERVICE.name) {
                                Text(
                                    text = "Other Service",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it },
                label = { Text("Technical Experience & Certifications") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = govIdType,
                onValueChange = { govIdType = it },
                label = { Text("Government ID Type *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = govIdNumber,
                onValueChange = { govIdNumber = it },
                label = { Text("Government ID Number *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tech_id_number_input")
            )
        }
        item {
            PhotoSourcePickerButton(
                label = if (docBase64.isNotBlank()) "Replace Verification ID Photo" else "Upload Verification ID Photo",
                onImageSelected = { uri ->
                    ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                        .onSuccess { docBase64 = it; docError = null }
                        .onFailure { docError = it.localizedMessage }
                },
                enabled = !isBusy,
                outlined = true,
                modifier = Modifier.fillMaxWidth(),
                testTag = "tech_pick_doc_button"
            )
            if (docError != null) {
                Text(docError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (docBase64.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Base64ImagePreview(
                    base64Data = docBase64,
                    contentDescription = "Technician verification ID photo",
                    modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))
                )
            }
        }
        item {
            Button(
                onClick = {
                    viewModel.registerAsTechnician(
                        displayName = displayName,
                        phone = phone,
                        address = address,
                        serviceArea = serviceArea,
                        specialties = selectedSpecialties.toList(),
                        bio = bio,
                        govIdType = govIdType,
                        govIdNumber = govIdNumber,
                        verificationDocBase64 = docBase64,
                        photoBase64 = profilePhotoBase64
                    )
                },
                enabled = !isBusy && displayName.isNotBlank() && phone.length >= 5 &&
                    address.length >= 3 && serviceArea.length >= 2 &&
                    selectedSpecialties.isNotEmpty() && govIdNumber.length >= 3,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_tech_application_button")
            ) {
                Text(if (techProfile == null) "Submit Technician Application" else "Update Technician Profile")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AvailableJobsList(
    openJobsState: UiState<List<RepairJob>>,
    isBusy: Boolean,
    onAcceptJob: (RepairJob) -> Unit,
    onOpenJob: (String) -> Unit,
    currentTechId: String = "",
    categories: List<RepairCategoryItem> = RepairCategories.DEFAULT_ITEMS
) {
    var selectedCategory by remember { mutableStateOf("All") }
    val categoryNames = remember(categories) {
        listOf("All") + categories.filter { it.active }.map { it.name }.ifEmpty { RepairCategories.ALL }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Available Repair Jobs", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Accept open customer requests in your service area. Manager approves your job claim before full contact details unlock.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categoryNames.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }
        when (openJobsState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item { ErrorRetryCard(openJobsState.message) }
            is UiState.Success -> {
                val filteredJobs = openJobsState.data.filter {
                    selectedCategory == "All" || it.category.equals(selectedCategory, ignoreCase = true)
                }
                if (filteredJobs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No open jobs right now",
                            subtitle = "New repair requests reviewed and opened by Managers will appear here automatically."
                        )
                    }
                } else {
                    items(filteredJobs, key = { it.id }) { job ->
                        val claimPendingByMe = currentTechId.isNotBlank() &&
                            job.requestedTechnicianId == currentTechId &&
                            job.managerApprovalStatus == "PENDING"
                        RepairJobCard(
                            job = job,
                            onClick = { onOpenJob(job.id) },
                            trailingAction = {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                ) {
                                    OutlinedButton(
                                        onClick = { onOpenJob(job.id) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("view_open_job_pin_${job.id}")
                                    ) {
                                        Icon(Icons.Filled.PinDrop, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("View Pin")
                                    }
                                    if (claimPendingByMe) {
                                        FilledTonalButton(
                                            onClick = {},
                                            enabled = false,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("claim_pending_${job.id}")
                                        ) {
                                            Icon(Icons.Filled.HourglassTop, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Awaiting Manager Approval")
                                        }
                                    } else {
                                        Button(
                                            onClick = { onAcceptJob(job) },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("accept_job_${job.id}")
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Accept Job (Notify Manager)")
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
        item {
            ExpandableWorkflowFaqCard(
                title = "Technician Workflow FAQ",
                items = RoleWorkflowFaqs.technicianFaqs,
                testTagPrefix = "tech_avail_faq"
            )
        }
    }
}

@Composable
fun AssignedJobsList(
    assignedJobsState: UiState<List<RepairJob>>,
    isBusy: Boolean,
    onOpenJob: (String) -> Unit,
    onMarkCompleted: (RepairJob) -> Unit,
    onUpdateFieldTracking: ((RepairJob, FieldTrackingStatus, String) -> Unit)? = null,
    onStartRepair: ((RepairJob) -> Unit)? = null
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("tech_assigned_jobs_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("My Active Jobs", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Completed job orders automatically transfer to Administrator History.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        when (assignedJobsState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item { ErrorRetryCard(assignedJobsState.message) }
            is UiState.Success -> {
                val activeJobs = assignedJobsState.data.filter {
                    it.status !in listOf(
                        JobStatus.COMPLETED.name,
                        JobStatus.CUSTOMER_CONFIRMED.name,
                        JobStatus.CLOSED.name
                    )
                }
                if (activeJobs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No active assigned jobs",
                            subtitle = "Accept an available repair job to inspect, quote, and complete. Completed jobs transfer to Admin History."
                        )
                    }
                } else {
                    items(activeJobs, key = { it.id }) { job ->
                        val jobStatus = JobStatus.fromRaw(job.status)
                        val allowedNext = WorkflowEngine.allowedNextStatusesForTechnician(jobStatus, job.paymentStatus)
                        val paymentRecorded = WorkflowEngine.hasCustomerRecordedPayment(job.paymentStatus)
                        val canStartRepair = JobStatus.IN_PROGRESS in allowedNext
                        val canComplete = JobStatus.COMPLETED in allowedNext
                        val canTrackField = onUpdateFieldTracking != null && jobStatus in listOf(
                            JobStatus.ACCEPTED,
                            JobStatus.INSPECTION,
                            JobStatus.QUOTATION_SUBMITTED,
                            JobStatus.AWAITING_APPROVAL,
                            JobStatus.APPROVED,
                            JobStatus.IN_PROGRESS,
                            JobStatus.AWAITING_PARTS
                        )
                        val currentTrack = FieldTrackingStatus.fromRaw(job.fieldTrackingStatus)
                        RepairJobCard(
                            job = job,
                            onClick = { onOpenJob(job.id) },
                            trailingAction = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (paymentRecorded) {
                                        Text(
                                            text = "Customer payment ${job.paymentStatus} (${CurrencyFormatter.formatCentavos(job.paidAmountCentavos)}) recorded — ready to mark Completed",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = WiFastEmerald,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.testTag("tech_payment_ready_${job.id}")
                                        )
                                    }
                                    if (canTrackField && onUpdateFieldTracking != null) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf(
                                                FieldTrackingStatus.ON_THE_WAY to "On the way",
                                                FieldTrackingStatus.NEAR_LOCATION to "Near location",
                                                FieldTrackingStatus.ARRIVED to "Arrived"
                                            ).forEach { (trackSt, lbl) ->
                                                val selected = currentTrack == trackSt
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = {
                                                        onUpdateFieldTracking(
                                                            job,
                                                            trackSt,
                                                            "Technician status: ${trackSt.label}"
                                                        )
                                                    },
                                                    enabled = !isBusy,
                                                    label = { Text(lbl) },
                                                    modifier = Modifier.testTag("tech_quick_track_${trackSt.name}_${job.id}")
                                                )
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onOpenJob(job.id) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("open_assigned_job_${job.id}")
                                        ) {
                                            Icon(Icons.Filled.PinDrop, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Pin & Schedule")
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                if (onStartRepair != null) onStartRepair(job)
                                                else onOpenJob(job.id)
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("tech_repair_button_${job.id}")
                                        ) {
                                            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (canStartRepair) "Repair" else "Repair Details")
                                        }
                                        if (canComplete) {
                                            Button(
                                                onClick = { onMarkCompleted(job) },
                                                enabled = !isBusy,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = WiFastEmerald
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("quick_complete_job_${job.id}")
                                            ) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Completed")
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
        item {
            ExpandableWorkflowFaqCard(
                title = "Technician Workflow FAQ",
                items = RoleWorkflowFaqs.technicianFaqs,
                testTagPrefix = "tech_assigned_faq"
            )
        }
    }
}

@Composable
private fun TechnicianEarningsScreen(
    techProfile: TechnicianProfile,
    ledger: List<CommissionEntry>,
    payouts: List<PayoutRequest>,
    reviews: List<Review>,
    commissionRatePercent: Long,
    onRequestPayoutClick: () -> Unit
) {
    val totalGross = ledger.sumOf { it.totalCustomerChargeCentavos }
    val totalCommission = ledger.sumOf { it.commissionCentavos }
    val totalNetPayable = ledger.sumOf { it.technicianTotalPayableCentavos }
    val eligibleBalance = ledger
        .filter { it.settlementStatus != SettlementStatus.PAID_OUT.name && it.payoutRequestId.isBlank() }
        .sumOf { it.technicianTotalPayableCentavos }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TechnicianRewardsCard(tech = techProfile)
        }
        item {
            Text("Technician Earnings & Commission Ledger", style = MaterialTheme.typography.headlineSmall)
            Text(
                "WiFast deducts $commissionRatePercent% commission on labor only. Parts & travel go 100% to you.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMetricCard(
                    title = "Net Earnings",
                    value = CurrencyFormatter.formatCentavos(totalNetPayable),
                    icon = Icons.Filled.Payments,
                    accentColor = WiFastEmerald,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    title = "WiFast Commission",
                    value = CurrencyFormatter.formatCentavos(totalCommission),
                    icon = Icons.Filled.Percent,
                    accentColor = WiFastAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Payable Balance", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = CurrencyFormatter.formatCentavos(eligibleBalance),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Gross billed: ${CurrencyFormatter.formatCentavos(totalGross)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Button(
                        onClick = onRequestPayoutClick,
                        enabled = eligibleBalance > 0L,
                        modifier = Modifier.testTag("request_payout_button")
                    ) {
                        Text("Request Payout")
                    }
                }
            }
        }

        item {
            Text("Per-Job Commission Ledger (${ledger.size})", style = MaterialTheme.typography.titleMedium)
        }
        if (ledger.isEmpty()) {
            item {
                Text(
                    "Completed jobs with approved quotations will generate commission ledger records here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(ledger, key = { it.id }) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(entry.jobCode, style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono))
                            GenericStatusBadge(
                                label = SettlementStatus.fromRaw(entry.settlementStatus).label,
                                tone = if (entry.settlementStatus == SettlementStatus.PAID_OUT.name) BadgeTone.SUCCESS else BadgeTone.INFO
                            )
                        }
                        Text("Labor: ${CurrencyFormatter.formatCentavos(entry.laborCentavos)} • Parts+Travel: ${CurrencyFormatter.formatCentavos(entry.partsCentavos + entry.travelCentavos + entry.otherCentavos)}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "WiFast (${entry.commissionRatePercent}% labor): -${CurrencyFormatter.formatCentavos(entry.commissionCentavos)}  |  Your Total: ${CurrencyFormatter.formatCentavos(entry.technicianTotalPayableCentavos)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            color = WiFastEmerald
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Payout History (${payouts.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(payouts, key = { it.id }) { payout ->
            val st = PayoutStatus.fromRaw(payout.status)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(CurrencyFormatter.formatCentavos(payout.amountCentavos), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono))
                        GenericStatusBadge(
                            label = st.label,
                            tone = when (st) {
                                PayoutStatus.PAID, PayoutStatus.APPROVED -> BadgeTone.SUCCESS
                                PayoutStatus.REJECTED -> BadgeTone.DANGER
                                PayoutStatus.PENDING -> BadgeTone.WARNING
                            }
                        )
                    }
                    Text("${payout.method} • ${payout.accountDetails}", style = MaterialTheme.typography.bodySmall)
                    if (payout.payoutReference.isNotBlank()) {
                        Text("Ref #: ${payout.payoutReference}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (reviews.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Customer Ratings (${reviews.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(reviews, key = { it.id }) { rev ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${rev.jobCode} • ${"★".repeat(rev.rating.toInt().coerceIn(1, 5))}", style = MaterialTheme.typography.titleSmall, color = WiFastAmber)
                        Text(rev.comment, style = MaterialTheme.typography.bodyMedium)
                        Text("By ${rev.customerName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun PayoutRequestDialog(
    availableCentavos: Long,
    paymentMethods: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var method by remember { mutableStateOf(paymentMethods.firstOrNull { it != "Cash" } ?: "GCash") }
    var accountDetails by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request Payout") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Payable Amount: ${CurrencyFormatter.formatCentavos(availableCentavos)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("GCash", "Bank Transfer").forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
                OutlinedTextField(
                    value = accountDetails,
                    onValueChange = { accountDetails = it },
                    label = { Text("GCash Number / Bank Account *") },
                    placeholder = { Text("e.g., GCash 0917-xxx-xxxx (Juan Dela Cruz)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(method, accountDetails) },
                enabled = accountDetails.trim().length >= 3
            ) {
                Text("Submit Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
