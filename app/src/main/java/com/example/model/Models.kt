package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val label: String) {
    CUSTOMER("Customer"),
    TECHNICIAN("Technician"),
    MANAGER("Manager"),
    CO_ADMIN("Co-Admin"),
    ADMIN("Administrator");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER
    }
}

enum class ManagerStatus(val label: String) {
    PENDING("Pending Approval"),
    ACTIVE("Active"),
    SUSPENDED("Suspended"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): ManagerStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class ManagerType(val label: String) {
    OPERATIONS("Operations Manager"),
    PISOWIFI_PARTNER("PisoWiFi Partner Manager");

    companion object {
        fun fromRaw(raw: String?): ManagerType =
            entries.firstOrNull { it.name == raw } ?: OPERATIONS
    }
}

enum class ServiceType(val label: String) {
    REPAIR_CATEGORY("Repair Category"),
    OTHER_SERVICE("Other Service");

    companion object {
        fun fromRaw(raw: String?): ServiceType =
            entries.firstOrNull { it.name == raw } ?: REPAIR_CATEGORY
    }
}

enum class TechApprovalStatus(val label: String) {
    PENDING("Pending Approval"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    SUSPENDED("Suspended");

    companion object {
        fun fromRaw(raw: String?): TechApprovalStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class JobStatus(val label: String, val stepOrder: Int) {
    PENDING("Pending", 1),
    OPEN("Open for Technician", 2),
    ACCEPTED("Accepted", 3),
    INSPECTION("Inspection", 4),
    QUOTATION_SUBMITTED("Quotation Submitted", 5),
    AWAITING_APPROVAL("Awaiting Customer Approval", 6),
    APPROVED("Approved", 7),
    IN_PROGRESS("In Progress", 8),
    AWAITING_PARTS("Awaiting Parts", 9),
    COMPLETED("Completed", 10),
    CUSTOMER_CONFIRMED("Customer Confirmed", 11),
    CLOSED("Closed", 12),
    CANCELLED("Cancelled", 13),
    DISPUTED("Disputed", 14);

    companion object {
        fun fromRaw(raw: String?): JobStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class JobScheduleStatus(val label: String) {
    ON_SCHEDULE("On Schedule"),
    RESCHEDULED("Rescheduled"),
    DELAYED("Delayed");

    companion object {
        fun fromRaw(raw: String?): JobScheduleStatus =
            entries.firstOrNull { it.name == raw } ?: ON_SCHEDULE
    }
}

enum class FieldTrackingStatus(val label: String) {
    NONE("Scheduled"),
    ON_THE_WAY("On the way"),
    NEAR_LOCATION("Near location"),
    ARRIVED("Arrived");

    companion object {
        fun fromRaw(raw: String?): FieldTrackingStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class QuotationStatus(val label: String) {
    PENDING("Pending Approval"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    SUPERSEDED("Superseded");

    companion object {
        fun fromRaw(raw: String?): QuotationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class PaymentStatus(val label: String) {
    UNPAID("Unpaid"),
    PARTIAL("Partially Paid"),
    PAID("Paid (Pending Verification)"),
    VERIFIED("Payment Verified");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

enum class PaymentVerificationStatus(val label: String) {
    PENDING_VERIFICATION("Pending Verification"),
    VERIFIED("Verified"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): PaymentVerificationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_VERIFICATION
    }
}

enum class SettlementStatus(val label: String) {
    UNSETTLED("Unsettled"),
    SETTLED("Settled"),
    PAID_OUT("Paid Out");

    companion object {
        fun fromRaw(raw: String?): SettlementStatus =
            entries.firstOrNull { it.name == raw } ?: UNSETTLED
    }
}

enum class PayoutStatus(val label: String) {
    PENDING("Pending Approval"),
    APPROVED("Approved"),
    PAID("Paid"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): PayoutStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class PhotoStage(val label: String) {
    CUSTOMER_PROBLEM("Customer Problem"),
    INSPECTION("Inspection"),
    BEFORE_REPAIR("Before Repair"),
    DURING_REPAIR("During Repair"),
    AFTER_REPAIR("After Repair"),
    RECEIPT("Receipt");

    companion object {
        fun fromRaw(raw: String?): PhotoStage =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER_PROBLEM
    }
}

enum class DisputeStatus(val label: String) {
    OPEN("Open"),
    UNDER_REVIEW("Under Review"),
    RESOLVED("Resolved"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String?): DisputeStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

object RepairCategories {
    val ALL = listOf(
        "New Installation",
        "Pisowifi Repair",
        "Tubig Machine Repair",
        "Cellphone Repair",
        "Aircon Repair",
        "Electronics Repair",
        "Computer Repair",
        "Other"
    )

    private fun descriptionFor(name: String): String = when (name) {
        "New Installation" -> "Site survey, PisoWiFi/LAN cabling, router & equipment installation"
        "Pisowifi Repair" -> "Orange Pi, coinslot, captive portal, Mikrotik & WiFi AP repair"
        "Tubig Machine Repair" -> "Water vendo coinslot, pump motor, solenoid valve & control board repair"
        "Cellphone Repair" -> "Smartphone LCD/screen, battery, charging port & board-level repair"
        "Aircon Repair" -> "Split/window aircon cleaning, PCB, capacitor, leak & cooling service"
        "Electronics Repair" -> "CCTV, printers, inverters, power supplies & circuit board repair"
        "Computer Repair" -> "Desktop & laptop diagnostics, OS setup, SSD/RAM & hardware repair"
        "Other" -> "Custom diagnostics, on-site IT support & miscellaneous technical services"
        else -> "Standard WiFast repair service"
    }

    val DEFAULT_ITEMS: List<RepairCategoryItem> by lazy {
        ALL.mapIndexed { index, name ->
            RepairCategoryItem(
                id = "default_${index + 1}",
                name = name,
                description = descriptionFor(name),
                serviceType = if (name.equals("Other", ignoreCase = true)) {
                    ServiceType.OTHER_SERVICE.name
                } else {
                    ServiceType.REPAIR_CATEGORY.name
                },
                active = true,
                sortOrder = (index + 1).toLong()
            )
        }
    }

    fun normalizeEmailId(email: String): String =
        email.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_")

    fun normalizeCategoryId(name: String): String =
        "cat_" + name.trim().lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .ifBlank { "custom" }
            .take(60)
}

@Keep
@IgnoreExtraProperties
data class ManagerRecord(
    @DocumentId val id: String = "",
    val email: String = "",
    val displayName: String = "",
    val phone: String = "",
    val notes: String = "",
    val status: String = ManagerStatus.ACTIVE.name,
    val managerType: String = ManagerType.OPERATIONS.name,
    val uid: String = "",
    val photoBase64: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isActive: Boolean
        get() = status == ManagerStatus.ACTIVE.name

    val resolvedManagerType: ManagerType
        get() = ManagerType.fromRaw(managerType)

    val isPartnerManager: Boolean
        get() = resolvedManagerType == ManagerType.PISOWIFI_PARTNER

    val isOperationsManager: Boolean
        get() = !isPartnerManager
}

@Keep
@IgnoreExtraProperties
data class RepairCategoryItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val serviceType: String = ServiceType.REPAIR_CATEGORY.name,
    val active: Boolean = true,
    val sortOrder: Long = 0L,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformSettings(
    @DocumentId val id: String = "",
    val commissionRatePercent: Long = 20L,
    val paymentMethods: List<String> = listOf("Cash", "GCash", "Bank Transfer"),
    val requireCustomerQuotationApproval: Boolean = true,
    val gcashMerchantName: String = "WiFast Network Philippines",
    val gcashMerchantNumber: String = "",
    val facebookPageUrl: String = "https://www.facebook.com/WiFastRepairHub",
    val appInviteBaseUrl: String = AffiliateCodeHelper.APP_INVITE_BASE_URL,
    val productShareBaseUrl: String = AffiliateCodeHelper.PRODUCT_SHARE_BASE_URL,
    val deliveryBaseFeeCentavos: Long = 0L,
    val deliveryPerKmFeeCentavos: Long = 1500L,
    val defaultLaborCentavos: Long = 70000L,
    val defaultInstallationCentavos: Long = 150000L,
    val affiliateFlatCommissionCentavos: Long = 5000L,
    val affiliateRepairPercent: Long = 5L,
    val affiliateProductPercent: Long = 5L,
    val affiliateAppBonusCentavos: Long = 5000L,
    val notificationBeepEnabled: Boolean = true,
    val notificationBeepPreset: String = "CLASSIC_BEEP",
    val notificationBeepFreqHz: Long = 880L,
    val notificationBeepDurationMs: Long = 280L,
    val notificationBeepRepeat: Long = 1L,
    val notificationBeepVolume: Long = 80L,
    val adsenseEnabled: Boolean = false,
    val adsenseClientId: String = "",
    val adsenseSlotId: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val phone: String = "",
    val address: String = "",
    val city: String = "",
    val role: String = UserRole.CUSTOMER.name,
    val avatarUrl: String = "",
    val photoBase64: String = "",
    val accountNumber: String = "",
    val affiliateCode: String = "",
    val referredByCode: String = "",
    val referredByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object AccountNumberHelper {
    private val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

    fun generateForUid(uid: String): String {
        val clean = uid.trim()
        if (clean.isEmpty()) return "WFA-000000"
        var hash = 5381L
        for (ch in clean) {
            hash = ((hash shl 5) + hash + ch.code) and 0x7FFFFFFFL
        }
        val sb = StringBuilder("WFA-")
        var v = hash
        repeat(6) { idx ->
            val charIdx = ((v + clean[idx % clean.length].code) % ALPHABET.length).toInt()
            sb.append(ALPHABET[charIdx.coerceIn(0, ALPHABET.lastIndex)])
            v = (v / ALPHABET.length) + 17L * (idx + 1)
        }
        return sb.toString()
    }
}

@Keep
@IgnoreExtraProperties
data class TechnicianProfile(
    @DocumentId val id: String = "",
    val techId: String = "",
    val displayName: String = "",
    val serviceArea: String = "",
    val specialties: List<String> = emptyList(),
    val bio: String = "",
    val approvalStatus: String = TechApprovalStatus.PENDING.name,
    val ratingAvg: Double = 0.0,
    val ratingCount: Long = 0L,
    val completedJobsCount: Long = 0L,
    val lastReviewJobId: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String = "",
    val locationUpdatedAt: Timestamp? = null,
    val photoBase64: String = "",
    val phone: String = "",
    @get:PropertyName("isOnline")
    @PropertyName("isOnline")
    val isOnline: Boolean = false,
    val availabilityUpdatedAt: Timestamp? = null,
    val rewardPoints: Long = 0L,
    val rewardTier: String = "BRONZE",
    val rewardBadges: List<String> = emptyList(),
    val lastRewardJobId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isVerified: Boolean
        get() = approvalStatus == TechApprovalStatus.APPROVED.name

    fun matchesSpecialtyFilter(filter: String): Boolean {
        if (filter.isBlank() || filter.equals("All", ignoreCase = true)) return true
        val normalized = filter.trim().lowercase()
        val keywords = when (normalized) {
            "new installation" -> listOf("new installation", "installation", "setup", "lan", "cabling")
            "pisowifi repair", "pisowifi" -> listOf("pisowifi", "piso wifi", "coinslot", "orange pi", "router", "wifi")
            "tubig machine repair", "tubig machine", "tubig" -> listOf("tubig", "water", "vendo", "dispenser")
            "cellphone repair", "cellphone" -> listOf("cellphone", "phone", "smartphone", "mobile")
            "aircon repair", "aircon" -> listOf("aircon", "air con", "hvac", "cooling")
            "electronics repair", "electronics" -> listOf("electronics", "electronic", "cctv", "printer", "inverter")
            "computer repair", "computers", "computer" -> listOf("computer", "pc", "laptop", "networking")
            "other", "other technical services" -> listOf("other")
            else -> listOf(normalized)
        }
        return specialties.any { spec ->
            val lower = spec.lowercase()
            keywords.any { kw -> lower.contains(kw) }
        }
    }

    fun toVerifiedProfile(reviews: List<Review> = emptyList()): VerifiedTechnicianProfile {
        val loc = if (latitude != null && longitude != null) {
            TechnicianLocation(
                latitude = latitude,
                longitude = longitude,
                label = locationLabel.ifBlank { serviceArea },
                updatedAt = locationUpdatedAt,
                isGpsPin = true
            )
        } else null
        return VerifiedTechnicianProfile(
            profile = this,
            reviews = reviews,
            location = loc
        )
    }
}

@Keep
data class TechnicianLocation(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val label: String = "",
    val updatedAt: Timestamp? = null,
    val isGpsPin: Boolean = false
)

@Keep
data class VerifiedTechnicianProfile(
    val profile: TechnicianProfile,
    val reviews: List<Review> = emptyList(),
    val location: TechnicianLocation? = null
) {
    val techId: String get() = profile.techId
    val displayName: String get() = profile.displayName
    val serviceArea: String get() = profile.serviceArea
    val specialties: List<String> get() = profile.specialties
    val bio: String get() = profile.bio
    val ratingAvg: Double get() = profile.ratingAvg
    val ratingCount: Long get() = profile.ratingCount
    val completedJobsCount: Long get() = profile.completedJobsCount
    val phone: String get() = profile.phone
    val isOnline: Boolean get() = profile.isOnline
}

@Keep
@IgnoreExtraProperties
data class TechnicianVerification(
    @DocumentId val id: String = "",
    val techId: String = "",
    val phone: String = "",
    val address: String = "",
    val govIdType: String = "",
    val govIdNumber: String = "",
    val verificationDocBase64: String = "",
    val rejectionReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RepairJob(
    @DocumentId val id: String = "",
    val jobCode: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val category: String = "",
    val deviceModel: String = "",
    val problemDescription: String = "",
    val cityArea: String = "",
    val preferredSchedule: String = "",
    val preferredDateMillis: Long = 0L,
    val customerLatitude: Double? = null,
    val customerLongitude: Double? = null,
    val status: String = JobStatus.OPEN.name,
    val technicianId: String = "",
    val technicianName: String = "",
    val activeQuotationId: String = "",
    val quotedLaborCentavos: Long = 0L,
    val quotedPartsCentavos: Long = 0L,
    val extraPartsCentavos: Long = 0L,
    val extraPartsDescription: String = "",
    val quotedTravelCentavos: Long = 0L,
    val quotedOtherCentavos: Long = 0L,
    val discountCentavos: Long = 0L,
    val discountReason: String = "",
    val quotedTotalCentavos: Long = 0L,
    val paymentStatus: String = PaymentStatus.UNPAID.name,
    val paidAmountCentavos: Long = 0L,
    val commissionRatePercent: Long = 20L,
    val commissionCentavos: Long = 0L,
    val technicianEarningsCentavos: Long = 0L,
    val hasReview: Boolean = false,
    val memberUids: List<String> = emptyList(),
    val latestNotes: String = "",
    val fieldTrackingStatus: String = FieldTrackingStatus.NONE.name,
    val fieldTrackingNote: String = "",
    val fieldTrackingUpdatedAt: Timestamp? = null,
    val scheduleStatus: String = JobScheduleStatus.ON_SCHEDULE.name,
    val scheduleRemarks: String = "",
    val rescheduledByCustomer: Boolean = false,
    val requestedTechnicianId: String = "",
    val requestedTechnicianName: String = "",
    val managerApprovalStatus: String = "NONE",
    val assignedByManagerId: String = "",
    val createdByManagerId: String = "",
    val departmentId: String = "",
    val qrMachineCode: String = "",
    val warrantyDays: Long = 30L,
    val completedAtMillis: Long = 0L,
    val branchId: String = "",
    val referredByCode: String = "",
    val referredByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JobContact(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val customerId: String = "",
    val contactPhone: String = "",
    val fullAddress: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Quotation(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val customerId: String = "",
    val technicianId: String = "",
    val technicianName: String = "",
    val version: Long = 1L,
    val laborCentavos: Long = 0L,
    val partsCentavos: Long = 0L,
    val travelCentavos: Long = 0L,
    val otherCentavos: Long = 0L,
    val discountCentavos: Long = 0L,
    val discountReason: String = "",
    val totalCentavos: Long = 0L,
    val notes: String = "",
    val estimatedCompletion: String = "",
    val approvalStatus: String = QuotationStatus.PENDING.name,
    val rejectionReason: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = UserRole.CUSTOMER.name,
    val text: String = "",
    val attachmentBase64: String = "",
    val memberUids: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RepairPhoto(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val uploaderId: String = "",
    val uploaderName: String = "",
    val uploaderRole: String = UserRole.CUSTOMER.name,
    val stage: String = PhotoStage.CUSTOMER_PROBLEM.name,
    val caption: String = "",
    val imageBase64: String = "",
    val mimeType: String = "image/jpeg",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val jobCode: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val technicianId: String = "",
    val technicianName: String = "",
    val amountCentavos: Long = 0L,
    val method: String = "Cash",
    val referenceNumber: String = "",
    val receiptImageBase64: String = "",
    val verificationStatus: String = PaymentVerificationStatus.PENDING_VERIFICATION.name,
    val verifiedBy: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommissionEntry(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val jobCode: String = "",
    val customerId: String = "",
    val technicianId: String = "",
    val technicianName: String = "",
    val category: String = "",
    val laborCentavos: Long = 0L,
    val partsCentavos: Long = 0L,
    val travelCentavos: Long = 0L,
    val otherCentavos: Long = 0L,
    val discountCentavos: Long = 0L,
    val discountReason: String = "",
    val totalCustomerChargeCentavos: Long = 0L,
    val commissionRatePercent: Long = 20L,
    val commissionCentavos: Long = 0L,
    val technicianLaborEarningsCentavos: Long = 0L,
    val technicianTotalPayableCentavos: Long = 0L,
    val settlementStatus: String = SettlementStatus.UNSETTLED.name,
    val payoutRequestId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PayoutRequest(
    @DocumentId val id: String = "",
    val technicianId: String = "",
    val technicianName: String = "",
    val amountCentavos: Long = 0L,
    val method: String = "GCash",
    val accountDetails: String = "",
    val status: String = PayoutStatus.PENDING.name,
    val payoutReference: String = "",
    val adminNotes: String = "",
    val ledgerJobIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Review(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val jobCode: String = "",
    val orderId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val technicianId: String = "",
    val technicianName: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    val adminEditAuthorized: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Dispute(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val jobCode: String = "",
    val openedBy: String = "",
    val openedByName: String = "",
    val customerId: String = "",
    val technicianId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = DisputeStatus.OPEN.name,
    val resolutionNotes: String = "",
    val resolvedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = "UPDATE",
    val relatedJobId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorRole: String = UserRole.CUSTOMER.name,
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoAdminRecord(
    @DocumentId val id: String = "",
    val email: String = "",
    val displayName: String = "",
    val notes: String = "",
    val status: String = ManagerStatus.ACTIVE.name,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isActive: Boolean
        get() = status == ManagerStatus.ACTIVE.name
}

enum class ConversationChannelType {
    DIRECT,
    SUPPORT;

    companion object {
        fun fromRaw(raw: String?): ConversationChannelType =
            entries.firstOrNull { it.name == raw } ?: DIRECT
    }
}

@Keep
@IgnoreExtraProperties
data class DirectConversation(
    @DocumentId val id: String = "",
    val channelType: String = ConversationChannelType.DIRECT.name,
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantRoles: Map<String, String> = emptyMap(),
    val subject: String = "",
    val relatedJobId: String = "",
    val lastMessageText: String = "",
    val lastSenderId: String = "",
    val lastSenderName: String = "",
    val unreadBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = UserRole.CUSTOMER.name,
    val text: String = "",
    val attachmentBase64: String = "",
    val participantIds: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

object ProductCategories {
    val ALL = listOf(
        "PisoWiFi Kits",
        "Coinslots & Timers",
        "Routers & Networking",
        "Tubig Machine Parts",
        "Spare Parts",
        "Tools & Cables",
        "Accessories"
    )
}

@Keep
@IgnoreExtraProperties
data class ProductItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "",
    val description: String = "",
    val brandModel: String = "",
    val priceCentavos: Long = 0L,
    val stockCount: Long = 0L,
    val unitLabel: String = "piece",
    val imageBase64: String = "",
    val active: Boolean = true,
    val sellerId: String = "",
    val sellerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class ProductOrderStatus(val label: String) {
    PENDING("Pending"),
    CONFIRMED("Confirmed"),
    SHIPPED("On the Way"),
    NEAR_LOCATION("Near Location"),
    ARRIVED("Arrived"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): ProductOrderStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class ProductOrder(
    @DocumentId val id: String = "",
    val orderCode: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val contactPhone: String = "",
    val deliveryAddress: String = "",
    val cityArea: String = "",
    val productId: String = "",
    val productName: String = "",
    val productCategory: String = "",
    val unitPriceCentavos: Long = 0L,
    val quantity: Long = 1L,
    val distanceKm: Long = 0L,
    val deliveryFeeCentavos: Long = 0L,
    val discountCentavos: Long = 0L,
    val discountReason: String = "",
    val totalCentavos: Long = 0L,
    val paymentMethod: String = "Cash on Delivery",
    val paymentReference: String = "",
    val status: String = ProductOrderStatus.PENDING.name,
    val notes: String = "",
    val assignedTechnicianId: String = "",
    val assignedTechnicianName: String = "",
    val assignedByManagerId: String = "",
    val deliveryNotes: String = "",
    val deliveryStageUpdatedAt: Timestamp? = null,
    val deliveredAt: Timestamp? = null,
    val hasTechReview: Boolean = false,
    val techRating: Long = 0L,
    val techReviewComment: String = "",
    val referredByCode: String = "",
    val referredByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Department(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val serviceCategories: List<String> = emptyList(),
    val serviceAreas: List<String> = emptyList(),
    val managerEmails: List<String> = emptyList(),
    val managerNames: Map<String, String> = emptyMap(),
    val maxManagers: Long = 2L,
    val technicianIds: List<String> = emptyList(),
    val technicianNames: Map<String, String> = emptyMap(),
    val maxTechnicians: Long = 10L,
    val active: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class AffiliateReferralType(val label: String) {
    APP_DOWNLOAD("App Download"),
    PRODUCT_ORDER("Product Purchase"),
    REPAIR_JOB("Repair Booking");

    companion object {
        fun fromRaw(raw: String?): AffiliateReferralType =
            entries.firstOrNull { it.name == raw } ?: APP_DOWNLOAD
    }
}

enum class AffiliateReferralStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    PAID("Paid");

    companion object {
        fun fromRaw(raw: String?): AffiliateReferralStatus =
            entries.firstOrNull { it.name == raw } ?: APPROVED
    }
}

@Keep
@IgnoreExtraProperties
data class AffiliateProfile(
    @DocumentId val id: String = "",
    val code: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerRole: String = UserRole.CUSTOMER.name,
    val clickCount: Long = 0L,
    val signInCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AffiliateReferral(
    @DocumentId val id: String = "",
    val referrerUid: String = "",
    val referrerCode: String = "",
    val referrerName: String = "",
    val referrerRole: String = UserRole.CUSTOMER.name,
    val referredUid: String = "",
    val referredName: String = "",
    val referralType: String = AffiliateReferralType.APP_DOWNLOAD.name,
    val relatedEntityId: String = "",
    val relatedCode: String = "",
    val transactionAmountCentavos: Long = 0L,
    val commissionPercent: Long = 0L,
    val commissionCentavos: Long = 0L,
    val status: String = AffiliateReferralStatus.APPROVED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AffiliatePayoutRequest(
    @DocumentId val id: String = "",
    val affiliateUid: String = "",
    val affiliateCode: String = "",
    val affiliateName: String = "",
    val affiliateRole: String = UserRole.CUSTOMER.name,
    val amountCentavos: Long = 0L,
    val method: String = "GCash",
    val accountDetails: String = "",
    val status: String = PayoutStatus.PENDING.name,
    val payoutReference: String = "",
    val managerNotes: String = "",
    val processedBy: String = "",
    val referralIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserFcmToken(
    @DocumentId val id: String = "",
    val uid: String = "",
    val token: String = "",
    val platform: String = "ANDROID",
    val role: String = UserRole.CUSTOMER.name,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PushOutboxEvent(
    @DocumentId val id: String = "",
    val targetUid: String = "",
    val senderUid: String = "",
    val title: String = "",
    val body: String = "",
    val eventType: String = "",
    val relatedId: String = "",
    val status: String = "QUEUED",
    val channel: String = "FCM",
    @ServerTimestamp val createdAt: Timestamp? = null
)

object AffiliateCodeHelper {
    const val APP_INVITE_BASE_URL =
        "https://wifast-hub.web.app"
    const val PRODUCT_SHARE_BASE_URL =
        "https://wifast-hub.web.app/product"

    fun generateCodeForUid(uid: String): String {
        val cleaned = uid.filter { it.isLetterOrDigit() }.uppercase()
        val body = cleaned.take(8).ifBlank { "WIFAST" }.padEnd(6, '0')
        return "WF$body"
    }

    private val LEGACY_HOSTING_ORIGIN_REGEX =
        Regex("^https?://gen-lang-client-0101998663\\.(web\\.app|firebaseapp\\.com)(?=/|$|\\?|#)", RegexOption.IGNORE_CASE)

    fun normalizeBrowserUrl(rawUrl: String, fallback: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return fallback
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            else -> "https://$trimmed"
        }
        return LEGACY_HOSTING_ORIGIN_REGEX.replace(withScheme, APP_INVITE_BASE_URL)
    }

    fun buildInviteLink(
        code: String,
        targetType: AffiliateReferralType = AffiliateReferralType.APP_DOWNLOAD,
        customAppBaseUrl: String = APP_INVITE_BASE_URL,
        customProductBaseUrl: String = PRODUCT_SHARE_BASE_URL,
        productId: String = ""
    ): String {
        val appBase = normalizeBrowserUrl(customAppBaseUrl, APP_INVITE_BASE_URL).trimEnd('/')
        val productBase = normalizeBrowserUrl(customProductBaseUrl, PRODUCT_SHARE_BASE_URL).trimEnd('/')
        val normalized = extractCodeFromInput(code)
        if (normalized.isBlank()) {
            return if (targetType == AffiliateReferralType.PRODUCT_ORDER) productBase else appBase
        }
        val sepApp = if (appBase.contains("?")) "&" else "?"
        val sepProd = if (productBase.contains("?")) "&" else "?"
        return when (targetType) {
            AffiliateReferralType.APP_DOWNLOAD -> "$appBase${sepApp}ref=$normalized"
            AffiliateReferralType.PRODUCT_ORDER -> {
                if (productId.isNotBlank()) {
                    "$productBase${sepProd}id=${productId.trim()}&ref=$normalized&type=product"
                } else {
                    "$productBase${sepProd}ref=$normalized&type=product"
                }
            }
            AffiliateReferralType.REPAIR_JOB -> "$appBase${sepApp}ref=$normalized&type=repair"
        }
    }

    fun extractCodeFromInput(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return ""
        val afterRef = if (trimmed.contains("ref=", ignoreCase = true)) {
            val idx = trimmed.lowercase().indexOf("ref=")
            trimmed.substring(idx + 4)
                .substringBefore('&')
                .substringBefore('#')
                .trim()
        } else {
            trimmed
        }
        return afterRef.filter { it.isLetterOrDigit() }.uppercase().take(20)
    }

    fun computeCommissionCentavos(amountCentavos: Long, percent: Long): Long {
        if (amountCentavos <= 0L || percent <= 0L) return 0L
        return (amountCentavos * percent.coerceIn(0L, 50L)) / 100L
    }
}

enum class NotificationBeepPreset(
    val label: String,
    val defaultFreqHz: Long,
    val defaultDurationMs: Long,
    val defaultRepeat: Long
) {
    CLASSIC_BEEP("Classic Beep (880 Hz)", 880L, 280L, 1L),
    DOUBLE_ALERT("Dispatch Alert (1040 Hz)", 1040L, 240L, 1L),
    CHIME("Soft Chime (660 Hz)", 660L, 360L, 1L),
    URGENT_BUZZ("Urgent Siren Ping (1320 Hz)", 1320L, 260L, 1L),
    SOFT_PING("Gentle Ping (520 Hz)", 520L, 220L, 1L),
    CUSTOM("Custom Tone Settings", 880L, 280L, 1L);

    companion object {
        fun fromRaw(raw: String?): NotificationBeepPreset =
            entries.firstOrNull { it.name == raw?.uppercase() } ?: CLASSIC_BEEP
    }
}

enum class RepairProgressStage(val label: String, val stepIndex: Int) {
    PENDING("Pending", 0),
    ONGOING("Ongoing", 1),
    COMPLETED("Completed", 2),
    DISPUTED("Disputed", 1),
    CANCELLED("Cancelled", -1);

    companion object {
        fun resolve(job: RepairJob): RepairProgressStage {
            val status = JobStatus.fromRaw(job.status)
            val track = FieldTrackingStatus.fromRaw(job.fieldTrackingStatus)
            return when {
                status == JobStatus.CANCELLED -> CANCELLED
                status == JobStatus.DISPUTED -> DISPUTED
                status == JobStatus.COMPLETED || status == JobStatus.CUSTOMER_CONFIRMED || status == JobStatus.CLOSED -> COMPLETED
                status == JobStatus.ACCEPTED ||
                    status == JobStatus.INSPECTION ||
                    status == JobStatus.QUOTATION_SUBMITTED ||
                    status == JobStatus.AWAITING_APPROVAL ||
                    status == JobStatus.APPROVED ||
                    status == JobStatus.IN_PROGRESS ||
                    status == JobStatus.AWAITING_PARTS ||
                    track == FieldTrackingStatus.ON_THE_WAY ||
                    track == FieldTrackingStatus.NEAR_LOCATION ||
                    track == FieldTrackingStatus.ARRIVED -> ONGOING
                else -> PENDING
            }
        }
    }
}

object TechnicianRewardHelper {
    const val JOB_COMPLETION_POINTS = 50L
    const val PRODUCT_DELIVERY_POINTS = 30L
    const val REVIEW_FIVE_STAR_POINTS = 25L
    const val REVIEW_FOUR_STAR_POINTS = 10L

    data class RewardUpdate(
        val points: Long,
        val tier: String,
        val badges: List<String>
    )

    fun tierForPoints(points: Long): String = when {
        points >= 500L -> "PLATINUM"
        points >= 250L -> "GOLD"
        points >= 100L -> "SILVER"
        else -> "BRONZE"
    }

    fun badgeLabel(code: String): String = when (code) {
        "FIRST_COMPLETION" -> "First Accomplishment"
        "RISING_STAR_100" -> "Rising Star (100+ pts)"
        "TOP_PRO_250" -> "Top Pro (250+ pts)"
        "ELITE_LEGEND_500" -> "Elite Legend (500+ pts)"
        "FIVE_STAR_PRO" -> "5-Star Favorite"
        else -> code.replace("_", " ")
    }

    fun computeRewardUpdate(
        currentPoints: Long,
        existingBadges: List<String>,
        deltaPoints: Long,
        isJobCompletion: Boolean = false,
        isFiveStarReview: Boolean = false
    ): RewardUpdate {
        val nextPoints = (currentPoints + deltaPoints).coerceAtLeast(0L)
        val badges = existingBadges.toMutableSet()
        if (isJobCompletion) badges.add("FIRST_COMPLETION")
        if (nextPoints >= 100L) badges.add("RISING_STAR_100")
        if (nextPoints >= 250L) badges.add("TOP_PRO_250")
        if (nextPoints >= 500L) badges.add("ELITE_LEGEND_500")
        if (isFiveStarReview) badges.add("FIVE_STAR_PRO")
        return RewardUpdate(
            points = nextPoints,
            tier = tierForPoints(nextPoints),
            badges = badges.toList()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class MarketplaceBanner(
    @DocumentId val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val badgeText: String = "PROMO",
    val imageBase64: String = "",
    val linkUrl: String = "",
    val sortOrder: Long = 0L,
    val active: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProductReview(
    @DocumentId val id: String = "",
    val productId: String = "",
    val orderId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Branch(
    @DocumentId val id: String = "",
    val name: String = "",
    val cityArea: String = "",
    val coverageAreas: List<String> = emptyList(),
    val partnerManagerEmails: List<String> = emptyList(),
    val address: String = "",
    val phone: String = "",
    val active: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PisoWifiPartner(
    @DocumentId val id: String = "",
    val partnerCode: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val customerEmail: String = "",
    val cityArea: String = "",
    val branchId: String = "",
    val branchName: String = "",
    val departmentId: String = "",
    val assignedManagerEmail: String = "",
    val assignedManagerName: String = "",
    val machineCount: Long = 1L,
    val machineSerials: List<String> = emptyList(),
    val qrMachines: List<String> = emptyList(),
    val sharePercent: Double = 60.0,
    val baseServiceFeeCentavos: Long = 50000L,
    val paymentCycle: String = "MONTHLY",
    val machineCostCentavos: Long = 18000_00L,
    val totalSalesCentavos: Long = 0L,
    val totalShareCentavos: Long = 0L,
    val totalPaidOutCentavos: Long = 0L,
    val liabilityBalanceCentavos: Long = 0L,
    val lastShareAmountCentavos: Long = 0L,
    val lastSharePercent: Double = 60.0,
    val lastShareDateMillis: Long = 0L,
    val customerHistoryResetAtMillis: Long = 0L,
    val managerHistoryResetAtMillis: Long = 0L,
    val highRiskThresholdCentavos: Long = 5000_00L,
    val autoPayoutEnabled: Boolean = false,
    val autoPayoutMilestoneCentavos: Long = 1000_00L,
    val autoPayoutMinRating: Double = 4.2,
    val serviceRatingAvg: Double = 5.0,
    val tier: String = "BRONZE",
    val status: String = "PENDING",
    val agreementAccepted: Boolean = false,
    val agreementAcceptedAtMillis: Long = 0L,
    val agreementVersion: String = "v1.0",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartnerDepartment(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val branchId: String = "",
    val branchName: String = "",
    val coverageAreas: List<String> = emptyList(),
    val managerEmails: List<String> = emptyList(),
    val active: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartnerSalesLog(
    @DocumentId val id: String = "",
    val partnerId: String = "",
    val customerUid: String = "",
    val partnerCode: String = "",
    val departmentId: String = "",
    val entryType: String = "SALES_LOG",
    val collectionId: String = "",
    val grossSalesCentavos: Long = 0L,
    val billsCentavos: Long = 0L,
    val sharePercent: Double = 60.0,
    val shareEarnedCentavos: Long = 0L,
    val activeUsersCount: Long = 0L,
    val logDateMillis: Long = 0L,
    val notes: String = "",
    val description: String = "",
    val recordedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartnerPayout(
    @DocumentId val id: String = "",
    val partnerId: String = "",
    val customerUid: String = "",
    val partnerCode: String = "",
    val partnerName: String = "",
    val departmentId: String = "",
    val grossSalesCentavos: Long = 0L,
    val amountCentavos: Long = 0L,
    val sharePercent: Double = 60.0,
    val paidAtMillis: Long = 0L,
    val method: String = "GCash",
    val referenceNumber: String = "",
    val notes: String = "",
    val triggerType: String = "MANUAL",
    val status: String = PayoutStatus.PENDING.name,
    val processedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartnerCollector(
    @DocumentId val id: String = "",
    val uid: String = "",
    val collectorEmail: String = "",
    val email: String = "",
    val displayName: String = "",
    val phone: String = "",
    val managerEmail: String = "",
    val managerName: String = "",
    val managerUid: String = "",
    val departmentId: String = "",
    val slotNumber: Long = 1L,
    val status: String = "ACTIVE",
    val notes: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedEmail: String
        get() = collectorEmail.ifBlank { email }

    val isActive: Boolean
        get() = status.equals("ACTIVE", ignoreCase = true)

    val isPending: Boolean
        get() = status.equals("PENDING", ignoreCase = true)

    val isRejected: Boolean
        get() = status.equals("REJECTED", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class PartnerCollectionRecord(
    @DocumentId val id: String = "",
    val partnerId: String = "",
    val customerUid: String = "",
    val partnerCode: String = "",
    val partnerName: String = "",
    val cityArea: String = "",
    val departmentId: String = "",
    val managerEmail: String = "",
    val managerUid: String = "",
    val collectorEmail: String = "",
    val collectorName: String = "",
    val collectorUid: String = "",
    val scheduledDateMillis: Long = 0L,
    val collectedDateMillis: Long = 0L,
    val grossSalesCentavos: Long = 0L,
    val billsCentavos: Long = 0L,
    val netCollectibleCentavos: Long = 0L,
    val sharePercent: Double = 60.0,
    val customerShareCentavos: Long = 0L,
    val companyShareCentavos: Long = 0L,
    val status: String = "SCHEDULED",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CollectionShareBreakdown(
    val grossSalesCentavos: Long,
    val billsCentavos: Long,
    val netCollectibleCentavos: Long,
    val sharePercent: Double,
    val customerShareCentavos: Long,
    val companyShareCentavos: Long
)

data class UnifiedPartnerHistoryEntry(
    val id: String,
    val kind: String,
    val label: String,
    val dateMillis: Long,
    val partnerId: String,
    val partnerCode: String,
    val grossSalesCentavos: Long,
    val billsCentavos: Long,
    val sharePercent: Double,
    val shareEarnedCentavos: Long,
    val notes: String,
    val actorName: String
)

data class RoiBreakEvenResult(
    val monthlyNetSharePesos: Double,
    val paybackMonths: Double,
    val yearOneNetProfitPesos: Double,
    val annualRoiPercent: Double
)

object PisoWifiPartnerHelper {
    const val STANDARD_WARRANTY_DAYS = 30L
    const val STANDARD_WARRANTY_TERMS_TITLE = "30-Day Warranty Terms"
    const val MAX_COLLECTORS_PER_PARTNER_MANAGER = 2

    const val PARTNER_AGREEMENT_TEXT =
        "WIFAST PISOWIFI PARTNERS AGREEMENT (v1.0)\n" +
            "1. Revenue Share & Liability: Partners receive the configured net percentage share of gross PisoWiFi machine sales logged per payment cycle, less applicable base service maintenance fees.\n" +
            "2. Equipment & QR Labeling: Every deployed PisoWiFi machine must display its unique Partner Machine QR Code (WFP-XXXXXX) for rapid technician diagnostics and customer service requests.\n" +
            "3. Maintenance & Compliance: Partners agree to uphold barangay/city permits, electrical safety, and scheduled preventive servicing via WiFast certified technicians."

    fun generatePartnerCodeForUid(uid: String): String {
        val acc = AccountNumberHelper.generateForUid(uid.ifBlank { "PARTNER" })
        return "WFP-${acc.drop(4)}"
    }

    fun computeTier(totalSalesCentavos: Long): String = when {
        totalSalesCentavos >= 10_000_000L -> "PLATINUM"
        totalSalesCentavos >= 3_000_000L -> "GOLD"
        totalSalesCentavos >= 1_000_000L -> "SILVER"
        else -> "BRONZE"
    }

    fun resolveCollectorSaveStatus(
        requestedStatus: String,
        isAdmin: Boolean,
        existingStatus: String = ""
    ): String {
        val validStatuses = setOf("PENDING", "ACTIVE", "SUSPENDED", "REJECTED")
        val reqUpper = requestedStatus.trim().uppercase()
        val prevUpper = existingStatus.trim().uppercase()
        if (isAdmin) {
            return if (reqUpper in validStatuses) reqUpper else "ACTIVE"
        }
        if (prevUpper.isBlank()) {
            return "PENDING"
        }
        if (prevUpper == "ACTIVE" && reqUpper == "SUSPENDED") {
            return "SUSPENDED"
        }
        if (prevUpper in setOf("PENDING", "SUSPENDED", "REJECTED") && reqUpper == "PENDING") {
            return "PENDING"
        }
        return if (prevUpper in validStatuses) prevUpper else "PENDING"
    }

    fun computeCollectionBreakdown(
        grossSalesCentavos: Long,
        billsCentavos: Long,
        sharePercent: Double
    ): CollectionShareBreakdown {
        val gross = grossSalesCentavos.coerceAtLeast(0L)
        val bills = billsCentavos.coerceAtLeast(0L)
        val pct = sharePercent.coerceIn(5.0, 95.0)
        val net = (gross - bills).coerceAtLeast(0L)
        val customerShare = kotlin.math.round((net * pct) / 100.0).toLong()
        val companyShare = (net - customerShare).coerceAtLeast(0L)
        return CollectionShareBreakdown(
            grossSalesCentavos = gross,
            billsCentavos = bills,
            netCollectibleCentavos = net,
            sharePercent = pct,
            customerShareCentavos = customerShare,
            companyShareCentavos = companyShare
        )
    }

    fun resolvePayoutGrossCentavos(
        amountCentavos: Long,
        sharePercent: Double,
        explicitGrossCentavos: Long = 0L
    ): Long {
        if (explicitGrossCentavos > 0L) return explicitGrossCentavos
        if (amountCentavos > 0L && sharePercent > 0.0) {
            return kotlin.math.round((amountCentavos * 100.0) / sharePercent).toLong()
        }
        return 0L
    }

    fun summarizeHistoryTotals(entries: List<UnifiedPartnerHistoryEntry>): Pair<Long, Long> {
        val totalGross = entries.sumOf { it.grossSalesCentavos.coerceAtLeast(0L) }
        val totalShared = entries.sumOf { it.shareEarnedCentavos.coerceAtLeast(0L) }
        return totalGross to totalShared
    }

    fun buildUnifiedPartnerHistory(
        salesLogs: List<PartnerSalesLog>,
        payouts: List<PartnerPayout>,
        collections: List<PartnerCollectionRecord>,
        resetAtMillis: Long = 0L
    ): List<UnifiedPartnerHistoryEntry> {
        val entries = mutableListOf<UnifiedPartnerHistoryEntry>()
        val collectedIds = collections
            .filter { it.status.equals("COLLECTED", ignoreCase = true) }
            .map { it.id }
            .toSet()

        collections
            .filter { it.status.equals("COLLECTED", ignoreCase = true) }
            .forEach { c ->
                val dateMs = when {
                    c.collectedDateMillis > 0L -> c.collectedDateMillis
                    c.scheduledDateMillis > 0L -> c.scheduledDateMillis
                    c.updatedAt != null -> c.updatedAt.seconds * 1000L
                    c.createdAt != null -> c.createdAt.seconds * 1000L
                    else -> 0L
                }
                entries += UnifiedPartnerHistoryEntry(
                    id = "col_${c.id}",
                    kind = "COLLECTION",
                    label = "Coin Collection",
                    dateMillis = dateMs,
                    partnerId = c.partnerId,
                    partnerCode = c.partnerCode,
                    grossSalesCentavos = c.grossSalesCentavos,
                    billsCentavos = c.billsCentavos,
                    sharePercent = c.sharePercent,
                    shareEarnedCentavos = c.customerShareCentavos,
                    notes = c.notes.ifBlank { "Collector coin report" },
                    actorName = c.collectorName.ifBlank { c.collectorEmail }
                )
            }

        salesLogs
            .filter { log -> log.collectionId.isBlank() || log.collectionId !in collectedIds }
            .forEach { log ->
                val isRateUpdate = log.entryType.equals("RATE_UPDATE", ignoreCase = true)
                val dateMs = when {
                    log.logDateMillis > 0L -> log.logDateMillis
                    log.createdAt != null -> log.createdAt.seconds * 1000L
                    else -> 0L
                }
                entries += UnifiedPartnerHistoryEntry(
                    id = "log_${log.id}",
                    kind = if (isRateUpdate) "RATE_UPDATE" else "SALES_LOG",
                    label = if (isRateUpdate) "Share Rate Update" else "Share Log",
                    dateMillis = dateMs,
                    partnerId = log.partnerId,
                    partnerCode = log.partnerCode,
                    grossSalesCentavos = log.grossSalesCentavos,
                    billsCentavos = log.billsCentavos,
                    sharePercent = log.sharePercent,
                    shareEarnedCentavos = log.shareEarnedCentavos,
                    notes = log.notes.ifBlank { log.description },
                    actorName = log.recordedByName
                )
            }

        payouts.forEach { p ->
            val dateMs = when {
                p.paidAtMillis > 0L -> p.paidAtMillis
                p.createdAt != null -> p.createdAt.seconds * 1000L
                else -> 0L
            }
            val resolvedGross = resolvePayoutGrossCentavos(
                amountCentavos = p.amountCentavos,
                sharePercent = p.sharePercent,
                explicitGrossCentavos = p.grossSalesCentavos
            )
            entries += UnifiedPartnerHistoryEntry(
                id = "pay_${p.id}",
                kind = "PAYOUT",
                label = "Payout Sent",
                dateMillis = dateMs,
                partnerId = p.partnerId,
                partnerCode = p.partnerCode,
                grossSalesCentavos = resolvedGross,
                billsCentavos = 0L,
                sharePercent = p.sharePercent,
                shareEarnedCentavos = p.amountCentavos,
                notes = listOfNotNull(
                    p.method.takeIf { it.isNotBlank() },
                    p.referenceNumber.takeIf { it.isNotBlank() }?.let { "Ref: $it" },
                    p.notes.takeIf { it.isNotBlank() }
                ).joinToString(" • "),
                actorName = p.processedByName
            )
        }

        return entries
            .filter { resetAtMillis <= 0L || it.dateMillis > resetAtMillis }
            .sortedByDescending { it.dateMillis }
    }

    fun formatDateIso(millis: Long): String {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val target = if (millis > 0L) millis else System.currentTimeMillis()
        return sdf.format(java.util.Date(target))
    }

    fun formatShortDate(millis: Long): String {
        if (millis <= 0L) return "—"
        val sdf = java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.US)
        return sdf.format(java.util.Date(millis))
    }

    fun parseDateIsoToMillis(dateStr: String, fallbackMillis: Long = System.currentTimeMillis()): Long {
        val clean = dateStr.trim()
        if (clean.isBlank()) return fallbackMillis
        return runCatching {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            sdf.isLenient = false
            val parsed = sdf.parse(clean) ?: return fallbackMillis
            parsed.time + 12L * 3600L * 1000L
        }.getOrDefault(fallbackMillis)
    }

    fun computeRoiBreakEven(
        machineCostPesos: Double = 18000.0,
        monthlyGrossSalesPesos: Double = 9000.0,
        sharePercent: Double = 60.0,
        monthlyMaintenancePesos: Double = 800.0
    ): RoiBreakEvenResult {
        val cost = machineCostPesos.coerceAtLeast(0.0)
        val gross = monthlyGrossSalesPesos.coerceAtLeast(0.0)
        val pct = sharePercent.coerceIn(0.0, 100.0)
        val maint = monthlyMaintenancePesos.coerceAtLeast(0.0)
        val monthlyNet = ((gross * pct) / 100.0 - maint)
        val roundedNet = kotlin.math.round(monthlyNet * 100.0) / 100.0
        val payback = if (roundedNet > 0.0) kotlin.math.round((cost / roundedNet) * 10.0) / 10.0 else 0.0
        val yearOne = kotlin.math.round((roundedNet * 12.0 - cost) * 100.0) / 100.0
        val annualRoi = if (cost > 0.0) kotlin.math.round((((roundedNet * 12.0) / cost) * 100.0) * 10.0) / 10.0 else 0.0
        return RoiBreakEvenResult(
            monthlyNetSharePesos = roundedNet,
            paybackMonths = payback,
            yearOneNetProfitPesos = yearOne,
            annualRoiPercent = annualRoi
        )
    }

    fun buildMaintenanceQrPayload(
        partnerCode: String,
        machineSerial: String,
        maintenanceType: String = "PREVENTIVE_MAINTENANCE",
        cityArea: String = ""
    ): String {
        val code = partnerCode.trim().ifBlank { "WFP-PARTNER" }
        val serial = machineSerial.trim().ifBlank { "PW-UNIT-01" }
        val type = maintenanceType.trim().ifBlank { "PREVENTIVE_MAINTENANCE" }
        val area = cityArea.trim()
        return if (area.isNotBlank()) {
            "WIFAST-PISOWIFI|$code|$serial|$type|$area"
        } else {
            "WIFAST-PISOWIFI|$code|$serial|$type"
        }
    }

    fun parseScannedMachineSerial(rawQr: String): String {
        val trimmed = rawQr.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("WIFAST-PISOWIFI|", ignoreCase = true)) {
            val parts = trimmed.split("|")
            return parts.getOrNull(2)?.trim().orEmpty().ifBlank { parts.getOrNull(1)?.trim().orEmpty() }
        }
        return trimmed.take(80)
    }

    data class PartnerAreaAssignment(
        val departmentId: String = "",
        val branchId: String = "",
        val branchName: String = "",
        val assignedManagerEmail: String = "",
        val assignedManagerName: String = ""
    )

    private fun areaTokenMatches(candidateArea: String, targetCityArea: String): Boolean {
        val c = candidateArea.trim().lowercase()
        val t = targetCityArea.trim().lowercase()
        if (c.isBlank() || t.isBlank()) return false
        return c == t || t.contains(c) || c.contains(t)
    }

    fun resolvePartnerAssignmentForArea(
        cityArea: String,
        partnerDepartments: List<PartnerDepartment>,
        branches: List<Branch>,
        partnerManagers: List<ManagerRecord> = emptyList()
    ): PartnerAreaAssignment {
        val cleanCity = cityArea.trim()
        if (cleanCity.isBlank()) return PartnerAreaAssignment()

        val activeDepts = partnerDepartments.filter { it.active }
        val activeBranches = branches.filter { it.active }

        val matchedDept = activeDepts.firstOrNull { dept ->
            dept.coverageAreas.any { areaTokenMatches(it, cleanCity) } ||
                areaTokenMatches(dept.branchName, cleanCity) ||
                areaTokenMatches(dept.name, cleanCity)
        }
        val matchedBranch = if (matchedDept != null && matchedDept.branchId.isNotBlank()) {
            activeBranches.firstOrNull { it.id == matchedDept.branchId }
        } else {
            activeBranches.firstOrNull { branch ->
                areaTokenMatches(branch.cityArea, cleanCity) ||
                    branch.coverageAreas.any { areaTokenMatches(it, cleanCity) }
            }
        }
        val deptViaBranch = if (matchedDept == null && matchedBranch != null) {
            activeDepts.firstOrNull { dept ->
                dept.branchId == matchedBranch.id ||
                    dept.coverageAreas.any { areaTokenMatches(it, matchedBranch.cityArea) }
            }
        } else {
            matchedDept
        }

        val resolvedMgrEmail = deptViaBranch?.managerEmails?.firstOrNull { it.isNotBlank() }?.trim()?.lowercase()
            ?: matchedBranch?.partnerManagerEmails?.firstOrNull { it.isNotBlank() }?.trim()?.lowercase()
            ?: ""
        val resolvedMgrName = if (resolvedMgrEmail.isNotBlank()) {
            partnerManagers.firstOrNull { it.email.equals(resolvedMgrEmail, ignoreCase = true) }?.displayName?.ifBlank { resolvedMgrEmail }
                ?: resolvedMgrEmail.substringBefore("@")
        } else {
            ""
        }
        return PartnerAreaAssignment(
            departmentId = deptViaBranch?.id.orEmpty(),
            branchId = matchedBranch?.id ?: deptViaBranch?.branchId.orEmpty(),
            branchName = matchedBranch?.name ?: deptViaBranch?.branchName.orEmpty(),
            assignedManagerEmail = resolvedMgrEmail,
            assignedManagerName = resolvedMgrName
        )
    }

    fun doesPartnerManagerOwnPartner(
        managerEmail: String,
        isAdmin: Boolean,
        partner: PisoWifiPartner,
        partnerDepartments: List<PartnerDepartment>,
        branches: List<Branch>
    ): Boolean {
        if (isAdmin) return true
        val normEmail = managerEmail.trim().lowercase()
        if (normEmail.isBlank()) return false

        val assignedEmail = partner.assignedManagerEmail.trim().lowercase()
        if (assignedEmail.isNotBlank()) {
            return assignedEmail == normEmail
        }

        if (partner.departmentId.isNotBlank()) {
            val dept = partnerDepartments.firstOrNull { it.id == partner.departmentId }
            if (dept != null) {
                return dept.managerEmails.any { it.trim().lowercase() == normEmail }
            }
        }

        if (partner.branchId.isNotBlank()) {
            val branch = branches.firstOrNull { it.id == partner.branchId }
            if (branch != null && branch.partnerManagerEmails.any { it.trim().lowercase() == normEmail }) {
                return true
            }
            val linkedDept = partnerDepartments.firstOrNull { it.branchId == partner.branchId }
            if (linkedDept != null && linkedDept.managerEmails.any { it.trim().lowercase() == normEmail }) {
                return true
            }
        }

        if (partner.cityArea.isNotBlank()) {
            val matchingDepts = partnerDepartments.filter { dept ->
                dept.active && (
                    dept.coverageAreas.any { areaTokenMatches(it, partner.cityArea) } ||
                        areaTokenMatches(dept.branchName, partner.cityArea)
                    )
            }
            if (matchingDepts.isNotEmpty()) {
                return matchingDepts.any { dept -> dept.managerEmails.any { it.trim().lowercase() == normEmail } }
            }
            val matchingBranches = branches.filter { branch ->
                branch.active && (
                    areaTokenMatches(branch.cityArea, partner.cityArea) ||
                        branch.coverageAreas.any { areaTokenMatches(it, partner.cityArea) }
                    )
            }
            if (matchingBranches.isNotEmpty()) {
                return matchingBranches.any { branch ->
                    branch.partnerManagerEmails.any { it.trim().lowercase() == normEmail }
                }
            }
        }
        return false
    }

    fun filterPartnersForPartnerManager(
        managerEmail: String,
        isAdmin: Boolean,
        partners: List<PisoWifiPartner>,
        partnerDepartments: List<PartnerDepartment>,
        branches: List<Branch>
    ): List<PisoWifiPartner> {
        if (isAdmin) return partners
        return partners.filter {
            doesPartnerManagerOwnPartner(
                managerEmail = managerEmail,
                isAdmin = false,
                partner = it,
                partnerDepartments = partnerDepartments,
                branches = branches
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class VisitorSession(
    @DocumentId val id: String = "",
    val sessionId: String = "",
    val visitorUid: String = "",
    val visitorName: String = "",
    val visitorRole: String = "GUEST",
    val platform: String = "WEB",
    val surface: String = "STOREFRONT",
    val activeTab: String = "",
    val cityArea: String = "",
    val language: String = "en",
    val status: String = "ONLINE",
    val deviceSummary: String = "",
    val startedAtMillis: Long = 0L,
    val lastSeenAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object VisitorMonitorHelper {
    const val ONLINE_WINDOW_MILLIS = 90_000L
    const val IDLE_WINDOW_MILLIS = 5 * 60_000L

    data class VisitorSummary(
        val liveTotal: Int = 0,
        val onlineCount: Int = 0,
        val idleCount: Int = 0,
        val offlineCount: Int = 0,
        val webCount: Int = 0,
        val androidCount: Int = 0,
        val guestCount: Int = 0,
        val customerCount: Int = 0,
        val techCount: Int = 0,
        val managerCount: Int = 0,
        val adminCount: Int = 0,
        val topSurfaces: List<Pair<String, Int>> = emptyList()
    )

    fun effectiveState(session: VisitorSession, nowMillis: Long = System.currentTimeMillis()): String {
        if (session.status.equals("OFFLINE", ignoreCase = true)) return "OFFLINE"
        val lastSeen = if (session.lastSeenAtMillis > 0L) {
            session.lastSeenAtMillis
        } else {
            (session.updatedAt?.seconds ?: session.createdAt?.seconds ?: 0L) * 1000L
        }
        if (lastSeen <= 0L) return if (session.status.equals("IDLE", ignoreCase = true)) "IDLE" else "ONLINE"
        val age = (nowMillis - lastSeen).coerceAtLeast(0L)
        return when {
            age > IDLE_WINDOW_MILLIS -> "OFFLINE"
            session.status.equals("IDLE", ignoreCase = true) || age > ONLINE_WINDOW_MILLIS -> "IDLE"
            else -> "ONLINE"
        }
    }

    fun summarize(sessions: List<VisitorSession>, nowMillis: Long = System.currentTimeMillis()): VisitorSummary {
        var onlineCount = 0
        var idleCount = 0
        var offlineCount = 0
        var webCount = 0
        var androidCount = 0
        var guestCount = 0
        var customerCount = 0
        var techCount = 0
        var managerCount = 0
        var adminCount = 0
        val surfaceCounts = linkedMapOf<String, Int>()

        sessions.forEach { s ->
            val state = effectiveState(s, nowMillis)
            if (state == "OFFLINE") {
                offlineCount++
                return@forEach
            }
            if (state == "IDLE") idleCount++ else onlineCount++

            when (s.platform.uppercase()) {
                "WEB" -> webCount++
                "ANDROID" -> androidCount++
            }
            when (s.visitorRole.uppercase()) {
                "GUEST" -> guestCount++
                "CUSTOMER" -> customerCount++
                "TECHNICIAN" -> techCount++
                "MANAGER", "PARTNER_COLLECTOR" -> managerCount++
                "ADMIN", "CO_ADMIN" -> adminCount++
            }
            val surfaceLabel = formatSurfaceLabel(s.surface, s.activeTab)
            surfaceCounts[surfaceLabel] = (surfaceCounts[surfaceLabel] ?: 0) + 1
        }

        val topSurfaces = surfaceCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        return VisitorSummary(
            liveTotal = onlineCount + idleCount,
            onlineCount = onlineCount,
            idleCount = idleCount,
            offlineCount = offlineCount,
            webCount = webCount,
            androidCount = androidCount,
            guestCount = guestCount,
            customerCount = customerCount,
            techCount = techCount,
            managerCount = managerCount,
            adminCount = adminCount,
            topSurfaces = topSurfaces
        )
    }

    fun filterSessions(
        sessions: List<VisitorSession>,
        filter: String = "ALL_LIVE",
        includeOffline: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): List<VisitorSession> {
        val normFilter = filter.trim().uppercase()
        return sessions
            .filter { s ->
                val state = effectiveState(s, nowMillis)
                if (!includeOffline && state == "OFFLINE") return@filter false
                when (normFilter) {
                    "WEB", "ANDROID" -> s.platform.equals(normFilter, ignoreCase = true)
                    "GUESTS" -> s.visitorRole.equals("GUEST", ignoreCase = true)
                    "SIGNED_IN" -> !s.visitorRole.equals("GUEST", ignoreCase = true)
                    else -> true
                }
            }
            .sortedWith(
                compareBy<VisitorSession>(
                    {
                        when (effectiveState(it, nowMillis)) {
                            "ONLINE" -> 0
                            "IDLE" -> 1
                            else -> 2
                        }
                    },
                    { -it.lastSeenAtMillis }
                )
            )
    }

    fun formatSurfaceLabel(surface: String, activeTab: String = ""): String {
        val cleanTab = activeTab.trim()
        val cleanSurface = surface.trim().ifBlank { "APP" }
        val base = when (cleanSurface.uppercase()) {
            "STOREFRONT" -> "Public Storefront"
            "AUTH" -> "Sign-In"
            "CUSTOMER_WORKSPACE" -> "Customer Hub"
            "TECHNICIAN_WORKSPACE" -> "Technician Hub"
            "MANAGER_WORKSPACE" -> "Operations Mgr"
            "PARTNER_MANAGER_WORKSPACE" -> "Partner Mgr"
            "PARTNER_COLLECTOR_WORKSPACE" -> "Collector"
            "ADMIN_DASHBOARD" -> "Admin Hub"
            "JOB_DETAIL" -> "Job Detail"
            else -> cleanSurface.replace("_", " ")
        }
        return if (cleanTab.isNotBlank()) "$base • $cleanTab" else base
    }

    fun formatRelativeLastSeen(lastSeenAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (lastSeenAtMillis <= 0L) return "Unknown"
        val diffSec = ((nowMillis - lastSeenAtMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 15L -> "Just now"
            diffSec < 60L -> "${diffSec}s ago"
            diffSec < 3600L -> "${diffSec / 60L}m ago"
            else -> "${diffSec / 3600L}h ago"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val targetRoles: List<String> = listOf("CUSTOMER", "TECHNICIAN", "MANAGER"),
    val active: Boolean = true,
    val senderId: String = "",
    val senderName: String = "",
    val sentByUid: String = "",
    val sentByName: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedSenderName(): String =
        senderName.ifBlank { sentByName }.ifBlank { "WiFast Admin" }
}

object AnnouncementHelper {
    const val POPUP_DURATION_MS = 5_000L

    fun normalizeAdSenseClientId(raw: String): String {
        val clean = raw.trim()
        return when {
            Regex("^ca-pub-\\d{10,20}$").matches(clean) -> clean
            Regex("^pub-\\d{10,20}$").matches(clean) -> "ca-$clean"
            else -> ""
        }
    }

    fun normalizeAdSenseSlotId(raw: String): String {
        val clean = raw.trim()
        return if (Regex("^\\d{6,20}$").matches(clean)) clean else ""
    }

    fun doesTargetWorkspace(
        announcement: Announcement,
        workspaceModeName: String,
        @Suppress("UNUSED_PARAMETER") isManager: Boolean = false
    ): Boolean {
        if (!announcement.active) return false
        val targets = announcement.targetRoles
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
        if (targets.isEmpty()) return false
        if ("ALL" in targets) return true

        val mode = workspaceModeName.trim().uppercase()
        if (mode == "CUSTOMER" && "CUSTOMER" in targets) return true
        if (mode == "TECHNICIAN" && "TECHNICIAN" in targets) return true
        if (mode in setOf("MANAGER", "PARTNER_MANAGER", "PARTNER_COLLECTOR") && "MANAGER" in targets) return true
        if (mode == "ADMIN" && "ADMIN" in targets) return true
        return false
    }

    fun shouldShowPopup(
        announcement: Announcement,
        workspaceModeName: String,
        isManager: Boolean = false,
        seenIds: Set<String> = emptySet(),
        sessionStartedAtMillis: Long = System.currentTimeMillis(),
        nowMillis: Long = System.currentTimeMillis(),
        isLiveArrival: Boolean = false
    ): Boolean {
        if (announcement.id.isBlank()) return false
        if (announcement.id in seenIds) return false
        if (!doesTargetWorkspace(announcement, workspaceModeName, isManager)) return false
        if (isLiveArrival) return true
        val serverMs = (announcement.createdAt?.seconds ?: 0L) * 1000L
        val createdMs = maxOf(announcement.createdAtMillis, serverMs)
        if (createdMs <= 0L) return false
        val cutoff = minOf(sessionStartedAtMillis, nowMillis) - 120_000L
        return createdMs >= cutoff
    }
}
