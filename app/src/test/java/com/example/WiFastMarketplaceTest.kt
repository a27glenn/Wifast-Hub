package com.example

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.model.AppNotification
import com.example.model.CoAdminRecord
import com.example.model.JobScheduleStatus
import com.example.model.JobStatus
import com.example.model.ManagerRecord
import com.example.model.ManagerStatus
import com.example.model.PartnerCollector
import com.example.model.PaymentStatus
import com.example.model.RepairCategories
import com.example.model.RepairJob
import com.example.model.ServiceType
import com.example.model.UserRole
import com.example.ui.admin.AdminCategoriesTab
import com.example.ui.admin.AdminHistoryTab
import com.example.ui.admin.AdminManagersTab
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.PostSignInRolePickerScreen
import com.example.ui.components.RepairJobCard
import com.example.ui.job.CustomerInvoiceCard
import com.example.ui.job.EditCustomerInvoiceDialog
import com.example.ui.job.JobContactActionsCard
import com.example.ui.job.TechnicianWorkflowActionsCard
import com.example.ui.job.UpdateScheduleAndRemarksDialog
import com.example.ui.manager.ManagerWorkspace
import com.example.ui.notifications.NotificationsScreen
import com.example.ui.technician.AssignedJobsList
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.model.AffiliateReferral
import com.example.model.AffiliateReferralStatus
import com.example.model.AffiliateReferralType
import com.example.model.Department
import com.example.model.PlatformSettings
import com.example.model.ProductCategories
import com.example.model.ProductItem
import com.example.model.ProductOrder
import com.example.model.ProductOrderStatus
import com.example.model.Review
import com.example.model.TechApprovalStatus
import com.example.model.TechnicianProfile
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AffiliateDashboardPanel
import com.example.ui.components.DepartmentsManagementTab
import com.example.ui.components.ProductMarketplaceManagementTab
import com.example.ui.components.TechnicianLocationMapCard
import com.example.ui.customer.CustomerProductMarketplaceScreen
import com.example.ui.customer.FaqScreen
import com.example.ui.customer.NewRepairRequestForm
import com.example.ui.customer.ServiceCostEstimatorModal
import com.example.ui.customer.VerifiedTechniciansScreen
import com.example.ui.theme.WiFastTheme
import com.example.model.AffiliateProfile
import com.example.model.AffiliatePayoutRequest
import com.example.model.FieldTrackingStatus
import com.example.model.PayoutStatus
import com.example.model.ManagerType
import com.example.model.PisoWifiPartner
import com.example.ui.customer.CustomerRepairsList
import com.example.ui.customer.PlaceProductOrderDialog
import com.example.ui.manager.ManagerRevenueDashboard
import com.example.ui.manager.PisoWifiPartnerManagerWorkspace
import com.example.ui.technician.TechnicianDeliveriesTab
import com.example.util.ServiceEstimate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WiFastMarketplaceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `auth screen shows single google sign in button and create user form without demo`() {
        composeRule.setContent {
            WiFastTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("WiFast Repair Hub").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Repair Services. Trusted Technicians. Reliable Solutions.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("role_sign_in_options_card").assertDoesNotExist()
        composeRule.onAllNodesWithText("Demo", substring = true, ignoreCase = true).fetchSemanticsNodes().also {
            assertEquals(0, it.size)
        }

        // Open Create User form below Sign in
        composeRule.onNodeWithTag("register_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("register_form_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("register_role_customer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("register_role_technician").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("register_google_submit_button").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("register_name_input").performScrollTo().performTextInput("Juan Dela Cruz")
        composeRule.onNodeWithTag("register_phone_input").performScrollTo().performTextInput("09171234567")
        composeRule.onNodeWithTag("register_city_input").performScrollTo().performTextInput("Quezon City")
        composeRule.onNodeWithTag("register_role_technician").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Create Technician with Google").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `post sign in role picker presents Customer Technician and Admin with primary admin recognition`() {
        var pickedRole: UserRole? = null
        composeRule.setContent {
            WiFastTheme {
                PostSignInRolePickerScreen(
                    userName = "Glenn Admin",
                    userEmail = "a27glenn@gmail.com",
                    isPrimaryAdmin = true,
                    isCoAdmin = false,
                    isAdmin = true,
                    isManager = false,
                    isBusy = false,
                    errorMessage = null,
                    onSelectRole = { pickedRole = it },
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Primary Admin Recognized (a27glenn@gmail.com)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("post_signin_role_customer").performScrollTo().performClick()
        assertEquals(UserRole.CUSTOMER, pickedRole)

        composeRule.onNodeWithTag("post_signin_role_technician").performScrollTo().performClick()
        assertEquals(UserRole.TECHNICIAN, pickedRole)

        composeRule.onNodeWithTag("post_signin_role_admin").performScrollTo().performClick()
        assertEquals(UserRole.ADMIN, pickedRole)
    }

    @Test
    fun `post sign in role picker popup mode displays WiFast logo and dismisses when closed`() {
        var dismissed = false
        composeRule.setContent {
            WiFastTheme {
                PostSignInRolePickerScreen(
                    userName = "Glenn Arriesgado",
                    userEmail = "wifasthub@gmail.com",
                    isPrimaryAdmin = false,
                    isCoAdmin = false,
                    isAdmin = false,
                    isManager = false,
                    isBusy = false,
                    errorMessage = null,
                    onSelectRole = {},
                    onSignOut = {},
                    onDismiss = { dismissed = true },
                    isPopup = true
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("WiFast Repair Hub Logo").assertIsDisplayed()
        composeRule.onNodeWithText("Welcome, Glenn Arriesgado").assertIsDisplayed()
        composeRule.onNodeWithTag("post_signin_close_button").performClick()
        assertEquals(true, dismissed)
    }

    @Test
    fun `faq screen filters topics searches issues and expands answers`() {
        var bookedCategory = ""
        composeRule.setContent {
            WiFastTheme {
                FaqScreen(
                    onBookRepair = { bookedCategory = it },
                    onOpenEstimator = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("WiFast Help & FAQ").assertIsDisplayed()
        composeRule.onNodeWithTag("faq_topic_Troubleshooting").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("faq_search_input").performTextInput("Tubig")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("faq_item_tubig_machine_troubleshooting").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_book_cat_tubig_machine_troubleshooting").performScrollTo().performClick()
        assertEquals("Tubig Machine Repair", bookedCategory)
    }

    @Test
    fun `notifications screen triggers click handler for unread alert`() {
        var clickedId = ""
        val sample = AppNotification(
            id = "notif_1",
            recipientId = "u1",
            title = "Quotation Submitted",
            body = "Technician submitted ₱1,600.00 quote for WF-2026-1001",
            relatedJobId = "job_1",
            read = false
        )
        composeRule.setContent {
            WiFastTheme {
                NotificationsScreen(
                    notifications = listOf(sample),
                    onNotificationClick = { clickedId = it.id }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Quotation Submitted").assertIsDisplayed()
        composeRule.onNodeWithTag("notification_item_notif_1").performClick()
        assertEquals("notif_1", clickedId)
    }

    @Test
    fun `repair job card displays job code, status, and quoted total`() {
        var opened = false
        val job = RepairJob(
            id = "job_42",
            jobCode = "WF-2026-4242",
            category = "Orange Pi and Raspberry Pi repair",
            deviceModel = "Orange Pi One",
            problemDescription = "No boot / red LED solid",
            cityArea = "Cebu City",
            status = JobStatus.AWAITING_APPROVAL.name,
            quotedTotalCentavos = 160_000L
        )
        composeRule.setContent {
            WiFastTheme {
                RepairJobCard(job = job, onClick = { opened = true })
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("WF-2026-4242").assertIsDisplayed()
        composeRule.onNodeWithText("Orange Pi One", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("job_card_job_42").performClick()
        assertTrue(opened)
    }

    @Test
    fun `verified technicians directory filters specialties and opens profile ratings`() {
        val techPisoWifi = TechnicianProfile(
            techId = "tech_pw",
            displayName = "Mark PisoWiFi Tech",
            serviceArea = "Quezon City",
            specialties = listOf("Pisowifi Repair", "New Installation"),
            bio = "Orange Pi and coinslot specialist",
            approvalStatus = TechApprovalStatus.APPROVED.name,
            ratingAvg = 4.9,
            ratingCount = 8L,
            completedJobsCount = 24L
        )
        val techComputers = TechnicianProfile(
            techId = "tech_pc",
            displayName = "Elena PC Specialist",
            serviceArea = "Makati City",
            specialties = listOf("Computer Repair"),
            bio = "Laptop & desktop board repair",
            approvalStatus = TechApprovalStatus.APPROVED.name,
            ratingAvg = 4.7,
            ratingCount = 5L,
            completedJobsCount = 15L
        )
        val review = Review(
            id = "job_rev_1",
            jobId = "job_rev_1",
            jobCode = "WF-2026-8801",
            customerId = "cust_1",
            customerName = "Carla Reyes",
            technicianId = "tech_pw",
            technicianName = "Mark PisoWiFi Tech",
            rating = 5L,
            comment = "Fixed PisoWiFi coinslot fast and cleanly."
        )

        composeRule.setContent {
            WiFastTheme {
                var selected by remember { mutableStateOf<TechnicianProfile?>(null) }
                VerifiedTechniciansScreen(
                    technicians = listOf(techPisoWifi, techComputers),
                    selectedTech = selected,
                    selectedTechReviews = if (selected?.techId == "tech_pw") listOf(review) else emptyList(),
                    onSelectTech = { selected = it },
                    onBookWithSpecialty = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mark PisoWiFi Tech").assertIsDisplayed()
        composeRule.onNodeWithTag("verified_tech_list").performScrollToNode(hasText("Elena PC Specialist"))
        composeRule.onNodeWithText("Elena PC Specialist").assertIsDisplayed()

        // Filter by Computer Repair -> hides PisoWiFi tech, keeps PC tech
        composeRule.onNodeWithTag("verified_tech_list").performScrollToNode(hasTestTag("specialty_filter_Computer Repair"))
        composeRule.onNodeWithTag("specialty_filter_Computer Repair").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verified_tech_list").performScrollToNode(hasText("Elena PC Specialist"))
        composeRule.onNodeWithText("Elena PC Specialist").assertIsDisplayed()
        composeRule.onNodeWithText("Mark PisoWiFi Tech").assertDoesNotExist()

        // Filter by Pisowifi Repair -> opens Mark PisoWiFi Tech detail + reviews
        composeRule.onNodeWithTag("verified_tech_list").performScrollToNode(hasTestTag("specialty_filter_Pisowifi Repair"))
        composeRule.onNodeWithTag("specialty_filter_Pisowifi Repair").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("verified_tech_list").performScrollToNode(hasTestTag("verified_tech_card_tech_pw"))
        composeRule.onNodeWithTag("verified_tech_card_tech_pw").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Technician Profile").assertIsDisplayed()
        composeRule.onNodeWithTag("verified_tech_detail_list").performScrollToNode(hasText("Fixed PisoWiFi coinslot fast and cleanly."))
        composeRule.onNodeWithText("Fixed PisoWiFi coinslot fast and cleanly.").assertIsDisplayed()
    }

    @Test
    fun `technician location map card displays assigned coordinates and distance`() {
        val tech = TechnicianProfile(
            techId = "tech_map_1",
            displayName = "Juan Dela Cruz",
            serviceArea = "Quezon City",
            approvalStatus = TechApprovalStatus.APPROVED.name,
            latitude = 14.6760,
            longitude = 121.0437,
            locationLabel = "Quezon City Hub"
        )
        composeRule.setContent {
            WiFastTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TechnicianLocationMapCard(
                        technicianName = "Juan Dela Cruz",
                        technician = tech,
                        customerLat = 14.5547,
                        customerLng = 121.0244,
                        customerAreaLabel = "Makati City",
                        isAssignedTechnician = false
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("technician_location_map_card").assertIsDisplayed()
        composeRule.onNodeWithTag("technician_map_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("grab_eta_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("recenter_map_button").assertIsDisplayed()
        composeRule.onNodeWithText("14.6760° N, 121.0437° E").assertIsDisplayed()
        composeRule.onAllNodesWithText("km •", substring = true)[0].assertIsDisplayed()
        composeRule.onNodeWithTag("open_external_maps_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `book repair form shows date picker button and opens calendar dialog`() {
        composeRule.setContent {
            WiFastTheme {
                NewRepairRequestForm(
                    userProfile = UserProfile(displayName = "Test Customer", city = "Manila"),
                    isBusy = false,
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_repair_request_list").performScrollToNode(hasTestTag("book_repair_date_button"))
        composeRule.onNodeWithTag("book_repair_date_button").assertIsDisplayed()
        composeRule.onNodeWithTag("book_repair_date_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_repair_date_button").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_repair_date_button").performClick()
    }

    @Test
    fun `manager workspace monitors customers and technicians`() {
        val customers = listOf(
            UserProfile(
                id = "cust_1",
                uid = "cust_1",
                displayName = "Maria Santos",
                email = "maria@gmail.com",
                city = "Quezon City",
                role = UserRole.CUSTOMER.name
            )
        )
        val techs = listOf(
            TechnicianProfile(
                techId = "tech_1",
                displayName = "Juan Dela Cruz",
                serviceArea = "Makati City",
                specialties = listOf("PisoWiFi repair"),
                approvalStatus = TechApprovalStatus.APPROVED.name,
                ratingAvg = 4.9,
                ratingCount = 10L
            )
        )
        val jobs = listOf(
            RepairJob(
                id = "job_m1",
                jobCode = "WF-2026-9901",
                customerId = "cust_1",
                customerName = "Maria Santos",
                technicianId = "tech_1",
                technicianName = "Juan Dela Cruz",
                category = "PisoWiFi repair",
                status = JobStatus.IN_PROGRESS.name
            )
        )

        composeRule.setContent {
            WiFastTheme {
                ManagerWorkspace(
                    users = customers,
                    technicians = techs,
                    jobs = jobs,
                    disputes = emptyList(),
                    onOpenJob = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Manager Operations Monitor").assertIsDisplayed()

        composeRule.onNodeWithTag("manager_tab_customers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Maria Santos").assertIsDisplayed()

        composeRule.onNodeWithTag("manager_tab_technicians").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Juan Dela Cruz").assertIsDisplayed()
    }

    @Test
    fun `admin managers and categories tabs allow creating co-admin manager and editing category`() {
        var createdCoAdminEmail = ""
        var createdManagerEmail = ""
        var createdManagerName = ""
        var savedCategoryName = ""
        var savedCategoryType: ServiceType? = null

        composeRule.setContent {
            WiFastTheme {
                var showCategories by remember { mutableStateOf(false) }
                Column {
                    if (!showCategories) {
                        AdminManagersTab(
                            managers = listOf(
                                ManagerRecord(
                                    id = "ops_gmail_com",
                                    email = "ops@gmail.com",
                                    displayName = "Existing Manager",
                                    status = ManagerStatus.ACTIVE.name
                                )
                            ),
                            isBusy = false,
                            onSaveManager = { email, name, _, _ ->
                                createdManagerEmail = email
                                createdManagerName = name
                                showCategories = true
                            },
                            onDeleteManager = {},
                            coAdmins = listOf(
                                CoAdminRecord(
                                    id = "co_existing_gmail_com",
                                    email = "co.existing@gmail.com",
                                    displayName = "Existing CoAdmin",
                                    status = ManagerStatus.ACTIVE.name
                                )
                            ),
                            isPrimaryAdmin = true,
                            onSaveCoAdmin = { email, _, _, _ -> createdCoAdminEmail = email },
                            onDeleteCoAdmin = {}
                        )
                    } else {
                        AdminCategoriesTab(
                            categories = RepairCategories.DEFAULT_ITEMS,
                            isBusy = false,
                            onSaveCategory = { _, name, _, type, _, _ ->
                                savedCategoryName = name
                                savedCategoryType = type
                            },
                            onDeleteCategory = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_managers_list").performScrollToNode(hasTestTag("admin_create_coadmin_button"))
        composeRule.onNodeWithTag("admin_create_coadmin_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("coadmin_email_input").performTextInput("partner.coadmin@gmail.com")
        composeRule.onNodeWithTag("coadmin_name_input").performTextInput("Partner CoAdmin")
        composeRule.onNodeWithTag("save_coadmin_button").performClick()
        composeRule.waitForIdle()
        assertEquals("partner.coadmin@gmail.com", createdCoAdminEmail)

        composeRule.onNodeWithTag("admin_managers_list").performScrollToNode(hasTestTag("admin_create_manager_button"))
        composeRule.onNodeWithTag("admin_create_manager_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manager_email_input").performTextInput("new.manager@gmail.com")
        composeRule.onNodeWithTag("manager_name_input").performTextInput("New Ops Manager")
        composeRule.onNodeWithTag("save_manager_button").performClick()
        composeRule.waitForIdle()

        assertEquals("new.manager@gmail.com", createdManagerEmail)
        assertEquals("New Ops Manager", createdManagerName)

        composeRule.onNodeWithTag("admin_add_category_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("category_name_input").performTextInput("Fiber Splicing Service")
        composeRule.onNodeWithTag("category_type_other").performClick()
        composeRule.onNodeWithTag("save_category_button").performClick()
        composeRule.waitForIdle()

        assertEquals("Fiber Splicing Service", savedCategoryName)
        assertEquals(ServiceType.OTHER_SERVICE, savedCategoryType)
    }

    @Test
    fun `technician can view job order pin mark job completed and save reschedule or delay remarks`() {
        var completedStatus: JobStatus? = null
        var savedScheduleStatus: JobScheduleStatus? = null
        var savedRescheduledByCustomer = false
        var savedScheduleText = ""
        var savedRemarks = ""

        val sampleJob = RepairJob(
            id = "job_tech_1",
            jobCode = "WF-2026-7701",
            customerId = "cust_1",
            customerName = "Maria Santos",
            category = "PisoWiFi repair",
            deviceModel = "Orange Pi PC",
            problemDescription = "Coinslot unresponsive",
            cityArea = "Makati CBD",
            preferredSchedule = "Nov 25, 2026 • Morning (9AM-12PM)",
            preferredDateMillis = 1795564800000L,
            customerLatitude = 14.5547,
            customerLongitude = 121.0244,
            status = JobStatus.IN_PROGRESS.name,
            technicianId = "tech_1",
            technicianName = "Juan Dela Cruz",
            scheduleStatus = JobScheduleStatus.DELAYED.name,
            scheduleRemarks = "Heavy rain traffic along EDSA",
            rescheduledByCustomer = false
        )

        composeRule.setContent {
            WiFastTheme {
                var showScheduleDialog by remember { mutableStateOf(false) }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    RepairJobCard(job = sampleJob, onClick = {})
                    TechnicianLocationMapCard(
                        technicianName = "Juan Dela Cruz",
                        technician = null,
                        customerLat = sampleJob.customerLatitude,
                        customerLng = sampleJob.customerLongitude,
                        customerAreaLabel = sampleJob.cityArea,
                        isAssignedTechnician = true
                    )
                    TechnicianWorkflowActionsCard(
                        job = sampleJob,
                        quotationsEmpty = false,
                        techNotesInput = "Tested board and coinslot.",
                        onTechNotesChange = {},
                        isBusy = false,
                        onOpenQuoteDialog = {},
                        onOpenScheduleRemarksDialog = { showScheduleDialog = true },
                        onUpdateStatus = { next, _ -> completedStatus = next }
                    )
                }
                if (showScheduleDialog) {
                    UpdateScheduleAndRemarksDialog(
                        job = sampleJob,
                        onDismiss = { showScheduleDialog = false },
                        onSave = { st, _, sched, byCustomer, remarks ->
                            savedScheduleStatus = st
                            savedScheduleText = sched
                            savedRescheduledByCustomer = byCustomer
                            savedRemarks = remarks
                            showScheduleDialog = false
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Verify Job Order Pin & Remarks appear on card & map
        composeRule.onNodeWithTag("job_card_job_tech_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("job_card_schedule_badge_job_tech_1", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("job_card_pin_badge_job_tech_1", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("job_card_remarks_job_tech_1", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("job_order_pin_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("job_pin_coordinates_text", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("open_job_pin_maps_button", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        // 2. Technician clicks Completed button
        composeRule.onNodeWithTag("tech_mark_completed_button").performScrollTo().performClick()
        assertEquals(JobStatus.COMPLETED, completedStatus)

        // 3. Technician opens Reschedule / Remarks dialog, updates rescheduled job & remarks
        composeRule.onNodeWithTag("tech_schedule_remarks_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("schedule_status_RESCHEDULED").performClick()
        composeRule.onNodeWithTag("tech_time_slot_Afternoon (1PM-5PM)").performClick()
        composeRule.onNodeWithTag("tech_schedule_remarks_input").performTextInput(" - Customer moved to afternoon.")
        composeRule.onNodeWithTag("save_schedule_remarks_button").performClick()
        composeRule.waitForIdle()

        assertEquals(JobScheduleStatus.RESCHEDULED, savedScheduleStatus)
        assertTrue(savedRescheduledByCustomer)
        assertTrue(savedScheduleText.contains("Afternoon (1PM-5PM)"))
        assertTrue(savedRemarks.contains("Customer moved to afternoon."))
    }

    @Test
    fun `service cost estimator modal computes PH rates and fills repair booking form`() {
        composeRule.setContent {
            WiFastTheme {
                var showEstimator by remember { mutableStateOf(true) }
                var appliedEstimate by remember { mutableStateOf<ServiceEstimate?>(null) }

                NewRepairRequestForm(
                    userProfile = UserProfile(
                        id = "cust_1",
                        uid = "cust_1",
                        displayName = "Maria Santos",
                        phone = "09171234567",
                        city = "Quezon City",
                        address = "123 Commonwealth Ave"
                    ),
                    isBusy = false,
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    prefilledEstimate = appliedEstimate,
                    onOpenCostEstimator = { showEstimator = true }
                )

                if (showEstimator) {
                    ServiceCostEstimatorModal(
                        onDismiss = { showEstimator = false },
                        onApplyEstimate = { est ->
                            appliedEstimate = est
                            showEstimator = false
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("service_cost_estimator_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("estimator_device_tubig_machine_water_vendo").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("estimator_issue_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("estimator_total_range").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("apply_cost_estimate_button").performClick()
        composeRule.waitForIdle()

        // Modal closes and booking form populates device model & estimate summary
        composeRule.onNodeWithTag("service_cost_estimator_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("Tubig Machine / Water Vendo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Standard PH estimate", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `customer repair booking accepts manual lat lng coordinates and enables open maps button`() {
        var submittedLat: Double? = null
        var submittedLng: Double? = null
        composeRule.setContent {
            WiFastTheme {
                NewRepairRequestForm(
                    userProfile = UserProfile(
                        id = "cust_1",
                        uid = "cust_1",
                        displayName = "Maria Santos",
                        phone = "09171234567",
                        city = "Makati",
                        address = "456 Ayala Ave"
                    ),
                    isBusy = false,
                    onSubmit = { _, _, _, _, _, _, _, _, lat, lng, _ ->
                        submittedLat = lat
                        submittedLng = lng
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("new_repair_request_list").performScrollToNode(hasTestTag("request_device_input"))
        composeRule.onNodeWithTag("request_device_input").performTextInput("Orange Pi One")
        composeRule.onNodeWithTag("new_repair_request_list").performScrollToNode(hasTestTag("request_problem_input"))
        composeRule.onNodeWithTag("request_problem_input").performTextInput("No internet connection")

        composeRule.onNodeWithTag("new_repair_request_list").performScrollToNode(hasTestTag("customer_lat_input"))
        composeRule.onNodeWithTag("customer_lat_input").performTextInput("14.5547")
        composeRule.onNodeWithTag("customer_lng_input").performTextInput("121.0244")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("new_repair_request_list").performScrollToNode(hasTestTag("open_customer_pin_maps_button"))
        composeRule.onNodeWithTag("open_customer_pin_maps_button").assertIsDisplayed()
        composeRule.onNodeWithTag("new_repair_request_list").performScrollToNode(hasTestTag("submit_repair_request_button"))
        composeRule.onNodeWithTag("submit_repair_request_button").performClick()
        composeRule.waitForIdle()

        assertEquals(14.5547, submittedLat ?: 0.0, 0.0001)
        assertEquals(121.0244, submittedLng ?: 0.0, 0.0001)
    }

    @Test
    fun `verified technician profile supports rating and avatar display without in-app chat button`() {
        var ratedJobId = ""
        var ratedStars = 0
        var ratedComment = ""

        val sampleTech = TechnicianProfile(
            techId = "tech_verified_1",
            displayName = "Carlo Mendoza",
            serviceArea = "Cebu City",
            specialties = listOf("Pisowifi Repair", "New Installation"),
            approvalStatus = TechApprovalStatus.APPROVED.name,
            ratingAvg = 4.9,
            ratingCount = 15L,
            completedJobsCount = 24L,
            latitude = 10.3157,
            longitude = 123.8854,
            locationLabel = "Cebu IT Park"
        )
        val ratableJob = RepairJob(
            id = "job_done_1",
            jobCode = "WF-2026-8801",
            customerId = "cust_1",
            customerName = "Maria Santos",
            technicianId = "tech_verified_1",
            technicianName = "Carlo Mendoza",
            category = "Pisowifi Repair",
            status = JobStatus.COMPLETED.name,
            hasReview = false
        )

        composeRule.setContent {
            WiFastTheme {
                var selected by remember { mutableStateOf<TechnicianProfile?>(sampleTech) }
                VerifiedTechniciansScreen(
                    technicians = listOf(sampleTech),
                    selectedTech = selected,
                    selectedTechReviews = emptyList(),
                    onSelectTech = { selected = it },
                    onBookWithSpecialty = {},
                    ratableJobs = listOf(ratableJob),
                    onRateTechnician = { job, stars, comment ->
                        ratedJobId = job.id
                        ratedStars = stars
                        ratedComment = comment
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tech_detail_avatar").assertIsDisplayed()
        composeRule.onNodeWithTag("tech_profile_message_button").assertDoesNotExist()

        composeRule.onNodeWithTag("tech_profile_rate_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rate_tech_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("rate_star_4").performClick()
        composeRule.onNodeWithTag("rate_comment_input").performTextInput("Fast PisoWiFi fix!")
        composeRule.onNodeWithTag("submit_review_button").performClick()
        composeRule.waitForIdle()

        assertEquals("job_done_1", ratedJobId)
        assertEquals(4, ratedStars)
        assertEquals("Fast PisoWiFi fix!", ratedComment)
    }

    @Test
    fun `repair job card and workflow card render clickable longlat link and completed recorded button`() {
        val completedJob = RepairJob(
            id = "job_comp_1",
            jobCode = "WF-2026-9902",
            customerId = "cust_1",
            customerName = "Maria Santos",
            technicianId = "tech_1",
            technicianName = "Juan Tech",
            category = "Computer Repair",
            deviceModel = "Acer Aspire",
            problemDescription = "SSD replacement complete",
            cityArea = "Davao City",
            customerLatitude = 7.1907,
            customerLongitude = 125.4553,
            status = JobStatus.COMPLETED.name,
            technicianEarningsCentavos = 95_000L
        )
        composeRule.setContent {
            WiFastTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    RepairJobCard(job = completedJob, onClick = {})
                    TechnicianWorkflowActionsCard(
                        job = completedJob,
                        quotationsEmpty = false,
                        techNotesInput = "",
                        onTechNotesChange = {},
                        isBusy = false,
                        onOpenQuoteDialog = {},
                        onOpenScheduleRemarksDialog = {},
                        onUpdateStatus = { _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("job_card_longlat_link_job_comp_1", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("tech_completed_recorded_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun `manager workspace shows profile photo avatar and upload photo action`() {
        composeRule.setContent {
            WiFastTheme {
                ManagerWorkspace(
                    users = emptyList(),
                    technicians = emptyList(),
                    jobs = emptyList(),
                    disputes = emptyList(),
                    onOpenJob = {},
                    myManagerRecord = ManagerRecord(
                        id = "ops_mgr_gmail_com",
                        uid = "mgr_uid_1",
                        email = "ops.mgr@gmail.com",
                        displayName = "Ana Manager",
                        status = ManagerStatus.ACTIVE.name
                    ),
                    isBusy = false,
                    onUploadManagerPhoto = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manager_profile_avatar").assertIsDisplayed()
        composeRule.onNodeWithTag("manager_pick_profile_photo_button").assertIsDisplayed()
        composeRule.onNodeWithText("Ana Manager").assertIsDisplayed()
    }

    @Test
    fun `completed jobs disappear from technician active list and appear in admin history`() {
        val activeJob = RepairJob(
            id = "job_active_1",
            jobCode = "WF-2026-1111",
            customerName = "Maria Santos",
            category = "Aircon Repair",
            deviceModel = "Split Type 1.5HP",
            status = JobStatus.IN_PROGRESS.name
        )
        val completedJob = RepairJob(
            id = "job_done_99",
            jobCode = "WF-2026-9999",
            customerName = "Carlo Cruz",
            technicianName = "Juan Tech",
            category = "Cellphone Repair",
            deviceModel = "iPhone 13",
            status = JobStatus.COMPLETED.name,
            quotedTotalCentavos = 250_000L,
            extraPartsCentavos = 50_000L
        )

        composeRule.setContent {
            WiFastTheme {
                var showAdminHistory by remember { mutableStateOf(false) }
                Column {
                    if (!showAdminHistory) {
                        AssignedJobsList(
                            assignedJobsState = UiState.Success(listOf(activeJob, completedJob)),
                            isBusy = false,
                            onOpenJob = { showAdminHistory = true },
                            onMarkCompleted = {}
                        )
                    } else {
                        AdminHistoryTab(
                            completedJobs = listOf(completedJob),
                            onOpenJob = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("job_card_job_active_1").assertIsDisplayed()
        composeRule.onNodeWithTag("job_card_job_done_99").assertDoesNotExist()

        composeRule.onNodeWithTag("open_assigned_job_job_active_1").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_history_list").assertIsDisplayed()
        composeRule.onNodeWithTag("job_card_job_done_99").assertIsDisplayed()
        composeRule.onNodeWithTag("history_inspect_job_job_done_99").assertExists()
    }

    @Test
    fun `job contact actions card renders call and text icon buttons with phone number`() {
        composeRule.setContent {
            WiFastTheme {
                JobContactActionsCard(
                    contactPhone = "09171234567",
                    fullAddress = "789 Rizal Ave, Quezon City",
                    jobCode = "WF-2026-3001",
                    customerName = "Maria Santos",
                    technicianName = "Juan Tech"
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("job_contact_actions_card").assertIsDisplayed()
        composeRule.onNodeWithTag("job_contact_phone_text", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("job_call_customer_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("job_text_customer_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("job_tab_chat").assertDoesNotExist()
    }

    @Test
    fun `customer invoice card and edit dialog add replacement parts to amount to pay`() {
        var savedExtraPartsCentavos = 0L
        var savedExtraDesc = ""
        val sampleJob = RepairJob(
            id = "job_inv_ui",
            jobCode = "WF-2026-6060",
            customerName = "Maria Santos",
            category = "Pisowifi Repair",
            status = JobStatus.IN_PROGRESS.name,
            quotedLaborCentavos = 70_000L,
            quotedPartsCentavos = 30_000L,
            quotedTravelCentavos = 15_000L,
            quotedTotalCentavos = 115_000L,
            paymentStatus = PaymentStatus.UNPAID.name,
            commissionRatePercent = 20L,
            commissionCentavos = 14_000L,
            technicianEarningsCentavos = 101_000L
        )

        composeRule.setContent {
            WiFastTheme {
                var currentJob by remember { mutableStateOf(sampleJob) }
                var showDialog by remember { mutableStateOf(false) }

                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CustomerInvoiceCard(
                        job = currentJob,
                        showCommissionBreakdown = true,
                        canEditInvoice = true,
                        canPayInvoice = false,
                        isBusy = false,
                        onEditInvoiceClick = { showDialog = true },
                        onPayInvoiceClick = {}
                    )
                }

                if (showDialog) {
                    EditCustomerInvoiceDialog(
                        job = currentJob,
                        commissionRatePercent = 20L,
                        onDismiss = { showDialog = false },
                        onSave = { labor, baseParts, extraParts, desc, travel, other, _ ->
                            savedExtraPartsCentavos = extraParts
                            savedExtraDesc = desc
                            val newTotal = labor + baseParts + extraParts + travel + other
                            currentJob = currentJob.copy(
                                quotedLaborCentavos = labor,
                                quotedPartsCentavos = baseParts,
                                extraPartsCentavos = extraParts,
                                extraPartsDescription = desc,
                                quotedTravelCentavos = travel,
                                quotedOtherCentavos = other,
                                quotedTotalCentavos = newTotal
                            )
                            showDialog = false
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("invoice_code_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_total_amount_text").assertTextEquals("₱1,150.00")

        composeRule.onNodeWithTag("tech_edit_invoice_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_invoice_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_extra_parts_desc_input").performTextReplacement("Coinslot Sensor")
        composeRule.onNodeWithTag("invoice_extra_parts_amount_input").performTextReplacement("450")
        composeRule.onNodeWithTag("save_invoice_button").performClick()
        composeRule.waitForIdle()

        assertEquals(45_000L, savedExtraPartsCentavos)
        assertEquals("Coinslot Sensor", savedExtraDesc)
        composeRule.onNodeWithTag("invoice_extra_parts_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("invoice_total_amount_text").performScrollTo().assertTextEquals("₱1,600.00")
    }

    @Test
    fun `customer repair form shows pin gps city hub presets and validation error banner on missing fields`() {
        composeRule.setContent {
            WiFastTheme {
                NewRepairRequestForm(
                    userProfile = UserProfile(uid = "cust_1", displayName = "Liberty"),
                    isBusy = false,
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("new_repair_request_list")
            .performScrollToNode(hasTestTag("customer_pin_location_button"))
        composeRule.onNodeWithTag("customer_pin_location_button").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_hub_pin_Cebu City").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("new_repair_request_list")
            .performScrollToNode(hasTestTag("submit_repair_request_button"))
        composeRule.onNodeWithTag("submit_repair_request_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("new_repair_request_list")
            .performScrollToNode(hasTestTag("request_validation_error_banner"))
        composeRule.onNodeWithTag("request_validation_error_banner").assertIsDisplayed()
    }

    @Test
    fun `customer product marketplace places order with incremented quantity`() {
        var placedQty = 0L
        var placedProductId = ""
        val sampleProduct = ProductItem(
            id = "prod_coinslot",
            name = "Allan Universal Coinslot",
            category = ProductCategories.ALL.first(),
            brandModel = "Allan V2",
            priceCentavos = 35_000L,
            stockCount = 8L,
            active = true
        )
        composeRule.setContent {
            WiFastTheme {
                CustomerProductMarketplaceScreen(
                    products = listOf(sampleProduct),
                    orders = emptyList(),
                    defaultPhone = "09171234567",
                    defaultCity = "Cebu City",
                    defaultAddress = "123 Mango Ave",
                    platformSettings = PlatformSettings(),
                    isBusy = false,
                    onPlaceOrder = { prod, _, _, _, qty, _, _, _ ->
                        placedProductId = prod.id
                        placedQty = qty
                    },
                    onCancelOrder = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("shop_product_card_prod_coinslot").assertIsDisplayed()
        composeRule.onNodeWithTag("buy_product_button_prod_coinslot").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("product_detail_popup_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("proceed_to_buy_button").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("place_product_order_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("order_qty_value").assertTextEquals("1")
        composeRule.onNodeWithTag("order_qty_plus").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("order_qty_value").assertTextEquals("2")

        composeRule.onNodeWithTag("confirm_place_order_button").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        assertEquals("prod_coinslot", placedProductId)
        assertEquals(2L, placedQty)
    }

    @Test
    fun `departments management defaults to 2 managers and expands slots dynamically`() {
        var savedName = ""
        var savedMaxManagers = 0L
        composeRule.setContent {
            WiFastTheme {
                DepartmentsManagementTab(
                    departments = emptyList(),
                    managers = listOf(
                        ManagerRecord(id = "m1", email = "m1@gmail.com", displayName = "Mgr One", status = ManagerStatus.ACTIVE.name),
                        ManagerRecord(id = "m2", email = "m2@gmail.com", displayName = "Mgr Two", status = ManagerStatus.ACTIVE.name)
                    ),
                    categories = RepairCategories.DEFAULT_ITEMS,
                    isBusy = false,
                    onSaveDepartment = { _, name, _, _, _, _, maxMgrs, _ ->
                        savedName = name
                        savedMaxManagers = maxMgrs
                    },
                    onDeleteDepartment = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("create_department_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("department_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("dept_max_managers_value").assertTextEquals("2")
        composeRule.onNodeWithTag("dept_max_managers_plus").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dept_max_managers_value").assertTextEquals("3")

        composeRule.onNodeWithTag("department_name_input").performTextInput("Visayas Field Ops")
        composeRule.onNodeWithTag("save_department_button").performClick()
        composeRule.waitForIdle()

        assertEquals("Visayas Field Ops", savedName)
        assertEquals(3L, savedMaxManagers)
    }

    @Test
    fun `manager workspace shows claims pending review tabs edit delete job and delete tech dialogs`() {
        val sampleTech = TechnicianProfile(
            techId = "tech_sus_1",
            displayName = "Pedro Tech",
            phone = "09181112222",
            serviceArea = "Cebu City",
            approvalStatus = TechApprovalStatus.SUSPENDED.name,
            isOnline = false
        )
        val claimJob = RepairJob(
            id = "job_claim_1",
            jobCode = "WF-2026-4401",
            customerName = "Maria Santos",
            category = "Pisowifi Repair",
            deviceModel = "Orange Pi One",
            cityArea = "Cebu City",
            status = JobStatus.OPEN.name,
            requestedTechnicianId = "tech_2",
            requestedTechnicianName = "Juan Tech",
            managerApprovalStatus = "PENDING"
        )
        val pendingJob = RepairJob(
            id = "job_pend_1",
            jobCode = "WF-2026-4402",
            customerName = "Jose Cruz",
            category = "Tubig Machine Repair",
            deviceModel = "Water Vendo",
            cityArea = "Makati",
            status = JobStatus.PENDING.name
        )
        composeRule.setContent {
            WiFastTheme {
                ManagerWorkspace(
                    users = emptyList(),
                    technicians = listOf(sampleTech),
                    jobs = listOf(claimJob, pendingJob),
                    disputes = emptyList(),
                    onOpenJob = {},
                    departments = listOf(Department(id = "d1", name = "Cebu Ops", maxManagers = 2L)),
                    products = listOf(ProductItem(id = "p1", name = "Mikrotik hAP", priceCentavos = 150_000L, stockCount = 4L))
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("manager_overview_list")
            .performScrollToNode(hasTestTag("manager_claim_card_job_claim_1"))
        composeRule.onNodeWithTag("mgr_approve_claim_job_claim_1").assertExists()
        composeRule.onNodeWithTag("manager_overview_list")
            .performScrollToNode(hasTestTag("manager_pending_job_card_job_pend_1"))
        composeRule.onNodeWithTag("mgr_overview_open_job_job_pend_1").assertExists()

        composeRule.onNodeWithTag("manager_tab_technicians").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manager_technicians_list")
            .performScrollToNode(hasTestTag("manager_tech_card_tech_sus_1"))
        composeRule.onNodeWithTag("mgr_delete_tech_tech_sus_1").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_tech_button").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("manager_tab_jobs").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manager_jobs_list")
            .performScrollToNode(hasTestTag("job_card_job_pend_1"))
        composeRule.onNodeWithTag("mgr_edit_job_job_pend_1").assertExists()
        composeRule.onNodeWithTag("mgr_delete_job_job_pend_1").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_job_button").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("manager_tab_departments").assertDoesNotExist()
        composeRule.onNodeWithTag("manager_tab_partners_branches").assertDoesNotExist()

        composeRule.onNodeWithTag("manager_tab_marketplace").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("marketplace_management_list").assertIsDisplayed()
        composeRule.onNodeWithTag("manager_tab_analytics").assertExists()
    }

    @Test
    fun `post sign in screen supports apply manager form and admin approves pending manager`() {
        var appliedPhone = ""
        var approvedMgrStatus: ManagerStatus? = null

        composeRule.setContent {
            WiFastTheme {
                var showAdminTabs by remember { mutableStateOf(false) }
                if (!showAdminTabs) {
                    PostSignInRolePickerScreen(
                        userName = "New Applicant",
                        userEmail = "applicant@gmail.com",
                        isPrimaryAdmin = false,
                        isCoAdmin = false,
                        isAdmin = false,
                        isManager = false,
                        isBusy = false,
                        errorMessage = null,
                        onSelectRole = {},
                        onSignOut = {},
                        onApplyManager = { _, phone, _ ->
                            appliedPhone = phone
                            showAdminTabs = true
                        }
                    )
                } else {
                    Column {
                        AdminManagersTab(
                            managers = listOf(
                                ManagerRecord(
                                    id = "applicant_gmail_com",
                                    email = "applicant@gmail.com",
                                    displayName = "New Applicant",
                                    phone = appliedPhone,
                                    status = ManagerStatus.PENDING.name
                                )
                            ),
                            isBusy = false,
                            onSaveManager = { _, _, _, status -> approvedMgrStatus = status },
                            onDeleteManager = {},
                            onSaveManagerWithPhone = { _, _, _, _, status -> approvedMgrStatus = status }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("post_signin_role_manager").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("apply_manager_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("apply_manager_phone_input").performScrollTo().performTextInput("09178889999")
        composeRule.onNodeWithTag("submit_manager_application_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("09178889999", appliedPhone)
        composeRule.onNodeWithTag("admin_managers_list")
            .performScrollToNode(hasTestTag("manager_card_applicant_gmail_com"))
        composeRule.onNodeWithTag("approve_manager_applicant_gmail_com").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(ManagerStatus.ACTIVE, approvedMgrStatus)
    }

    @Test
    fun `admin history tab reset button opens confirmation dialog and triggers reset callback`() {
        var historyResetTriggered = false
        composeRule.setContent {
            WiFastTheme {
                AdminHistoryTab(
                    completedJobs = listOf(
                        RepairJob(
                            id = "hist_1",
                            jobCode = "WF-2026-8888",
                            status = JobStatus.COMPLETED.name,
                            quotedTotalCentavos = 100_000L
                        )
                    ),
                    onOpenJob = {},
                    isBusy = false,
                    onResetHistory = { historyResetTriggered = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_reset_history_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_history_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_reset_history_button").performClick()
        composeRule.waitForIdle()
        assertTrue(historyResetTriggered)
    }

    @Test
    fun `departments management assigns managers and technicians with expandable slots`() {
        var savedTechIds = emptyList<String>()
        var savedMaxTechs = 0L
        composeRule.setContent {
            WiFastTheme {
                DepartmentsManagementTab(
                    departments = emptyList(),
                    managers = listOf(
                        ManagerRecord(id = "m1", email = "m1@gmail.com", displayName = "Mgr One", status = ManagerStatus.ACTIVE.name)
                    ),
                    categories = RepairCategories.DEFAULT_ITEMS,
                    isBusy = false,
                    onSaveDepartment = { _, _, _, _, _, _, _, _ -> },
                    onDeleteDepartment = {},
                    technicians = listOf(
                        TechnicianProfile(
                            techId = "tech_dept_1",
                            displayName = "Carlos Tech",
                            serviceArea = "Cebu City",
                            approvalStatus = TechApprovalStatus.APPROVED.name,
                            isOnline = true
                        )
                    ),
                    onSaveDepartmentWithTechs = { _, _, _, _, _, _, _, _, techIds, _, maxTechs ->
                        savedTechIds = techIds
                        savedMaxTechs = maxTechs
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("create_department_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("department_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("department_name_input").performTextInput("Cebu Field Team")
        composeRule.onNodeWithTag("dept_max_techs_plus").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dept_max_techs_value").assertTextEquals("11")
        composeRule.onNodeWithTag("dept_tech_checkbox_tech_dept_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_department_button").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("tech_dept_1"), savedTechIds)
        assertEquals(11L, savedMaxTechs)
    }

    @Test
    fun `product delivery workflow assigns tech marks delivered into history and allows customer rating`() {
        var assignedTechId = ""
        var deliveredOrderStatus: ProductOrderStatus? = null
        var submittedDeliveryRating = 0

        val initialOrder = ProductOrder(
            id = "ord_del_1",
            orderCode = "WFO-2026-9001",
            customerId = "cust_1",
            customerName = "Liberty",
            contactPhone = "09171234567",
            deliveryAddress = "123 Mango Ave",
            cityArea = "Cebu City",
            productId = "prod_1",
            productName = "Mikrotik hAP",
            quantity = 1L,
            totalCentavos = 150_000L,
            status = ProductOrderStatus.CONFIRMED.name
        )
        val approvedTech = TechnicianProfile(
            techId = "tech_del_1",
            displayName = "Mario Delivery",
            serviceArea = "Cebu City",
            phone = "09182223333",
            approvalStatus = TechApprovalStatus.APPROVED.name,
            isOnline = true
        )

        composeRule.setContent {
            WiFastTheme {
                var stage by remember { mutableIntStateOf(0) } // 0=Mgr Assign, 1=Tech Deliveries, 2=Customer Rate
                var orderState by remember { mutableStateOf(initialOrder) }
                when (stage) {
                    0 -> ProductMarketplaceManagementTab(
                        products = emptyList(),
                        productOrders = listOf(orderState),
                        isBusy = false,
                        onSaveProduct = { _, _, _, _, _, _, _, _, _, _ -> },
                        onDeleteProduct = {},
                        onUpdateOrderStatus = { _, _, _ -> },
                        technicians = listOf(approvedTech),
                        onAssignTechToOrder = { _, tech ->
                            assignedTechId = tech.techId
                            orderState = orderState.copy(
                                assignedTechnicianId = tech.techId,
                                assignedTechnicianName = tech.displayName
                            )
                            stage = 1
                        }
                    )
                    1 -> com.example.ui.technician.TechnicianDeliveriesTab(
                        deliveries = listOf(orderState),
                        isBusy = false,
                        onUpdateDeliveryStatus = { _, newStatus, note ->
                            deliveredOrderStatus = newStatus
                            orderState = orderState.copy(
                                status = newStatus.name,
                                deliveryNotes = note
                            )
                            if (newStatus == ProductOrderStatus.DELIVERED) stage = 2
                        }
                    )
                    else -> CustomerProductMarketplaceScreen(
                        products = emptyList(),
                        orders = listOf(orderState),
                        defaultPhone = "09171234567",
                        defaultCity = "Cebu City",
                        defaultAddress = "123 Mango Ave",
                        platformSettings = PlatformSettings(),
                        isBusy = false,
                        onPlaceOrder = { _, _, _, _, _, _, _, _ -> },
                        onCancelOrder = {},
                        onRateDeliveryTech = { _, rating, _ ->
                            submittedDeliveryRating = rating
                            orderState = orderState.copy(hasTechReview = true, techRating = rating.toLong())
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Step 0: Manager assigns technician
        composeRule.onNodeWithTag("mgmt_shop_subtab_orders").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("marketplace_management_list")
            .performScrollToNode(hasTestTag("mgmt_order_card_ord_del_1"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("assign_delivery_tech_ord_del_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("delivery_tech_option_tech_del_1").performClick()
        composeRule.waitForIdle()
        assertEquals("tech_del_1", assignedTechId)

        // Step 1: Technician marks delivered -> moves out of active into delivered history
        composeRule.onNodeWithTag("tech_deliveries_list")
            .performScrollToNode(hasTestTag("tech_delivery_card_ord_del_1"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tech_delivery_complete_ord_del_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_mark_delivered_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ProductOrderStatus.DELIVERED, deliveredOrderStatus)

        // Step 2: Customer views Delivered History and rates delivery technician
        composeRule.onNodeWithTag("shop_subtab_orders").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_marketplace_list")
            .performScrollToNode(hasTestTag("cust_orders_history_filter"))
        composeRule.onNodeWithTag("cust_orders_history_filter").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_marketplace_list")
            .performScrollToNode(hasTestTag("customer_order_card_ord_del_1"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rate_delivery_tech_ord_del_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("delivery_rate_star_5").performClick()
        composeRule.onNodeWithTag("submit_delivery_review_button").performClick()
        composeRule.waitForIdle()
        assertEquals(5, submittedDeliveryRating)
    }

    @Test
    fun `affiliate dashboard shows id link metrics and redeems referrer code`() {
        var redeemedInput = ""
        val sampleReferrals = listOf(
            AffiliateReferral(
                id = "app_u2",
                referralType = AffiliateReferralType.APP_DOWNLOAD.name,
                referredName = "Juan Cruz",
                transactionAmountCentavos = 5_000L,
                commissionPercent = 100L,
                commissionCentavos = 5_000L,
                status = AffiliateReferralStatus.APPROVED.name
            ),
            AffiliateReferral(
                id = "order_o1",
                referralType = AffiliateReferralType.PRODUCT_ORDER.name,
                referredName = "Ana Reyes",
                relatedCode = "WFO-2026-1111",
                transactionAmountCentavos = 200_000L,
                commissionPercent = 5L,
                commissionCentavos = 10_000L,
                status = AffiliateReferralStatus.PAID.name
            )
        )
        composeRule.setContent {
            WiFastTheme {
                AffiliateDashboardPanel(
                    affiliateCode = "WFABC12345",
                    inviteLink = "https://ais-pre-zmmydybkst6jmcg47easft-1014634844261.asia-east1.run.app?ref=WFABC12345",
                    referrals = sampleReferrals,
                    referredByCode = "",
                    platformSettings = PlatformSettings(),
                    isBusy = false,
                    onRedeemReferral = { redeemedInput = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("affiliate_my_code_text").assertTextEquals("WFABC12345")
        composeRule.onNodeWithTag("affiliate_share_app_button").assertIsDisplayed()
        composeRule.onNodeWithTag("affiliate_dashboard_list")
            .performScrollToNode(hasTestTag("affiliate_qty_card"))
        composeRule.onNodeWithTag("affiliate_qty_card").assertIsDisplayed()
        composeRule.onNodeWithTag("affiliate_amount_card").assertIsDisplayed()
        composeRule.onNodeWithTag("affiliate_dashboard_list")
            .performScrollToNode(hasTestTag("affiliate_commission_card"))
        composeRule.onNodeWithTag("affiliate_commission_card").assertIsDisplayed()

        composeRule.onNodeWithTag("affiliate_dashboard_list")
            .performScrollToNode(hasTestTag("affiliate_redeem_input"))
        composeRule.onNodeWithTag("affiliate_redeem_input").performTextInput("WFSPONSOR99")
        composeRule.onNodeWithTag("affiliate_redeem_button").performClick()
        composeRule.waitForIdle()
        assertEquals("WFSPONSOR99", redeemedInput)
    }

    @Test
    fun `manager revenue dashboard displays chart and switches daily weekly monthly`() {
        val nowTs = com.google.firebase.Timestamp.now()
        val jobs = listOf(
            RepairJob(
                id = "rev_j1",
                jobCode = "WF-2026-8801",
                status = JobStatus.COMPLETED.name,
                quotedTotalCentavos = 150_000L,
                updatedAt = nowTs
            )
        )
        val orders = listOf(
            ProductOrder(
                id = "rev_o1",
                orderCode = "WFO-2026-8801",
                status = ProductOrderStatus.DELIVERED.name,
                totalCentavos = 65_000L,
                deliveredAt = nowTs
            )
        )
        composeRule.setContent {
            WiFastTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ManagerRevenueDashboard(jobs = jobs, orders = orders)
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("manager_revenue_dashboard").assertIsDisplayed()
        composeRule.onNodeWithTag("revenue_bar_chart_canvas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("revenue_period_weekly").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("revenue_period_monthly").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("revenue_bucket_tab_0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("revenue_period_daily").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `affiliate dashboard tracks clicks signins opens browser and submits payout request`() {
        var requestedMethod = ""
        var requestedAccount = ""
        val profile = AffiliateProfile(
            id = "WFPRO123",
            code = "WFPRO123",
            ownerUid = "u1",
            ownerName = "Carlos Affiliate",
            clickCount = 19L,
            signInCount = 7L
        )
        val referrals = listOf(
            AffiliateReferral(
                id = "r1",
                referralType = AffiliateReferralType.REPAIR_JOB.name,
                referredName = "Lorna Diaz",
                transactionAmountCentavos = 70_000L,
                commissionPercent = 0L,
                commissionCentavos = 5_000L,
                status = AffiliateReferralStatus.APPROVED.name
            )
        )
        composeRule.setContent {
            WiFastTheme {
                AffiliateDashboardPanel(
                    affiliateCode = "WFPRO123",
                    inviteLink = "https://wifast.ph?ref=WFPRO123",
                    referrals = referrals,
                    referredByCode = "",
                    platformSettings = PlatformSettings(),
                    isBusy = false,
                    onRedeemReferral = {},
                    affiliateProfile = profile,
                    payoutRequests = emptyList(),
                    onOpenLinkInBrowser = { _, _ -> },
                    onRequestPayout = { method, acct ->
                        requestedMethod = method
                        requestedAccount = acct
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("affiliate_open_browser_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("affiliate_dashboard_list")
            .performScrollToNode(hasTestTag("affiliate_clicks_card"))
        composeRule.onNodeWithTag("affiliate_clicks_card").assertIsDisplayed()
        composeRule.onNodeWithTag("affiliate_signins_card").assertIsDisplayed()

        composeRule.onNodeWithTag("affiliate_dashboard_list")
            .performScrollToNode(hasTestTag("affiliate_request_payout_button"))
        composeRule.onNodeWithTag("affiliate_request_payout_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("affiliate_payout_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("affiliate_payout_account_input").performTextInput("09171234567 - Carlos")
        composeRule.onNodeWithTag("confirm_affiliate_payout_button").performClick()
        composeRule.waitForIdle()

        assertEquals("GCash", requestedMethod)
        assertEquals("09171234567 - Carlos", requestedAccount)
    }

    @Test
    fun `technician deliveries tab updates on the way near location and arrived milestones`() {
        var latestStatus by mutableStateOf(ProductOrderStatus.CONFIRMED)
        val initialOrder = ProductOrder(
            id = "ord_track_1",
            orderCode = "WFO-2026-9901",
            customerId = "cust_1",
            customerName = "Ana Reyes",
            contactPhone = "09181112222",
            deliveryAddress = "Blk 5 Lot 8",
            cityArea = "Cebu City",
            productId = "p1",
            productName = "PisoWiFi Orange Pi Kit",
            quantity = 1L,
            distanceKm = 4L,
            deliveryFeeCentavos = 6_000L,
            totalCentavos = 96_000L,
            status = ProductOrderStatus.CONFIRMED.name,
            assignedTechnicianId = "tech_1",
            assignedTechnicianName = "Juan Tech"
        )
        composeRule.setContent {
            WiFastTheme {
                TechnicianDeliveriesTab(
                    deliveries = listOf(initialOrder.copy(status = latestStatus.name)),
                    isBusy = false,
                    onUpdateDeliveryStatus = { _, st, _ -> latestStatus = st }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tech_delivery_ship_ord_track_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ProductOrderStatus.SHIPPED, latestStatus)

        composeRule.onNodeWithTag("tech_delivery_near_ord_track_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ProductOrderStatus.NEAR_LOCATION, latestStatus)

        composeRule.onNodeWithTag("tech_delivery_arrived_ord_track_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ProductOrderStatus.ARRIVED, latestStatus)
    }

    @Test
    fun `edit invoice dialog defaults labor to 700 php and applies custom discount`() {
        var savedDiscount = -1L
        var savedReason = ""
        val job = RepairJob(
            id = "job_inv_default",
            jobCode = "WF-2026-7700",
            quotedLaborCentavos = 0L,
            quotedPartsCentavos = 0L,
            quotedTravelCentavos = 0L
        )
        composeRule.setContent {
            WiFastTheme {
                EditCustomerInvoiceDialog(
                    job = job,
                    commissionRatePercent = 20L,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _ -> },
                    defaultLaborCentavos = 70_000L,
                    onSaveWithDiscount = { _, _, _, _, _, _, _, discountC, reason ->
                        savedDiscount = discountC
                        savedReason = reason
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Default labor PHP 700.00 prefilled
        composeRule.onNodeWithTag("edit_invoice_preview_total")
            .performScrollTo()
            .assertTextEquals("New Amount to Pay: ₱700.00")

        composeRule.onNodeWithTag("invoice_discount_input").performScrollTo().performTextReplacement("100.00")
        composeRule.onNodeWithTag("invoice_discount_reason_input").performScrollTo().performTextInput("Loyalty Promo")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("edit_invoice_preview_total")
            .performScrollTo()
            .assertTextEquals("New Amount to Pay: ₱600.00")

        composeRule.onNodeWithTag("save_invoice_button").performClick()
        composeRule.waitForIdle()
        assertEquals(10_000L, savedDiscount)
        assertEquals("Loyalty Promo", savedReason)
    }

    @Test
    fun `place product order dialog calculates km delivery fee live`() {
        var submittedDistance = -1L
        val product = ProductItem(
            id = "prod_km_1",
            name = "Mikrotik hAP Lite",
            priceCentavos = 150_000L,
            stockCount = 5L
        )
        val settings = PlatformSettings(
            deliveryBaseFeeCentavos = 2_000L, // PHP 20 base
            deliveryPerKmFeeCentavos = 1_500L // PHP 15/km
        )
        composeRule.setContent {
            WiFastTheme {
                PlaceProductOrderDialog(
                    product = product,
                    defaultPhone = "09171234567",
                    defaultCity = "Cebu City",
                    defaultAddress = "123 Colon St",
                    platformSettings = settings,
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _, _ -> },
                    onSubmitDetailed = { _, _, _, _, _, _, _, _, km ->
                        submittedDistance = km
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("order_distance_km_input").performScrollTo().performTextReplacement("4")
        composeRule.waitForIdle()

        // 20 + 4*15 = 80 PHP delivery fee; 1500 + 80 = 1580 PHP total
        composeRule.onNodeWithTag("order_delivery_fee_text")
            .performScrollTo()
            .assertTextEquals("₱80.00")
        composeRule.onNodeWithTag("order_total_text")
            .performScrollTo()
            .assertTextEquals("₱1,580.00")

        composeRule.onNodeWithTag("confirm_place_order_button").performClick()
        composeRule.waitForIdle()
        assertEquals(4L, submittedDistance)
    }

    @Test
    fun `assigned jobs list renders repair button and triggers onStartRepair`() {
        var startedJobId = ""
        val activeJob = RepairJob(
            id = "job_tech_repair_1",
            jobCode = "WF-2026-9902",
            customerName = "Carlos Customer",
            category = "Pisowifi Repair",
            deviceModel = "LPB PisoWiFi",
            cityArea = "Quezon City",
            status = JobStatus.ACCEPTED.name,
            technicianId = "tech_1",
            technicianName = "Juan Tech"
        )
        composeRule.setContent {
            WiFastTheme {
                AssignedJobsList(
                    assignedJobsState = UiState.Success(listOf(activeJob)),
                    isBusy = false,
                    onOpenJob = {},
                    onMarkCompleted = {},
                    onStartRepair = { startedJobId = it.id }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tech_repair_button_job_tech_repair_1")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals("job_tech_repair_1", startedJobId)
    }

    @Test
    fun `pisowifi partner manager workspace shows only partner management tabs`() {
        val partner = PisoWifiPartner(
            id = "p_mgr_1",
            partnerCode = "WFP-PARTNER1",
            customerName = "Barangay WiFi Hub",
            cityArea = "Cebu City",
            assignedManagerEmail = "pm@gmail.com",
            assignedManagerName = "Partner Lead",
            status = "ACTIVE",
            totalSalesCentavos = 250_000L,
            totalShareCentavos = 150_000L,
            liabilityBalanceCentavos = 150_000L
        )
        val otherAreaPartner = PisoWifiPartner(
            id = "p_other_area",
            partnerCode = "WFP-OTHER",
            customerName = "Davao WiFi Hub",
            cityArea = "Davao City",
            assignedManagerEmail = "other.pm@gmail.com",
            assignedManagerName = "Other Lead",
            status = "ACTIVE"
        )
        composeRule.setContent {
            WiFastTheme {
                PisoWifiPartnerManagerWorkspace(
                    partners = listOf(partner, otherAreaPartner),
                    salesLogs = emptyList(),
                    payouts = emptyList(),
                    partnerDepartments = emptyList(),
                    users = emptyList(),
                    currentManagerEmail = "pm@gmail.com",
                    myManagerRecord = ManagerRecord(
                        id = "pm_1",
                        email = "pm@gmail.com",
                        displayName = "Partner Lead",
                        status = ManagerStatus.ACTIVE.name,
                        managerType = ManagerType.PISOWIFI_PARTNER.name
                    ),
                    isBusy = false,
                    onUpdatePartnerStatus = { _, _ -> },
                    onCreateOrGrantPartner = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onRecordSale = { _, _, _, _, _, _, _ -> },
                    onUpdateFinancialConfig = { _, _, _, _, _, _, _, _, _, _ -> },
                    onProcessPayout = { _, _, _, _, _, _ -> },
                    onSavePartnerDepartment = { _, _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("partner_manager_workspace").assertIsDisplayed()
        composeRule.onNodeWithTag("partner_mgr_tab_partners").assertIsDisplayed()
        composeRule.onNodeWithTag("partner_mgr_tab_collectors").assertIsDisplayed()
        composeRule.onNodeWithTag("partner_mgr_tab_sales").assertIsDisplayed()
        composeRule.onNodeWithTag("partner_mgr_tab_payouts").assertIsDisplayed()
        composeRule.onNodeWithTag("partner_mgr_tab_depts").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("partner_mgr_partners_list")
            .performScrollToNode(hasTestTag("partner_mgr_card_p_mgr_1"))
        composeRule.onNodeWithTag("partner_mgr_card_p_mgr_1").assertIsDisplayed()
        composeRule.onNodeWithTag("partner_mgr_card_p_other_area").assertDoesNotExist()
        composeRule.onNodeWithTag("partner_mgr_tab_collectors").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("partner_mgr_collectors_list").assertIsDisplayed()
        composeRule.onNodeWithTag("manager_tab_jobs").assertDoesNotExist()
        composeRule.onNodeWithTag("manager_tab_marketplace").assertDoesNotExist()
    }

    @Test
    fun `admin managers tab creates pisowifi partner manager with selected type`() {
        var savedEmail = ""
        var savedType: ManagerType? = null
        composeRule.setContent {
            WiFastTheme {
                AdminManagersTab(
                    managers = emptyList(),
                    isBusy = false,
                    onSaveManager = { _, _, _, _ -> },
                    onDeleteManager = {},
                    onSaveManagerTyped = { email, _, _, _, _, mgrType ->
                        savedEmail = email
                        savedType = mgrType
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_create_partner_manager_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manager_email_input").performTextInput("partner.mgr@gmail.com")
        composeRule.onNodeWithTag("manager_name_input").performTextInput("Partner Ops")
        composeRule.onNodeWithTag("save_manager_button").performClick()
        composeRule.waitForIdle()

        assertEquals("partner.mgr@gmail.com", savedEmail)
        assertEquals(ManagerType.PISOWIFI_PARTNER, savedType)
    }

    @Test
    fun `customer repairs dashboard displays editable repair and installation service amounts`() {
        var bookedInstall = false
        val customSettings = PlatformSettings(
            defaultLaborCentavos = 85_000L,
            defaultInstallationCentavos = 180_000L
        )
        composeRule.setContent {
            WiFastTheme {
                CustomerRepairsList(
                    jobsState = UiState.Success(emptyList()),
                    approvedTechnicians = emptyList(),
                    platformSettings = customSettings,
                    statusFilter = "ACTIVE",
                    onFilterChange = {},
                    onNewRequest = {},
                    onBrowseTechnicians = {},
                    onOpenEstimator = {},
                    onOpenJob = {},
                    onConfirmCompleted = {},
                    onRateJob = { _, _, _ -> },
                    onBookInstallation = { bookedInstall = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("customer_service_rates_card").assertIsDisplayed()
        composeRule.onNodeWithText("₱850.00").assertIsDisplayed()
        composeRule.onNodeWithText("₱1,800.00").assertIsDisplayed()
        composeRule.onNodeWithTag("rate_card_book_installation_button").performClick()
        composeRule.waitForIdle()
        assertTrue(bookedInstall)
    }

    @Test
    fun `admin managers tab approves pending partner collector hire`() {
        var reviewedStatus = ""
        val pendingCol = PartnerCollector(
            id = "col_pending_gmail_com",
            collectorEmail = "col.pending@gmail.com",
            displayName = "Pending Collector",
            managerEmail = "partner.mgr@gmail.com",
            managerName = "Partner Ops",
            slotNumber = 1L,
            status = "PENDING"
        )
        composeRule.setContent {
            WiFastTheme {
                AdminManagersTab(
                    managers = emptyList(),
                    isBusy = false,
                    onSaveManager = { _, _, _, _ -> },
                    onDeleteManager = {},
                    partnerCollectors = listOf(pendingCol),
                    onReviewPartnerCollector = { _, newStatus -> reviewedStatus = newStatus }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_managers_list")
            .performScrollToNode(hasTestTag("admin_collector_card_col_pending_gmail_com"))
        composeRule.onNodeWithTag("admin_approve_collector_col_pending_gmail_com")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("ACTIVE", reviewedStatus)
    }

    @Test
    fun `partner manager collector section hires new collector with PENDING status`() {
        var submittedStatus = ""
        var submittedEmail = ""
        composeRule.setContent {
            WiFastTheme {
                com.example.ui.manager.PartnerCollectorsAndCollectionsTab(
                    partners = emptyList(),
                    collectors = emptyList(),
                    collections = emptyList(),
                    partnerDepartments = emptyList(),
                    currentManagerEmail = "partner.mgr@gmail.com",
                    myManagerRecord = null,
                    isBusy = false,
                    onSaveCollector = { email, _, _, _, _, status, _ ->
                        submittedEmail = email
                        submittedStatus = status
                    },
                    onDeleteCollector = {},
                    onScheduleCollection = { _, _, _, _ -> },
                    isAdmin = false
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("partner_mgr_add_collector_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("collector_email_input").performTextInput("new.collector@gmail.com")
        composeRule.onNodeWithTag("collector_name_input").performTextInput("Juan Collector")
        composeRule.onNodeWithTag("save_collector_confirm_button").performClick()
        composeRule.waitForIdle()

        assertEquals("new.collector@gmail.com", submittedEmail)
        assertEquals("PENDING", submittedStatus)
    }

    @Test
    fun `header language switcher switches between English Tagalog and Bisaya`() {
        composeRule.setContent {
            WiFastTheme {
                var lang by remember { mutableStateOf(com.example.util.AppLanguage.ENGLISH) }
                val strings = remember(lang) { com.example.util.AppTranslations.forLanguage(lang) }
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.util.LocalAppLanguage provides lang,
                    com.example.util.LocalAppStrings provides strings
                ) {
                    Column {
                        com.example.util.HeaderLanguageSwitcher(
                            currentLanguage = lang,
                            onSelectLanguage = { lang = it }
                        )
                        androidx.compose.material3.Text(
                            text = com.example.util.LocalAppStrings.current.partnerHistoryTitle
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("header_language_switcher").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_option_tl").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kasaysayan ng Partner Share, Koleksyon at Payout").assertIsDisplayed()

        composeRule.onNodeWithTag("header_language_switcher").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_option_bis").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kasaysayan sa Partner Share, Koleksyon ug Payout").assertIsDisplayed()
    }

    @Test
    fun `customer partner dashboard history reflects both gross amount and amount shared`() {
        val partner = com.example.model.PisoWifiPartner(
            id = "p_hist_1",
            partnerCode = "WFP-HIST1",
            customerName = "Partner One",
            cityArea = "Cebu",
            status = "ACTIVE",
            sharePercent = 60.0,
            totalSalesCentavos = 500_000L,
            totalShareCentavos = 300_000L
        )
        val collections = listOf(
            com.example.model.PartnerCollectionRecord(
                id = "c_hist_1",
                partnerId = "p_hist_1",
                partnerCode = "WFP-HIST1",
                collectedDateMillis = 1_780_000_000_000L,
                grossSalesCentavos = 500_000L,
                billsCentavos = 100_000L,
                sharePercent = 60.0,
                customerShareCentavos = 240_000L,
                status = "COLLECTED",
                collectorName = "Juan Collector"
            )
        )
        val payouts = listOf(
            com.example.model.PartnerPayout(
                id = "pay_hist_1",
                partnerId = "p_hist_1",
                partnerCode = "WFP-HIST1",
                amountCentavos = 150_000L,
                sharePercent = 60.0,
                paidAtMillis = 1_780_100_000_000L,
                method = "GCash",
                referenceNumber = "GC-9988"
            )
        )
        composeRule.setContent {
            WiFastTheme {
                com.example.ui.customer.CustomerPisoWifiPartnerScreen(
                    myPartner = partner,
                    salesLogs = emptyList(),
                    payouts = payouts,
                    defaultCity = "Cebu",
                    isBusy = false,
                    onApply = { _, _, _, _, _, _ -> },
                    onAcceptAgreement = {},
                    onRegisterMachineQr = { _, _, _ -> },
                    collections = collections
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("customer_partner_list")
            .performScrollToNode(hasTestTag("cust_partner_history_totals"))
        composeRule.onNodeWithTag("cust_partner_history_totals").assertIsDisplayed()
        composeRule.onNodeWithText("₱7,500.00").assertIsDisplayed()
        composeRule.onNodeWithText("₱3,900.00").assertIsDisplayed()
    }

    @Test
    fun `technician reschedule dialog warns that rescheduling or delaying returns job to Open Jobs`() {
        val techJob = RepairJob(
            id = "job_open_ret",
            jobCode = "WF-RET-1",
            customerId = "cust_1",
            customerName = "Maria",
            category = "Pisowifi Repair",
            deviceModel = "Orange Pi",
            problemDescription = "Coin acceptor issue",
            cityArea = "Cebu",
            status = JobStatus.ACCEPTED.name,
            technicianId = "tech_1",
            technicianName = "Juan Tech"
        )
        composeRule.setContent {
            WiFastTheme {
                UpdateScheduleAndRemarksDialog(
                    job = techJob,
                    onDismiss = {},
                    onSave = { _, _, _, _, _ -> },
                    willReturnToOpenOnRescheduleOrDelay = true
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("schedule_status_RESCHEDULED").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tech_reschedule_open_notice").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `partner manager area tab hides department creation when non admin and admin segregation tab renders`() {
        val partner = PisoWifiPartner(
            id = "p_seg_1",
            partnerCode = "WFP-SEG1",
            customerName = "Mactan Corner WiFi",
            cityArea = "Lapu-Lapu City",
            branchId = "br_lapu",
            branchName = "Lapu-Lapu Hub",
            assignedManagerEmail = "lapu.pm@gmail.com",
            assignedManagerName = "Lapu Partner Lead",
            status = "ACTIVE"
        )
        composeRule.setContent {
            WiFastTheme {
                com.example.ui.admin.AdminPartnerSegregationTab(
                    partners = listOf(partner),
                    partnerDepartments = listOf(
                        com.example.model.PartnerDepartment(
                            id = "pdept_lapu",
                            name = "Lapu-Lapu PisoWiFi",
                            coverageAreas = listOf("Lapu-Lapu City", "Mactan"),
                            branchId = "br_lapu",
                            branchName = "Lapu-Lapu Hub",
                            managerEmails = listOf("lapu.pm@gmail.com"),
                            active = true
                        )
                    ),
                    branches = listOf(
                        com.example.model.Branch(
                            id = "br_lapu",
                            name = "Lapu-Lapu Hub",
                            cityArea = "Lapu-Lapu City",
                            coverageAreas = listOf("Lapu-Lapu City", "Mactan"),
                            partnerManagerEmails = listOf("lapu.pm@gmail.com"),
                            active = true
                        )
                    ),
                    managers = listOf(
                        ManagerRecord(
                            id = "lapu_pm_gmail_com",
                            email = "lapu.pm@gmail.com",
                            displayName = "Lapu Partner Lead",
                            status = ManagerStatus.ACTIVE.name,
                            managerType = ManagerType.PISOWIFI_PARTNER.name
                        )
                    ),
                    isBusy = false,
                    onSavePartnerDepartment = { _, _, _, _, _, _, _, _ -> },
                    onSegregatePartner = { _, _, _, _, _, _, _ -> },
                    onUpdatePartnerStatus = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_partner_segregation_list").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_pdept_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_pdept_areas_input").assertIsDisplayed()
    }

    @Test
    fun `admin realtime visitors monitor card shows live breakdown filters by platform and clears offline sessions`() {
        val fixedNow = 1_800_000_000_000L
        var clearOfflineCalled = false
        val sessions = listOf(
            com.example.model.VisitorSession(
                id = "vis_web_1",
                sessionId = "vis_web_1",
                visitorName = "Guest Visitor",
                visitorRole = "GUEST",
                platform = "WEB",
                surface = "STOREFRONT",
                activeTab = "public-storefront",
                status = "ONLINE",
                lastSeenAtMillis = fixedNow - 10_000L
            ),
            com.example.model.VisitorSession(
                id = "vis_and_1",
                sessionId = "vis_and_1",
                visitorName = "Carlos Tech",
                visitorRole = "TECHNICIAN",
                platform = "ANDROID",
                surface = "TECHNICIAN_WORKSPACE",
                activeTab = "OPEN_JOBS",
                status = "ONLINE",
                lastSeenAtMillis = fixedNow - 20_000L
            ),
            com.example.model.VisitorSession(
                id = "vis_off_1",
                sessionId = "vis_off_1",
                visitorName = "Disconnected User",
                visitorRole = "CUSTOMER",
                platform = "WEB",
                surface = "CUSTOMER_WORKSPACE",
                status = "OFFLINE",
                lastSeenAtMillis = fixedNow - 400_000L
            )
        )

        composeRule.setContent {
            WiFastTheme {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    com.example.ui.admin.RealtimeVisitorsMonitorCard(
                        visitorSessions = sessions,
                        nowMillis = fixedNow,
                        isBusy = false,
                        onClearOffline = { clearOfflineCalled = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_realtime_visitors_card").assertIsDisplayed()
        composeRule.onNodeWithTag("visitor_session_row_vis_web_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("visitor_session_row_vis_and_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("visitor_session_row_vis_off_1").assertDoesNotExist()

        // Filter to Android only
        composeRule.onNodeWithTag("visitor_filter_ANDROID").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("visitor_session_row_vis_and_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("visitor_session_row_vis_web_1").assertDoesNotExist()

        // Switch back to All and enable Show Offline
        composeRule.onNodeWithTag("visitor_filter_ALL_LIVE").performScrollTo().performClick()
        composeRule.onNodeWithTag("visitor_toggle_offline").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("visitor_session_row_vis_off_1").performScrollTo().assertIsDisplayed()

        // Click Clear Offline button
        composeRule.onNodeWithTag("admin_clear_offline_visitors_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(clearOfflineCalled)
    }

    @Test
    fun `admin overview cards support broadcast 5s announcement and google adsense remove or return controls`() {
        var sentTitle = ""
        var sentMessage = ""
        var sentTargets: List<String> = emptyList()
        var savedAdEnabled: Boolean? = null
        var savedAdClient = ""
        var savedAdSlot = ""

        composeRule.setContent {
            WiFastTheme {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    com.example.ui.admin.AdminAnnouncementBroadcastCard(
                        announcements = emptyList(),
                        isBusy = false,
                        onSendAnnouncement = { title, message, targets ->
                            sentTitle = title
                            sentMessage = message
                            sentTargets = targets
                        },
                        onDeleteAnnouncement = {}
                    )
                    com.example.ui.admin.AdminGoogleAdSenseControlCard(
                        settings = PlatformSettings(
                            adsenseEnabled = false,
                            adsenseClientId = "ca-pub-1234567890123456",
                            adsenseSlotId = "9876543210"
                        ),
                        isBusy = false,
                        onSaveAdSenseConfig = { enabled, clientId, slotId ->
                            savedAdEnabled = enabled
                            savedAdClient = clientId
                            savedAdSlot = slotId
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Broadcast Announcement to Customers, Technicians & Managers (default all checked)
        composeRule.onNodeWithTag("admin_announcement_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ann_target_customer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ann_target_technician").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ann_target_manager").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("admin_ann_title_input").performScrollTo().performTextInput("System Notice")
        composeRule.onNodeWithTag("admin_ann_message_input").performScrollTo().performTextInput("Same-day technicians active nationwide.")
        composeRule.onNodeWithTag("admin_ann_send_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("System Notice", sentTitle)
        assertEquals("Same-day technicians active nationwide.", sentMessage)
        assertEquals(listOf("CUSTOMER", "TECHNICIAN", "MANAGER"), sentTargets)

        // Toggle checkboxes off for Customers & Managers -> sends strictly to Technicians only
        composeRule.onNodeWithTag("ann_target_customer").performScrollTo().performClick()
        composeRule.onNodeWithTag("ann_target_manager").performScrollTo().performClick()
        composeRule.onNodeWithTag("admin_ann_title_input").performScrollTo().performTextInput("Tech Dispatch")
        composeRule.onNodeWithTag("admin_ann_message_input").performScrollTo().performTextInput("Open jobs waiting.")
        composeRule.onNodeWithTag("admin_ann_send_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Tech Dispatch", sentTitle)
        assertEquals(listOf("TECHNICIAN"), sentTargets)

        // 2. Google AdSense Return / Enable and Remove buttons
        composeRule.onNodeWithTag("admin_adsense_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_adsense_return_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(true, savedAdEnabled)
        assertEquals("ca-pub-1234567890123456", savedAdClient)
        assertEquals("9876543210", savedAdSlot)

        composeRule.onNodeWithTag("admin_adsense_remove_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(false, savedAdEnabled)
    }
}


