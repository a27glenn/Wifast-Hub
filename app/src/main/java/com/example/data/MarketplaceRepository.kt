package com.example.data

import android.content.Context
import com.example.R
import com.example.model.*
import com.example.util.CityDepartmentRouter
import com.example.util.CommissionCalculator
import com.example.util.CurrencyFormatter
import com.example.util.OperationType
import com.example.util.WorkflowEngine
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class MarketplaceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> observeDoc(
        path: String,
        mapper: (DocumentSnapshot) -> T?
    ): Flow<T?> = flow {
        val uid = requireUserId()
        emitAll(
            db.document(path)
                .snapshots()
                .map { snapshot -> if (snapshot.exists()) mapper(snapshot) else null }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    private inline fun <reified T> observeQuery(
        path: String,
        crossinline queryBuilder: () -> com.google.firebase.firestore.Query
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        emitAll(
            queryBuilder()
                .snapshots()
                .map { snap ->
                    snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- PROFILE & SETTINGS STREAMS ---
    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        observeDoc("users/$uid") { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAdminRecord(uid: String): Flow<AdminRecord?> =
        observeDoc("admins/$uid") { it.toObject(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMyManagerRecord(email: String): Flow<ManagerRecord?> {
        val clean = email.trim()
        if (clean.isBlank()) return flowOf(null)
        val docId = RepairCategories.normalizeEmailId(clean)
        return observeDoc("managers/$docId") {
            it.toObject(ManagerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

    fun observeMyCoAdminRecord(email: String): Flow<CoAdminRecord?> {
        val clean = email.trim()
        if (clean.isBlank()) return flowOf(null)
        val docId = RepairCategories.normalizeEmailId(clean)
        return observeDoc("co_admins/$docId") {
            it.toObject(CoAdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

    fun observeMyCollectorRecord(email: String): Flow<PartnerCollector?> {
        val clean = email.trim()
        if (clean.isBlank()) return flowOf(null)
        val docId = RepairCategories.normalizeEmailId(clean)
        return observeDoc("partner_collectors/$docId") {
            it.toObject(PartnerCollector::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

    fun observeRepairCategories(): Flow<List<RepairCategoryItem>> =
        observeQuery("repair_categories") { db.collection("repair_categories") }

    fun observePlatformSettings(): Flow<PlatformSettings?> =
        observeDoc("platform_settings/config") { snap ->
            snap.toObject(PlatformSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.let { cfg ->
                cfg.copy(
                    appInviteBaseUrl = AffiliateCodeHelper.normalizeBrowserUrl(
                        cfg.appInviteBaseUrl,
                        AffiliateCodeHelper.APP_INVITE_BASE_URL
                    ),
                    productShareBaseUrl = AffiliateCodeHelper.normalizeBrowserUrl(
                        cfg.productShareBaseUrl,
                        AffiliateCodeHelper.PRODUCT_SHARE_BASE_URL
                    )
                )
            }
        }

    // --- TECHNICIAN STREAMS ---
    fun observeApprovedTechnicians(): Flow<List<TechnicianProfile>> =
        observeQuery("technicians") {
            db.collection("technicians").whereEqualTo("approvalStatus", TechApprovalStatus.APPROVED.name)
        }

    fun observeMyTechnicianProfile(uid: String): Flow<TechnicianProfile?> =
        observeDoc("technicians/$uid") { it.toObject(TechnicianProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeTechnicianById(techId: String): Flow<TechnicianProfile?> =
        observeDoc("technicians/$techId") { it.toObject(TechnicianProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun updateTechnicianLocation(
        latitude: Double,
        longitude: Double,
        locationLabel: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "technicians/$uid") {
            require(latitude in -90.0..90.0 && longitude in -180.0..180.0) {
                "Invalid GPS coordinates."
            }
            val safeLabel = locationLabel.trim().ifBlank { "Live GPS Pin" }.take(120)
            db.collection("technicians").document(uid).update(
                mapOf(
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "locationLabel" to safeLabel,
                    "locationUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updateTechnicianPhoto(photoBase64: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "technicians/$uid") {
            require(photoBase64.isNotBlank()) { "Select a profile photo first." }
            val ref = db.collection("technicians").document(uid)
            require(ref.get().await().exists()) { "Submit your technician profile first before updating photo." }
            ref.update(
                mapOf(
                    "photoBase64" to photoBase64,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updateTechnicianOnlineStatus(isOnline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "technicians/$uid") {
            val ref = db.collection("technicians").document(uid)
            require(ref.get().await().exists()) { "Submit your technician profile first to toggle availability." }
            ref.update(
                mapOf(
                    "isOnline" to isOnline,
                    "availabilityUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updateManagerProfileSelf(email: String, phone: String, photoBase64: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanEmail = email.trim().lowercase()
        val managerId = RepairCategories.normalizeEmailId(cleanEmail)
        return runFirestoreWrite(OperationType.UPDATE, "managers/$managerId") {
            require(cleanEmail.contains("@")) { "Verified manager email is required." }
            val ref = db.collection("managers").document(managerId)
            require(ref.get().await().exists()) { "Manager record not found." }
            val updates = mutableMapOf<String, Any>(
                "uid" to uid,
                "phone" to phone.trim().take(30),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (photoBase64.isNotBlank()) {
                updates["photoBase64"] = photoBase64
            }
            ref.update(updates).await()
        }
    }

    suspend fun updateManagerPhoto(email: String, photoBase64: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanEmail = email.trim().lowercase()
        val managerId = RepairCategories.normalizeEmailId(cleanEmail)
        return runFirestoreWrite(OperationType.UPDATE, "managers/$managerId") {
            require(cleanEmail.contains("@")) { "Verified manager email is required." }
            require(photoBase64.isNotBlank()) { "Select a profile photo first." }
            val ref = db.collection("managers").document(managerId)
            require(ref.get().await().exists()) { "Manager record not found." }
            ref.update(
                mapOf(
                    "uid" to uid,
                    "photoBase64" to photoBase64,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun applyAsManager(
        email: String,
        displayName: String,
        phone: String,
        notes: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanEmail = email.trim().lowercase()
        val managerId = RepairCategories.normalizeEmailId(cleanEmail)
        return runFirestoreWrite(OperationType.CREATE, "managers/$managerId") {
            require(cleanEmail.contains("@") && cleanEmail.length in 3..160) {
                "Verified Google email is required to apply as Manager."
            }
            require(displayName.trim().isNotEmpty()) { "Full name is required." }
            require(phone.trim().length >= 5) { "Valid contact number is required for Manager application." }
            val ref = db.collection("managers").document(managerId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "email" to cleanEmail,
                        "displayName" to displayName.trim().take(80),
                        "phone" to phone.trim().take(30),
                        "notes" to notes.trim().take(200),
                        "managerType" to ManagerType.OPERATIONS.name,
                        "status" to ManagerStatus.PENDING.name,
                        "uid" to uid,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingStatus = snap.getString("status") ?: ManagerStatus.PENDING.name
                require(existingStatus != ManagerStatus.SUSPENDED.name) {
                    "This manager account is suspended. Please contact the Administrator."
                }
                if (existingStatus in listOf(ManagerStatus.PENDING.name, ManagerStatus.REJECTED.name)) {
                    ref.update(
                        mapOf(
                            "uid" to uid,
                            "displayName" to displayName.trim().take(80),
                            "phone" to phone.trim().take(30),
                            "notes" to notes.trim().take(200),
                            "status" to ManagerStatus.PENDING.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }
    }

    fun observeMyTechnicianVerification(uid: String): Flow<TechnicianVerification?> =
        observeDoc("technicians/$uid/private/verification") {
            it.toObject(TechnicianVerification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    // --- REPAIR JOB STREAMS ---
    fun observeCustomerJobs(uid: String): Flow<List<RepairJob>> =
        observeQuery("repair_jobs") {
            db.collection("repair_jobs").whereEqualTo("customerId", uid)
        }

    fun observeTechnicianAssignedJobs(uid: String): Flow<List<RepairJob>> =
        observeQuery("repair_jobs") {
            db.collection("repair_jobs").whereEqualTo("technicianId", uid)
        }

    fun observeOpenJobs(): Flow<List<RepairJob>> =
        observeQuery("repair_jobs") {
            db.collection("repair_jobs").whereEqualTo("status", JobStatus.OPEN.name)
        }

    fun observeJob(jobId: String): Flow<RepairJob?> =
        observeDoc("repair_jobs/$jobId") {
            it.toObject(RepairJob::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeJobContact(jobId: String): Flow<JobContact?> =
        observeDoc("repair_jobs/$jobId/private/contact") {
            it.toObject(JobContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeJobQuotations(jobId: String, uid: String, isAdmin: Boolean): Flow<List<Quotation>> =
        observeQuery("repair_jobs/$jobId/quotations") {
            val col = db.collection("repair_jobs").document(jobId).collection("quotations")
            if (isAdmin) col else col.whereArrayContains("memberUids", uid)
        }

    fun observeJobMessages(jobId: String, uid: String, isAdmin: Boolean): Flow<List<ChatMessage>> =
        observeQuery("repair_jobs/$jobId/messages") {
            val col = db.collection("repair_jobs").document(jobId).collection("messages")
            if (isAdmin) col else col.whereArrayContains("memberUids", uid)
        }

    fun observeJobPhotos(jobId: String, uid: String, isAdmin: Boolean): Flow<List<RepairPhoto>> =
        observeQuery("repair_jobs/$jobId/photos") {
            val col = db.collection("repair_jobs").document(jobId).collection("photos")
            if (isAdmin) col else col.whereArrayContains("memberUids", uid)
        }

    // --- PAYMENTS, LEDGER, PAYOUTS, REVIEWS, DISPUTES, NOTIFICATIONS ---
    fun observeCustomerPayments(uid: String): Flow<List<PaymentRecord>> =
        observeQuery("payments") { db.collection("payments").whereEqualTo("customerId", uid) }

    fun observeTechnicianPayments(uid: String): Flow<List<PaymentRecord>> =
        observeQuery("payments") { db.collection("payments").whereEqualTo("technicianId", uid) }

    fun observeTechnicianCommissionLedger(uid: String): Flow<List<CommissionEntry>> =
        observeQuery("commission_ledger") { db.collection("commission_ledger").whereEqualTo("technicianId", uid) }

    fun observeTechnicianPayouts(uid: String): Flow<List<PayoutRequest>> =
        observeQuery("payout_requests") { db.collection("payout_requests").whereEqualTo("technicianId", uid) }

    fun observeTechnicianReviews(techId: String): Flow<List<Review>> =
        observeQuery("reviews") { db.collection("reviews").whereEqualTo("technicianId", techId) }

    fun observeCustomerReviews(uid: String): Flow<List<Review>> =
        observeQuery("reviews") { db.collection("reviews").whereEqualTo("customerId", uid) }

    fun observeCustomerDisputes(uid: String): Flow<List<Dispute>> =
        observeQuery("disputes") { db.collection("disputes").whereEqualTo("customerId", uid) }

    fun observeTechnicianDisputes(uid: String): Flow<List<Dispute>> =
        observeQuery("disputes") { db.collection("disputes").whereEqualTo("technicianId", uid) }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> =
        observeQuery("notifications") { db.collection("notifications").whereEqualTo("recipientId", uid) }

    // --- ADMIN STREAMS ---
    fun observeAllUsers(): Flow<List<UserProfile>> =
        observeQuery("users") { db.collection("users") }

    fun observeAllTechnicians(): Flow<List<TechnicianProfile>> =
        observeQuery("technicians") { db.collection("technicians") }

    fun observeAllJobs(): Flow<List<RepairJob>> =
        observeQuery("repair_jobs") { db.collection("repair_jobs") }

    fun observeAllPayments(): Flow<List<PaymentRecord>> =
        observeQuery("payments") { db.collection("payments") }

    fun observeAllCommissionLedger(): Flow<List<CommissionEntry>> =
        observeQuery("commission_ledger") { db.collection("commission_ledger") }

    fun observeAllPayoutRequests(): Flow<List<PayoutRequest>> =
        observeQuery("payout_requests") { db.collection("payout_requests") }

    fun observeAllDisputes(): Flow<List<Dispute>> =
        observeQuery("disputes") { db.collection("disputes") }

    fun observeAuditLogs(): Flow<List<AuditLog>> =
        observeQuery("audit_logs") { db.collection("audit_logs") }

    fun observeManagers(): Flow<List<ManagerRecord>> =
        observeQuery("managers") { db.collection("managers") }

    fun observeActiveManagers(): Flow<List<ManagerRecord>> =
        observeQuery("managers") {
            db.collection("managers").whereEqualTo("status", ManagerStatus.ACTIVE.name)
        }

    fun observeCoAdmins(): Flow<List<CoAdminRecord>> =
        observeQuery("co_admins") { db.collection("co_admins") }

    fun observeVisitorSessions(): Flow<List<VisitorSession>> =
        observeQuery("visitor_sessions") { db.collection("visitor_sessions") }

    fun observeAnnouncements(): Flow<List<Announcement>> =
        observeQuery("announcements") { db.collection("announcements") }

    // --- CROSS-ROLE MESSAGING STREAMS ---
    fun observeParticipantConversations(uid: String): Flow<List<DirectConversation>> =
        observeQuery("conversations") {
            db.collection("conversations").whereArrayContains("participantIds", uid)
        }

    fun observeSupportConversations(): Flow<List<DirectConversation>> =
        observeQuery("conversations") {
            db.collection("conversations").whereEqualTo("channelType", ConversationChannelType.SUPPORT.name)
        }

    fun observeDirectMessages(conversationId: String): Flow<List<DirectMessage>> =
        observeQuery("conversations/$conversationId/messages") {
            db.collection("conversations").document(conversationId).collection("messages")
        }

    // --- PRODUCT MARKETPLACE & DEPARTMENTS STREAMS ---
    fun observeAllProducts(): Flow<List<ProductItem>> =
        observeQuery("products") { db.collection("products") }

    fun observeCustomerProductOrders(uid: String): Flow<List<ProductOrder>> =
        observeQuery("product_orders") {
            db.collection("product_orders").whereEqualTo("customerId", uid)
        }

    fun observeAllProductOrders(): Flow<List<ProductOrder>> =
        observeQuery("product_orders") { db.collection("product_orders") }

    fun observeTechnicianProductDeliveries(uid: String): Flow<List<ProductOrder>> =
        observeQuery("product_orders") {
            db.collection("product_orders").whereEqualTo("assignedTechnicianId", uid)
        }

    fun observeDepartments(): Flow<List<Department>> =
        observeQuery("departments") { db.collection("departments") }

    fun observeMarketplaceBanners(): Flow<List<MarketplaceBanner>> =
        observeQuery("marketplace_banners") { db.collection("marketplace_banners") }

    fun observeMyAffiliateProfile(uid: String): Flow<List<AffiliateProfile>> =
        observeQuery("affiliate_profiles") {
            db.collection("affiliate_profiles").whereEqualTo("ownerUid", uid)
        }

    fun observeMyAffiliateReferrals(uid: String): Flow<List<AffiliateReferral>> =
        observeQuery("affiliate_referrals") {
            db.collection("affiliate_referrals").whereEqualTo("referrerUid", uid)
        }

    fun observeAllAffiliateReferrals(): Flow<List<AffiliateReferral>> =
        observeQuery("affiliate_referrals") { db.collection("affiliate_referrals") }

    fun observeMyAffiliatePayoutRequests(uid: String): Flow<List<AffiliatePayoutRequest>> =
        observeQuery("affiliate_payout_requests") {
            db.collection("affiliate_payout_requests").whereEqualTo("affiliateUid", uid)
        }

    fun observeAllAffiliatePayoutRequests(): Flow<List<AffiliatePayoutRequest>> =
        observeQuery("affiliate_payout_requests") {
            db.collection("affiliate_payout_requests")
        }

    // --- PRODUCT REVIEWS, BRANCHES & PISOWIFI PARTNERS ---
    fun observeProductReviews(): Flow<List<ProductReview>> =
        observeQuery("product_reviews") { db.collection("product_reviews") }

    fun observeBranches(): Flow<List<Branch>> =
        observeQuery("branches") { db.collection("branches") }

    fun observeMyPisoWifiPartners(uid: String): Flow<List<PisoWifiPartner>> =
        observeQuery("pisowifi_partners") {
            db.collection("pisowifi_partners").whereEqualTo("customerUid", uid)
        }

    fun observeAllPisoWifiPartners(): Flow<List<PisoWifiPartner>> =
        observeQuery("pisowifi_partners") { db.collection("pisowifi_partners") }

    fun observeMyPartnerSalesLogs(uid: String): Flow<List<PartnerSalesLog>> =
        observeQuery("partner_sales_logs") {
            db.collection("partner_sales_logs").whereEqualTo("customerUid", uid)
        }

    fun observeAllPartnerSalesLogs(): Flow<List<PartnerSalesLog>> =
        observeQuery("partner_sales_logs") { db.collection("partner_sales_logs") }

    fun observePartnerDepartments(): Flow<List<PartnerDepartment>> =
        observeQuery("partner_departments") { db.collection("partner_departments") }

    fun observeMyPartnerPayouts(uid: String): Flow<List<PartnerPayout>> =
        observeQuery("partner_payouts") {
            db.collection("partner_payouts").whereEqualTo("customerUid", uid)
        }

    fun observeAllPartnerPayouts(): Flow<List<PartnerPayout>> =
        observeQuery("partner_payouts") { db.collection("partner_payouts") }

    fun observePartnerCollectors(): Flow<List<PartnerCollector>> =
        observeQuery("partner_collectors") { db.collection("partner_collectors") }

    fun observeAllPartnerCollections(): Flow<List<PartnerCollectionRecord>> =
        observeQuery("partner_collections") { db.collection("partner_collections") }

    fun observeMyPartnerCollections(uid: String): Flow<List<PartnerCollectionRecord>> =
        observeQuery("partner_collections") {
            db.collection("partner_collections").whereEqualTo("customerUid", uid)
        }

    // --- MUTATIONS ---
    suspend fun ensureUserProfile(
        uid: String,
        email: String,
        displayName: String,
        avatarUrl: String,
        isBootstrapAdmin: Boolean,
        preferredSignInRole: UserRole = UserRole.CUSTOMER,
        pendingRegName: String = "",
        pendingRegPhone: String = "",
        pendingRegCity: String = "",
        pendingRegAddress: String = "",
        hasPendingRegistration: Boolean = false
    ): Result<UserRole> = runFirestoreWrite(OperationType.CREATE, "users/$uid") {
        val emailId = if (email.isNotBlank()) RepairCategories.normalizeEmailId(email) else ""
        val isActiveCoAdmin = if (!isBootstrapAdmin && emailId.isNotBlank()) {
            runCatching {
                val coSnap = db.collection("co_admins").document(emailId).get().await()
                coSnap.exists() && coSnap.getString("status") == ManagerStatus.ACTIVE.name
            }.getOrDefault(false)
        } else {
            false
        }
        val isAdminDoc = if (!isBootstrapAdmin && !isActiveCoAdmin) {
            runCatching {
                db.collection("admins").document(uid).get().await().exists()
            }.getOrDefault(false)
        } else {
            true
        }
        val isActiveManager = if (!isAdminDoc && emailId.isNotBlank()) {
            runCatching {
                val mgrRef = db.collection("managers").document(emailId)
                val mgrSnap = mgrRef.get().await()
                val active = mgrSnap.exists() && mgrSnap.getString("status") == ManagerStatus.ACTIVE.name
                if (active && mgrSnap.getString("uid").isNullOrBlank()) {
                    mgrRef.update(
                        mapOf(
                            "uid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                active
            }.getOrDefault(false)
        } else {
            false
        }
        if (emailId.isNotBlank()) {
            runCatching {
                val colRef = db.collection("partner_collectors").document(emailId)
                val colSnap = colRef.get().await()
                val colActive = colSnap.exists() && colSnap.getString("status") == "ACTIVE"
                if (colActive && colSnap.getString("uid").isNullOrBlank()) {
                    colRef.update(
                        mapOf(
                            "uid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }
        val docRef = db.collection("users").document(uid)
        val existing = docRef.get().await()
        val existingRole = if (existing.exists()) existing.getString("role") else null

        val targetRole = when {
            isBootstrapAdmin || isAdminDoc || existingRole == UserRole.ADMIN.name -> UserRole.ADMIN.name
            isActiveCoAdmin -> UserRole.CO_ADMIN.name
            isActiveManager -> UserRole.MANAGER.name
            preferredSignInRole == UserRole.TECHNICIAN -> UserRole.TECHNICIAN.name
            else -> UserRole.CUSTOMER.name
        }

        val phoneNumber = auth.currentUser?.phoneNumber.orEmpty().trim()
        val resolvedName = pendingRegName.trim().ifBlank { displayName }
            .ifBlank { email.substringBefore("@").ifBlank { phoneNumber.ifBlank { "WiFast Customer" } } }
            .take(80)

        val myAffiliateCode = AffiliateCodeHelper.generateCodeForUid(uid)
        val generatedAccountNumber = AccountNumberHelper.generateForUid(uid)

        if (!existing.exists()) {
            docRef.set(
                mapOf(
                    "uid" to uid,
                    "email" to email.take(160),
                    "displayName" to resolvedName,
                    "phone" to pendingRegPhone.trim().ifBlank { phoneNumber }.take(30),
                    "address" to pendingRegAddress.trim().take(250),
                    "city" to pendingRegCity.trim().take(80),
                    "role" to targetRole,
                    "avatarUrl" to avatarUrl.take(500),
                    "photoBase64" to "",
                    "accountNumber" to generatedAccountNumber,
                    "affiliateCode" to myAffiliateCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val nonNullExisting = existingRole ?: UserRole.CUSTOMER.name
            val updates = mutableMapOf<String, Any>()
            val shouldUpdateRole = nonNullExisting != UserRole.ADMIN.name &&
                nonNullExisting != targetRole &&
                (targetRole in listOf(UserRole.CO_ADMIN.name, UserRole.MANAGER.name) ||
                    nonNullExisting in listOf(UserRole.CUSTOMER.name, UserRole.TECHNICIAN.name))
            if (shouldUpdateRole) {
                updates["role"] = targetRole
            }
            if (existing.getString("affiliateCode").isNullOrBlank()) {
                updates["affiliateCode"] = myAffiliateCode
            }
            if (existing.getString("accountNumber").isNullOrBlank()) {
                updates["accountNumber"] = generatedAccountNumber
            }
            if (existing.getString("phone").isNullOrBlank() && phoneNumber.isNotBlank()) {
                updates["phone"] = phoneNumber.take(30)
            }
            if (hasPendingRegistration) {
                if (pendingRegName.isNotBlank()) updates["displayName"] = pendingRegName.trim().take(80)
                if (pendingRegPhone.isNotBlank()) updates["phone"] = pendingRegPhone.trim().take(30)
                if (pendingRegCity.isNotBlank()) updates["city"] = pendingRegCity.trim().take(80)
                if (pendingRegAddress.isNotBlank()) updates["address"] = pendingRegAddress.trim().take(250)
            }
            if (updates.isNotEmpty()) {
                updates["updatedAt"] = FieldValue.serverTimestamp()
                docRef.update(updates).await()
            }
        }
        val activeAffiliateCode = existing.getString("affiliateCode")?.takeIf { it.isNotBlank() } ?: myAffiliateCode
        runCatching {
            val affRef = db.collection("affiliate_profiles").document(activeAffiliateCode)
            if (!affRef.get().await().exists()) {
                affRef.set(
                    mapOf(
                        "code" to activeAffiliateCode,
                        "ownerUid" to uid,
                        "ownerName" to resolvedName,
                        "ownerRole" to targetRole,
                        "clickCount" to 0L,
                        "signInCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        if (isBootstrapAdmin) {
            val adminRef = db.collection("admins").document(uid)
            if (!adminRef.get().await().exists()) {
                adminRef.set(
                    mapOf(
                        "uid" to uid,
                        "email" to email.take(160),
                        "displayName" to displayName.ifBlank { "WiFast Admin" }.take(80),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val configRef = db.collection("platform_settings").document("config")
            val existingCfg = configRef.get().await()
            if (!existingCfg.exists()) {
                configRef.set(
                    mapOf(
                        "commissionRatePercent" to 20L,
                        "paymentMethods" to listOf("Cash", "GCash", "Bank Transfer"),
                        "requireCustomerQuotationApproval" to true,
                        "gcashMerchantName" to "WiFast Network Philippines",
                        "gcashMerchantNumber" to "",
                        "facebookPageUrl" to "https://www.facebook.com/WiFastRepairHub",
                        "appInviteBaseUrl" to AffiliateCodeHelper.APP_INVITE_BASE_URL,
                        "productShareBaseUrl" to AffiliateCodeHelper.PRODUCT_SHARE_BASE_URL,
                        "deliveryBaseFeeCentavos" to 0L,
                        "deliveryPerKmFeeCentavos" to 1500L,
                        "defaultLaborCentavos" to 70000L,
                        "affiliateFlatCommissionCentavos" to 5000L,
                        "affiliateRepairPercent" to 5L,
                        "affiliateProductPercent" to 5L,
                        "affiliateAppBonusCentavos" to 5000L,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val curApp = existingCfg.getString("appInviteBaseUrl").orEmpty()
                val curProd = existingCfg.getString("productShareBaseUrl").orEmpty()
                val nextApp = AffiliateCodeHelper.normalizeBrowserUrl(curApp, AffiliateCodeHelper.APP_INVITE_BASE_URL).take(300)
                val nextProd = AffiliateCodeHelper.normalizeBrowserUrl(curProd, AffiliateCodeHelper.PRODUCT_SHARE_BASE_URL).take(300)
                if (nextApp != curApp || nextProd != curProd) {
                    configRef.update(
                        mapOf(
                            "appInviteBaseUrl" to nextApp,
                            "productShareBaseUrl" to nextProd,
                            "updatedBy" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        } else if (hasPendingRegistration && preferredSignInRole == UserRole.MANAGER &&
            !isAdminDoc && !isActiveCoAdmin && !isActiveManager && emailId.isNotBlank()
        ) {
            runCatching {
                val mgrRef = db.collection("managers").document(emailId)
                val mgrSnap = mgrRef.get().await()
                val notes = listOf(pendingRegCity.trim(), pendingRegAddress.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                    .ifBlank { "Applied at sign-in" }
                    .take(200)
                if (!mgrSnap.exists()) {
                    mgrRef.set(
                        mapOf(
                            "email" to email.trim().lowercase().take(160),
                            "displayName" to resolvedName,
                            "phone" to pendingRegPhone.trim().take(30),
                            "notes" to notes,
                            "status" to ManagerStatus.PENDING.name,
                            "uid" to uid,
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }
        UserRole.fromRaw(targetRole)
    }

    suspend fun updateOwnAccountRole(targetRole: UserRole): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val safeRole = if (targetRole == UserRole.TECHNICIAN) UserRole.TECHNICIAN else UserRole.CUSTOMER
        return runFirestoreWrite(OperationType.UPDATE, "users/$uid") {
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            val current = snap.getString("role") ?: UserRole.CUSTOMER.name
            if (snap.exists() && current in listOf(UserRole.CUSTOMER.name, UserRole.TECHNICIAN.name) && current != safeRole.name) {
                ref.update(
                    mapOf(
                        "role" to safeRole.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        phone: String,
        address: String,
        city: String,
        email: String = "",
        photoBase64: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "users/$uid") {
            require(displayName.trim().isNotEmpty()) { "Display name is required." }
            val cleanEmail = email.trim().take(160)
            if (cleanEmail.isNotEmpty()) {
                require(cleanEmail.contains("@") && cleanEmail.contains(".")) {
                    "Please enter a valid email address."
                }
            }
            val updates = mutableMapOf<String, Any>(
                "displayName" to displayName.trim().take(80),
                "phone" to phone.trim().take(30),
                "address" to address.trim().take(250),
                "city" to city.trim().take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanEmail.isNotEmpty()) {
                updates["email"] = cleanEmail
            }
            if (photoBase64 != null) {
                require(photoBase64.length <= 200_000) { "Profile photo is too large. Please pick a smaller image." }
                updates["photoBase64"] = photoBase64
            }
            db.collection("users").document(uid).update(updates).await()
        }
    }

    suspend fun registerAsTechnician(
        displayName: String,
        phone: String,
        address: String,
        serviceArea: String,
        specialties: List<String>,
        bio: String,
        govIdType: String,
        govIdNumber: String,
        verificationDocBase64: String,
        photoBase64: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "technicians/$uid") {
            require(displayName.trim().length in 1..80) { "Full name is required." }
            require(phone.trim().length >= 5) { "Valid phone number is required." }
            require(address.trim().length >= 3) { "Address is required." }
            require(serviceArea.trim().length >= 2) { "Service area is required." }
            require(specialties.isNotEmpty()) { "Select at least one repair specialty." }
            require(govIdType.trim().length >= 2 && govIdNumber.trim().length >= 3) {
                "Government ID type and number are required."
            }

            val batch = db.batch()
            val techRef = db.collection("technicians").document(uid)
            val existingTech = techRef.get().await()
            if (!existingTech.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "techId" to uid,
                    "displayName" to displayName.trim().take(80),
                    "serviceArea" to serviceArea.trim().take(120),
                    "specialties" to specialties.take(12),
                    "bio" to bio.trim().take(500),
                    "phone" to phone.trim().take(30),
                    "isOnline" to true,
                    "availabilityUpdatedAt" to FieldValue.serverTimestamp(),
                    "approvalStatus" to TechApprovalStatus.PENDING.name,
                    "ratingAvg" to 0.0,
                    "ratingCount" to 0L,
                    "completedJobsCount" to 0L,
                    "lastReviewJobId" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (photoBase64.isNotBlank()) {
                    payload["photoBase64"] = photoBase64
                }
                batch.set(techRef, payload)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to displayName.trim().take(80),
                    "serviceArea" to serviceArea.trim().take(120),
                    "specialties" to specialties.take(12),
                    "bio" to bio.trim().take(500),
                    "phone" to phone.trim().take(30),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (photoBase64.isNotBlank()) {
                    updates["photoBase64"] = photoBase64
                }
                batch.update(techRef, updates)
            }

            val verRef = techRef.collection("private").document("verification")
            val existingVer = verRef.get().await()
            if (!existingVer.exists()) {
                batch.set(
                    verRef,
                    mapOf(
                        "techId" to uid,
                        "phone" to phone.trim().take(30),
                        "address" to address.trim().take(250),
                        "govIdType" to govIdType.trim().take(60),
                        "govIdNumber" to govIdNumber.trim().take(60),
                        "verificationDocBase64" to verificationDocBase64,
                        "rejectionReason" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    verRef,
                    mapOf(
                        "phone" to phone.trim().take(30),
                        "address" to address.trim().take(250),
                        "govIdType" to govIdType.trim().take(60),
                        "govIdNumber" to govIdNumber.trim().take(60),
                        "verificationDocBase64" to verificationDocBase64,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun createRepairJob(
        customerName: String,
        category: String,
        deviceModel: String,
        problemDescription: String,
        cityArea: String,
        fullAddress: String,
        contactPhone: String,
        preferredSchedule: String,
        preferredDateMillis: Long = 0L,
        customerLatitude: Double? = null,
        customerLongitude: Double? = null,
        initialPhotosBase64: List<String>,
        commissionRatePercent: Long,
        departmentId: String = "",
        referralCodeInput: String = "",
        estimatedCostCentavos: Long = 0L,
        affiliateRepairPercent: Long = 5L,
        affiliateFlatCommissionCentavos: Long = 5000L,
        qrMachineCode: String = ""
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val jobRef = db.collection("repair_jobs").document()
        return runFirestoreWrite(OperationType.CREATE, jobRef.path) {
            require(deviceModel.trim().isNotEmpty()) { "Device or equipment info is required." }
            require(problemDescription.trim().length >= 5) { "Describe the problem (at least 5 characters)." }
            require(cityArea.trim().length >= 2) { "City / Barangay area is required." }
            require(fullAddress.trim().length >= 3) { "Complete address is required." }
            require(contactPhone.trim().length >= 5) { "Contact phone number is required." }

            val userStoredCode = runCatching {
                db.collection("users").document(uid).get().await().getString("referredByCode").orEmpty()
            }.getOrDefault("")
            val effectiveInput = referralCodeInput.ifBlank { userStoredCode }
            val normalizedRefCode = AffiliateCodeHelper.extractCodeFromInput(effectiveInput)
            var resolvedReferrer: AffiliateProfile? = null
            if (normalizedRefCode.isNotBlank()) {
                val snap = db.collection("affiliate_profiles").document(normalizedRefCode).get().await()
                val prof = snap.toObject(AffiliateProfile::class.java)
                if (referralCodeInput.isNotBlank()) {
                    require(prof != null && snap.exists()) {
                        "Referral ID '$normalizedRefCode' was not found. Leave blank or verify the ID."
                    }
                    require(prof.ownerUid != uid) { "You cannot apply your own Affiliate ID." }
                }
                if (prof != null && snap.exists() && prof.ownerUid != uid) {
                    resolvedReferrer = prof
                }
            }

            val allDepts = runCatching {
                db.collection("departments").get().await().documents.mapNotNull { doc ->
                    doc.toObject(Department::class.java)?.copy(id = doc.id)
                }
            }.getOrDefault(emptyList())
            val allBranches = runCatching {
                db.collection("branches").get().await().documents.mapNotNull { doc ->
                    doc.toObject(Branch::class.java)?.copy(id = doc.id)
                }
            }.getOrDefault(emptyList())
            val allManagers = runCatching {
                db.collection("managers")
                    .whereEqualTo("status", ManagerStatus.ACTIVE.name)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { doc -> doc.toObject(ManagerRecord::class.java)?.copy(id = doc.id) }
            }.getOrDefault(emptyList())

            val resolution = CityDepartmentRouter.resolveDepartmentAndBranchForRepair(
                cityArea = cityArea,
                fullAddress = fullAddress,
                category = category,
                departments = allDepts,
                branches = allBranches,
                explicitDepartmentId = departmentId
            )

            val codeNum = Random.nextInt(1000, 9999)
            val jobCode = "WF-2026-$codeNum"
            val jobPayload = mutableMapOf<String, Any>(
                "jobCode" to jobCode,
                "customerId" to uid,
                "customerName" to customerName.trim().ifBlank { "Customer" }.take(80),
                "category" to category.take(80),
                "deviceModel" to deviceModel.trim().take(120),
                "problemDescription" to problemDescription.trim().take(1500),
                "cityArea" to cityArea.trim().take(120),
                "preferredSchedule" to preferredSchedule.trim().ifBlank { "Flexible" }.take(120),
                "status" to JobStatus.PENDING.name,
                "technicianId" to "",
                "technicianName" to "",
                "requestedTechnicianId" to "",
                "requestedTechnicianName" to "",
                "managerApprovalStatus" to "NONE",
                "assignedByManagerId" to "",
                "departmentId" to resolution.departmentId.trim().take(128),
                "branchId" to resolution.branchId.trim().take(128),
                "activeQuotationId" to "",
                "quotedLaborCentavos" to 0L,
                "quotedPartsCentavos" to 0L,
                "quotedTravelCentavos" to 0L,
                "quotedOtherCentavos" to 0L,
                "quotedTotalCentavos" to 0L,
                "paymentStatus" to PaymentStatus.UNPAID.name,
                "paidAmountCentavos" to 0L,
                "commissionRatePercent" to commissionRatePercent.coerceIn(0L, 50L),
                "commissionCentavos" to 0L,
                "technicianEarningsCentavos" to 0L,
                "hasReview" to false,
                "warrantyDays" to PisoWifiPartnerHelper.STANDARD_WARRANTY_DAYS,
                "memberUids" to listOf(uid),
                "latestNotes" to "Submitted for Manager review and technician assignment.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (qrMachineCode.trim().isNotBlank()) {
                jobPayload["qrMachineCode"] = qrMachineCode.trim().take(80)
            }
            if (resolvedReferrer != null) {
                jobPayload["referredByCode"] = resolvedReferrer.code
                jobPayload["referredByUid"] = resolvedReferrer.ownerUid
            }
            if (preferredDateMillis > 0L) {
                jobPayload["preferredDateMillis"] = preferredDateMillis
            }
            if (customerLatitude != null && customerLongitude != null) {
                jobPayload["customerLatitude"] = customerLatitude.coerceIn(-90.0, 90.0)
                jobPayload["customerLongitude"] = customerLongitude.coerceIn(-180.0, 180.0)
            }

            val activeManagerUids = CityDepartmentRouter.resolveManagerRecipientUids(
                departmentId = resolution.departmentId,
                department = resolution.department,
                departments = allDepts,
                managers = allManagers,
                excludeUid = uid
            )

            val batch = db.batch()
            batch.set(jobRef, jobPayload)
            batch.set(
                jobRef.collection("private").document("contact"),
                mapOf(
                    "jobId" to jobRef.id,
                    "customerId" to uid,
                    "contactPhone" to contactPhone.trim().take(30),
                    "fullAddress" to fullAddress.trim().take(250),
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            initialPhotosBase64.take(4).forEachIndexed { idx, encoded ->
                val photoRef = jobRef.collection("photos").document()
                batch.set(
                    photoRef,
                    mapOf(
                        "jobId" to jobRef.id,
                        "uploaderId" to uid,
                        "uploaderName" to customerName.trim().ifBlank { "Customer" }.take(80),
                        "uploaderRole" to UserRole.CUSTOMER.name,
                        "stage" to PhotoStage.CUSTOMER_PROBLEM.name,
                        "caption" to "Problem photo #${idx + 1}",
                        "imageBase64" to encoded,
                        "mimeType" to "image/jpeg",
                        "memberUids" to listOf(uid),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            activeManagerUids.forEach { mgrUid ->
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to mgrUid,
                        "title" to "New Job Order ($jobCode)",
                        "body" to "${category.take(60)} in ${cityArea.take(60)} needs Manager review & assignment.",
                        "type" to "NEW_JOB_PENDING",
                        "relatedJobId" to jobRef.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (resolvedReferrer != null) {
                val safeAmt = estimatedCostCentavos.coerceAtLeast(0L)
                val useFlat = affiliateFlatCommissionCentavos > 0L
                val safePct = if (useFlat) 0L else affiliateRepairPercent.coerceIn(0L, 50L)
                val estCommission = if (useFlat) {
                    affiliateFlatCommissionCentavos.coerceIn(0L, 1_000_000L)
                } else {
                    AffiliateCodeHelper.computeCommissionCentavos(safeAmt, safePct)
                }
                batch.set(
                    db.collection("affiliate_referrals").document("repair_${jobRef.id}"),
                    mapOf(
                        "referrerUid" to resolvedReferrer.ownerUid,
                        "referrerCode" to resolvedReferrer.code,
                        "referrerName" to resolvedReferrer.ownerName.ifBlank { "Partner" }.take(80),
                        "referrerRole" to resolvedReferrer.ownerRole,
                        "referredUid" to uid,
                        "referredName" to customerName.trim().ifBlank { "Customer" }.take(80),
                        "referralType" to AffiliateReferralType.REPAIR_JOB.name,
                        "relatedEntityId" to jobRef.id,
                        "relatedCode" to jobCode,
                        "transactionAmountCentavos" to safeAmt,
                        "commissionPercent" to safePct,
                        "commissionCentavos" to estCommission,
                        "status" to AffiliateReferralStatus.PENDING.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            jobRef.id
        }
    }

    suspend fun acceptOpenJob(job: RepairJob, techName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            require(job.status == JobStatus.OPEN.name) { "Job is no longer open for acceptance." }
            require(job.technicianId.isBlank()) { "A technician is already assigned to this job." }
            val safeTechName = techName.trim().ifBlank { "Technician" }.take(80)
            val allDepts = runCatching {
                db.collection("departments").get().await().documents.mapNotNull { doc ->
                    doc.toObject(Department::class.java)?.copy(id = doc.id)
                }
            }.getOrDefault(emptyList())
            val allManagers = runCatching {
                db.collection("managers")
                    .whereEqualTo("status", ManagerStatus.ACTIVE.name)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { doc -> doc.toObject(ManagerRecord::class.java)?.copy(id = doc.id) }
            }.getOrDefault(emptyList())
            val activeManagerUids = CityDepartmentRouter.resolveManagerRecipientUids(
                departmentId = job.departmentId,
                departments = allDepts,
                managers = allManagers,
                excludeUid = uid
            )

            val batch = db.batch()
            val jobRef = db.collection("repair_jobs").document(job.id)
            batch.update(
                jobRef,
                mapOf(
                    "requestedTechnicianId" to uid,
                    "requestedTechnicianName" to safeTechName,
                    "managerApprovalStatus" to "PENDING",
                    "latestNotes" to "$safeTechName accepted job order (awaiting Manager approval).",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to job.customerId,
                    "title" to "Technician Request (${job.jobCode})",
                    "body" to "$safeTechName requested your ${job.category} job. Pending Manager approval.",
                    "type" to "JOB_CLAIM_PENDING",
                    "relatedJobId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            activeManagerUids.forEach { mgrUid ->
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to mgrUid,
                        "title" to "Approve Tech Claim (${job.jobCode})",
                        "body" to "$safeTechName requested to accept ${job.category} in ${job.cityArea}. Tap to review.",
                        "type" to "TECH_CLAIM_APPROVAL",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun updateJobStatusAsTechnician(
        job: RepairJob,
        nextStatus: JobStatus,
        notes: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            require(job.technicianId == uid) { "Only the assigned technician can update this job." }
            val current = JobStatus.fromRaw(job.status)
            val allowed = WorkflowEngine.allowedNextStatusesForTechnician(current, job.paymentStatus)
            require(nextStatus in allowed || nextStatus == current) {
                "Invalid workflow transition from ${current.label} to ${nextStatus.label}."
            }
            val batch = db.batch()
            val jobRef = db.collection("repair_jobs").document(job.id)
            val jobUpdates = mutableMapOf<String, Any>(
                "status" to nextStatus.name,
                "latestNotes" to notes.trim().ifBlank { "Status updated to ${nextStatus.label}." }.take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (nextStatus == JobStatus.COMPLETED) {
                jobUpdates["completedAtMillis"] = System.currentTimeMillis()
                jobUpdates["warrantyDays"] = job.warrantyDays.coerceAtLeast(30L)
            }
            batch.update(jobRef, jobUpdates)
            if (nextStatus == JobStatus.COMPLETED && job.quotedTotalCentavos > 0L) {
                val ledgerRef = db.collection("commission_ledger").document(job.id)
                if (!ledgerRef.get().await().exists()) {
                    val calc = CommissionCalculator.calculate(
                        laborCentavos = job.quotedLaborCentavos,
                        partsCentavos = job.quotedPartsCentavos + job.extraPartsCentavos,
                        travelCentavos = job.quotedTravelCentavos,
                        otherCentavos = job.quotedOtherCentavos,
                        commissionRatePercent = job.commissionRatePercent,
                        discountCentavos = job.discountCentavos
                    )
                    batch.set(
                        ledgerRef,
                        mapOf(
                            "jobId" to job.id,
                            "jobCode" to job.jobCode,
                            "customerId" to job.customerId,
                            "technicianId" to uid,
                            "technicianName" to job.technicianName,
                            "category" to job.category,
                            "laborCentavos" to calc.laborCentavos,
                            "partsCentavos" to calc.partsCentavos,
                            "travelCentavos" to calc.travelCentavos,
                            "otherCentavos" to calc.otherCentavos,
                            "discountCentavos" to calc.discountCentavos,
                            "discountReason" to job.discountReason.trim().take(300),
                            "totalCustomerChargeCentavos" to calc.totalCustomerChargeCentavos,
                            "commissionRatePercent" to calc.commissionRatePercent,
                            "commissionCentavos" to calc.commissionCentavos,
                            "technicianLaborEarningsCentavos" to calc.technicianLaborEarningsCentavos,
                            "technicianTotalPayableCentavos" to calc.technicianTotalPayableCentavos,
                            "settlementStatus" to SettlementStatus.UNSETTLED.name,
                            "payoutRequestId" to "",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            if (nextStatus == JobStatus.COMPLETED) {
                val affRef = db.collection("affiliate_referrals").document("repair_${job.id}")
                val affSnap = runCatching { affRef.get().await() }.getOrNull()
                if (affSnap != null && affSnap.exists()) {
                    val pct = (affSnap.getLong("commissionPercent") ?: 0L).coerceIn(0L, 50L)
                    val amt = job.quotedTotalCentavos.coerceAtLeast(affSnap.getLong("transactionAmountCentavos") ?: 0L)
                    val existingComm = (affSnap.getLong("commissionCentavos") ?: 0L).coerceAtLeast(0L)
                    val comm = if (pct == 0L && existingComm > 0L) {
                        existingComm
                    } else {
                        AffiliateCodeHelper.computeCommissionCentavos(amt, pct)
                    }
                    batch.update(
                        affRef,
                        mapOf(
                            "transactionAmountCentavos" to amt,
                            "commissionCentavos" to comm,
                            "status" to AffiliateReferralStatus.APPROVED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            if (nextStatus == JobStatus.COMPLETED) {
                applyTechnicianRewardToBatch(
                    batch = batch,
                    techId = uid,
                    rewardKey = job.id,
                    deltaPoints = TechnicianRewardHelper.JOB_COMPLETION_POINTS,
                    incrementCompleted = true,
                    isJobCompletion = true
                )
            }
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to job.customerId,
                    "title" to "Repair Update: ${nextStatus.label}",
                    "body" to "${job.jobCode}: ${notes.trim().ifBlank { nextStatus.label }}",
                    "type" to if (nextStatus == JobStatus.COMPLETED) "JOB_COMPLETED" else "PROGRESS_UPDATE",
                    "relatedJobId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun updateRepairFieldTrackingStatus(
        job: RepairJob,
        trackingStatus: FieldTrackingStatus,
        note: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            require(job.technicianId == uid) { "Only the assigned technician can broadcast field arrival updates." }
            val current = JobStatus.fromRaw(job.status)
            require(current != JobStatus.CLOSED && current != JobStatus.CANCELLED) {
                "Cannot update field arrival on a ${current.label.lowercase()} job order."
            }
            val cleanNote = note.trim().ifBlank {
                when (trackingStatus) {
                    FieldTrackingStatus.ON_THE_WAY -> "${job.technicianName.ifBlank { "Your technician" }} is on the way to your location."
                    FieldTrackingStatus.NEAR_LOCATION -> "${job.technicianName.ifBlank { "Your technician" }} is near your location."
                    FieldTrackingStatus.ARRIVED -> "${job.technicianName.ifBlank { "Your technician" }} has arrived at your location."
                    FieldTrackingStatus.NONE -> "Field tracking reset to scheduled."
                }
            }.take(300)
            val title = "${job.jobCode}: ${trackingStatus.label}".take(120)
            val batch = db.batch()
            batch.update(
                db.collection("repair_jobs").document(job.id),
                mapOf(
                    "fieldTrackingStatus" to trackingStatus.name,
                    "fieldTrackingNote" to cleanNote,
                    "fieldTrackingUpdatedAt" to FieldValue.serverTimestamp(),
                    "latestNotes" to "[Live Status: ${trackingStatus.label}] $cleanNote".take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to job.customerId,
                    "title" to title,
                    "body" to cleanNote.take(400),
                    "type" to "FIELD_TRACKING_UPDATE",
                    "relatedJobId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (trackingStatus != FieldTrackingStatus.NONE) {
                batch.set(
                    db.collection("push_outbox").document(),
                    mapOf(
                        "targetUid" to job.customerId,
                        "senderUid" to uid,
                        "title" to title,
                        "body" to cleanNote.take(400),
                        "eventType" to "FIELD_${trackingStatus.name}",
                        "relatedId" to job.id,
                        "status" to "QUEUED",
                        "channel" to "FCM",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun updateJobScheduleAndRemarksAsTechnician(
        job: RepairJob,
        scheduleStatus: JobScheduleStatus,
        preferredDateMillis: Long,
        preferredSchedule: String,
        rescheduledByCustomer: Boolean,
        remarks: String
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            require(job.technicianId == uid) { "Only the assigned technician can update schedule or remarks." }
            val current = JobStatus.fromRaw(job.status)
            require(current != JobStatus.CLOSED && current != JobStatus.CANCELLED) {
                "Cannot update schedule on a ${current.label.lowercase()} job order."
            }
            val cleanedRemarks = remarks.trim().take(500)
            val returnToOpen = WorkflowEngine.shouldReturnJobToOpenOnScheduleChange(
                isTechnicianActor = true,
                scheduleStatus = scheduleStatus,
                rescheduledByCustomer = rescheduledByCustomer
            )
            if (returnToOpen) {
                require(cleanedRemarks.isNotEmpty()) {
                    "Please enter remarks explaining why the job order is ${scheduleStatus.label.lowercase()}."
                }
            }
            val effectiveSchedule = preferredSchedule.trim().ifBlank { job.preferredSchedule }.take(120)
            val summaryNote = buildString {
                append("[${scheduleStatus.label}] ")
                if (rescheduledByCustomer) append("Rescheduled by customer • ")
                append(effectiveSchedule)
                if (cleanedRemarks.isNotBlank()) {
                    append(" — Remarks: ")
                    append(cleanedRemarks)
                }
                if (returnToOpen) {
                    append(" • Returned to Open Jobs Board")
                }
            }.take(1000)

            val updates = mutableMapOf<String, Any>(
                "scheduleStatus" to scheduleStatus.name,
                "scheduleRemarks" to cleanedRemarks,
                "rescheduledByCustomer" to rescheduledByCustomer,
                "preferredSchedule" to effectiveSchedule,
                "latestNotes" to summaryNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (preferredDateMillis > 0L) {
                updates["preferredDateMillis"] = preferredDateMillis
            }
            if (returnToOpen) {
                updates["status"] = JobStatus.OPEN.name
                updates["technicianId"] = ""
                updates["technicianName"] = ""
                updates["requestedTechnicianId"] = ""
                updates["requestedTechnicianName"] = ""
                updates["managerApprovalStatus"] = "NONE"
                updates["fieldTrackingStatus"] = FieldTrackingStatus.NONE.name
                updates["fieldTrackingNote"] = ""
                if (job.customerId.isNotBlank()) {
                    updates["memberUids"] = listOf(job.customerId)
                }
            }

            val batch = db.batch()
            batch.update(db.collection("repair_jobs").document(job.id), updates)
            if (returnToOpen && job.customerId.isNotBlank()) {
                batch.update(
                    db.collection("repair_jobs")
                        .document(job.id)
                        .collection("private")
                        .document("contact"),
                    mapOf(
                        "memberUids" to listOf(job.customerId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val notifType = if (returnToOpen) "NEW_JOB_OPEN" else "PROGRESS_UPDATE"
            val notifTitle = if (returnToOpen) {
                "${scheduleStatus.label} — Returned to Open Jobs (${job.jobCode})".take(120)
            } else {
                "${scheduleStatus.label}: ${job.jobCode}".take(120)
            }
            if (job.customerId.isNotBlank() && job.customerId != uid) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.customerId,
                        "title" to notifTitle,
                        "body" to summaryNote.take(400),
                        "type" to notifType,
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (returnToOpen && job.assignedByManagerId.isNotBlank() && job.assignedByManagerId != uid && job.assignedByManagerId != job.customerId) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.assignedByManagerId,
                        "title" to "${job.jobCode} returned to Open Jobs".take(120),
                        "body" to summaryNote.take(400),
                        "type" to "NEW_JOB_OPEN",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            returnToOpen
        }
    }

    suspend fun submitQuotation(
        job: RepairJob,
        techName: String,
        existingQuotations: List<Quotation>,
        laborCentavos: Long,
        partsCentavos: Long,
        travelCentavos: Long,
        otherCentavos: Long,
        notes: String,
        estimatedCompletion: String,
        commissionRatePercent: Long,
        requireCustomerApproval: Boolean,
        discountCentavos: Long = 0L,
        discountReason: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "repair_jobs/${job.id}/quotations") {
            require(job.technicianId == uid) { "Only the assigned technician can submit a quotation." }
            require(estimatedCompletion.trim().isNotEmpty()) { "Estimated completion time is required." }

            val calc = CommissionCalculator.calculate(
                laborCentavos = laborCentavos,
                partsCentavos = partsCentavos,
                travelCentavos = travelCentavos,
                otherCentavos = otherCentavos,
                commissionRatePercent = commissionRatePercent,
                discountCentavos = discountCentavos
            )
            val cleanDiscountReason = discountReason.trim().take(300)
            val nextVersion = (existingQuotations.maxOfOrNull { it.version } ?: 0L) + 1L
            val jobRef = db.collection("repair_jobs").document(job.id)
            val quoteRef = jobRef.collection("quotations").document()
            val batch = db.batch()

            existingQuotations.filter { it.approvalStatus == QuotationStatus.PENDING.name }.forEach { old ->
                batch.update(
                    jobRef.collection("quotations").document(old.id),
                    mapOf(
                        "approvalStatus" to QuotationStatus.SUPERSEDED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val quoteStatus = QuotationStatus.PENDING.name
            val nextJobStatus = if (requireCustomerApproval) {
                JobStatus.AWAITING_APPROVAL.name
            } else {
                JobStatus.QUOTATION_SUBMITTED.name
            }

            batch.set(
                quoteRef,
                mapOf(
                    "jobId" to job.id,
                    "customerId" to job.customerId,
                    "technicianId" to uid,
                    "technicianName" to techName.trim().ifBlank { "Technician" }.take(80),
                    "version" to nextVersion,
                    "laborCentavos" to calc.laborCentavos,
                    "partsCentavos" to calc.partsCentavos,
                    "travelCentavos" to calc.travelCentavos,
                    "otherCentavos" to calc.otherCentavos,
                    "discountCentavos" to calc.discountCentavos,
                    "discountReason" to cleanDiscountReason,
                    "totalCentavos" to calc.totalCustomerChargeCentavos,
                    "notes" to notes.trim().take(1000),
                    "estimatedCompletion" to estimatedCompletion.trim().take(120),
                    "approvalStatus" to quoteStatus,
                    "rejectionReason" to "",
                    "memberUids" to job.memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.update(
                jobRef,
                mapOf(
                    "status" to nextJobStatus,
                    "activeQuotationId" to quoteRef.id,
                    "quotedLaborCentavos" to calc.laborCentavos,
                    "quotedPartsCentavos" to calc.partsCentavos,
                    "extraPartsCentavos" to 0L,
                    "extraPartsDescription" to "",
                    "quotedTravelCentavos" to calc.travelCentavos,
                    "quotedOtherCentavos" to calc.otherCentavos,
                    "discountCentavos" to calc.discountCentavos,
                    "discountReason" to cleanDiscountReason,
                    "quotedTotalCentavos" to calc.totalCustomerChargeCentavos,
                    "commissionRatePercent" to calc.commissionRatePercent,
                    "commissionCentavos" to calc.commissionCentavos,
                    "technicianEarningsCentavos" to calc.technicianTotalPayableCentavos,
                    "latestNotes" to "Quotation v$nextVersion submitted.",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to job.customerId,
                    "title" to "Quotation Ready (${job.jobCode})",
                    "body" to "Quotation v$nextVersion submitted by $techName. Please review and approve.",
                    "type" to "QUOTATION_SUBMITTED",
                    "relatedJobId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun updateCustomerInvoiceAsTechnician(
        job: RepairJob,
        laborCentavos: Long,
        basePartsCentavos: Long,
        extraPartsCentavos: Long,
        extraPartsDescription: String,
        travelCentavos: Long,
        otherCentavos: Long,
        notes: String,
        discountCentavos: Long = job.discountCentavos,
        discountReason: String = job.discountReason
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            require(job.technicianId == uid) { "Only the assigned technician can update the customer invoice." }
            val current = JobStatus.fromRaw(job.status)
            require(current != JobStatus.CLOSED && current != JobStatus.CANCELLED) {
                "Cannot edit invoice on a ${current.label.lowercase()} job order."
            }
            val safeLabor = laborCentavos.coerceAtLeast(0L)
            val safeBaseParts = basePartsCentavos.coerceAtLeast(0L)
            val safeExtraParts = extraPartsCentavos.coerceAtLeast(0L)
            val safeTravel = travelCentavos.coerceAtLeast(0L)
            val safeOther = otherCentavos.coerceAtLeast(0L)
            val cleanExtraDesc = extraPartsDescription.trim().take(400)
            val cleanDiscountReason = discountReason.trim().take(300)
            if (safeExtraParts > 0L) {
                require(cleanExtraDesc.isNotEmpty()) {
                    "Please describe the additional replacement parts added to the invoice."
                }
            }
            val calc = CommissionCalculator.calculate(
                laborCentavos = safeLabor,
                partsCentavos = safeBaseParts + safeExtraParts,
                travelCentavos = safeTravel,
                otherCentavos = safeOther,
                commissionRatePercent = job.commissionRatePercent,
                discountCentavos = discountCentavos
            )
            require(calc.totalCustomerChargeCentavos > 0L) {
                "Invoice total amount to pay must be greater than ₱0.00."
            }
            val summaryNote = buildString {
                append("Customer invoice updated: ")
                append(CurrencyFormatter.formatCentavos(calc.totalCustomerChargeCentavos))
                if (safeExtraParts > 0L) {
                    append(" (incl. extra parts ")
                    append(CurrencyFormatter.formatCentavos(safeExtraParts))
                    append(": ")
                    append(cleanExtraDesc)
                    append(")")
                }
                if (calc.discountCentavos > 0L) {
                    append(" [Discount -")
                    append(CurrencyFormatter.formatCentavos(calc.discountCentavos))
                    if (cleanDiscountReason.isNotBlank()) {
                        append(": ")
                        append(cleanDiscountReason)
                    }
                    append("]")
                }
                if (notes.isNotBlank()) {
                    append(" — ")
                    append(notes.trim())
                }
            }.take(1000)

            val jobRef = db.collection("repair_jobs").document(job.id)
            val batch = db.batch()
            batch.update(
                jobRef,
                mapOf(
                    "quotedLaborCentavos" to safeLabor,
                    "quotedPartsCentavos" to safeBaseParts,
                    "extraPartsCentavos" to safeExtraParts,
                    "extraPartsDescription" to cleanExtraDesc,
                    "quotedTravelCentavos" to safeTravel,
                    "quotedOtherCentavos" to safeOther,
                    "discountCentavos" to calc.discountCentavos,
                    "discountReason" to cleanDiscountReason,
                    "quotedTotalCentavos" to calc.totalCustomerChargeCentavos,
                    "commissionCentavos" to calc.commissionCentavos,
                    "technicianEarningsCentavos" to calc.technicianTotalPayableCentavos,
                    "latestNotes" to summaryNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to job.customerId,
                    "title" to "Invoice Updated (${job.jobCode})".take(120),
                    "body" to summaryNote.take(400),
                    "type" to "INVOICE_UPDATED",
                    "relatedJobId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun respondToQuotation(
        job: RepairJob,
        quotation: Quotation,
        approve: Boolean,
        rejectionReason: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}/quotations/${quotation.id}") {
            require(job.customerId == uid) { "Only the job owner can approve or reject quotations." }
            val jobRef = db.collection("repair_jobs").document(job.id)
            val quotationRef = jobRef.collection("quotations").document(quotation.id)
            val liveJobSnap = runCatching { jobRef.get().await() }.getOrNull()
            val liveQuotationSnap = runCatching { quotationRef.get().await() }.getOrNull()
            val currentQuoteApproval = liveQuotationSnap?.getString("approvalStatus") ?: quotation.approvalStatus
            val currentJobStatus = JobStatus.fromRaw(liveJobSnap?.getString("status") ?: job.status)
            val jobAlreadyApprovedOrBeyond = currentJobStatus in listOf(
                JobStatus.APPROVED,
                JobStatus.IN_PROGRESS,
                JobStatus.AWAITING_PARTS,
                JobStatus.COMPLETED,
                JobStatus.CUSTOMER_CONFIRMED,
                JobStatus.CLOSED
            )
            if (approve && currentQuoteApproval == QuotationStatus.APPROVED.name && jobAlreadyApprovedOrBeyond) {
                return@runFirestoreWrite
            }
            val preserveAdvancedStatus = currentJobStatus in listOf(
                JobStatus.IN_PROGRESS,
                JobStatus.AWAITING_PARTS,
                JobStatus.COMPLETED,
                JobStatus.CUSTOMER_CONFIRMED,
                JobStatus.CLOSED
            )

            val batch = db.batch()
            if (approve) {
                val otherPendingQuotes = runCatching {
                    jobRef.collection("quotations")
                        .whereEqualTo("approvalStatus", QuotationStatus.PENDING.name)
                        .get()
                        .await()
                        .documents
                }.getOrDefault(emptyList())
                otherPendingQuotes
                    .filter { it.id != quotation.id }
                    .forEach { staleDoc ->
                        batch.update(
                            staleDoc.reference,
                            mapOf(
                                "approvalStatus" to QuotationStatus.SUPERSEDED.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
            }
            batch.update(
                quotationRef,
                mapOf(
                    "approvalStatus" to if (approve) QuotationStatus.APPROVED.name else QuotationStatus.REJECTED.name,
                    "rejectionReason" to if (approve) "" else rejectionReason.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val targetJobStatus = when {
                preserveAdvancedStatus -> currentJobStatus.name
                approve -> JobStatus.APPROVED.name
                else -> JobStatus.INSPECTION.name
            }
            val jobUpdates = mutableMapOf<String, Any>(
                "status" to targetJobStatus,
                "latestNotes" to if (approve) {
                    "Customer approved Quotation v${quotation.version}."
                } else {
                    "Quotation v${quotation.version} rejected: ${rejectionReason.trim()}"
                },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (approve) {
                jobUpdates["activeQuotationId"] = quotation.id
            }
            batch.update(jobRef, jobUpdates)
            if (job.technicianId.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.technicianId,
                        "title" to if (approve) "Quotation Approved (${job.jobCode})" else "Quotation Rejected (${job.jobCode})",
                        "body" to if (approve) "Customer approved Quotation v${quotation.version}. You may start repair." else "Customer requested revision: ${rejectionReason.trim()}",
                        "type" to "QUOTATION_APPROVAL",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun updateJobStatusAsCustomer(
        job: RepairJob,
        nextStatus: JobStatus,
        notes: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            require(job.customerId == uid) { "Only the customer can update this job." }
            val current = JobStatus.fromRaw(job.status)
            require(nextStatus in WorkflowEngine.allowedNextStatusesForCustomer(current)) {
                "Action not allowed in status ${current.label}."
            }
            val batch = db.batch()
            batch.update(
                db.collection("repair_jobs").document(job.id),
                mapOf(
                    "status" to nextStatus.name,
                    "latestNotes" to notes.trim().ifBlank { "Customer updated status to ${nextStatus.label}." }.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (job.technicianId.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.technicianId,
                        "title" to "${job.jobCode}: ${nextStatus.label}",
                        "body" to notes.trim().ifBlank { "Customer marked job as ${nextStatus.label}." },
                        "type" to "CUSTOMER_CONFIRMATION",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun sendChatMessage(
        job: RepairJob,
        senderName: String,
        senderRole: UserRole,
        text: String,
        attachmentBase64: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "repair_jobs/${job.id}/messages") {
            require(text.trim().isNotEmpty() || attachmentBase64.isNotEmpty()) {
                "Enter a message or attach a photo."
            }
            val batch = db.batch()
            val msgRef = db.collection("repair_jobs").document(job.id).collection("messages").document()
            batch.set(
                msgRef,
                mapOf(
                    "jobId" to job.id,
                    "senderId" to uid,
                    "senderName" to senderName.trim().ifBlank { "User" }.take(80),
                    "senderRole" to senderRole.name,
                    "text" to text.trim().take(2000),
                    "attachmentBase64" to attachmentBase64,
                    "memberUids" to job.memberUids,
                    "readBy" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val recipientId = when (uid) {
                job.customerId -> job.technicianId
                job.technicianId -> job.customerId
                else -> job.customerId
            }
            if (recipientId.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to recipientId,
                        "title" to "New Message on ${job.jobCode}",
                        "body" to "${senderName}: ${text.trim().ifBlank { "[Photo attachment]" }.take(120)}",
                        "type" to "NEW_MESSAGE",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun uploadRepairPhoto(
        job: RepairJob,
        uploaderName: String,
        uploaderRole: UserRole,
        stage: PhotoStage,
        caption: String,
        imageBase64: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "repair_jobs/${job.id}/photos") {
            require(imageBase64.length in 10..200_000) {
                "Photo could not be processed within size limit. Please choose a clearer photo."
            }
            val safeMembers = (job.memberUids + uid).map { it.trim() }.filter { it.isNotBlank() }.distinct().take(2)
            db.collection("repair_jobs").document(job.id).collection("photos").document().set(
                mapOf(
                    "jobId" to job.id,
                    "uploaderId" to uid,
                    "uploaderName" to uploaderName.trim().ifBlank { "User" }.take(80),
                    "uploaderRole" to uploaderRole.name,
                    "stage" to stage.name,
                    "caption" to caption.trim().ifBlank { stage.label }.take(200),
                    "imageBase64" to imageBase64,
                    "mimeType" to "image/jpeg",
                    "memberUids" to safeMembers,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun submitCustomerPayment(
        job: RepairJob,
        amountCentavos: Long,
        method: String,
        referenceNumber: String,
        receiptImageBase64: String,
        notes: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "payments") {
            require(job.customerId == uid) { "Only the job owner can record payment." }
            require(job.status != JobStatus.CANCELLED.name) { "Cannot record payment on a cancelled job." }
            require(amountCentavos > 0L) { "Payment amount must be greater than zero." }
            val safeReceipt = receiptImageBase64.trim()
            require(safeReceipt.length <= 200_000) {
                "Receipt image exceeds upload size limit. Please re-attach the photo."
            }
            val safeJobCode = job.jobCode.trim().ifBlank { "WIF-JOB" }.take(30)
            val safeCustomerName = job.customerName.trim().ifBlank { "Customer" }.take(80)
            val safeMethod = method.trim().ifBlank { "Cash" }.take(40)
            val batch = db.batch()
            val payRef = db.collection("payments").document()
            batch.set(
                payRef,
                mapOf(
                    "jobId" to job.id,
                    "jobCode" to safeJobCode,
                    "customerId" to uid,
                    "customerName" to safeCustomerName,
                    "technicianId" to job.technicianId,
                    "technicianName" to job.technicianName.trim().take(80),
                    "amountCentavos" to amountCentavos,
                    "method" to safeMethod,
                    "referenceNumber" to referenceNumber.trim().take(80),
                    "receiptImageBase64" to safeReceipt,
                    "verificationStatus" to PaymentVerificationStatus.PENDING_VERIFICATION.name,
                    "verifiedBy" to "",
                    "notes" to notes.trim().take(400),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (job.status != JobStatus.CLOSED.name) {
                val newPaidTotal = job.paidAmountCentavos + amountCentavos
                val nextPaymentStatus = if (newPaidTotal >= job.quotedTotalCentavos && job.quotedTotalCentavos > 0L) {
                    PaymentStatus.PAID.name
                } else {
                    PaymentStatus.PARTIAL.name
                }
                batch.update(
                    db.collection("repair_jobs").document(job.id),
                    mapOf(
                        "paymentStatus" to nextPaymentStatus,
                        "paidAmountCentavos" to newPaidTotal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (job.technicianId.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.technicianId,
                        "title" to "Payment Recorded ($safeJobCode)",
                        "body" to "Customer submitted $safeMethod payment (pending admin verification).",
                        "type" to "PAYMENT_UPDATE",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun submitReview(
        job: RepairJob,
        tech: TechnicianProfile?,
        rating: Int,
        comment: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "reviews/${job.id}") {
            require(job.customerId == uid) { "Only the customer who requested this repair can submit a review." }
            require(!job.hasReview) { "A review has already been submitted for this job." }
            require(rating in 1..5) { "Rating must be between 1 and 5 stars." }
            require(job.technicianId.isNotBlank()) { "Cannot review an unassigned job." }

            val batch = db.batch()
            val reviewRef = db.collection("reviews").document(job.id)
            batch.set(
                reviewRef,
                mapOf(
                    "jobId" to job.id,
                    "jobCode" to job.jobCode,
                    "customerId" to uid,
                    "customerName" to job.customerName,
                    "technicianId" to job.technicianId,
                    "technicianName" to job.technicianName,
                    "rating" to rating.toLong(),
                    "comment" to comment.trim().take(1000),
                    "adminEditAuthorized" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("repair_jobs").document(job.id),
                mapOf(
                    "hasReview" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val prevCount = tech?.ratingCount ?: 0L
            val prevAvg = tech?.ratingAvg ?: 0.0
            val newCount = prevCount + 1L
            val newAvg = ((prevAvg * prevCount) + rating.toDouble()) / newCount.toDouble()
            val techRef = db.collection("technicians").document(job.technicianId)
            val techSnap = runCatching { techRef.get().await() }.getOrNull()
            val techUpdates = mutableMapOf<String, Any>(
                "ratingAvg" to newAvg,
                "ratingCount" to newCount,
                "lastReviewJobId" to job.id,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val reviewDelta = when (rating) {
                5 -> TechnicianRewardHelper.REVIEW_FIVE_STAR_POINTS
                4 -> TechnicianRewardHelper.REVIEW_FOUR_STAR_POINTS
                else -> 0L
            }
            if (reviewDelta > 0L && techSnap != null && techSnap.exists()) {
                val rewardKey = "rev_${job.id}"
                if (techSnap.getString("lastRewardJobId").orEmpty() != rewardKey) {
                    val curPts = (techSnap.getLong("rewardPoints") ?: 0L).coerceAtLeast(0L)
                    val curBadges = (techSnap.get("rewardBadges") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                    val reward = TechnicianRewardHelper.computeRewardUpdate(
                        currentPoints = curPts,
                        existingBadges = curBadges,
                        deltaPoints = reviewDelta,
                        isFiveStarReview = rating == 5
                    )
                    techUpdates["rewardPoints"] = reward.points
                    techUpdates["rewardTier"] = reward.tier
                    techUpdates["rewardBadges"] = reward.badges
                    techUpdates["lastRewardJobId"] = rewardKey
                }
            }
            batch.update(techRef, techUpdates)
            batch.commit().await()
        }
    }

    suspend fun requestPayout(
        techName: String,
        unsettledEntries: List<CommissionEntry>,
        method: String,
        accountDetails: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "payout_requests") {
            val eligible = unsettledEntries.filter {
                it.settlementStatus != SettlementStatus.PAID_OUT.name && it.payoutRequestId.isBlank()
            }
            require(eligible.isNotEmpty()) { "No eligible payable earnings available for payout." }
            require(accountDetails.trim().length >= 3) { "Account details or GCash number required." }
            val amount = eligible.sumOf { it.technicianTotalPayableCentavos }
            require(amount > 0L) { "Payable balance must be greater than ₱0.00." }

            db.collection("payout_requests").document().set(
                mapOf(
                    "technicianId" to uid,
                    "technicianName" to techName.trim().ifBlank { "Technician" }.take(80),
                    "amountCentavos" to amount,
                    "method" to method.trim().take(40),
                    "accountDetails" to accountDetails.trim().take(200),
                    "status" to PayoutStatus.PENDING.name,
                    "payoutReference" to "",
                    "adminNotes" to "",
                    "ledgerJobIds" to eligible.map { it.jobId }.take(100),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun openDispute(
        job: RepairJob,
        openedByName: String,
        reason: String,
        details: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "disputes") {
            require(reason.trim().length >= 3) { "Provide a short dispute reason." }
            require(details.trim().length >= 5) { "Provide dispute details." }
            val batch = db.batch()
            batch.set(
                db.collection("disputes").document(),
                mapOf(
                    "jobId" to job.id,
                    "jobCode" to job.jobCode,
                    "openedBy" to uid,
                    "openedByName" to openedByName.trim().ifBlank { "User" }.take(80),
                    "customerId" to job.customerId,
                    "technicianId" to job.technicianId,
                    "reason" to reason.trim().take(120),
                    "details" to details.trim().take(1500),
                    "status" to DisputeStatus.OPEN.name,
                    "resolutionNotes" to "",
                    "resolvedBy" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("repair_jobs").document(job.id),
                mapOf(
                    "status" to JobStatus.DISPUTED.name,
                    "latestNotes" to "Dispute opened: ${reason.trim()}",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> =
        runFirestoreWrite(OperationType.UPDATE, "notifications/$notificationId") {
            db.collection("notifications").document(notificationId).update("read", true).await()
        }

    suspend fun deleteNotification(notificationId: String): Result<Unit> =
        runFirestoreWrite(OperationType.DELETE, "notifications/$notificationId") {
            db.collection("notifications").document(notificationId).delete().await()
        }

    suspend fun clearAllNotifications(uid: String): Result<Unit> =
        runFirestoreWrite(OperationType.DELETE, "notifications") {
            val docs = db.collection("notifications")
                .whereEqualTo("recipientId", uid)
                .get()
                .await()
                .documents
            if (docs.isNotEmpty()) {
                commitDeletesInChunks(docs.map { it.reference })
            }
        }

    // --- ADMIN ACTIONS ---
    suspend fun adminSetTechnicianStatus(
        tech: TechnicianProfile,
        newStatus: TechApprovalStatus,
        reason: String,
        adminName: String,
        actorRole: UserRole = UserRole.ADMIN
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "technicians/${tech.techId}") {
            val batch = db.batch()
            val techRef = db.collection("technicians").document(tech.techId)
            batch.update(
                techRef,
                mapOf(
                    "approvalStatus" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val verRef = techRef.collection("private").document("verification")
            if (verRef.get().await().exists()) {
                batch.update(
                    verRef,
                    mapOf(
                        "rejectionReason" to reason.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to tech.techId,
                    "title" to "Technician Status: ${newStatus.label}",
                    "body" to if (reason.isNotBlank()) reason.trim() else "Your technician account is now ${newStatus.label}.",
                    "type" to "TECH_APPROVAL",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Staff" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "TECH_STATUS_${newStatus.name}",
                    "targetType" to "TECHNICIAN",
                    "targetId" to tech.techId,
                    "summary" to "Set ${tech.displayName} to ${newStatus.label}. ${reason.trim()}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun deleteTechnicianAccount(
        tech: TechnicianProfile,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.DELETE, "technicians/${tech.techId}") {
            val techRef = db.collection("technicians").document(tech.techId)
            val verRef = techRef.collection("private").document("verification")
            val batch = db.batch()
            if (runCatching { verRef.get().await().exists() }.getOrDefault(false)) {
                batch.delete(verRef)
            }
            batch.delete(techRef)
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Staff" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "TECH_DELETED",
                    "targetType" to "TECHNICIAN",
                    "targetId" to tech.techId,
                    "summary" to "Deleted technician account ${tech.displayName} (${tech.approvalStatus})".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminAssignTechnician(
        job: RepairJob,
        tech: TechnicianProfile,
        adminName: String,
        actorRole: UserRole = UserRole.ADMIN
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            assertManagerDepartmentScope(
                departmentId = job.departmentId,
                category = job.category,
                techId = tech.techId,
                actorRole = actorRole
            )
            val members = listOf(job.customerId, tech.techId)
            val batch = db.batch()
            val jobRef = db.collection("repair_jobs").document(job.id)
            val nextStatus = if (job.status == JobStatus.OPEN.name || job.status == JobStatus.PENDING.name) {
                JobStatus.ACCEPTED.name
            } else {
                job.status
            }
            val roleLabel = if (actorRole == UserRole.MANAGER) "Manager" else "Administrator"
            batch.update(
                jobRef,
                mapOf(
                    "technicianId" to tech.techId,
                    "technicianName" to tech.displayName,
                    "requestedTechnicianId" to "",
                    "requestedTechnicianName" to "",
                    "managerApprovalStatus" to "APPROVED",
                    "assignedByManagerId" to uid,
                    "status" to nextStatus,
                    "memberUids" to members,
                    "latestNotes" to "Assigned to ${tech.displayName} by $roleLabel ($adminName).",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val contactRef = jobRef.collection("private").document("contact")
            if (contactRef.get().await().exists()) {
                batch.update(
                    contactRef,
                    mapOf("memberUids" to members, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to tech.techId,
                    "title" to "Job Assigned (${job.jobCode})",
                    "body" to "$roleLabel assigned you to ${job.category} in ${job.cityArea}.",
                    "type" to "TECH_ASSIGNED",
                    "relatedJobId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("push_outbox").document(),
                mapOf(
                    "targetUid" to tech.techId,
                    "senderUid" to uid,
                    "title" to "New Job Assigned (${job.jobCode})".take(120),
                    "body" to "$roleLabel assigned you to ${job.category} in ${job.cityArea}.".take(400),
                    "eventType" to "TECH_JOB_ASSIGNED",
                    "relatedId" to job.id,
                    "status" to "QUEUED",
                    "channel" to "FCM",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to job.customerId,
                    "title" to "Technician Assigned (${job.jobCode})",
                    "body" to "${tech.displayName} has been assigned to your ${job.category} request.",
                    "type" to "JOB_ACCEPTED",
                    "relatedJobId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { roleLabel }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "TECHNICIAN_ASSIGNED",
                    "targetType" to "JOB",
                    "targetId" to job.id,
                    "summary" to "Assigned ${job.jobCode} to ${tech.displayName}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun managerReviewTechnicianClaim(
        job: RepairJob,
        approve: Boolean,
        managerName: String,
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            val reqTechId = job.requestedTechnicianId
            val reqTechName = job.requestedTechnicianName.ifBlank { "Technician" }
            require(reqTechId.isNotBlank()) { "No pending technician claim on this job." }
            if (approve) {
                assertManagerDepartmentScope(
                    departmentId = job.departmentId,
                    category = job.category,
                    techId = "",
                    actorRole = actorRole
                )
            }
            val jobRef = db.collection("repair_jobs").document(job.id)
            val batch = db.batch()
            if (approve) {
                require(job.customerId.isNotBlank()) { "Job is missing customer owner ID." }
                val members = listOf(job.customerId, reqTechId).distinct().take(2)
                batch.update(
                    jobRef,
                    mapOf(
                        "status" to JobStatus.ACCEPTED.name,
                        "technicianId" to reqTechId,
                        "technicianName" to reqTechName.take(80),
                        "requestedTechnicianId" to "",
                        "requestedTechnicianName" to "",
                        "memberUids" to members,
                        "managerApprovalStatus" to "APPROVED",
                        "assignedByManagerId" to uid,
                        "latestNotes" to "Approved by $managerName: $reqTechName assigned.".take(1000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val contactRef = jobRef.collection("private").document("contact")
                if (runCatching { contactRef.get().await().exists() }.getOrDefault(false)) {
                    batch.update(
                        contactRef,
                        mapOf("memberUids" to members, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to reqTechId,
                        "title" to "Job Approved (${job.jobCode})".take(120),
                        "body" to "$managerName approved your acceptance of ${job.category} in ${job.cityArea}.".take(400),
                        "type" to "TECH_ASSIGNED",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("push_outbox").document(),
                    mapOf(
                        "targetUid" to reqTechId,
                        "senderUid" to uid,
                        "title" to "Job Approved (${job.jobCode})".take(120),
                        "body" to "$managerName approved your acceptance of ${job.category} in ${job.cityArea}.".take(400),
                        "eventType" to "TECH_JOB_ASSIGNED",
                        "relatedId" to job.id,
                        "status" to "QUEUED",
                        "channel" to "FCM",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.customerId,
                        "title" to "Technician Confirmed (${job.jobCode})".take(120),
                        "body" to "$reqTechName is approved and assigned to your repair request.".take(400),
                        "type" to "JOB_ACCEPTED",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    jobRef,
                    mapOf(
                        "requestedTechnicianId" to "",
                        "requestedTechnicianName" to "",
                        "managerApprovalStatus" to "REJECTED",
                        "latestNotes" to "Claim by $reqTechName declined by $managerName; job remains open.".take(1000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to reqTechId,
                        "title" to "Job Claim Declined (${job.jobCode})".take(120),
                        "body" to "$managerName kept ${job.jobCode} open for reassignment.".take(400),
                        "type" to "JOB_CLAIM_DECLINED",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val safeAuditRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to managerName.ifBlank { safeAuditRole }.take(80),
                    "actorRole" to safeAuditRole,
                    "action" to if (approve) "TECH_CLAIM_APPROVED" else "TECH_CLAIM_DECLINED",
                    "targetType" to "JOB",
                    "targetId" to job.id,
                    "summary" to "${job.jobCode} claim by $reqTechName (${if (approve) "Approved" else "Declined"})".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun managerPublishJobToOpen(
        job: RepairJob,
        managerName: String,
        departmentId: String = job.departmentId,
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            var resolvedDeptId = departmentId.trim().take(128)
            var resolvedBranchId = job.branchId.trim().take(128)
            if (resolvedDeptId.isBlank()) {
                val allDepts = runCatching {
                    db.collection("departments").get().await().documents.mapNotNull { doc ->
                        doc.toObject(Department::class.java)?.copy(id = doc.id)
                    }
                }.getOrDefault(emptyList())
                val allBranches = runCatching {
                    db.collection("branches").get().await().documents.mapNotNull { doc ->
                        doc.toObject(Branch::class.java)?.copy(id = doc.id)
                    }
                }.getOrDefault(emptyList())
                val resolution = CityDepartmentRouter.resolveDepartmentAndBranchForRepair(
                    cityArea = job.cityArea,
                    category = job.category,
                    departments = allDepts,
                    branches = allBranches
                )
                resolvedDeptId = resolution.departmentId.trim().take(128)
                if (resolvedBranchId.isBlank()) {
                    resolvedBranchId = resolution.branchId.trim().take(128)
                }
            }
            val safeAuditRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            val openUpdates = mutableMapOf<String, Any>(
                "status" to JobStatus.OPEN.name,
                "departmentId" to resolvedDeptId,
                "requestedTechnicianId" to "",
                "requestedTechnicianName" to "",
                "managerApprovalStatus" to "NONE",
                "latestNotes" to "Reviewed by $managerName and opened for technician claims.".take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (resolvedBranchId.isNotBlank()) {
                openUpdates["branchId"] = resolvedBranchId
            }
            val batch = db.batch()
            batch.update(
                db.collection("repair_jobs").document(job.id),
                openUpdates
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to job.customerId,
                    "title" to "Job Reviewed (${job.jobCode})".take(120),
                    "body" to "A Manager reviewed your ${job.category} request and opened it for technicians.".take(400),
                    "type" to "PROGRESS_UPDATE",
                    "relatedJobId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to managerName.ifBlank { safeAuditRole }.take(80),
                    "actorRole" to safeAuditRole,
                    "action" to "JOB_OPENED_BY_MANAGER",
                    "targetType" to "JOB",
                    "targetId" to job.id,
                    "summary" to "Opened ${job.jobCode} for technician board".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun managerUpdateJobInfoAndRemarks(
        job: RepairJob,
        deviceModel: String,
        problemDescription: String,
        cityArea: String,
        preferredSchedule: String,
        preferredDateMillis: Long,
        scheduleStatus: JobScheduleStatus,
        scheduleRemarks: String,
        latestNotes: String,
        departmentId: String,
        actorName: String,
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            require(deviceModel.trim().isNotEmpty()) { "Device model cannot be blank." }
            require(problemDescription.trim().length >= 5) { "Problem description must be at least 5 characters." }
            require(cityArea.trim().length >= 2) { "City / Area is required." }
            var finalDeptId = departmentId.trim().take(128)
            var finalBranchId = job.branchId.trim().take(128)
            if (finalDeptId.isBlank()) {
                val allDepts = runCatching {
                    db.collection("departments").get().await().documents.mapNotNull { doc ->
                        doc.toObject(Department::class.java)?.copy(id = doc.id)
                    }
                }.getOrDefault(emptyList())
                val allBranches = runCatching {
                    db.collection("branches").get().await().documents.mapNotNull { doc ->
                        doc.toObject(Branch::class.java)?.copy(id = doc.id)
                    }
                }.getOrDefault(emptyList())
                val res = CityDepartmentRouter.resolveDepartmentAndBranchForRepair(
                    cityArea = cityArea,
                    category = job.category,
                    departments = allDepts,
                    branches = allBranches
                )
                finalDeptId = res.departmentId.trim().take(128)
                if (finalBranchId.isBlank()) finalBranchId = res.branchId.trim().take(128)
            }
            val safeAuditRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            val updates = mutableMapOf<String, Any>(
                "deviceModel" to deviceModel.trim().take(120),
                "problemDescription" to problemDescription.trim().take(1500),
                "cityArea" to cityArea.trim().take(120),
                "preferredSchedule" to preferredSchedule.trim().ifBlank { job.preferredSchedule }.take(120),
                "scheduleStatus" to scheduleStatus.name,
                "scheduleRemarks" to scheduleRemarks.trim().take(500),
                "departmentId" to finalDeptId,
                "latestNotes" to latestNotes.trim().ifBlank { "Updated by $actorName." }.take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (finalBranchId.isNotBlank()) {
                updates["branchId"] = finalBranchId
            }
            if (preferredDateMillis > 0L) {
                updates["preferredDateMillis"] = preferredDateMillis
            }
            val batch = db.batch()
            batch.update(db.collection("repair_jobs").document(job.id), updates)
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Manager" }.take(80),
                    "actorRole" to safeAuditRole,
                    "action" to "JOB_EDITED_BY_MANAGER",
                    "targetType" to "JOB",
                    "targetId" to job.id,
                    "summary" to "Edited ${job.jobCode} info/remarks".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun deleteRepairJob(
        job: RepairJob,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.DELETE, "repair_jobs/${job.id}") {
            val jobRef = db.collection("repair_jobs").document(job.id)
            val subRefs = buildList {
                listOf("private", "quotations", "messages", "photos").forEach { sub ->
                    val docs = runCatching { jobRef.collection(sub).get().await().documents }.getOrDefault(emptyList())
                    docs.forEach { add(it.reference) }
                }
            }
            commitDeletesInChunks(subRefs + jobRef)
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Staff" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "JOB_DELETED",
                    "targetType" to "JOB",
                    "targetId" to job.id,
                    "summary" to "Deleted job order ${job.jobCode} (${job.category})".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun commitDeletesInChunks(refs: List<com.google.firebase.firestore.DocumentReference>) {
        refs.chunked(350).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    suspend fun adminOverrideJobStatus(
        job: RepairJob,
        newStatus: JobStatus,
        notes: String,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            val batch = db.batch()
            batch.update(
                db.collection("repair_jobs").document(job.id),
                mapOf(
                    "status" to newStatus.name,
                    "latestNotes" to notes.trim().ifBlank { "Admin set status to ${newStatus.label}." }.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "STATUS_CHANGED",
                    "targetType" to "JOB",
                    "targetId" to job.id,
                    "summary" to "${job.jobCode} -> ${newStatus.label}: ${notes.trim()}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminApproveJobRequest(
        job: RepairJob,
        adminName: String,
        notes: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            val currentStatus = JobStatus.fromRaw(job.status)
            require(
                currentStatus !in listOf(
                    JobStatus.COMPLETED,
                    JobStatus.CUSTOMER_CONFIRMED,
                    JobStatus.CLOSED,
                    JobStatus.CANCELLED
                )
            ) {
                "Cannot approve a job that is already ${currentStatus.label}."
            }
            val safeAdminName = adminName.trim().ifBlank { "Admin" }.take(80)
            val promotedClaim = job.requestedTechnicianId.isNotBlank() && job.technicianId.isBlank()
            val effectiveTechId = job.technicianId.ifBlank { job.requestedTechnicianId }.trim()
            val effectiveTechName = job.technicianName.ifBlank {
                if (promotedClaim) job.requestedTechnicianName.ifBlank { "Technician" } else ""
            }.trim()
            val members = listOf(job.customerId, effectiveTechId)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(2)
            val approvalNote = notes.trim().ifBlank {
                if (promotedClaim) {
                    "Approved by Admin ($safeAdminName): request approved and $effectiveTechName assigned."
                } else {
                    "Approved by Admin ($safeAdminName)."
                }
            }.take(1000)

            val jobRef = db.collection("repair_jobs").document(job.id)
            val jobUpdates = mutableMapOf<String, Any>(
                "status" to JobStatus.APPROVED.name,
                "managerApprovalStatus" to "APPROVED",
                "assignedByManagerId" to uid,
                "latestNotes" to approvalNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (promotedClaim) {
                jobUpdates["technicianId"] = effectiveTechId
                jobUpdates["technicianName"] = effectiveTechName.take(80)
                jobUpdates["requestedTechnicianId"] = ""
                jobUpdates["requestedTechnicianName"] = ""
                if (members.isNotEmpty()) {
                    jobUpdates["memberUids"] = members
                }
            }
            val batch = db.batch()
            batch.update(jobRef, jobUpdates)

            if (promotedClaim && members.isNotEmpty()) {
                val contactRef = jobRef.collection("private").document("contact")
                if (runCatching { contactRef.get().await().exists() }.getOrDefault(false)) {
                    batch.update(
                        contactRef,
                        mapOf("memberUids" to members, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }

            val pendingQuotes = runCatching {
                jobRef.collection("quotations")
                    .whereEqualTo("approvalStatus", QuotationStatus.PENDING.name)
                    .get()
                    .await()
                    .documents
            }.getOrDefault(emptyList())
            pendingQuotes.forEach { qDoc ->
                batch.update(
                    qDoc.reference,
                    mapOf(
                        "approvalStatus" to QuotationStatus.APPROVED.name,
                        "rejectionReason" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (job.customerId.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.customerId,
                        "title" to "Job Request Approved (${job.jobCode})".take(120),
                        "body" to "Administrator $safeAdminName approved your ${job.category} request.".take(400),
                        "type" to "JOB_APPROVED",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (effectiveTechId.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to effectiveTechId,
                        "title" to "Job Approved (${job.jobCode})".take(120),
                        "body" to "Administrator $safeAdminName approved job ${job.jobCode} (${job.category} in ${job.cityArea}).".take(400),
                        "type" to if (promotedClaim) "TECH_ASSIGNED" else "JOB_APPROVED",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (promotedClaim) {
                    batch.set(
                        db.collection("push_outbox").document(),
                        mapOf(
                            "targetUid" to effectiveTechId,
                            "senderUid" to uid,
                            "title" to "Job Approved (${job.jobCode})".take(120),
                            "body" to "Administrator $safeAdminName approved your claim on ${job.category} in ${job.cityArea}.".take(400),
                            "eventType" to "TECH_JOB_ASSIGNED",
                            "relatedId" to job.id,
                            "status" to "QUEUED",
                            "channel" to "FCM",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to safeAdminName,
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "ADMIN_JOB_APPROVED",
                    "targetType" to "JOB",
                    "targetId" to job.id,
                    "summary" to "Admin approved ${job.jobCode} (${currentStatus.name} -> APPROVED)".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminVerifyPayment(
        payment: PaymentRecord,
        verify: Boolean,
        notes: String,
        adminName: String,
        actorRole: UserRole = UserRole.ADMIN
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "payments/${payment.id}") {
            val roleLabel = if (actorRole == UserRole.MANAGER) "Manager" else "Admin"
            val batch = db.batch()
            batch.update(
                db.collection("payments").document(payment.id),
                mapOf(
                    "verificationStatus" to if (verify) PaymentVerificationStatus.VERIFIED.name else PaymentVerificationStatus.REJECTED.name,
                    "verifiedBy" to uid,
                    "notes" to notes.trim().ifBlank { payment.notes }.take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val jobRef = db.collection("repair_jobs").document(payment.jobId)
            if (verify) {
                batch.update(
                    jobRef,
                    mapOf(
                        "paymentStatus" to PaymentStatus.VERIFIED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val ledgerRef = db.collection("commission_ledger").document(payment.jobId)
                if (ledgerRef.get().await().exists()) {
                    batch.update(
                        ledgerRef,
                        mapOf(
                            "settlementStatus" to SettlementStatus.SETTLED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to payment.customerId,
                    "title" to if (verify) "Payment Verified (${payment.jobCode})" else "Payment Rejected (${payment.jobCode})",
                    "body" to if (verify) "Your ${payment.method} payment has been verified." else "Payment rejected: ${notes.trim()}",
                    "type" to "PAYMENT_UPDATE",
                    "relatedJobId" to payment.jobId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { roleLabel }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to if (verify) "PAYMENT_VERIFIED" else "PAYMENT_REJECTED",
                    "targetType" to "PAYMENT",
                    "targetId" to payment.id,
                    "summary" to "${payment.jobCode} ${payment.method} (${payment.referenceNumber})".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminProcessPayout(
        payout: PayoutRequest,
        newStatus: PayoutStatus,
        reference: String,
        adminNotes: String,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "payout_requests/${payout.id}") {
            val batch = db.batch()
            batch.update(
                db.collection("payout_requests").document(payout.id),
                mapOf(
                    "status" to newStatus.name,
                    "payoutReference" to reference.trim().take(80),
                    "adminNotes" to adminNotes.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (newStatus == PayoutStatus.PAID) {
                payout.ledgerJobIds.forEach { jobId ->
                    val ledgerRef = db.collection("commission_ledger").document(jobId)
                    batch.update(
                        ledgerRef,
                        mapOf(
                            "settlementStatus" to SettlementStatus.PAID_OUT.name,
                            "payoutRequestId" to payout.id,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to payout.technicianId,
                    "title" to "Payout ${newStatus.label}",
                    "body" to "Payout request (${payout.method}) updated to ${newStatus.label}. Ref: ${reference.ifBlank { "N/A" }}",
                    "type" to "PAYOUT_UPDATE",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "PAYOUT_${newStatus.name}",
                    "targetType" to "PAYOUT",
                    "targetId" to payout.id,
                    "summary" to "Technician ${payout.technicianName} -> ${newStatus.label} Ref: $reference".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminResolveDispute(
        dispute: Dispute,
        newStatus: DisputeStatus,
        resolutionNotes: String,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "disputes/${dispute.id}") {
            val batch = db.batch()
            batch.update(
                db.collection("disputes").document(dispute.id),
                mapOf(
                    "status" to newStatus.name,
                    "resolutionNotes" to resolutionNotes.trim().take(1000),
                    "resolvedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (newStatus == DisputeStatus.RESOLVED || newStatus == DisputeStatus.CLOSED) {
                batch.update(
                    db.collection("repair_jobs").document(dispute.jobId),
                    mapOf(
                        "status" to JobStatus.CLOSED.name,
                        "latestNotes" to "Dispute resolved by admin: ${resolutionNotes.trim()}",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            listOf(dispute.customerId, dispute.technicianId).filter { it.isNotBlank() }.forEach { targetUid ->
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to targetUid,
                        "title" to "Dispute Update (${dispute.jobCode})",
                        "body" to "${newStatus.label}: ${resolutionNotes.trim()}",
                        "type" to "DISPUTE_UPDATE",
                        "relatedJobId" to dispute.jobId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "DISPUTE_RESOLVED",
                    "targetType" to "DISPUTE",
                    "targetId" to dispute.id,
                    "summary" to "${dispute.jobCode} -> ${newStatus.label}: ${resolutionNotes.trim()}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminSavePlatformSettings(
        commissionRatePercent: Long,
        paymentMethods: List<String>,
        requireCustomerQuotationApproval: Boolean,
        gcashMerchantName: String,
        gcashMerchantNumber: String,
        facebookPageUrl: String,
        adminName: String,
        affiliateRepairPercent: Long = 5L,
        affiliateProductPercent: Long = 5L,
        affiliateAppBonusCentavos: Long = 5000L,
        appInviteBaseUrl: String = AffiliateCodeHelper.APP_INVITE_BASE_URL,
        productShareBaseUrl: String = AffiliateCodeHelper.PRODUCT_SHARE_BASE_URL,
        deliveryBaseFeeCentavos: Long = 0L,
        deliveryPerKmFeeCentavos: Long = 1500L,
        defaultLaborCentavos: Long = 70000L,
        defaultInstallationCentavos: Long = 150000L,
        affiliateFlatCommissionCentavos: Long = 5000L,
        notificationBeepEnabled: Boolean = true,
        notificationBeepPreset: String = "CLASSIC_BEEP",
        notificationBeepFreqHz: Long = 880L,
        notificationBeepDurationMs: Long = 280L,
        notificationBeepRepeat: Long = 1L,
        notificationBeepVolume: Long = 80L,
        adsenseEnabled: Boolean = false,
        adsenseClientId: String = "",
        adsenseSlotId: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "platform_settings/config") {
            require(commissionRatePercent in 0L..50L) { "Commission rate must be 0% to 50%." }
            require(paymentMethods.isNotEmpty()) { "At least one payment method is required." }
            val safeAffRepair = affiliateRepairPercent.coerceIn(0L, 50L)
            val safeAffProduct = affiliateProductPercent.coerceIn(0L, 50L)
            val safeAffAppBonus = affiliateAppBonusCentavos.coerceIn(0L, 1_000_000L)
            val safeFlat = affiliateFlatCommissionCentavos.coerceIn(0L, 1_000_000L)
            val safeBaseDelivery = deliveryBaseFeeCentavos.coerceIn(0L, 1_000_000L)
            val safePerKm = deliveryPerKmFeeCentavos.coerceIn(0L, 100_000L)
            val safeDefaultLabor = defaultLaborCentavos.coerceIn(0L, 10_000_000L)
            val safeDefaultInstallation = defaultInstallationCentavos.coerceIn(0L, 10_000_000L)
            val safeFb = facebookPageUrl.trim().ifBlank { "https://www.facebook.com/WiFastRepairHub" }.take(300)
            val safeAppUrl = AffiliateCodeHelper.normalizeBrowserUrl(appInviteBaseUrl, AffiliateCodeHelper.APP_INVITE_BASE_URL).take(300)
            val safeProdUrl = AffiliateCodeHelper.normalizeBrowserUrl(productShareBaseUrl, AffiliateCodeHelper.PRODUCT_SHARE_BASE_URL).take(300)
            val safePreset = NotificationBeepPreset.fromRaw(notificationBeepPreset)
            val safeFreq = notificationBeepFreqHz.coerceIn(220L, 2400L)
            val safeDur = notificationBeepDurationMs.coerceIn(80L, 1500L)
            val safeRep = 1L
            val safeVol = notificationBeepVolume.coerceIn(10L, 100L)
            val safeClientId = AnnouncementHelper.normalizeAdSenseClientId(adsenseClientId)
            val safeSlotId = AnnouncementHelper.normalizeAdSenseSlotId(adsenseSlotId)
            val batch = db.batch()
            batch.set(
                db.collection("platform_settings").document("config"),
                mapOf(
                    "commissionRatePercent" to commissionRatePercent,
                    "paymentMethods" to paymentMethods.take(10),
                    "requireCustomerQuotationApproval" to requireCustomerQuotationApproval,
                    "gcashMerchantName" to gcashMerchantName.trim().take(100),
                    "gcashMerchantNumber" to gcashMerchantNumber.trim().take(40),
                    "facebookPageUrl" to safeFb,
                    "appInviteBaseUrl" to safeAppUrl,
                    "productShareBaseUrl" to safeProdUrl,
                    "deliveryBaseFeeCentavos" to safeBaseDelivery,
                    "deliveryPerKmFeeCentavos" to safePerKm,
                    "defaultLaborCentavos" to safeDefaultLabor,
                    "defaultInstallationCentavos" to safeDefaultInstallation,
                    "affiliateFlatCommissionCentavos" to safeFlat,
                    "affiliateRepairPercent" to safeAffRepair,
                    "affiliateProductPercent" to safeAffProduct,
                    "affiliateAppBonusCentavos" to safeAffAppBonus,
                    "notificationBeepEnabled" to notificationBeepEnabled,
                    "notificationBeepPreset" to safePreset.name,
                    "notificationBeepFreqHz" to safeFreq,
                    "notificationBeepDurationMs" to safeDur,
                    "notificationBeepRepeat" to safeRep,
                    "notificationBeepVolume" to safeVol,
                    "adsenseEnabled" to (adsenseEnabled && safeClientId.isNotBlank()),
                    "adsenseClientId" to safeClientId,
                    "adsenseSlotId" to safeSlotId,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "COMMISSION_RATE_CHANGED",
                    "targetType" to "SETTINGS",
                    "targetId" to "config",
                    "summary" to "Settings updated: rate=${commissionRatePercent}%, repair=${safeDefaultLabor}c, install=${safeDefaultInstallation}c".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun saveManagerOperationalSettings(
        facebookPageUrl: String,
        appInviteBaseUrl: String,
        productShareBaseUrl: String,
        deliveryBaseFeeCentavos: Long,
        deliveryPerKmFeeCentavos: Long,
        defaultLaborCentavos: Long,
        defaultInstallationCentavos: Long = 150000L,
        affiliateFlatCommissionCentavos: Long,
        managerName: String,
        notificationBeepEnabled: Boolean = true,
        notificationBeepPreset: String = "CLASSIC_BEEP",
        notificationBeepFreqHz: Long = 880L,
        notificationBeepDurationMs: Long = 280L,
        notificationBeepRepeat: Long = 1L,
        notificationBeepVolume: Long = 80L
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "platform_settings/config") {
            val safeFb = facebookPageUrl.trim().ifBlank { "https://www.facebook.com/WiFastRepairHub" }.take(300)
            val safeAppUrl = AffiliateCodeHelper.normalizeBrowserUrl(appInviteBaseUrl, AffiliateCodeHelper.APP_INVITE_BASE_URL).take(300)
            val safeProdUrl = AffiliateCodeHelper.normalizeBrowserUrl(productShareBaseUrl, AffiliateCodeHelper.PRODUCT_SHARE_BASE_URL).take(300)
            val safeBaseDelivery = deliveryBaseFeeCentavos.coerceIn(0L, 1_000_000L)
            val safePerKm = deliveryPerKmFeeCentavos.coerceIn(0L, 100_000L)
            val safeDefaultLabor = defaultLaborCentavos.coerceIn(0L, 10_000_000L)
            val safeDefaultInstallation = defaultInstallationCentavos.coerceIn(0L, 10_000_000L)
            val safeFlat = affiliateFlatCommissionCentavos.coerceIn(0L, 1_000_000L)
            val safePreset = NotificationBeepPreset.fromRaw(notificationBeepPreset)
            val safeFreq = notificationBeepFreqHz.coerceIn(220L, 2400L)
            val safeDur = notificationBeepDurationMs.coerceIn(80L, 1500L)
            val safeRep = 1L
            val safeVol = notificationBeepVolume.coerceIn(10L, 100L)

            val docRef = db.collection("platform_settings").document("config")
            val existing = docRef.get().await()
            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    docRef,
                    mapOf(
                        "commissionRatePercent" to 10L,
                        "paymentMethods" to listOf("Cash", "GCash", "Bank Transfer"),
                        "requireCustomerQuotationApproval" to true,
                        "gcashMerchantName" to "WiFast Network Philippines",
                        "gcashMerchantNumber" to "",
                        "facebookPageUrl" to safeFb,
                        "appInviteBaseUrl" to safeAppUrl,
                        "productShareBaseUrl" to safeProdUrl,
                        "deliveryBaseFeeCentavos" to safeBaseDelivery,
                        "deliveryPerKmFeeCentavos" to safePerKm,
                        "defaultLaborCentavos" to safeDefaultLabor,
                        "defaultInstallationCentavos" to safeDefaultInstallation,
                        "affiliateFlatCommissionCentavos" to safeFlat,
                        "affiliateRepairPercent" to 5L,
                        "affiliateProductPercent" to 5L,
                        "affiliateAppBonusCentavos" to safeFlat,
                        "notificationBeepEnabled" to notificationBeepEnabled,
                        "notificationBeepPreset" to safePreset.name,
                        "notificationBeepFreqHz" to safeFreq,
                        "notificationBeepDurationMs" to safeDur,
                        "notificationBeepRepeat" to safeRep,
                        "notificationBeepVolume" to safeVol,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    docRef,
                    mapOf(
                        "facebookPageUrl" to safeFb,
                        "appInviteBaseUrl" to safeAppUrl,
                        "productShareBaseUrl" to safeProdUrl,
                        "deliveryBaseFeeCentavos" to safeBaseDelivery,
                        "deliveryPerKmFeeCentavos" to safePerKm,
                        "defaultLaborCentavos" to safeDefaultLabor,
                        "defaultInstallationCentavos" to safeDefaultInstallation,
                        "affiliateFlatCommissionCentavos" to safeFlat,
                        "affiliateAppBonusCentavos" to safeFlat,
                        "notificationBeepEnabled" to notificationBeepEnabled,
                        "notificationBeepPreset" to safePreset.name,
                        "notificationBeepFreqHz" to safeFreq,
                        "notificationBeepDurationMs" to safeDur,
                        "notificationBeepRepeat" to safeRep,
                        "notificationBeepVolume" to safeVol,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to managerName.ifBlank { "Manager" }.take(80),
                    "actorRole" to UserRole.MANAGER.name,
                    "action" to "MANAGER_SETTINGS_UPDATED",
                    "targetType" to "SETTINGS",
                    "targetId" to "config",
                    "summary" to "Updated links, repair=${safeDefaultLabor}c, install=${safeDefaultInstallation}c & beep".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminSaveManager(
        email: String,
        displayName: String,
        phone: String,
        notes: String,
        status: ManagerStatus,
        adminName: String,
        managerType: ManagerType = ManagerType.OPERATIONS
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanEmail = email.trim().lowercase()
        val managerId = RepairCategories.normalizeEmailId(cleanEmail)
        return runFirestoreWrite(OperationType.UPDATE, "managers/$managerId") {
            require(cleanEmail.contains("@") && cleanEmail.length in 3..160) {
                "Enter a valid Google email address for the manager."
            }
            require(displayName.trim().length in 1..80) {
                "Manager display name is required."
            }
            val docRef = db.collection("managers").document(managerId)
            val existing = docRef.get().await()
            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    docRef,
                    mapOf(
                        "email" to cleanEmail,
                        "displayName" to displayName.trim().take(80),
                        "phone" to phone.trim().take(30),
                        "notes" to notes.trim().take(200),
                        "managerType" to managerType.name,
                        "status" to status.name,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    docRef,
                    mapOf(
                        "email" to cleanEmail,
                        "displayName" to displayName.trim().take(80),
                        "phone" to phone.trim().take(30),
                        "notes" to notes.trim().take(200),
                        "managerType" to managerType.name,
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to if (existing.exists()) "MANAGER_UPDATED" else "MANAGER_CREATED",
                    "targetType" to "MANAGER",
                    "targetId" to managerId,
                    "summary" to "${managerType.label} $cleanEmail (${displayName.trim()}) set to ${status.label}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminResetEarnings(adminName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.DELETE, "commission_ledger") {
            val ledgerRefs = db.collection("commission_ledger").get().await().documents.map { it.reference }
            val payoutRefs = db.collection("payout_requests").get().await().documents.map { it.reference }
            val paymentRefs = db.collection("payments").get().await().documents.map { it.reference }
            commitDeletesInChunks(ledgerRefs + payoutRefs + paymentRefs)
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "EARNINGS_RESET",
                    "targetType" to "SETTINGS",
                    "targetId" to "earnings_reset",
                    "summary" to "Reset earnings ledger (${ledgerRefs.size}), payouts (${payoutRefs.size}), payments (${paymentRefs.size})".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun adminResetHistory(adminName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.DELETE, "repair_jobs") {
            val historyStatuses = setOf(
                JobStatus.COMPLETED.name,
                JobStatus.CUSTOMER_CONFIRMED.name,
                JobStatus.CLOSED.name,
                JobStatus.CANCELLED.name
            )
            val jobDocs = db.collection("repair_jobs").get().await().documents
                .filter { (it.getString("status") ?: "") in historyStatuses }
            val refs = buildList {
                jobDocs.forEach { jobDoc ->
                    listOf("private", "quotations", "messages", "photos").forEach { sub ->
                        runCatching { jobDoc.reference.collection(sub).get().await().documents }
                            .getOrDefault(emptyList())
                            .forEach { add(it.reference) }
                    }
                    add(jobDoc.reference)
                }
            }
            commitDeletesInChunks(refs)
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "HISTORY_RESET",
                    "targetType" to "JOB",
                    "targetId" to "history_reset",
                    "summary" to "Reset ${jobDocs.size} completed/closed/cancelled history jobs".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun adminDeleteManager(
        manager: ManagerRecord,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val managerId = manager.id.ifBlank { RepairCategories.normalizeEmailId(manager.email) }
        return runFirestoreWrite(OperationType.DELETE, "managers/$managerId") {
            val batch = db.batch()
            batch.delete(db.collection("managers").document(managerId))
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "MANAGER_DELETED",
                    "targetType" to "MANAGER",
                    "targetId" to managerId,
                    "summary" to "Removed manager ${manager.email} (${manager.displayName})".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminSaveRepairCategory(
        categoryId: String?,
        name: String,
        description: String,
        serviceType: ServiceType,
        active: Boolean,
        sortOrder: Long,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = name.trim()
        val docRef = if (categoryId.isNullOrBlank()) {
            db.collection("repair_categories").document()
        } else {
            db.collection("repair_categories").document(categoryId)
        }
        return runFirestoreWrite(OperationType.UPDATE, docRef.path) {
            require(cleanName.length in 2..80) {
                "Category or service name must be 2 to 80 characters."
            }
            val colRef = db.collection("repair_categories")
            val isColEmpty = colRef.limit(1).get().await().isEmpty
            val existing = docRef.get().await()
            val batch = db.batch()
            if (isColEmpty) {
                RepairCategories.DEFAULT_ITEMS.forEach { defItem ->
                    if (defItem.id != docRef.id) {
                        batch.set(
                            colRef.document(defItem.id),
                            mapOf(
                                "name" to defItem.name,
                                "description" to defItem.description,
                                "serviceType" to defItem.serviceType,
                                "active" to defItem.active,
                                "sortOrder" to defItem.sortOrder,
                                "updatedBy" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }
            if (!existing.exists()) {
                batch.set(
                    docRef,
                    mapOf(
                        "name" to cleanName,
                        "description" to description.trim().take(300),
                        "serviceType" to serviceType.name,
                        "active" to active,
                        "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    docRef,
                    mapOf(
                        "name" to cleanName,
                        "description" to description.trim().take(300),
                        "serviceType" to serviceType.name,
                        "active" to active,
                        "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to if (existing.exists()) "CATEGORY_UPDATED" else "CATEGORY_CREATED",
                    "targetType" to "CATEGORY",
                    "targetId" to docRef.id,
                    "summary" to "${serviceType.label}: $cleanName (active=$active)".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminDeleteRepairCategory(
        category: RepairCategoryItem,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.DELETE, "repair_categories/${category.id}") {
            val colRef = db.collection("repair_categories")
            val isColEmpty = colRef.limit(1).get().await().isEmpty
            val batch = db.batch()
            if (isColEmpty) {
                RepairCategories.DEFAULT_ITEMS.forEach { defItem ->
                    if (defItem.id != category.id) {
                        batch.set(
                            colRef.document(defItem.id),
                            mapOf(
                                "name" to defItem.name,
                                "description" to defItem.description,
                                "serviceType" to defItem.serviceType,
                                "active" to defItem.active,
                                "sortOrder" to defItem.sortOrder,
                                "updatedBy" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            } else {
                batch.delete(colRef.document(category.id))
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "CATEGORY_DELETED",
                    "targetType" to "CATEGORY",
                    "targetId" to category.id,
                    "summary" to "Deleted ${category.name}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminResetStandardCategories(adminName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_categories") {
            val colRef = db.collection("repair_categories")
            val existingDocs = colRef.get().await().documents
            val standardIds = RepairCategories.DEFAULT_ITEMS.map { it.id }.toSet()
            val batch = db.batch()
            existingDocs.forEach { doc ->
                if (doc.id !in standardIds) {
                    batch.delete(doc.reference)
                }
            }
            RepairCategories.DEFAULT_ITEMS.forEach { defItem ->
                batch.set(
                    colRef.document(defItem.id),
                    mapOf(
                        "name" to defItem.name,
                        "description" to defItem.description,
                        "serviceType" to defItem.serviceType,
                        "active" to defItem.active,
                        "sortOrder" to defItem.sortOrder,
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "CATEGORIES_RESET",
                    "targetType" to "CATEGORY",
                    "targetId" to "standard_8",
                    "summary" to "Reset service categories to the 8 standard WiFast categories".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminSaveCoAdmin(
        email: String,
        displayName: String,
        notes: String,
        status: ManagerStatus,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanEmail = email.trim().lowercase()
        val coAdminId = RepairCategories.normalizeEmailId(cleanEmail)
        return runFirestoreWrite(OperationType.UPDATE, "co_admins/$coAdminId") {
            require(cleanEmail.contains("@") && cleanEmail.length in 3..160) {
                "Enter a valid Google email address for the Co-Admin."
            }
            require(cleanEmail != "a27glenn@gmail.com") {
                "a27glenn@gmail.com is already the Primary Administrator."
            }
            require(displayName.trim().length in 1..80) {
                "Co-Admin display name is required."
            }
            val docRef = db.collection("co_admins").document(coAdminId)
            val existing = docRef.get().await()
            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    docRef,
                    mapOf(
                        "email" to cleanEmail,
                        "displayName" to displayName.trim().take(80),
                        "notes" to notes.trim().take(200),
                        "status" to status.name,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    docRef,
                    mapOf(
                        "email" to cleanEmail,
                        "displayName" to displayName.trim().take(80),
                        "notes" to notes.trim().take(200),
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Primary Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to if (existing.exists()) "COADMIN_UPDATED" else "COADMIN_CREATED",
                    "targetType" to "CO_ADMIN",
                    "targetId" to coAdminId,
                    "summary" to "Co-Admin $cleanEmail (${displayName.trim()}) set to ${status.label}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminDeleteCoAdmin(
        coAdmin: CoAdminRecord,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val coAdminId = coAdmin.id.ifBlank { RepairCategories.normalizeEmailId(coAdmin.email) }
        return runFirestoreWrite(OperationType.DELETE, "co_admins/$coAdminId") {
            val batch = db.batch()
            batch.delete(db.collection("co_admins").document(coAdminId))
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Primary Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "COADMIN_DELETED",
                    "targetType" to "CO_ADMIN",
                    "targetId" to coAdminId,
                    "summary" to "Removed Co-Admin ${coAdmin.email} (${coAdmin.displayName})".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun startOrGetSupportConversation(
        myName: String,
        myRole: UserRole
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanUid = uid.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val convId = "support_$cleanUid".take(128)
        return runFirestoreWrite(OperationType.CREATE, "conversations/$convId") {
            val docRef = db.collection("conversations").document(convId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = myName.trim().ifBlank { "WiFast User" }.take(80)
                docRef.set(
                    mapOf(
                        "channelType" to ConversationChannelType.SUPPORT.name,
                        "participantIds" to listOf(uid),
                        "participantNames" to mapOf(uid to safeName),
                        "participantRoles" to mapOf(uid to myRole.name),
                        "subject" to "WiFast Admin & Manager Support",
                        "relatedJobId" to "",
                        "lastMessageText" to "",
                        "lastSenderId" to uid,
                        "lastSenderName" to safeName,
                        "unreadBy" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            convId
        }
    }

    suspend fun startOrGetDirectConversation(
        targetUid: String,
        targetName: String,
        targetRole: UserRole,
        myName: String,
        myRole: UserRole,
        subject: String = "",
        relatedJobId: String = ""
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val sortedIds = listOf(uid, targetUid).distinct().sorted()
        val convId = ("dm_" + sortedIds.joinToString("_") { it.replace(Regex("[^a-zA-Z0-9_-]"), "_") }).take(128)
        return runFirestoreWrite(OperationType.CREATE, "conversations/$convId") {
            require(targetUid.isNotBlank() && targetUid != uid) { "Select another recipient to message." }
            val docRef = db.collection("conversations").document(convId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeMyName = myName.trim().ifBlank { "User" }.take(80)
                val safeTargetName = targetName.trim().ifBlank { "User" }.take(80)
                docRef.set(
                    mapOf(
                        "channelType" to ConversationChannelType.DIRECT.name,
                        "participantIds" to sortedIds,
                        "participantNames" to mapOf(uid to safeMyName, targetUid to safeTargetName),
                        "participantRoles" to mapOf(uid to myRole.name, targetUid to targetRole.name),
                        "subject" to subject.trim().take(160),
                        "relatedJobId" to relatedJobId.trim().take(128),
                        "lastMessageText" to "",
                        "lastSenderId" to uid,
                        "lastSenderName" to safeMyName,
                        "unreadBy" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            convId
        }
    }

    suspend fun sendDirectMessage(
        conversation: DirectConversation,
        senderName: String,
        senderRole: UserRole,
        text: String,
        attachmentBase64: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "conversations/${conversation.id}/messages") {
            require(text.trim().isNotEmpty() || attachmentBase64.isNotEmpty()) {
                "Enter a text message or attach a photo."
            }
            val safeSenderName = senderName.trim().ifBlank { "User" }.take(80)
            val cleanText = text.trim().take(2000)
            val updatedParticipants = (conversation.participantIds + uid).distinct().take(20)
            val updatedNames = conversation.participantNames.toMutableMap().apply {
                this[uid] = safeSenderName
            }
            val updatedRoles = conversation.participantRoles.toMutableMap().apply {
                this[uid] = senderRole.name
            }
            val isSupportFromStaff = conversation.channelType == ConversationChannelType.SUPPORT.name &&
                senderRole in listOf(UserRole.ADMIN, UserRole.CO_ADMIN, UserRole.MANAGER)
            val nextUnread = if (conversation.channelType == ConversationChannelType.SUPPORT.name) {
                if (isSupportFromStaff) {
                    conversation.participantIds.filter { it != uid }
                } else {
                    listOf("SUPPORT_TEAM")
                }
            } else {
                updatedParticipants.filter { it != uid }
            }

            val convRef = db.collection("conversations").document(conversation.id)
            val msgRef = convRef.collection("messages").document()
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "conversationId" to conversation.id,
                    "senderId" to uid,
                    "senderName" to safeSenderName,
                    "senderRole" to senderRole.name,
                    "text" to cleanText,
                    "attachmentBase64" to attachmentBase64,
                    "participantIds" to updatedParticipants,
                    "readBy" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                convRef,
                mapOf(
                    "participantIds" to updatedParticipants,
                    "participantNames" to updatedNames,
                    "participantRoles" to updatedRoles,
                    "lastMessageText" to cleanText.ifBlank { "[Photo attachment]" }.take(500),
                    "lastSenderId" to uid,
                    "lastSenderName" to safeSenderName,
                    "unreadBy" to nextUnread.take(25),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (conversation.channelType == ConversationChannelType.DIRECT.name) {
                updatedParticipants.filter { it != uid }.forEach { recipientId ->
                    batch.set(
                        db.collection("notifications").document(),
                        mapOf(
                            "recipientId" to recipientId,
                            "title" to "Message from $safeSenderName",
                            "body" to cleanText.ifBlank { "[Photo attachment]" }.take(120),
                            "type" to "DIRECT_MESSAGE",
                            "relatedJobId" to conversation.relatedJobId,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
        }
    }

    suspend fun markConversationRead(
        conversation: DirectConversation,
        isPrivilegedStaff: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val needsClear = uid in conversation.unreadBy ||
            (isPrivilegedStaff && conversation.channelType == ConversationChannelType.SUPPORT.name && "SUPPORT_TEAM" in conversation.unreadBy)
        if (!needsClear) return Result.success(Unit)
        return runFirestoreWrite(OperationType.UPDATE, "conversations/${conversation.id}") {
            val filteredUnread = conversation.unreadBy.filterNot {
                it == uid || (isPrivilegedStaff && conversation.channelType == ConversationChannelType.SUPPORT.name && it == "SUPPORT_TEAM")
            }
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "unreadBy" to filteredUnread,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // --- DEPARTMENTS CRUD (ADMIN / CO-ADMIN ONLY) ---
    suspend fun saveDepartment(
        deptId: String?,
        name: String,
        description: String,
        serviceCategories: List<String>,
        managerEmails: List<String>,
        managerNames: Map<String, String>,
        maxManagers: Long,
        active: Boolean,
        actorName: String,
        actorRole: UserRole,
        technicianIds: List<String> = emptyList(),
        technicianNames: Map<String, String> = emptyMap(),
        maxTechnicians: Long = 10L,
        serviceAreas: List<String> = emptyList()
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = name.trim()
        val docRef = if (deptId.isNullOrBlank()) {
            db.collection("departments").document()
        } else {
            db.collection("departments").document(deptId)
        }
        return runFirestoreWrite(OperationType.UPDATE, docRef.path) {
            require(actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) {
                "Only Admin or Co-Admin can create or update Departments."
            }
            require(cleanName.length in 2..80) { "Department name must be 2 to 80 characters." }
            val safeMax = maxManagers.coerceIn(2L, 20L)
            val safeMaxTechs = maxTechnicians.coerceIn(1L, 50L)
            val cleanEmails = managerEmails.map { it.trim().lowercase() }.filter { it.contains("@") }.distinct()
            require(cleanEmails.size <= safeMax.toInt()) {
                "Assigned managers (${cleanEmails.size}) exceed max slots ($safeMax). Increase Max Managers first."
            }
            val cleanTechIds = technicianIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            require(cleanTechIds.size <= safeMaxTechs.toInt()) {
                "Assigned technicians (${cleanTechIds.size}) exceed max slots ($safeMaxTechs). Increase Max Technicians first."
            }
            val cleanAreas = serviceAreas.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(30)
            val safeNames = cleanEmails.associateWith { em ->
                managerNames[em]?.trim()?.take(80)?.ifBlank { em.substringBefore("@") } ?: em.substringBefore("@")
            }
            val safeTechNames = cleanTechIds.associateWith { tId ->
                technicianNames[tId]?.trim()?.take(80)?.ifBlank { "Technician" } ?: "Technician"
            }
            val existing = docRef.get().await()
            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    docRef,
                    mapOf(
                        "name" to cleanName,
                        "description" to description.trim().take(300),
                        "serviceCategories" to serviceCategories.distinct().take(25),
                        "serviceAreas" to cleanAreas,
                        "managerEmails" to cleanEmails,
                        "managerNames" to safeNames,
                        "maxManagers" to safeMax,
                        "technicianIds" to cleanTechIds,
                        "technicianNames" to safeTechNames,
                        "maxTechnicians" to safeMaxTechs,
                        "active" to active,
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    docRef,
                    mapOf(
                        "name" to cleanName,
                        "description" to description.trim().take(300),
                        "serviceCategories" to serviceCategories.distinct().take(25),
                        "serviceAreas" to cleanAreas,
                        "managerEmails" to cleanEmails,
                        "managerNames" to safeNames,
                        "maxManagers" to safeMax,
                        "technicianIds" to cleanTechIds,
                        "technicianNames" to safeTechNames,
                        "maxTechnicians" to safeMaxTechs,
                        "active" to active,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Admin" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to if (existing.exists()) "DEPARTMENT_UPDATED" else "DEPARTMENT_CREATED",
                    "targetType" to "DEPARTMENT",
                    "targetId" to docRef.id,
                    "summary" to "Department '$cleanName' (managers=${cleanEmails.size}/$safeMax, techs=${cleanTechIds.size}/$safeMaxTechs)".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun deleteDepartment(
        department: Department,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.DELETE, "departments/${department.id}") {
            require(actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) {
                "Only Admin or Co-Admin can delete Departments."
            }
            val batch = db.batch()
            batch.delete(db.collection("departments").document(department.id))
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Admin" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "DEPARTMENT_DELETED",
                    "targetType" to "DEPARTMENT",
                    "targetId" to department.id,
                    "summary" to "Deleted department '${department.name}'".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    // --- PRODUCT MARKETPLACE CRUD & ORDERS ---
    suspend fun saveProduct(
        productId: String?,
        name: String,
        category: String,
        description: String,
        brandModel: String,
        priceCentavos: Long,
        stockCount: Long,
        unitLabel: String,
        imageBase64: String,
        active: Boolean,
        sellerName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = if (productId.isNullOrBlank()) {
            db.collection("products").document()
        } else {
            db.collection("products").document(productId)
        }
        return runFirestoreWrite(OperationType.UPDATE, docRef.path) {
            val cleanName = name.trim()
            require(cleanName.length in 2..120) { "Product name must be 2 to 120 characters." }
            require(category.trim().length in 2..80) { "Select a product category." }
            require(priceCentavos > 0L) { "Product price must be greater than ₱0.00." }
            require(stockCount >= 0L) { "Stock count cannot be negative." }
            val existing = docRef.get().await()
            val resolvedSeller = sellerName.trim().ifBlank { "WiFast Hub" }.take(80)
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "name" to cleanName,
                        "category" to category.trim().take(80),
                        "description" to description.trim().take(1000),
                        "brandModel" to brandModel.trim().take(120),
                        "priceCentavos" to priceCentavos,
                        "stockCount" to stockCount,
                        "unitLabel" to unitLabel.trim().ifBlank { "piece" }.take(40),
                        "imageBase64" to imageBase64,
                        "active" to active,
                        "sellerId" to uid,
                        "sellerName" to resolvedSeller,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "category" to category.trim().take(80),
                        "description" to description.trim().take(1000),
                        "brandModel" to brandModel.trim().take(120),
                        "priceCentavos" to priceCentavos,
                        "stockCount" to stockCount,
                        "unitLabel" to unitLabel.trim().ifBlank { "piece" }.take(40),
                        "imageBase64" to imageBase64,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun deleteProduct(product: ProductItem): Result<Unit> {
        return runFirestoreWrite(OperationType.DELETE, "products/${product.id}") {
            db.collection("products").document(product.id).delete().await()
        }
    }

    suspend fun placeProductOrder(
        product: ProductItem,
        customerName: String,
        contactPhone: String,
        deliveryAddress: String,
        cityArea: String,
        quantity: Long,
        paymentMethod: String,
        paymentReference: String,
        notes: String,
        referralCodeInput: String = "",
        affiliateProductPercent: Long = 5L,
        distanceKm: Long = 0L,
        deliveryBaseFeeCentavos: Long = 0L,
        deliveryPerKmFeeCentavos: Long = 0L,
        discountCentavos: Long = 0L,
        discountReason: String = "",
        affiliateFlatCommissionCentavos: Long = 5000L
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val orderRef = db.collection("product_orders").document()
        return runFirestoreWrite(OperationType.CREATE, orderRef.path) {
            require(product.active) { "This product is currently unavailable." }
            require(quantity in 1L..1000L) { "Order quantity must be between 1 and 1000." }
            require(product.stockCount >= quantity) {
                "Only ${product.stockCount} ${product.unitLabel}(s) left in stock."
            }
            require(contactPhone.trim().length >= 5) { "Valid contact phone number is required." }
            require(deliveryAddress.trim().length >= 3) { "Delivery address is required." }
            require(cityArea.trim().length >= 2) { "City / Area is required." }

            val userStoredCode = runCatching {
                db.collection("users").document(uid).get().await().getString("referredByCode").orEmpty()
            }.getOrDefault("")
            val effectiveInput = referralCodeInput.ifBlank { userStoredCode }
            val normalizedRefCode = AffiliateCodeHelper.extractCodeFromInput(effectiveInput)
            var resolvedReferrer: AffiliateProfile? = null
            if (normalizedRefCode.isNotBlank()) {
                val snap = db.collection("affiliate_profiles").document(normalizedRefCode).get().await()
                val prof = snap.toObject(AffiliateProfile::class.java)
                if (referralCodeInput.isNotBlank()) {
                    require(prof != null && snap.exists()) {
                        "Referral ID '$normalizedRefCode' was not found. Leave blank or verify the ID."
                    }
                    require(prof.ownerUid != uid) { "You cannot apply your own Affiliate ID." }
                }
                if (prof != null && snap.exists() && prof.ownerUid != uid) {
                    resolvedReferrer = prof
                }
            }

            val orderCode = "WFP-${Random.nextInt(1000, 9999)}"
            val safeDistanceKm = distanceKm.coerceIn(0L, 10_000L)
            val deliveryFeeCentavos = com.example.util.DeliveryFeeCalculator.calculateFeeCentavos(
                distanceKm = safeDistanceKm,
                baseFeeCentavos = deliveryBaseFeeCentavos,
                perKmFeeCentavos = deliveryPerKmFeeCentavos
            )
            val grossOrderCentavos = (product.priceCentavos * quantity) + deliveryFeeCentavos
            val appliedDiscount = discountCentavos.coerceIn(0L, grossOrderCentavos)
            val totalCentavos = (grossOrderCentavos - appliedDiscount).coerceAtLeast(0L)
            val remainingStock = (product.stockCount - quantity).coerceAtLeast(0L)

            val activeManagerUids = runCatching {
                db.collection("managers")
                    .whereEqualTo("status", ManagerStatus.ACTIVE.name)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.getString("uid")?.takeIf { mUid -> mUid.isNotBlank() && mUid != uid } }
                    .distinct()
                    .take(15)
            }.getOrDefault(emptyList())

            val orderMap = mutableMapOf<String, Any>(
                "orderCode" to orderCode,
                "customerId" to uid,
                "customerName" to customerName.trim().ifBlank { "Customer" }.take(80),
                "contactPhone" to contactPhone.trim().take(30),
                "deliveryAddress" to deliveryAddress.trim().take(250),
                "cityArea" to cityArea.trim().take(100),
                "productId" to product.id,
                "productName" to product.name.take(120),
                "productCategory" to product.category.take(80),
                "unitPriceCentavos" to product.priceCentavos,
                "quantity" to quantity,
                "distanceKm" to safeDistanceKm,
                "deliveryFeeCentavos" to deliveryFeeCentavos,
                "discountCentavos" to appliedDiscount,
                "discountReason" to discountReason.trim().take(300),
                "totalCentavos" to totalCentavos,
                "paymentMethod" to paymentMethod.trim().ifBlank { "Cash on Delivery" }.take(40),
                "paymentReference" to paymentReference.trim().take(80),
                "status" to ProductOrderStatus.PENDING.name,
                "notes" to notes.trim().take(400),
                "assignedTechnicianId" to "",
                "assignedTechnicianName" to "",
                "assignedByManagerId" to "",
                "deliveryNotes" to "",
                "hasTechReview" to false,
                "techRating" to 0L,
                "techReviewComment" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (resolvedReferrer != null) {
                orderMap["referredByCode"] = resolvedReferrer.code
                orderMap["referredByUid"] = resolvedReferrer.ownerUid
            }

            val batch = db.batch()
            batch.set(orderRef, orderMap)
            batch.update(
                db.collection("products").document(product.id),
                mapOf(
                    "stockCount" to remainingStock,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (resolvedReferrer != null) {
                val useFlat = affiliateFlatCommissionCentavos > 0L
                val safePct = if (useFlat) 0L else affiliateProductPercent.coerceIn(0L, 50L)
                val commission = if (useFlat) {
                    affiliateFlatCommissionCentavos.coerceIn(0L, 1_000_000L)
                } else {
                    AffiliateCodeHelper.computeCommissionCentavos(totalCentavos, safePct)
                }
                batch.set(
                    db.collection("affiliate_referrals").document("order_${orderRef.id}"),
                    mapOf(
                        "referrerUid" to resolvedReferrer.ownerUid,
                        "referrerCode" to resolvedReferrer.code,
                        "referrerName" to resolvedReferrer.ownerName.ifBlank { "Partner" }.take(80),
                        "referrerRole" to resolvedReferrer.ownerRole,
                        "referredUid" to uid,
                        "referredName" to customerName.trim().ifBlank { "Customer" }.take(80),
                        "referralType" to AffiliateReferralType.PRODUCT_ORDER.name,
                        "relatedEntityId" to orderRef.id,
                        "relatedCode" to orderCode,
                        "transactionAmountCentavos" to totalCentavos,
                        "commissionPercent" to safePct,
                        "commissionCentavos" to commission,
                        "status" to AffiliateReferralStatus.PENDING.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            activeManagerUids.forEach { mgrUid ->
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to mgrUid,
                        "title" to "New Product Order ($orderCode)",
                        "body" to "$customerName ordered ${quantity}x ${product.name}.",
                        "type" to "PRODUCT_ORDER",
                        "relatedJobId" to "",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            orderCode
        }
    }

    suspend fun updateProductOrderStatus(
        order: ProductOrder,
        newStatus: ProductOrderStatus,
        notes: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "product_orders/${order.id}") {
            val batch = db.batch()
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "notes" to notes.trim().ifBlank { order.notes }.take(400),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newStatus in listOf(
                    ProductOrderStatus.SHIPPED,
                    ProductOrderStatus.NEAR_LOCATION,
                    ProductOrderStatus.ARRIVED,
                    ProductOrderStatus.DELIVERED
                )
            ) {
                updates["deliveryStageUpdatedAt"] = FieldValue.serverTimestamp()
            }
            if (newStatus == ProductOrderStatus.DELIVERED) {
                updates["deliveredAt"] = FieldValue.serverTimestamp()
                val affRef = db.collection("affiliate_referrals").document("order_${order.id}")
                val affSnap = runCatching { affRef.get().await() }.getOrNull()
                if (affSnap != null && affSnap.exists()) {
                    batch.update(
                        affRef,
                        mapOf(
                            "status" to AffiliateReferralStatus.APPROVED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.update(db.collection("product_orders").document(order.id), updates)
            if (newStatus == ProductOrderStatus.CANCELLED && order.status != ProductOrderStatus.CANCELLED.name) {
                val prodRef = db.collection("products").document(order.productId)
                val prodSnap = prodRef.get().await()
                if (prodSnap.exists()) {
                    val curStock = (prodSnap.getLong("stockCount") ?: 0L).coerceAtLeast(0L)
                    batch.update(
                        prodRef,
                        mapOf(
                            "stockCount" to (curStock + order.quantity).coerceAtMost(100000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            val title = "Order ${order.orderCode}: ${newStatus.label}".take(120)
            val body = "${order.quantity}x ${order.productName} is now ${newStatus.label}.".take(400)
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to order.customerId,
                    "title" to title,
                    "body" to body,
                    "type" to if (newStatus in listOf(
                            ProductOrderStatus.SHIPPED,
                            ProductOrderStatus.NEAR_LOCATION,
                            ProductOrderStatus.ARRIVED
                        )
                    ) "ORDER_DELIVERY_UPDATE" else "PRODUCT_ORDER",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (newStatus in listOf(
                    ProductOrderStatus.SHIPPED,
                    ProductOrderStatus.NEAR_LOCATION,
                    ProductOrderStatus.ARRIVED
                )
            ) {
                batch.set(
                    db.collection("push_outbox").document(),
                    mapOf(
                        "targetUid" to order.customerId,
                        "senderUid" to uid,
                        "title" to title,
                        "body" to body,
                        "eventType" to "ORDER_${newStatus.name}",
                        "relatedId" to order.id,
                        "status" to "QUEUED",
                        "channel" to "FCM",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun assignTechnicianToProductOrder(
        order: ProductOrder,
        technician: TechnicianProfile,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "product_orders/${order.id}") {
            require(technician.approvalStatus == TechApprovalStatus.APPROVED.name) {
                "Only verified active technicians can be assigned for delivery."
            }
            assertManagerDepartmentScope(
                departmentId = "",
                category = order.productCategory,
                techId = technician.techId,
                actorRole = actorRole
            )
            val nextStatus = if (order.status == ProductOrderStatus.PENDING.name) {
                ProductOrderStatus.CONFIRMED.name
            } else {
                order.status
            }
            val techTitle = "New Product Delivery (${order.orderCode})".take(120)
            val techBody = "Deliver ${order.quantity}x ${order.productName} to ${order.customerName} (${order.cityArea}).".take(400)
            val batch = db.batch()
            batch.update(
                db.collection("product_orders").document(order.id),
                mapOf(
                    "assignedTechnicianId" to technician.techId,
                    "assignedTechnicianName" to technician.displayName.take(80),
                    "assignedByManagerId" to uid,
                    "status" to nextStatus,
                    "deliveryNotes" to "Assigned to ${technician.displayName} for delivery".take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to technician.techId,
                    "title" to techTitle,
                    "body" to techBody,
                    "type" to "DELIVERY_ASSIGNED",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("push_outbox").document(),
                mapOf(
                    "targetUid" to technician.techId,
                    "senderUid" to uid,
                    "title" to techTitle,
                    "body" to techBody,
                    "eventType" to "TECH_DELIVERY_ASSIGNED",
                    "relatedId" to order.id,
                    "status" to "QUEUED",
                    "channel" to "FCM",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to order.customerId,
                    "title" to "Delivery Technician Assigned (${order.orderCode})",
                    "body" to "${technician.displayName} will deliver your ${order.productName}.".take(400),
                    "type" to "PRODUCT_ORDER",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Staff" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "DELIVERY_TECH_ASSIGNED",
                    "targetType" to "PRODUCT_ORDER",
                    "targetId" to order.id,
                    "summary" to "Assigned ${technician.displayName} to deliver ${order.orderCode}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun technicianUpdateProductDeliveryStatus(
        order: ProductOrder,
        newStatus: ProductOrderStatus,
        deliveryNotes: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "product_orders/${order.id}") {
            require(order.assignedTechnicianId == uid) {
                "Only the assigned delivery technician can update this order."
            }
            require(
                newStatus in listOf(
                    ProductOrderStatus.SHIPPED,
                    ProductOrderStatus.NEAR_LOCATION,
                    ProductOrderStatus.ARRIVED,
                    ProductOrderStatus.DELIVERED
                )
            ) {
                "Delivery status must be On the Way, Near Location, Arrived, or Delivered."
            }
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "deliveryNotes" to deliveryNotes.trim().ifBlank { "Status updated to ${newStatus.label}" }.take(400),
                "deliveryStageUpdatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newStatus == ProductOrderStatus.DELIVERED) {
                updates["deliveredAt"] = FieldValue.serverTimestamp()
            }
            val batch = db.batch()
            batch.update(db.collection("product_orders").document(order.id), updates)
            if (newStatus == ProductOrderStatus.DELIVERED) {
                val affRef = db.collection("affiliate_referrals").document("order_${order.id}")
                val affSnap = runCatching { affRef.get().await() }.getOrNull()
                if (affSnap != null && affSnap.exists()) {
                    batch.update(
                        affRef,
                        mapOf(
                            "status" to AffiliateReferralStatus.APPROVED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                applyTechnicianRewardToBatch(
                    batch = batch,
                    techId = uid,
                    rewardKey = "order_${order.id}",
                    deltaPoints = TechnicianRewardHelper.PRODUCT_DELIVERY_POINTS,
                    incrementCompleted = true,
                    isJobCompletion = true
                )
            }
            val courierName = order.assignedTechnicianName.ifBlank { "Your delivery technician" }
            val customerTitle = "Delivery (${order.orderCode}): ${newStatus.label}".take(120)
            val customerBody = when (newStatus) {
                ProductOrderStatus.SHIPPED -> "$courierName is on the way with your ${order.productName}."
                ProductOrderStatus.NEAR_LOCATION -> "$courierName is near your location with your ${order.productName}."
                ProductOrderStatus.ARRIVED -> "$courierName has arrived at your location with your ${order.productName}."
                ProductOrderStatus.DELIVERED -> "${order.productName} has been delivered by $courierName. You can now rate your delivery technician."
                else -> "${order.productName} status: ${newStatus.label}."
            }.take(400)

            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to order.customerId,
                    "title" to customerTitle,
                    "body" to customerBody,
                    "type" to if (newStatus == ProductOrderStatus.DELIVERED) "PRODUCT_ORDER" else "ORDER_DELIVERY_UPDATE",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("push_outbox").document(),
                mapOf(
                    "targetUid" to order.customerId,
                    "senderUid" to uid,
                    "title" to customerTitle,
                    "body" to customerBody,
                    "eventType" to "ORDER_${newStatus.name}",
                    "relatedId" to order.id,
                    "status" to "QUEUED",
                    "channel" to "FCM",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun submitDeliveryTechnicianReview(
        order: ProductOrder,
        tech: TechnicianProfile?,
        rating: Int,
        comment: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reviewId = "order_${order.id}"
        return runFirestoreWrite(OperationType.CREATE, "reviews/$reviewId") {
            require(order.customerId == uid) { "Only the ordering customer can rate delivery performance." }
            require(order.status == ProductOrderStatus.DELIVERED.name) { "You can rate after delivery is completed." }
            require(!order.hasTechReview) { "Delivery technician rating was already submitted." }
            require(order.assignedTechnicianId.isNotBlank()) { "No technician assigned to this delivery." }
            require(rating in 1..5) { "Rating must be between 1 and 5 stars." }

            val cleanComment = comment.trim().take(500)
            val batch = db.batch()
            batch.set(
                db.collection("reviews").document(reviewId),
                mapOf(
                    "jobId" to reviewId,
                    "jobCode" to order.orderCode,
                    "orderId" to order.id,
                    "customerId" to uid,
                    "customerName" to order.customerName.ifBlank { "Customer" }.take(80),
                    "technicianId" to order.assignedTechnicianId,
                    "technicianName" to order.assignedTechnicianName.ifBlank { "Technician" }.take(80),
                    "rating" to rating.toLong(),
                    "comment" to cleanComment,
                    "adminEditAuthorized" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("product_orders").document(order.id),
                mapOf(
                    "hasTechReview" to true,
                    "techRating" to rating.toLong(),
                    "techReviewComment" to cleanComment,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val prevCount = tech?.ratingCount ?: 0L
            val prevAvg = tech?.ratingAvg ?: 0.0
            val newCount = prevCount + 1L
            val newAvg = ((prevAvg * prevCount) + rating.toDouble()) / newCount.toDouble()
            val techRef = db.collection("technicians").document(order.assignedTechnicianId)
            val techSnap = runCatching { techRef.get().await() }.getOrNull()
            val techUpdates = mutableMapOf<String, Any>(
                "ratingAvg" to newAvg,
                "ratingCount" to newCount,
                "lastReviewJobId" to reviewId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val reviewDelta = when (rating) {
                5 -> TechnicianRewardHelper.REVIEW_FIVE_STAR_POINTS
                4 -> TechnicianRewardHelper.REVIEW_FOUR_STAR_POINTS
                else -> 0L
            }
            if (reviewDelta > 0L && techSnap != null && techSnap.exists()) {
                val rewardKey = "rev_$reviewId"
                if (techSnap.getString("lastRewardJobId").orEmpty() != rewardKey) {
                    val curPts = (techSnap.getLong("rewardPoints") ?: 0L).coerceAtLeast(0L)
                    val curBadges = (techSnap.get("rewardBadges") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                    val reward = TechnicianRewardHelper.computeRewardUpdate(
                        currentPoints = curPts,
                        existingBadges = curBadges,
                        deltaPoints = reviewDelta,
                        isFiveStarReview = rating == 5
                    )
                    techUpdates["rewardPoints"] = reward.points
                    techUpdates["rewardTier"] = reward.tier
                    techUpdates["rewardBadges"] = reward.badges
                    techUpdates["lastRewardJobId"] = rewardKey
                }
            }
            batch.update(techRef, techUpdates)
            batch.commit().await()
        }
    }

    suspend fun redeemAppDownloadReferral(
        referralCodeInput: String,
        referredName: String,
        bonusCentavos: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val referralId = "app_$uid"
        return runFirestoreWrite(OperationType.CREATE, "affiliate_referrals/$referralId") {
            val code = AffiliateCodeHelper.extractCodeFromInput(referralCodeInput)
            require(code.length >= 4) { "Enter a valid Affiliate ID or invitation link." }
            val affSnap = db.collection("affiliate_profiles").document(code).get().await()
            val prof = affSnap.toObject(AffiliateProfile::class.java)
            require(prof != null && affSnap.exists()) { "Affiliate ID '$code' was not found." }
            require(prof.ownerUid != uid) { "You cannot redeem your own Affiliate ID." }

            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val existingRefUid = userSnap.getString("referredByUid").orEmpty()
            require(existingRefUid.isBlank()) { "You have already redeemed a referrer Affiliate ID." }
            require(!db.collection("affiliate_referrals").document(referralId).get().await().exists()) {
                "App download referral was already recorded for your account."
            }

            val safeBonus = bonusCentavos.coerceIn(0L, 1_000_000L)
            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "referredByCode" to prof.code,
                    "referredByUid" to prof.ownerUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("affiliate_referrals").document(referralId),
                mapOf(
                    "referrerUid" to prof.ownerUid,
                    "referrerCode" to prof.code,
                    "referrerName" to prof.ownerName.ifBlank { "Partner" }.take(80),
                    "referrerRole" to prof.ownerRole,
                    "referredUid" to uid,
                    "referredName" to referredName.trim().ifBlank { "WiFast User" }.take(80),
                    "referralType" to AffiliateReferralType.APP_DOWNLOAD.name,
                    "relatedEntityId" to uid,
                    "relatedCode" to "APP-INVITE",
                    "transactionAmountCentavos" to 0L,
                    "commissionPercent" to 0L,
                    "commissionCentavos" to safeBonus,
                    "status" to AffiliateReferralStatus.APPROVED.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to prof.ownerUid,
                    "title" to "New Affiliate App Referral!",
                    "body" to "${referredName.ifBlank { "A new user" }} joined using your Affiliate ID (${prof.code}).",
                    "type" to "AFFILIATE_REFERRAL",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminUpdateAffiliateReferralStatus(
        referral: AffiliateReferral,
        newStatus: AffiliateReferralStatus,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "affiliate_referrals/${referral.id}") {
            val batch = db.batch()
            batch.update(
                db.collection("affiliate_referrals").document(referral.id),
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to referral.referrerUid,
                    "title" to "Affiliate Commission ${newStatus.label}",
                    "body" to "Referral ${referral.relatedCode} commission (${CurrencyFormatter.formatCentavos(referral.commissionCentavos)}) is now ${newStatus.label}.",
                    "type" to "AFFILIATE_PAYOUT",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "AFFILIATE_STATUS_UPDATED",
                    "targetType" to "AFFILIATE_REFERRAL",
                    "targetId" to referral.id,
                    "summary" to "Marked referral ${referral.id} (${referral.referrerCode}) as ${newStatus.name}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun recordAffiliateVisitOrSignIn(
        referralCodeInput: String,
        isSignIn: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val code = AffiliateCodeHelper.extractCodeFromInput(referralCodeInput)
        if (code.length < 4) return Result.success(Unit)
        return runFirestoreWrite(OperationType.UPDATE, "affiliate_profiles/$code") {
            val affRef = db.collection("affiliate_profiles").document(code)
            val snap = affRef.get().await()
            if (snap.exists() && snap.getString("ownerUid") != uid) {
                val curClicks = (snap.getLong("clickCount") ?: 0L).coerceAtLeast(0L)
                val curSignIns = (snap.getLong("signInCount") ?: 0L).coerceAtLeast(0L)
                affRef.update(
                    mapOf(
                        "clickCount" to (curClicks + 1L),
                        "signInCount" to (curSignIns + if (isSignIn) 1L else 0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun requestAffiliatePayout(
        affiliateCode: String,
        affiliateName: String,
        affiliateRole: UserRole,
        referrals: List<AffiliateReferral>,
        method: String,
        accountDetails: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val payoutRef = db.collection("affiliate_payout_requests").document()
        return runFirestoreWrite(OperationType.CREATE, payoutRef.path) {
            val approvedReferrals = referrals.filter {
                it.status == AffiliateReferralStatus.APPROVED.name && it.commissionCentavos > 0L
            }
            require(approvedReferrals.isNotEmpty()) {
                "No approved unpaid affiliate commissions ready for payout yet."
            }
            require(accountDetails.trim().length >= 3) {
                "Enter your payout account details (e.g., GCash number or bank account)."
            }
            val totalCentavos = approvedReferrals.sumOf { it.commissionCentavos }
            val referralIds = approvedReferrals.map { it.id }.take(200)
            val activeManagerUids = runCatching {
                db.collection("managers")
                    .whereEqualTo("status", ManagerStatus.ACTIVE.name)
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.getString("uid")?.takeIf { mUid -> mUid.isNotBlank() && mUid != uid } }
                    .distinct()
                    .take(20)
            }.getOrDefault(emptyList())

            val safeName = affiliateName.trim().ifBlank { "WiFast Partner" }.take(80)
            val safeCode = AffiliateCodeHelper.extractCodeFromInput(affiliateCode)
                .ifBlank { AffiliateCodeHelper.generateCodeForUid(uid) }
            val batch = db.batch()
            batch.set(
                payoutRef,
                mapOf(
                    "affiliateUid" to uid,
                    "affiliateCode" to safeCode,
                    "affiliateName" to safeName,
                    "affiliateRole" to affiliateRole.name,
                    "amountCentavos" to totalCentavos,
                    "method" to method.trim().ifBlank { "GCash" }.take(40),
                    "accountDetails" to accountDetails.trim().take(200),
                    "status" to PayoutStatus.PENDING.name,
                    "payoutReference" to "",
                    "managerNotes" to "",
                    "processedBy" to "",
                    "referralIds" to referralIds,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val title = "Affiliate Payout Request (${safeCode})".take(120)
            val body = "$safeName requested ${CurrencyFormatter.formatCentavos(totalCentavos)} payout via $method.".take(400)
            activeManagerUids.forEach { mgrUid ->
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to mgrUid,
                        "title" to title,
                        "body" to body,
                        "type" to "AFFILIATE_PAYOUT_REQUEST",
                        "relatedJobId" to "",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("push_outbox").document(),
                    mapOf(
                        "targetUid" to mgrUid,
                        "senderUid" to uid,
                        "title" to title,
                        "body" to body,
                        "eventType" to "AFFILIATE_PAYOUT_REQUEST",
                        "relatedId" to payoutRef.id,
                        "status" to "QUEUED",
                        "channel" to "FCM",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun processAffiliatePayout(
        request: AffiliatePayoutRequest,
        newStatus: PayoutStatus,
        reference: String,
        notes: String,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "affiliate_payout_requests/${request.id}") {
            val batch = db.batch()
            batch.update(
                db.collection("affiliate_payout_requests").document(request.id),
                mapOf(
                    "status" to newStatus.name,
                    "payoutReference" to reference.trim().take(80),
                    "managerNotes" to notes.trim().take(400),
                    "processedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (newStatus == PayoutStatus.PAID) {
                request.referralIds.forEach { refId ->
                    batch.update(
                        db.collection("affiliate_referrals").document(refId),
                        mapOf(
                            "status" to AffiliateReferralStatus.PAID.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            val title = "Affiliate Payout ${newStatus.label}".take(120)
            val body = buildString {
                append("Your payout request of ")
                append(CurrencyFormatter.formatCentavos(request.amountCentavos))
                append(" is now ")
                append(newStatus.label)
                if (reference.isNotBlank()) {
                    append(" • Ref: ")
                    append(reference.trim())
                }
                if (notes.isNotBlank()) {
                    append(" • ")
                    append(notes.trim())
                }
            }.take(400)
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to request.affiliateUid,
                    "title" to title,
                    "body" to body,
                    "type" to "AFFILIATE_PAYOUT",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("push_outbox").document(),
                mapOf(
                    "targetUid" to request.affiliateUid,
                    "senderUid" to uid,
                    "title" to title,
                    "body" to body,
                    "eventType" to "AFFILIATE_PAYOUT_${newStatus.name}",
                    "relatedId" to request.id,
                    "status" to "QUEUED",
                    "channel" to "FCM",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Manager" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "AFFILIATE_PAYOUT_${newStatus.name}",
                    "targetType" to "AFFILIATE_PAYOUT",
                    "targetId" to request.id,
                    "summary" to "${request.affiliateCode} (${CurrencyFormatter.formatCentavos(request.amountCentavos)}) -> ${newStatus.label}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun saveFcmToken(token: String, role: UserRole): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanToken = token.trim().take(512)
        if (cleanToken.length < 10) return Result.success(Unit)
        return runFirestoreWrite(OperationType.UPDATE, "user_fcm_tokens/$uid") {
            db.collection("user_fcm_tokens").document(uid).set(
                mapOf(
                    "uid" to uid,
                    "token" to cleanToken,
                    "platform" to "ANDROID",
                    "role" to role.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun managerMarkJobCompleted(
        job: RepairJob,
        actorName: String,
        actorRole: UserRole = UserRole.MANAGER,
        notes: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            val cleanNotes = notes.trim()
                .ifBlank { "${if (actorRole == UserRole.ADMIN) "Admin" else "Manager"} marked ${job.jobCode} completed." }
                .take(1000)
            val ledgerRef = db.collection("commission_ledger").document(job.id)
            val ledgerExists = if (job.quotedTotalCentavos > 0L && job.technicianId.isNotBlank()) {
                runCatching { ledgerRef.get().await().exists() }.getOrDefault(false)
            } else {
                true
            }
            val affRef = db.collection("affiliate_referrals").document("repair_${job.id}")
            val affSnap = runCatching { affRef.get().await() }.getOrNull()

            val batch = db.batch()
            batch.update(
                db.collection("repair_jobs").document(job.id),
                mapOf(
                    "status" to JobStatus.COMPLETED.name,
                    "latestNotes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (!ledgerExists && job.quotedTotalCentavos > 0L && job.technicianId.isNotBlank()) {
                val calc = CommissionCalculator.calculate(
                    laborCentavos = job.quotedLaborCentavos,
                    partsCentavos = job.quotedPartsCentavos + job.extraPartsCentavos,
                    travelCentavos = job.quotedTravelCentavos,
                    otherCentavos = job.quotedOtherCentavos,
                    commissionRatePercent = job.commissionRatePercent,
                    discountCentavos = job.discountCentavos
                )
                batch.set(
                    ledgerRef,
                    mapOf(
                        "jobId" to job.id,
                        "jobCode" to job.jobCode,
                        "customerId" to job.customerId,
                        "technicianId" to job.technicianId,
                        "technicianName" to job.technicianName.ifBlank { "Technician" },
                        "category" to job.category.ifBlank { "Other" },
                        "laborCentavos" to calc.laborCentavos,
                        "partsCentavos" to calc.partsCentavos,
                        "travelCentavos" to calc.travelCentavos,
                        "otherCentavos" to calc.otherCentavos,
                        "discountCentavos" to calc.discountCentavos,
                        "discountReason" to job.discountReason.trim().take(300),
                        "totalCustomerChargeCentavos" to calc.totalCustomerChargeCentavos,
                        "commissionRatePercent" to calc.commissionRatePercent,
                        "commissionCentavos" to calc.commissionCentavos,
                        "technicianLaborEarningsCentavos" to calc.technicianLaborEarningsCentavos,
                        "technicianTotalPayableCentavos" to calc.technicianTotalPayableCentavos,
                        "settlementStatus" to SettlementStatus.UNSETTLED.name,
                        "payoutRequestId" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (affSnap != null && affSnap.exists()) {
                val pct = (affSnap.getLong("commissionPercent") ?: 0L).coerceIn(0L, 50L)
                val amt = job.quotedTotalCentavos.coerceAtLeast(affSnap.getLong("transactionAmountCentavos") ?: 0L)
                val existingComm = (affSnap.getLong("commissionCentavos") ?: 0L).coerceAtLeast(0L)
                val comm = if (pct == 0L && existingComm > 0L) {
                    existingComm
                } else {
                    AffiliateCodeHelper.computeCommissionCentavos(amt, pct)
                }
                batch.update(
                    affRef,
                    mapOf(
                        "transactionAmountCentavos" to amt,
                        "commissionCentavos" to comm,
                        "status" to AffiliateReferralStatus.APPROVED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (job.customerId.isNotBlank() && job.customerId != uid) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.customerId,
                        "title" to "Repair Completed: ${job.jobCode}".take(120),
                        "body" to cleanNotes.take(400),
                        "type" to "JOB_COMPLETED",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (job.technicianId.isNotBlank() && job.technicianId != uid) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.technicianId,
                        "title" to "Job Marked Completed: ${job.jobCode}".take(120),
                        "body" to "${actorName.ifBlank { actorRole.name }} marked ${job.jobCode} completed.".take(400),
                        "type" to "JOB_COMPLETED",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (job.technicianId.isNotBlank()) {
                applyTechnicianRewardToBatch(
                    batch = batch,
                    techId = job.technicianId,
                    rewardKey = job.id,
                    deltaPoints = TechnicianRewardHelper.JOB_COMPLETION_POINTS,
                    incrementCompleted = true,
                    isJobCompletion = true
                )
            }

            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { actorRole.name }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "JOB_MARKED_COMPLETED",
                    "targetType" to "REPAIR_JOB",
                    "targetId" to job.id,
                    "summary" to "${actorRole.name} marked ${job.jobCode} COMPLETED".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
        }
    }

    suspend fun managerCreateCustomerRepairJob(
        customer: UserProfile,
        category: String,
        deviceModel: String,
        problemDescription: String,
        cityArea: String,
        fullAddress: String,
        contactPhone: String,
        preferredSchedule: String,
        preferredDateMillis: Long = 0L,
        commissionRatePercent: Long = 20L,
        departmentId: String = "",
        actorName: String,
        actorRole: UserRole = UserRole.MANAGER
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val jobRef = db.collection("repair_jobs").document()
        return runFirestoreWrite(OperationType.CREATE, jobRef.path) {
            require(customer.uid.isNotBlank()) { "Valid customer account required." }
            require(deviceModel.trim().isNotEmpty()) { "Device or equipment info is required." }
            require(problemDescription.trim().length >= 5) { "Problem description must be at least 5 characters." }
            require(cityArea.trim().length >= 2) { "City / Barangay area is required." }
            require(fullAddress.trim().length >= 3) { "Complete address is required." }
            require(contactPhone.trim().length >= 5) { "Contact phone number is required." }

            val allDepts = runCatching {
                db.collection("departments").get().await().documents.mapNotNull { doc ->
                    doc.toObject(Department::class.java)?.copy(id = doc.id)
                }
            }.getOrDefault(emptyList())
            val allBranches = runCatching {
                db.collection("branches").get().await().documents.mapNotNull { doc ->
                    doc.toObject(Branch::class.java)?.copy(id = doc.id)
                }
            }.getOrDefault(emptyList())
            val resolution = CityDepartmentRouter.resolveDepartmentAndBranchForRepair(
                cityArea = cityArea,
                fullAddress = fullAddress,
                category = category,
                departments = allDepts,
                branches = allBranches,
                explicitDepartmentId = departmentId
            )

            val codeNum = Random.nextInt(1000, 9999)
            val jobCode = "WF-2026-$codeNum"
            val customerLabel = customer.displayName.ifBlank { "Customer" }.take(80)
            val jobPayload = mutableMapOf<String, Any>(
                "jobCode" to jobCode,
                "customerId" to customer.uid,
                "customerName" to customerLabel,
                "category" to category.take(80),
                "deviceModel" to deviceModel.trim().take(120),
                "problemDescription" to problemDescription.trim().take(1500),
                "cityArea" to cityArea.trim().take(120),
                "preferredSchedule" to preferredSchedule.trim().ifBlank { "Flexible" }.take(120),
                "status" to JobStatus.PENDING.name,
                "technicianId" to "",
                "technicianName" to "",
                "requestedTechnicianId" to "",
                "requestedTechnicianName" to "",
                "managerApprovalStatus" to "NONE",
                "assignedByManagerId" to "",
                "createdByManagerId" to uid,
                "departmentId" to resolution.departmentId.trim().take(128),
                "branchId" to resolution.branchId.trim().take(128),
                "activeQuotationId" to "",
                "quotedLaborCentavos" to 0L,
                "quotedPartsCentavos" to 0L,
                "quotedTravelCentavos" to 0L,
                "quotedOtherCentavos" to 0L,
                "quotedTotalCentavos" to 0L,
                "paymentStatus" to PaymentStatus.UNPAID.name,
                "paidAmountCentavos" to 0L,
                "commissionRatePercent" to commissionRatePercent.coerceIn(0L, 50L),
                "commissionCentavos" to 0L,
                "technicianEarningsCentavos" to 0L,
                "hasReview" to false,
                "memberUids" to listOf(customer.uid),
                "latestNotes" to "Created on behalf of $customerLabel by ${actorName.ifBlank { actorRole.name }}.",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (preferredDateMillis > 0L) {
                jobPayload["preferredDateMillis"] = preferredDateMillis
            }

            val batch = db.batch()
            batch.set(jobRef, jobPayload)
            batch.set(
                jobRef.collection("private").document("contact"),
                mapOf(
                    "jobId" to jobRef.id,
                    "customerId" to customer.uid,
                    "contactPhone" to contactPhone.trim().take(30),
                    "fullAddress" to fullAddress.trim().take(250),
                    "memberUids" to listOf(customer.uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to customer.uid,
                    "title" to "Repair Order Created ($jobCode)",
                    "body" to "${actorName.ifBlank { "WiFast Desk" }} logged your ${category.ifBlank { "Repair" }} request for ${deviceModel.trim()}.",
                    "type" to "NEW_JOB",
                    "relatedJobId" to jobRef.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { actorRole.name }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "MANAGER_CREATED_REPAIR",
                    "targetType" to "REPAIR_JOB",
                    "targetId" to jobRef.id,
                    "summary" to "Created $jobCode for ${customer.accountNumber.ifBlank { customerLabel }}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            jobCode
        }
    }

    private suspend fun assertManagerDepartmentScope(
        departmentId: String,
        category: String,
        techId: String,
        actorRole: UserRole
    ) {
        if (actorRole != UserRole.MANAGER) return
        val uid = auth.currentUser?.uid.orEmpty()
        val callerEmail = auth.currentUser?.email.orEmpty().trim().lowercase()
        val callerEmailKey = if (callerEmail.isNotBlank()) RepairCategories.normalizeEmailId(callerEmail) else ""
        val callerIsBootstrapAdmin = callerEmail == "a27glenn@gmail.com"
        if (callerIsBootstrapAdmin) return
        val callerHasAdminDoc = uid.isNotBlank() && runCatching {
            db.collection("admins").document(uid).get().await().exists()
        }.getOrDefault(false)
        if (callerHasAdminDoc) return
        val callerIsActiveCoAdmin = callerEmailKey.isNotBlank() && runCatching {
            val snap = db.collection("co_admins").document(callerEmailKey).get().await()
            snap.exists() && snap.getString("status") == ManagerStatus.ACTIVE.name
        }.getOrDefault(false)
        if (callerIsActiveCoAdmin) return

        val allDepts = runCatching {
            db.collection("departments").get().await().documents.mapNotNull { doc ->
                doc.toObject(Department::class.java)?.copy(id = doc.id)
            }
        }.getOrDefault(emptyList())

        val matchingDepts = when {
            departmentId.isNotBlank() -> allDepts.filter { it.id == departmentId }
            category.isNotBlank() -> allDepts.filter { dept ->
                dept.active && dept.serviceCategories.any {
                    it.equals("All", ignoreCase = true) || it.equals(category, ignoreCase = true)
                }
            }
            else -> emptyList()
        }
        if (matchingDepts.isEmpty()) return

        val managedDepts = matchingDepts.filter { dept ->
            dept.managerEmails.isEmpty() || (callerEmail.isNotBlank() && dept.managerEmails.any { mgrEmail ->
                val cleanMgr = mgrEmail.trim().lowercase()
                cleanMgr == callerEmail || RepairCategories.normalizeEmailId(cleanMgr) == callerEmailKey
            })
        }
        if (matchingDepts.any { it.managerEmails.isNotEmpty() } && managedDepts.isEmpty()) {
            throw IllegalArgumentException(
                "Access restricted: only managers assigned to the ${matchingDepts.first().name} department can manage this assignment."
            )
        }
        val scopedDepts = managedDepts.ifEmpty { matchingDepts }
        if (techId.isNotBlank() && scopedDepts.any { it.technicianIds.isNotEmpty() }) {
            val allowedByAnyDept = scopedDepts.any { it.technicianIds.isEmpty() || techId in it.technicianIds }
            require(allowedByAnyDept) {
                "Selected technician is not assigned under the ${scopedDepts.first().name} department."
            }
        }
    }

    private suspend fun applyTechnicianRewardToBatch(
        batch: WriteBatch,
        techId: String,
        rewardKey: String,
        deltaPoints: Long,
        incrementCompleted: Boolean,
        isJobCompletion: Boolean
    ) {
        if (techId.isBlank() || rewardKey.length < 3 || deltaPoints <= 0L) return
        val techRef = db.collection("technicians").document(techId)
        val snap = runCatching { techRef.get().await() }.getOrNull() ?: return
        if (!snap.exists()) return
        if (snap.getString("lastRewardJobId").orEmpty() == rewardKey) return

        val curPoints = (snap.getLong("rewardPoints") ?: 0L).coerceAtLeast(0L)
        val curCompleted = (snap.getLong("completedJobsCount") ?: 0L).coerceAtLeast(0L)
        val curBadges = (snap.get("rewardBadges") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val reward = TechnicianRewardHelper.computeRewardUpdate(
            currentPoints = curPoints,
            existingBadges = curBadges,
            deltaPoints = deltaPoints,
            isJobCompletion = isJobCompletion
        )
        val updates = mutableMapOf<String, Any>(
            "rewardPoints" to reward.points,
            "rewardTier" to reward.tier,
            "rewardBadges" to reward.badges,
            "lastRewardJobId" to rewardKey,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (incrementCompleted) {
            updates["completedJobsCount"] = curCompleted + 1L
        }
        batch.update(techRef, updates)
    }

    suspend fun managerUpdateScheduleAndRemarks(
        job: RepairJob,
        scheduleStatus: JobScheduleStatus,
        preferredDateMillis: Long,
        preferredSchedule: String,
        rescheduledByCustomer: Boolean,
        remarks: String,
        actorName: String,
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "repair_jobs/${job.id}") {
            val cleanedRemarks = remarks.trim().take(500)
            if (scheduleStatus == JobScheduleStatus.DELAYED || scheduleStatus == JobScheduleStatus.RESCHEDULED || rescheduledByCustomer) {
                require(cleanedRemarks.isNotEmpty()) {
                    "Please enter remarks explaining why the job order is ${scheduleStatus.label.lowercase()}."
                }
            }
            val effectiveSchedule = preferredSchedule.trim().ifBlank { job.preferredSchedule }.take(120)
            val summaryNote = buildString {
                append("[${scheduleStatus.label}] ")
                if (rescheduledByCustomer) append("Rescheduled by customer • ")
                append(effectiveSchedule)
                if (cleanedRemarks.isNotBlank()) {
                    append(" — Remarks: ")
                    append(cleanedRemarks)
                }
            }.take(1000)

            val updates = mutableMapOf<String, Any>(
                "scheduleStatus" to scheduleStatus.name,
                "scheduleRemarks" to cleanedRemarks,
                "rescheduledByCustomer" to rescheduledByCustomer,
                "preferredSchedule" to effectiveSchedule,
                "latestNotes" to summaryNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (preferredDateMillis > 0L) {
                updates["preferredDateMillis"] = preferredDateMillis
            }
            val batch = db.batch()
            batch.update(db.collection("repair_jobs").document(job.id), updates)
            if (job.customerId.isNotBlank() && job.customerId != uid) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.customerId,
                        "title" to "${scheduleStatus.label}: ${job.jobCode}".take(120),
                        "body" to summaryNote.take(400),
                        "type" to "PROGRESS_UPDATE",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (job.technicianId.isNotBlank() && job.technicianId != uid) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to job.technicianId,
                        "title" to "Schedule Update (${job.jobCode})".take(120),
                        "body" to summaryNote.take(400),
                        "type" to "PROGRESS_UPDATE",
                        "relatedJobId" to job.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun saveMarketplaceBanner(
        bannerId: String?,
        title: String,
        subtitle: String,
        badgeText: String,
        imageBase64: String,
        linkUrl: String,
        sortOrder: Long,
        active: Boolean,
        actorName: String,
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanTitle = title.trim().take(120)
        val docRef = if (bannerId.isNullOrBlank()) {
            db.collection("marketplace_banners").document()
        } else {
            db.collection("marketplace_banners").document(bannerId)
        }
        return runFirestoreWrite(OperationType.UPDATE, docRef.path) {
            require(cleanTitle.length >= 2) { "Banner title must be at least 2 characters." }
            val trimmedLink = linkUrl.trim()
            val cleanLink = if (trimmedLink.isBlank()) "" else AffiliateCodeHelper.normalizeBrowserUrl(trimmedLink, "").take(400)
            if (cleanLink.isNotBlank()) {
                require(cleanLink.startsWith("http://", ignoreCase = true) || cleanLink.startsWith("https://", ignoreCase = true)) {
                    "Banner link must be a valid URL."
                }
            }
            val safeImage = imageBase64.take(200_000)
            val existing = if (bannerId.isNullOrBlank()) false else docRef.get().await().exists()
            val batch = db.batch()
            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "subtitle" to subtitle.trim().take(250),
                "badgeText" to badgeText.trim().take(40),
                "imageBase64" to safeImage,
                "imageUrl" to "",
                "linkUrl" to cleanLink,
                "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                "active" to active,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existing) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                batch.set(docRef, payload)
            } else {
                batch.update(docRef, payload)
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { actorRole.name }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to if (existing) "BANNER_UPDATED" else "BANNER_CREATED",
                    "targetType" to "BANNER",
                    "targetId" to docRef.id,
                    "summary" to "Marketplace banner: $cleanTitle".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun deleteMarketplaceBanner(
        banner: MarketplaceBanner,
        actorName: String,
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.DELETE, "marketplace_banners/${banner.id}") {
            val batch = db.batch()
            batch.delete(db.collection("marketplace_banners").document(banner.id))
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { actorRole.name }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "BANNER_DELETED",
                    "targetType" to "BANNER",
                    "targetId" to banner.id,
                    "summary" to "Deleted banner ${banner.title}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun submitProductReview(
        productId: String,
        orderId: String,
        customerName: String,
        rating: Int,
        comment: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reviewId = "${productId}_${uid}"
        return runFirestoreWrite(OperationType.CREATE, "product_reviews/$reviewId") {
            require(productId.isNotBlank() && orderId.isNotBlank()) { "Verified order is required to submit a review." }
            val safeRating = rating.coerceIn(1, 5)
            val safeComment = comment.trim().take(1000)
            require(safeComment.isNotBlank()) { "Please write a brief review comment." }
            db.collection("product_reviews").document(reviewId).set(
                mapOf(
                    "productId" to productId,
                    "orderId" to orderId,
                    "customerId" to uid,
                    "customerName" to customerName.trim().ifBlank { "Verified Buyer" }.take(80),
                    "rating" to safeRating,
                    "comment" to safeComment,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun saveBranch(
        existingBranchId: String = "",
        name: String,
        cityArea: String,
        coverageAreas: List<String>,
        address: String,
        phone: String,
        active: Boolean,
        actorName: String,
        actorRole: UserRole = UserRole.ADMIN,
        partnerManagerEmails: List<String> = emptyList()
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = if (existingBranchId.isNotBlank()) {
            db.collection("branches").document(existingBranchId)
        } else {
            db.collection("branches").document()
        }
        return runFirestoreWrite(if (existingBranchId.isNotBlank()) OperationType.UPDATE else OperationType.CREATE, docRef.path) {
            require(actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) {
                "Only Admin or Co-Admin can create or update Branches & Area Coverage."
            }
            val cleanName = name.trim().take(80)
            val cleanCity = cityArea.trim().take(80)
            require(cleanName.length >= 2) { "Branch name must be at least 2 characters." }
            require(cleanCity.length >= 2) { "Primary city / area is required." }
            val cleanCoverage = (listOf(cleanCity) + coverageAreas.map { it.trim() })
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(25)
            val cleanPartnerMgrs = partnerManagerEmails.map { it.trim().lowercase() }.filter { it.contains("@") }.distinct().take(20)
            val payload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "cityArea" to cleanCity,
                "coverageAreas" to cleanCoverage,
                "partnerManagerEmails" to cleanPartnerMgrs,
                "address" to address.trim().take(200),
                "phone" to phone.trim().take(30),
                "active" to active,
                "updatedBy" to actorName.ifBlank { actorRole.name }.take(80),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingBranchId.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
        }
    }

    suspend fun deleteBranch(branchId: String, actorRole: UserRole = UserRole.ADMIN): Result<Unit> {
        if (branchId.isBlank()) return Result.failure(IllegalArgumentException("Missing branch ID"))
        return runFirestoreWrite(OperationType.DELETE, "branches/$branchId") {
            require(actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) {
                "Only Admin or Co-Admin can delete Branches."
            }
            db.collection("branches").document(branchId).delete().await()
        }
    }

    suspend fun applyForPisoWifiPartner(
        customerName: String,
        cityArea: String,
        machineCount: Long,
        machineSerials: List<String>,
        requestedSharePercent: Double,
        machineCostCentavos: Long,
        acceptAgreement: Boolean,
        partnerDepartments: List<PartnerDepartment> = emptyList(),
        branches: List<Branch> = emptyList(),
        partnerManagers: List<ManagerRecord> = emptyList()
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "pisowifi_partners/$uid") {
            val cleanCity = cityArea.trim().take(80)
            require(cleanCity.length >= 2) { "City / Barangay area is required." }
            val safeShare = requestedSharePercent.coerceIn(10.0, 60.0)
            val safeMachines = machineCount.coerceIn(1L, 100L)
            val partnerCode = PisoWifiPartnerHelper.generatePartnerCodeForUid(uid)
            val serials = machineSerials.map { it.trim() }.filter { it.isNotBlank() }.ifEmpty {
                listOf("$partnerCode-M01")
            }
            val qrList = serials.map { serial ->
                PisoWifiPartnerHelper.buildMaintenanceQrPayload(partnerCode, serial, cityArea = cleanCity)
            }
            val areaMatch = PisoWifiPartnerHelper.resolvePartnerAssignmentForArea(
                cityArea = cleanCity,
                partnerDepartments = partnerDepartments,
                branches = branches,
                partnerManagers = partnerManagers
            )
            val nowMs = System.currentTimeMillis()
            db.collection("pisowifi_partners").document(uid).set(
                mapOf(
                    "partnerCode" to partnerCode,
                    "customerUid" to uid,
                    "customerName" to customerName.trim().ifBlank { "WiFast Partner" }.take(80),
                    "cityArea" to cleanCity,
                    "branchId" to areaMatch.branchId,
                    "branchName" to areaMatch.branchName,
                    "departmentId" to areaMatch.departmentId,
                    "assignedManagerEmail" to areaMatch.assignedManagerEmail,
                    "assignedManagerName" to areaMatch.assignedManagerName,
                    "machineCount" to safeMachines,
                    "machineSerials" to serials,
                    "qrMachines" to qrList,
                    "sharePercent" to safeShare,
                    "machineCostCentavos" to machineCostCentavos.coerceAtLeast(0L),
                    "totalSalesCentavos" to 0L,
                    "totalShareCentavos" to 0L,
                    "totalPaidOutCentavos" to 0L,
                    "liabilityBalanceCentavos" to 0L,
                    "highRiskThresholdCentavos" to 5000_00L,
                    "autoPayoutEnabled" to false,
                    "autoPayoutMilestoneCentavos" to 1000_00L,
                    "serviceRatingAvg" to 5.0,
                    "tier" to "BRONZE",
                    "status" to "PENDING",
                    "agreementAccepted" to acceptAgreement,
                    "agreementAcceptedAtMillis" to if (acceptAgreement) nowMs else 0L,
                    "agreementVersion" to "v1.0",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun acceptPartnerAgreement(partnerId: String): Result<Unit> {
        return runFirestoreWrite(OperationType.UPDATE, "pisowifi_partners/$partnerId") {
            db.collection("pisowifi_partners").document(partnerId).update(
                mapOf(
                    "agreementAccepted" to true,
                    "agreementAcceptedAtMillis" to System.currentTimeMillis(),
                    "agreementVersion" to "v1.0",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun registerPartnerMachineQr(
        partner: PisoWifiPartner,
        machineSerial: String,
        qrPayload: String
    ): Result<Unit> {
        return runFirestoreWrite(OperationType.UPDATE, "pisowifi_partners/${partner.id}") {
            val serialClean = machineSerial.trim().take(60)
            require(serialClean.isNotBlank()) { "Machine serial is required." }
            val nextSerials = (partner.machineSerials + serialClean).distinct().take(100)
            val nextQrs = (partner.qrMachines + qrPayload.trim()).distinct().take(100)
            db.collection("pisowifi_partners").document(partner.id).update(
                mapOf(
                    "machineSerials" to nextSerials,
                    "qrMachines" to nextQrs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updatePartnerStatus(
        partnerId: String,
        newStatus: String
    ): Result<Unit> {
        return runFirestoreWrite(OperationType.UPDATE, "pisowifi_partners/$partnerId") {
            require(newStatus in listOf("PENDING", "ACTIVE", "SUSPENDED")) { "Invalid partner status" }
            db.collection("pisowifi_partners").document(partnerId).update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun savePartnerDepartment(
        deptId: String = "",
        name: String,
        description: String = "",
        managerEmails: List<String> = emptyList(),
        active: Boolean = true,
        actorName: String = "Admin",
        actorRole: UserRole = UserRole.ADMIN,
        coverageAreas: List<String> = emptyList(),
        branchId: String = "",
        branchName: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "partner_departments/${deptId.ifBlank { "new" }}") {
            require(actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) {
                "Only Admin or Co-Admin can create or update Partner Departments & Area Coverage."
            }
            val cleanName = name.trim().take(80)
            require(cleanName.length >= 2) { "Partner department name must be at least 2 characters." }
            val ref = if (deptId.isNotBlank()) {
                db.collection("partner_departments").document(deptId)
            } else {
                db.collection("partner_departments").document()
            }
            val existing = if (deptId.isNotBlank()) runCatching { ref.get().await() }.getOrNull() else null
            val emails = managerEmails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
            val cleanAreas = coverageAreas.map { it.trim().take(80) }.filter { it.isNotBlank() }.distinct().take(30)
            val payload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "description" to description.trim().take(240),
                "branchId" to branchId.trim().take(128),
                "branchName" to branchName.trim().take(80),
                "coverageAreas" to cleanAreas,
                "managerEmails" to emails,
                "active" to active,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing == null || !existing.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            } else {
                val existingCreatedAt = existing.getTimestamp("createdAt")
                payload["createdAt"] = existingCreatedAt ?: FieldValue.serverTimestamp()
            }
            val batch = db.batch()
            batch.set(ref, payload, com.google.firebase.firestore.SetOptions.merge())
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Admin" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "PARTNER_DEPARTMENT_SAVED",
                    "targetType" to "PARTNER_DEPARTMENT",
                    "targetId" to ref.id,
                    "summary" to "Saved partner department $cleanName (areas=${cleanAreas.joinToString(", ")})".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminSegregatePisoWifiPartner(
        partner: PisoWifiPartner,
        assignedManagerEmail: String,
        assignedManagerName: String,
        assignedManagerUid: String = "",
        branchId: String = "",
        branchName: String = "",
        departmentId: String = "",
        cityArea: String = "",
        actorName: String = "Admin",
        actorRole: UserRole = UserRole.ADMIN
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "pisowifi_partners/${partner.id}") {
            require(actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) {
                "Only Admin or Co-Admin can segregate PisoWiFi Partners."
            }
            val cleanMgrEmail = assignedManagerEmail.trim().lowercase()
            val cleanMgrName = assignedManagerName.trim().ifBlank {
                cleanMgrEmail.substringBefore("@").ifBlank { "Unassigned" }
            }.take(80)
            val cleanCity = cityArea.trim().ifBlank { partner.cityArea }.take(80)
            val cleanBranchId = branchId.trim().take(128)
            val cleanBranchName = branchName.trim().take(80)
            val cleanDeptId = departmentId.trim().take(128)
            val targetCustomerUid = partner.customerUid.ifBlank { partner.id }

            val batch = db.batch()
            batch.update(
                db.collection("pisowifi_partners").document(partner.id),
                mapOf(
                    "assignedManagerEmail" to cleanMgrEmail,
                    "assignedManagerName" to cleanMgrName,
                    "branchId" to cleanBranchId,
                    "branchName" to cleanBranchName,
                    "departmentId" to cleanDeptId,
                    "cityArea" to cleanCity,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Admin" }.take(80),
                    "actorRole" to actorRole.name,
                    "action" to "PARTNER_SEGREGATED",
                    "targetType" to "PISOWIFI_PARTNER",
                    "targetId" to partner.id,
                    "summary" to "Segregated ${partner.partnerCode} to Manager ${cleanMgrEmail.ifBlank { "Unassigned" }} • Branch ${cleanBranchName.ifBlank { cleanCity }}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (assignedManagerUid.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to assignedManagerUid,
                        "title" to "Partner Assigned: ${partner.partnerCode}".take(120),
                        "body" to "$actorName assigned PisoWiFi Partner ${partner.customerName.ifBlank { partner.partnerCode }} (${cleanBranchName.ifBlank { cleanCity }}) to your area.".take(400),
                        "type" to "PARTNER_ASSIGNED",
                        "relatedJobId" to "",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to targetCustomerUid,
                    "title" to "Partner Manager & Branch Updated".take(120),
                    "body" to "Your PisoWiFi Partner account (${partner.partnerCode}) is now under ${cleanBranchName.ifBlank { cleanCity }} • Manager: $cleanMgrName.".take(400),
                    "type" to "PARTNER_ASSIGNED",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun grantOrCreatePisoWifiPartner(
        ownerUid: String,
        ownerName: String,
        ownerEmail: String = "",
        cityArea: String = "Metro Manila",
        departmentId: String = "",
        machineCount: Long = 1L,
        sharePercent: Double = 60.0,
        baseServiceFeeCentavos: Long = 50000L,
        paymentCycle: String = "MONTHLY",
        highRiskThresholdCentavos: Long = 1_000_000L,
        payoutMilestoneCentavos: Long = 500_000L,
        minRatingForAutoPayout: Double = 4.2,
        notes: String = "",
        actorName: String = "Partner Manager",
        actorRole: UserRole = UserRole.MANAGER,
        branchId: String = "",
        branchName: String = "",
        assignedManagerEmail: String = "",
        assignedManagerName: String = ""
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val targetUid = ownerUid.trim()
        return runFirestoreWrite(OperationType.CREATE, "pisowifi_partners/$targetUid") {
            require(targetUid.isNotBlank()) { "Select a user account for this PisoWiFi Partner." }
            val code = PisoWifiPartnerHelper.generatePartnerCodeForUid(targetUid).take(24)
            val cleanName = ownerName.trim().ifBlank { "WiFast Partner" }.take(80)
            val cleanCity = cityArea.trim().ifBlank { "Metro Manila" }.take(80)
            val partnerRef = db.collection("pisowifi_partners").document(targetUid)
            val existing = runCatching { partnerRef.get().await() }.getOrNull()
            val safeRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            val clampedShare = sharePercent.coerceIn(5.0, 95.0)
            val safeCycle = if (paymentCycle in listOf("WEEKLY", "BIWEEKLY", "MONTHLY")) paymentCycle else "MONTHLY"
            val serial = "$code-M01"
            val qrPayload = PisoWifiPartnerHelper.buildMaintenanceQrPayload(code, serial, cityArea = cleanCity)
            val callerEmail = auth.currentUser?.email.orEmpty().trim().lowercase()
            val resolvedAssignedEmail = if (safeRole == UserRole.ADMIN.name) {
                assignedManagerEmail.trim().lowercase()
            } else {
                assignedManagerEmail.trim().lowercase().ifBlank { callerEmail }
            }
            val resolvedAssignedName = if (resolvedAssignedEmail.isNotBlank()) {
                assignedManagerName.trim().ifBlank { actorName }.take(80)
            } else {
                ""
            }

            val payload = mutableMapOf<String, Any>(
                "partnerId" to targetUid,
                "customerUid" to targetUid,
                "customerName" to cleanName,
                "customerEmail" to ownerEmail.trim().take(120),
                "partnerCode" to code,
                "cityArea" to cleanCity,
                "branchId" to branchId.trim().take(128),
                "branchName" to branchName.trim().take(80),
                "departmentId" to departmentId.trim().take(80),
                "assignedManagerEmail" to resolvedAssignedEmail,
                "assignedManagerName" to resolvedAssignedName,
                "machineCount" to machineCount.coerceIn(1L, 100L),
                "sharePercent" to clampedShare,
                "baseServiceFeeCentavos" to baseServiceFeeCentavos.coerceAtLeast(0L),
                "paymentCycle" to safeCycle,
                "highRiskThresholdCentavos" to highRiskThresholdCentavos.coerceAtLeast(10_000L),
                "autoPayoutEnabled" to true,
                "autoPayoutMilestoneCentavos" to payoutMilestoneCentavos.coerceAtLeast(10_000L),
                "autoPayoutMinRating" to minRatingForAutoPayout.coerceIn(1.0, 5.0),
                "notes" to notes.trim().take(400),
                "status" to "ACTIVE",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing == null || !existing.exists()) {
                payload["machineSerials"] = listOf(serial)
                payload["qrMachines"] = listOf(qrPayload)
                payload["machineCostCentavos"] = 18_000_00L
                payload["totalSalesCentavos"] = 0L
                payload["totalShareCentavos"] = 0L
                payload["totalPaidOutCentavos"] = 0L
                payload["liabilityBalanceCentavos"] = 0L
                payload["tier"] = "BRONZE"
                payload["serviceRatingAvg"] = 4.8
                payload["agreementAccepted"] = false
                payload["createdAt"] = FieldValue.serverTimestamp()
            } else {
                payload["createdAt"] = existing.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
            }
            val batch = db.batch()
            batch.set(partnerRef, payload, com.google.firebase.firestore.SetOptions.merge())
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to targetUid,
                    "title" to "PisoWiFi Partner Activated ($code)".take(120),
                    "body" to "$actorName configured your PisoWiFi Partner account ($code) with ${clampedShare.toInt()}% share.".take(400),
                    "type" to "PARTNER_ACTIVATED",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { safeRole }.take(80),
                    "actorRole" to safeRole,
                    "action" to "PARTNER_CREATED_OR_UPDATED",
                    "targetType" to "PISOWIFI_PARTNER",
                    "targetId" to targetUid,
                    "summary" to "Configured partner $cleanName ($code)".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            code
        }
    }

    suspend fun recordPartnerSaleAndCheckRisk(
        partner: PisoWifiPartner,
        amountCentavos: Long,
        description: String = "PisoWiFi Coin/Voucher Sales",
        activeUsersCount: Long = 0L,
        billsCentavos: Long = 0L,
        sharePercentOverride: Double? = null,
        logDateMillis: Long = System.currentTimeMillis(),
        actorName: String = "Partner Manager"
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "partner_sales_logs") {
            require(amountCentavos > 0L) { "Sales amount must be greater than ₱0.00." }
            val bills = billsCentavos.coerceAtLeast(0L)
            val safeDateMs = if (logDateMillis > 0L) logDateMillis else System.currentTimeMillis()
            val targetCustomerUid = partner.customerUid.ifBlank { partner.id }
            val sharePct = (sharePercentOverride ?: partner.sharePercent).coerceIn(5.0, 95.0)
            val breakdown = PisoWifiPartnerHelper.computeCollectionBreakdown(
                grossSalesCentavos = amountCentavos,
                billsCentavos = bills,
                sharePercent = sharePct
            )
            val earnedDelta = breakdown.customerShareCentavos
            val newSales = partner.totalSalesCentavos + amountCentavos
            val newEarned = partner.totalShareCentavos + earnedDelta
            val newLiability = partner.liabilityBalanceCentavos + earnedDelta
            val nextTier = PisoWifiPartnerHelper.computeTier(newSales)
            val highRisk = newLiability >= partner.highRiskThresholdCentavos.coerceAtLeast(10_000L)
            val dateLabel = PisoWifiPartnerHelper.formatShortDate(safeDateMs)

            val logRef = db.collection("partner_sales_logs").document()
            val batch = db.batch()
            batch.set(
                logRef,
                mapOf(
                    "partnerId" to partner.id,
                    "customerUid" to targetCustomerUid,
                    "partnerCode" to partner.partnerCode,
                    "departmentId" to partner.departmentId,
                    "entryType" to "SALES_LOG",
                    "grossSalesCentavos" to amountCentavos,
                    "billsCentavos" to bills,
                    "sharePercent" to sharePct,
                    "shareEarnedCentavos" to earnedDelta,
                    "activeUsersCount" to activeUsersCount.coerceAtLeast(0L),
                    "logDateMillis" to safeDateMs,
                    "notes" to description.trim().ifBlank { "Sales Log" }.take(240),
                    "description" to description.trim().ifBlank { "Sales Log" }.take(240),
                    "recordedByUid" to uid,
                    "recordedByName" to actorName.ifBlank { "Partner Manager" }.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("pisowifi_partners").document(partner.id),
                mapOf(
                    "totalSalesCentavos" to newSales,
                    "totalShareCentavos" to newEarned,
                    "liabilityBalanceCentavos" to newLiability,
                    "lastShareAmountCentavos" to earnedDelta,
                    "lastSharePercent" to sharePct,
                    "lastShareDateMillis" to safeDateMs,
                    "tier" to nextTier,
                    "highRiskStatus" to highRisk,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to targetCustomerUid,
                    "title" to "Partner Share Logged (${partner.partnerCode})".take(120),
                    "body" to "Gross ₱${String.format(java.util.Locale.US, "%.2f", amountCentavos / 100.0)} logged for $dateLabel. Your ${sharePct.toInt()}% share: ₱${String.format(java.util.Locale.US, "%.2f", earnedDelta / 100.0)}.".take(400),
                    "type" to "PARTNER_SALES_LOG",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (highRisk) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to uid,
                        "title" to "High-Risk Liability Alert: ${partner.partnerCode}".take(120),
                        "body" to "Liability balance for ${partner.customerName.ifBlank { partner.partnerCode }} reached ₱${String.format(java.util.Locale.US, "%.2f", newLiability / 100.0)}.".take(400),
                        "type" to "PARTNER_HIGH_RISK",
                        "relatedJobId" to "",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun updatePartnerFinancialConfig(
        partner: PisoWifiPartner,
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        status: String,
        departmentId: String,
        effectiveDateMillis: Long = System.currentTimeMillis(),
        actorName: String = "Partner Manager",
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "pisowifi_partners/${partner.id}") {
            val safeRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            val nextThreshold = highRiskThresholdCentavos.coerceAtLeast(10_000L)
            val nextMilestone = payoutMilestoneCentavos.coerceAtLeast(10_000L)
            val nextMinRating = minRatingForAutoPayout.coerceIn(1.0, 5.0)
            val safeStatus = if (status in listOf("PENDING", "ACTIVE", "SUSPENDED")) status else partner.status
            val safeCycle = if (paymentCycle in listOf("WEEKLY", "BIWEEKLY", "MONTHLY")) paymentCycle else "MONTHLY"
            val clampedShare = sharePercent.coerceIn(5.0, 95.0)
            val safeDateMs = if (effectiveDateMillis > 0L) effectiveDateMillis else System.currentTimeMillis()
            val dateLabel = PisoWifiPartnerHelper.formatShortDate(safeDateMs)
            val targetCustomerUid = partner.customerUid.ifBlank { partner.id }

            val safeDeptId = if (safeRole == UserRole.ADMIN.name) departmentId.trim().take(80) else partner.departmentId
            val batch = db.batch()
            batch.update(
                db.collection("pisowifi_partners").document(partner.id),
                mapOf(
                    "sharePercent" to clampedShare,
                    "lastSharePercent" to clampedShare,
                    "lastShareDateMillis" to safeDateMs,
                    "baseServiceFeeCentavos" to baseServiceFeeCentavos.coerceAtLeast(0L),
                    "paymentCycle" to safeCycle,
                    "highRiskThresholdCentavos" to nextThreshold,
                    "autoPayoutMilestoneCentavos" to nextMilestone,
                    "autoPayoutMinRating" to nextMinRating,
                    "status" to safeStatus,
                    "departmentId" to safeDeptId,
                    "highRiskStatus" to (partner.liabilityBalanceCentavos >= nextThreshold),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("partner_sales_logs").document(),
                mapOf(
                    "partnerId" to partner.id,
                    "customerUid" to targetCustomerUid,
                    "partnerCode" to partner.partnerCode,
                    "departmentId" to departmentId.trim().take(80),
                    "entryType" to "RATE_UPDATE",
                    "grossSalesCentavos" to 0L,
                    "billsCentavos" to 0L,
                    "sharePercent" to clampedShare,
                    "shareEarnedCentavos" to 0L,
                    "activeUsersCount" to 0L,
                    "logDateMillis" to safeDateMs,
                    "notes" to "Share rate updated to ${clampedShare.toInt()}% effective $dateLabel",
                    "description" to "Share rate updated to ${clampedShare.toInt()}% effective $dateLabel",
                    "recordedByUid" to uid,
                    "recordedByName" to actorName.ifBlank { safeRole }.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to targetCustomerUid,
                    "title" to "Partner Share Rate Updated (${partner.partnerCode})".take(120),
                    "body" to "$actorName updated your partner share to ${clampedShare.toInt()}% effective $dateLabel.".take(400),
                    "type" to "PARTNER_RATE_UPDATED",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { safeRole }.take(80),
                    "actorRole" to safeRole,
                    "action" to "PARTNER_CONFIG_UPDATED",
                    "targetType" to "PISOWIFI_PARTNER",
                    "targetId" to partner.id,
                    "summary" to "Updated financial config for ${partner.partnerCode} (${clampedShare.toInt()}% effective $dateLabel)".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun processPartnerPayout(
        partner: PisoWifiPartner,
        amountCentavos: Long,
        method: String = "GCash / Bank Transfer",
        referenceNumber: String = "",
        notes: String = "",
        paidAtMillis: Long = System.currentTimeMillis(),
        actorName: String = "Partner Manager",
        actorRole: UserRole = UserRole.MANAGER,
        grossSalesCentavos: Long = 0L
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "partner_payouts") {
            require(amountCentavos > 0L) { "Payout amount must be greater than ₱0.00." }
            val safeDateMs = if (paidAtMillis > 0L) paidAtMillis else System.currentTimeMillis()
            val dateLabel = PisoWifiPartnerHelper.formatShortDate(safeDateMs)
            val targetCustomerUid = partner.customerUid.ifBlank { partner.id }
            val targetName = partner.customerName.ifBlank { partner.partnerCode }
            val curLiability = partner.liabilityBalanceCentavos.coerceAtLeast(0L)
            val applied = if (curLiability > 0L) minOf(curLiability, amountCentavos) else amountCentavos
            val newLiability = (curLiability - applied).coerceAtLeast(0L)
            val newPaidOut = partner.totalPaidOutCentavos + applied
            val safeRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            val safeRef = referenceNumber.trim().ifBlank { "WFP-PAY-${System.currentTimeMillis() % 1_000_000}" }.take(80)
            val pct = partner.sharePercent.coerceIn(5.0, 95.0)
            val resolvedGross = PisoWifiPartnerHelper.resolvePayoutGrossCentavos(
                amountCentavos = applied,
                sharePercent = pct,
                explicitGrossCentavos = grossSalesCentavos
            )

            val payoutRef = db.collection("partner_payouts").document()
            val batch = db.batch()
            batch.set(
                payoutRef,
                mapOf(
                    "partnerId" to partner.id,
                    "customerUid" to targetCustomerUid,
                    "partnerCode" to partner.partnerCode,
                    "partnerName" to targetName,
                    "departmentId" to partner.departmentId,
                    "grossSalesCentavos" to resolvedGross,
                    "amountCentavos" to applied,
                    "sharePercent" to pct,
                    "paidAtMillis" to safeDateMs,
                    "method" to method.trim().ifBlank { "GCash" }.take(60),
                    "referenceNumber" to safeRef,
                    "notes" to notes.trim().take(300),
                    "triggerType" to "MANUAL",
                    "status" to "PAID",
                    "processedByUid" to uid,
                    "processedByName" to actorName.ifBlank { safeRole }.take(80),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("pisowifi_partners").document(partner.id),
                mapOf(
                    "liabilityBalanceCentavos" to newLiability,
                    "totalPaidOutCentavos" to newPaidOut,
                    "lastShareAmountCentavos" to applied,
                    "lastSharePercent" to pct,
                    "lastShareDateMillis" to safeDateMs,
                    "highRiskStatus" to (newLiability >= partner.highRiskThresholdCentavos.coerceAtLeast(10_000L)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to targetCustomerUid,
                    "title" to "Partner Share Payout Sent (${partner.partnerCode})".take(120),
                    "body" to "Gross ₱${String.format(java.util.Locale.US, "%.2f", resolvedGross / 100.0)} • Shared ₱${String.format(java.util.Locale.US, "%.2f", applied / 100.0)} (${pct.toInt()}%) sent via $method on $dateLabel by $actorName.".take(400),
                    "type" to "PARTNER_PAYOUT_PAID",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { safeRole }.take(80),
                    "actorRole" to safeRole,
                    "action" to "PARTNER_PAYOUT_PROCESSED",
                    "targetType" to "PARTNER_PAYOUT",
                    "targetId" to payoutRef.id,
                    "summary" to "Paid ₱${String.format(java.util.Locale.US, "%.2f", applied / 100.0)} (Gross ₱${String.format(java.util.Locale.US, "%.2f", resolvedGross / 100.0)}) to ${partner.partnerCode} on $dateLabel".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun savePartnerCollector(
        collectorEmail: String,
        displayName: String,
        phone: String = "",
        managerEmail: String,
        slotNumber: Int = 1,
        departmentId: String = "",
        status: String = "ACTIVE",
        notes: String = "",
        existingCollectorsForManager: List<PartnerCollector> = emptyList(),
        actorName: String = "Partner Manager",
        actorRole: UserRole = UserRole.MANAGER
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanColEmail = collectorEmail.trim().lowercase()
        val cleanMgrEmail = managerEmail.trim().lowercase()
        return runFirestoreWrite(OperationType.CREATE, "partner_collectors") {
            require(cleanColEmail.contains("@") && cleanColEmail.length >= 5) { "Valid collector Google email is required." }
            require(cleanMgrEmail.contains("@")) { "Partner Manager email is required." }
            val cleanName = displayName.trim().take(80)
            require(cleanName.length >= 2) { "Collector name must be at least 2 characters." }

            val colId = RepairCategories.normalizeEmailId(cleanColEmail)
            val existing = existingCollectorsForManager.firstOrNull {
                it.id == colId || it.resolvedEmail.equals(cleanColEmail, ignoreCase = true)
            }
            val safeSlot = existing?.slotNumber?.toInt()?.coerceIn(1, 2) ?: slotNumber.coerceIn(1, 2)
            if (existing == null) {
                val activeForMgr = existingCollectorsForManager.filter {
                    it.managerEmail.equals(cleanMgrEmail, ignoreCase = true)
                }
                require(activeForMgr.size < PisoWifiPartnerHelper.MAX_COLLECTORS_PER_PARTNER_MANAGER) {
                    "Maximum 2 dedicated collectors allowed per Partner Manager."
                }
                val takenSlots = activeForMgr.map { it.slotNumber.toInt() }.toSet()
                require(safeSlot !in takenSlots) {
                    "Collector Slot $safeSlot is already occupied. Choose the open slot or edit the existing collector."
                }
            }

            val mgrKey = cleanMgrEmail.replace(Regex("[^a-z0-9_-]"), "_")
            val slotId = "${mgrKey}_slot_$safeSlot"
            val colRef = db.collection("partner_collectors").document(colId)
            val slotRef = db.collection("partner_collector_slots").document(slotId)
            val prevSnap = runCatching { colRef.get().await() }.getOrNull()
            val safeRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            val isAdminActor = safeRole == UserRole.ADMIN.name
            val prevStatus = prevSnap?.getString("status").orEmpty().ifBlank { existing?.status.orEmpty() }
            val safeStatus = PisoWifiPartnerHelper.resolveCollectorSaveStatus(
                requestedStatus = status,
                isAdmin = isAdminActor,
                existingStatus = prevStatus
            )

            val resolvedManagerUid = prevSnap?.getString("managerUid")?.ifBlank { uid }
                ?: existing?.managerUid?.ifBlank { uid }
                ?: uid
            val resolvedCreatedBy = prevSnap?.getString("createdBy")?.ifBlank { uid }
                ?: existing?.createdBy?.ifBlank { uid }
                ?: uid

            val payload = mutableMapOf<String, Any>(
                "collectorEmail" to cleanColEmail,
                "displayName" to cleanName,
                "phone" to phone.trim().take(30),
                "managerEmail" to cleanMgrEmail,
                "managerUid" to resolvedManagerUid,
                "managerName" to (prevSnap?.getString("managerName")?.ifBlank { actorName } ?: actorName).ifBlank { "Partner Manager" }.take(80),
                "slotNumber" to safeSlot,
                "departmentId" to departmentId.trim().take(128),
                "status" to safeStatus,
                "notes" to notes.trim().take(300),
                "createdBy" to resolvedCreatedBy,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (prevSnap != null && prevSnap.exists()) {
                payload["createdAt"] = prevSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()
                payload["uid"] = prevSnap.getString("uid").orEmpty()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                payload["uid"] = ""
            }

            val batch = db.batch()
            batch.set(
                slotRef,
                mapOf(
                    "managerEmail" to cleanMgrEmail,
                    "slotNumber" to safeSlot,
                    "collectorEmail" to cleanColEmail,
                    "collectorId" to colId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(colRef, payload)
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { safeRole }.take(80),
                    "actorRole" to safeRole,
                    "action" to if (safeStatus == "PENDING" && !isAdminActor) "PARTNER_COLLECTOR_HIRED_PENDING" else "PARTNER_COLLECTOR_SAVED",
                    "targetType" to "PARTNER_COLLECTOR",
                    "targetId" to colId,
                    "summary" to "${if (safeStatus == "PENDING") "Submitted collector hire (pending approval)" else "Saved collector"} $cleanName ($cleanColEmail) to Slot $safeSlot for $cleanMgrEmail [$safeStatus]".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (!isAdminActor && safeStatus == "PENDING") {
                val adminDocs = runCatching {
                    db.collection("users")
                        .whereIn("role", listOf(UserRole.ADMIN.name, UserRole.CO_ADMIN.name))
                        .get()
                        .await()
                        .documents
                }.getOrDefault(emptyList())
                adminDocs
                    .map { it.id }
                    .filter { it.isNotBlank() && it != uid }
                    .distinct()
                    .take(10)
                    .forEach { adminUid ->
                        batch.set(
                            db.collection("notifications").document(),
                            mapOf(
                                "recipientId" to adminUid,
                                "title" to "Collector Hire Pending Approval: $cleanName".take(120),
                                "body" to "${actorName.ifBlank { cleanMgrEmail }} hired $cleanName ($cleanColEmail, Slot $safeSlot). Review in Admin > Managers & Team.".take(400),
                                "type" to "PARTNER_COLLECTOR_PENDING",
                                "relatedJobId" to "",
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
            }
            batch.commit().await()
            colId
        }
    }

    suspend fun adminReviewPartnerCollector(
        collector: PartnerCollector,
        newStatus: String = "ACTIVE",
        actorName: String = "Admin",
        actorRole: UserRole = UserRole.ADMIN
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "partner_collectors/${collector.id}") {
            require(collector.id.isNotBlank()) { "Collector record missing." }
            val validStatuses = setOf("PENDING", "ACTIVE", "SUSPENDED", "REJECTED")
            val requestedUpper = newStatus.trim().uppercase()
            val targetStatus = if (requestedUpper in validStatuses) requestedUpper else "ACTIVE"
            val safeRole = if (actorRole == UserRole.CO_ADMIN) UserRole.CO_ADMIN.name else UserRole.ADMIN.name
            val colName = collector.displayName.ifBlank { collector.resolvedEmail.ifBlank { "Collector" } }.take(80)

            val batch = db.batch()
            batch.update(
                db.collection("partner_collectors").document(collector.id),
                mapOf(
                    "status" to targetStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { "Admin" }.take(80),
                    "actorRole" to safeRole,
                    "action" to if (targetStatus == "ACTIVE") "PARTNER_COLLECTOR_APPROVED" else "PARTNER_COLLECTOR_$targetStatus",
                    "targetType" to "PARTNER_COLLECTOR",
                    "targetId" to collector.id,
                    "summary" to "Admin set collector $colName (${collector.resolvedEmail.ifBlank { collector.id }}) to $targetStatus".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val notifyType = if (targetStatus == "ACTIVE") "PARTNER_COLLECTOR_APPROVED" else "PARTNER_COLLECTOR_REJECTED"
            val statusLabel = if (targetStatus == "ACTIVE") "Approved" else targetStatus
            if (collector.managerUid.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to collector.managerUid,
                        "title" to "Collector $statusLabel: $colName".take(120),
                        "body" to "$actorName set your Slot ${collector.slotNumber.coerceIn(1L, 2L)} collector $colName to $targetStatus.".take(400),
                        "type" to notifyType,
                        "relatedJobId" to "",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (collector.uid.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to collector.uid,
                        "title" to "Collector Account $statusLabel".take(120),
                        "body" to if (targetStatus == "ACTIVE") {
                            "Your Partner Collector role (Slot ${collector.slotNumber.coerceIn(1L, 2L)}) was approved by $actorName. Sign in again or switch workspace to access your collector tasks.".take(400)
                        } else {
                            "Your Partner Collector status was updated to $targetStatus by $actorName.".take(400)
                        },
                        "type" to notifyType,
                        "relatedJobId" to "",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun deletePartnerCollector(
        collector: PartnerCollector,
        actorName: String = "Partner Manager",
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.DELETE, "partner_collectors/${collector.id}") {
            val mgrKey = collector.managerEmail.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_")
            val slotId = "${mgrKey}_slot_${collector.slotNumber.coerceIn(1L, 2L)}"
            val safeRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            val batch = db.batch()
            batch.delete(db.collection("partner_collectors").document(collector.id))
            batch.delete(db.collection("partner_collector_slots").document(slotId))
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { safeRole }.take(80),
                    "actorRole" to safeRole,
                    "action" to "PARTNER_COLLECTOR_REMOVED",
                    "targetType" to "PARTNER_COLLECTOR",
                    "targetId" to collector.id,
                    "summary" to "Removed collector ${collector.displayName.ifBlank { collector.resolvedEmail }}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun schedulePartnerCollection(
        partner: PisoWifiPartner,
        collector: PartnerCollector,
        scheduledDateMillis: Long,
        notes: String = "",
        managerEmail: String = "",
        actorName: String = "Partner Manager",
        actorRole: UserRole = UserRole.MANAGER
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "partner_collections") {
            require(scheduledDateMillis > 0L) { "Select a valid scheduled collection date." }
            val colEmail = collector.resolvedEmail.trim().lowercase()
            require(colEmail.contains("@")) { "Select a valid assigned collector." }
            val cleanMgrEmail = managerEmail.trim().lowercase().ifBlank { collector.managerEmail.trim().lowercase() }
            require(cleanMgrEmail.contains("@")) { "Partner Manager email missing." }
            val targetCustomerUid = partner.customerUid.ifBlank { partner.id }
            val pct = partner.sharePercent.coerceIn(5.0, 95.0)
            val dateLabel = PisoWifiPartnerHelper.formatShortDate(scheduledDateMillis)
            val safeRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name
            val colRef = db.collection("partner_collections").document()

            val batch = db.batch()
            batch.set(
                colRef,
                mapOf(
                    "partnerId" to partner.id,
                    "customerUid" to targetCustomerUid,
                    "partnerCode" to partner.partnerCode,
                    "partnerName" to partner.customerName.ifBlank { partner.partnerCode },
                    "cityArea" to partner.cityArea,
                    "departmentId" to partner.departmentId,
                    "managerEmail" to cleanMgrEmail,
                    "managerUid" to uid,
                    "managerName" to actorName.ifBlank { "Partner Manager" }.take(80),
                    "collectorUid" to collector.uid,
                    "collectorEmail" to colEmail,
                    "collectorName" to collector.displayName.ifBlank { colEmail }.take(80),
                    "scheduledDateMillis" to scheduledDateMillis,
                    "collectedDateMillis" to 0L,
                    "grossSalesCentavos" to 0L,
                    "billsCentavos" to 0L,
                    "netCollectibleCentavos" to 0L,
                    "sharePercent" to pct,
                    "customerShareCentavos" to 0L,
                    "companyShareCentavos" to 0L,
                    "status" to "SCHEDULED",
                    "notes" to notes.trim().ifBlank { "Scheduled coin collection for ${partner.partnerCode}" }.take(500),
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (collector.uid.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to collector.uid,
                        "title" to "New Coin Collection Schedule (${partner.partnerCode})".take(120),
                        "body" to "Collect coins from ${partner.customerName.ifBlank { partner.partnerCode }} (${partner.cityArea.ifBlank { "Site" }}) on $dateLabel.".take(400),
                        "type" to "COLLECTION_SCHEDULED",
                        "relatedJobId" to "",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to targetCustomerUid,
                    "title" to "Coin Collection Scheduled (${partner.partnerCode})".take(120),
                    "body" to "Collector ${collector.displayName.ifBlank { colEmail }} is scheduled to collect on $dateLabel.".take(400),
                    "type" to "COLLECTION_SCHEDULED",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { safeRole }.take(80),
                    "actorRole" to safeRole,
                    "action" to "PARTNER_COLLECTION_SCHEDULED",
                    "targetType" to "PARTNER_COLLECTION",
                    "targetId" to colRef.id,
                    "summary" to "Scheduled ${collector.displayName.ifBlank { colEmail }} to collect ${partner.partnerCode} on $dateLabel".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            colRef.id
        }
    }

    suspend fun submitCollectorCollectionReport(
        partner: PisoWifiPartner,
        scheduleRecord: PartnerCollectionRecord?,
        scheduledDateMillis: Long,
        collectedDateMillis: Long,
        grossSalesCentavos: Long,
        billsCentavos: Long,
        sharePercentOverride: Double? = null,
        notes: String = "",
        collectorRecord: PartnerCollector?,
        collectorName: String,
        collectorEmail: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.CREATE, "partner_collections") {
            require(grossSalesCentavos > 0L) { "Gross sales / coins collected must be greater than ₱0.00." }
            val bills = billsCentavos.coerceAtLeast(0L)
            val pct = (sharePercentOverride ?: partner.sharePercent).coerceIn(5.0, 95.0)
            val breakdown = PisoWifiPartnerHelper.computeCollectionBreakdown(
                grossSalesCentavos = grossSalesCentavos,
                billsCentavos = bills,
                sharePercent = pct
            )
            val cleanCollectedMs = if (collectedDateMillis > 0L) collectedDateMillis else System.currentTimeMillis()
            val cleanSchedMs = when {
                scheduledDateMillis > 0L -> scheduledDateMillis
                (scheduleRecord?.scheduledDateMillis ?: 0L) > 0L -> scheduleRecord!!.scheduledDateMillis
                else -> cleanCollectedMs
            }
            val cleanColEmail = collectorEmail.trim().lowercase().ifBlank { collectorRecord?.resolvedEmail.orEmpty().trim().lowercase() }
            val cleanMgrEmail = (scheduleRecord?.managerEmail?.ifBlank { null }
                ?: collectorRecord?.managerEmail.orEmpty()).trim().lowercase()
            val mgrUid = scheduleRecord?.managerUid?.ifBlank { null } ?: collectorRecord?.managerUid.orEmpty()
            val cleanColName = collectorName.ifBlank { collectorRecord?.displayName?.ifBlank { cleanColEmail } ?: "Collector" }.take(80)
            val targetCustomerUid = partner.customerUid.ifBlank { partner.id }
            val dateLabel = PisoWifiPartnerHelper.formatShortDate(cleanCollectedMs)

            val colRef = if (scheduleRecord?.id?.isNotBlank() == true) {
                db.collection("partner_collections").document(scheduleRecord.id)
            } else {
                db.collection("partner_collections").document()
            }
            val logRef = db.collection("partner_sales_logs").document()

            val newSales = partner.totalSalesCentavos + grossSalesCentavos
            val newEarned = partner.totalShareCentavos + breakdown.customerShareCentavos
            val newLiability = partner.liabilityBalanceCentavos + breakdown.customerShareCentavos
            val nextTier = PisoWifiPartnerHelper.computeTier(newSales)
            val highRisk = newLiability >= partner.highRiskThresholdCentavos.coerceAtLeast(10_000L)

            val batch = db.batch()
            val colPayload = mutableMapOf<String, Any>(
                "partnerId" to partner.id,
                "customerUid" to targetCustomerUid,
                "partnerCode" to partner.partnerCode,
                "partnerName" to partner.customerName.ifBlank { partner.partnerCode },
                "cityArea" to partner.cityArea,
                "departmentId" to partner.departmentId,
                "managerEmail" to cleanMgrEmail,
                "managerUid" to mgrUid,
                "collectorUid" to uid,
                "collectorEmail" to cleanColEmail,
                "collectorName" to cleanColName,
                "scheduledDateMillis" to cleanSchedMs,
                "collectedDateMillis" to cleanCollectedMs,
                "grossSalesCentavos" to grossSalesCentavos,
                "billsCentavos" to bills,
                "netCollectibleCentavos" to breakdown.netCollectibleCentavos,
                "sharePercent" to pct,
                "customerShareCentavos" to breakdown.customerShareCentavos,
                "companyShareCentavos" to breakdown.companyShareCentavos,
                "status" to "COLLECTED",
                "notes" to notes.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (scheduleRecord?.id?.isNotBlank() == true) {
                batch.update(colRef, colPayload)
            } else {
                colPayload["createdByUid"] = uid
                colPayload["createdAt"] = FieldValue.serverTimestamp()
                batch.set(colRef, colPayload)
            }

            batch.set(
                logRef,
                mapOf(
                    "partnerId" to partner.id,
                    "customerUid" to targetCustomerUid,
                    "partnerCode" to partner.partnerCode,
                    "departmentId" to partner.departmentId,
                    "entryType" to "COLLECTION",
                    "collectionId" to colRef.id,
                    "grossSalesCentavos" to grossSalesCentavos,
                    "billsCentavos" to bills,
                    "sharePercent" to pct,
                    "shareEarnedCentavos" to breakdown.customerShareCentavos,
                    "activeUsersCount" to 0L,
                    "logDateMillis" to cleanCollectedMs,
                    "notes" to notes.trim().ifBlank { "Collector Coin Collection" }.take(240),
                    "description" to "Collector Report ($cleanColName): Gross ₱${String.format(java.util.Locale.US, "%.2f", grossSalesCentavos / 100.0)}, Bills ₱${String.format(java.util.Locale.US, "%.2f", bills / 100.0)}, Partner Share ${pct.toInt()}% = ₱${String.format(java.util.Locale.US, "%.2f", breakdown.customerShareCentavos / 100.0)}".take(240),
                    "recordedByUid" to uid,
                    "recordedByName" to cleanColName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("pisowifi_partners").document(partner.id),
                mapOf(
                    "totalSalesCentavos" to newSales,
                    "totalShareCentavos" to newEarned,
                    "liabilityBalanceCentavos" to newLiability,
                    "lastShareAmountCentavos" to breakdown.customerShareCentavos,
                    "lastSharePercent" to pct,
                    "lastShareDateMillis" to cleanCollectedMs,
                    "tier" to nextTier,
                    "highRiskStatus" to highRisk,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientId" to targetCustomerUid,
                    "title" to "Coin Collection Reported (${partner.partnerCode})".take(120),
                    "body" to "$cleanColName collected ₱${String.format(java.util.Locale.US, "%.2f", grossSalesCentavos / 100.0)} (Bills ₱${String.format(java.util.Locale.US, "%.2f", bills / 100.0)}). Your ${pct.toInt()}% share: ₱${String.format(java.util.Locale.US, "%.2f", breakdown.customerShareCentavos / 100.0)} on $dateLabel.".take(400),
                    "type" to "COLLECTION_REPORTED",
                    "relatedJobId" to "",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (mgrUid.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientId" to mgrUid,
                        "title" to "Collector Report Submitted (${partner.partnerCode})".take(120),
                        "body" to "$cleanColName reported Gross ₱${String.format(java.util.Locale.US, "%.2f", grossSalesCentavos / 100.0)}, Bills ₱${String.format(java.util.Locale.US, "%.2f", bills / 100.0)}, Share ₱${String.format(java.util.Locale.US, "%.2f", breakdown.customerShareCentavos / 100.0)} (${pct.toInt()}%) on $dateLabel.".take(400),
                        "type" to "COLLECTION_REPORTED",
                        "relatedJobId" to "",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            colRef.id
        }
    }

    suspend fun resetCustomerPartnerHistory(partnerId: String): Result<Unit> {
        return runFirestoreWrite(OperationType.UPDATE, "pisowifi_partners/$partnerId") {
            db.collection("pisowifi_partners").document(partnerId).update(
                mapOf(
                    "customerHistoryResetAtMillis" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun resetManagerPartnerHistory(
        partners: List<PisoWifiPartner>,
        salesLogs: List<PartnerSalesLog>,
        payouts: List<PartnerPayout>,
        collections: List<PartnerCollectionRecord>,
        resetCounters: Boolean,
        actorName: String = "Partner Manager",
        actorRole: UserRole = UserRole.MANAGER
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return runFirestoreWrite(OperationType.UPDATE, "pisowifi_partners") {
            require(partners.isNotEmpty()) { "No partner selected to reset history." }
            val targetIds = partners.map { it.id }.toSet()
            val nowMs = System.currentTimeMillis()
            val safeRole = if (actorRole == UserRole.ADMIN || actorRole == UserRole.CO_ADMIN) UserRole.ADMIN.name else UserRole.MANAGER.name

            val batch = db.batch()
            partners.forEach { p ->
                val updates = mutableMapOf<String, Any>(
                    "managerHistoryResetAtMillis" to nowMs,
                    "customerHistoryResetAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (resetCounters) {
                    updates["totalSalesCentavos"] = 0L
                    updates["totalShareCentavos"] = 0L
                    updates["totalPaidOutCentavos"] = 0L
                    updates["liabilityBalanceCentavos"] = 0L
                    updates["lastShareAmountCentavos"] = 0L
                    updates["lastShareDateMillis"] = 0L
                    updates["highRiskStatus"] = false
                    updates["tier"] = "BRONZE"
                }
                batch.update(db.collection("pisowifi_partners").document(p.id), updates)
            }
            salesLogs.filter { it.partnerId in targetIds }.forEach { log ->
                batch.delete(db.collection("partner_sales_logs").document(log.id))
            }
            payouts.filter { it.partnerId in targetIds }.forEach { pay ->
                batch.delete(db.collection("partner_payouts").document(pay.id))
            }
            collections.filter { it.partnerId in targetIds }.forEach { col ->
                batch.delete(db.collection("partner_collections").document(col.id))
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to actorName.ifBlank { safeRole }.take(80),
                    "actorRole" to safeRole,
                    "action" to "PARTNER_HISTORY_RESET",
                    "targetType" to "PISOWIFI_PARTNER",
                    "targetId" to if (partners.size == 1) partners.first().id else "ALL_SCOPED",
                    "summary" to "Reset partner history (${partners.size} partner(s), resetCounters=$resetCounters)".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    private val createdVisitorSessionIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    suspend fun upsertVisitorSession(
        sessionId: String,
        visitorName: String,
        visitorRole: String,
        surface: String,
        activeTab: String = "",
        cityArea: String = "",
        language: String = "en",
        status: String = "ONLINE",
        deviceSummary: String = "Android App",
        startedAtMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanId = sessionId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128)
        if (cleanId.length < 8) return Result.failure(IllegalArgumentException("Invalid visitor sessionId"))
        return runFirestoreWrite(OperationType.UPDATE, "visitor_sessions/$cleanId") {
            val nowMs = System.currentTimeMillis()
            val safeStarted = startedAtMillis.coerceAtLeast(1L).coerceAtMost(nowMs)
            val safeRole = visitorRole.trim().uppercase().takeIf {
                it in setOf("GUEST", "CUSTOMER", "TECHNICIAN", "MANAGER", "PARTNER_COLLECTOR", "CO_ADMIN", "ADMIN")
            } ?: "CUSTOMER"
            val safeStatus = status.trim().uppercase().takeIf {
                it in setOf("ONLINE", "IDLE", "OFFLINE")
            } ?: "ONLINE"
            val safeName = visitorName.trim().ifBlank { "WiFast User" }.take(80)
            val safeSurface = surface.trim().ifBlank { "CUSTOMER_WORKSPACE" }.take(60)
            val safeTab = activeTab.trim().take(80)
            val safeCity = cityArea.trim().take(80)
            val safeLang = language.trim().ifBlank { "en" }.take(16)
            val safeDevice = deviceSummary.trim().take(160)
            val docRef = db.collection("visitor_sessions").document(cleanId)

            val updatePayload = mapOf(
                "visitorUid" to uid,
                "visitorName" to safeName,
                "visitorRole" to safeRole,
                "surface" to safeSurface,
                "activeTab" to safeTab,
                "cityArea" to safeCity,
                "language" to safeLang,
                "status" to safeStatus,
                "deviceSummary" to safeDevice,
                "lastSeenAtMillis" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val createPayload = updatePayload + mapOf(
                "sessionId" to cleanId,
                "platform" to "ANDROID",
                "startedAtMillis" to safeStarted,
                "createdAt" to FieldValue.serverTimestamp()
            )

            if (cleanId in createdVisitorSessionIds) {
                try {
                    docRef.update(updatePayload).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        docRef.set(createPayload).await()
                        createdVisitorSessionIds.add(cleanId)
                    } else {
                        throw e
                    }
                }
            } else {
                try {
                    docRef.set(createPayload).await()
                    createdVisitorSessionIds.add(cleanId)
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        docRef.update(updatePayload).await()
                        createdVisitorSessionIds.add(cleanId)
                    } else {
                        throw e
                    }
                }
            }
        }
    }

    suspend fun clearOfflineVisitorSessions(sessions: List<VisitorSession>): Result<Int> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val nowMs = System.currentTimeMillis()
        val toDelete = sessions.filter { s ->
            s.id.isNotBlank() && VisitorMonitorHelper.effectiveState(s, nowMs) == "OFFLINE"
        }
        if (toDelete.isEmpty()) return Result.success(0)
        return runFirestoreWrite(OperationType.DELETE, "visitor_sessions") {
            toDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { s ->
                    batch.delete(db.collection("visitor_sessions").document(s.id))
                }
                batch.commit().await()
            }
            toDelete.size
        }
    }

    suspend fun adminSaveAdSenseConfig(
        adsenseEnabled: Boolean,
        adsenseClientId: String,
        adsenseSlotId: String,
        adminName: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val safeClientId = AnnouncementHelper.normalizeAdSenseClientId(adsenseClientId)
        val safeSlotId = AnnouncementHelper.normalizeAdSenseSlotId(adsenseSlotId)
        if (adsenseEnabled && safeClientId.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a valid Google AdSense Publisher ID (e.g., ca-pub-1234567890123456)."))
        }
        return runFirestoreWrite(OperationType.UPDATE, "platform_settings/config") {
            val docRef = db.collection("platform_settings").document("config")
            val existing = docRef.get().await()
            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    docRef,
                    mapOf(
                        "commissionRatePercent" to 20L,
                        "paymentMethods" to listOf("Cash", "GCash", "Bank Transfer"),
                        "requireCustomerQuotationApproval" to true,
                        "gcashMerchantName" to "WiFast Network Philippines",
                        "gcashMerchantNumber" to "",
                        "facebookPageUrl" to "https://www.facebook.com/WiFastRepairHub",
                        "appInviteBaseUrl" to AffiliateCodeHelper.APP_INVITE_BASE_URL,
                        "productShareBaseUrl" to AffiliateCodeHelper.PRODUCT_SHARE_BASE_URL,
                        "adsenseEnabled" to adsenseEnabled,
                        "adsenseClientId" to safeClientId,
                        "adsenseSlotId" to safeSlotId,
                        "notificationBeepRepeat" to 1L,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    docRef,
                    mapOf(
                        "adsenseEnabled" to adsenseEnabled,
                        "adsenseClientId" to safeClientId,
                        "adsenseSlotId" to safeSlotId,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "COMMISSION_RATE_CHANGED",
                    "targetType" to "SETTINGS",
                    "targetId" to "config",
                    "summary" to "Google AdSense ${if (adsenseEnabled) "ENABLED ($safeClientId)" else "REMOVED"}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    suspend fun adminSendAnnouncement(
        title: String,
        message: String,
        targetRoles: List<String>,
        adminName: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanTitle = title.trim().take(120)
        val cleanMsg = message.trim().take(600)
        if (cleanTitle.length < 2) {
            return Result.failure(IllegalArgumentException("Announcement title must be at least 2 characters."))
        }
        if (cleanMsg.length < 2) {
            return Result.failure(IllegalArgumentException("Announcement message must be at least 2 characters."))
        }
        val cleanTargets = targetRoles
            .map { it.trim().uppercase() }
            .filter { it in setOf("CUSTOMER", "TECHNICIAN", "MANAGER", "ADMIN", "ALL") }
            .distinct()
        if (cleanTargets.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one target workspace checkbox."))
        }

        return runFirestoreWrite(OperationType.CREATE, "announcements") {
            val annRef = db.collection("announcements").document()
            val batch = db.batch()
            batch.set(
                annRef,
                mapOf(
                    "title" to cleanTitle,
                    "message" to cleanMsg,
                    "targetRoles" to cleanTargets,
                    "senderId" to uid,
                    "senderName" to adminName.ifBlank { "WiFast Admin" }.take(80),
                    "active" to true,
                    "createdAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(),
                mapOf(
                    "actorId" to uid,
                    "actorName" to adminName.ifBlank { "Admin" }.take(80),
                    "actorRole" to UserRole.ADMIN.name,
                    "action" to "ADMIN_ANNOUNCEMENT_SENT",
                    "targetType" to "ANNOUNCEMENT",
                    "targetId" to annRef.id,
                    "summary" to "Broadcasted announcement '$cleanTitle' to ${cleanTargets.joinToString(", ")}".take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            annRef.id
        }
    }

    suspend fun adminDeleteAnnouncement(announcementId: String): Result<Unit> {
        val cleanId = announcementId.trim()
        if (cleanId.isBlank()) return Result.failure(IllegalArgumentException("Missing announcement ID"))
        return runFirestoreWrite(OperationType.DELETE, "announcements/$cleanId") {
            db.collection("announcements").document(cleanId).delete().await()
        }
    }

    private suspend inline fun <T> runFirestoreWrite(
        op: OperationType,
        path: String,
        crossinline block: suspend () -> T
    ): Result<T> {
        return try {
            requireUserId()
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }
}
