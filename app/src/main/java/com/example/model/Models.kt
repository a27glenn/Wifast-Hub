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
    val notificationBeepRepeat: Long = 2L,
    val notificationBeepVolume: Long = 80L,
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
        "https://gen-lang-client-0101998663.web.app"
    const val PRODUCT_SHARE_BASE_URL =
        "https://gen-lang-client-0101998663.web.app/product"

    fun generateCodeForUid(uid: String): String {
        val cleaned = uid.filter { it.isLetterOrDigit() }.uppercase()
        val body = cleaned.take(8).ifBlank { "WIFAST" }.padEnd(6, '0')
        return "WF$body"
    }

    fun normalizeBrowserUrl(rawUrl: String, fallback: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return fallback
        return when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            else -> "https://$trimmed"
        }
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
    CLASSIC_BEEP("Classic Beep (880 Hz)", 880L, 280L, 2L),
    DOUBLE_ALERT("Double Dispatch Alert (1040 Hz)", 1040L, 200L, 2L),
    CHIME("Soft Chime (660 Hz)", 660L, 360L, 2L),
    URGENT_BUZZ("Urgent Siren Ping (1320 Hz)", 1320L, 240L, 3L),
    SOFT_PING("Gentle Ping (520 Hz)", 520L, 220L, 1L),
    CUSTOM("Custom Tone Settings", 880L, 280L, 2L);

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
    val departmentId: String = "",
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
    val grossSalesCentavos: Long = 0L,
    val shareEarnedCentavos: Long = 0L,
    val activeUsersCount: Long = 0L,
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
    val amountCentavos: Long = 0L,
    val method: String = "GCash",
    val referenceNumber: String = "",
    val notes: String = "",
    val triggerType: String = "MANUAL",
    val status: String = PayoutStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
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
}





