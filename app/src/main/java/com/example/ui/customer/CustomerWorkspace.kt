package com.example.ui.customer

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.WiFastEmerald
import com.example.ui.theme.WiFastEmeraldContainer
import com.example.util.CurrencyFormatter
import com.example.util.ImageAttachmentUtils
import com.example.util.LocalAppStrings
import com.example.util.LocationHelper
import com.example.util.ServiceEstimate
import com.example.viewmodel.MarketplaceViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@Composable
fun CustomerWorkspace(
    viewModel: MarketplaceViewModel,
    jobsState: UiState<List<RepairJob>>,
    payments: List<PaymentRecord>,
    approvedTechnicians: List<TechnicianProfile>,
    userProfile: UserProfile?,
    isBusy: Boolean,
    onOpenJob: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedDirectoryTech: TechnicianProfile? = null,
    selectedDirectoryTechReviews: List<Review> = emptyList(),
    onSelectDirectoryTech: (TechnicianProfile?) -> Unit = {},
    initialSection: Int = 0,
    categories: List<RepairCategoryItem> = RepairCategories.DEFAULT_ITEMS,
    platformSettings: PlatformSettings = PlatformSettings(),
    products: List<ProductItem> = emptyList(),
    customerProductOrders: List<ProductOrder> = emptyList(),
    departments: List<Department> = emptyList(),
    affiliateReferrals: List<AffiliateReferral> = emptyList(),
    myAffiliateCode: String = "",
    myAffiliateLink: String = "",
    pendingReferralCode: String = "",
    myAffiliateProfile: AffiliateProfile? = null,
    myAffiliatePayoutRequests: List<AffiliatePayoutRequest> = emptyList(),
    banners: List<MarketplaceBanner> = emptyList(),
    productReviews: List<ProductReview> = emptyList(),
    myPartner: PisoWifiPartner? = null,
    partnerSalesLogs: List<PartnerSalesLog> = emptyList(),
    partnerPayouts: List<PartnerPayout> = emptyList(),
    partnerCollections: List<PartnerCollectionRecord> = emptyList()
) {
    val effectiveDefaultRef = remember(pendingReferralCode, userProfile) {
        pendingReferralCode.ifBlank { userProfile?.referredByCode.orEmpty() }
    }
    val activeCategories = remember(categories) {
        categories.filter { it.active }.ifEmpty { RepairCategories.DEFAULT_ITEMS }
    }
    var selectedSection by remember { mutableIntStateOf(initialSection) } // 0=Repairs, 1=Techs, 2=Shop, 3=Request, 4=Receipts, 5=Affiliate, 6=Partner, 7=FAQ, 8=Profile
    var statusFilter by remember { mutableStateOf("ALL") }
    var preselectedCategory by remember(activeCategories) {
        mutableStateOf(activeCategories.firstOrNull()?.name ?: RepairCategories.ALL.first())
    }
    var appliedEstimate by remember { mutableStateOf<ServiceEstimate?>(null) }
    var showCostEstimator by remember { mutableStateOf(false) }

    val allCustomerJobs = (jobsState as? UiState.Success)?.data.orEmpty()
    val strings = LocalAppStrings.current

    if (showCostEstimator) {
        ServiceCostEstimatorModal(
            initialCategory = preselectedCategory,
            onDismiss = { showCostEstimator = false },
            onApplyEstimate = { est ->
                preselectedCategory = activeCategories.firstOrNull {
                    it.name.equals(est.repairCategory, ignoreCase = true)
                }?.name ?: est.repairCategory
                appliedEstimate = est
                showCostEstimator = false
                selectedSection = 3
            }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedSection,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedSection == 0,
                onClick = { selectedSection = 0 },
                text = { Text(strings.tabRepairs) },
                icon = { Icon(Icons.Filled.Build, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_repairs")
            )
            Tab(
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
                text = { Text(strings.tabTechs) },
                icon = { Icon(Icons.Filled.VerifiedUser, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_technicians")
            )
            Tab(
                selected = selectedSection == 2,
                onClick = { selectedSection = 2 },
                text = { Text(strings.tabShop) },
                icon = { Icon(Icons.Filled.Storefront, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_shop")
            )
            Tab(
                selected = selectedSection == 3,
                onClick = { selectedSection = 3 },
                text = { Text(strings.tabNewRequest) },
                icon = { Icon(Icons.Filled.AddCircle, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_request")
            )
            Tab(
                selected = selectedSection == 4,
                onClick = { selectedSection = 4 },
                text = { Text(strings.tabReceipts) },
                icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_receipts")
            )
            Tab(
                selected = selectedSection == 5,
                onClick = { selectedSection = 5 },
                text = { Text(strings.tabAffiliate) },
                icon = { Icon(Icons.Filled.CardGiftcard, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_affiliate")
            )
            Tab(
                selected = selectedSection == 6,
                onClick = { selectedSection = 6 },
                text = { Text(strings.tabPartner) },
                icon = { Icon(Icons.Filled.Router, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_partner")
            )
            Tab(
                selected = selectedSection == 7,
                onClick = { selectedSection = 7 },
                text = { Text(strings.tabFaq) },
                icon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_faq")
            )
            Tab(
                selected = selectedSection == 8,
                onClick = { selectedSection = 8 },
                text = { Text(strings.tabProfile) },
                icon = { Icon(Icons.Filled.Person, contentDescription = null) },
                modifier = Modifier.testTag("cust_tab_profile")
            )
        }

        when (selectedSection) {
            0 -> CustomerRepairsList(
                jobsState = jobsState,
                approvedTechnicians = approvedTechnicians,
                platformSettings = platformSettings,
                statusFilter = statusFilter,
                onFilterChange = { statusFilter = it },
                onNewRequest = { selectedSection = 3 },
                onBookInstallation = {
                    val installName = activeCategories.firstOrNull {
                        it.name.equals("New Installation", ignoreCase = true) ||
                            it.name.contains("installation", ignoreCase = true)
                    }?.name ?: "New Installation"
                    preselectedCategory = installName
                    selectedSection = 3
                },
                onBrowseTechnicians = { selectedSection = 1 },
                onOpenShop = { selectedSection = 2 },
                onOpenEstimator = { showCostEstimator = true },
                onOpenFaq = { selectedSection = 7 },
                onOpenJob = onOpenJob,
                onConfirmCompleted = { job ->
                    viewModel.customerUpdateStatus(job, JobStatus.CUSTOMER_CONFIRMED, "Customer confirmed completion.")
                },
                onRateJob = { job, rating, comment ->
                    viewModel.submitReview(job, rating, comment)
                },
                currentUserId = viewModel.currentUserId,
                observeJobMessages = { jobId -> viewModel.observeJobMessagesFlow(jobId) },
                onSendInlineMessage = { job, text ->
                    viewModel.sendChatMessage(job, text)
                }
            )
            1 -> {
                val ratableForSelectedTech = remember(allCustomerJobs, selectedDirectoryTech) {
                    val techId = selectedDirectoryTech?.techId.orEmpty()
                    if (techId.isBlank()) emptyList()
                    else allCustomerJobs.filter { job ->
                        job.technicianId == techId &&
                            !job.hasReview &&
                            JobStatus.fromRaw(job.status) in listOf(
                                JobStatus.ACCEPTED,
                                JobStatus.INSPECTION,
                                JobStatus.QUOTATION_SUBMITTED,
                                JobStatus.AWAITING_APPROVAL,
                                JobStatus.APPROVED,
                                JobStatus.IN_PROGRESS,
                                JobStatus.AWAITING_PARTS,
                                JobStatus.COMPLETED,
                                JobStatus.CUSTOMER_CONFIRMED,
                                JobStatus.CLOSED
                            )
                    }
                }
                VerifiedTechniciansScreen(
                    technicians = approvedTechnicians,
                    selectedTech = selectedDirectoryTech,
                    selectedTechReviews = selectedDirectoryTechReviews,
                    onSelectTech = onSelectDirectoryTech,
                    categories = activeCategories,
                    ratableJobs = ratableForSelectedTech,
                    onRateTechnician = { job, rating, comment ->
                        viewModel.submitReview(job, rating, comment)
                    },
                    onBookWithSpecialty = { specialty ->
                        val availableNames = activeCategories.map { it.name }
                        preselectedCategory = availableNames.firstOrNull {
                            it.equals(specialty, ignoreCase = true) || it.contains(specialty, ignoreCase = true)
                        } ?: availableNames.firstOrNull() ?: RepairCategories.ALL.first()
                        onSelectDirectoryTech(null)
                        selectedSection = 3
                    }
                )
            }
            2 -> CustomerProductMarketplaceScreen(
                products = products,
                orders = customerProductOrders,
                defaultPhone = userProfile?.phone.orEmpty(),
                defaultCity = userProfile?.city.orEmpty(),
                defaultAddress = userProfile?.address.orEmpty(),
                platformSettings = platformSettings,
                isBusy = isBusy,
                onPlaceOrder = { product, phone, addr, city, qty, method, ref, notes ->
                    viewModel.placeProductOrder(
                        product = product,
                        contactPhone = phone,
                        deliveryAddress = addr,
                        cityArea = city,
                        quantity = qty,
                        paymentMethod = method,
                        paymentReference = ref,
                        notes = notes
                    )
                },
                onPlaceOrderWithReferral = { product, phone, addr, city, qty, method, ref, notes, referralCode ->
                    viewModel.placeProductOrder(
                        product = product,
                        contactPhone = phone,
                        deliveryAddress = addr,
                        cityArea = city,
                        quantity = qty,
                        paymentMethod = method,
                        paymentReference = ref,
                        notes = notes,
                        referralCodeInput = referralCode
                    )
                },
                onCancelOrder = { order ->
                    viewModel.updateProductOrderStatus(
                        order = order,
                        newStatus = ProductOrderStatus.CANCELLED,
                        notes = "Cancelled by customer."
                    )
                },
                onRateDeliveryTech = { order, rating, comment ->
                    viewModel.submitDeliveryTechnicianReview(order, rating, comment)
                },
                defaultReferralCode = effectiveDefaultRef,
                onPlaceOrderDetailed = { product, phone, addr, city, qty, method, ref, notes, referralCode, distanceKm ->
                    viewModel.placeProductOrder(
                        product = product,
                        contactPhone = phone,
                        deliveryAddress = addr,
                        cityArea = city,
                        quantity = qty,
                        paymentMethod = method,
                        paymentReference = ref,
                        notes = notes,
                        referralCodeInput = referralCode,
                        distanceKm = distanceKm
                    )
                },
                banners = banners,
                currentUserId = viewModel.currentUserId,
                productReviews = productReviews,
                onSubmitProductReview = { productId, orderId, rating, comment ->
                    viewModel.submitProductReview(productId, orderId, rating, comment)
                }
            )
            3 -> NewRepairRequestForm(
                userProfile = userProfile,
                isBusy = isBusy,
                initialCategory = preselectedCategory,
                categories = activeCategories,
                departments = departments,
                prefilledEstimate = appliedEstimate,
                onOpenCostEstimator = { showCostEstimator = true },
                onSubmit = { cat, device, desc, city, addr, phone, sched, dateMillis, custLat, custLng, photos ->
                    val matchedDeptId = departments.firstOrNull { dept ->
                        dept.active && dept.serviceCategories.any { it.equals(cat, ignoreCase = true) }
                    }?.id ?: ""
                    viewModel.createRepairJob(
                        category = cat,
                        deviceModel = device,
                        problemDescription = desc,
                        cityArea = city,
                        fullAddress = addr,
                        contactPhone = phone,
                        preferredSchedule = sched,
                        preferredDateMillis = dateMillis,
                        customerLatitude = custLat,
                        customerLongitude = custLng,
                        initialPhotosBase64 = photos,
                        departmentId = matchedDeptId,
                        estimatedCostCentavos = appliedEstimate?.let { (it.totalMinCentavos + it.totalMaxCentavos) / 2L } ?: 0L,
                        onCreated = { jobId ->
                            appliedEstimate = null
                            selectedSection = 0
                            onOpenJob(jobId)
                        }
                    )
                },
                onSubmitWithReferral = { cat, device, desc, city, addr, phone, sched, dateMillis, custLat, custLng, photos, referralCode ->
                    val matchedDeptId = departments.firstOrNull { dept ->
                        dept.active && dept.serviceCategories.any { it.equals(cat, ignoreCase = true) }
                    }?.id ?: ""
                    viewModel.createRepairJob(
                        category = cat,
                        deviceModel = device,
                        problemDescription = desc,
                        cityArea = city,
                        fullAddress = addr,
                        contactPhone = phone,
                        preferredSchedule = sched,
                        preferredDateMillis = dateMillis,
                        customerLatitude = custLat,
                        customerLongitude = custLng,
                        initialPhotosBase64 = photos,
                        departmentId = matchedDeptId,
                        referralCodeInput = referralCode,
                        estimatedCostCentavos = appliedEstimate?.let { (it.totalMinCentavos + it.totalMaxCentavos) / 2L } ?: 0L,
                        onCreated = { jobId ->
                            appliedEstimate = null
                            selectedSection = 0
                            onOpenJob(jobId)
                        }
                    )
                },
                defaultReferralCode = effectiveDefaultRef,
                onSubmitWithQr = { cat, device, desc, city, addr, phone, sched, dateMillis, custLat, custLng, photos, referralCode, qrCode ->
                    val matchedDeptId = departments.firstOrNull { dept ->
                        dept.active && dept.serviceCategories.any { it.equals(cat, ignoreCase = true) }
                    }?.id ?: ""
                    viewModel.createRepairJob(
                        category = cat,
                        deviceModel = device,
                        problemDescription = desc,
                        cityArea = city,
                        fullAddress = addr,
                        contactPhone = phone,
                        preferredSchedule = sched,
                        preferredDateMillis = dateMillis,
                        customerLatitude = custLat,
                        customerLongitude = custLng,
                        initialPhotosBase64 = photos,
                        departmentId = matchedDeptId,
                        referralCodeInput = referralCode,
                        estimatedCostCentavos = appliedEstimate?.let { (it.totalMinCentavos + it.totalMaxCentavos) / 2L } ?: 0L,
                        qrMachineCode = qrCode,
                        onCreated = { jobId ->
                            appliedEstimate = null
                            selectedSection = 0
                            onOpenJob(jobId)
                        }
                    )
                }
            )
            4 -> CustomerPaymentsList(payments = payments, onOpenJob = onOpenJob)
            5 -> AffiliateDashboardPanel(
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
            6 -> CustomerPisoWifiPartnerScreen(
                myPartner = myPartner,
                salesLogs = partnerSalesLogs,
                payouts = partnerPayouts,
                defaultCity = userProfile?.city.orEmpty(),
                isBusy = isBusy,
                onApply = { city, machines, serials, share, costCentavos, accept ->
                    viewModel.applyForPisoWifiPartner(city, machines, serials, share, costCentavos, accept)
                },
                onAcceptAgreement = { partnerId ->
                    viewModel.acceptPartnerAgreement(partnerId)
                },
                onRegisterMachineQr = { partner, serial, payload ->
                    viewModel.registerPartnerMachineQr(partner, serial, payload)
                },
                collections = partnerCollections,
                onResetHistory = { partnerId ->
                    viewModel.resetCustomerPartnerHistory(partnerId)
                }
            )
            7 -> FaqScreen(
                onBookRepair = { categoryName ->
                    val availableNames = activeCategories.map { it.name }
                    preselectedCategory = availableNames.firstOrNull {
                        it.equals(categoryName, ignoreCase = true) || it.contains(categoryName, ignoreCase = true)
                    } ?: availableNames.firstOrNull() ?: RepairCategories.ALL.first()
                    selectedSection = 3
                },
                onOpenEstimator = { showCostEstimator = true }
            )
            8 -> CustomerProfileEditor(
                userProfile = userProfile,
                defaultName = viewModel.currentUserName,
                defaultEmail = viewModel.currentUserEmail,
                isBusy = isBusy,
                onSave = { name, phone, addr, city, email, photoBase64 ->
                    viewModel.updateProfile(name, phone, addr, city, email, photoBase64)
                }
            )
        }
    }
}

@Composable
fun CustomerRepairsList(
    jobsState: UiState<List<RepairJob>>,
    approvedTechnicians: List<TechnicianProfile>,
    platformSettings: PlatformSettings = PlatformSettings(),
    statusFilter: String,
    onFilterChange: (String) -> Unit,
    onNewRequest: () -> Unit,
    onBrowseTechnicians: () -> Unit,
    onOpenShop: () -> Unit = {},
    onOpenEstimator: () -> Unit,
    onOpenFaq: () -> Unit = {},
    onOpenJob: (String) -> Unit,
    onConfirmCompleted: (RepairJob) -> Unit,
    onRateJob: (RepairJob, Int, String) -> Unit,
    currentUserId: String = "",
    observeJobMessages: (String) -> Flow<List<ChatMessage>> = { flowOf(emptyList()) },
    onSendInlineMessage: (RepairJob, String) -> Unit = { _, _ -> },
    onBookInstallation: () -> Unit = onNewRequest
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var reviewTargetJob by remember { mutableStateOf<RepairJob?>(null) }
    var expandedChatJobId by remember { mutableStateOf<String?>(null) }
    var inlineChatDraft by remember { mutableStateOf("") }

    val targetJobForReview = reviewTargetJob
    if (targetJobForReview != null) {
        SubmitReviewDialog(
            technicianName = targetJobForReview.technicianName.ifBlank { "Technician" },
            onDismiss = { reviewTargetJob = null },
            onSubmit = { rating, comment ->
                onRateJob(targetJobForReview, rating, comment)
                reviewTargetJob = null
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = MaterialTheme.shapes.large
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.needTechnicalRepair,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${approvedTechnicians.size} verified technicians ready for PisoWiFi, Tubig machine, cellphone, aircon, PC & electronics.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            Button(
                                onClick = onNewRequest,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("hero_new_repair_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.bookRepair)
                            }
                            FilledTonalButton(
                                onClick = {
                                    val ok = LocationHelper.openFacebookMessenger(context, platformSettings.facebookPageUrl)
                                    if (!ok) {
                                        Toast.makeText(context, "Unable to open Facebook Messenger.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("customer_messenger_button")
                            ) {
                                Icon(Icons.Filled.Chat, contentDescription = "Message Admin on Facebook", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Messenger")
                            }
                            OutlinedButton(
                                onClick = onOpenShop,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("hero_shop_button")
                            ) {
                                Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Shop")
                            }
                            OutlinedButton(
                                onClick = onOpenEstimator,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("hero_cost_estimator_button")
                            ) {
                                Icon(Icons.Filled.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cost Estimator")
                            }
                            OutlinedButton(
                                onClick = onOpenFaq,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("hero_faq_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("FAQ")
                            }
                            OutlinedButton(
                                onClick = onBrowseTechnicians,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("browse_technicians_button")
                            ) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Browse Techs")
                            }
                        }
                    }
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_repair_hub),
                        contentDescription = "WiFast technician banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(90.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                border = CardDefaults.outlinedCardBorder(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_service_rates_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                strings.standardServiceRates,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Transparent base pricing before diagnostic quotation",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GenericStatusBadge("LIVE RATES", BadgeTone.INFO)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_repair_service_amount_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    strings.repairServiceAmount,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    CurrencyFormatter.formatCentavos(platformSettings.defaultLaborCentavos),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                FilledTonalButton(
                                    onClick = onNewRequest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("rate_card_book_repair_button")
                                ) {
                                    Text(strings.bookRepair)
                                }
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_installation_service_amount_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    strings.installationService,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    CurrencyFormatter.formatCentavos(platformSettings.defaultInstallationCentavos),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = WiFastEmerald
                                )
                                Button(
                                    onClick = onBookInstallation,
                                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("rate_card_book_installation_button")
                                ) {
                                    Text(strings.bookInstallation)
                                }
                            }
                        }
                    }
                }
            }
        }

        when (jobsState) {
            is UiState.Loading -> {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item { ErrorRetryCard(message = jobsState.message) }
            }
            is UiState.Success -> {
                val jobs = jobsState.data
                val activeCount = jobs.count {
                    it.status !in listOf(JobStatus.CLOSED.name, JobStatus.CANCELLED.name)
                }
                val awaitingQuote = jobs.count { it.status == JobStatus.AWAITING_APPROVAL.name }
                val completedCount = jobs.count {
                    it.status in listOf(JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name, JobStatus.CLOSED.name)
                }

                val liveArrivalJobs = jobs.filter {
                    val tr = FieldTrackingStatus.fromRaw(it.fieldTrackingStatus)
                    tr != FieldTrackingStatus.NONE &&
                        it.status !in listOf(JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name, JobStatus.CLOSED.name, JobStatus.CANCELLED.name)
                }
                if (liveArrivalJobs.isNotEmpty()) {
                    items(liveArrivalJobs, key = { "live_${it.id}" }) { liveJob ->
                        val track = FieldTrackingStatus.fromRaw(liveJob.fieldTrackingStatus)
                        Card(
                            onClick = { onOpenJob(liveJob.id) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (track == FieldTrackingStatus.ARRIVED) WiFastEmeraldContainer
                                else MaterialTheme.colorScheme.secondaryContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cust_live_arrival_banner_${liveJob.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = when (track) {
                                        FieldTrackingStatus.ARRIVED -> Icons.Filled.WhereToVote
                                        FieldTrackingStatus.NEAR_LOCATION -> Icons.Filled.NearMe
                                        else -> Icons.Filled.LocalShipping
                                    },
                                    contentDescription = null,
                                    tint = if (track == FieldTrackingStatus.ARRIVED) WiFastEmerald else MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${liveJob.jobCode}: Technician is ${track.label}!",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = liveJob.fieldTrackingNote.ifBlank {
                                            "${liveJob.technicianName.ifBlank { "Assigned Technician" }} updated live status."
                                        },
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatMetricCard(
                            title = "Active Jobs",
                            value = activeCount.toString(),
                            icon = Icons.Filled.Engineering,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            title = "Approve Quote",
                            value = awaitingQuote.toString(),
                            icon = Icons.Filled.RequestQuote,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            title = "Completed",
                            value = completedCount.toString(),
                            icon = Icons.Filled.CheckCircle,
                            accentColor = WiFastEmerald,
                            modifier = Modifier.weight(1f)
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
                        listOf("ALL" to "All", "ACTIVE" to "Active", "APPROVAL" to "Needs Approval", "DONE" to "Completed").forEach { (key, label) ->
                            FilterChip(
                                selected = statusFilter == key,
                                onClick = { onFilterChange(key) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                val filtered = when (statusFilter) {
                    "ACTIVE" -> jobs.filter { it.status !in listOf(JobStatus.CLOSED.name, JobStatus.CANCELLED.name) }
                    "APPROVAL" -> jobs.filter { it.status in listOf(JobStatus.AWAITING_APPROVAL.name, JobStatus.COMPLETED.name) }
                    "DONE" -> jobs.filter { it.status in listOf(JobStatus.COMPLETED.name, JobStatus.CUSTOMER_CONFIRMED.name, JobStatus.CLOSED.name) }
                    else -> jobs
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No repair requests found",
                            subtitle = "Submit a repair request for PisoWiFi, Tubig machine, cellphone, aircon, computer, or electronics.",
                            actionLabel = "Request a Repair",
                            onAction = onNewRequest
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { job ->
                        val st = JobStatus.fromRaw(job.status)
                        val isDoneState = st in listOf(
                            JobStatus.COMPLETED,
                            JobStatus.CUSTOMER_CONFIRMED,
                            JobStatus.CLOSED
                        )
                        val isPendingManager = st == JobStatus.PENDING || job.managerApprovalStatus == "PENDING"
                        val canRate = job.technicianId.isNotBlank() &&
                            !job.hasReview &&
                            st in listOf(
                                JobStatus.ACCEPTED,
                                JobStatus.INSPECTION,
                                JobStatus.QUOTATION_SUBMITTED,
                                JobStatus.AWAITING_APPROVAL,
                                JobStatus.APPROVED,
                                JobStatus.IN_PROGRESS,
                                JobStatus.AWAITING_PARTS,
                                JobStatus.COMPLETED,
                                JobStatus.CUSTOMER_CONFIRMED,
                                JobStatus.CLOSED
                            )
                        val isChatExpanded = expandedChatJobId == job.id
                        val hasAssignedTech = job.technicianId.isNotBlank()
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RepairJobCard(
                                job = job,
                                onClick = { onOpenJob(job.id) },
                                trailingAction = {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (hasAssignedTech) {
                                            OutlinedButton(
                                                onClick = {
                                                    expandedChatJobId = if (isChatExpanded) null else job.id
                                                    inlineChatDraft = ""
                                                },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("toggle_inline_chat_${job.id}")
                                            ) {
                                                Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isChatExpanded) "Hide Chat" else "Message Tech")
                                            }
                                        }
                                        if (isPendingManager) {
                                            GenericStatusBadge(
                                                label = if (job.managerApprovalStatus == "PENDING") {
                                                    "Tech Claim Pending Manager"
                                                } else {
                                                    "Pending Manager Review"
                                                },
                                                tone = BadgeTone.WARNING
                                            )
                                        }
                                        if (isDoneState) {
                                            GenericStatusBadge(
                                                label = PisoWifiPartnerHelper.STANDARD_WARRANTY_TERMS_TITLE,
                                                tone = BadgeTone.INFO
                                            )
                                            FilledTonalButton(
                                                onClick = { onOpenJob(job.id) },
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = WiFastEmeraldContainer,
                                                    contentColor = androidx.compose.ui.graphics.Color(0xFF065F46)
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("job_completed_recorded_${job.id}")
                                            ) {
                                                Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Completed & Recorded")
                                            }
                                            if (st == JobStatus.COMPLETED) {
                                                Button(
                                                    onClick = { onConfirmCompleted(job) },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("confirm_job_card_${job.id}")
                                                ) {
                                                    Text("Confirm Done")
                                                }
                                            }
                                        }
                                        if (canRate) {
                                            Button(
                                                onClick = { reviewTargetJob = job },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("rate_job_tech_${job.id}")
                                            ) {
                                                Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Rate Tech")
                                            }
                                        }
                                    }
                                }
                            )
                            if (isChatExpanded) {
                                val messages by remember(job.id) { observeJobMessages(job.id) }
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inline_chat_drawer_${job.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Live Chat with ${job.technicianName.ifBlank { "Technician" }}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (messages.isEmpty()) {
                                            Text(
                                                text = "No messages yet. Say hello or share machine details.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            messages.takeLast(6).forEach { msg ->
                                                val isMine = msg.senderId == currentUserId
                                                Surface(
                                                    color = if (isMine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(modifier = Modifier.padding(8.dp)) {
                                                        Text(
                                                            text = "${msg.senderName} (${msg.senderRole})",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        Text(
                                                            text = msg.text,
                                                            style = MaterialTheme.typography.bodySmall
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = inlineChatDraft,
                                                onValueChange = { inlineChatDraft = it },
                                                placeholder = { Text("Message technician...") },
                                                singleLine = true,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("inline_chat_input_${job.id}")
                                            )
                                            IconButton(
                                                onClick = {
                                                    val clean = inlineChatDraft.trim()
                                                    if (clean.isNotEmpty()) {
                                                        onSendInlineMessage(job, clean)
                                                        inlineChatDraft = ""
                                                    }
                                                },
                                                enabled = inlineChatDraft.isNotBlank(),
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("inline_chat_send_${job.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                                    contentDescription = "Send message",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun todayUtcMidnightMillis(): Long {
    val local = Calendar.getInstance()
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    }
    return utc.timeInMillis
}

private val TIME_SLOTS = listOf(
    "Morning (9AM-12PM)",
    "Afternoon (1PM-5PM)",
    "Evening (5PM-8PM)",
    "Flexible"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRepairRequestForm(
    userProfile: UserProfile?,
    isBusy: Boolean,
    initialCategory: String = RepairCategories.ALL.first(),
    categories: List<RepairCategoryItem> = RepairCategories.DEFAULT_ITEMS,
    departments: List<Department> = emptyList(),
    prefilledEstimate: ServiceEstimate? = null,
    onOpenCostEstimator: (() -> Unit)? = null,
    onSubmit: (String, String, String, String, String, String, String, Long, Double?, Double?, List<String>) -> Unit,
    onSubmitWithReferral: ((String, String, String, String, String, String, String, Long, Double?, Double?, List<String>, String) -> Unit)? = null,
    defaultReferralCode: String = "",
    onSubmitWithQr: ((String, String, String, String, String, String, String, Long, Double?, Double?, List<String>, String, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selectableCategories = remember(categories) {
        categories.filter { it.active }.ifEmpty { RepairCategories.DEFAULT_ITEMS }
    }
    var category by remember(initialCategory, selectableCategories) {
        mutableStateOf(
            if (selectableCategories.any { it.name == initialCategory }) initialCategory
            else selectableCategories.first().name
        )
    }
    var categoryExpanded by remember { mutableStateOf(false) }
    var deviceModel by remember { mutableStateOf("") }
    var qrMachineCode by remember { mutableStateOf("") }
    var showQrScanner by remember { mutableStateOf(false) }
    var problemDescription by remember { mutableStateOf("") }
    var cityArea by remember(userProfile) { mutableStateOf(userProfile?.city ?: "") }
    var fullAddress by remember(userProfile) { mutableStateOf(userProfile?.address ?: "") }
    var contactPhone by remember(userProfile) { mutableStateOf(userProfile?.phone ?: "") }
    var referralCodeInput by remember(defaultReferralCode) { mutableStateOf(defaultReferralCode) }
    var validationError by remember { mutableStateOf<String?>(null) }

    if (showQrScanner) {
        QrCodeScannerModal(
            onScanned = { scanned ->
                qrMachineCode = scanned
                if (deviceModel.isBlank()) {
                    deviceModel = "PisoWiFi Machine ($scanned)"
                }
                showQrScanner = false
            },
            onDismiss = { showQrScanner = false }
        )
    }

    var showLocalEstimator by remember { mutableStateOf(false) }
    LaunchedEffect(prefilledEstimate) {
        if (prefilledEstimate != null) {
            category = selectableCategories.firstOrNull {
                it.name.equals(prefilledEstimate.repairCategory, ignoreCase = true)
            }?.name ?: prefilledEstimate.repairCategory
            if (deviceModel.isBlank()) deviceModel = prefilledEstimate.deviceType
            problemDescription = prefilledEstimate.summaryNoteForBooking()
        }
    }
    if (showLocalEstimator) {
        ServiceCostEstimatorModal(
            initialCategory = category,
            onDismiss = { showLocalEstimator = false },
            onApplyEstimate = { est ->
                category = selectableCategories.firstOrNull {
                    it.name.equals(est.repairCategory, ignoreCase = true)
                }?.name ?: est.repairCategory
                deviceModel = est.deviceType
                problemDescription = est.summaryNoteForBooking()
                showLocalEstimator = false
            }
        )
    }

    val minDateMillis = remember { todayUtcMidnightMillis() }
    var selectedDateMillis by remember { mutableLongStateOf(minDateMillis) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedTimeSlot by remember { mutableStateOf(TIME_SLOTS.first()) }
    var customerLatitude by remember { mutableStateOf<Double?>(null) }
    var customerLongitude by remember { mutableStateOf<Double?>(null) }
    var latInput by remember { mutableStateOf("") }
    var lngInput by remember { mutableStateOf("") }
    var gpsStatusMsg by remember { mutableStateOf<String?>(null) }
    var isPinningLocation by remember { mutableStateOf(false) }

    var photosBase64 by remember { mutableStateOf<List<String>>(emptyList()) }
    var photoError by remember { mutableStateOf<String?>(null) }

    val captureCustomerLocation: () -> Unit = {
        scope.launch {
            isPinningLocation = true
            gpsStatusMsg = null
            LocationHelper.fetchCurrentLocation(context)
                .onSuccess { coords ->
                    customerLatitude = coords.latitude
                    customerLongitude = coords.longitude
                    latInput = String.format(Locale.US, "%.5f", coords.latitude)
                    lngInput = String.format(Locale.US, "%.5f", coords.longitude)
                    val resolved = LocationHelper.reverseGeocodeCityAndAddress(
                        context,
                        coords.latitude,
                        coords.longitude
                    )
                    if (cityArea.isBlank()) cityArea = resolved.cityArea
                    if (fullAddress.isBlank()) fullAddress = resolved.fullAddress
                    validationError = null
                    gpsStatusMsg = "Pinned: ${LocationHelper.formatCoordinateSummary(coords.latitude, coords.longitude)}"
                }
                .onFailure { err ->
                    gpsStatusMsg = err.localizedMessage ?: "Unable to read GPS location."
                }
            isPinningLocation = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            captureCustomerLocation()
        } else {
            gpsStatusMsg = "Location permission denied. Technician will rely on your street address."
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDateMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis >= minDateMillis
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedDateMillis = it }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("confirm_repair_date_button")
                ) {
                    Text("Confirm Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("new_repair_request_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Submit Repair Service Request",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Describe the equipment issue. Approved WiFast technicians will inspect and send an itemized quotation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = {
                        if (onOpenCostEstimator != null) onOpenCostEstimator() else showLocalEstimator = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("request_cost_estimator_button")
                ) {
                    Icon(Icons.Filled.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Estimate Service Cost by Device & Issue")
                }
            }
        }

        item {
            ExposedDropdownMenuBox(
                expanded = categoryExpanded,
                onExpandedChange = { categoryExpanded = !categoryExpanded }
            ) {
                OutlinedTextField(
                    value = category,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Repair Category") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("request_category_field")
                )
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false }
                ) {
                    selectableCategories.forEach { catItem ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(catItem.name, style = MaterialTheme.typography.bodyMedium)
                                    if (catItem.serviceType == ServiceType.OTHER_SERVICE.name) {
                                        Text(
                                            text = "Other Service",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            },
                            onClick = {
                                category = catItem.name
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }
        }

        item {
            val matchedDept = remember(departments, category) {
                departments.firstOrNull { dept ->
                    dept.active && dept.serviceCategories.any { it.equals(category, ignoreCase = true) }
                }
            }
            if (matchedDept != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Routed to ${matchedDept.name} (${matchedDept.managerEmails.size} Manager(s)) for review & technician assignment.",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = deviceModel,
                onValueChange = { deviceModel = it; validationError = null },
                label = { Text("Device / Equipment Info *") },
                placeholder = { Text("e.g., PisoWiFi V5 Orange Pi One, TP-Link Deco") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_device_input")
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = qrMachineCode,
                    onValueChange = { qrMachineCode = it },
                    label = { Text("Machine Serial / QR Code (Optional)") },
                    placeholder = { Text("Scan PisoWiFi QR or enter serial") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("request_qr_serial_input")
                )
                FilledTonalButton(
                    onClick = { showQrScanner = true },
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("request_scan_qr_button")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan machine QR code", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan QR")
                }
            }
        }

        item {
            OutlinedTextField(
                value = problemDescription,
                onValueChange = { problemDescription = it; validationError = null },
                label = { Text("Problem Description *") },
                placeholder = { Text("Describe symptoms, error lights, coinslot issue, or no internet...") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_problem_input")
            )
        }

        item {
            OutlinedTextField(
                value = cityArea,
                onValueChange = { cityArea = it; validationError = null },
                label = { Text("City / Barangay Area *") },
                placeholder = { Text("e.g., Quezon City, Metro Manila") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_city_input")
            )
        }

        item {
            OutlinedTextField(
                value = fullAddress,
                onValueChange = { fullAddress = it; validationError = null },
                label = { Text("Complete Street Address (Private until assigned) *") },
                placeholder = { Text("House/Unit #, Street, Landmark") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_address_input")
            )
        }

        item {
            OutlinedTextField(
                value = contactPhone,
                onValueChange = { contactPhone = it; validationError = null },
                label = { Text("Mobile Contact Number (PH) *") },
                placeholder = { Text("0917 123 4567") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                trailingIcon = {
                    ContactPhonePickerButton(
                        onPhonePicked = { contactPhone = it; validationError = null },
                        testTag = "request_pick_contact_button"
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_phone_input")
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Preferred Repair Date & Time Slot *", style = MaterialTheme.typography.titleSmall)
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker = true }
                            .testTag("book_repair_date_button"),
                        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = "Select repair date",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Repair Date",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = LocationHelper.formatBookingDateUtc(selectedDateMillis),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TIME_SLOTS.forEach { slot ->
                            FilterChip(
                                selected = selectedTimeSlot == slot,
                                onClick = { selectedTimeSlot = slot },
                                label = { Text(slot) },
                                modifier = Modifier.testTag("time_slot_$slot")
                            )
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Share Repair Site Map Pin (Optional)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = gpsStatusMsg ?: "Helps your assigned technician calculate distance & ETA.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (LocationHelper.hasLocationPermission(context)) {
                                    captureCustomerLocation()
                                } else {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },
                            enabled = !isPinningLocation,
                            modifier = Modifier.testTag("customer_pin_location_button")
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (customerLatitude != null) "Update Pin" else "Pin GPS")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LocationHelper.PH_CITY_PRESETS.forEach { preset ->
                            SuggestionChip(
                                onClick = {
                                    customerLatitude = preset.latitude
                                    customerLongitude = preset.longitude
                                    latInput = String.format(Locale.US, "%.5f", preset.latitude)
                                    lngInput = String.format(Locale.US, "%.5f", preset.longitude)
                                    if (cityArea.isBlank()) cityArea = preset.label
                                    scope.launch {
                                        val resolved = LocationHelper.reverseGeocodeCityAndAddress(
                                            context,
                                            preset.latitude,
                                            preset.longitude
                                        )
                                        if (cityArea.isBlank()) cityArea = resolved.cityArea
                                        if (fullAddress.isBlank()) fullAddress = resolved.fullAddress
                                    }
                                    validationError = null
                                    gpsStatusMsg = "Pinned: ${preset.label} (${LocationHelper.formatCoordinateSummary(preset.latitude, preset.longitude)})"
                                },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("customer_hub_pin_${preset.label}")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = latInput,
                            onValueChange = { raw ->
                                latInput = raw
                                val parsedLat = LocationHelper.parseCoordinate(raw)
                                val parsedLng = LocationHelper.parseCoordinate(lngInput)
                                if (parsedLat != null && parsedLat in -90.0..90.0 && parsedLng != null && parsedLng in -180.0..180.0) {
                                    customerLatitude = parsedLat
                                    customerLongitude = parsedLng
                                    gpsStatusMsg = "Pin set: ${LocationHelper.formatCoordinateSummary(parsedLat, parsedLng)}"
                                } else if (raw.isBlank() || lngInput.isBlank()) {
                                    customerLatitude = null
                                    customerLongitude = null
                                }
                            },
                            label = { Text("Latitude") },
                            placeholder = { Text("14.6760") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_lat_input")
                        )
                        OutlinedTextField(
                            value = lngInput,
                            onValueChange = { raw ->
                                lngInput = raw
                                val parsedLat = LocationHelper.parseCoordinate(latInput)
                                val parsedLng = LocationHelper.parseCoordinate(raw)
                                if (parsedLat != null && parsedLat in -90.0..90.0 && parsedLng != null && parsedLng in -180.0..180.0) {
                                    customerLatitude = parsedLat
                                    customerLongitude = parsedLng
                                    gpsStatusMsg = "Pin set: ${LocationHelper.formatCoordinateSummary(parsedLat, parsedLng)}"
                                } else if (latInput.isBlank() || raw.isBlank()) {
                                    customerLatitude = null
                                    customerLongitude = null
                                }
                            },
                            label = { Text("Longitude") },
                            placeholder = { Text("121.0437") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_lng_input")
                        )
                    }
                    val pinLat = customerLatitude
                    val pinLng = customerLongitude
                    if (pinLat != null && pinLng != null) {
                        OutlinedButton(
                            onClick = {
                                val opened = LocationHelper.openInExternalMaps(
                                    context,
                                    pinLat,
                                    pinLng,
                                    cityArea.ifBlank { "Customer Repair Pin" }
                                )
                                if (!opened) {
                                    gpsStatusMsg = "No Maps application found on this device."
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_customer_pin_maps_button")
                        ) {
                            Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Pin in Google Maps")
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Photos of Defective Equipment", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Up to 4 JPEG/PNG photos (${photosBase64.size}/4 attached)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PhotoSourcePickerButton(
                            label = "Add Photo",
                            onImageSelected = { uri ->
                                photoError = null
                                ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                                    .onSuccess { encoded ->
                                        photosBase64 = (photosBase64 + encoded).take(4)
                                    }
                                    .onFailure { photoError = it.localizedMessage }
                            },
                            enabled = !isBusy && photosBase64.size < 4,
                            testTag = "pick_problem_photos_button"
                        )
                    }
                    if (photoError != null) {
                        Text(photoError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (photosBase64.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            photosBase64.forEachIndexed { idx, b64 ->
                                Box {
                                    Base64ImagePreview(
                                        base64Data = b64,
                                        contentDescription = "Defective equipment photo ${idx + 1}",
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    IconButton(
                                        onClick = { photosBase64 = photosBase64.filterIndexed { i, _ -> i != idx } },
                                        modifier = Modifier.align(Alignment.TopEnd).size(28.dp)
                                    ) {
                                        Icon(Icons.Filled.Cancel, contentDescription = "Remove photo", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = referralCodeInput,
                onValueChange = { referralCodeInput = it },
                label = { Text("Affiliate / Referral ID (Optional)") },
                placeholder = { Text("e.g., WF123456 or invitation link") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("request_referral_input")
            )
        }

        if (validationError != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("request_validation_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = validationError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        item {
            val combinedSchedule = "${LocationHelper.formatBookingDateUtc(selectedDateMillis)} • $selectedTimeSlot"
            Button(
                onClick = {
                    val missing = when {
                        deviceModel.trim().isEmpty() ->
                            "Please enter your Device / Equipment Info (e.g., Orange Pi One, PisoWiFi V5)."
                        problemDescription.trim().length < 5 ->
                            "Please describe the problem (at least 5 characters)."
                        cityArea.trim().length < 2 ->
                            "Please enter your City / Barangay Area or tap Pin GPS."
                        fullAddress.trim().length < 3 ->
                            "Please enter your Complete Street Address or tap Pin GPS."
                        contactPhone.trim().length < 5 ->
                            "Please enter your Mobile Contact Number."
                        else -> null
                    }
                    if (missing != null) {
                        validationError = missing
                    } else {
                        validationError = null
                        if (onSubmitWithQr != null) {
                            onSubmitWithQr(
                                category,
                                deviceModel.trim(),
                                problemDescription.trim(),
                                cityArea.trim(),
                                fullAddress.trim(),
                                contactPhone.trim(),
                                combinedSchedule,
                                selectedDateMillis,
                                customerLatitude,
                                customerLongitude,
                                photosBase64,
                                referralCodeInput.trim(),
                                qrMachineCode.trim()
                            )
                        } else if (onSubmitWithReferral != null) {
                            onSubmitWithReferral(
                                category,
                                deviceModel.trim(),
                                problemDescription.trim(),
                                cityArea.trim(),
                                fullAddress.trim(),
                                contactPhone.trim(),
                                combinedSchedule,
                                selectedDateMillis,
                                customerLatitude,
                                customerLongitude,
                                photosBase64,
                                referralCodeInput.trim()
                            )
                        } else {
                            onSubmit(
                                category,
                                deviceModel.trim(),
                                problemDescription.trim(),
                                cityArea.trim(),
                                fullAddress.trim(),
                                contactPhone.trim(),
                                combinedSchedule,
                                selectedDateMillis,
                                customerLatitude,
                                customerLongitude,
                                photosBase64
                            )
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_repair_request_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Text("Submit Repair Request")
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CustomerPaymentsList(
    payments: List<PaymentRecord>,
    onOpenJob: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Payment Records & Receipts", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Track Cash, GCash, and Bank Transfer payments and administrator verification status.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (payments.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No payment records yet",
                    subtitle = "Once a repair quotation is approved and you record a payment, receipts appear here."
                )
            }
        } else {
            items(payments, key = { it.id }) { pay ->
                val verStatus = PaymentVerificationStatus.fromRaw(pay.verificationStatus)
                val tone = when (verStatus) {
                    PaymentVerificationStatus.VERIFIED -> BadgeTone.SUCCESS
                    PaymentVerificationStatus.REJECTED -> BadgeTone.DANGER
                    PaymentVerificationStatus.PENDING_VERIFICATION -> BadgeTone.WARNING
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = pay.jobCode,
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.primary
                            )
                            GenericStatusBadge(label = verStatus.label, tone = tone)
                        }
                        Text(
                            text = "${CurrencyFormatter.formatCentavos(pay.amountCentavos)} via ${pay.method}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono)
                        )
                        if (pay.referenceNumber.isNotBlank()) {
                            Text(
                                text = "Ref #: ${pay.referenceNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = CurrencyFormatter.formatDate(pay.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (pay.receiptImageBase64.isNotBlank()) {
                            Base64ImagePreview(
                                base64Data = pay.receiptImageBase64,
                                contentDescription = "Payment receipt image",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        TextButton(onClick = { onOpenJob(pay.jobId) }) {
                            Text("View Repair Job")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerProfileEditor(
    userProfile: UserProfile?,
    defaultName: String,
    defaultEmail: String,
    isBusy: Boolean,
    onSave: (String, String, String, String, String, String?) -> Unit
) {
    val context = LocalContext.current
    var displayName by remember(userProfile) { mutableStateOf(userProfile?.displayName?.ifBlank { defaultName } ?: defaultName) }
    var email by remember(userProfile) { mutableStateOf(userProfile?.email?.ifBlank { defaultEmail } ?: defaultEmail) }
    var phone by remember(userProfile) { mutableStateOf(userProfile?.phone ?: "") }
    var address by remember(userProfile) { mutableStateOf(userProfile?.address ?: "") }
    var city by remember(userProfile) { mutableStateOf(userProfile?.city ?: "") }
    var photoBase64 by remember(userProfile?.photoBase64) { mutableStateOf(userProfile?.photoBase64 ?: "") }
    var photoError by remember { mutableStateOf<String?>(null) }
    val accountNumber = remember(userProfile) {
        userProfile?.accountNumber?.takeIf { it.isNotBlank() }
            ?: AccountNumberHelper.generateForUid(userProfile?.uid.orEmpty())
    }
    val themeMode by remember(context) { ThemePreferences.observeThemeMode(context) }
        .collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Customer Profile & Contact Details", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = if (defaultEmail.isNotBlank()) "Signed in as $defaultEmail" else "Signed in with mobile number",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder(),
                modifier = Modifier.fillMaxWidth().testTag("profile_theme_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Appearance & Theme",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Follows your device system dark/light preference by default or choose an override.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { ThemePreferences.setThemeMode(context, mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatar(
                            displayName = displayName,
                            photoBase64 = photoBase64,
                            size = 64.dp,
                            modifier = Modifier.testTag("customer_profile_avatar")
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Account Number",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = accountNumber,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("customer_account_number")
                            )
                        }
                    }
                    PhotoSourcePickerButton(
                        label = if (photoBase64.isNotBlank()) "Change Profile Photo" else "Upload Profile Photo",
                        onImageSelected = { uri ->
                            ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                                .onSuccess {
                                    photoBase64 = it
                                    photoError = null
                                }
                                .onFailure { err ->
                                    photoError = err.localizedMessage ?: "Failed to load image."
                                }
                        },
                        enabled = !isBusy,
                        outlined = true,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "customer_pick_profile_photo_button"
                    )
                    if (photoError != null) {
                        Text(
                            text = photoError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Full Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
            )
        }
        item {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email Address") },
                placeholder = { Text("you@example.com") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_email_input")
            )
        }
        item {
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Mobile Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                trailingIcon = {
                    ContactPhonePickerButton(
                        onPhonePicked = { phone = it },
                        testTag = "profile_pick_contact_button"
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_phone_input")
            )
        }
        item {
            OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                label = { Text("City / Municipality") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_city_input")
            )
        }
        item {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Default Address") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("profile_address_input")
            )
        }
        item {
            Button(
                onClick = { onSave(displayName, phone, address, city, email, photoBase64) },
                enabled = !isBusy && displayName.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_profile_button")
            ) {
                Text("Save Profile")
            }
        }
    }
}
