package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.model.AppNotification
import com.example.model.Branch
import com.example.model.CommissionEntry
import com.example.model.Department
import com.example.model.JobScheduleStatus
import com.example.model.JobStatus
import com.example.model.ManagerRecord
import com.example.model.PaymentStatus
import com.example.model.ProductOrder
import com.example.model.RepairJob
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = try { FirebaseAuth.getInstance() } catch (_: Exception) { null }
    val currentUser = auth?.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

data class CommissionBreakdown(
    val laborCentavos: Long,
    val partsCentavos: Long,
    val travelCentavos: Long,
    val otherCentavos: Long,
    val discountCentavos: Long = 0L,
    val totalCustomerChargeCentavos: Long,
    val commissionRatePercent: Long,
    val commissionCentavos: Long,
    val technicianLaborEarningsCentavos: Long,
    val technicianTotalPayableCentavos: Long
)

object CommissionCalculator {
    /**
     * WiFast commission applies strictly to the labor fee only.
     * Parts, travel, and other expenses are excluded from commission.
     */
    fun calculate(
        laborCentavos: Long,
        partsCentavos: Long,
        travelCentavos: Long,
        otherCentavos: Long,
        commissionRatePercent: Long = 20L,
        discountCentavos: Long = 0L
    ): CommissionBreakdown {
        val safeLabor = laborCentavos.coerceAtLeast(0L)
        val safeParts = partsCentavos.coerceAtLeast(0L)
        val safeTravel = travelCentavos.coerceAtLeast(0L)
        val safeOther = otherCentavos.coerceAtLeast(0L)
        val safeRate = commissionRatePercent.coerceIn(0L, 50L)

        val grossCharge = safeLabor + safeParts + safeTravel + safeOther
        val appliedDiscount = discountCentavos.coerceIn(0L, grossCharge)
        val totalCharge = (grossCharge - appliedDiscount).coerceAtLeast(0L)
        val commission = (safeLabor * safeRate) / 100L
        val techLaborEarnings = safeLabor - commission
        val techTotal = (totalCharge - commission).coerceAtLeast(0L)

        return CommissionBreakdown(
            laborCentavos = safeLabor,
            partsCentavos = safeParts,
            travelCentavos = safeTravel,
            otherCentavos = safeOther,
            discountCentavos = appliedDiscount,
            totalCustomerChargeCentavos = totalCharge,
            commissionRatePercent = safeRate,
            commissionCentavos = commission,
            technicianLaborEarningsCentavos = techLaborEarnings,
            technicianTotalPayableCentavos = techTotal
        )
    }

    fun parsePesosToCentavos(input: String): Long {
        val cleaned = input.trim().replace(",", "").replace("₱", "")
        if (cleaned.isEmpty()) return 0L
        val value = cleaned.toDoubleOrNull() ?: return -1L
        if (value < 0.0) return -1L
        return (value * 100.0).roundToInt().toLong()
    }
}

object DeliveryFeeCalculator {
    fun calculateFeeCentavos(
        distanceKm: Long,
        baseFeeCentavos: Long,
        perKmFeeCentavos: Long
    ): Long {
        val safeKm = distanceKm.coerceAtLeast(0L)
        val safeBase = baseFeeCentavos.coerceAtLeast(0L)
        val safePerKm = perKmFeeCentavos.coerceAtLeast(0L)
        return if (safeKm == 0L && safeBase == 0L) 0L else safeBase + (safeKm * safePerKm)
    }

    fun calculateOrderTotalCentavos(
        unitPriceCentavos: Long,
        quantity: Long,
        deliveryFeeCentavos: Long,
        discountCentavos: Long
    ): Long {
        val subtotal = unitPriceCentavos.coerceAtLeast(0L) * quantity.coerceAtLeast(1L)
        val gross = subtotal + deliveryFeeCentavos.coerceAtLeast(0L)
        val safeDiscount = discountCentavos.coerceIn(0L, gross)
        return (gross - safeDiscount).coerceAtLeast(0L)
    }
}

