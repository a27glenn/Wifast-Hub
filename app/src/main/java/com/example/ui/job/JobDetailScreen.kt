package com.example.ui.job

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.example.util.CommissionCalculator
import com.example.util.CurrencyFormatter
import com.example.util.ImageAttachmentUtils
import com.example.util.LocationHelper
import com.example.util.WorkflowEngine
import com.example.viewmodel.MarketplaceViewModel
import com.example.viewmodel.WorkspaceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobDetailScreen(
    viewModel: MarketplaceViewModel,
    job: RepairJob?,
    contact: JobContact?,
    quotations: List<Quotation>,
    photos: List<RepairPhoto>,
    platformSettings: PlatformSettings,
    workspaceMode: WorkspaceMode,
    isAdmin: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    assignedTechnician: TechnicianProfile? = null
) {
    BackHandler { onBack() }

    var detailTab by remember { mutableIntStateOf(0) } // 0=Details & Invoice, 1=Photos
    var showQuoteDialog by remember { mutableStateOf(false) }
    var showEditInvoiceDialog by remember { mutableStateOf(false) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var showDisputeDialog by remember { mutableStateOf(false) }
    var showScheduleRemarksDialog by remember { mutableStateOf(false) }
    var showManagerCompleteConfirm by remember { mutableStateOf(false) }
    var showRejectQuoteDialog by remember { mutableStateOf<Quotation?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = job?.jobCode ?: "Repair Job",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono)
                        )
                        if (job != null) {
                            Text(
                                text = job.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("job_detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (job != null) {
                        JobStatusBadge(statusRaw = job.status, modifier = Modifier.padding(end = 12.dp))
                    }
                }
            )
        }
    ) { innerPadding ->
        if (job == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = detailTab) {
                Tab(
                    selected = detailTab == 0,
                    onClick = { detailTab = 0 },
                    text = { Text("Details & Invoice") },
                    modifier = Modifier.testTag("job_tab_overview")
                )
                Tab(
                    selected = detailTab == 1,
                    onClick = { detailTab = 1 },
                    text = { Text("Photos (${photos.size})") },
                    modifier = Modifier.testTag("job_tab_photos")
                )
            }

            val readOnlyMonitor = workspaceMode == WorkspaceMode.MANAGER && !isAdmin
            when (detailTab) {
                0 -> JobOverviewAndQuotationsTab(
                    viewModel = viewModel,
                    job = job,
                    contact = contact,
                    assignedTechnician = assignedTechnician,
                    quotations = quotations,
                    workspaceMode = workspaceMode,
                    isAdmin = isAdmin,
                    isBusy = isBusy,
                    onOpenQuoteDialog = { showQuoteDialog = true },
                    onOpenEditInvoiceDialog = { showEditInvoiceDialog = true },
                    onOpenPaymentDialog = { showPaymentDialog = true },
                    onOpenReviewDialog = { showReviewDialog = true },
                    onOpenDisputeDialog = { showDisputeDialog = true },
                    onOpenScheduleRemarksDialog = { showScheduleRemarksDialog = true },
                    onOpenManagerCompleteConfirm = { showManagerCompleteConfirm = true },
                    onRejectQuote = { showRejectQuoteDialog = it },
                    onCompletedAndTransferred = onBack
                )
                1 -> JobPhotosGalleryTab(
                    photos = photos,
                    isBusy = isBusy,
                    readOnlyMonitor = readOnlyMonitor,
                    onUploadPhoto = { stage, caption, base64 ->
                        viewModel.uploadPhoto(job, stage, caption, base64)
                    }
                )
            }
        }
    }

    if (showQuoteDialog && job != null) {
        SubmitQuotationDialog(
            commissionRatePercent = platformSettings.commissionRatePercent,
            onDismiss = { showQuoteDialog = false },
            onSubmit = { labor, parts, travel, other, notes, eta ->
                viewModel.submitQuotation(job, labor, parts, travel, other, notes, eta)
                showQuoteDialog = false
            },
            defaultLaborCentavos = platformSettings.defaultLaborCentavos,
            onSubmitWithDiscount = { labor, parts, travel, other, notes, eta, discountC, discountReason ->
                viewModel.submitQuotation(
                    job = job,
                    laborCentavos = labor,
                    partsCentavos = parts,
                    travelCentavos = travel,
                    otherCentavos = other,
                    notes = notes,
                    estimatedCompletion = eta,
                    discountCentavos = discountC,
                    discountReason = discountReason
                )
                showQuoteDialog = false
            }
        )
    }

    if (showEditInvoiceDialog && job != null) {
        EditCustomerInvoiceDialog(
            job = job,
            commissionRatePercent = if (job.commissionRatePercent > 0L) job.commissionRatePercent else platformSettings.commissionRatePercent,
            onDismiss = { showEditInvoiceDialog = false },
            onSave = { labor, baseParts, extraParts, extraDesc, travel, other, notes ->
                viewModel.technicianUpdateInvoice(
                    job = job,
                    laborCentavos = labor,
                    basePartsCentavos = baseParts,
                    extraPartsCentavos = extraParts,
                    extraPartsDescription = extraDesc,
                    travelCentavos = travel,
                    otherCentavos = other,
                    notes = notes
                )
                showEditInvoiceDialog = false
            },
            defaultLaborCentavos = platformSettings.defaultLaborCentavos,
            onSaveWithDiscount = { labor, baseParts, extraParts, extraDesc, travel, other, notes, discountC, discountReason ->
                viewModel.technicianUpdateInvoice(
                    job = job,
                    laborCentavos = labor,
                    basePartsCentavos = baseParts,
                    extraPartsCentavos = extraParts,
                    extraPartsDescription = extraDesc,
                    travelCentavos = travel,
                    otherCentavos = other,
                    notes = notes,
                    discountCentavos = discountC,
                    discountReason = discountReason
                )
                showEditInvoiceDialog = false
            }
        )
    }

    if (showPaymentDialog && job != null) {
        val remaining = (job.quotedTotalCentavos - job.paidAmountCentavos).coerceAtLeast(0L)
        RecordPaymentDialog(
            defaultAmountCentavos = if (remaining > 0L) remaining else job.quotedTotalCentavos,
            paymentMethods = platformSettings.paymentMethods,
            gcashInfo = if (platformSettings.gcashMerchantNumber.isNotBlank()) {
                "${platformSettings.gcashMerchantName} (${platformSettings.gcashMerchantNumber})"
            } else {
                "Ask administrator/technician for verified GCash account before sending."
            },
            onDismiss = { showPaymentDialog = false },
            onSubmit = { amt, method, ref, receipt, notes ->
                viewModel.submitPayment(job, amt, method, ref, receipt, notes)
                showPaymentDialog = false
            }
        )
    }

    if (showReviewDialog && job != null) {
        SubmitReviewDialog(
            technicianName = job.technicianName,
            onDismiss = { showReviewDialog = false },
            onSubmit = { rating, comment ->
                viewModel.submitReview(job, rating, comment)
                showReviewDialog = false
            }
        )
    }

    if (showDisputeDialog && job != null) {
        OpenDisputeDialog(
            onDismiss = { showDisputeDialog = false },
            onSubmit = { reason, details ->
                viewModel.openDispute(job, reason, details)
                showDisputeDialog = false
            }
        )
    }

    val quoteToReject = showRejectQuoteDialog
    if (quoteToReject != null && job != null) {
        RejectQuotationDialog(
            version = quoteToReject.version,
            onDismiss = { showRejectQuoteDialog = null },
            onConfirm = { reason ->
                viewModel.respondToQuotation(job, quoteToReject, approve = false, reason = reason)
                showRejectQuoteDialog = null
            }
        )
    }

    if (showScheduleRemarksDialog && job != null) {
        UpdateScheduleAndRemarksDialog(
            job = job,
            willReturnToOpenOnRescheduleOrDelay = workspaceMode == WorkspaceMode.TECHNICIAN &&
                job.technicianId == viewModel.currentUserId,
            onDismiss = { showScheduleRemarksDialog = false },
            onSave = { scheduleStatus, dateMillis, scheduleText, rescheduledByCustomer, remarks ->
                viewModel.updateJobScheduleAndRemarksForActiveRole(
                    job = job,
                    scheduleStatus = scheduleStatus,
                    preferredDateMillis = dateMillis,
                    preferredSchedule = scheduleText,
                    rescheduledByCustomer = rescheduledByCustomer,
                    remarks = remarks
                )
                showScheduleRemarksDialog = false
            }
        )
    }

    if (showManagerCompleteConfirm && job != null) {
        var completionNote by remember(job.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManagerCompleteConfirm = false },
            modifier = Modifier.testTag("manager_complete_job_dialog"),
            title = { Text("Mark ${job.jobCode} Completed?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Confirm that this repair job is finished. Customer and technician notifications and commission records will be updated.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = completionNote,
                        onValueChange = { completionNote = it },
                        label = { Text("Completion Note (Optional)") },
                        modifier = Modifier.fillMaxWidth().testTag("manager_complete_job_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.managerMarkJobCompleted(job, completionNote.trim())
                        showManagerCompleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                    modifier = Modifier.testTag("confirm_manager_complete_job_button")
                ) { Text("Mark Completed") }
            },
            dismissButton = {
                TextButton(onClick = { showManagerCompleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun JobOverviewAndQuotationsTab(
    viewModel: MarketplaceViewModel,
    job: RepairJob,
    contact: JobContact?,
    assignedTechnician: TechnicianProfile?,
    quotations: List<Quotation>,
    workspaceMode: WorkspaceMode,
    isAdmin: Boolean,
    isBusy: Boolean,
    onOpenQuoteDialog: () -> Unit,
    onOpenEditInvoiceDialog: () -> Unit,
    onOpenPaymentDialog: () -> Unit,
    onOpenReviewDialog: () -> Unit,
    onOpenDisputeDialog: () -> Unit,
    onOpenScheduleRemarksDialog: () -> Unit,
    onOpenManagerCompleteConfirm: () -> Unit,
    onRejectQuote: (Quotation) -> Unit,
    onCompletedAndTransferred: () -> Unit
) {
    val currentStatus = JobStatus.fromRaw(job.status)
    val uid = viewModel.currentUserId
    val isJobCustomer = job.customerId == uid
    val isAssignedTech = job.technicianId == uid
    var techNotesInput by remember(job.id) { mutableStateOf("") }
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (workspaceMode == WorkspaceMode.MANAGER) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("manager_monitoring_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Manager Monitoring View — Inspecting customer, technician, live GPS, and job timeline.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        val liveTracking = FieldTrackingStatus.fromRaw(job.fieldTrackingStatus)
        if (liveTracking != FieldTrackingStatus.NONE) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (liveTracking == FieldTrackingStatus.ARRIVED) {
                            WiFastEmeraldContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("job_live_tracking_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = when (liveTracking) {
                                FieldTrackingStatus.ARRIVED -> Icons.Filled.WhereToVote
                                FieldTrackingStatus.NEAR_LOCATION -> Icons.Filled.NearMe
                                else -> Icons.Filled.LocalShipping
                            },
                            contentDescription = null,
                            tint = if (liveTracking == FieldTrackingStatus.ARRIVED) WiFastEmerald else MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live Technician Status: ${liveTracking.label}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = job.fieldTrackingNote.ifBlank {
                                    "${job.technicianName.ifBlank { "Assigned technician" }} is ${liveTracking.label.lowercase()}."
                                },
                                style = MaterialTheme.typography.bodySmall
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RepairStageBadgePipeline(job = job)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "${job.category} • ${job.deviceModel}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(text = job.problemDescription, style = MaterialTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GenericStatusBadge(
                            label = "${if (job.warrantyDays > 0L) job.warrantyDays else PisoWifiPartnerHelper.STANDARD_WARRANTY_DAYS}-Day Warranty Terms",
                            tone = BadgeTone.SUCCESS,
                            modifier = Modifier.testTag("job_detail_warranty_badge")
                        )
                        if (job.qrMachineCode.isNotBlank()) {
                            GenericStatusBadge(
                                label = "QR: ${job.qrMachineCode}",
                                tone = BadgeTone.INFO,
                                modifier = Modifier.testTag("job_detail_qr_badge")
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    InfoLine("Area", job.cityArea)
                    if (job.qrMachineCode.isNotBlank()) {
                        InfoLine("Machine QR / Serial", job.qrMachineCode)
                    }
                    val jobLat = job.customerLatitude
                    val jobLng = job.customerLongitude
                    if (jobLat != null && jobLng != null) {
                        OutlinedButton(
                            onClick = {
                                LocationHelper.openInExternalMaps(
                                    context,
                                    jobLat,
                                    jobLng,
                                    "${job.jobCode} • ${job.cityArea}"
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("job_detail_longlat_button")
                        ) {
                            Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Long/Lat: ${LocationHelper.formatCoordinateSummary(jobLat, jobLng)} • Open Google Maps")
                        }
                    }
                    InfoLine(
                        "Schedule",
                        if (job.preferredDateMillis > 0L && !job.preferredSchedule.contains(",")) {
                            "${LocationHelper.formatBookingDateUtc(job.preferredDateMillis)} • ${job.preferredSchedule}"
                        } else {
                            job.preferredSchedule
                        }
                    )
                    InfoLine("Customer", job.customerName)
                    InfoLine("Technician", job.technicianName.ifBlank { "Not yet assigned" })
                    if (assignedTechnician != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (assignedTechnician.phone.isNotBlank()) {
                                    Text(
                                        text = "Tech Phone: ${assignedTechnician.phone}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("job_tech_phone_text")
                                    )
                                }
                                Text(
                                    text = if (assignedTechnician.isOnline) "Status: Active (Online)" else "Status: Offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (assignedTechnician.isOnline) WiFastEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (assignedTechnician.phone.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalIconButton(
                                        onClick = { LocationHelper.dialPhoneNumber(context, assignedTechnician.phone) },
                                        modifier = Modifier.size(48.dp).testTag("job_call_tech_button")
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = "Call technician", tint = WiFastEmerald)
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            LocationHelper.sendSmsToNumber(
                                                context,
                                                assignedTechnician.phone,
                                                "Hi ${assignedTechnician.displayName}, regarding repair job ${job.jobCode}: "
                                            )
                                        },
                                        modifier = Modifier.size(48.dp).testTag("job_text_tech_button")
                                    ) {
                                        Icon(Icons.Filled.Sms, contentDescription = "Text technician", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                    InfoLine("Payment", PaymentStatus.fromRaw(job.paymentStatus).label)
                    val scheduleState = JobScheduleStatus.fromRaw(job.scheduleStatus)
                    if (scheduleState != JobScheduleStatus.ON_SCHEDULE || job.rescheduledByCustomer) {
                        InfoLine(
                            "Schedule Status",
                            if (job.rescheduledByCustomer && scheduleState == JobScheduleStatus.RESCHEDULED) {
                                "Rescheduled by Customer"
                            } else if (job.rescheduledByCustomer) {
                                "${scheduleState.label} (Customer Reschedule)"
                            } else {
                                scheduleState.label
                            }
                        )
                    }
                    if (job.scheduleRemarks.isNotBlank()) {
                        InfoLine("Tech Remarks", job.scheduleRemarks)
                    }
                    if (job.latestNotes.isNotBlank()) {
                        InfoLine("Latest Update", job.latestNotes)
                    }
                }
            }
        }

        if (job.managerApprovalStatus == "PENDING" && job.requestedTechnicianName.isNotBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("job_claim_approval_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Technician Claim Pending Manager Approval",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${job.requestedTechnicianName} requested to accept this job order (${job.jobCode}).",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (workspaceMode == WorkspaceMode.MANAGER || isAdmin) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.managerReviewTechClaim(job, approve = true) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("approve_claim_button")
                                ) {
                                    Text("Approve Claim")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.managerReviewTechClaim(job, approve = false) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("decline_claim_button")
                                ) {
                                    Text("Decline", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (job.technicianId.isNotBlank() ||
            (job.customerLatitude != null && job.customerLongitude != null) ||
            workspaceMode == WorkspaceMode.TECHNICIAN
        ) {
            item {
                TechnicianLocationMapCard(
                    technicianName = assignedTechnician?.displayName?.ifBlank { job.technicianName }
                        ?: job.technicianName.ifBlank { "Assigned Technician" },
                    technician = assignedTechnician,
                    customerLat = job.customerLatitude,
                    customerLng = job.customerLongitude,
                    customerAreaLabel = job.cityArea,
                    isAssignedTechnician = isAssignedTech && workspaceMode == WorkspaceMode.TECHNICIAN,
                    isBusy = isBusy,
                    onUpdateTechnicianLocation = { lat, lng, label ->
                        viewModel.updateMyTechnicianLocation(lat, lng, label)
                    }
                )
            }
        }

        if (contact != null) {
            item {
                JobContactActionsCard(
                    contactPhone = contact.contactPhone,
                    fullAddress = contact.fullAddress,
                    jobCode = job.jobCode,
                    customerName = job.customerName,
                    technicianName = job.technicianName
                )
            }
        } else if (isAssignedTech && workspaceMode == WorkspaceMode.TECHNICIAN) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Customer phone & street address unlock automatically once assigned.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // --- ROLE WORKFLOW ACTIONS ---
        if (isAssignedTech && workspaceMode == WorkspaceMode.TECHNICIAN) {
            item {
                TechnicianWorkflowActionsCard(
                    job = job,
                    quotationsEmpty = quotations.isEmpty(),
                    techNotesInput = techNotesInput,
                    onTechNotesChange = { techNotesInput = it },
                    isBusy = isBusy,
                    onOpenQuoteDialog = onOpenQuoteDialog,
                    onOpenScheduleRemarksDialog = onOpenScheduleRemarksDialog,
                    onUpdateStatus = { nextStatus, note ->
                        viewModel.technicianUpdateStatus(job, nextStatus, note)
                        techNotesInput = ""
                        if (nextStatus == JobStatus.COMPLETED) {
                            onCompletedAndTransferred()
                        }
                    },
                    onUpdateFieldTracking = { trackingStatus, note ->
                        viewModel.technicianUpdateFieldTracking(job, trackingStatus, note)
                    }
                )
            }
        }

        val isStaffDispatch = workspaceMode == WorkspaceMode.MANAGER || (workspaceMode == WorkspaceMode.ADMIN && isAdmin)
        val isJobDoneOrClosed = currentStatus in listOf(
            JobStatus.COMPLETED,
            JobStatus.CUSTOMER_CONFIRMED,
            JobStatus.CLOSED,
            JobStatus.CANCELLED
        )
        if (isStaffDispatch && !isJobDoneOrClosed) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Manager / Admin Operations Actions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (isAdmin && WorkflowEngine.canAdminApproveJob(job)) {
                            Button(
                                onClick = { viewModel.adminApproveJobRequest(job) },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("job_detail_admin_approve_button")
                            ) {
                                Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Approve Job Request")
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenScheduleRemarksDialog,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("staff_schedule_remarks_button")
                        ) {
                            Icon(Icons.Filled.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Update Reschedule / Add Delay Remarks")
                        }
                        Button(
                            onClick = onOpenManagerCompleteConfirm,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("manager_mark_completed_button")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mark Job Completed")
                        }
                    }
                }
            }
        }

        if (isJobCustomer && workspaceMode == WorkspaceMode.CUSTOMER) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Customer Actions", style = MaterialTheme.typography.titleMedium)
                        if (currentStatus == JobStatus.COMPLETED) {
                            Button(
                                onClick = {
                                    viewModel.customerUpdateStatus(job, JobStatus.CUSTOMER_CONFIRMED, "Customer confirmed repair completion.")
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("confirm_completion_button")
                            ) {
                                Icon(Icons.Filled.Verified, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Confirm Repair Completed")
                            }
                        }
                        if (job.quotedTotalCentavos > 0L && currentStatus !in listOf(
                                JobStatus.CLOSED,
                                JobStatus.CANCELLED
                            ) && job.paymentStatus != PaymentStatus.VERIFIED.name
                        ) {
                            OutlinedButton(
                                onClick = onOpenPaymentDialog,
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("record_payment_button")
                            ) {
                                Icon(Icons.Filled.Payments, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Record Payment (Cash / GCash / Bank)")
                            }
                        }
                        if (job.technicianId.isNotBlank() &&
                            !job.hasReview &&
                            currentStatus in listOf(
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
                        ) {
                            Button(
                                onClick = onOpenReviewDialog,
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("rate_technician_button")
                            ) {
                                Icon(Icons.Filled.Star, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Rate Technician Performance")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (JobStatus.CANCELLED in WorkflowEngine.allowedNextStatusesForCustomer(currentStatus)) {
                                OutlinedButton(
                                    onClick = { viewModel.customerUpdateStatus(job, JobStatus.CANCELLED, "Cancelled by customer.") },
                                    enabled = !isBusy
                                ) {
                                    Text("Cancel Request", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (JobStatus.DISPUTED in WorkflowEngine.allowedNextStatusesForCustomer(currentStatus)) {
                                OutlinedButton(onClick = onOpenDisputeDialog, enabled = !isBusy) {
                                    Text("Open Dispute", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- CUSTOMER INVOICE & EDITABLE REPLACEMENT PARTS ---
        val isTerminal = currentStatus in listOf(
            JobStatus.COMPLETED,
            JobStatus.CUSTOMER_CONFIRMED,
            JobStatus.CLOSED,
            JobStatus.CANCELLED
        )
        val canEditInvoice = isAssignedTech && workspaceMode == WorkspaceMode.TECHNICIAN && !isTerminal
        val canPayInvoice = isJobCustomer &&
            workspaceMode == WorkspaceMode.CUSTOMER &&
            job.quotedTotalCentavos > 0L &&
            (job.quotedTotalCentavos - job.paidAmountCentavos) > 0L &&
            job.paymentStatus != PaymentStatus.VERIFIED.name &&
            currentStatus !in listOf(
                JobStatus.CLOSED,
                JobStatus.CANCELLED
            )
        if (job.quotedTotalCentavos > 0L || canEditInvoice) {
            item {
                CustomerInvoiceCard(
                    job = job,
                    showCommissionBreakdown = isAssignedTech || isAdmin,
                    canEditInvoice = canEditInvoice,
                    canPayInvoice = canPayInvoice,
                    isBusy = isBusy,
                    onEditInvoiceClick = onOpenEditInvoiceDialog,
                    onPayInvoiceClick = onOpenPaymentDialog
                )
            }
        }

        // --- QUOTATION HISTORY ---
        item {
            Text("Quotation History (${quotations.size})", style = MaterialTheme.typography.titleMedium)
        }
        if (quotations.isEmpty()) {
            item {
                Text(
                    "No quotations submitted yet. Technician will inspect the device and provide an itemized quote.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val hasApprovedQuote = quotations.any {
                QuotationStatus.fromRaw(it.approvalStatus) == QuotationStatus.APPROVED
            }
            val jobAlreadyApproved = currentStatus in listOf(
                JobStatus.APPROVED,
                JobStatus.IN_PROGRESS,
                JobStatus.AWAITING_PARTS,
                JobStatus.COMPLETED,
                JobStatus.CUSTOMER_CONFIRMED,
                JobStatus.CLOSED
            )
            items(quotations, key = { it.id }) { q ->
                val qStatus = QuotationStatus.fromRaw(q.approvalStatus)
                val effectiveStatus = if (
                    qStatus == QuotationStatus.PENDING && (hasApprovedQuote || jobAlreadyApproved)
                ) {
                    QuotationStatus.SUPERSEDED
                } else {
                    qStatus
                }
                val tone = when (effectiveStatus) {
                    QuotationStatus.APPROVED -> BadgeTone.SUCCESS
                    QuotationStatus.REJECTED -> BadgeTone.DANGER
                    QuotationStatus.PENDING -> BadgeTone.WARNING
                    QuotationStatus.SUPERSEDED -> BadgeTone.INFO
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Quotation v${q.version}", style = MaterialTheme.typography.titleSmall)
                            GenericStatusBadge(effectiveStatus.label, tone)
                        }
                        Text(
                            "Total: ${CurrencyFormatter.formatCentavos(q.totalCentavos)} (Labor ${CurrencyFormatter.formatCentavos(q.laborCentavos)} + Parts ${CurrencyFormatter.formatCentavos(q.partsCentavos)} + Travel ${CurrencyFormatter.formatCentavos(q.travelCentavos)})",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono)
                        )
                        Text("ETA: ${q.estimatedCompletion}", style = MaterialTheme.typography.bodySmall)
                        if (q.notes.isNotBlank()) Text(q.notes, style = MaterialTheme.typography.bodySmall)
                        if (q.rejectionReason.isNotBlank()) {
                            Text("Rejection reason: ${q.rejectionReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Text(CurrencyFormatter.formatDate(q.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        if (isJobCustomer && workspaceMode == WorkspaceMode.CUSTOMER &&
                            effectiveStatus == QuotationStatus.PENDING &&
                            !hasApprovedQuote && !jobAlreadyApproved
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                                Button(
                                    onClick = { viewModel.respondToQuotation(job, q, approve = true) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).testTag("approve_quote_${q.id}")
                                ) {
                                    Text("Approve Quote")
                                }
                                OutlinedButton(
                                    onClick = { onRejectQuote(q) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).testTag("reject_quote_${q.id}")
                                ) {
                                    Text("Reject")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String, mono: Boolean = false, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = if (mono) MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono) else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun JobContactActionsCard(
    contactPhone: String,
    fullAddress: String,
    jobCode: String,
    customerName: String,
    technicianName: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("job_contact_actions_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Customer Contact Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Phone: $contactPhone",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        modifier = Modifier.testTag("job_contact_phone_text")
                    )
                    Text(
                        text = "Address: $fullAddress",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(
                        onClick = {
                            val ok = LocationHelper.dialPhoneNumber(context, contactPhone)
                            if (!ok) {
                                actionFeedback = "No phone dialer app available to call $contactPhone."
                            }
                        },
                        enabled = contactPhone.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("job_call_customer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "Call customer",
                            tint = WiFastEmerald
                        )
                    }
                    FilledTonalIconButton(
                        onClick = {
                            val sender = technicianName.ifBlank { "WiFast Repair Hub" }
                            val greeting = "Hi ${customerName.ifBlank { "Customer" }}, this is $sender regarding job $jobCode: "
                            val ok = LocationHelper.sendSmsToNumber(context, contactPhone, greeting)
                            if (!ok) {
                                actionFeedback = "No SMS messaging app available to text $contactPhone."
                            }
                        },
                        enabled = contactPhone.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("job_text_customer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sms,
                            contentDescription = "Text customer",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (actionFeedback != null) {
                Text(
                    text = actionFeedback ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun CustomerInvoiceCard(
    job: RepairJob,
    showCommissionBreakdown: Boolean,
    canEditInvoice: Boolean,
    canPayInvoice: Boolean,
    isBusy: Boolean,
    onEditInvoiceClick: () -> Unit,
    onPayInvoiceClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val balanceDueCentavos = (job.quotedTotalCentavos - job.paidAmountCentavos).coerceAtLeast(0L)
    val payStatus = PaymentStatus.fromRaw(job.paymentStatus)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_invoice_card")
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
                Column {
                    Text(
                        text = "Customer Invoice",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "#INV-${job.jobCode}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("invoice_code_badge")
                    )
                }
                GenericStatusBadge(
                    label = payStatus.label,
                    tone = when (payStatus) {
                        PaymentStatus.VERIFIED -> BadgeTone.SUCCESS
                        PaymentStatus.PAID -> BadgeTone.INFO
                        PaymentStatus.PARTIAL -> BadgeTone.WARNING
                        PaymentStatus.UNPAID -> BadgeTone.WARNING
                    }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            InfoLine("Labor Fee", CurrencyFormatter.formatCentavos(job.quotedLaborCentavos), mono = true)
            InfoLine("Base Parts Fee", CurrencyFormatter.formatCentavos(job.quotedPartsCentavos), mono = true)
            if (job.extraPartsCentavos > 0L || job.extraPartsDescription.isNotBlank()) {
                val extraLabel = if (job.extraPartsDescription.isNotBlank()) {
                    "Replacement Parts (${job.extraPartsDescription})"
                } else {
                    "Additional Replacement Parts"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_extra_parts_row"),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = extraLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "+${CurrencyFormatter.formatCentavos(job.extraPartsCentavos)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            InfoLine("Travel Fee", CurrencyFormatter.formatCentavos(job.quotedTravelCentavos), mono = true)
            if (job.quotedOtherCentavos > 0L) {
                InfoLine("Other Charges", CurrencyFormatter.formatCentavos(job.quotedOtherCentavos), mono = true)
            }
            if (job.discountCentavos > 0L) {
                val discLbl = if (job.discountReason.isNotBlank()) {
                    "Discount (${job.discountReason})"
                } else {
                    "Custom Discount"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_discount_row"),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = discLbl,
                        style = MaterialTheme.typography.bodySmall,
                        color = WiFastAmber,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "-${CurrencyFormatter.formatCentavos(job.discountCentavos)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        color = WiFastAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Total Amount to Pay",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = CurrencyFormatter.formatCentavos(job.quotedTotalCentavos),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("invoice_total_amount_text")
                )
            }

            InfoLine("Paid Amount", CurrencyFormatter.formatCentavos(job.paidAmountCentavos), mono = true)
            InfoLine(
                "Balance Due",
                CurrencyFormatter.formatCentavos(balanceDueCentavos),
                mono = true,
                bold = balanceDueCentavos > 0L
            )

            if (showCommissionBreakdown) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                InfoLine(
                    "WiFast Commission (${job.commissionRatePercent}% of labor)",
                    CurrencyFormatter.formatCentavos(job.commissionCentavos),
                    mono = true
                )
                InfoLine(
                    "Technician Net Payable",
                    CurrencyFormatter.formatCentavos(job.technicianEarningsCentavos),
                    mono = true,
                    bold = true
                )
            }

            if (canEditInvoice) {
                FilledTonalButton(
                    onClick = onEditInvoiceClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tech_edit_invoice_button")
                ) {
                    Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit Invoice / Add Replacement Parts")
                }
            }

            if (canPayInvoice) {
                Button(
                    onClick = onPayInvoiceClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("invoice_pay_now_button")
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pay Invoice (${CurrencyFormatter.formatCentavos(balanceDueCentavos)})")
                }
            }
        }
    }
}

@Composable
fun EditCustomerInvoiceDialog(
    job: RepairJob,
    commissionRatePercent: Long,
    onDismiss: () -> Unit,
    onSave: (
        laborCentavos: Long,
        basePartsCentavos: Long,
        extraPartsCentavos: Long,
        extraPartsDescription: String,
        travelCentavos: Long,
        otherCentavos: Long,
        notes: String
    ) -> Unit,
    defaultLaborCentavos: Long = 70_000L,
    onSaveWithDiscount: ((
        laborCentavos: Long,
        basePartsCentavos: Long,
        extraPartsCentavos: Long,
        extraPartsDescription: String,
        travelCentavos: Long,
        otherCentavos: Long,
        notes: String,
        discountCentavos: Long,
        discountReason: String
    ) -> Unit)? = null
) {
    val initialLaborCentavos = if (job.quotedLaborCentavos > 0L) {
        job.quotedLaborCentavos
    } else {
        defaultLaborCentavos.takeIf { it > 0L } ?: 70_000L
    }
    var laborInput by remember(job.id, initialLaborCentavos) {
        mutableStateOf(String.format(Locale.US, "%.2f", initialLaborCentavos / 100.0))
    }
    var basePartsInput by remember(job.id) {
        mutableStateOf(String.format(Locale.US, "%.2f", job.quotedPartsCentavos / 100.0))
    }
    var extraPartsDesc by remember(job.id) {
        mutableStateOf(job.extraPartsDescription)
    }
    var extraPartsInput by remember(job.id) {
        mutableStateOf(String.format(Locale.US, "%.2f", job.extraPartsCentavos / 100.0))
    }
    var travelInput by remember(job.id) {
        mutableStateOf(String.format(Locale.US, "%.2f", job.quotedTravelCentavos / 100.0))
    }
    var otherInput by remember(job.id) {
        mutableStateOf(String.format(Locale.US, "%.2f", job.quotedOtherCentavos / 100.0))
    }
    var discountInput by remember(job.id) {
        mutableStateOf(
            if (job.discountCentavos > 0L) String.format(Locale.US, "%.2f", job.discountCentavos / 100.0) else "0.00"
        )
    }
    var discountReason by remember(job.id) {
        mutableStateOf(job.discountReason)
    }
    var notes by remember(job.id) {
        mutableStateOf("")
    }

    val laborC = CommissionCalculator.parsePesosToCentavos(laborInput).coerceAtLeast(0L)
    val basePartsC = CommissionCalculator.parsePesosToCentavos(basePartsInput).coerceAtLeast(0L)
    val extraPartsC = CommissionCalculator.parsePesosToCentavos(extraPartsInput).coerceAtLeast(0L)
    val travelC = CommissionCalculator.parsePesosToCentavos(travelInput).coerceAtLeast(0L)
    val otherC = CommissionCalculator.parsePesosToCentavos(otherInput).coerceAtLeast(0L)
    val discountC = CommissionCalculator.parsePesosToCentavos(discountInput).coerceAtLeast(0L)
    val breakdown = CommissionCalculator.calculate(
        laborCentavos = laborC,
        partsCentavos = basePartsC + extraPartsC,
        travelCentavos = travelC,
        otherCentavos = otherC,
        commissionRatePercent = commissionRatePercent,
        discountCentavos = discountC
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("edit_invoice_dialog"),
        title = { Text("Edit Invoice (#INV-${job.jobCode})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Standard default labor is ${CurrencyFormatter.formatCentavos(defaultLaborCentavos.takeIf { it > 0L } ?: 70_000L)}. Add replacement parts or a custom discount if needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = laborInput,
                    onValueChange = { laborInput = it },
                    label = { Text("Labor Fee (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_labor_input")
                )
                OutlinedTextField(
                    value = basePartsInput,
                    onValueChange = { basePartsInput = it },
                    label = { Text("Base Parts Fee (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_base_parts_input")
                )
                OutlinedTextField(
                    value = extraPartsDesc,
                    onValueChange = { extraPartsDesc = it },
                    label = { Text("Additional Replacement Part(s)") },
                    placeholder = { Text("e.g., 12V Power Supply + Coinslot Harness") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_extra_parts_desc_input")
                )
                OutlinedTextField(
                    value = extraPartsInput,
                    onValueChange = { extraPartsInput = it },
                    label = { Text("Additional Parts Amount (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_extra_parts_amount_input")
                )
                OutlinedTextField(
                    value = travelInput,
                    onValueChange = { travelInput = it },
                    label = { Text("Travel Fee (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = otherInput,
                    onValueChange = { otherInput = it },
                    label = { Text("Other Charges (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = discountInput,
                    onValueChange = { discountInput = it },
                    label = { Text("Custom Discount (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_discount_input")
                )
                OutlinedTextField(
                    value = discountReason,
                    onValueChange = { discountReason = it },
                    label = { Text("Discount Reason (Optional)") },
                    placeholder = { Text("e.g., Senior / Promo / Bundle Discount") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_discount_reason_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Invoice Update Note (Optional)") },
                    modifier = Modifier.fillMaxWidth().testTag("invoice_notes_input")
                )
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (breakdown.discountCentavos > 0L) {
                            Text(
                                "Discount Applied: -${CurrencyFormatter.formatCentavos(breakdown.discountCentavos)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = WiFastAmber
                            )
                        }
                        Text(
                            "New Amount to Pay: ${CurrencyFormatter.formatCentavos(breakdown.totalCustomerChargeCentavos)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                            modifier = Modifier.testTag("edit_invoice_preview_total")
                        )
                        Text(
                            "WiFast (${breakdown.commissionRatePercent}% labor only): -${CurrencyFormatter.formatCentavos(breakdown.commissionCentavos)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono)
                        )
                        Text(
                            "Tech Net Payable: ${CurrencyFormatter.formatCentavos(breakdown.technicianTotalPayableCentavos)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            color = WiFastEmerald
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onSaveWithDiscount != null) {
                        onSaveWithDiscount(
                            laborC,
                            basePartsC,
                            extraPartsC,
                            extraPartsDesc.trim(),
                            travelC,
                            otherC,
                            notes.trim(),
                            breakdown.discountCentavos,
                            discountReason.trim()
                        )
                    } else {
                        onSave(
                            laborC,
                            basePartsC,
                            extraPartsC,
                            extraPartsDesc.trim(),
                            travelC,
                            otherC,
                            notes.trim()
                        )
                    }
                },
                enabled = breakdown.totalCustomerChargeCentavos > 0L,
                modifier = Modifier.testTag("save_invoice_button")
            ) {
                Text("Save Invoice")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun JobPhotosGalleryTab(
    photos: List<RepairPhoto>,
    isBusy: Boolean,
    readOnlyMonitor: Boolean = false,
    onUploadPhoto: (PhotoStage, String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedStage by remember { mutableStateOf(PhotoStage.INSPECTION) }
    var caption by remember { mutableStateOf("") }
    var uploadError by remember { mutableStateOf<String?>(null) }
    var isCompressing by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!readOnlyMonitor) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Upload Repair Documentation Photo", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PhotoStage.entries.forEach { stage ->
                                FilterChip(
                                    selected = selectedStage == stage,
                                    onClick = { selectedStage = stage },
                                    label = { Text(stage.label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            label = { Text("Caption (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (isCompressing) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                "Preparing photo...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (uploadError != null) {
                            Text(uploadError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        PhotoSourcePickerButton(
                            label = if (isCompressing) "Processing Photo..." else "Take Photo / Choose Gallery (${selectedStage.label})",
                            onImageSelected = { uri ->
                                scope.launch {
                                    isCompressing = true
                                    val result = withContext(Dispatchers.IO) {
                                        ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                                    }
                                    isCompressing = false
                                    result
                                        .onSuccess { encoded ->
                                            uploadError = null
                                            onUploadPhoto(selectedStage, caption, encoded)
                                            caption = ""
                                        }
                                        .onFailure {
                                            uploadError = it.localizedMessage ?: "Failed to read selected photo."
                                        }
                                }
                            },
                            enabled = !isBusy && !isCompressing,
                            outlined = false,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "upload_job_photo_button"
                        )
                    }
                }
            }
        }

        if (photos.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No repair photos yet",
                    subtitle = "Upload customer problem, inspection, before/after repair, or receipt photos."
                )
            }
        } else {
            items(photos, key = { it.id }) { photo ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            GenericStatusBadge(PhotoStage.fromRaw(photo.stage).label, BadgeTone.INFO)
                            Text("${photo.uploaderName} • ${CurrencyFormatter.formatShortDate(photo.createdAt)}", style = MaterialTheme.typography.labelSmall)
                        }
                        Base64ImagePreview(
                            base64Data = photo.imageBase64,
                            contentDescription = photo.caption,
                            modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(12.dp))
                        )
                        if (photo.caption.isNotBlank()) {
                            Text(photo.caption, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubmitQuotationDialog(
    commissionRatePercent: Long,
    onDismiss: () -> Unit,
    onSubmit: (Long, Long, Long, Long, String, String) -> Unit,
    defaultLaborCentavos: Long = 70_000L,
    onSubmitWithDiscount: ((Long, Long, Long, Long, String, String, Long, String) -> Unit)? = null
) {
    val prefillLabor = defaultLaborCentavos.takeIf { it > 0L } ?: 70_000L
    var laborInput by remember(prefillLabor) {
        mutableStateOf(String.format(Locale.US, "%.2f", prefillLabor / 100.0))
    }
    var partsInput by remember { mutableStateOf("0") }
    var travelInput by remember { mutableStateOf("0") }
    var otherInput by remember { mutableStateOf("0") }
    var discountInput by remember { mutableStateOf("0.00") }
    var discountReason by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var eta by remember { mutableStateOf("Same day (2-4 hours)") }

    val laborC = CommissionCalculator.parsePesosToCentavos(laborInput).coerceAtLeast(0L)
    val partsC = CommissionCalculator.parsePesosToCentavos(partsInput).coerceAtLeast(0L)
    val travelC = CommissionCalculator.parsePesosToCentavos(travelInput).coerceAtLeast(0L)
    val otherC = CommissionCalculator.parsePesosToCentavos(otherInput).coerceAtLeast(0L)
    val discountC = CommissionCalculator.parsePesosToCentavos(discountInput).coerceAtLeast(0L)
    val breakdown = CommissionCalculator.calculate(
        laborCentavos = laborC,
        partsCentavos = partsC,
        travelCentavos = travelC,
        otherCentavos = otherC,
        commissionRatePercent = commissionRatePercent,
        discountCentavos = discountC
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit Quotation") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = laborInput,
                    onValueChange = { laborInput = it },
                    label = { Text("Labor Fee (PHP, Default ₱700) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quote_labor_input")
                )
                OutlinedTextField(
                    value = partsInput,
                    onValueChange = { partsInput = it },
                    label = { Text("Parts Fee (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quote_parts_input")
                )
                OutlinedTextField(
                    value = travelInput,
                    onValueChange = { travelInput = it },
                    label = { Text("Travel Fee (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = otherInput,
                    onValueChange = { otherInput = it },
                    label = { Text("Other Charges (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = discountInput,
                    onValueChange = { discountInput = it },
                    label = { Text("Custom Discount (PHP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quote_discount_input")
                )
                OutlinedTextField(
                    value = discountReason,
                    onValueChange = { discountReason = it },
                    label = { Text("Discount Reason (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quote_discount_reason_input")
                )
                OutlinedTextField(
                    value = eta,
                    onValueChange = { eta = it },
                    label = { Text("Estimated Completion *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Technician Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (breakdown.discountCentavos > 0L) {
                            Text(
                                "Discount: -${CurrencyFormatter.formatCentavos(breakdown.discountCentavos)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = WiFastAmber
                            )
                        }
                        Text(
                            "Customer Total: ${CurrencyFormatter.formatCentavos(breakdown.totalCustomerChargeCentavos)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono)
                        )
                        Text(
                            "WiFast (${breakdown.commissionRatePercent}% labor only): -${CurrencyFormatter.formatCentavos(breakdown.commissionCentavos)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono)
                        )
                        Text(
                            "Your Net Payable: ${CurrencyFormatter.formatCentavos(breakdown.technicianTotalPayableCentavos)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            color = WiFastEmerald
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onSubmitWithDiscount != null) {
                        onSubmitWithDiscount(
                            laborC, partsC, travelC, otherC, notes, eta,
                            breakdown.discountCentavos, discountReason.trim()
                        )
                    } else {
                        onSubmit(laborC, partsC, travelC, otherC, notes, eta)
                    }
                },
                enabled = breakdown.totalCustomerChargeCentavos > 0L && eta.isNotBlank(),
                modifier = Modifier.testTag("confirm_quote_submit")
            ) {
                Text("Submit")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecordPaymentDialog(
    defaultAmountCentavos: Long,
    paymentMethods: List<String>,
    gcashInfo: String,
    onDismiss: () -> Unit,
    onSubmit: (Long, String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var amountInput by remember { mutableStateOf(String.format(java.util.Locale.US, "%.2f", defaultAmountCentavos / 100.0)) }
    var method by remember { mutableStateOf(paymentMethods.firstOrNull() ?: "Cash") }
    var reference by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var receiptBase64 by remember { mutableStateOf("") }
    var receiptError by remember { mutableStateOf<String?>(null) }
    var isCompressingReceipt by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Repair Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Note: Payments remain Pending Verification until confirmed by an authorized WiFast administrator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    paymentMethods.forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
                if (method.equals("GCash", ignoreCase = true)) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            "GCash Transfer Info: $gcashInfo",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Amount Paid (PHP) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Reference / Receipt #") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isCompressingReceipt) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        "Compressing receipt image...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PhotoSourcePickerButton(
                    label = when {
                        isCompressingReceipt -> "Processing Receipt..."
                        receiptBase64.isNotBlank() -> "Receipt Photo Attached ✓ (Change)"
                        else -> "Attach Receipt Photo (Camera / Gallery)"
                    },
                    onImageSelected = { uri ->
                        scope.launch {
                            isCompressingReceipt = true
                            val result = withContext(Dispatchers.IO) {
                                ImageAttachmentUtils.compressImageUriToBase64(context, uri)
                            }
                            isCompressingReceipt = false
                            result
                                .onSuccess {
                                    receiptBase64 = it
                                    receiptError = null
                                }
                                .onFailure {
                                    receiptError = it.localizedMessage ?: "Failed to attach receipt photo. Try another image."
                                }
                        }
                    },
                    enabled = !isCompressingReceipt,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "attach_receipt_photo_button"
                )
                if (receiptBase64.isNotBlank()) {
                    Base64ImagePreview(
                        base64Data = receiptBase64,
                        contentDescription = "Payment receipt preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    TextButton(
                        onClick = { receiptBase64 = "" },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Remove Receipt")
                    }
                }
                if (receiptError != null) {
                    Text(receiptError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            val amountC = CommissionCalculator.parsePesosToCentavos(amountInput)
            Button(
                onClick = { onSubmit(amountC, method, reference, receiptBase64, notes) },
                enabled = amountC > 0L && !isCompressingReceipt,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_payment_button")
            ) {
                Text(if (isCompressingReceipt) "Wait..." else "Submit Payment")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun OpenDisputeDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open Repair Dispute") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Dispute Reason *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Detailed Explanation *") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(reason, details) },
                enabled = reason.trim().length >= 3 && details.trim().length >= 5
            ) {
                Text("Submit Dispute")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RejectQuotationDialog(
    version: Long,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reject Quotation v$version") },
        text = {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Reason / Revision Request *") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason) },
                enabled = reason.trim().isNotBlank()
            ) {
                Text("Send Revision Request")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun TechnicianWorkflowActionsCard(
    job: RepairJob,
    quotationsEmpty: Boolean,
    techNotesInput: String,
    onTechNotesChange: (String) -> Unit,
    isBusy: Boolean,
    onOpenQuoteDialog: () -> Unit,
    onOpenScheduleRemarksDialog: () -> Unit,
    onUpdateStatus: (JobStatus, String) -> Unit,
    onUpdateFieldTracking: ((FieldTrackingStatus, String) -> Unit)? = null
) {
    val currentStatus = JobStatus.fromRaw(job.status)
    val nextTechStatuses = WorkflowEngine.allowedNextStatusesForTechnician(currentStatus, job.paymentStatus)
    val paymentRecorded = WorkflowEngine.hasCustomerRecordedPayment(job.paymentStatus)
    val isTerminal = currentStatus in listOf(JobStatus.COMPLETED, JobStatus.CUSTOMER_CONFIRMED, JobStatus.CLOSED, JobStatus.CANCELLED)
    val currentTracking = FieldTrackingStatus.fromRaw(job.fieldTrackingStatus)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Technician Workflow Actions", style = MaterialTheme.typography.titleMedium)
            if (paymentRecorded && !isTerminal) {
                Surface(
                    color = WiFastEmeraldContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tech_payment_recorded_banner")
                ) {
                    Text(
                        text = "Customer recorded ${job.paymentStatus} payment (${CurrencyFormatter.formatCentavos(job.paidAmountCentavos)}). You can mark this repair Completed.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF065F46),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            if (!isTerminal && onUpdateFieldTracking != null) {
                Text(
                    text = "Live Arrival Notification (Push to Customer): ${currentTracking.label}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        FieldTrackingStatus.ON_THE_WAY to Icons.Filled.LocalShipping,
                        FieldTrackingStatus.NEAR_LOCATION to Icons.Filled.NearMe,
                        FieldTrackingStatus.ARRIVED to Icons.Filled.WhereToVote
                    ).forEach { (trackSt, icon) ->
                        val selected = currentTracking == trackSt
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val noteText = techNotesInput.ifBlank {
                                    "Technician status updated to ${trackSt.label}."
                                }
                                onUpdateFieldTracking(trackSt, noteText)
                            },
                            enabled = !isBusy,
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(trackSt.label) },
                            modifier = Modifier.testTag("tech_track_${trackSt.name}")
                        )
                    }
                }
            }
            OutlinedTextField(
                value = techNotesInput,
                onValueChange = onTechNotesChange,
                label = { Text("Progress / Diagnostic Notes") },
                modifier = Modifier.fillMaxWidth().testTag("tech_progress_notes_input")
            )
            if (currentStatus == JobStatus.INSPECTION || currentStatus == JobStatus.AWAITING_APPROVAL) {
                Button(
                    onClick = onOpenQuoteDialog,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("submit_quotation_button")
                ) {
                    Icon(Icons.Filled.RequestQuote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (quotationsEmpty) "Submit Quotation" else "Submit Revised Quotation")
                }
            }
            if (JobStatus.COMPLETED in nextTechStatuses) {
                Button(
                    onClick = {
                        onUpdateStatus(
                            JobStatus.COMPLETED,
                            techNotesInput.ifBlank { "Repair completed and recorded by technician." }
                        )
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = WiFastEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("tech_mark_completed_button")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Completed & Record Job")
                }
            }
            if (currentStatus in listOf(JobStatus.COMPLETED, JobStatus.CUSTOMER_CONFIRMED, JobStatus.CLOSED)) {
                FilledTonalButton(
                    onClick = {},
                    enabled = false,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        disabledContainerColor = WiFastEmeraldContainer,
                        disabledContentColor = Color(0xFF065F46)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tech_completed_recorded_button")
                ) {
                    Icon(Icons.Filled.Verified, contentDescription = "Completed and recorded", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (job.technicianEarningsCentavos > 0L) {
                            "Completed & Recorded • Net ${CurrencyFormatter.formatCentavos(job.technicianEarningsCentavos)}"
                        } else {
                            "Completed & Recorded"
                        }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                nextTechStatuses
                    .filter {
                        it != JobStatus.QUOTATION_SUBMITTED &&
                            it != JobStatus.AWAITING_APPROVAL &&
                            it != JobStatus.COMPLETED
                    }
                    .forEach { next ->
                        FilledTonalButton(
                            onClick = { onUpdateStatus(next, techNotesInput) },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("tech_transition_${next.name}")
                        ) {
                            Text("Mark ${next.label}")
                        }
                    }
            }
            if (!isTerminal) {
                OutlinedButton(
                    onClick = onOpenScheduleRemarksDialog,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tech_schedule_remarks_button")
                ) {
                    Icon(Icons.Filled.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Update Reschedule / Add Delay Remarks")
                }
            }
        }
    }
}

private val TECH_TIME_SLOTS = listOf(
    "Morning (9AM-12PM)",
    "Afternoon (1PM-5PM)",
    "Evening (5PM-8PM)",
    "Flexible"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScheduleAndRemarksDialog(
    job: RepairJob,
    onDismiss: () -> Unit,
    onSave: (JobScheduleStatus, Long, String, Boolean, String) -> Unit,
    willReturnToOpenOnRescheduleOrDelay: Boolean = false
) {
    val initialDate = remember(job.preferredDateMillis) {
        if (job.preferredDateMillis > 0L) job.preferredDateMillis else System.currentTimeMillis()
    }
    var selectedStatus by remember(job.scheduleStatus) {
        mutableStateOf(JobScheduleStatus.fromRaw(job.scheduleStatus))
    }
    var rescheduledByCustomer by remember(job.rescheduledByCustomer) {
        mutableStateOf(job.rescheduledByCustomer)
    }
    var selectedDateMillis by remember(initialDate) { mutableLongStateOf(initialDate) }
    var selectedSlot by remember(job.preferredSchedule) {
        mutableStateOf(
            TECH_TIME_SLOTS.firstOrNull { job.preferredSchedule.contains(it) } ?: TECH_TIME_SLOTS.first()
        )
    }
    var remarks by remember(job.scheduleRemarks) { mutableStateOf(job.scheduleRemarks) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedDateMillis = it }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("confirm_tech_reschedule_date_button")
                ) {
                    Text("Confirm Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val requiresRemarks = selectedStatus == JobScheduleStatus.DELAYED ||
        selectedStatus == JobScheduleStatus.RESCHEDULED ||
        rescheduledByCustomer
    val formattedSchedule = "${LocationHelper.formatBookingDateUtc(selectedDateMillis)} • $selectedSlot"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Schedule & Remarks") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Schedule Status",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    JobScheduleStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = {
                                selectedStatus = st
                                if (st == JobScheduleStatus.RESCHEDULED) {
                                    rescheduledByCustomer = true
                                }
                            },
                            label = { Text(st.label) },
                            modifier = Modifier.testTag("schedule_status_${st.name}")
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            rescheduledByCustomer = !rescheduledByCustomer
                            if (rescheduledByCustomer && selectedStatus == JobScheduleStatus.ON_SCHEDULE) {
                                selectedStatus = JobScheduleStatus.RESCHEDULED
                            }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Rescheduled by customer",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = rescheduledByCustomer,
                        onCheckedChange = { checked ->
                            rescheduledByCustomer = checked
                            if (checked && selectedStatus == JobScheduleStatus.ON_SCHEDULE) {
                                selectedStatus = JobScheduleStatus.RESCHEDULED
                            }
                        },
                        modifier = Modifier.testTag("rescheduled_by_customer_switch")
                    )
                }
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true }
                        .testTag("tech_reschedule_date_button")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Updated Date", style = MaterialTheme.typography.labelSmall)
                            Text(
                                LocationHelper.formatBookingDateUtc(selectedDateMillis),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text("Change", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TECH_TIME_SLOTS.forEach { slot ->
                        FilterChip(
                            selected = selectedSlot == slot,
                            onClick = { selectedSlot = slot },
                            label = { Text(slot) },
                            modifier = Modifier.testTag("tech_time_slot_$slot")
                        )
                    }
                }
                if (willReturnToOpenOnRescheduleOrDelay && requiresRemarks) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tech_reschedule_open_notice")
                    ) {
                        Text(
                            text = "Note: Marking this job order as Rescheduled or Delayed automatically returns it to the Open Jobs Board so another available technician can claim it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = {
                        Text(
                            if (requiresRemarks) "Delay / Reschedule Remarks *"
                            else "Technician Remarks (Optional)"
                        )
                    },
                    placeholder = {
                        Text("e.g., Customer requested tomorrow afternoon / heavy rain traffic delay")
                    },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tech_schedule_remarks_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        selectedStatus,
                        selectedDateMillis,
                        formattedSchedule,
                        rescheduledByCustomer,
                        remarks
                    )
                },
                enabled = !requiresRemarks || remarks.trim().isNotEmpty(),
                modifier = Modifier.testTag("save_schedule_remarks_button")
            ) {
                Text("Save Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

