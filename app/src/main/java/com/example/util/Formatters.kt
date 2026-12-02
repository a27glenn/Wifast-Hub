package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.model.CommissionEntry
import com.example.model.JobStatus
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
    fun allowedNextStatusesForTechnician(current: JobStatus): List<JobStatus> = when (current) {
        JobStatus.ACCEPTED -> listOf(JobStatus.INSPECTION)
        JobStatus.INSPECTION -> listOf(JobStatus.QUOTATION_SUBMITTED, JobStatus.AWAITING_APPROVAL)
        JobStatus.APPROVED -> listOf(JobStatus.IN_PROGRESS, JobStatus.AWAITING_PARTS, JobStatus.COMPLETED)
        JobStatus.AWAITING_PARTS -> listOf(JobStatus.IN_PROGRESS, JobStatus.COMPLETED)
        JobStatus.IN_PROGRESS -> listOf(JobStatus.AWAITING_PARTS, JobStatus.COMPLETED)
        else -> emptyList()
    }

    fun allowedNextStatusesForCustomer(current: JobStatus): List<JobStatus> = when (current) {
        JobStatus.PENDING, JobStatus.OPEN, JobStatus.ACCEPTED,
        JobStatus.INSPECTION, JobStatus.QUOTATION_SUBMITTED, JobStatus.AWAITING_APPROVAL ->
            listOf(JobStatus.CANCELLED)
        JobStatus.COMPLETED -> listOf(JobStatus.CUSTOMER_CONFIRMED, JobStatus.DISPUTED)
        JobStatus.IN_PROGRESS, JobStatus.CUSTOMER_CONFIRMED -> listOf(JobStatus.DISPUTED)
        else -> emptyList()
    }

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