object WorkflowEngine {
    fun hasCustomerRecordedPayment(paymentStatus: String): Boolean =
        paymentStatus.trim().uppercase() in listOf(
            PaymentStatus.PARTIAL.name,
            PaymentStatus.PAID.name,
            PaymentStatus.VERIFIED.name
        )

    fun canAdminApproveJob(job: RepairJob): Boolean {
        val status = JobStatus.fromRaw(job.status)
        if (status in listOf(JobStatus.COMPLETED, JobStatus.CUSTOMER_CONFIRMED, JobStatus.CLOSED, JobStatus.CANCELLED)) {
            return false
        }
        return status != JobStatus.APPROVED || job.managerApprovalStatus.equals("PENDING", ignoreCase = true)
    }

    fun allowedNextStatusesForTechnician(
        current: JobStatus,
        paymentStatus: String = PaymentStatus.UNPAID.name
    ): List<JobStatus> {
        val base = when (current) {
            JobStatus.ACCEPTED -> listOf(JobStatus.INSPECTION)
            JobStatus.INSPECTION -> listOf(
                JobStatus.QUOTATION_SUBMITTED,
                JobStatus.AWAITING_APPROVAL,
                JobStatus.COMPLETED
            )
            JobStatus.QUOTATION_SUBMITTED -> listOf(JobStatus.COMPLETED)
            JobStatus.AWAITING_APPROVAL -> listOf(JobStatus.COMPLETED)
            JobStatus.APPROVED -> listOf(JobStatus.IN_PROGRESS, JobStatus.AWAITING_PARTS, JobStatus.COMPLETED)
            JobStatus.AWAITING_PARTS -> listOf(JobStatus.IN_PROGRESS, JobStatus.COMPLETED)
            JobStatus.IN_PROGRESS -> listOf(JobStatus.AWAITING_PARTS, JobStatus.COMPLETED)
            else -> emptyList()
        }
        val canCompleteOnPayment = hasCustomerRecordedPayment(paymentStatus) && current in listOf(
            JobStatus.ACCEPTED,
            JobStatus.INSPECTION,
            JobStatus.QUOTATION_SUBMITTED,
            JobStatus.AWAITING_APPROVAL,
            JobStatus.APPROVED,
            JobStatus.AWAITING_PARTS,
            JobStatus.IN_PROGRESS,
            JobStatus.DISPUTED
        )
        return if (canCompleteOnPayment && JobStatus.COMPLETED !in base) {
            base + JobStatus.COMPLETED
        } else {
            base
        }
    }

    fun allowedNextStatusesForCustomer(current: JobStatus): List<JobStatus> = when (current) {
        JobStatus.PENDING, JobStatus.OPEN, JobStatus.ACCEPTED,
        JobStatus.INSPECTION, JobStatus.QUOTATION_SUBMITTED, JobStatus.AWAITING_APPROVAL ->
            listOf(JobStatus.CANCELLED)
        JobStatus.COMPLETED -> listOf(JobStatus.CUSTOMER_CONFIRMED, JobStatus.DISPUTED)
        JobStatus.IN_PROGRESS, JobStatus.CUSTOMER_CONFIRMED -> listOf(JobStatus.DISPUTED)
        else -> emptyList()
    }

    fun shouldReturnJobToOpenOnScheduleChange(
        isTechnicianActor: Boolean,
        scheduleStatus: JobScheduleStatus,
        rescheduledByCustomer: Boolean = false
    ): Boolean = isTechnicianActor && (
        scheduleStatus == JobScheduleStatus.RESCHEDULED ||
            scheduleStatus == JobScheduleStatus.DELAYED ||
            rescheduledByCustomer
    )

    fun allowedNextStatusesForAdmin(current: JobStatus): List<JobStatus> =
        JobStatus.entries.filter { it != current }
}

object CurrencyFormatter {
    private val phpLocale = Locale.Builder().setLanguage("en").setRegion("PH").build()

