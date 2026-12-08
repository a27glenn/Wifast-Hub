package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HomeRepairService
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SupervisedUserCircle
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import com.example.auth.SignInRolePreferences
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.MarketplaceRepository
import com.example.model.AffiliateCodeHelper
import com.example.model.Announcement
import com.example.model.AnnouncementHelper
import com.example.model.UserRole
import com.example.notifications.NotifiedEventStore
import com.example.notifications.NotificationHelper
import com.example.notifications.SoundAlertPlayer
import com.example.ui.admin.AdminWorkspace
import com.example.ui.ai.WiFastAiAssistantDialog
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.PostSignInRolePickerScreen
import com.example.ui.collector.PartnerCollectorWorkspace
import com.example.ui.components.PermissionPreferences
import com.example.ui.components.PermissionsOnboardingDialog
import com.example.ui.customer.CustomerWorkspace
import com.example.ui.customer.FaqScreen
import com.example.ui.job.JobDetailScreen
import com.example.ui.manager.ManagerWorkspace
import com.example.ui.manager.PisoWifiPartnerManagerWorkspace
import com.example.ui.notifications.NotificationsScreen
import com.example.ui.technician.TechnicianWorkspace
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemePreferences
import com.example.ui.theme.WiFastTheme
import com.example.util.AppTranslations
import com.example.util.HeaderLanguageSwitcher
import com.example.util.LanguagePreferences
import com.example.util.LocalAppLanguage
import com.example.util.LocalAppStrings
import com.example.util.configureAppCheck
import com.example.viewmodel.MarketplaceViewModel
import com.example.viewmodel.WorkspaceMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var deepLinkRefState = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        NotificationHelper.ensureChannels(applicationContext)
        deepLinkRefState.value = extractDeepLinkRefCode(intent)
        setContent {
            val themeMode by remember(this) { ThemePreferences.observeThemeMode(this) }
                .collectAsStateWithLifecycle()
            val useDarkTheme = when (themeMode) {
                ThemeMode.AUTO -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            val appLanguage by remember(this) { LanguagePreferences.observeLanguage(this) }
                .collectAsStateWithLifecycle()
            val appStrings = remember(appLanguage) { AppTranslations.forLanguage(appLanguage) }
            WiFastTheme(darkTheme = useDarkTheme) {
                CompositionLocalProvider(
                    LocalAppLanguage provides appLanguage,
                    LocalAppStrings provides appStrings
                ) {
                    WiFastAppRoot(deepLinkRefCode = deepLinkRefState.value)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val extracted = extractDeepLinkRefCode(intent)
        if (extracted.isNotBlank()) {
            deepLinkRefState.value = extracted
        }
    }

    private fun extractDeepLinkRefCode(intent: Intent?): String {
        val data = intent?.data ?: return ""
        val queryRef = runCatching { data.getQueryParameter("ref") }.getOrNull()
        return AffiliateCodeHelper.extractCodeFromInput(queryRef ?: data.toString())
    }
}

@Composable
private fun WiFastAppRoot(deepLinkRefCode: String = "") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {},
            onUnauthenticated = {},
            scope = scope
        )
    }

    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var preferredRole by remember { mutableStateOf(SignInRolePreferences.getPreferredRole(context)) }
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { chosenRole -> preferredRole = chosenRole })
    } else {
        key(user.uid) {
            val appContext = context.applicationContext
            val isBootstrapAdmin =
                user.email?.equals("a27glenn@gmail.com", ignoreCase = true) == true &&
                    user.isEmailVerified
            val fallbackName = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                ?: user.phoneNumber?.takeIf { it.isNotBlank() }
                ?: "WiFast Customer"
            val pendingReg = remember(user.uid) { SignInRolePreferences.getPendingRegistration(appContext) }
            val needsRolePick = remember(user.uid) { SignInRolePreferences.needsPostSignInRolePick(appContext) }

            val viewModel: MarketplaceViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        MarketplaceViewModel(
                            repository = MarketplaceRepository(appContext),
                            currentUserId = user.uid,
                            currentUserEmail = user.email ?: "",
                            currentUserName = fallbackName,
                            currentAvatarUrl = user.photoUrl?.toString() ?: "",
                            isBootstrapAdmin = isBootstrapAdmin,
                            preferredSignInRole = preferredRole,
                            initialNeedsRoleSelection = needsRolePick,
                            pendingRegistration = pendingReg,
                            onRoleSelectionCompleted = {
                                SignInRolePreferences.setNeedsPostSignInRolePick(appContext, false)
                            },
                            onRegistrationSynced = {
                                SignInRolePreferences.clearPendingRegistration(appContext)
                            }
                        )
                    }
                }
            )

            LaunchedEffect(user.uid) {
                runCatching {
                    FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                        if (!token.isNullOrBlank()) {
                            viewModel.saveFcmToken(token)
                        }
                    }
                }
            }

            LaunchedEffect(user.uid, deepLinkRefCode) {
                if (deepLinkRefCode.isNotBlank()) {
                    viewModel.setPendingReferralCode(deepLinkRefCode, isSignIn = true)
                }
            }

            val needsRoleSelection by viewModel.needsRoleSelection.collectAsStateWithLifecycle()
            val rolePickerError by viewModel.rolePickerError.collectAsStateWithLifecycle()
            val isCoAdmin by viewModel.isCoAdmin.collectAsStateWithLifecycle()
            val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
            val isManager by viewModel.isManager.collectAsStateWithLifecycle()
            val isPartnerManager by viewModel.isPartnerManager.collectAsStateWithLifecycle()
            val isPartnerCollector by viewModel.isPartnerCollector.collectAsStateWithLifecycle()
            val myManagerRecord by viewModel.myManagerRecord.collectAsStateWithLifecycle()
            val myCollectorRecord by viewModel.myCollectorRecord.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

            var hasEnteredWorkspace by rememberSaveable(user.uid) { mutableStateOf(!needsRoleSelection) }
            LaunchedEffect(needsRoleSelection) {
                if (!needsRoleSelection) {
                    hasEnteredWorkspace = true
                }
            }

            if (hasEnteredWorkspace || !needsRoleSelection) {
                WiFastMainShell(
                    viewModel = viewModel,
                    onSignOut = {
                        viewModel.markVisitorOffline()
                        SignInRolePreferences.setNeedsPostSignInRolePick(appContext, false)
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope
                        )
                    }
                )
            } else {
                Box(modifier = Modifier.fillMaxSize())
            }

            if (needsRoleSelection) {
                Dialog(
                    onDismissRequest = {
                        if (hasEnteredWorkspace) {
                            viewModel.dismissRolePicker()
                        }
                    },
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnBackPress = hasEnteredWorkspace,
                        dismissOnClickOutside = hasEnteredWorkspace
                    )
                ) {
                    PostSignInRolePickerScreen(
                        userName = fallbackName,
                        userEmail = user.email ?: "",
                        isPrimaryAdmin = viewModel.isPrimaryAdmin,
                        isCoAdmin = isCoAdmin,
                        isAdmin = isAdmin,
                        isManager = isManager,
                        isPartnerManager = isPartnerManager,
                        isBusy = isBusy,
                        errorMessage = rolePickerError,
                        onSelectRole = { chosen ->
                            SignInRolePreferences.setPreferredRole(appContext, chosen)
                            viewModel.selectPostSignInRole(chosen)
                        },
                        onSignOut = {
                            SignInRolePreferences.setNeedsPostSignInRolePick(appContext, false)
                            signOutUser(credentialManager = credentialManager, scope = scope)
                        },
                        myManagerRecord = myManagerRecord,
                        onApplyManager = { name, phone, notes ->
                            viewModel.applyAsManagerFromPicker(name, phone, notes)
                        },
                        isPartnerCollector = isPartnerCollector,
                        myCollectorRecord = myCollectorRecord,
                        onSelectCollectorWorkspace = {
                            viewModel.setWorkspaceMode(WorkspaceMode.PARTNER_COLLECTOR)
                        },
                        onDismiss = if (hasEnteredWorkspace) {
                            { viewModel.dismissRolePicker() }
                        } else {
                            null
                        },
                        isPopup = true
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WiFastMainShell(
    viewModel: MarketplaceViewModel,
    onSignOut: () -> Unit
) {
    val workspaceMode by viewModel.workspaceMode.collectAsStateWithLifecycle()
    val selectedJobId by viewModel.selectedJobId.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val isManager by viewModel.isManager.collectAsStateWithLifecycle()
    val isPartnerManager by viewModel.isPartnerManager.collectAsStateWithLifecycle()
    val isPartnerCollector by viewModel.isPartnerCollector.collectAsStateWithLifecycle()
    val myCollectorRecord by viewModel.myCollectorRecord.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val platformSettings by viewModel.platformSettings.collectAsStateWithLifecycle()
    val repairCategories by viewModel.repairCategories.collectAsStateWithLifecycle()
    val activeCategoryItems by viewModel.activeCategoryItems.collectAsStateWithLifecycle()
    val myTechProfile by viewModel.myTechnicianProfile.collectAsStateWithLifecycle()
    val myTechVerification by viewModel.myTechnicianVerification.collectAsStateWithLifecycle()
    val approvedTechs by viewModel.approvedTechnicians.collectAsStateWithLifecycle()

    val customerJobs by viewModel.customerJobs.collectAsStateWithLifecycle()
    val customerPayments by viewModel.customerPayments.collectAsStateWithLifecycle()

    val availableOpenJobs by viewModel.availableOpenJobs.collectAsStateWithLifecycle()
    val technicianAssignedJobs by viewModel.technicianAssignedJobs.collectAsStateWithLifecycle()
    val technicianLedger by viewModel.technicianLedger.collectAsStateWithLifecycle()
    val technicianPayouts by viewModel.technicianPayouts.collectAsStateWithLifecycle()
    val technicianReviews by viewModel.technicianReviews.collectAsStateWithLifecycle()

    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()

    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val allTechnicians by viewModel.allTechnicians.collectAsStateWithLifecycle()
    val allJobs by viewModel.allJobs.collectAsStateWithLifecycle()
    val allPayments by viewModel.allPayments.collectAsStateWithLifecycle()
    val allLedger by viewModel.allCommissionLedger.collectAsStateWithLifecycle()
    val allPayouts by viewModel.allPayoutRequests.collectAsStateWithLifecycle()
    val allDisputes by viewModel.allDisputes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showPermissionsOnboarding by remember {
        mutableStateOf(PermissionPreferences.shouldShowOnboarding(context))
    }

    val allManagers by viewModel.allManagers.collectAsStateWithLifecycle()
    val myManagerRecord by viewModel.myManagerRecord.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val allProducts by viewModel.products.collectAsStateWithLifecycle()
    val customerProductOrders by viewModel.customerProductOrders.collectAsStateWithLifecycle()
    val technicianProductDeliveries by viewModel.technicianProductDeliveries.collectAsStateWithLifecycle()
    val allProductOrders by viewModel.allProductOrders.collectAsStateWithLifecycle()
    val departments by viewModel.departments.collectAsStateWithLifecycle()
    val marketplaceBanners by viewModel.marketplaceBanners.collectAsStateWithLifecycle()
    val activeBanners by viewModel.activeBanners.collectAsStateWithLifecycle()
    val myAffiliateCode by viewModel.myAffiliateCode.collectAsStateWithLifecycle()
    val myAffiliateLink by viewModel.myAffiliateLink.collectAsStateWithLifecycle()
    val myAffiliateReferrals by viewModel.myAffiliateReferrals.collectAsStateWithLifecycle()
    val allAffiliateReferrals by viewModel.allAffiliateReferrals.collectAsStateWithLifecycle()
    val myAffiliateProfile by viewModel.myAffiliateProfile.collectAsStateWithLifecycle()
    val myAffiliatePayoutRequests by viewModel.myAffiliatePayoutRequests.collectAsStateWithLifecycle()
    val allAffiliatePayoutRequests by viewModel.allAffiliatePayoutRequests.collectAsStateWithLifecycle()
    val pendingReferralCode by viewModel.pendingReferralCode.collectAsStateWithLifecycle()
    val productReviews by viewModel.productReviews.collectAsStateWithLifecycle()
    val branches by viewModel.branches.collectAsStateWithLifecycle()
    val myPisoWifiPartners by viewModel.myPisoWifiPartners.collectAsStateWithLifecycle()
    val allPisoWifiPartners by viewModel.allPisoWifiPartners.collectAsStateWithLifecycle()
    val allPartnerSalesLogs by viewModel.allPartnerSalesLogs.collectAsStateWithLifecycle()
    val allPartnerPayouts by viewModel.allPartnerPayouts.collectAsStateWithLifecycle()
    val partnerDepartments by viewModel.partnerDepartments.collectAsStateWithLifecycle()
    val myPartnerSalesLogs by viewModel.myPartnerSalesLogs.collectAsStateWithLifecycle()
    val myPartnerPayouts by viewModel.myPartnerPayouts.collectAsStateWithLifecycle()
    val partnerCollectors by viewModel.partnerCollectors.collectAsStateWithLifecycle()
    val allPartnerCollections by viewModel.allPartnerCollections.collectAsStateWithLifecycle()
    val myPartnerCollections by viewModel.myPartnerCollections.collectAsStateWithLifecycle()
    val visitorSessions by viewModel.visitorSessions.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()
    val announcementsLoaded by viewModel.announcementsLoaded.collectAsStateWithLifecycle()

    val selectedJob by viewModel.selectedJob.collectAsStateWithLifecycle()
    val assignedTechnician by viewModel.assignedTechnicianProfile.collectAsStateWithLifecycle()
    val selectedJobContact by viewModel.selectedJobContact.collectAsStateWithLifecycle()
    val selectedJobQuotations by viewModel.selectedJobQuotations.collectAsStateWithLifecycle()
    val selectedJobPhotos by viewModel.selectedJobPhotos.collectAsStateWithLifecycle()
    val selectedDirectoryTech by viewModel.selectedDirectoryTech.collectAsStateWithLifecycle()
    val selectedDirectoryTechReviews by viewModel.selectedDirectoryTechReviews.collectAsStateWithLifecycle()

    LaunchedEffect(platformSettings) {
        SoundAlertPlayer.cacheSettings(context, platformSettings)
    }

    var seenNotificationIds by remember { mutableStateOf<Set<String>?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(notifications) {
        val currentIds = notifications.map { it.id }.toSet()
        val prevIds = seenNotificationIds
        if (prevIds == null) {
            NotifiedEventStore.seedInitialKeys(context, currentIds.map { "notif_$it" })
            seenNotificationIds = currentIds
            return@LaunchedEffect
        }
        val newlyArrived = notifications.filter { notif ->
            notif.id.isNotBlank() &&
                notif.id !in prevIds &&
                !notif.read &&
                NotifiedEventStore.markOnceIfNew(context, "notif_${notif.id}")
        }
        seenNotificationIds = prevIds + currentIds
        if (newlyArrived.isNotEmpty()) {
            SoundAlertPlayer.playNotificationBeep(context, platformSettings)
        }
        for (notif in newlyArrived) {
            val isTechAlert = notif.type in setOf(
                "TECH_ASSIGNED",
                "TECH_JOB_ASSIGNED",
                "DELIVERY_ASSIGNED",
                "TECH_DELIVERY_ASSIGNED",
                "NEW_JOB_OPEN",
                "AFFILIATE_PAYOUT_REQUEST",
                "TECH_CLAIM_PENDING"
            )
            NotificationHelper.showPushNotification(
                context = context,
                title = notif.title,
                body = notif.body,
                eventType = notif.type,
                relatedId = notif.relatedJobId,
                isTechJobAlert = isTechAlert
            )
        }
        val latest = newlyArrived.firstOrNull()
        if (latest != null) {
            snackbarHostState.showSnackbar(
                message = if (latest.title.isNotBlank()) "${latest.title}: ${latest.body}" else latest.body,
                duration = SnackbarDuration.Short
            )
        }
    }

    val announcementSessionStartMillis = remember { System.currentTimeMillis() }
    var announcementsInitialized by remember { mutableStateOf(false) }
    var seenAnnouncementIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activePopupAnnouncement by remember { mutableStateOf<Announcement?>(null) }
    var popupCountdownSeconds by remember { mutableIntStateOf(5) }

    LaunchedEffect(announcements, announcementsLoaded, workspaceMode) {
        if (!announcementsLoaded) return@LaunchedEffect
        val isLiveArrival = announcementsInitialized
        announcementsInitialized = true
        val nowMs = System.currentTimeMillis()
        val sorted = announcements.sortedBy {
            if (it.createdAtMillis > 0L) it.createdAtMillis else (it.createdAt?.seconds ?: 0L) * 1000L
        }
        val unseenMatches = sorted.filter { ann ->
            AnnouncementHelper.shouldShowPopup(
                announcement = ann,
                workspaceModeName = workspaceMode.name,
                isManager = isManager,
                seenIds = seenAnnouncementIds,
                sessionStartedAtMillis = announcementSessionStartMillis,
                nowMillis = nowMs,
                isLiveArrival = isLiveArrival
            ) && NotifiedEventStore.markOnceIfNew(context, "ann_${ann.id}")
        }
        if (unseenMatches.isNotEmpty()) {
            seenAnnouncementIds = seenAnnouncementIds + unseenMatches.map { it.id }
            activePopupAnnouncement = unseenMatches.last()
            SoundAlertPlayer.playNotificationBeep(context, platformSettings)
        }
    }

    LaunchedEffect(activePopupAnnouncement?.id) {
        val current = activePopupAnnouncement ?: return@LaunchedEffect
        for (sec in 5 downTo 1) {
            popupCountdownSeconds = sec
            delay(1_000L)
        }
        if (activePopupAnnouncement?.id == current.id) {
            activePopupAnnouncement = null
        }
    }

    if (showPermissionsOnboarding) {
        PermissionsOnboardingDialog(
            onDismiss = { showPermissionsOnboarding = false }
        )
    }

    LaunchedEffect(feedback) {
        val current = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = current.message,
            duration = SnackbarDuration.Short
        )
        viewModel.clearFeedback()
    }

    if (selectedJobId != null) {
        Box(modifier = Modifier.fillMaxSize()) {
            JobDetailScreen(
                viewModel = viewModel,
                job = selectedJob,
                contact = selectedJobContact,
                quotations = selectedJobQuotations,
                photos = selectedJobPhotos,
                platformSettings = platformSettings,
                workspaceMode = workspaceMode,
                isAdmin = isAdmin,
                isBusy = isBusy,
                onBack = { viewModel.selectJob(null) },
                assignedTechnician = assignedTechnician
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
            AdminAnnouncementPopupOverlay(
                announcement = activePopupAnnouncement,
                countdownSeconds = popupCountdownSeconds,
                onDismiss = { activePopupAnnouncement = null },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(100f)
                    .statusBarsPadding()
            )
        }
        return
    }

    var mainTab by remember { mutableIntStateOf(0) } // 0 = Workspace, 1 = Alerts
    var showAiAssistantDialog by remember { mutableStateOf(false) }
    val aiAssistantState by viewModel.aiAssistantState.collectAsStateWithLifecycle()

    if (showAiAssistantDialog) {
        WiFastAiAssistantDialog(
            uiState = aiAssistantState,
            roleContext = workspaceMode.title,
            onAsk = { prompt -> viewModel.askAiAssistant(prompt) },
            onClear = { viewModel.clearAiAssistant() },
            onDismiss = { showAiAssistantDialog = false }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp
        val activeDisplayName = userProfile?.displayName?.ifBlank { viewModel.currentUserName }
            ?: viewModel.currentUserName
        val appLanguage = LocalAppLanguage.current
        val strings = LocalAppStrings.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val currentSurface = when {
            selectedJobId != null -> "JOB_DETAIL"
            mainTab == 1 -> "ALERTS"
            else -> when (workspaceMode) {
                WorkspaceMode.ADMIN -> "ADMIN_DASHBOARD"
                WorkspaceMode.MANAGER -> "MANAGER_WORKSPACE"
                WorkspaceMode.PARTNER_MANAGER -> "PARTNER_MANAGER_WORKSPACE"
                WorkspaceMode.PARTNER_COLLECTOR -> "PARTNER_COLLECTOR_WORKSPACE"
                WorkspaceMode.TECHNICIAN -> "TECHNICIAN_WORKSPACE"
                WorkspaceMode.CUSTOMER -> "CUSTOMER_WORKSPACE"
            }
        }
        val currentTabLabel = if (selectedJobId != null) {
            "Repair Order"
        } else if (mainTab == 1) {
            "Alerts & FAQ"
        } else {
            workspaceMode.title
        }

        DisposableEffect(lifecycleOwner, currentSurface, currentTabLabel, appLanguage.code) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> viewModel.updateVisitorPresence(
                        surface = currentSurface,
                        activeTab = currentTabLabel,
                        status = "ONLINE",
                        language = appLanguage.code
                    )
                    Lifecycle.Event.ON_STOP -> viewModel.updateVisitorPresence(
                        surface = currentSurface,
                        activeTab = currentTabLabel,
                        status = "IDLE",
                        language = appLanguage.code
                    )
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        LaunchedEffect(currentSurface, currentTabLabel, appLanguage.code, isAdmin, isManager, isPartnerManager, isPartnerCollector) {
            while (true) {
                viewModel.updateVisitorPresence(
                    surface = currentSurface,
                    activeTab = currentTabLabel,
                    status = "ONLINE",
                    language = appLanguage.code
                )
                delay(25_000L)
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${workspaceMode.title} • $activeDisplayName",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        HeaderLanguageSwitcher(
                            currentLanguage = appLanguage,
                            onSelectLanguage = { LanguagePreferences.setLanguage(context, it) }
                        )
                        IconButton(
                            onClick = { showAiAssistantDialog = true },
                            modifier = Modifier.testTag("open_ai_assistant_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Open WiFast AI Assistant",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        TextButton(
                            onClick = { viewModel.reopenRolePicker() },
                            modifier = Modifier.testTag("switch_role_picker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(strings.roleButton)
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = strings.signOut
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = mainTab == 0,
                            onClick = { mainTab = 0 },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.HomeRepairService,
                                    contentDescription = strings.workspaceTab
                                )
                            },
                            label = { Text(workspaceMode.title) },
                            modifier = Modifier.testTag("nav_workspace")
                        )
                        NavigationBarItem(
                            selected = mainTab == 1,
                            onClick = { mainTab = 1 },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge { Text(unreadCount.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Notifications,
                                        contentDescription = strings.alertsTab
                                    )
                                }
                            },
                            label = { Text(strings.alertsTab) },
                            modifier = Modifier.testTag("nav_alerts")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail {
                        NavigationRailItem(
                            selected = mainTab == 0,
                            onClick = { mainTab = 0 },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.HomeRepairService,
                                    contentDescription = strings.workspaceTab
                                )
                            },
                            label = { Text(workspaceMode.title) },
                            modifier = Modifier.testTag("nav_rail_workspace")
                        )
                        NavigationRailItem(
                            selected = mainTab == 1,
                            onClick = { mainTab = 1 },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge { Text(unreadCount.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Notifications,
                                        contentDescription = strings.alertsTab
                                    )
                                }
                            },
                            label = { Text(strings.alertsTab) },
                            modifier = Modifier.testTag("nav_rail_alerts")
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    if (mainTab == 0) {
                        if (isAdmin || isManager || isPartnerManager || isPartnerCollector) {
                            RoleSwitcherBar(
                                currentMode = workspaceMode,
                                isAdmin = isAdmin,
                                isManager = isManager,
                                isPartnerManager = isPartnerManager,
                                isPartnerCollector = isPartnerCollector,
                                onSelectMode = { viewModel.setWorkspaceMode(it) }
                            )
                        }
                        when (workspaceMode) {
                            WorkspaceMode.CUSTOMER -> CustomerWorkspace(
                                viewModel = viewModel,
                                jobsState = customerJobs,
                                payments = customerPayments,
                                approvedTechnicians = approvedTechs,
                                userProfile = userProfile,
                                isBusy = isBusy,
                                onOpenJob = { viewModel.selectJob(it) },
                                selectedDirectoryTech = selectedDirectoryTech,
                                selectedDirectoryTechReviews = selectedDirectoryTechReviews,
                                onSelectDirectoryTech = { viewModel.selectDirectoryTechnician(it?.techId) },
                                categories = activeCategoryItems,
                                platformSettings = platformSettings,
                                products = allProducts,
                                customerProductOrders = customerProductOrders,
                                departments = departments,
                                affiliateReferrals = myAffiliateReferrals,
                                myAffiliateCode = myAffiliateCode,
                                myAffiliateLink = myAffiliateLink,
                                pendingReferralCode = pendingReferralCode,
                                myAffiliateProfile = myAffiliateProfile,
                                myAffiliatePayoutRequests = myAffiliatePayoutRequests,
                                banners = activeBanners,
                                productReviews = productReviews,
                                myPartner = myPisoWifiPartners.firstOrNull(),
                                partnerSalesLogs = myPartnerSalesLogs,
                                partnerPayouts = myPartnerPayouts,
                                partnerCollections = myPartnerCollections,
                                modifier = Modifier.weight(1f)
                            )
                            WorkspaceMode.TECHNICIAN -> TechnicianWorkspace(
                                viewModel = viewModel,
                                techProfile = myTechProfile,
                                techVerification = myTechVerification,
                                openJobsState = availableOpenJobs,
                                assignedJobsState = technicianAssignedJobs,
                                ledger = technicianLedger,
                                payouts = technicianPayouts,
                                reviews = technicianReviews,
                                platformSettings = platformSettings,
                                isBusy = isBusy,
                                onOpenJob = { viewModel.selectJob(it) },
                                categories = activeCategoryItems,
                                deliveries = technicianProductDeliveries,
                                affiliateReferrals = myAffiliateReferrals,
                                myAffiliateCode = myAffiliateCode,
                                myAffiliateLink = myAffiliateLink,
                                userProfile = userProfile,
                                myAffiliateProfile = myAffiliateProfile,
                                myAffiliatePayoutRequests = myAffiliatePayoutRequests,
                                modifier = Modifier.weight(1f)
                            )
                            WorkspaceMode.MANAGER -> {
                                if (isManager) {
                                    ManagerWorkspace(
                                        users = allUsers,
                                        technicians = allTechnicians,
                                        jobs = allJobs,
                                        disputes = allDisputes,
                                        onOpenJob = { viewModel.selectJob(it) },
                                        myManagerRecord = myManagerRecord,
                                        isBusy = isBusy,
                                        onUploadManagerPhoto = { photo -> viewModel.updateMyManagerPhoto(photo) },
                                        viewModel = viewModel,
                                        departments = departments,
                                        managers = allManagers,
                                        products = allProducts,
                                        productOrders = allProductOrders,
                                        categories = repairCategories,
                                        platformSettings = platformSettings,
                                        allAffiliatePayoutRequests = allAffiliatePayoutRequests,
                                        banners = marketplaceBanners,
                                        payments = allPayments,
                                        branches = branches,
                                        partners = allPisoWifiPartners,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    CustomerWorkspace(
                                        viewModel = viewModel,
                                        jobsState = customerJobs,
                                        payments = customerPayments,
                                        approvedTechnicians = approvedTechs,
                                        userProfile = userProfile,
                                        isBusy = isBusy,
                                        onOpenJob = { viewModel.selectJob(it) },
                                        selectedDirectoryTech = selectedDirectoryTech,
                                        selectedDirectoryTechReviews = selectedDirectoryTechReviews,
                                        onSelectDirectoryTech = { viewModel.selectDirectoryTechnician(it?.techId) },
                                        categories = activeCategoryItems,
                                        platformSettings = platformSettings,
                                        products = allProducts,
                                        customerProductOrders = customerProductOrders,
                                        departments = departments,
                                        affiliateReferrals = myAffiliateReferrals,
                                        myAffiliateCode = myAffiliateCode,
                                        myAffiliateLink = myAffiliateLink,
                                        pendingReferralCode = pendingReferralCode,
                                        myAffiliateProfile = myAffiliateProfile,
                                        myAffiliatePayoutRequests = myAffiliatePayoutRequests,
                                        banners = activeBanners,
                                        productReviews = productReviews,
                                        myPartner = myPisoWifiPartners.firstOrNull(),
                                        partnerSalesLogs = myPartnerSalesLogs,
                                        partnerPayouts = myPartnerPayouts,
                                        partnerCollections = myPartnerCollections,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            WorkspaceMode.PARTNER_MANAGER -> {
                                if (isAdmin || isPartnerManager) {
                                    PisoWifiPartnerManagerWorkspace(
                                        partners = allPisoWifiPartners,
                                        salesLogs = allPartnerSalesLogs,
                                        payouts = allPartnerPayouts,
                                        partnerDepartments = partnerDepartments,
                                        users = allUsers,
                                        myManagerRecord = myManagerRecord,
                                        isBusy = isBusy,
                                        onUpdatePartnerStatus = { partnerId, newStatus ->
                                            viewModel.updatePartnerStatus(partnerId, newStatus)
                                        },
                                        onCreateOrGrantPartner = { ownerUid, ownerName, ownerEmail, cityArea, deptId, machineCount, sharePercent, baseFee, paymentCycle, riskThreshold, milestone, minRating, notes ->
                                            viewModel.grantOrCreatePisoWifiPartner(
                                                ownerUid = ownerUid,
                                                ownerName = ownerName,
                                                ownerEmail = ownerEmail,
                                                cityArea = cityArea,
                                                departmentId = deptId,
                                                machineCount = machineCount,
                                                sharePercent = sharePercent,
                                                baseServiceFeeCentavos = baseFee,
                                                paymentCycle = paymentCycle,
                                                highRiskThresholdCentavos = riskThreshold,
                                                payoutMilestoneCentavos = milestone,
                                                minRatingForAutoPayout = minRating,
                                                notes = notes
                                            )
                                        },
                                        onRecordSale = { partner, amountCentavos, description, activeUsers, billsCentavos, shareOverride, logDateMillis ->
                                            viewModel.recordPartnerSale(
                                                partner = partner,
                                                amountCentavos = amountCentavos,
                                                description = description,
                                                activeUsersCount = activeUsers,
                                                billsCentavos = billsCentavos,
                                                sharePercentOverride = shareOverride,
                                                logDateMillis = logDateMillis
                                            )
                                        },
                                        onUpdateFinancialConfig = { partner, sharePercent, baseFee, paymentCycle, riskThreshold, milestone, minRating, status, deptId, effectiveDateMillis ->
                                            viewModel.updatePartnerFinancialConfig(
                                                partner = partner,
                                                sharePercent = sharePercent,
                                                baseServiceFeeCentavos = baseFee,
                                                paymentCycle = paymentCycle,
                                                highRiskThresholdCentavos = riskThreshold,
                                                payoutMilestoneCentavos = milestone,
                                                minRatingForAutoPayout = minRating,
                                                status = status,
                                                departmentId = deptId,
                                                effectiveDateMillis = effectiveDateMillis
                                            )
                                        },
                                        onProcessPayout = { partner, amountCentavos, method, referenceNumber, notes, paidAtMillis ->
                                            viewModel.processPartnerPayout(
                                                partner = partner,
                                                amountCentavos = amountCentavos,
                                                method = method,
                                                referenceNumber = referenceNumber,
                                                notes = notes,
                                                paidAtMillis = paidAtMillis
                                            )
                                        },
                                        onSavePartnerDepartment = { deptId, name, description, managerEmails, active ->
                                            viewModel.savePartnerDepartment(deptId, name, description, managerEmails, active)
                                        },
                                        onUploadManagerPhoto = { photo -> viewModel.updateMyManagerPhoto(photo) },
                                        onSaveManagerPhone = { phone ->
                                            viewModel.updateMyManagerProfile(phone, myManagerRecord?.photoBase64 ?: "")
                                        },
                                        modifier = Modifier.weight(1f),
                                        collectors = partnerCollectors,
                                        collections = allPartnerCollections,
                                        currentManagerEmail = viewModel.currentUserEmail,
                                        onSaveCollector = { email, name, phone, slot, deptId, status, notes ->
                                            viewModel.savePartnerCollector(email, name, phone, slot, deptId, status, notes)
                                        },
                                        onDeleteCollector = { collector ->
                                            viewModel.deletePartnerCollector(collector)
                                        },
                                        onScheduleCollection = { partner, collector, scheduledMillis, notes ->
                                            viewModel.schedulePartnerCollection(partner, collector, scheduledMillis, notes)
                                        },
                                        onResetManagerHistory = { scopedPartners, resetCounters ->
                                            viewModel.resetManagerPartnerHistory(scopedPartners, resetCounters)
                                        },
                                        isAdmin = isAdmin,
                                        onAdminReviewCollector = { collector, newStatus ->
                                            viewModel.adminReviewPartnerCollector(collector, newStatus)
                                        },
                                        onProcessPayoutWithGross = { partner, amountCentavos, method, referenceNumber, notes, paidAtMillis, grossSalesCentavos ->
                                            viewModel.processPartnerPayout(
                                                partner = partner,
                                                amountCentavos = amountCentavos,
                                                method = method,
                                                referenceNumber = referenceNumber,
                                                notes = notes,
                                                paidAtMillis = paidAtMillis,
                                                grossSalesCentavos = grossSalesCentavos
                                            )
                                        },
                                        branches = branches
                                    )
                                } else {
                                    CustomerWorkspace(
                                        viewModel = viewModel,
                                        jobsState = customerJobs,
                                        payments = customerPayments,
                                        approvedTechnicians = approvedTechs,
                                        userProfile = userProfile,
                                        isBusy = isBusy,
                                        onOpenJob = { viewModel.selectJob(it) },
                                        selectedDirectoryTech = selectedDirectoryTech,
                                        selectedDirectoryTechReviews = selectedDirectoryTechReviews,
                                        onSelectDirectoryTech = { viewModel.selectDirectoryTechnician(it?.techId) },
                                        categories = activeCategoryItems,
                                        platformSettings = platformSettings,
                                        products = allProducts,
                                        customerProductOrders = customerProductOrders,
                                        departments = departments,
                                        affiliateReferrals = myAffiliateReferrals,
                                        myAffiliateCode = myAffiliateCode,
                                        myAffiliateLink = myAffiliateLink,
                                        pendingReferralCode = pendingReferralCode,
                                        myAffiliateProfile = myAffiliateProfile,
                                        myAffiliatePayoutRequests = myAffiliatePayoutRequests,
                                        banners = activeBanners,
                                        productReviews = productReviews,
                                        myPartner = myPisoWifiPartners.firstOrNull(),
                                        partnerSalesLogs = myPartnerSalesLogs,
                                        partnerPayouts = myPartnerPayouts,
                                        partnerCollections = myPartnerCollections,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            WorkspaceMode.PARTNER_COLLECTOR -> {
                                if (isAdmin || isPartnerCollector) {
                                    PartnerCollectorWorkspace(
                                        partners = allPisoWifiPartners,
                                        collections = allPartnerCollections,
                                        myCollectorRecord = myCollectorRecord,
                                        currentUserName = activeDisplayName,
                                        currentUserEmail = viewModel.currentUserEmail,
                                        isBusy = isBusy,
                                        onSubmitCollectionReport = { partner, scheduleRec, schedMs, colMs, grossC, billsC, sharePct, notes ->
                                            viewModel.submitCollectorCollectionReport(
                                                partner = partner,
                                                scheduleRecord = scheduleRec,
                                                scheduledDateMillis = schedMs,
                                                collectedDateMillis = colMs,
                                                grossSalesCentavos = grossC,
                                                billsCentavos = billsC,
                                                sharePercentOverride = sharePct,
                                                notes = notes
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    CustomerWorkspace(
                                        viewModel = viewModel,
                                        jobsState = customerJobs,
                                        payments = customerPayments,
                                        approvedTechnicians = approvedTechs,
                                        userProfile = userProfile,
                                        isBusy = isBusy,
                                        onOpenJob = { viewModel.selectJob(it) },
                                        selectedDirectoryTech = selectedDirectoryTech,
                                        selectedDirectoryTechReviews = selectedDirectoryTechReviews,
                                        onSelectDirectoryTech = { viewModel.selectDirectoryTechnician(it?.techId) },
                                        categories = activeCategoryItems,
                                        platformSettings = platformSettings,
                                        products = allProducts,
                                        customerProductOrders = customerProductOrders,
                                        departments = departments,
                                        affiliateReferrals = myAffiliateReferrals,
                                        myAffiliateCode = myAffiliateCode,
                                        myAffiliateLink = myAffiliateLink,
                                        pendingReferralCode = pendingReferralCode,
                                        myAffiliateProfile = myAffiliateProfile,
                                        myAffiliatePayoutRequests = myAffiliatePayoutRequests,
                                        banners = activeBanners,
                                        productReviews = productReviews,
                                        myPartner = myPisoWifiPartners.firstOrNull(),
                                        partnerSalesLogs = myPartnerSalesLogs,
                                        partnerPayouts = myPartnerPayouts,
                                        partnerCollections = myPartnerCollections,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            WorkspaceMode.ADMIN -> {
                                if (isAdmin) {
                                    AdminWorkspace(
                                        viewModel = viewModel,
                                        users = allUsers,
                                        technicians = allTechnicians,
                                        jobs = allJobs,
                                        payments = allPayments,
                                        ledger = allLedger,
                                        payouts = allPayouts,
                                        disputes = allDisputes,
                                        auditLogs = auditLogs,
                                        settings = platformSettings,
                                        isBusy = isBusy,
                                        onOpenJob = { viewModel.selectJob(it) },
                                        managers = allManagers,
                                        categories = repairCategories,
                                        departments = departments,
                                        products = allProducts,
                                        productOrders = allProductOrders,
                                        affiliateReferrals = allAffiliateReferrals,
                                        banners = marketplaceBanners,
                                        partnerCollectors = partnerCollectors,
                                        onReviewPartnerCollector = { collector, newStatus ->
                                            viewModel.adminReviewPartnerCollector(collector, newStatus)
                                        },
                                        onDeletePartnerCollector = { collector ->
                                            viewModel.deletePartnerCollector(collector)
                                        },
                                        branches = branches,
                                        pisoWifiPartners = allPisoWifiPartners,
                                        partnerDepartments = partnerDepartments,
                                        visitorSessions = visitorSessions,
                                        onClearOfflineVisitors = { viewModel.adminClearOfflineVisitors() },
                                        announcements = announcements,
                                        onSendAnnouncement = { title, msg, targets ->
                                            viewModel.adminSendAnnouncement(title, msg, targets)
                                        },
                                        onDeleteAnnouncement = { annId ->
                                            viewModel.adminDeleteAnnouncement(annId)
                                        },
                                        onSaveAdSenseConfig = { enabled, clientId, slotId ->
                                            viewModel.adminSaveAdSenseConfig(enabled, clientId, slotId)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    CustomerWorkspace(
                                        viewModel = viewModel,
                                        jobsState = customerJobs,
                                        payments = customerPayments,
                                        approvedTechnicians = approvedTechs,
                                        userProfile = userProfile,
                                        isBusy = isBusy,
                                        onOpenJob = { viewModel.selectJob(it) },
                                        selectedDirectoryTech = selectedDirectoryTech,
                                        selectedDirectoryTechReviews = selectedDirectoryTechReviews,
                                        onSelectDirectoryTech = { viewModel.selectDirectoryTechnician(it?.techId) },
                                        categories = activeCategoryItems,
                                        platformSettings = platformSettings,
                                        products = allProducts,
                                        customerProductOrders = customerProductOrders,
                                        departments = departments,
                                        affiliateReferrals = myAffiliateReferrals,
                                        myAffiliateCode = myAffiliateCode,
                                        myAffiliateLink = myAffiliateLink,
                                        pendingReferralCode = pendingReferralCode,
                                        myAffiliateProfile = myAffiliateProfile,
                                        myAffiliatePayoutRequests = myAffiliatePayoutRequests,
                                        banners = activeBanners,
                                        productReviews = productReviews,
                                        myPartner = myPisoWifiPartners.firstOrNull(),
                                        partnerSalesLogs = myPartnerSalesLogs,
                                        partnerPayouts = myPartnerPayouts,
                                        partnerCollections = myPartnerCollections,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    } else {
                        var alertsSubTab by remember { mutableIntStateOf(0) } // 0 = Notifications, 1 = FAQ
                        TabRow(selectedTabIndex = alertsSubTab) {
                            Tab(
                                selected = alertsSubTab == 0,
                                onClick = { alertsSubTab = 0 },
                                text = { Text("Notifications") },
                                modifier = Modifier.testTag("alerts_subtab_notifications")
                            )
                            Tab(
                                selected = alertsSubTab == 1,
                                onClick = { alertsSubTab = 1 },
                                text = { Text("FAQ & Help") },
                                modifier = Modifier.testTag("alerts_subtab_faq")
                            )
                        }
                        if (alertsSubTab == 0) {
                            NotificationsScreen(
                                notifications = notifications,
                                onNotificationClick = { notif ->
                                    viewModel.markNotificationRead(notif.id)
                                    if (notif.relatedJobId.isNotBlank()) {
                                        viewModel.selectJob(notif.relatedJobId)
                                    }
                                },
                                onDeleteNotification = { id -> viewModel.deleteNotification(id) },
                                onClearAll = { viewModel.clearAllNotifications() },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            FaqScreen(
                                onBookRepair = {
                                    mainTab = 0
                                    viewModel.setWorkspaceMode(WorkspaceMode.CUSTOMER)
                                },
                                onOpenEstimator = {
                                    mainTab = 0
                                    viewModel.setWorkspaceMode(WorkspaceMode.CUSTOMER)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
        AdminAnnouncementPopupOverlay(
            announcement = activePopupAnnouncement,
            countdownSeconds = popupCountdownSeconds,
            onDismiss = { activePopupAnnouncement = null },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(100f)
                .statusBarsPadding()
        )
    }
}

@Composable
private fun AdminAnnouncementPopupOverlay(
    announcement: Announcement?,
    countdownSeconds: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = announcement != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("admin_announcement_popup_overlay")
    ) {
        if (announcement != null) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "WiFast Announcement",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Closing in ${countdownSeconds}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss announcement",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = announcement.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = announcement.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "From ${announcement.resolvedSenderName()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                    LinearProgressIndicator(
                        progress = { (countdownSeconds.coerceIn(0, 5)) / 5f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun RoleSwitcherBar(
    currentMode: WorkspaceMode,
    isAdmin: Boolean,
    isManager: Boolean,
    isPartnerManager: Boolean = false,
    isPartnerCollector: Boolean = false,
    onSelectMode: (WorkspaceMode) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = currentMode == WorkspaceMode.CUSTOMER,
                onClick = { onSelectMode(WorkspaceMode.CUSTOMER) },
                label = { Text("Customer") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.testTag("role_switch_customer")
            )
            FilterChip(
                selected = currentMode == WorkspaceMode.TECHNICIAN,
                onClick = { onSelectMode(WorkspaceMode.TECHNICIAN) },
                label = { Text("Technician") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Engineering,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.testTag("role_switch_technician")
            )
            if (isManager) {
                FilterChip(
                    selected = currentMode == WorkspaceMode.MANAGER,
                    onClick = { onSelectMode(WorkspaceMode.MANAGER) },
                    label = { Text("Manager") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.SupervisedUserCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("role_switch_manager")
                )
            }
            if (isAdmin || isPartnerManager) {
                FilterChip(
                    selected = currentMode == WorkspaceMode.PARTNER_MANAGER,
                    onClick = { onSelectMode(WorkspaceMode.PARTNER_MANAGER) },
                    label = { Text("Partner Manager") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Router,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("role_switch_partner_manager")
                )
            }
            if (isAdmin || isPartnerCollector) {
                FilterChip(
                    selected = currentMode == WorkspaceMode.PARTNER_COLLECTOR,
                    onClick = { onSelectMode(WorkspaceMode.PARTNER_COLLECTOR) },
                    label = { Text("Collector") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("role_switch_collector")
                )
            }
            if (isAdmin) {
                FilterChip(
                    selected = currentMode == WorkspaceMode.ADMIN,
                    onClick = { onSelectMode(WorkspaceMode.ADMIN) },
                    label = { Text("Admin") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("role_switch_admin")
                )
            }
        }
    }
}
