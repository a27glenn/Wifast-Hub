package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAssistantUiState
import com.example.ai.WiFastAiAssistant
import com.example.auth.PendingRegistrationData
import com.example.data.MarketplaceRepository
import com.example.model.*
import com.example.util.CityDepartmentRouter
import com.example.util.CsvReportGenerator
import com.example.util.NotificationFilterHelper
import com.example.util.RevenueAnalyticsHelper
import com.example.util.RevenuePeriod
import com.example.util.RevenueSummary
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar

enum class WorkspaceMode(val title: String) {
    CUSTOMER("Customer"),
    TECHNICIAN("Technician"),
    MANAGER("Manager"),
    PARTNER_MANAGER("Partner Manager"),
    PARTNER_COLLECTOR("Collector Staff"),
    ADMIN("Admin")
}

enum class ReportPeriod(val label: String) {
    DAILY("Today"),
    WEEKLY("Last 7 Days"),
    MONTHLY("Last 30 Days"),
    YEARLY("This Year"),
    ALL_TIME("All Time")
}

data class ActionFeedback(
    val message: String,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MarketplaceViewModel(
    private val repository: MarketplaceRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserName: String,
    val currentAvatarUrl: String,
    val isBootstrapAdmin: Boolean,
    val preferredSignInRole: UserRole = UserRole.CUSTOMER,
    initialNeedsRoleSelection: Boolean = false,
    private val pendingRegistration: PendingRegistrationData = PendingRegistrationData(),
    private val onRoleSelectionCompleted: () -> Unit = {},
    private val onRegistrationSynced: () -> Unit = {}
) : ViewModel() {

    val isPrimaryAdmin: Boolean = isBootstrapAdmin ||
        currentUserEmail.equals("a27glenn@gmail.com", ignoreCase = true)

    private var hasManuallySwitchedMode = false

    private val _needsRoleSelection = MutableStateFlow(initialNeedsRoleSelection && !pendingRegistration.active)
    val needsRoleSelection: StateFlow<Boolean> = _needsRoleSelection.asStateFlow()

    private val _rolePickerError = MutableStateFlow<String?>(null)
    val rolePickerError: StateFlow<String?> = _rolePickerError.asStateFlow()

    private val _workspaceMode = MutableStateFlow(
        when {
            isBootstrapAdmin -> WorkspaceMode.ADMIN
            pendingRegistration.active && pendingRegistration.role == UserRole.TECHNICIAN -> WorkspaceMode.TECHNICIAN
            preferredSignInRole == UserRole.TECHNICIAN -> WorkspaceMode.TECHNICIAN
            else -> WorkspaceMode.CUSTOMER
        }
    )
    val workspaceMode: StateFlow<WorkspaceMode> = _workspaceMode.asStateFlow()

    private val _selectedJobId = MutableStateFlow<String?>(null)
    val selectedJobId: StateFlow<String?> = _selectedJobId.asStateFlow()

    private val _selectedDirectoryTechId = MutableStateFlow<String?>(null)
    val selectedDirectoryTechId: StateFlow<String?> = _selectedDirectoryTechId.asStateFlow()

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    private val _pendingReferralCode = MutableStateFlow("")
    val pendingReferralCode: StateFlow<String> = _pendingReferralCode.asStateFlow()

    private val _feedback = MutableStateFlow<ActionFeedback?>(null)
    val feedback: StateFlow<ActionFeedback?> = _feedback.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val aiAssistant by lazy { WiFastAiAssistant() }
    private val _aiAssistantState = MutableStateFlow<AiAssistantUiState>(AiAssistantUiState.Idle)
    val aiAssistantState: StateFlow<AiAssistantUiState> = _aiAssistantState.asStateFlow()

    fun askAiAssistant(prompt: String) {
        viewModelScope.launch {
            _aiAssistantState.value = AiAssistantUiState.Loading
            val result = aiAssistant.ask(prompt, roleContext = _workspaceMode.value.title)
            _aiAssistantState.value = result.fold(
                onSuccess = { answer -> AiAssistantUiState.Success(prompt.trim(), answer) },
                onFailure = { err ->
                    AiAssistantUiState.Error(err.localizedMessage ?: "Unable to reach WiFast AI assistant.")
                }
            )
        }
    }

    fun clearAiAssistant() {
        _aiAssistantState.value = AiAssistantUiState.Idle
    }

    init {
        viewModelScope.launch {
            val resolved = repository.ensureUserProfile(
                uid = currentUserId,
                email = currentUserEmail,
                displayName = currentUserName,
                avatarUrl = currentAvatarUrl,
                isBootstrapAdmin = isBootstrapAdmin,
                preferredSignInRole = if (pendingRegistration.active) pendingRegistration.role else preferredSignInRole,
                pendingRegName = pendingRegistration.fullName,
                pendingRegPhone = pendingRegistration.phone,
                pendingRegCity = pendingRegistration.city,
                pendingRegAddress = pendingRegistration.address,
                hasPendingRegistration = pendingRegistration.active
            ).getOrNull()

            if (pendingRegistration.active && resolved != null) {
                onRegistrationSynced()
            }

            if (!hasManuallySwitchedMode && resolved != null) {
                _workspaceMode.value = when (resolved) {
                    UserRole.ADMIN, UserRole.CO_ADMIN -> WorkspaceMode.ADMIN
                    UserRole.MANAGER -> WorkspaceMode.MANAGER
                    UserRole.TECHNICIAN -> WorkspaceMode.TECHNICIAN
                    UserRole.CUSTOMER -> WorkspaceMode.CUSTOMER
                }
            }
            if (preferredSignInRole == UserRole.ADMIN &&
                resolved != null &&
                resolved != UserRole.ADMIN &&
                resolved != UserRole.CO_ADMIN &&
                resolved != UserRole.MANAGER
            ) {
                _feedback.value = ActionFeedback(
                    "Admin/Manager access requires an authorized Administrator, Co-Admin, or provisioned Manager account.",
                    isError = true
                )
            }
        }
    }

    private fun <T> Flow<T>.toSafeUiState(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val rootError = fsError ?: error
                Log.w(TAG, "Stream error in $tag", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private fun <T> Flow<T>.toSafeState(initial: T, tag: String): StateFlow<T> =
        this.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "State stream error in $tag", fsError ?: error)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = initial
        )

    val userProfile: StateFlow<UserProfile?> =
        repository.observeUserProfile(currentUserId).toSafeState(null, "userProfile")

    val adminRecord: StateFlow<AdminRecord?> =
        repository.observeAdminRecord(currentUserId).toSafeState(null, "adminRecord")

    val myManagerRecord: StateFlow<ManagerRecord?> =
        repository.observeMyManagerRecord(currentUserEmail).toSafeState(null, "myManagerRecord")

    val myCoAdminRecord: StateFlow<CoAdminRecord?> =
        repository.observeMyCoAdminRecord(currentUserEmail).toSafeState(null, "myCoAdminRecord")

    val myCollectorRecord: StateFlow<PartnerCollector?> =
        repository.observeMyCollectorRecord(currentUserEmail).toSafeState(null, "myCollectorRecord")

    val isCoAdmin: StateFlow<Boolean> = combine(myCoAdminRecord, userProfile) { record, profile ->
        record?.isActive == true || profile?.role == UserRole.CO_ADMIN.name
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val isAdmin: StateFlow<Boolean> = combine(adminRecord, myCoAdminRecord, userProfile) { record, coAdmin, profile ->
        isBootstrapAdmin ||
            record != null ||
            coAdmin?.isActive == true ||
            profile?.role in listOf(UserRole.ADMIN.name, UserRole.CO_ADMIN.name)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), isBootstrapAdmin)

    val isPartnerManager: StateFlow<Boolean> = combine(myManagerRecord, isAdmin) { record, admin ->
        !admin && record?.isActive == true && record.isPartnerManager
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val isPartnerCollector: StateFlow<Boolean> = combine(myCollectorRecord, isAdmin, isPartnerManager) { col, admin, partnerMgr ->
        !admin && !partnerMgr && col?.isActive == true
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val isManager: StateFlow<Boolean> = combine(myManagerRecord, userProfile, isAdmin) { record, profile, admin ->
        val partnerMgr = !admin && record?.isActive == true && record.isPartnerManager
        !partnerMgr && (admin || record?.isActive == true || profile?.role == UserRole.MANAGER.name)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val isPrivilegedMonitor: StateFlow<Boolean> = combine(isAdmin, isManager) { admin, manager ->
        admin || manager
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), isBootstrapAdmin)

    val isPartnerStaff: StateFlow<Boolean> = combine(isAdmin, isPartnerManager, isPartnerCollector) { admin, partnerMgr, collector ->
        admin || partnerMgr || collector
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), isBootstrapAdmin)

    val isPartnerManagementStaff: StateFlow<Boolean> = combine(isAdmin, isPartnerManager) { admin, partnerMgr ->
        admin || partnerMgr
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), isBootstrapAdmin)

    private val isAnyStaff: StateFlow<Boolean> = combine(isPrivilegedMonitor, isPartnerManager) { ops, partner ->
        ops || partner
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), isBootstrapAdmin)

    init {
        viewModelScope.launch {
            combine(isAdmin, myManagerRecord, myCollectorRecord) { admin, record, col ->
                listOf(admin, record?.isActive == true, record?.isPartnerManager == true, col?.isActive == true)
            }.collect { flags ->
                val admin = flags[0]
                val activeMgr = flags[1]
                val partnerMgr = flags[2]
                val activeCollector = flags[3]
                if (!hasManuallySwitchedMode && !_needsRoleSelection.value) {
                    if (admin) {
                        _workspaceMode.value = WorkspaceMode.ADMIN
                    } else if (activeMgr) {
                        _workspaceMode.value = if (partnerMgr) {
                            WorkspaceMode.PARTNER_MANAGER
                        } else {
                            WorkspaceMode.MANAGER
                        }
                    } else if (activeCollector) {
                        _workspaceMode.value = WorkspaceMode.PARTNER_COLLECTOR
                    }
                }
            }
        }
    }

    val repairCategories: StateFlow<List<RepairCategoryItem>> =
        repository.observeRepairCategories()
            .map { list ->
                (if (list.isEmpty()) RepairCategories.DEFAULT_ITEMS else list)
                    .sortedWith(compareBy<RepairCategoryItem> { it.sortOrder }.thenBy { it.name })
            }
            .toSafeState(RepairCategories.DEFAULT_ITEMS, "repairCategories")

    val activeCategoryItems: StateFlow<List<RepairCategoryItem>> =
        repairCategories.map { list -> list.filter { it.active } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RepairCategories.DEFAULT_ITEMS)

    val activeCategoryNames: StateFlow<List<String>> =
        activeCategoryItems.map { list -> list.map { it.name }.ifEmpty { RepairCategories.ALL } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RepairCategories.ALL)

    val platformSettings: StateFlow<PlatformSettings> =
        repository.observePlatformSettings()
            .map { it ?: PlatformSettings() }
            .toSafeState(PlatformSettings(), "platformSettings")

    val myTechnicianProfile: StateFlow<TechnicianProfile?> =
        repository.observeMyTechnicianProfile(currentUserId).toSafeState(null, "myTechProfile")

    val myTechnicianVerification: StateFlow<TechnicianVerification?> =
        repository.observeMyTechnicianVerification(currentUserId).toSafeState(null, "myTechVerification")

    val isApprovedTechnician: StateFlow<Boolean> = myTechnicianProfile
        .map { it?.approvalStatus == TechApprovalStatus.APPROVED.name }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val approvedTechnicians: StateFlow<List<TechnicianProfile>> =
        repository.observeApprovedTechnicians().toSafeState(emptyList(), "approvedTechnicians")

    val selectedDirectoryTech: StateFlow<TechnicianProfile?> =
        combine(_selectedDirectoryTechId, approvedTechnicians) { id, list ->
            if (id.isNullOrBlank()) null else list.firstOrNull { it.techId == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val selectedDirectoryTechReviews: StateFlow<List<Review>> =
        _selectedDirectoryTechId.flatMapLatest { techId ->
            if (techId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeTechnicianReviews(techId).map { list ->
                list.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
        }.toSafeState(emptyList(), "selectedDirectoryTechReviews")

    // Customer streams
    val customerJobs: StateFlow<UiState<List<RepairJob>>> =
        repository.observeCustomerJobs(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeUiState("customerJobs")

    val customerPayments: StateFlow<List<PaymentRecord>> =
        repository.observeCustomerPayments(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "customerPayments")

    val customerDisputes: StateFlow<List<Dispute>> =
        repository.observeCustomerDisputes(currentUserId)
            .toSafeState(emptyList(), "customerDisputes")

    // Technician streams
    val technicianAssignedJobs: StateFlow<UiState<List<RepairJob>>> =
        repository.observeTechnicianAssignedJobs(currentUserId)
            .map { list -> list.sortedByDescending { it.updatedAt?.seconds ?: 0L } }
            .toSafeUiState("technicianAssignedJobs")

    val availableOpenJobs: StateFlow<UiState<List<RepairJob>>> =
        isApprovedTechnician.flatMapLatest { approved ->
            if (!approved) {
                flowOf(emptyList())
            } else {
                combine(repository.observeOpenJobs(), departments) { list, depts ->
                    val activeDepts = depts.filter { it.active }
                    list.filter { job ->
                        val matchingDepts = when {
                            job.departmentId.isNotBlank() -> activeDepts.filter { it.id == job.departmentId }
                            job.category.isNotBlank() -> activeDepts.filter { dept ->
                                dept.serviceCategories.any { it.equals(job.category, ignoreCase = true) }
                            }
                            else -> emptyList()
                        }
                        if (matchingDepts.isEmpty()) {
                            true
                        } else {
                            matchingDepts.any { it.technicianIds.isEmpty() || currentUserId in it.technicianIds } ||
                                job.requestedTechnicianId == currentUserId
                        }
                    }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
            }
        }.toSafeUiState("availableOpenJobs")

    val technicianLedger: StateFlow<List<CommissionEntry>> =
        repository.observeTechnicianCommissionLedger(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "technicianLedger")

    val technicianPayouts: StateFlow<List<PayoutRequest>> =
        repository.observeTechnicianPayouts(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "technicianPayouts")

    val technicianReviews: StateFlow<List<Review>> =
        repository.observeTechnicianReviews(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "technicianReviews")

    // Admin & Manager Monitoring streams
    val allUsers: StateFlow<List<UserProfile>> = isAnyStaff.flatMapLatest { allowed ->
        if (allowed) repository.observeAllUsers() else flowOf(emptyList())
    }.toSafeState(emptyList(), "allUsers")

    val allTechnicians: StateFlow<List<TechnicianProfile>> = isPrivilegedMonitor.flatMapLatest { allowed ->
        if (allowed) repository.observeAllTechnicians() else flowOf(emptyList())
    }.toSafeState(emptyList(), "allTechnicians")

    val allJobs: StateFlow<List<RepairJob>> = isPrivilegedMonitor.flatMapLatest { allowed ->
        if (allowed) repository.observeAllJobs().map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "allJobs")

    val allPayments: StateFlow<List<PaymentRecord>> = isPrivilegedMonitor.flatMapLatest { allowed ->
        if (allowed) repository.observeAllPayments().map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "allPayments")

    val allCommissionLedger: StateFlow<List<CommissionEntry>> = isPrivilegedMonitor.flatMapLatest { allowed ->
        if (allowed) repository.observeAllCommissionLedger().map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "allCommissionLedger")

    val allPayoutRequests: StateFlow<List<PayoutRequest>> = isAdmin.flatMapLatest { admin ->
        if (admin) repository.observeAllPayoutRequests().map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "allPayoutRequests")

    val allDisputes: StateFlow<List<Dispute>> = isPrivilegedMonitor.flatMapLatest { allowed ->
        if (allowed) repository.observeAllDisputes().map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "allDisputes")

    val auditLogs: StateFlow<List<AuditLog>> = isAdmin.flatMapLatest { admin ->
        if (admin) repository.observeAuditLogs().map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "auditLogs")

    val allManagers: StateFlow<List<ManagerRecord>> = isAnyStaff.flatMapLatest { allowed ->
        if (allowed) repository.observeManagers().map { l -> l.sortedBy { it.displayName } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "allManagers")

    val messagingManagers: StateFlow<List<ManagerRecord>> =
        combine(isPrivilegedMonitor, myTechnicianProfile) { staff, tech -> staff || tech != null }
            .flatMapLatest { allowed ->
                if (allowed) repository.observeActiveManagers().map { list -> list.sortedBy { it.displayName } }
                else flowOf(emptyList())
            }.toSafeState(emptyList(), "messagingManagers")

    val allCoAdmins: StateFlow<List<CoAdminRecord>> = isAdmin.flatMapLatest { admin ->
        if (admin) repository.observeCoAdmins().map { l -> l.sortedBy { it.displayName } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "allCoAdmins")

    val visitorSessions: StateFlow<List<VisitorSession>> = isAdmin.flatMapLatest { admin ->
        if (admin) repository.observeVisitorSessions().map { l -> l.sortedByDescending { it.lastSeenAtMillis } }
        else flowOf(emptyList())
    }.toSafeState(emptyList(), "visitorSessions")

    private val _announcementsLoaded = MutableStateFlow(false)
    val announcementsLoaded: StateFlow<Boolean> = _announcementsLoaded.asStateFlow()

    val announcements: StateFlow<List<Announcement>> =
        repository.observeAnnouncements()
            .onEach { _announcementsLoaded.value = true }
            .map { list ->
                list.sortedByDescending {
                    if (it.createdAtMillis > 0L) it.createdAtMillis else (it.createdAt?.seconds ?: 0L) * 1000L
                }
            }
            .toSafeState(emptyList(), "announcements")

    // Product Marketplace & Departments streams
    val products: StateFlow<List<ProductItem>> =
        repository.observeAllProducts()
            .map { l -> l.sortedByDescending { it.updatedAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "products")

    val activeProducts: StateFlow<List<ProductItem>> =
        products.map { list -> list.filter { it.active } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val customerProductOrders: StateFlow<List<ProductOrder>> =
        repository.observeCustomerProductOrders(currentUserId)
            .map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "customerProductOrders")

    val allProductOrders: StateFlow<List<ProductOrder>> =
        isPrivilegedMonitor.flatMapLatest { allowed ->
            if (allowed) {
                repository.observeAllProductOrders().map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            } else {
                flowOf(emptyList())
            }
        }.toSafeState(emptyList(), "allProductOrders")

    // Notifications (strictly scoped by workspace & customer ownership)
    val notifications: StateFlow<List<AppNotification>> =
        combine(
            repository.observeNotifications(currentUserId),
            _workspaceMode,
            customerJobs,
            allJobs,
            customerProductOrders,
            allProductOrders
        ) { args ->
            @Suppress("UNCHECKED_CAST")
            val rawList = args[0] as List<AppNotification>
            val mode = args[1] as WorkspaceMode
            @Suppress("UNCHECKED_CAST")
            val custJobsState = args[2] as UiState<List<RepairJob>>
            @Suppress("UNCHECKED_CAST")
            val staffJobs = args[3] as List<RepairJob>
            @Suppress("UNCHECKED_CAST")
            val custOrders = args[4] as List<ProductOrder>
            @Suppress("UNCHECKED_CAST")
            val staffOrders = args[5] as List<ProductOrder>
            val custJobs = (custJobsState as? UiState.Success)?.data.orEmpty()
            NotificationFilterHelper.filterForWorkspace(
                notifications = rawList.sortedByDescending { it.createdAt?.seconds ?: 0L },
                workspaceModeName = mode.name,
                currentUserId = currentUserId,
                customerJobs = custJobs,
                allJobs = staffJobs,
                customerOrders = custOrders,
                allOrders = staffOrders
            )
        }.toSafeState(emptyList(), "notifications")

    val unreadNotificationCount: StateFlow<Int> =
        notifications.map { list -> list.count { !it.read } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val departments: StateFlow<List<Department>> =
        repository.observeDepartments()
            .map { l -> l.sortedBy { it.name.lowercase() } }
            .toSafeState(emptyList(), "departments")

    val marketplaceBanners: StateFlow<List<MarketplaceBanner>> =
        repository.observeMarketplaceBanners()
            .map { l -> l.sortedBy { it.sortOrder } }
            .toSafeState(emptyList(), "marketplaceBanners")

    val activeBanners: StateFlow<List<MarketplaceBanner>> =
        marketplaceBanners.map { list -> list.filter { it.active } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    // Technician assigned product deliveries + Affiliate Marketing streams
    val technicianProductDeliveries: StateFlow<List<ProductOrder>> =
        repository.observeTechnicianProductDeliveries(currentUserId)
            .map { l -> l.sortedByDescending { it.updatedAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "technicianProductDeliveries")

    val myAffiliateProfile: StateFlow<AffiliateProfile?> =
        repository.observeMyAffiliateProfile(currentUserId)
            .map { it.firstOrNull() }
            .toSafeState(null, "myAffiliateProfile")

    val myAffiliateCode: StateFlow<String> = userProfile
        .map { prof ->
            prof?.affiliateCode?.takeIf { it.isNotBlank() }
                ?: AffiliateCodeHelper.generateCodeForUid(currentUserId)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            AffiliateCodeHelper.generateCodeForUid(currentUserId)
        )

    val myAffiliateLink: StateFlow<String> = combine(myAffiliateCode, platformSettings) { code, settings ->
        AffiliateCodeHelper.buildInviteLink(
            code = code,
            targetType = AffiliateReferralType.APP_DOWNLOAD,
            customAppBaseUrl = settings.appInviteBaseUrl,
            customProductBaseUrl = settings.productShareBaseUrl
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        AffiliateCodeHelper.buildInviteLink(AffiliateCodeHelper.generateCodeForUid(currentUserId))
    )

    val myProductAffiliateLink: StateFlow<String> = combine(myAffiliateCode, platformSettings) { code, settings ->
        AffiliateCodeHelper.buildInviteLink(
            code = code,
            targetType = AffiliateReferralType.PRODUCT_ORDER,
            customAppBaseUrl = settings.appInviteBaseUrl,
            customProductBaseUrl = settings.productShareBaseUrl
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        AffiliateCodeHelper.buildInviteLink(
            code = AffiliateCodeHelper.generateCodeForUid(currentUserId),
            targetType = AffiliateReferralType.PRODUCT_ORDER
        )
    )

    val myAffiliateReferrals: StateFlow<List<AffiliateReferral>> =
        repository.observeMyAffiliateReferrals(currentUserId)
            .map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "myAffiliateReferrals")

    val allAffiliateReferrals: StateFlow<List<AffiliateReferral>> =
        isPrivilegedMonitor.flatMapLatest { allowed ->
            if (allowed) {
                repository.observeAllAffiliateReferrals()
                    .map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            } else {
                flowOf(emptyList())
            }
        }.toSafeState(emptyList(), "allAffiliateReferrals")

    val myAffiliatePayoutRequests: StateFlow<List<AffiliatePayoutRequest>> =
        repository.observeMyAffiliatePayoutRequests(currentUserId)
            .map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "myAffiliatePayoutRequests")

    val allAffiliatePayoutRequests: StateFlow<List<AffiliatePayoutRequest>> =
        isPrivilegedMonitor.flatMapLatest { allowed ->
            if (allowed) {
                repository.observeAllAffiliatePayoutRequests()
                    .map { l -> l.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            } else {
                flowOf(emptyList())
            }
        }.toSafeState(emptyList(), "allAffiliatePayoutRequests")

    // Cross-Role Direct & Support Messaging streams
    private val myDirectConversations: StateFlow<List<DirectConversation>> =
        repository.observeParticipantConversations(currentUserId)
            .toSafeState(emptyList(), "myDirectConversations")

    private val supportConversations: StateFlow<List<DirectConversation>> =
        isPrivilegedMonitor.flatMapLatest { staff ->
            if (staff) repository.observeSupportConversations() else flowOf(emptyList())
        }.toSafeState(emptyList(), "supportConversations")

    val conversations: StateFlow<List<DirectConversation>> =
        combine(myDirectConversations, supportConversations) { mine, support ->
            (mine + support)
                .distinctBy { it.id }
                .sortedByDescending { it.updatedAt?.seconds ?: 0L }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val unreadMessagesCount: StateFlow<Int> =
        combine(conversations, isPrivilegedMonitor) { list, staff ->
            list.count { conv ->
                currentUserId in conv.unreadBy ||
                    (staff && conv.channelType == ConversationChannelType.SUPPORT.name && "SUPPORT_TEAM" in conv.unreadBy)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val selectedConversation: StateFlow<DirectConversation?> =
        combine(_selectedConversationId, conversations) { id, list ->
            if (id.isNullOrBlank()) null else list.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val selectedConversationMessages: StateFlow<List<DirectMessage>> =
        _selectedConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeDirectMessages(convId)
                .map { list -> list.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE } }
        }.toSafeState(emptyList(), "selectedConversationMessages")

    // Selected Job Detail streams
    val selectedJob: StateFlow<RepairJob?> = _selectedJobId.flatMapLatest { jobId ->
        if (jobId.isNullOrBlank()) flowOf(null) else repository.observeJob(jobId)
    }.toSafeState(null, "selectedJob")

    val assignedTechnicianProfile: StateFlow<TechnicianProfile?> = selectedJob.flatMapLatest { job ->
        val techId = job?.technicianId
        if (techId.isNullOrBlank()) flowOf(null)
        else repository.observeTechnicianById(techId)
    }.toSafeState(null, "assignedTechnicianProfile")

    val selectedJobContact: StateFlow<JobContact?> = combine(_selectedJobId, selectedJob, isPrivilegedMonitor) { jobId, job, privileged ->
        Triple(jobId, job, privileged)
    }.flatMapLatest { (jobId, job, privileged) ->
        if (!jobId.isNullOrBlank() && job != null && (privileged || currentUserId in job.memberUids)) {
            repository.observeJobContact(jobId)
        } else {
            flowOf(null)
        }
    }.toSafeState(null, "selectedJobContact")

    val selectedJobQuotations: StateFlow<List<Quotation>> =
        combine(_selectedJobId, isPrivilegedMonitor) { jobId, privileged -> jobId to privileged }
            .flatMapLatest { (jobId, privileged) ->
                if (jobId.isNullOrBlank()) flowOf(emptyList())
                else repository.observeJobQuotations(jobId, currentUserId, privileged)
                    .map { list -> list.sortedByDescending { it.version } }
            }.toSafeState(emptyList(), "selectedJobQuotations")

    val selectedJobMessages: StateFlow<List<ChatMessage>> =
        combine(_selectedJobId, isPrivilegedMonitor) { jobId, privileged -> jobId to privileged }
            .flatMapLatest { (jobId, privileged) ->
                if (jobId.isNullOrBlank()) flowOf(emptyList())
                else repository.observeJobMessages(jobId, currentUserId, privileged)
                    .map { list -> list.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE } }
            }.toSafeState(emptyList(), "selectedJobMessages")

    val selectedJobPhotos: StateFlow<List<RepairPhoto>> =
        combine(_selectedJobId, isPrivilegedMonitor) { jobId, privileged -> jobId to privileged }
            .flatMapLatest { (jobId, privileged) ->
                if (jobId.isNullOrBlank()) flowOf(emptyList())
                else repository.observeJobPhotos(jobId, currentUserId, privileged)
                    .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            }.toSafeState(emptyList(), "selectedJobPhotos")

    val productReviews: StateFlow<List<ProductReview>> =
        repository.observeProductReviews()
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "productReviews")

    val branches: StateFlow<List<Branch>> =
        repository.observeBranches()
            .map { list -> list.sortedBy { it.name.lowercase() } }
            .toSafeState(emptyList(), "branches")

    val myPisoWifiPartners: StateFlow<List<PisoWifiPartner>> =
        repository.observeMyPisoWifiPartners(currentUserId)
            .toSafeState(emptyList(), "myPisoWifiPartners")

    val allPisoWifiPartners: StateFlow<List<PisoWifiPartner>> =
        isPartnerStaff.flatMapLatest { allowed ->
            if (allowed) repository.observeAllPisoWifiPartners() else flowOf(emptyList())
        }.toSafeState(emptyList(), "allPisoWifiPartners")

    val allPartnerSalesLogs: StateFlow<List<PartnerSalesLog>> =
        isPartnerStaff.flatMapLatest { allowed ->
            if (allowed) {
                repository.observeAllPartnerSalesLogs()
                    .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            } else {
                flowOf(emptyList())
            }
        }.toSafeState(emptyList(), "allPartnerSalesLogs")

    val allPartnerPayouts: StateFlow<List<PartnerPayout>> =
        isPartnerManagementStaff.flatMapLatest { allowed ->
            if (allowed) {
                repository.observeAllPartnerPayouts()
                    .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            } else {
                flowOf(emptyList())
            }
        }.toSafeState(emptyList(), "allPartnerPayouts")

    val partnerDepartments: StateFlow<List<PartnerDepartment>> =
        isPartnerManagementStaff.flatMapLatest { allowed ->
            if (allowed) {
                repository.observePartnerDepartments()
                    .map { list -> list.sortedBy { it.name.lowercase() } }
            } else {
                flowOf(emptyList())
            }
        }.toSafeState(emptyList(), "partnerDepartments")

    val partnerCollectors: StateFlow<List<PartnerCollector>> =
        isPartnerStaff.flatMapLatest { allowed ->
            if (allowed) {
                repository.observePartnerCollectors()
                    .map { list -> list.sortedBy { it.slotNumber } }
            } else {
                flowOf(emptyList())
            }
        }.toSafeState(emptyList(), "partnerCollectors")

    val allPartnerCollections: StateFlow<List<PartnerCollectionRecord>> =
        isPartnerStaff.flatMapLatest { allowed ->
            if (allowed) {
                repository.observeAllPartnerCollections()
                    .map { list ->
                        list.sortedByDescending {
                            maxOf(it.collectedDateMillis, it.scheduledDateMillis, (it.createdAt?.seconds ?: 0L) * 1000L)
                        }
                    }
            } else {
                flowOf(emptyList())
            }
        }.toSafeState(emptyList(), "allPartnerCollections")

    val myPartnerSalesLogs: StateFlow<List<PartnerSalesLog>> =
        repository.observeMyPartnerSalesLogs(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "myPartnerSalesLogs")

    val myPartnerPayouts: StateFlow<List<PartnerPayout>> =
        repository.observeMyPartnerPayouts(currentUserId)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }
            .toSafeState(emptyList(), "myPartnerPayouts")

    val myPartnerCollections: StateFlow<List<PartnerCollectionRecord>> =
        repository.observeMyPartnerCollections(currentUserId)
            .map { list ->
                list.sortedByDescending {
                    maxOf(it.collectedDateMillis, it.scheduledDateMillis, (it.createdAt?.seconds ?: 0L) * 1000L)
                }
            }
            .toSafeState(emptyList(), "myPartnerCollections")

    fun observeJobMessagesFlow(jobId: String): Flow<List<ChatMessage>> {
        if (jobId.isBlank()) return flowOf(emptyList())
        return repository.observeJobMessages(jobId, currentUserId, isPrivilegedMonitor.value)
            .map { list -> list.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE } }
            .catch { emit(emptyList()) }
    }

    // --- UI NAVIGATION & FEEDBACK ---
    fun selectPostSignInRole(selectedRole: UserRole) {
        _rolePickerError.value = null
        when (selectedRole) {
            UserRole.CUSTOMER -> {
                hasManuallySwitchedMode = true
                _workspaceMode.value = WorkspaceMode.CUSTOMER
                _needsRoleSelection.value = false
                onRoleSelectionCompleted()
                viewModelScope.launch { repository.updateOwnAccountRole(UserRole.CUSTOMER) }
            }
            UserRole.TECHNICIAN -> {
                hasManuallySwitchedMode = true
                _workspaceMode.value = WorkspaceMode.TECHNICIAN
                _needsRoleSelection.value = false
                onRoleSelectionCompleted()
                viewModelScope.launch { repository.updateOwnAccountRole(UserRole.TECHNICIAN) }
            }
            UserRole.MANAGER -> {
                when {
                    isAdmin.value -> {
                        hasManuallySwitchedMode = true
                        _workspaceMode.value = WorkspaceMode.MANAGER
                        _needsRoleSelection.value = false
                        onRoleSelectionCompleted()
                    }
                    isPartnerManager.value -> {
                        hasManuallySwitchedMode = true
                        _workspaceMode.value = WorkspaceMode.PARTNER_MANAGER
                        _needsRoleSelection.value = false
                        onRoleSelectionCompleted()
                    }
                    isManager.value -> {
                        hasManuallySwitchedMode = true
                        _workspaceMode.value = WorkspaceMode.MANAGER
                        _needsRoleSelection.value = false
                        onRoleSelectionCompleted()
                    }
                    myManagerRecord.value?.status == ManagerStatus.PENDING.name -> {
                        _rolePickerError.value =
                            "Your Manager application is pending Administrator approval. You can continue as Customer or Technician while waiting."
                    }
                    else -> {
                        _rolePickerError.value =
                            "Use 'Apply as Manager' below or ask the Administrator to approve your Manager account."
                    }
                }
            }
            UserRole.ADMIN, UserRole.CO_ADMIN -> {
                when {
                    isAdmin.value -> {
                        hasManuallySwitchedMode = true
                        _workspaceMode.value = WorkspaceMode.ADMIN
                        _needsRoleSelection.value = false
                        onRoleSelectionCompleted()
                    }
                    isPartnerManager.value -> {
                        hasManuallySwitchedMode = true
                        _workspaceMode.value = WorkspaceMode.PARTNER_MANAGER
                        _needsRoleSelection.value = false
                        onRoleSelectionCompleted()
                    }
                    isManager.value -> {
                        hasManuallySwitchedMode = true
                        _workspaceMode.value = WorkspaceMode.MANAGER
                        _needsRoleSelection.value = false
                        onRoleSelectionCompleted()
                    }
                    else -> {
                        _rolePickerError.value =
                            "Administrator access is restricted to Primary Admin (a27glenn@gmail.com), active Co-Admins, and approved Managers."
                    }
                }
            }
        }
    }

    fun applyAsManagerFromPicker(displayName: String, phone: String, notes: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _rolePickerError.value = null
            val res = repository.applyAsManager(
                email = currentUserEmail,
                displayName = displayName.ifBlank { currentUserName },
                phone = phone,
                notes = notes
            )
            _isBusy.value = false
            res.onSuccess {
                postFeedback("Manager application submitted! Waiting for Administrator approval.")
            }.onFailure { err ->
                _rolePickerError.value = err.localizedMessage ?: "Failed to submit Manager application."
            }
        }
    }

    fun reopenRolePicker() {
        _rolePickerError.value = null
        _needsRoleSelection.value = true
    }

    fun dismissRolePicker() {
        _rolePickerError.value = null
        _needsRoleSelection.value = false
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        if (mode == WorkspaceMode.ADMIN && !isAdmin.value) {
            postFeedback("Administrator permission required.", isError = true)
            return
        }
        if (mode == WorkspaceMode.MANAGER && !isManager.value) {
            postFeedback("Operations Manager account required.", isError = true)
            return
        }
        if (mode == WorkspaceMode.PARTNER_MANAGER && !isAdmin.value && !isPartnerManager.value) {
            postFeedback("PisoWiFi Partner Manager account required.", isError = true)
            return
        }
        if (mode == WorkspaceMode.PARTNER_COLLECTOR && !isAdmin.value && !isPartnerCollector.value) {
            postFeedback("Dedicated Collector Staff account required.", isError = true)
            return
        }
        hasManuallySwitchedMode = true
        _rolePickerError.value = null
        _needsRoleSelection.value = false
        _workspaceMode.value = mode
        onRoleSelectionCompleted()
    }

    fun selectJob(jobId: String?) {
        _selectedJobId.value = jobId
    }

    fun selectDirectoryTechnician(techId: String?) {
        _selectedDirectoryTechId.value = techId
    }

    fun selectConversation(convId: String?) {
        _selectedConversationId.value = convId
        if (!convId.isNullOrBlank()) {
            val conv = conversations.value.firstOrNull { it.id == convId }
            if (conv != null) {
                viewModelScope.launch {
                    repository.markConversationRead(conv, isPrivilegedMonitor.value)
                }
            }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    private fun postFeedback(message: String, isError: Boolean = false) {
        _feedback.value = ActionFeedback(message = message, isError = isError)
    }

    private fun launchMutation(
        successMessage: String? = null,
        block: suspend () -> Result<*>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = block()
            _isBusy.value = false
            result.onSuccess {
                if (!successMessage.isNullOrBlank()) postFeedback(successMessage)
            }.onFailure { err ->
                postFeedback(err.localizedMessage ?: "Operation failed.", isError = true)
            }
        }
    }

    // --- CUSTOMER ACTIONS ---
    fun updateProfile(
        displayName: String,
        phone: String,
        address: String,
        city: String,
        email: String = "",
        photoBase64: String? = null
    ) {
        launchMutation("Profile updated.") {
            repository.updateUserProfile(displayName, phone, address, city, email, photoBase64)
        }
    }

    fun createRepairJob(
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
        departmentId: String = "",
        referralCodeInput: String = "",
        estimatedCostCentavos: Long = 0L,
        qrMachineCode: String = "",
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val displayName = userProfile.value?.displayName?.ifBlank { currentUserName } ?: currentUserName
            val settings = platformSettings.value
            val resolvedDeptId = CityDepartmentRouter.resolveDepartmentAndBranchForRepair(
                cityArea = cityArea,
                fullAddress = fullAddress,
                category = category,
                departments = departments.value,
                branches = branches.value,
                explicitDepartmentId = departmentId
            ).departmentId
            val effectiveRefCode = referralCodeInput.ifBlank {
                userProfile.value?.referredByCode?.takeIf { it.isNotBlank() } ?: _pendingReferralCode.value
            }
            val res = repository.createRepairJob(
                customerName = displayName,
                category = category,
                deviceModel = deviceModel,
                problemDescription = problemDescription,
                cityArea = cityArea,
                fullAddress = fullAddress,
                contactPhone = contactPhone,
                preferredSchedule = preferredSchedule,
                preferredDateMillis = preferredDateMillis,
                customerLatitude = customerLatitude,
                customerLongitude = customerLongitude,
                initialPhotosBase64 = initialPhotosBase64,
                commissionRatePercent = settings.commissionRatePercent,
                departmentId = resolvedDeptId,
                referralCodeInput = effectiveRefCode,
                estimatedCostCentavos = estimatedCostCentavos,
                affiliateRepairPercent = settings.affiliateRepairPercent,
                affiliateFlatCommissionCentavos = settings.affiliateFlatCommissionCentavos,
                qrMachineCode = qrMachineCode
            )
            _isBusy.value = false
            res.onSuccess { jobId ->
                postFeedback("Repair request submitted for Manager review!")
                onCreated(jobId)
            }.onFailure { err ->
                postFeedback(err.localizedMessage ?: "Unable to submit repair request.", isError = true)
            }
        }
    }

    fun respondToQuotation(job: RepairJob, quotation: Quotation, approve: Boolean, reason: String = "") {
        launchMutation(if (approve) "Quotation approved! Technician can begin repair." else "Quotation rejected for revision.") {
            repository.respondToQuotation(job, quotation, approve, reason)
        }
    }

    fun customerUpdateStatus(job: RepairJob, nextStatus: JobStatus, notes: String = "") {
        launchMutation("Job status updated to ${nextStatus.label}.") {
            repository.updateJobStatusAsCustomer(job, nextStatus, notes)
        }
    }

    fun submitPayment(
        job: RepairJob,
        amountCentavos: Long,
        method: String,
        referenceNumber: String,
        receiptBase64: String,
        notes: String
    ) {
        launchMutation("Payment recorded and submitted for admin verification.") {
            repository.submitCustomerPayment(job, amountCentavos, method, referenceNumber, receiptBase64, notes)
        }
    }

    fun submitReview(job: RepairJob, rating: Int, comment: String) {
        val tech = approvedTechnicians.value.firstOrNull { it.techId == job.technicianId }
        launchMutation("Thank you! Your review has been published.") {
            repository.submitReview(job, tech, rating, comment)
        }
    }

    // --- TECHNICIAN ACTIONS ---
    fun registerAsTechnician(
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
    ) {
        launchMutation("Technician application submitted for administrator review.") {
            repository.registerAsTechnician(
                displayName = displayName,
                phone = phone,
                address = address,
                serviceArea = serviceArea,
                specialties = specialties,
                bio = bio,
                govIdType = govIdType,
                govIdNumber = govIdNumber,
                verificationDocBase64 = verificationDocBase64,
                photoBase64 = photoBase64
            )
        }
    }

    fun updateMyTechnicianPhoto(photoBase64: String) {
        launchMutation("Technician profile photo updated.") {
            repository.updateTechnicianPhoto(photoBase64)
        }
    }

    fun toggleTechnicianOnline(isOnline: Boolean) {
        launchMutation(if (isOnline) "You are now Active (Online)." else "You are now Offline.") {
            repository.updateTechnicianOnlineStatus(isOnline)
        }
    }

    fun updateMyManagerPhoto(photoBase64: String) {
        launchMutation("Manager profile photo updated.") {
            repository.updateManagerPhoto(currentUserEmail, photoBase64)
        }
    }

    fun updateMyManagerProfile(phone: String, photoBase64: String) {
        launchMutation("Manager contact & profile updated.") {
            repository.updateManagerProfileSelf(currentUserEmail, phone, photoBase64)
        }
    }

    fun acceptOpenJob(job: RepairJob) {
        val techName = myTechnicianProfile.value?.displayName ?: currentUserName
        launchMutation("Acceptance request sent for Manager approval (${job.jobCode}).") {
            repository.acceptOpenJob(job, techName)
        }
    }

    fun updateMyTechnicianLocation(latitude: Double, longitude: Double, locationLabel: String) {
        launchMutation("Live technician location updated on map.") {
            repository.updateTechnicianLocation(latitude, longitude, locationLabel)
        }
    }

    fun technicianUpdateStatus(job: RepairJob, nextStatus: JobStatus, notes: String) {
        val message = if (nextStatus == JobStatus.COMPLETED) {
            "Job ${job.jobCode} completed and transferred to Admin History."
        } else {
            "Job updated to ${nextStatus.label}."
        }
        launchMutation(message) {
            repository.updateJobStatusAsTechnician(job, nextStatus, notes)
        }
    }

    fun technicianUpdateFieldTracking(
        job: RepairJob,
        trackingStatus: FieldTrackingStatus,
        note: String = ""
    ) {
        launchMutation("Customer notified: ${trackingStatus.label} (${job.jobCode}).") {
            repository.updateRepairFieldTrackingStatus(job, trackingStatus, note)
        }
    }

    fun technicianUpdateInvoice(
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
    ) {
        launchMutation("Customer invoice updated for ${job.jobCode}.") {
            repository.updateCustomerInvoiceAsTechnician(
                job = job,
                laborCentavos = laborCentavos,
                basePartsCentavos = basePartsCentavos,
                extraPartsCentavos = extraPartsCentavos,
                extraPartsDescription = extraPartsDescription,
                travelCentavos = travelCentavos,
                otherCentavos = otherCentavos,
                notes = notes,
                discountCentavos = discountCentavos,
                discountReason = discountReason
            )
        }
    }

    fun technicianUpdateScheduleAndRemarks(
        job: RepairJob,
        scheduleStatus: JobScheduleStatus,
        preferredDateMillis: Long,
        preferredSchedule: String,
        rescheduledByCustomer: Boolean,
        remarks: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateJobScheduleAndRemarksAsTechnician(
                job = job,
                scheduleStatus = scheduleStatus,
                preferredDateMillis = preferredDateMillis,
                preferredSchedule = preferredSchedule,
                rescheduledByCustomer = rescheduledByCustomer,
                remarks = remarks
            )
            _isBusy.value = false
            result.onSuccess { returnedToOpen ->
                if (returnedToOpen) {
                    postFeedback("${job.jobCode} (${scheduleStatus.label}) returned to Open Jobs Board.")
                    if (_selectedJobId.value == job.id) {
                        _selectedJobId.value = null
                    }
                } else {
                    postFeedback("Job schedule & remarks updated (${scheduleStatus.label}).")
                }
            }.onFailure { err ->
                postFeedback(err.localizedMessage ?: "Failed to update job schedule & remarks.", isError = true)
            }
        }
    }

    fun submitQuotation(
        job: RepairJob,
        laborCentavos: Long,
        partsCentavos: Long,
        travelCentavos: Long,
        otherCentavos: Long,
        notes: String,
        estimatedCompletion: String,
        discountCentavos: Long = 0L,
        discountReason: String = ""
    ) {
        val techName = myTechnicianProfile.value?.displayName ?: currentUserName
        val settings = platformSettings.value
        launchMutation("Quotation submitted.") {
            repository.submitQuotation(
                job = job,
                techName = techName,
                existingQuotations = selectedJobQuotations.value,
                laborCentavos = laborCentavos,
                partsCentavos = partsCentavos,
                travelCentavos = travelCentavos,
                otherCentavos = otherCentavos,
                notes = notes,
                estimatedCompletion = estimatedCompletion,
                commissionRatePercent = settings.commissionRatePercent,
                requireCustomerApproval = settings.requireCustomerQuotationApproval,
                discountCentavos = discountCentavos,
                discountReason = discountReason
            )
        }
    }

    fun requestPayout(method: String, accountDetails: String) {
        val techName = myTechnicianProfile.value?.displayName ?: currentUserName
        launchMutation("Payout request submitted for admin approval.") {
            repository.requestPayout(techName, technicianLedger.value, method, accountDetails)
        }
    }

    // --- SHARED JOB COLLABORATION ---
    fun sendChatMessage(job: RepairJob, text: String, attachmentBase64: String = "") {
        val role = when (_workspaceMode.value) {
            WorkspaceMode.ADMIN -> UserRole.ADMIN
            WorkspaceMode.MANAGER, WorkspaceMode.PARTNER_MANAGER -> UserRole.MANAGER
            WorkspaceMode.TECHNICIAN -> UserRole.TECHNICIAN
            WorkspaceMode.CUSTOMER, WorkspaceMode.PARTNER_COLLECTOR -> UserRole.CUSTOMER
        }
        val senderName = userProfile.value?.displayName?.ifBlank { currentUserName } ?: currentUserName
        launchMutation(null) {
            repository.sendChatMessage(job, senderName, role, text, attachmentBase64)
        }
    }

    fun uploadPhoto(job: RepairJob, stage: PhotoStage, caption: String, imageBase64: String) {
        val role = when (_workspaceMode.value) {
            WorkspaceMode.ADMIN -> UserRole.ADMIN
            WorkspaceMode.MANAGER, WorkspaceMode.PARTNER_MANAGER -> UserRole.MANAGER
            WorkspaceMode.TECHNICIAN -> UserRole.TECHNICIAN
            WorkspaceMode.CUSTOMER, WorkspaceMode.PARTNER_COLLECTOR -> UserRole.CUSTOMER
        }
        val uploaderName = userProfile.value?.displayName?.ifBlank { currentUserName } ?: currentUserName
        launchMutation("Photo uploaded to ${stage.label} gallery.") {
            repository.uploadRepairPhoto(job, uploaderName, role, stage, caption, imageBase64)
        }
    }

    fun openDispute(job: RepairJob, reason: String, details: String) {
        val openerName = userProfile.value?.displayName?.ifBlank { currentUserName } ?: currentUserName
        launchMutation("Dispute submitted to WiFast administrators.") {
            repository.openDispute(job, openerName, reason, details)
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    fun deleteNotification(id: String) {
        viewModelScope.launch {
            repository.deleteNotification(id).onFailure { err ->
                postFeedback(err.localizedMessage ?: "Could not delete alert.", isError = true)
            }
        }
    }

    fun clearAllNotifications() {
        launchMutation("All alerts cleared.") {
            repository.clearAllNotifications(currentUserId)
        }
    }

    // --- ADMIN & MANAGER ACTIONS ---
    fun adminSetTechnicianStatus(tech: TechnicianProfile, status: TechApprovalStatus, reason: String) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Technician ${tech.displayName} updated to ${status.label}.") {
            repository.adminSetTechnicianStatus(tech, status, reason, activeMessagingName(), role)
        }
    }

    fun deleteTechnicianAccount(tech: TechnicianProfile) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Technician account ${tech.displayName} deleted.") {
            repository.deleteTechnicianAccount(tech, activeMessagingName(), role)
        }
    }

    fun adminAssignTechnician(job: RepairJob, tech: TechnicianProfile) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Assigned ${job.jobCode} to ${tech.displayName}.") {
            repository.adminAssignTechnician(job, tech, activeMessagingName(), role)
        }
    }

    fun managerReviewTechClaim(job: RepairJob, approve: Boolean) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        val msg = if (approve) "Approved ${job.requestedTechnicianName} for ${job.jobCode}." else "Declined claim on ${job.jobCode}."
        launchMutation(msg) {
            repository.managerReviewTechnicianClaim(job, approve, activeMessagingName(), role)
        }
    }

    fun managerPublishJobToOpen(job: RepairJob, departmentId: String = job.departmentId) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("${job.jobCode} opened to approved technicians.") {
            repository.managerPublishJobToOpen(job, activeMessagingName(), departmentId, role)
        }
    }

    fun managerUpdateJobInfoAndRemarks(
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
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Updated job order ${job.jobCode}.") {
            repository.managerUpdateJobInfoAndRemarks(
                job = job,
                deviceModel = deviceModel,
                problemDescription = problemDescription,
                cityArea = cityArea,
                preferredSchedule = preferredSchedule,
                preferredDateMillis = preferredDateMillis,
                scheduleStatus = scheduleStatus,
                scheduleRemarks = scheduleRemarks,
                latestNotes = latestNotes,
                departmentId = departmentId,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun deleteRepairJob(job: RepairJob) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Deleted job order ${job.jobCode}.") {
            repository.deleteRepairJob(job, activeMessagingName(), role)
        }
    }

    fun adminOverrideJobStatus(job: RepairJob, status: JobStatus, notes: String) {
        launchMutation("${job.jobCode} set to ${status.label}.") {
            repository.adminOverrideJobStatus(job, status, notes, currentUserName)
        }
    }

    fun adminApproveJobRequest(job: RepairJob, notes: String = "") {
        if (!isAdmin.value) {
            postFeedback("Only Administrators can approve any job request directly.", isError = true)
            return
        }
        launchMutation("Approved job request ${job.jobCode}.") {
            repository.adminApproveJobRequest(job, activeMessagingName(), notes)
        }
    }

    fun adminVerifyPayment(payment: PaymentRecord, verify: Boolean, notes: String) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation(if (verify) "Payment verified." else "Payment rejected.") {
            repository.adminVerifyPayment(payment, verify, notes, activeMessagingName(), role)
        }
    }

    fun adminProcessPayout(payout: PayoutRequest, status: PayoutStatus, reference: String, notes: String) {
        launchMutation("Payout updated to ${status.label}.") {
            repository.adminProcessPayout(payout, status, reference, notes, currentUserName)
        }
    }

    fun adminResolveDispute(dispute: Dispute, status: DisputeStatus, resolution: String) {
        launchMutation("Dispute marked ${status.label}.") {
            repository.adminResolveDispute(dispute, status, resolution, currentUserName)
        }
    }

    fun adminSaveSettings(
        commissionRatePercent: Long,
        paymentMethods: List<String>,
        requireApproval: Boolean,
        gcashName: String,
        gcashNumber: String,
        facebookPageUrl: String = platformSettings.value.facebookPageUrl,
        affiliateRepairPercent: Long = platformSettings.value.affiliateRepairPercent,
        affiliateProductPercent: Long = platformSettings.value.affiliateProductPercent,
        affiliateAppBonusCentavos: Long = platformSettings.value.affiliateAppBonusCentavos,
        appInviteBaseUrl: String = platformSettings.value.appInviteBaseUrl,
        productShareBaseUrl: String = platformSettings.value.productShareBaseUrl,
        deliveryBaseFeeCentavos: Long = platformSettings.value.deliveryBaseFeeCentavos,
        deliveryPerKmFeeCentavos: Long = platformSettings.value.deliveryPerKmFeeCentavos,
        defaultLaborCentavos: Long = platformSettings.value.defaultLaborCentavos,
        defaultInstallationCentavos: Long = platformSettings.value.defaultInstallationCentavos,
        affiliateFlatCommissionCentavos: Long = platformSettings.value.affiliateFlatCommissionCentavos,
        notificationBeepEnabled: Boolean = platformSettings.value.notificationBeepEnabled,
        notificationBeepPreset: String = platformSettings.value.notificationBeepPreset,
        notificationBeepFreqHz: Long = platformSettings.value.notificationBeepFreqHz,
        notificationBeepDurationMs: Long = platformSettings.value.notificationBeepDurationMs,
        notificationBeepRepeat: Long = 1L,
        notificationBeepVolume: Long = platformSettings.value.notificationBeepVolume
    ) {
        launchMutation("Platform & notification beep settings saved.") {
            repository.adminSavePlatformSettings(
                commissionRatePercent = commissionRatePercent,
                paymentMethods = paymentMethods,
                requireCustomerQuotationApproval = requireApproval,
                gcashMerchantName = gcashName,
                gcashMerchantNumber = gcashNumber,
                facebookPageUrl = facebookPageUrl,
                adminName = currentUserName,
                affiliateRepairPercent = affiliateRepairPercent,
                affiliateProductPercent = affiliateProductPercent,
                affiliateAppBonusCentavos = affiliateAppBonusCentavos,
                appInviteBaseUrl = appInviteBaseUrl,
                productShareBaseUrl = productShareBaseUrl,
                deliveryBaseFeeCentavos = deliveryBaseFeeCentavos,
                deliveryPerKmFeeCentavos = deliveryPerKmFeeCentavos,
                defaultLaborCentavos = defaultLaborCentavos,
                defaultInstallationCentavos = defaultInstallationCentavos,
                affiliateFlatCommissionCentavos = affiliateFlatCommissionCentavos,
                notificationBeepEnabled = notificationBeepEnabled,
                notificationBeepPreset = notificationBeepPreset,
                notificationBeepFreqHz = notificationBeepFreqHz,
                notificationBeepDurationMs = notificationBeepDurationMs,
                notificationBeepRepeat = 1L,
                notificationBeepVolume = notificationBeepVolume,
                adsenseEnabled = platformSettings.value.adsenseEnabled,
                adsenseClientId = platformSettings.value.adsenseClientId,
                adsenseSlotId = platformSettings.value.adsenseSlotId
            )
        }
    }

    fun saveManagerOperationalSettings(
        facebookPageUrl: String,
        appInviteBaseUrl: String,
        productShareBaseUrl: String,
        deliveryBaseFeeCentavos: Long,
        deliveryPerKmFeeCentavos: Long,
        defaultLaborCentavos: Long,
        defaultInstallationCentavos: Long = platformSettings.value.defaultInstallationCentavos,
        affiliateFlatCommissionCentavos: Long,
        notificationBeepEnabled: Boolean = platformSettings.value.notificationBeepEnabled,
        notificationBeepPreset: String = platformSettings.value.notificationBeepPreset,
        notificationBeepFreqHz: Long = platformSettings.value.notificationBeepFreqHz,
        notificationBeepDurationMs: Long = platformSettings.value.notificationBeepDurationMs,
        notificationBeepRepeat: Long = 1L,
        notificationBeepVolume: Long = platformSettings.value.notificationBeepVolume
    ) {
        launchMutation("Links, fees & notification beep settings updated.") {
            repository.saveManagerOperationalSettings(
                facebookPageUrl = facebookPageUrl,
                appInviteBaseUrl = appInviteBaseUrl,
                productShareBaseUrl = productShareBaseUrl,
                deliveryBaseFeeCentavos = deliveryBaseFeeCentavos,
                deliveryPerKmFeeCentavos = deliveryPerKmFeeCentavos,
                defaultLaborCentavos = defaultLaborCentavos,
                defaultInstallationCentavos = defaultInstallationCentavos,
                affiliateFlatCommissionCentavos = affiliateFlatCommissionCentavos,
                managerName = activeMessagingName(),
                notificationBeepEnabled = notificationBeepEnabled,
                notificationBeepPreset = notificationBeepPreset,
                notificationBeepFreqHz = notificationBeepFreqHz,
                notificationBeepDurationMs = notificationBeepDurationMs,
                notificationBeepRepeat = 1L,
                notificationBeepVolume = notificationBeepVolume
            )
        }
    }

    fun adminResetEarnings() {
        launchMutation("All earnings ledger, payout, and payment records reset.") {
            repository.adminResetEarnings(currentUserName)
        }
    }

    fun adminResetHistory() {
        launchMutation("Completed and closed job order history cleared.") {
            repository.adminResetHistory(currentUserName)
        }
    }

    fun adminSaveManager(
        email: String,
        displayName: String,
        phone: String,
        notes: String,
        status: ManagerStatus,
        managerType: ManagerType = ManagerType.OPERATIONS
    ) {
        launchMutation("Manager $displayName saved.") {
            repository.adminSaveManager(email, displayName, phone, notes, status, currentUserName, managerType)
        }
    }

    fun adminDeleteManager(manager: ManagerRecord) {
        launchMutation("Manager ${manager.displayName} removed.") {
            repository.adminDeleteManager(manager, currentUserName)
        }
    }

    // --- DEPARTMENTS & PRODUCT MARKETPLACE ACTIONS ---
    fun saveDepartment(
        deptId: String?,
        name: String,
        description: String,
        serviceCategories: List<String>,
        managerEmails: List<String>,
        managerNames: Map<String, String>,
        maxManagers: Long,
        active: Boolean,
        technicianIds: List<String> = emptyList(),
        technicianNames: Map<String, String> = emptyMap(),
        maxTechnicians: Long = 10L,
        serviceAreas: List<String> = emptyList()
    ) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Admin or Co-Admin can create or update Departments.", isError = true)
            return
        }
        val role = if (isCoAdmin.value && !isBootstrapAdmin) UserRole.CO_ADMIN else UserRole.ADMIN
        launchMutation("Department \"$name\" saved.") {
            repository.saveDepartment(
                deptId = deptId,
                name = name,
                description = description,
                serviceCategories = serviceCategories,
                managerEmails = managerEmails,
                managerNames = managerNames,
                maxManagers = maxManagers,
                active = active,
                actorName = activeMessagingName(),
                actorRole = role,
                technicianIds = technicianIds,
                technicianNames = technicianNames,
                maxTechnicians = maxTechnicians,
                serviceAreas = serviceAreas
            )
        }
    }

    fun deleteDepartment(department: Department) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Admin or Co-Admin can delete Departments.", isError = true)
            return
        }
        val role = if (isCoAdmin.value && !isBootstrapAdmin) UserRole.CO_ADMIN else UserRole.ADMIN
        launchMutation("Department \"${department.name}\" deleted.") {
            repository.deleteDepartment(department, activeMessagingName(), role)
        }
    }

    fun saveProduct(
        productId: String?,
        name: String,
        category: String,
        description: String,
        brandModel: String,
        priceCentavos: Long,
        stockCount: Long,
        unitLabel: String,
        imageBase64: String,
        active: Boolean
    ) {
        launchMutation("Product \"$name\" saved to marketplace.") {
            repository.saveProduct(
                productId = productId,
                name = name,
                category = category,
                description = description,
                brandModel = brandModel,
                priceCentavos = priceCentavos,
                stockCount = stockCount,
                unitLabel = unitLabel,
                imageBase64 = imageBase64,
                active = active,
                sellerName = activeMessagingName()
            )
        }
    }

    fun deleteProduct(product: ProductItem) {
        launchMutation("Removed \"${product.name}\" from marketplace.") {
            repository.deleteProduct(product)
        }
    }

    fun placeProductOrder(
        product: ProductItem,
        contactPhone: String,
        deliveryAddress: String,
        cityArea: String,
        quantity: Long,
        paymentMethod: String,
        paymentReference: String,
        notes: String,
        referralCodeInput: String = "",
        distanceKm: Long = 0L,
        discountCentavos: Long = 0L,
        discountReason: String = "",
        onOrdered: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val settings = platformSettings.value
            val effectiveRefCode = referralCodeInput.ifBlank {
                userProfile.value?.referredByCode?.takeIf { it.isNotBlank() } ?: _pendingReferralCode.value
            }
            val res = repository.placeProductOrder(
                product = product,
                customerName = activeMessagingName(),
                contactPhone = contactPhone,
                deliveryAddress = deliveryAddress,
                cityArea = cityArea,
                quantity = quantity,
                paymentMethod = paymentMethod,
                paymentReference = paymentReference,
                notes = notes,
                referralCodeInput = effectiveRefCode,
                affiliateProductPercent = settings.affiliateProductPercent,
                distanceKm = distanceKm,
                deliveryBaseFeeCentavos = settings.deliveryBaseFeeCentavos,
                deliveryPerKmFeeCentavos = settings.deliveryPerKmFeeCentavos,
                discountCentavos = discountCentavos,
                discountReason = discountReason,
                affiliateFlatCommissionCentavos = settings.affiliateFlatCommissionCentavos
            )
            _isBusy.value = false
            res.onSuccess { orderCode ->
                postFeedback("Order $orderCode placed!")
                onOrdered(orderCode)
            }.onFailure { err ->
                postFeedback(err.localizedMessage ?: "Failed to place order.", isError = true)
            }
        }
    }

    fun updateProductOrderStatus(order: ProductOrder, newStatus: ProductOrderStatus, notes: String = "") {
        launchMutation("Order ${order.orderCode} updated to ${newStatus.label}.") {
            repository.updateProductOrderStatus(order, newStatus, notes)
        }
    }

    fun assignTechnicianToProductOrder(order: ProductOrder, technician: TechnicianProfile) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Assigned ${technician.displayName} to deliver ${order.orderCode}.") {
            repository.assignTechnicianToProductOrder(order, technician, activeMessagingName(), role)
        }
    }

    fun technicianUpdateProductDeliveryStatus(
        order: ProductOrder,
        newStatus: ProductOrderStatus,
        deliveryNotes: String = ""
    ) {
        val msg = when (newStatus) {
            ProductOrderStatus.SHIPPED -> "Customer notified: Order ${order.orderCode} is On the Way."
            ProductOrderStatus.NEAR_LOCATION -> "Customer notified: Order ${order.orderCode} is Near Location."
            ProductOrderStatus.ARRIVED -> "Customer notified: Order ${order.orderCode} has Arrived."
            ProductOrderStatus.DELIVERED -> "Order ${order.orderCode} delivered and moved to history!"
            else -> "Order ${order.orderCode} updated to ${newStatus.label}."
        }
        launchMutation(msg) {
            repository.technicianUpdateProductDeliveryStatus(order, newStatus, deliveryNotes)
        }
    }

    fun submitDeliveryTechnicianReview(order: ProductOrder, rating: Int, comment: String) {
        val tech = approvedTechnicians.value.firstOrNull { it.techId == order.assignedTechnicianId }
        launchMutation("Thank you! Your delivery rating has been saved.") {
            repository.submitDeliveryTechnicianReview(order, tech, rating, comment)
        }
    }

    fun setPendingReferralCode(codeInput: String, isSignIn: Boolean = false) {
        val normalized = AffiliateCodeHelper.extractCodeFromInput(codeInput)
        if (normalized.length < 4) return
        _pendingReferralCode.value = normalized
        viewModelScope.launch {
            repository.recordAffiliateVisitOrSignIn(normalized, isSignIn = isSignIn)
        }
    }

    fun recordAffiliateLinkClick(codeInput: String) {
        val normalized = AffiliateCodeHelper.extractCodeFromInput(codeInput)
        if (normalized.length < 4) return
        viewModelScope.launch {
            repository.recordAffiliateVisitOrSignIn(normalized, isSignIn = false)
        }
    }

    fun redeemAppDownloadReferral(referralCodeInput: String) {
        val settings = platformSettings.value
        val bonus = settings.affiliateFlatCommissionCentavos.takeIf { it > 0L } ?: settings.affiliateAppBonusCentavos
        launchMutation("Referral code redeemed! ₱50 affiliate credit recorded.") {
            repository.redeemAppDownloadReferral(
                referralCodeInput = referralCodeInput,
                referredName = activeMessagingName(),
                bonusCentavos = bonus
            )
        }
    }

    fun requestAffiliatePayout(method: String, accountDetails: String) {
        launchMutation("Affiliate payout request sent! Managers have been notified.") {
            repository.requestAffiliatePayout(
                affiliateCode = myAffiliateCode.value,
                affiliateName = activeMessagingName(),
                affiliateRole = activeMessagingRole(),
                referrals = myAffiliateReferrals.value,
                method = method,
                accountDetails = accountDetails
            )
        }
    }

    fun processAffiliatePayout(
        request: AffiliatePayoutRequest,
        newStatus: PayoutStatus,
        reference: String,
        notes: String
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Affiliate payout ${request.affiliateCode} updated to ${newStatus.label}.") {
            repository.processAffiliatePayout(
                request = request,
                newStatus = newStatus,
                reference = reference,
                notes = notes,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun saveFcmToken(token: String) {
        if (token.isBlank()) return
        viewModelScope.launch {
            repository.saveFcmToken(token, activeMessagingRole())
        }
    }

    fun adminUpdateAffiliateReferralStatus(referral: AffiliateReferral, newStatus: AffiliateReferralStatus) {
        launchMutation("Affiliate commission marked ${newStatus.label}.") {
            repository.adminUpdateAffiliateReferralStatus(referral, newStatus, currentUserName)
        }
    }

    fun adminSaveCoAdmin(
        email: String,
        displayName: String,
        notes: String,
        status: ManagerStatus
    ) {
        if (!isPrimaryAdmin) {
            postFeedback("Only the Primary Administrator (a27glenn@gmail.com) can manage Co-Admins.", isError = true)
            return
        }
        launchMutation("Co-Admin $displayName saved.") {
            repository.adminSaveCoAdmin(email, displayName, notes, status, currentUserName)
        }
    }

    fun adminDeleteCoAdmin(coAdmin: CoAdminRecord) {
        if (!isPrimaryAdmin) {
            postFeedback("Only the Primary Administrator (a27glenn@gmail.com) can remove Co-Admins.", isError = true)
            return
        }
        launchMutation("Co-Admin ${coAdmin.displayName} removed.") {
            repository.adminDeleteCoAdmin(coAdmin, currentUserName)
        }
    }

    // --- CROSS-ROLE MESSAGING ACTIONS ---
    fun activeMessagingRole(): UserRole = when (_workspaceMode.value) {
        WorkspaceMode.ADMIN -> if (isCoAdmin.value && !isPrimaryAdmin) UserRole.CO_ADMIN else UserRole.ADMIN
        WorkspaceMode.MANAGER, WorkspaceMode.PARTNER_MANAGER -> UserRole.MANAGER
        WorkspaceMode.TECHNICIAN -> UserRole.TECHNICIAN
        WorkspaceMode.CUSTOMER, WorkspaceMode.PARTNER_COLLECTOR -> UserRole.CUSTOMER
    }

    fun activeMessagingName(): String =
        userProfile.value?.displayName?.ifBlank { currentUserName } ?: currentUserName

    fun openSupportConversation() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.startOrGetSupportConversation(
                myName = activeMessagingName(),
                myRole = activeMessagingRole()
            )
            _isBusy.value = false
            res.onSuccess { convId ->
                _selectedConversationId.value = convId
            }.onFailure { err ->
                postFeedback(err.localizedMessage ?: "Unable to start support chat.", isError = true)
            }
        }
    }

    fun openDirectConversation(
        targetUid: String,
        targetName: String,
        targetRole: UserRole,
        subject: String = "",
        relatedJobId: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.startOrGetDirectConversation(
                targetUid = targetUid,
                targetName = targetName,
                targetRole = targetRole,
                myName = activeMessagingName(),
                myRole = activeMessagingRole(),
                subject = subject,
                relatedJobId = relatedJobId
            )
            _isBusy.value = false
            res.onSuccess { convId ->
                _selectedConversationId.value = convId
            }.onFailure { err ->
                postFeedback(err.localizedMessage ?: "Unable to open conversation.", isError = true)
            }
        }
    }

    fun sendDirectMessage(
        conversation: DirectConversation,
        text: String,
        attachmentBase64: String = ""
    ) {
        launchMutation(null) {
            repository.sendDirectMessage(
                conversation = conversation,
                senderName = activeMessagingName(),
                senderRole = activeMessagingRole(),
                text = text,
                attachmentBase64 = attachmentBase64
            )
        }
    }

    fun markConversationRead(conversation: DirectConversation) {
        viewModelScope.launch {
            repository.markConversationRead(conversation, isPrivilegedMonitor.value)
        }
    }

    fun adminSaveRepairCategory(
        categoryId: String?,
        name: String,
        description: String,
        serviceType: ServiceType,
        active: Boolean,
        sortOrder: Long
    ) {
        launchMutation("Category \"$name\" saved.") {
            repository.adminSaveRepairCategory(
                categoryId = categoryId,
                name = name,
                description = description,
                serviceType = serviceType,
                active = active,
                sortOrder = sortOrder,
                adminName = currentUserName
            )
        }
    }

    fun adminDeleteRepairCategory(category: RepairCategoryItem) {
        launchMutation("Removed \"${category.name}\".") {
            repository.adminDeleteRepairCategory(category, currentUserName)
        }
    }

    fun adminResetStandardCategories() {
        launchMutation("Restored the 8 standard WiFast service categories.") {
            repository.adminResetStandardCategories(currentUserName)
        }
    }

    fun filterJobsByPeriod(period: ReportPeriod, jobs: List<RepairJob>): List<RepairJob> {
        if (period == ReportPeriod.ALL_TIME) return jobs
        val cal = Calendar.getInstance()
        val nowMillis = cal.timeInMillis
        val cutoffMillis = when (period) {
            ReportPeriod.DAILY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.timeInMillis
            }
            ReportPeriod.WEEKLY -> nowMillis - 7L * 24 * 60 * 60 * 1000
            ReportPeriod.MONTHLY -> nowMillis - 30L * 24 * 60 * 60 * 1000
            ReportPeriod.YEARLY -> {
                cal.set(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.timeInMillis
            }
            ReportPeriod.ALL_TIME -> 0L
        }
        return jobs.filter { (it.createdAt?.toDate()?.time ?: nowMillis) >= cutoffMillis }
    }

    fun buildRevenueSummary(period: RevenuePeriod): RevenueSummary =
        RevenueAnalyticsHelper.buildSummary(
            jobs = allJobs.value,
            orders = allProductOrders.value,
            period = period
        )

    fun exportCsvReport(period: ReportPeriod): String {
        val filteredJobs = filterJobsByPeriod(period, allJobs.value)
        val filteredIds = filteredJobs.map { it.id }.toSet()
        val filteredLedger = allCommissionLedger.value.filter { it.jobId in filteredIds }
        return CsvReportGenerator.generateRepairsAndCommissionCsv(filteredJobs, filteredLedger)
    }

    fun managerMarkJobCompleted(job: RepairJob, notes: String = "") {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Job ${job.jobCode} marked COMPLETED.") {
            repository.managerMarkJobCompleted(
                job = job,
                actorName = activeMessagingName(),
                actorRole = role,
                notes = notes
            )
        }
    }

    fun managerCreateCustomerRepairJob(
        customer: UserProfile,
        category: String,
        deviceModel: String,
        problemDescription: String,
        cityArea: String,
        fullAddress: String,
        contactPhone: String,
        preferredSchedule: String,
        preferredDateMillis: Long = 0L,
        departmentId: String = "",
        onCreated: (String) -> Unit = {}
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        val resolvedDeptId = departmentId.ifBlank {
            departments.value.firstOrNull { dept ->
                dept.active && dept.serviceCategories.any { it.equals(category, ignoreCase = true) }
            }?.id ?: ""
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.managerCreateCustomerRepairJob(
                customer = customer,
                category = category,
                deviceModel = deviceModel,
                problemDescription = problemDescription,
                cityArea = cityArea,
                fullAddress = fullAddress,
                contactPhone = contactPhone,
                preferredSchedule = preferredSchedule,
                preferredDateMillis = preferredDateMillis,
                commissionRatePercent = platformSettings.value.commissionRatePercent,
                departmentId = resolvedDeptId,
                actorName = activeMessagingName(),
                actorRole = role
            )
            _isBusy.value = false
            res.onSuccess { jobCode ->
                postFeedback("Created repair order $jobCode for ${customer.displayName.ifBlank { customer.accountNumber }}.")
                onCreated(jobCode)
            }.onFailure { err ->
                postFeedback(err.localizedMessage ?: "Failed to create customer repair order.", isError = true)
            }
        }
    }

    fun updateJobScheduleAndRemarksForActiveRole(
        job: RepairJob,
        scheduleStatus: JobScheduleStatus,
        preferredDateMillis: Long,
        preferredSchedule: String,
        rescheduledByCustomer: Boolean,
        remarks: String
    ) {
        val uid = currentUserId
        if (job.technicianId == uid && _workspaceMode.value == WorkspaceMode.TECHNICIAN) {
            technicianUpdateScheduleAndRemarks(job, scheduleStatus, preferredDateMillis, preferredSchedule, rescheduledByCustomer, remarks)
            return
        }
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Schedule & delay remarks updated for ${job.jobCode}.") {
            repository.managerUpdateScheduleAndRemarks(
                job = job,
                scheduleStatus = scheduleStatus,
                preferredDateMillis = preferredDateMillis,
                preferredSchedule = preferredSchedule,
                rescheduledByCustomer = rescheduledByCustomer,
                remarks = remarks,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun saveMarketplaceBanner(
        bannerId: String?,
        title: String,
        subtitle: String,
        badgeText: String,
        imageBase64: String,
        linkUrl: String,
        sortOrder: Long,
        active: Boolean
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Marketplace banner \"$title\" saved.") {
            repository.saveMarketplaceBanner(
                bannerId = bannerId,
                title = title,
                subtitle = subtitle,
                badgeText = badgeText,
                imageBase64 = imageBase64,
                linkUrl = linkUrl,
                sortOrder = sortOrder,
                active = active,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun deleteMarketplaceBanner(banner: MarketplaceBanner) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Deleted banner \"${banner.title}\".") {
            repository.deleteMarketplaceBanner(banner, activeMessagingName(), role)
        }
    }

    fun submitProductReview(productId: String, orderId: String, rating: Int, comment: String) {
        launchMutation("Product review published!") {
            repository.submitProductReview(
                productId = productId,
                orderId = orderId,
                customerName = activeMessagingName(),
                rating = rating,
                comment = comment
            )
        }
    }

    fun saveBranch(
        existingBranchId: String = "",
        name: String,
        cityArea: String,
        coverageAreas: List<String>,
        address: String,
        phone: String,
        active: Boolean,
        partnerManagerEmails: List<String> = emptyList()
    ) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Admin or Co-Admin can create or update Branches & Area Coverage.", isError = true)
            return
        }
        val role = if (isCoAdmin.value && !isBootstrapAdmin) UserRole.CO_ADMIN else UserRole.ADMIN
        launchMutation("Branch \"$name\" saved.") {
            repository.saveBranch(
                existingBranchId = existingBranchId,
                name = name,
                cityArea = cityArea,
                coverageAreas = coverageAreas,
                address = address,
                phone = phone,
                active = active,
                actorName = activeMessagingName(),
                actorRole = role,
                partnerManagerEmails = partnerManagerEmails
            )
        }
    }

    fun deleteBranch(branch: Branch) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Admin or Co-Admin can delete Branches.", isError = true)
            return
        }
        val role = if (isCoAdmin.value && !isBootstrapAdmin) UserRole.CO_ADMIN else UserRole.ADMIN
        launchMutation("Deleted branch \"${branch.name}\".") {
            repository.deleteBranch(branch.id, role)
        }
    }

    fun applyForPisoWifiPartner(
        cityArea: String,
        machineCount: Long,
        machineSerials: List<String>,
        requestedSharePercent: Double,
        machineCostCentavos: Long,
        acceptAgreement: Boolean
    ) {
        launchMutation("PisoWiFi Partner application submitted for review!") {
            repository.applyForPisoWifiPartner(
                customerName = activeMessagingName(),
                cityArea = cityArea,
                machineCount = machineCount,
                machineSerials = machineSerials,
                requestedSharePercent = requestedSharePercent,
                machineCostCentavos = machineCostCentavos,
                acceptAgreement = acceptAgreement,
                partnerDepartments = partnerDepartments.value,
                branches = branches.value,
                partnerManagers = allManagers.value.filter { it.isPartnerManager }
            )
        }
    }

    fun acceptPartnerAgreement(partnerId: String) {
        launchMutation("Partner agreement accepted.") {
            repository.acceptPartnerAgreement(partnerId)
        }
    }

    fun registerPartnerMachineQr(partner: PisoWifiPartner, machineSerial: String, qrPayload: String) {
        launchMutation("Registered maintenance QR for $machineSerial.") {
            repository.registerPartnerMachineQr(partner, machineSerial, qrPayload)
        }
    }

    fun updatePartnerStatus(partnerId: String, newStatus: String) {
        launchMutation("Partner status updated to $newStatus.") {
            repository.updatePartnerStatus(partnerId, newStatus)
        }
    }

    // --- PISOWIFI PARTNER MANAGER ACTIONS ---
    fun savePartnerDepartment(
        deptId: String,
        name: String,
        description: String,
        managerEmails: List<String>,
        active: Boolean,
        coverageAreas: List<String> = emptyList(),
        branchId: String = "",
        branchName: String = ""
    ) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Admin or Co-Admin can create or modify Partner Departments & Area Coverage.", isError = true)
            return
        }
        val role = if (isCoAdmin.value && !isBootstrapAdmin) UserRole.CO_ADMIN else UserRole.ADMIN
        launchMutation("Partner department \"$name\" saved.") {
            repository.savePartnerDepartment(
                deptId = deptId,
                name = name,
                description = description,
                managerEmails = managerEmails,
                active = active,
                actorName = activeMessagingName(),
                actorRole = role,
                coverageAreas = coverageAreas,
                branchId = branchId,
                branchName = branchName
            )
        }
    }

    fun adminSegregatePisoWifiPartner(
        partner: PisoWifiPartner,
        assignedManagerEmail: String,
        assignedManagerName: String,
        branchId: String,
        branchName: String,
        departmentId: String,
        cityArea: String
    ) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Admin or Co-Admin can segregate PisoWiFi Partners.", isError = true)
            return
        }
        val role = if (isCoAdmin.value && !isBootstrapAdmin) UserRole.CO_ADMIN else UserRole.ADMIN
        val mgrUid = allManagers.value.firstOrNull { it.email.equals(assignedManagerEmail.trim(), ignoreCase = true) }?.uid.orEmpty()
        launchMutation("Segregated ${partner.partnerCode} to ${assignedManagerName.ifBlank { assignedManagerEmail.ifBlank { "Unassigned" } }} (${branchName.ifBlank { cityArea }}).") {
            repository.adminSegregatePisoWifiPartner(
                partner = partner,
                assignedManagerEmail = assignedManagerEmail,
                assignedManagerName = assignedManagerName,
                assignedManagerUid = mgrUid,
                branchId = branchId,
                branchName = branchName,
                departmentId = departmentId,
                cityArea = cityArea,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun grantOrCreatePisoWifiPartner(
        ownerUid: String,
        ownerName: String,
        ownerEmail: String,
        cityArea: String,
        departmentId: String,
        machineCount: Long,
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        notes: String,
        branchId: String = "",
        branchName: String = "",
        assignedManagerEmail: String = "",
        assignedManagerName: String = ""
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        val resolvedMgrEmail = if (isAdmin.value) assignedManagerEmail else currentUserEmail.trim().lowercase()
        val resolvedMgrName = if (isAdmin.value) assignedManagerName else activeMessagingName()
        launchMutation("PisoWiFi Partner \"$ownerName\" saved.") {
            repository.grantOrCreatePisoWifiPartner(
                ownerUid = ownerUid,
                ownerName = ownerName,
                ownerEmail = ownerEmail,
                cityArea = cityArea,
                departmentId = departmentId,
                machineCount = machineCount,
                sharePercent = sharePercent,
                baseServiceFeeCentavos = baseServiceFeeCentavos,
                paymentCycle = paymentCycle,
                highRiskThresholdCentavos = highRiskThresholdCentavos,
                payoutMilestoneCentavos = payoutMilestoneCentavos,
                minRatingForAutoPayout = minRatingForAutoPayout,
                notes = notes,
                actorName = activeMessagingName(),
                actorRole = role,
                branchId = branchId,
                branchName = branchName,
                assignedManagerEmail = resolvedMgrEmail,
                assignedManagerName = resolvedMgrName
            )
        }
    }

    fun recordPartnerSale(
        partner: PisoWifiPartner,
        amountCentavos: Long,
        description: String,
        activeUsersCount: Long,
        billsCentavos: Long = 0L,
        sharePercentOverride: Double? = null,
        logDateMillis: Long = System.currentTimeMillis()
    ) {
        launchMutation("Recorded dated sales & share log for ${partner.partnerCode}.") {
            repository.recordPartnerSaleAndCheckRisk(
                partner = partner,
                amountCentavos = amountCentavos,
                description = description,
                activeUsersCount = activeUsersCount,
                billsCentavos = billsCentavos,
                sharePercentOverride = sharePercentOverride,
                logDateMillis = logDateMillis,
                actorName = activeMessagingName()
            )
        }
    }

    fun updatePartnerFinancialConfig(
        partner: PisoWifiPartner,
        sharePercent: Double,
        baseServiceFeeCentavos: Long,
        paymentCycle: String,
        highRiskThresholdCentavos: Long,
        payoutMilestoneCentavos: Long,
        minRatingForAutoPayout: Double,
        status: String,
        departmentId: String,
        effectiveDateMillis: Long = System.currentTimeMillis()
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Updated partner terms for ${partner.partnerCode}.") {
            repository.updatePartnerFinancialConfig(
                partner = partner,
                sharePercent = sharePercent,
                baseServiceFeeCentavos = baseServiceFeeCentavos,
                paymentCycle = paymentCycle,
                highRiskThresholdCentavos = highRiskThresholdCentavos,
                payoutMilestoneCentavos = payoutMilestoneCentavos,
                minRatingForAutoPayout = minRatingForAutoPayout,
                status = status,
                departmentId = departmentId,
                effectiveDateMillis = effectiveDateMillis,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun processPartnerPayout(
        partner: PisoWifiPartner,
        amountCentavos: Long,
        method: String,
        referenceNumber: String,
        notes: String,
        paidAtMillis: Long = System.currentTimeMillis(),
        grossSalesCentavos: Long = 0L
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Dated payout sent for ${partner.partnerCode}.") {
            repository.processPartnerPayout(
                partner = partner,
                amountCentavos = amountCentavos,
                method = method,
                referenceNumber = referenceNumber,
                notes = notes,
                paidAtMillis = paidAtMillis,
                actorName = activeMessagingName(),
                actorRole = role,
                grossSalesCentavos = grossSalesCentavos
            )
        }
    }

    fun savePartnerCollector(
        collectorEmail: String,
        displayName: String,
        phone: String,
        slotNumber: Int,
        departmentId: String,
        status: String = "ACTIVE",
        notes: String = "",
        managerEmailOverride: String = ""
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        val mgrEmail = managerEmailOverride.ifBlank { currentUserEmail }.trim().lowercase()
        val forManager = partnerCollectors.value.filter { it.managerEmail.equals(mgrEmail, ignoreCase = true) }
        val cleanColEmail = collectorEmail.trim().lowercase()
        val colId = RepairCategories.normalizeEmailId(cleanColEmail)
        val existing = forManager.firstOrNull {
            it.id == colId || it.resolvedEmail.equals(cleanColEmail, ignoreCase = true)
        }
        val effectiveStatus = PisoWifiPartnerHelper.resolveCollectorSaveStatus(
            requestedStatus = status,
            isAdmin = isAdmin.value,
            existingStatus = existing?.status.orEmpty()
        )
        val successMsg = if (effectiveStatus == "PENDING") {
            "Submitted collector hire for $displayName (awaiting Admin approval)."
        } else {
            "Saved dedicated collector $displayName (Slot $slotNumber)."
        }
        launchMutation(successMsg) {
            repository.savePartnerCollector(
                collectorEmail = collectorEmail,
                displayName = displayName,
                phone = phone,
                managerEmail = mgrEmail,
                slotNumber = slotNumber,
                departmentId = departmentId,
                status = effectiveStatus,
                notes = notes,
                existingCollectorsForManager = forManager,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun adminReviewPartnerCollector(collector: PartnerCollector, newStatus: String) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback(
                message = "Only Admin or Co-Admin can approve or reject Partner Collectors.",
                isError = true
            )
            return
        }
        val role = if (isCoAdmin.value && !isBootstrapAdmin) UserRole.CO_ADMIN else UserRole.ADMIN
        val target = newStatus.trim().uppercase()
        val label = collector.displayName.ifBlank { collector.resolvedEmail }
        launchMutation("Collector $label updated to $target.") {
            repository.adminReviewPartnerCollector(
                collector = collector,
                newStatus = target,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun deletePartnerCollector(collector: PartnerCollector) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Removed collector ${collector.displayName.ifBlank { collector.resolvedEmail }}.") {
            repository.deletePartnerCollector(
                collector = collector,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun schedulePartnerCollection(
        partner: PisoWifiPartner,
        collector: PartnerCollector,
        scheduledDateMillis: Long,
        notes: String = ""
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        launchMutation("Scheduled coin collection for ${partner.partnerCode}.") {
            repository.schedulePartnerCollection(
                partner = partner,
                collector = collector,
                scheduledDateMillis = scheduledDateMillis,
                notes = notes,
                managerEmail = currentUserEmail.trim().lowercase(),
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    fun submitCollectorCollectionReport(
        partner: PisoWifiPartner,
        scheduleRecord: PartnerCollectionRecord?,
        scheduledDateMillis: Long,
        collectedDateMillis: Long,
        grossSalesCentavos: Long,
        billsCentavos: Long,
        sharePercentOverride: Double? = null,
        notes: String = ""
    ) {
        launchMutation("Collection report submitted & added to history for ${partner.partnerCode}.") {
            repository.submitCollectorCollectionReport(
                partner = partner,
                scheduleRecord = scheduleRecord,
                scheduledDateMillis = scheduledDateMillis,
                collectedDateMillis = collectedDateMillis,
                grossSalesCentavos = grossSalesCentavos,
                billsCentavos = billsCentavos,
                sharePercentOverride = sharePercentOverride,
                notes = notes,
                collectorRecord = myCollectorRecord.value,
                collectorName = activeMessagingName(),
                collectorEmail = currentUserEmail
            )
        }
    }

    fun resetCustomerPartnerHistory(partnerId: String) {
        launchMutation("Customer partner history has been reset.") {
            repository.resetCustomerPartnerHistory(partnerId)
        }
    }

    fun resetManagerPartnerHistory(
        partners: List<PisoWifiPartner>,
        resetCounters: Boolean
    ) {
        val role = if (isAdmin.value) UserRole.ADMIN else UserRole.MANAGER
        val label = if (resetCounters) "Partner history & totals reset." else "Partner history entries cleared."
        launchMutation(label) {
            repository.resetManagerPartnerHistory(
                partners = partners,
                salesLogs = allPartnerSalesLogs.value,
                payouts = allPartnerPayouts.value,
                collections = allPartnerCollections.value,
                resetCounters = resetCounters,
                actorName = activeMessagingName(),
                actorRole = role
            )
        }
    }

    private val visitorSessionId: String =
        "vis_and_${currentUserId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)}_${System.currentTimeMillis()}"
    private val visitorSessionStartedAtMillis: Long = System.currentTimeMillis()
    private var lastVisitorSurface: String = "CUSTOMER_WORKSPACE"
    private var lastVisitorTab: String = ""
    private var lastVisitorLang: String = "en"

    private fun resolveAuthorizedVisitorRole(): String = when {
        isPrimaryAdmin -> "ADMIN"
        isAdmin.value -> if (isCoAdmin.value) "CO_ADMIN" else "ADMIN"
        (_workspaceMode.value == WorkspaceMode.MANAGER || _workspaceMode.value == WorkspaceMode.PARTNER_MANAGER) &&
            (isManager.value || isPartnerManager.value) -> "MANAGER"
        _workspaceMode.value == WorkspaceMode.PARTNER_COLLECTOR && isPartnerCollector.value -> "PARTNER_COLLECTOR"
        _workspaceMode.value == WorkspaceMode.TECHNICIAN -> "TECHNICIAN"
        isManager.value || isPartnerManager.value -> "MANAGER"
        isPartnerCollector.value -> "PARTNER_COLLECTOR"
        else -> "CUSTOMER"
    }

    fun updateVisitorPresence(
        surface: String,
        activeTab: String = "",
        status: String = "ONLINE",
        language: String = "en"
    ) {
        if (currentUserId.isBlank()) return
        lastVisitorSurface = surface.ifBlank { lastVisitorSurface }
        lastVisitorTab = activeTab
        lastVisitorLang = language.ifBlank { lastVisitorLang }
        val profile = userProfile.value
        val displayName = profile?.displayName?.ifBlank { currentUserName } ?: currentUserName.ifBlank { "WiFast User" }
        val city = profile?.city?.ifBlank { "" }.orEmpty()
        val role = resolveAuthorizedVisitorRole()
        viewModelScope.launch {
            repository.upsertVisitorSession(
                sessionId = visitorSessionId,
                visitorName = displayName,
                visitorRole = role,
                surface = lastVisitorSurface,
                activeTab = lastVisitorTab,
                cityArea = city,
                language = lastVisitorLang,
                status = status,
                deviceSummary = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim().ifBlank { "Android App" },
                startedAtMillis = visitorSessionStartedAtMillis
            )
        }
    }

    fun markVisitorOffline() {
        updateVisitorPresence(
            surface = lastVisitorSurface,
            activeTab = lastVisitorTab,
            status = "OFFLINE",
            language = lastVisitorLang
        )
    }

    fun adminClearOfflineVisitors() {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Administrators can clear visitor logs.", isError = true)
            return
        }
        launchMutation("Cleared disconnected visitor sessions.") {
            repository.clearOfflineVisitorSessions(visitorSessions.value)
        }
    }

    fun adminSaveAdSenseConfig(
        adsenseEnabled: Boolean,
        adsenseClientId: String,
        adsenseSlotId: String
    ) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Administrators can manage Google AdSense.", isError = true)
            return
        }
        val msg = if (adsenseEnabled) "Google AdSense enabled & shown on WiFast Web Hub." else "Google AdSense removed from WiFast Web Hub."
        launchMutation(msg) {
            repository.adminSaveAdSenseConfig(
                adsenseEnabled = adsenseEnabled,
                adsenseClientId = adsenseClientId,
                adsenseSlotId = adsenseSlotId,
                adminName = currentUserName
            )
        }
    }

    fun adminSendAnnouncement(
        title: String,
        message: String,
        targetRoles: List<String> = listOf("CUSTOMER", "TECHNICIAN", "MANAGER")
    ) {
        if (!isAdmin.value) {
            _feedback.value = ActionFeedback("Only Administrators can send broadcast announcements.", isError = true)
            return
        }
        launchMutation("Announcement sent live to selected workspaces (5s pop-up).") {
            repository.adminSendAnnouncement(
                title = title,
                message = message,
                targetRoles = targetRoles,
                adminName = currentUserName
            ).map { }
        }
    }

    fun adminDeleteAnnouncement(announcementId: String) {
        if (!isAdmin.value) return
        launchMutation("Announcement removed.") {
            repository.adminDeleteAnnouncement(announcementId)
        }
    }

    private companion object {
        const val TAG = "MarketplaceVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