    fun formatCentavos(centavos: Long): String {
        val pesos = centavos / 100.0
        val formatter = NumberFormat.getNumberInstance(phpLocale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return "₱${formatter.format(pesos)}"
    }

    fun formatDate(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        val sdf = SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.US)
        return sdf.format(date)
    }

    fun formatShortDate(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.US)
        return sdf.format(date)
    }
}

object ImageAttachmentUtils {
    private const val MAX_ENCODED_CHARS = 175_000
    private val DIMENSION_STEPS = intArrayOf(960, 720, 540, 400)
    private val QUALITY_STEPS = intArrayOf(78, 66, 54, 42, 30, 20)

    private fun calculateInSampleSize(width: Int, height: Int, reqMaxSide: Int): Int {
        var inSampleSize = 1
        var curMax = max(width, height)
        while (curMax / (inSampleSize * 2) >= reqMaxSide) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun compressImageUriToBase64(context: Context, uri: Uri): Result<String> = runCatching {
        val resolver = context.contentResolver
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to read selected image.")
        if (rawBytes.size > 15 * 1024 * 1024) {
            error("Selected file exceeds 15 MB limit.")
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            error("Unsupported or corrupted image file. Please select a JPEG, PNG, or WEBP photo.")
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 1080)
        }
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: error("Unsupported or corrupted image file. Please select a JPEG, PNG, or WEBP photo.")

        var bestEncoded: String? = null
        try {
            outer@ for (targetMaxSide in DIMENSION_STEPS) {
                val maxSide = max(bitmap.width, bitmap.height)
                val scaled = if (maxSide > targetMaxSide) {
                    val scale = targetMaxSide.toFloat() / maxSide.toFloat()
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                        (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    bitmap
                }

                // Flatten alpha onto white background so PNG receipts render cleanly as JPEG
                val rgbBitmap = if (scaled.hasAlpha()) {
                    Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888).also { canvasBmp ->
                        val canvas = android.graphics.Canvas(canvasBmp)
                        canvas.drawColor(android.graphics.Color.WHITE)
                        canvas.drawBitmap(scaled, 0f, 0f, null)
                    }
                } else {
                    scaled
                }

                try {
                    for (quality in QUALITY_STEPS) {
                        val out = ByteArrayOutputStream()
                        rgbBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        val candidate = "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        if (candidate.length <= MAX_ENCODED_CHARS) {
                            bestEncoded = candidate
                            break@outer
                        }
                    }
                } finally {
                    if (rgbBitmap !== scaled) rgbBitmap.recycle()
                    if (scaled !== bitmap) scaled.recycle()
                }
            }
        } finally {
            bitmap.recycle()
        }

        bestEncoded ?: error("Compressed image is still too large. Please crop or pick a smaller screenshot.")
    }

    fun decodeBase64ToBitmap(dataUriOrBase64: String): Bitmap? {
        if (dataUriOrBase64.isBlank()) return null
        return try {
            val pureBase64 = dataUriOrBase64.substringAfter("base64,", dataUriOrBase64)
            val bytes = Base64.decode(pureBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}

object CsvReportGenerator {
    fun generateRepairsAndCommissionCsv(
        jobs: List<RepairJob>,
        ledger: List<CommissionEntry>
    ): String {
        val ledgerByJob = ledger.associateBy { it.jobId }
        val sb = StringBuilder()
        sb.appendLine("JobCode,Category,Status,Customer,Technician,LaborPHP,PartsPHP,TravelPHP,OtherPHP,TotalPHP,CommissionRatePct,WiFastCommissionPHP,TechEarningsPHP,PaymentStatus,SettlementStatus,CreatedAt")
        for (job in jobs) {
            val entry = ledgerByJob[job.id]
            val labor = (entry?.laborCentavos ?: job.quotedLaborCentavos) / 100.0
            val parts = (entry?.partsCentavos ?: job.quotedPartsCentavos) / 100.0
            val travel = (entry?.travelCentavos ?: job.quotedTravelCentavos) / 100.0
            val other = (entry?.otherCentavos ?: job.quotedOtherCentavos) / 100.0
            val total = (entry?.totalCustomerChargeCentavos ?: job.quotedTotalCentavos) / 100.0
            val rate = entry?.commissionRatePercent ?: job.commissionRatePercent
            val comm = (entry?.commissionCentavos ?: job.commissionCentavos) / 100.0
            val techEarn = (entry?.technicianTotalPayableCentavos ?: job.technicianEarningsCentavos) / 100.0
            val settlement = entry?.settlementStatus ?: "N/A"
            val date = CurrencyFormatter.formatShortDate(job.createdAt).replace(",", "")
            sb.appendLine(
                listOf(
                    escapeCsv(job.jobCode),
                    escapeCsv(job.category),
                    escapeCsv(job.status),
                    escapeCsv(job.customerName),
                    escapeCsv(job.technicianName.ifBlank { "Unassigned" }),
                    String.format(Locale.US, "%.2f", labor),
                    String.format(Locale.US, "%.2f", parts),
                    String.format(Locale.US, "%.2f", travel),
                    String.format(Locale.US, "%.2f", other),
                    String.format(Locale.US, "%.2f", total),
                    rate.toString(),
                    String.format(Locale.US, "%.2f", comm),
                    String.format(Locale.US, "%.2f", techEarn),
                    escapeCsv(job.paymentStatus),
                    escapeCsv(settlement),
                    escapeCsv(date)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}

enum class RevenuePeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

data class RevenueBucket(
    val label: String,
    val repairCentavos: Long,
    val deliveryCentavos: Long,
    val completedRepairCount: Int,
    val deliveredOrderCount: Int
) {
    val totalCentavos: Long
        get() = repairCentavos + deliveryCentavos
}

data class RevenueSummary(
    val period: RevenuePeriod,
    val buckets: List<RevenueBucket>,
    val totalRepairCentavos: Long,
    val totalDeliveryCentavos: Long,
    val totalCompletedRepairs: Int,
    val totalDeliveredOrders: Int
) {
    val grandTotalCentavos: Long
        get() = totalRepairCentavos + totalDeliveryCentavos
}

object RevenueAnalyticsHelper {
    private val COMPLETED_REPAIR_STATUSES = setOf("COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED")

    fun buildSummary(
        jobs: List<RepairJob>,
        orders: List<com.example.model.ProductOrder>,
        period: RevenuePeriod,
        nowMillis: Long = System.currentTimeMillis()
    ): RevenueSummary {
        val completedJobs = jobs.filter { it.status in COMPLETED_REPAIR_STATUSES }
        val deliveredOrders = orders.filter { it.status == com.example.model.ProductOrderStatus.DELIVERED.name }

        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = nowMillis
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)

        data class Window(val label: String, val startMs: Long, val endMs: Long)

        val windows: List<Window> = when (period) {
            RevenuePeriod.DAILY -> {
                val fmt = SimpleDateFormat("MMM d", Locale.US)
                (6 downTo 0).map { offset ->
                    val startCal = (cal.clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.DAY_OF_YEAR, -offset)
                    }
                    val endCal = (startCal.clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.DAY_OF_YEAR, 1)
                    }
                    val lbl = if (offset == 0) "Today" else fmt.format(startCal.time)
                    Window(lbl, startCal.timeInMillis, endCal.timeInMillis)
                }
            }
            RevenuePeriod.WEEKLY -> {
                val fmt = SimpleDateFormat("M/d", Locale.US)
                (3 downTo 0).map { weekOffset ->
                    val endCal = (cal.clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.DAY_OF_YEAR, 1 - weekOffset * 7)
                    }
                    val startCal = (endCal.clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.DAY_OF_YEAR, -7)
                    }
                    Window("${fmt.format(startCal.time)}+", startCal.timeInMillis, endCal.timeInMillis)
                }
            }
            RevenuePeriod.MONTHLY -> {
                val fmt = SimpleDateFormat("MMM", Locale.US)
                cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
                (5 downTo 0).map { monthOffset ->
                    val startCal = (cal.clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.MONTH, -monthOffset)
                    }
                    val endCal = (startCal.clone() as java.util.Calendar).apply {
                        add(java.util.Calendar.MONTH, 1)
                    }
                    Window(fmt.format(startCal.time), startCal.timeInMillis, endCal.timeInMillis)
                }
            }
        }

        val buckets = windows.map { window ->
            val matchingJobs = completedJobs.filter { job ->
                val ts = (job.updatedAt ?: job.createdAt)?.toDate()?.time ?: nowMillis
                ts in window.startMs until window.endMs
            }
            val matchingOrders = deliveredOrders.filter { order ->
                val ts = (order.deliveredAt ?: order.updatedAt ?: order.createdAt)?.toDate()?.time ?: nowMillis
                ts in window.startMs until window.endMs
            }
            RevenueBucket(
                label = window.label,
                repairCentavos = matchingJobs.sumOf { it.quotedTotalCentavos.coerceAtLeast(0L) },
                deliveryCentavos = matchingOrders.sumOf { it.totalCentavos.coerceAtLeast(0L) },
                completedRepairCount = matchingJobs.size,
                deliveredOrderCount = matchingOrders.size
            )
        }

        return RevenueSummary(
            period = period,
            buckets = buckets,
            totalRepairCentavos = buckets.sumOf { it.repairCentavos },
            totalDeliveryCentavos = buckets.sumOf { it.deliveryCentavos },
            totalCompletedRepairs = buckets.sumOf { it.completedRepairCount },
            totalDeliveredOrders = buckets.sumOf { it.deliveredOrderCount }
        )
    }
}

data class DepartmentResolution(
    val departmentId: String = "",
    val department: Department? = null,
    val branchId: String = "",
    val matchedBy: String = ""
)

object CityDepartmentRouter {
    private val GEO_STOPWORDS = setOf(
        "city", "municipality", "province", "brgy", "barangay",
        "st", "street", "road", "rd", "ave", "avenue", "ph",
        "philippines", "branch", "department", "dept", "ops", "operations", "hub"
    )

    fun normalizeGeoToken(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun significantTokens(raw: String): Set<String> =
        normalizeGeoToken(raw)
            .split(" ")
            .map { it.trim() }
            .filter { it.length >= 3 && it !in GEO_STOPWORDS }
            .toSet()

    private fun scoreAreaMatch(candidateArea: String, customerGeoTexts: List<String>): Int {
        val normCandidate = normalizeGeoToken(candidateArea)
        if (normCandidate.length < 3) return 0
        val candidateSig = significantTokens(candidateArea)
        var best = 0
        for (geo in customerGeoTexts) {
            val normGeo = normalizeGeoToken(geo)
            if (normGeo.isBlank()) continue
            if (normGeo == normCandidate) {
                best = max(best, 140)
            } else if (normGeo.contains(normCandidate) || normCandidate.contains(normGeo)) {
                best = max(best, 95)
            } else if (candidateSig.isNotEmpty()) {
                val geoSig = significantTokens(geo)
                val overlap = candidateSig.count { it in geoSig }
                if (overlap > 0) {
                    best = max(best, 45 * overlap)
                }
            }
        }
        return best
    }

    fun resolveDepartmentAndBranchForRepair(
        cityArea: String,
        fullAddress: String = "",
        category: String = "",
        departments: List<Department> = emptyList(),
        branches: List<Branch> = emptyList(),
        explicitDepartmentId: String = ""
    ): DepartmentResolution {
        val activeDepts = departments.filter { it.active }
        val activeBranches = branches.filter { it.active }
        val rawGeoTexts = mutableListOf(cityArea, fullAddress).filter { it.isNotBlank() }

        val matchedBranch = activeBranches
            .map { branch ->
                val branchAreas = listOf(branch.name, branch.cityArea) + branch.coverageAreas
                val score = branchAreas.maxOfOrNull { area -> scoreAreaMatch(area, rawGeoTexts) } ?: 0
                branch to score
            }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first

        val geoTexts = buildList {
            addAll(rawGeoTexts)
            if (matchedBranch != null) {
                if (matchedBranch.name.isNotBlank()) add(matchedBranch.name)
                if (matchedBranch.cityArea.isNotBlank()) add(matchedBranch.cityArea)
            }
        }

        val cleanExplicit = explicitDepartmentId.trim()
        if (cleanExplicit.isNotBlank()) {
            val explicitDept = activeDepts.firstOrNull { it.id == cleanExplicit }
                ?: departments.firstOrNull { it.id == cleanExplicit }
            return DepartmentResolution(
                departmentId = explicitDept?.id ?: cleanExplicit,
                department = explicitDept,
                branchId = matchedBranch?.id.orEmpty(),
                matchedBy = "EXPLICIT"
            )
        }

        if (activeDepts.isEmpty()) {
            return DepartmentResolution(
                departmentId = "",
                department = null,
                branchId = matchedBranch?.id.orEmpty(),
                matchedBy = if (matchedBranch != null) "BRANCH_ONLY" else "NONE"
            )
        }

        val normCategory = category.trim().lowercase()
        val scoredDepts = activeDepts.map { dept ->
            val areaCandidates = dept.serviceAreas + listOf(dept.name, dept.description)
            val areaScore = areaCandidates.maxOfOrNull { area -> scoreAreaMatch(area, geoTexts) } ?: 0
            val catScore = when {
                normCategory.isBlank() -> 0
                dept.serviceCategories.any { it.trim().equals(normCategory, ignoreCase = true) } -> 25
                dept.serviceCategories.any { it.trim().equals("all", ignoreCase = true) } -> 10
                else -> 0
            }
            Triple(dept, areaScore, areaScore + catScore)
        }

        val bestAreaDept = scoredDepts
            .filter { it.second > 0 }
            .maxByOrNull { it.third }
        if (bestAreaDept != null) {
            return DepartmentResolution(
                departmentId = bestAreaDept.first.id,
                department = bestAreaDept.first,
                branchId = matchedBranch?.id.orEmpty(),
                matchedBy = "CITY_OR_BRANCH"
            )
        }

        val bestCategoryDept = scoredDepts
            .filter { it.third > 0 }
            .maxByOrNull { it.third }
        if (bestCategoryDept != null) {
            return DepartmentResolution(
                departmentId = bestCategoryDept.first.id,
                department = bestCategoryDept.first,
                branchId = matchedBranch?.id.orEmpty(),
                matchedBy = "CATEGORY"
            )
        }

        return DepartmentResolution(
            departmentId = "",
            department = null,
            branchId = matchedBranch?.id.orEmpty(),
            matchedBy = "NONE"
        )
    }

    fun resolveManagerRecipientUids(
        departmentId: String = "",
        department: Department? = null,
        departments: List<Department> = emptyList(),
        managers: List<ManagerRecord> = emptyList(),
        excludeUid: String = ""
    ): List<String> {
        val opsManagers = managers.filter {
            it.isActive && !it.isPartnerManager && it.uid.isNotBlank() && it.uid != excludeUid
        }
        if (opsManagers.isEmpty()) return emptyList()

        val targetDept = department
            ?: departmentId.trim().takeIf { it.isNotBlank() }?.let { id ->
                departments.firstOrNull { it.id == id }
            }

        if (targetDept != null && targetDept.managerEmails.isNotEmpty()) {
            val targetEmails = targetDept.managerEmails
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toSet()
            val deptOpsUids = opsManagers
                .filter { it.email.trim().lowercase() in targetEmails }
                .map { it.uid }
                .distinct()
            if (deptOpsUids.isNotEmpty()) {
                return deptOpsUids.take(20)
            }
        }

        return opsManagers.map { it.uid }.distinct().take(20)
    }
}

object NotificationFilterHelper {
    private val CUSTOMER_HIDDEN_TYPES = setOf(
        "NEW_JOB_PENDING",
        "TECH_CLAIM_APPROVAL",
        "AFFILIATE_PAYOUT_REQUEST",
        "PARTNER_HIGH_RISK",
        "TECH_ASSIGNED",
        "JOB_CLAIM_DECLINED",
        "PRODUCT_DELIVERY_ASSIGNED",
        "PARTNER_COLLECTOR_PENDING",
        "PARTNER_COLLECTOR_APPROVED",
        "PARTNER_COLLECTOR_REJECTED"
    )

    private val PARTNER_MANAGER_HIDDEN_TYPES = setOf(
        "NEW_JOB_PENDING",
        "TECH_CLAIM_APPROVAL",
        "TECH_ASSIGNED",
        "JOB_CLAIM_DECLINED",
        "PRODUCT_DELIVERY_ASSIGNED"
    )

    private val TECHNICIAN_HIDDEN_TYPES = setOf(
        "NEW_JOB_PENDING",
        "TECH_CLAIM_APPROVAL",
        "AFFILIATE_PAYOUT_REQUEST",
        "PARTNER_HIGH_RISK",
        "PARTNER_COLLECTOR_PENDING",
        "PARTNER_COLLECTOR_APPROVED",
        "PARTNER_COLLECTOR_REJECTED"
    )

    private val PARTNER_COLLECTOR_ALLOWED_TYPES = setOf(
        "COLLECTION_SCHEDULED",
        "COLLECTION_REPORTED",
        "PARTNER_COLLECTION_SCHEDULED",
        "PARTNER_COLLECTION_REPORTED",
        "PARTNER_COLLECTOR_APPROVED",
        "PARTNER_COLLECTOR_REJECTED"
    )

    fun filterForWorkspace(
        notifications: List<AppNotification>,
        workspaceModeName: String,
        currentUserId: String,
        customerJobs: List<RepairJob> = emptyList(),
        allJobs: List<RepairJob> = emptyList(),
        customerOrders: List<ProductOrder> = emptyList(),
        allOrders: List<ProductOrder> = emptyList()
    ): List<AppNotification> {
        val mode = workspaceModeName.trim().uppercase()
        if (mode == "ADMIN") return notifications

        val knownOtherJobIds = allJobs
            .filter { it.customerId.isNotBlank() && it.customerId != currentUserId }
            .map { it.id }
            .toSet()
        val knownOtherOrderIds = allOrders
            .filter { it.customerId.isNotBlank() && it.customerId != currentUserId }
            .map { it.id }
            .toSet()

        return when (mode) {
            "CUSTOMER" -> notifications.filter { n ->
                if (n.type.trim().uppercase() in CUSTOMER_HIDDEN_TYPES) return@filter false
                val relId = n.relatedJobId.trim()
                if (relId.isNotBlank() && (relId in knownOtherJobIds || relId in knownOtherOrderIds)) {
                    return@filter false
                }
                true
            }
            "PARTNER_MANAGER" -> notifications.filter { n ->
                n.type.trim().uppercase() !in PARTNER_MANAGER_HIDDEN_TYPES
            }
            "PARTNER_COLLECTOR" -> notifications.filter { n ->
                n.type.trim().uppercase() in PARTNER_COLLECTOR_ALLOWED_TYPES
            }
            "TECHNICIAN" -> notifications.filter { n ->
                n.type.trim().uppercase() !in TECHNICIAN_HIDDEN_TYPES
            }
            else -> notifications
        }
    }
}

data class WorkflowFaqItem(
    val id: String,
    val question: String,
    val answer: String,
    val categoryTag: String = "Workflow"
)

object RoleWorkflowFaqs {
    val managerFaqs: List<WorkflowFaqItem> = listOf(
        WorkflowFaqItem(
            id = "mgr_open_claim_flow",
            question = "How does the Open for Techs → Technician Claim → Approve Claim flow work?",
            answer = "1) Review new Pending orders and tap 'Open to Techs' (or Assign Tech directly). 2) Verified technicians in that department request/claim the job from Available Jobs. 3) Tap 'Approve Claim' in Overview or Repairs to assign the technician and notify both technician and customer.",
            categoryTag = "Dispatch"
        ),
        WorkflowFaqItem(
            id = "mgr_city_dept_routing",
            question = "How are customer requests routed by City or Branch (e.g., Lapu-Lapu City)?",
            answer = "Set Service Cities / Branches on each Department (or create a matching Branch). When a customer enters a matching city or branch such as 'Lapu-Lapu City', WiFast automatically assigns the job to that Department and notifies only its assigned Operations Managers.",
            categoryTag = "Departments"
        ),
        WorkflowFaqItem(
            id = "mgr_edit_job_remarks",
            question = "How do I update Job Info, Schedule Status, or Remarks?",
            answer = "Tap 'Edit / Remarks' on any repair card in Repairs to open the pop-up editor. Ensure Device Model is filled, Problem Description is at least 5 characters, and City/Area is filled before saving.",
            categoryTag = "Editing"
        ),
        WorkflowFaqItem(
            id = "mgr_quote_and_complete",
            question = "What happens when a customer approves a quote or taps Mark Completed?",
            answer = "Approving a quotation advances the job to Approved and marks older pending revisions as Superseded. Technicians and Managers can also tap Mark Completed from Awaiting Approval or active states when on-site work finishes cleanly.",
            categoryTag = "Quotations"
        )
    )

    val partnerManagerFaqs: List<WorkflowFaqItem> = listOf(
        WorkflowFaqItem(
            id = "pmgr_scope",
            question = "What can a PisoWiFi Partner Manager manage?",
            answer = "PisoWiFi Partner Managers exclusively oversee PisoWiFi Business Partners, machine counts, share percentages, sales logs, liability thresholds, payouts, and Partner Departments without mixing repair or product orders.",
            categoryTag = "Partners"
        ),
        WorkflowFaqItem(
            id = "pmgr_revenue_chart",
            question = "How does the Revenue Performance Dashboard calculate totals?",
            answer = "The chart groups recorded PisoWiFi Sales Logs by month, comparing Gross Machine Sales against Partner Net Share Payouts and highlighting top-earning PisoWiFi partner sites.",
            categoryTag = "Analytics"
        ),
        WorkflowFaqItem(
            id = "pmgr_qr_risk",
            question = "How do Partner QR codes and High-Risk liability alerts work?",
            answer = "Each partner can generate a downloadable WFP QR tag per unit for technician maintenance booking. Whenever accumulated unpaid partner share reaches or exceeds the High-Risk threshold, a partner risk alert is raised.",
            categoryTag = "QR & Risk"
        )
    )

    val technicianFaqs: List<WorkflowFaqItem> = listOf(
        WorkflowFaqItem(
            id = "tech_claim_flow",
            question = "Why does accepting an Open Job show 'Awaiting Manager Approval'?",
            answer = "After you tap 'Accept Job (Notify Manager)', the controlling Department Manager or Admin must tap 'Approve Claim'. Once approved, the job moves to your 'My Jobs' tab immediately.",
            categoryTag = "Claims"
        ),
        WorkflowFaqItem(
            id = "tech_complete_awaiting",
            question = "Can I Mark Completed if customer quotation approval is still pending?",
            answer = "Yes. If field repairs are finished and recorded, WiFast allows you to tap 'Completed' or 'Completed & Record Job' even from Inspection or Awaiting Customer Approval.",
            categoryTag = "Completion"
        ),
        WorkflowFaqItem(
            id = "tech_field_tracking",
            question = "When should I use On the way / Near location / Arrived chips?",
            answer = "Tap the live arrival chips on your assigned job before traveling and upon reaching the site so the customer receives instant status notifications.",
            categoryTag = "Tracking"
        )
    )
}


