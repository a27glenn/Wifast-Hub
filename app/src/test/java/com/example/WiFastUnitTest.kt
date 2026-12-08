package com.example

import com.example.model.CommissionEntry
import com.example.model.JobStatus
import com.example.model.PaymentStatus
import com.example.model.RepairCategories
import com.example.model.RepairJob
import com.example.util.CommissionCalculator
import com.example.util.CsvReportGenerator
import com.example.util.CurrencyFormatter
import com.example.util.WorkflowEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WiFastUnitTest {

    @Test
    fun `commission calculator applies 20 percent on labor only and excludes parts and travel`() {
        val breakdown = CommissionCalculator.calculate(
            laborCentavos = 100_000L,
            partsCentavos = 50_000L,
            travelCentavos = 10_000L,
            otherCentavos = 0L,
            commissionRatePercent = 20L
        )
        assertEquals(160_000L, breakdown.totalCustomerChargeCentavos)
        assertEquals(20_000L, breakdown.commissionCentavos)
        assertEquals(80_000L, breakdown.technicianLaborEarningsCentavos)
        assertEquals(140_000L, breakdown.technicianTotalPayableCentavos)
    }

    @Test
    fun `commission calculator supports configurable rates and peso parsing`() {
        val parsed = CommissionCalculator.parsePesosToCentavos("₱1,250.50")
        assertEquals(125_050L, parsed)

        val custom = CommissionCalculator.calculate(
            laborCentavos = 100_000L,
            partsCentavos = 40_000L,
            travelCentavos = 15_000L,
            otherCentavos = 5_000L,
            commissionRatePercent = 15L
        )
        assertEquals(160_000L, custom.totalCustomerChargeCentavos)
        assertEquals(15_000L, custom.commissionCentavos)
        assertEquals(85_000L, custom.technicianLaborEarningsCentavos)
        assertEquals(145_000L, custom.technicianTotalPayableCentavos)
    }

    @Test
    fun `workflow engine enforces 14 statuses and role transitions`() {
        assertEquals(14, JobStatus.entries.size)
        assertEquals(8, RepairCategories.ALL.size)
        assertEquals(
            listOf(
                "New Installation",
                "Pisowifi Repair",
                "Tubig Machine Repair",
                "Cellphone Repair",
                "Aircon Repair",
                "Electronics Repair",
                "Computer Repair",
                "Other"
            ),
            RepairCategories.ALL
        )

        val techAfterAccepted = WorkflowEngine.allowedNextStatusesForTechnician(JobStatus.ACCEPTED)
        assertTrue(JobStatus.INSPECTION in techAfterAccepted)
        assertFalse(JobStatus.COMPLETED in techAfterAccepted)

        val techAfterApproved = WorkflowEngine.allowedNextStatusesForTechnician(JobStatus.APPROVED)
        assertTrue(JobStatus.IN_PROGRESS in techAfterApproved)
        assertTrue(JobStatus.AWAITING_PARTS in techAfterApproved)
        assertTrue(JobStatus.COMPLETED in techAfterApproved)

        val techAfterInProgress = WorkflowEngine.allowedNextStatusesForTechnician(JobStatus.IN_PROGRESS)
        assertTrue(JobStatus.COMPLETED in techAfterInProgress)

        assertEquals(
            com.example.model.JobScheduleStatus.RESCHEDULED,
            com.example.model.JobScheduleStatus.fromRaw("RESCHEDULED")
        )
        assertEquals(
            com.example.model.JobScheduleStatus.DELAYED,
            com.example.model.JobScheduleStatus.fromRaw("DELAYED")
        )
        assertEquals(
            com.example.model.JobScheduleStatus.ON_SCHEDULE,
            com.example.model.JobScheduleStatus.fromRaw("UNKNOWN")
        )

        val custAfterCompleted = WorkflowEngine.allowedNextStatusesForCustomer(JobStatus.COMPLETED)
        assertTrue(JobStatus.CUSTOMER_CONFIRMED in custAfterCompleted)
        assertTrue(JobStatus.DISPUTED in custAfterCompleted)
        assertFalse(JobStatus.CANCELLED in custAfterCompleted)
    }

    @Test
    fun `csv report generator exports itemized PHP columns and commission values`() {
        val job = RepairJob(
            id = "job_1",
            jobCode = "WF-2026-1001",
            category = "PisoWiFi repair",
            status = JobStatus.COMPLETED.name,
            customerName = "Maria Santos",
            technicianName = "Juan Dela Cruz",
            paymentStatus = "VERIFIED"
        )
        val entry = CommissionEntry(
            id = "job_1",
            jobId = "job_1",
            jobCode = "WF-2026-1001",
            laborCentavos = 100_000L,
            partsCentavos = 50_000L,
            travelCentavos = 10_000L,
            otherCentavos = 0L,
            totalCustomerChargeCentavos = 160_000L,
            commissionRatePercent = 20L,
            commissionCentavos = 20_000L,
            technicianTotalPayableCentavos = 140_000L,
            settlementStatus = "UNSETTLED"
        )
        val csv = CsvReportGenerator.generateRepairsAndCommissionCsv(listOf(job), listOf(entry))
        assertTrue(csv.contains("JobCode,Category,Status"))
        assertTrue(csv.contains("\"WF-2026-1001\""))
        assertTrue(csv.contains("1000.00,500.00,100.00,0.00,1600.00,20,200.00,1400.00"))
        assertEquals("₱1,600.00", CurrencyFormatter.formatCentavos(160_000L))
    }

    @Test
    fun `verified technician profile matches new 8 repair categories and specialties`() {
        val tech = com.example.model.TechnicianProfile(
            techId = "tech_1",
            displayName = "Juan Dela Cruz",
            serviceArea = "Quezon City",
            specialties = listOf(
                "Pisowifi Repair",
                "New Installation",
                "Computer Repair"
            ),
            approvalStatus = com.example.model.TechApprovalStatus.APPROVED.name,
            ratingAvg = 4.8,
            ratingCount = 12L,
            latitude = 14.6760,
            longitude = 121.0437,
            locationLabel = "Quezon City Hub"
        )
        assertTrue(tech.isVerified)
        assertTrue(tech.matchesSpecialtyFilter("Pisowifi Repair"))
        assertTrue(tech.matchesSpecialtyFilter("New Installation"))
        assertTrue(tech.matchesSpecialtyFilter("Computer Repair"))
        assertFalse(tech.matchesSpecialtyFilter("Aircon Repair"))

        val verified = tech.toVerifiedProfile()
        assertEquals("Quezon City Hub", verified.location?.label)
        assertEquals(true, verified.location?.isGpsPin)
    }

    @Test
    fun `location helper calculates distance and formats UTC booking date accurately`() {
        // Quezon City (14.6760, 121.0437) to Makati (14.5547, 121.0244) ~ 13.6 km
        val km = com.example.util.LocationHelper.calculateDistanceKm(14.6760, 121.0437, 14.5547, 121.0244)
        assertTrue("Expected ~13.6 km, got $km", km in 12.0..15.5)

        val formatted = com.example.util.LocationHelper.formatCoordinateSummary(14.6760, 121.0437)
        assertEquals("14.6760° N, 121.0437° E", formatted)

        // 2026-11-25T00:00:00Z = 1795564800000L? Let's verify using Calendar UTC
        val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, java.util.Calendar.NOVEMBER, 25, 0, 0, 0)
        }
        val dateText = com.example.util.LocationHelper.formatBookingDateUtc(utc.timeInMillis)
        assertTrue(dateText.contains("Nov 25, 2026"))
    }

    @Test
    fun `manager records and repair category helpers normalize ids and active defaults`() {
        assertEquals("ops_manager_gmail_com", RepairCategories.normalizeEmailId(" Ops.Manager@Gmail.com "))
        assertEquals("cat_solar_inverter_setup", RepairCategories.normalizeCategoryId("Solar Inverter Setup!"))

        val activeMgr = com.example.model.ManagerRecord(
            id = "ops_manager_gmail_com",
            email = "ops.manager@gmail.com",
            displayName = "Ops Manager",
            status = com.example.model.ManagerStatus.ACTIVE.name
        )
        val suspendedMgr = activeMgr.copy(status = com.example.model.ManagerStatus.SUSPENDED.name)
        assertTrue(activeMgr.isActive)
        assertFalse(suspendedMgr.isActive)

        assertEquals(8, RepairCategories.DEFAULT_ITEMS.size)
        assertTrue(RepairCategories.DEFAULT_ITEMS.all { it.active })
        assertEquals("Other", RepairCategories.DEFAULT_ITEMS.last().name)
        assertEquals(
            com.example.model.ServiceType.OTHER_SERVICE.name,
            RepairCategories.DEFAULT_ITEMS.last().serviceType
        )
    }

    @Test
    fun `coadmin role and cross-role direct conversation models parse cleanly`() {
        assertEquals(com.example.model.UserRole.CO_ADMIN, com.example.model.UserRole.fromRaw("CO_ADMIN"))
        assertEquals("Co-Admin", com.example.model.UserRole.CO_ADMIN.label)

        val coAdmin = com.example.model.CoAdminRecord(
            id = "co_admin_gmail_com",
            email = "co.admin@gmail.com",
            displayName = "Co-Admin Ops",
            status = com.example.model.ManagerStatus.ACTIVE.name
        )
        assertTrue(coAdmin.isActive)
        assertFalse(coAdmin.copy(status = com.example.model.ManagerStatus.SUSPENDED.name).isActive)

        val supportConv = com.example.model.DirectConversation(
            id = "support_u1",
            channelType = com.example.model.ConversationChannelType.SUPPORT.name,
            participantIds = listOf("u1"),
            participantNames = mapOf("u1" to "Customer One"),
            participantRoles = mapOf("u1" to com.example.model.UserRole.CUSTOMER.name)
        )
        assertEquals("SUPPORT", supportConv.channelType)
        val msg = com.example.model.DirectMessage(
            id = "m1",
            conversationId = supportConv.id,
            senderId = "admin_1",
            senderName = "Glenn Admin",
            senderRole = com.example.model.UserRole.ADMIN.name,
            text = "We are checking your repair request."
        )
        assertEquals("ADMIN", msg.senderRole)
    }

    @Test
    fun `service cost estimator calculates total ranges and PH summary for each device`() {
        val deviceTypes = com.example.util.ServiceCostEstimator.deviceTypes()
        assertEquals(8, deviceTypes.size)

        val est = com.example.util.ServiceCostEstimator.estimateFor(
            deviceType = "PisoWiFi Machine",
            issueTitle = "SD Card Corrupted / Portal Re-flash"
        )
        // Labor 450..700 + Parts 250..500 + Travel 150 = Total 850..1350 PHP
        assertEquals(85_000L, est.totalMinCentavos)
        assertEquals(135_000L, est.totalMaxCentavos)
        assertEquals("Pisowifi Repair", est.repairCategory)
        assertTrue(est.formattedTotalRange().contains("₱850.00"))
        assertTrue(est.formattedTotalRange().contains("₱1,350.00"))
        assertTrue(est.summaryNoteForBooking().contains("Standard PH estimate"))

        val tubigEst = com.example.util.ServiceCostEstimator.estimateFor(
            deviceType = "Tubig Machine / Water Vendo",
            issueTitle = "Not Dispensing / Pump or Solenoid Fault"
        )
        assertEquals("Tubig Machine Repair", tubigEst.repairCategory)

        // Verify fallback safety and invariant totalMin <= totalMax for every device & issue
        for (cat in com.example.util.ServiceCostEstimator.DEVICE_CATALOG) {
            for (issue in cat.issues) {
                val e = com.example.util.ServiceCostEstimator.estimateFor(cat.deviceType, issue.issueTitle)
                assertTrue(e.totalMinCentavos <= e.totalMaxCentavos)
                assertEquals(
                    e.laborMinCentavos + e.partsMinCentavos + e.standardTravelCentavos,
                    e.totalMinCentavos
                )
            }
        }
    }

    @Test
    fun `technician and manager profile photo fields and manager uid default safely`() {
        val tech = com.example.model.TechnicianProfile(
            techId = "t1",
            displayName = "Juan Tech",
            photoBase64 = "abc123base64"
        )
        assertEquals("abc123base64", tech.photoBase64)

        val manager = com.example.model.ManagerRecord(
            id = "mgr_gmail_com",
            uid = "uid_mgr_1",
            email = "mgr@gmail.com",
            displayName = "Ana Manager",
            photoBase64 = "mgrphoto123",
            status = com.example.model.ManagerStatus.ACTIVE.name
        )
        assertEquals("uid_mgr_1", manager.uid)
        assertEquals("mgrphoto123", manager.photoBase64)
        assertTrue(manager.isActive)
    }

    @Test
    fun `repair job invoice with extra replacement parts preserves commission on labor only`() {
        val baseLabor = 80_000L
        val baseParts = 20_000L
        val extraParts = 35_000L
        val travel = 15_000L
        val breakdown = CommissionCalculator.calculate(
            laborCentavos = baseLabor,
            partsCentavos = baseParts + extraParts,
            travelCentavos = travel,
            otherCentavos = 0L,
            commissionRatePercent = 20L
        )
        assertEquals(150_000L, breakdown.totalCustomerChargeCentavos)
        assertEquals(16_000L, breakdown.commissionCentavos)
        assertEquals(134_000L, breakdown.technicianTotalPayableCentavos)

        val job = RepairJob(
            id = "job_inv_1",
            jobCode = "WF-2026-5001",
            quotedLaborCentavos = baseLabor,
            quotedPartsCentavos = baseParts,
            extraPartsCentavos = extraParts,
            extraPartsDescription = "Coinslot sensor + 12V PSU",
            quotedTravelCentavos = travel,
            quotedTotalCentavos = breakdown.totalCustomerChargeCentavos,
            commissionCentavos = breakdown.commissionCentavos,
            technicianEarningsCentavos = breakdown.technicianTotalPayableCentavos
        )
        assertEquals(35_000L, job.extraPartsCentavos)
        assertEquals("Coinslot sensor + 12V PSU", job.extraPartsDescription)
        assertEquals(150_000L, job.quotedTotalCentavos)
    }

    @Test
    fun `location helper parses flexible coordinates and distance estimation`() {
        assertEquals(14.6760, com.example.util.LocationHelper.parseCoordinate(" 14,6760° N ")!!, 0.0001)
        assertEquals(121.0437, com.example.util.LocationHelper.parseCoordinate("121.0437° E")!!, 0.0001)
        assertEquals(null, com.example.util.LocationHelper.parseCoordinate("not-a-coord"))
        assertEquals(35, com.example.util.LocationHelper.estimateTravelMinutes(10.0))
        assertEquals(5, com.example.util.LocationHelper.estimateTravelMinutes(0.5))
    }

    @Test
    fun `department marketplace and technician workflow model defaults match requirements`() {
        val dept = com.example.model.Department(
            id = "dept_pisowifi",
            name = "PisoWiFi Ops"
        )
        assertEquals(2L, dept.maxManagers)
        assertTrue(dept.active)

        val product = com.example.model.ProductItem(
            id = "prod_1",
            name = "Allan Universal Coinslot",
            category = com.example.model.ProductCategories.ALL.first(),
            priceCentavos = 35_000L,
            stockCount = 12L
        )
        assertEquals("piece", product.unitLabel)
        assertTrue(product.active)

        val order = com.example.model.ProductOrder(
            id = "ord_1",
            orderCode = "WFO-2026-1001",
            productId = product.id,
            quantity = 2L,
            totalCentavos = 70_000L
        )
        assertEquals(com.example.model.ProductOrderStatus.PENDING, com.example.model.ProductOrderStatus.fromRaw(order.status))

        val tech = com.example.model.TechnicianProfile(techId = "t_online")
        assertFalse(tech.isOnline)

        val job = RepairJob(id = "job_claim")
        assertEquals("NONE", job.managerApprovalStatus)
        assertEquals(com.example.model.ManagerStatus.PENDING, com.example.model.ManagerStatus.fromRaw("PENDING"))
    }

    @Test
    fun `affiliate code helper extracts codes builds links and computes commission`() {
        val code = com.example.model.AffiliateCodeHelper.generateCodeForUid("userAbc123456")
        assertTrue(code.startsWith("WF"))
        assertEquals("WFUSERABC1", code)

        val appLink = com.example.model.AffiliateCodeHelper.buildInviteLink(code, com.example.model.AffiliateReferralType.APP_DOWNLOAD)
        val prodLink = com.example.model.AffiliateCodeHelper.buildInviteLink(code, com.example.model.AffiliateReferralType.PRODUCT_ORDER)
        val repairLink = com.example.model.AffiliateCodeHelper.buildInviteLink(code, com.example.model.AffiliateReferralType.REPAIR_JOB)
        assertTrue(appLink.contains("ref=$code"))
        assertTrue(prodLink.contains("type=product"))
        assertTrue(repairLink.contains("type=repair"))

        assertEquals(code, com.example.model.AffiliateCodeHelper.extractCodeFromInput(prodLink))
        assertEquals(code, com.example.model.AffiliateCodeHelper.extractCodeFromInput(" $code "))
        assertEquals("", com.example.model.AffiliateCodeHelper.extractCodeFromInput("   "))

        assertEquals(5_000L, com.example.model.AffiliateCodeHelper.computeCommissionCentavos(100_000L, 5L))
        assertEquals(0L, com.example.model.AffiliateCodeHelper.computeCommissionCentavos(0L, 5L))
    }

    @Test
    fun `department technician and product order delivery rating defaults are initialized`() {
        val dept = com.example.model.Department(
            id = "dept_field",
            name = "Field Ops",
            maxManagers = 2L,
            maxTechnicians = 10L,
            technicianIds = listOf("tech_1"),
            technicianNames = mapOf("tech_1" to "Juan Tech")
        )
        assertEquals(10L, dept.maxTechnicians)
        assertEquals(listOf("tech_1"), dept.technicianIds)
        assertEquals("Juan Tech", dept.technicianNames["tech_1"])

        val order = com.example.model.ProductOrder(
            id = "ord_deliv",
            orderCode = "WFO-2026-2002",
            assignedTechnicianId = "tech_1",
            assignedTechnicianName = "Juan Tech",
            status = com.example.model.ProductOrderStatus.DELIVERED.name,
            hasTechReview = true,
            techRating = 5L,
            techReviewComment = "Fast delivery!",
            referredByCode = "WF123456"
        )
        assertEquals("tech_1", order.assignedTechnicianId)
        assertTrue(order.hasTechReview)
        assertEquals(5L, order.techRating)
        assertEquals("WF123456", order.referredByCode)
    }

    @Test
    fun `commission calculator applies custom discount and clamps safely`() {
        val breakdown = CommissionCalculator.calculate(
            laborCentavos = 70_000L, // PHP 700 default labor
            partsCentavos = 30_000L,
            travelCentavos = 10_000L,
            otherCentavos = 0L,
            commissionRatePercent = 20L,
            discountCentavos = 15_000L
        )
        assertEquals(15_000L, breakdown.discountCentavos)
        assertEquals(95_000L, breakdown.totalCustomerChargeCentavos)
        assertEquals(14_000L, breakdown.commissionCentavos) // 20% of labor only
        assertEquals(81_000L, breakdown.technicianTotalPayableCentavos)

        val clamped = CommissionCalculator.calculate(
            laborCentavos = 70_000L,
            partsCentavos = 0L,
            travelCentavos = 0L,
            otherCentavos = 0L,
            commissionRatePercent = 20L,
            discountCentavos = 999_999L
        )
        assertEquals(70_000L, clamped.discountCentavos)
        assertEquals(0L, clamped.totalCustomerChargeCentavos)
    }

    @Test
    fun `delivery fee calculator computes km based fee and order totals accurately`() {
        assertEquals(0L, com.example.util.DeliveryFeeCalculator.calculateFeeCentavos(0L, 0L, 1_500L))
        assertEquals(12_500L, com.example.util.DeliveryFeeCalculator.calculateFeeCentavos(5L, 5_000L, 1_500L))

        val total = com.example.util.DeliveryFeeCalculator.calculateOrderTotalCentavos(
            unitPriceCentavos = 35_000L,
            quantity = 2L,
            deliveryFeeCentavos = 7_500L,
            discountCentavos = 2_500L
        )
        assertEquals(75_000L, total)
    }

    @Test
    fun `revenue analytics helper summarizes daily weekly and monthly completed repairs and deliveries`() {
        val now = 1_795_564_800_000L // fixed timestamp
        val tsNow = com.google.firebase.Timestamp(java.util.Date(now))
        val jobs = listOf(
            RepairJob(
                id = "j1",
                status = JobStatus.COMPLETED.name,
                quotedTotalCentavos = 120_000L,
                updatedAt = tsNow
            ),
            RepairJob(
                id = "j2",
                status = JobStatus.IN_PROGRESS.name,
                quotedTotalCentavos = 90_000L,
                updatedAt = tsNow
            )
        )
        val orders = listOf(
            com.example.model.ProductOrder(
                id = "o1",
                status = com.example.model.ProductOrderStatus.DELIVERED.name,
                totalCentavos = 55_000L,
                deliveredAt = tsNow
            ),
            com.example.model.ProductOrder(
                id = "o2",
                status = com.example.model.ProductOrderStatus.SHIPPED.name,
                totalCentavos = 40_000L,
                updatedAt = tsNow
            )
        )

        val daily = com.example.util.RevenueAnalyticsHelper.buildSummary(
            jobs = jobs,
            orders = orders,
            period = com.example.util.RevenuePeriod.DAILY,
            nowMillis = now
        )
        assertEquals(7, daily.buckets.size)
        assertEquals(120_000L, daily.totalRepairCentavos)
        assertEquals(55_000L, daily.totalDeliveryCentavos)
        assertEquals(175_000L, daily.grandTotalCentavos)
        assertEquals(1, daily.totalCompletedRepairs)
        assertEquals(1, daily.totalDeliveredOrders)

        val weekly = com.example.util.RevenueAnalyticsHelper.buildSummary(
            jobs = jobs,
            orders = orders,
            period = com.example.util.RevenuePeriod.WEEKLY,
            nowMillis = now
        )
        assertEquals(4, weekly.buckets.size)
        assertEquals(175_000L, weekly.grandTotalCentavos)

        val monthly = com.example.util.RevenueAnalyticsHelper.buildSummary(
            jobs = jobs,
            orders = orders,
            period = com.example.util.RevenuePeriod.MONTHLY,
            nowMillis = now
        )
        assertEquals(6, monthly.buckets.size)
        assertEquals(175_000L, monthly.grandTotalCentavos)
    }

    @Test
    fun `affiliate url normalization supports browser links and custom domains`() {
        assertEquals(
            "https://shop.wifast.ph",
            com.example.model.AffiliateCodeHelper.normalizeBrowserUrl("shop.wifast.ph", "https://fallback.com")
        )
        assertEquals(
            "http://localhost:5173",
            com.example.model.AffiliateCodeHelper.normalizeBrowserUrl("http://localhost:5173", "https://fallback.com")
        )
        val customProd = com.example.model.AffiliateCodeHelper.buildInviteLink(
            code = "WFABC123",
            targetType = com.example.model.AffiliateReferralType.PRODUCT_ORDER,
            customAppBaseUrl = "wifast.ph",
            customProductBaseUrl = "shop.wifast.ph/items",
            productId = "p99"
        )
        assertTrue(customProd.startsWith("https://shop.wifast.ph/items?"))
        assertTrue(customProd.contains("id=p99"))
        assertTrue(customProd.contains("ref=WFABC123"))
    }

    @Test
    fun `3-stage repair progress resolves Pending Ongoing and Completed cleanly`() {
        val pendingJob = RepairJob(id = "j1", status = JobStatus.PENDING.name)
        val acceptedJob = RepairJob(id = "j2", status = JobStatus.ACCEPTED.name)
        val quoteReadyJob = RepairJob(id = "j3", status = JobStatus.QUOTATION_SUBMITTED.name)
        val inProgressJob = RepairJob(id = "j4", status = JobStatus.IN_PROGRESS.name)
        val completedJob = RepairJob(id = "j5", status = JobStatus.COMPLETED.name)
        val confirmedJob = RepairJob(id = "j6", status = JobStatus.CUSTOMER_CONFIRMED.name)
        val disputedJob = RepairJob(id = "j7", status = JobStatus.DISPUTED.name)
        val cancelledJob = RepairJob(id = "j8", status = JobStatus.CANCELLED.name)

        assertEquals(com.example.model.RepairProgressStage.PENDING, com.example.model.RepairProgressStage.resolve(pendingJob))
        assertEquals(0, com.example.model.RepairProgressStage.resolve(pendingJob).stepIndex)

        assertEquals(com.example.model.RepairProgressStage.ONGOING, com.example.model.RepairProgressStage.resolve(acceptedJob))
        assertEquals(com.example.model.RepairProgressStage.ONGOING, com.example.model.RepairProgressStage.resolve(quoteReadyJob))
        assertEquals(com.example.model.RepairProgressStage.ONGOING, com.example.model.RepairProgressStage.resolve(inProgressJob))
        assertEquals(1, com.example.model.RepairProgressStage.resolve(inProgressJob).stepIndex)

        assertEquals(com.example.model.RepairProgressStage.COMPLETED, com.example.model.RepairProgressStage.resolve(completedJob))
        assertEquals(com.example.model.RepairProgressStage.COMPLETED, com.example.model.RepairProgressStage.resolve(confirmedJob))
        assertEquals(2, com.example.model.RepairProgressStage.resolve(completedJob).stepIndex)

        assertEquals(com.example.model.RepairProgressStage.DISPUTED, com.example.model.RepairProgressStage.resolve(disputedJob))
        assertEquals(com.example.model.RepairProgressStage.CANCELLED, com.example.model.RepairProgressStage.resolve(cancelledJob))
    }

    @Test
    fun `account number helper generates deterministic WFA code per uid`() {
        assertEquals("WFA-000000", com.example.model.AccountNumberHelper.generateForUid(""))
        val first = com.example.model.AccountNumberHelper.generateForUid("uid_customer_12345")
        val second = com.example.model.AccountNumberHelper.generateForUid("uid_customer_12345")
        val other = com.example.model.AccountNumberHelper.generateForUid("uid_customer_99999")
        assertEquals(first, second)
        assertTrue(first.matches(Regex("^WFA-[A-Z0-9]{6}$")))
        assertTrue(first != other)
    }

    @Test
    fun `technician reward helper computes tiers and achievement badges`() {
        val step1 = com.example.model.TechnicianRewardHelper.computeRewardUpdate(
            currentPoints = 0L,
            existingBadges = emptyList(),
            deltaPoints = com.example.model.TechnicianRewardHelper.JOB_COMPLETION_POINTS,
            isJobCompletion = true
        )
        assertEquals(50L, step1.points)
        assertEquals("BRONZE", step1.tier)
        assertTrue(step1.badges.contains("FIRST_COMPLETION"))

        val step2 = com.example.model.TechnicianRewardHelper.computeRewardUpdate(
            currentPoints = 90L,
            existingBadges = step1.badges,
            deltaPoints = com.example.model.TechnicianRewardHelper.REVIEW_FIVE_STAR_POINTS,
            isFiveStarReview = true
        )
        assertEquals(115L, step2.points)
        assertEquals("SILVER", step2.tier)
        assertTrue(step2.badges.contains("RISING_STAR_100"))
        assertTrue(step2.badges.contains("FIVE_STAR_PRO"))

        val gold = com.example.model.TechnicianRewardHelper.computeRewardUpdate(
            currentPoints = 220L,
            existingBadges = step2.badges,
            deltaPoints = 50L,
            isJobCompletion = true
        )
        assertEquals("GOLD", gold.tier)
        assertTrue(gold.badges.contains("TOP_PRO_250"))

        val platinum = com.example.model.TechnicianRewardHelper.computeRewardUpdate(
            currentPoints = 480L,
            existingBadges = gold.badges,
            deltaPoints = 30L
        )
        assertEquals("PLATINUM", platinum.tier)
        assertTrue(platinum.badges.contains("ELITE_LEGEND_500"))
    }

    @Test
    fun `phone normalizer formats Philippine local and international numbers to E164`() {
        assertEquals("+639171234567", com.example.auth.normalizePhoneToE164("0917 123 4567"))
        assertEquals("+639171234567", com.example.auth.normalizePhoneToE164("+63 917-123-4567"))
        assertEquals("+639171234567", com.example.auth.normalizePhoneToE164("639171234567"))
        assertEquals("+639171234567", com.example.auth.normalizePhoneToE164("9171234567"))
    }

    @Test
    fun `technician can mark completed even while awaiting customer quotation approval`() {
        val awaiting = WorkflowEngine.allowedNextStatusesForTechnician(JobStatus.AWAITING_APPROVAL)
        assertTrue(JobStatus.COMPLETED in awaiting)
        assertFalse(JobStatus.IN_PROGRESS in awaiting)

        val submitted = WorkflowEngine.allowedNextStatusesForTechnician(JobStatus.QUOTATION_SUBMITTED)
        assertTrue(JobStatus.COMPLETED in submitted)

        val inspection = WorkflowEngine.allowedNextStatusesForTechnician(JobStatus.INSPECTION)
        assertTrue(JobStatus.COMPLETED in inspection)
    }

    @Test
    fun `city and branch router directs Lapu-Lapu City repair to matching department and ops manager only`() {
        val lapuDept = com.example.model.Department(
            id = "dept_lapu",
            name = "Lapu-Lapu City Department",
            serviceCategories = listOf("Pisowifi Repair"),
            serviceAreas = listOf("Lapu-Lapu City", "Mactan"),
            managerEmails = listOf("lapumgr@gmail.com"),
            active = true
        )
        val cebuDept = com.example.model.Department(
            id = "dept_cebu",
            name = "Cebu City Ops",
            serviceCategories = listOf("Pisowifi Repair"),
            serviceAreas = listOf("Cebu City"),
            managerEmails = listOf("cebumgr@gmail.com"),
            active = true
        )
        val lapuBranch = com.example.model.Branch(
            id = "br_lapu",
            name = "Lapu-Lapu Branch",
            cityArea = "Lapu-Lapu City",
            active = true
        )

        val res = com.example.util.CityDepartmentRouter.resolveDepartmentAndBranchForRepair(
            cityArea = "Lapu-Lapu City",
            fullAddress = "Brgy. Basak, Lapu-Lapu City",
            category = "Pisowifi Repair",
            departments = listOf(cebuDept, lapuDept),
            branches = listOf(lapuBranch)
        )
        assertEquals("dept_lapu", res.departmentId)
        assertEquals("br_lapu", res.branchId)

        val managers = listOf(
            com.example.model.ManagerRecord(
                id = "lapu",
                uid = "uid_lapu_mgr",
                email = "lapumgr@gmail.com",
                status = com.example.model.ManagerStatus.ACTIVE.name,
                managerType = com.example.model.ManagerType.OPERATIONS.name
            ),
            com.example.model.ManagerRecord(
                id = "cebu",
                uid = "uid_cebu_mgr",
                email = "cebumgr@gmail.com",
                status = com.example.model.ManagerStatus.ACTIVE.name,
                managerType = com.example.model.ManagerType.OPERATIONS.name
            ),
            com.example.model.ManagerRecord(
                id = "partner_mgr",
                uid = "uid_partner_mgr",
                email = "lapumgr@gmail.com",
                status = com.example.model.ManagerStatus.ACTIVE.name,
                managerType = com.example.model.ManagerType.PISOWIFI_PARTNER.name
            )
        )
        val recipients = com.example.util.CityDepartmentRouter.resolveManagerRecipientUids(
            departmentId = res.departmentId,
            department = res.department,
            departments = listOf(cebuDept, lapuDept),
            managers = managers
        )
        assertEquals(listOf("uid_lapu_mgr"), recipients)
    }

    @Test
    fun `notification filter strictly scopes customer and partner manager notifications`() {
        val ownJob = RepairJob(id = "job_mine", customerId = "cust_1")
        val otherJob = RepairJob(id = "job_other", customerId = "cust_2")
        val notifications = listOf(
            com.example.model.AppNotification(
                id = "n1",
                recipientId = "cust_1",
                type = "JOB_COMPLETED",
                relatedJobId = "job_mine"
            ),
            com.example.model.AppNotification(
                id = "n2",
                recipientId = "cust_1",
                type = "NEW_JOB_PENDING",
                relatedJobId = "job_other"
            ),
            com.example.model.AppNotification(
                id = "n3",
                recipientId = "cust_1",
                type = "TECH_CLAIM_APPROVAL",
                relatedJobId = "job_mine"
            ),
            com.example.model.AppNotification(
                id = "n4",
                recipientId = "cust_1",
                type = "PROGRESS_UPDATE",
                relatedJobId = "job_other"
            )
        )
        val custVisible = com.example.util.NotificationFilterHelper.filterForWorkspace(
            notifications = notifications,
            workspaceModeName = "CUSTOMER",
            currentUserId = "cust_1",
            customerJobs = listOf(ownJob),
            allJobs = listOf(ownJob, otherJob)
        )
        assertEquals(listOf("n1"), custVisible.map { it.id })

        val partnerMgrVisible = com.example.util.NotificationFilterHelper.filterForWorkspace(
            notifications = notifications + com.example.model.AppNotification(
                id = "n5",
                recipientId = "pm_1",
                type = "PARTNER_HIGH_RISK",
                relatedJobId = ""
            ),
            workspaceModeName = "PARTNER_MANAGER",
            currentUserId = "pm_1"
        )
        assertEquals(listOf("n1", "n4", "n5"), partnerMgrVisible.map { it.id })
    }

    @Test
    fun `ai local resolver answers workflow queries and returns strict fallback when unknown`() {
        val routingAnswer = com.example.ai.WiFastAiLocalResolver.resolveKnownSystemAnswer(
            "Where does a Lapu-Lapu City repair request go?"
        )
        assertTrue(!routingAnswer.isNullOrBlank())
        assertTrue(routingAnswer!!.contains("Lapu-Lapu City"))

        assertTrue(com.example.ai.WiFastAiLocalResolver.isOutOfDomainQuery("Who won the NBA finals in 1998?"))
        assertEquals(
            "Sorry, it's not in my system.",
            com.example.ai.WiFastAiAssistant.UNKNOWN_FALLBACK
        )

        assertTrue(com.example.util.RoleWorkflowFaqs.managerFaqs.isNotEmpty())
        assertTrue(com.example.util.RoleWorkflowFaqs.partnerManagerFaqs.isNotEmpty())
        assertTrue(com.example.util.RoleWorkflowFaqs.technicianFaqs.isNotEmpty())
    }

    @Test
    fun `technician can mark completed when customer recorded payment and admin can approve any non-terminal job`() {
        // Without payment recorded, ACCEPTED and DISPUTED cannot jump straight to COMPLETED
        assertFalse(
            JobStatus.COMPLETED in WorkflowEngine.allowedNextStatusesForTechnician(JobStatus.ACCEPTED)
        )
        assertFalse(
            JobStatus.COMPLETED in WorkflowEngine.allowedNextStatusesForTechnician(JobStatus.DISPUTED)
        )

        // Once customer submits/records PARTIAL, PAID, or VERIFIED payment, COMPLETED is unlocked across active states
        assertTrue(
            WorkflowEngine.hasCustomerRecordedPayment(PaymentStatus.PAID.name)
        )
        assertTrue(
            JobStatus.COMPLETED in WorkflowEngine.allowedNextStatusesForTechnician(
                JobStatus.ACCEPTED,
                PaymentStatus.PAID.name
            )
        )
        assertTrue(
            JobStatus.COMPLETED in WorkflowEngine.allowedNextStatusesForTechnician(
                JobStatus.DISPUTED,
                PaymentStatus.PARTIAL.name
            )
        )

        // Admin can approve any non-terminal job or pending tech claim
        assertTrue(WorkflowEngine.canAdminApproveJob(RepairJob(status = JobStatus.PENDING.name)))
        assertTrue(WorkflowEngine.canAdminApproveJob(RepairJob(status = JobStatus.OPEN.name)))
        assertTrue(WorkflowEngine.canAdminApproveJob(RepairJob(status = JobStatus.DISPUTED.name)))
        assertTrue(
            WorkflowEngine.canAdminApproveJob(
                RepairJob(status = JobStatus.APPROVED.name, managerApprovalStatus = "PENDING")
            )
        )
        assertFalse(
            WorkflowEngine.canAdminApproveJob(
                RepairJob(status = JobStatus.APPROVED.name, managerApprovalStatus = "APPROVED")
            )
        )
        assertFalse(WorkflowEngine.canAdminApproveJob(RepairJob(status = JobStatus.COMPLETED.name)))
        assertFalse(WorkflowEngine.canAdminApproveJob(RepairJob(status = JobStatus.CLOSED.name)))
        assertFalse(WorkflowEngine.canAdminApproveJob(RepairJob(status = JobStatus.CANCELLED.name)))
    }

    @Test
    fun `partner collector 2-slot limit, collection breakdown, unified history dedup and reset, and collector notification scope`() {
        assertEquals(2, com.example.model.PisoWifiPartnerHelper.MAX_COLLECTORS_PER_PARTNER_MANAGER)

        // Collection breakdown: Gross ₱5,000 - Bills ₱1,000 = Net ₱4,000; 60% = ₱2,400 customer share
        val breakdown = com.example.model.PisoWifiPartnerHelper.computeCollectionBreakdown(
            grossSalesCentavos = 500_000L,
            billsCentavos = 100_000L,
            sharePercent = 60.0
        )
        assertEquals(400_000L, breakdown.netCollectibleCentavos)
        assertEquals(240_000L, breakdown.customerShareCentavos)
        assertEquals(160_000L, breakdown.companyShareCentavos)

        // Date parsing & formatting
        val fallback = 1_700_000_000_000L
        val parsed = com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("2026-05-15", fallback)
        assertTrue(parsed > fallback)
        assertEquals(fallback, com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("", fallback))
        assertTrue(com.example.model.PisoWifiPartnerHelper.formatShortDate(parsed).contains("2026"))
        assertEquals("—", com.example.model.PisoWifiPartnerHelper.formatShortDate(0L))

        val tOld = com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("2026-04-01")
        val tReset = com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("2026-04-15")
        val tCol = com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("2026-05-01")
        val tRate = com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("2026-05-02")
        val tPay = com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("2026-05-03")

        val collections = listOf(
            com.example.model.PartnerCollectionRecord(
                id = "col_old",
                partnerId = "p1",
                partnerCode = "WFP-1",
                collectedDateMillis = tOld,
                grossSalesCentavos = 200_000L,
                billsCentavos = 50_000L,
                sharePercent = 60.0,
                customerShareCentavos = 90_000L,
                status = "COLLECTED",
                collectorName = "Collector 1"
            ),
            com.example.model.PartnerCollectionRecord(
                id = "col_new",
                partnerId = "p1",
                partnerCode = "WFP-1",
                collectedDateMillis = tCol,
                grossSalesCentavos = 500_000L,
                billsCentavos = 100_000L,
                sharePercent = 60.0,
                customerShareCentavos = 240_000L,
                status = "COLLECTED",
                collectorName = "Collector 1"
            )
        )
        val salesLogs = listOf(
            // Linked duplicate for col_new must be deduplicated
            com.example.model.PartnerSalesLog(
                id = "log_dup",
                partnerId = "p1",
                collectionId = "col_new",
                logDateMillis = tCol,
                grossSalesCentavos = 500_000L,
                billsCentavos = 100_000L,
                sharePercent = 60.0,
                shareEarnedCentavos = 240_000L
            ),
            com.example.model.PartnerSalesLog(
                id = "log_rate",
                partnerId = "p1",
                entryType = "RATE_UPDATE",
                logDateMillis = tRate,
                sharePercent = 65.0,
                notes = "Updated to 65%"
            )
        )
        val payouts = listOf(
            com.example.model.PartnerPayout(
                id = "pay_1",
                partnerId = "p1",
                amountCentavos = 120_000L,
                sharePercent = 65.0,
                paidAtMillis = tPay,
                method = "GCash",
                referenceNumber = "GC-55"
            )
        )

        val fullHistory = com.example.model.PisoWifiPartnerHelper.buildUnifiedPartnerHistory(
            salesLogs = salesLogs,
            payouts = payouts,
            collections = collections,
            resetAtMillis = 0L
        )
        assertEquals(4, fullHistory.size)
        assertFalse(fullHistory.any { it.id == "log_log_dup" })

        val afterReset = com.example.model.PisoWifiPartnerHelper.buildUnifiedPartnerHistory(
            salesLogs = salesLogs,
            payouts = payouts,
            collections = collections,
            resetAtMillis = tReset
        )
        assertEquals(3, afterReset.size)
        assertEquals(listOf("PAYOUT", "RATE_UPDATE", "COLLECTION"), afterReset.map { it.kind })

        // PARTNER_COLLECTOR notifications only show collection and collector approval alerts
        val collectorNotifs = com.example.util.NotificationFilterHelper.filterForWorkspace(
            notifications = listOf(
                com.example.model.AppNotification(id = "n1", recipientId = "col_1", type = "NEW_JOB_PENDING"),
                com.example.model.AppNotification(id = "n2", recipientId = "col_1", type = "COLLECTION_SCHEDULED"),
                com.example.model.AppNotification(id = "n3", recipientId = "col_1", type = "PARTNER_COLLECTION_REPORTED"),
                com.example.model.AppNotification(id = "n4", recipientId = "col_1", type = "JOB_COMPLETED"),
                com.example.model.AppNotification(id = "n5", recipientId = "col_1", type = "PARTNER_COLLECTOR_APPROVED"),
                com.example.model.AppNotification(id = "n6", recipientId = "col_1", type = "PARTNER_COLLECTOR_PENDING")
            ),
            workspaceModeName = "PARTNER_COLLECTOR",
            currentUserId = "col_1"
        )
        assertEquals(listOf("n2", "n3", "n5"), collectorNotifs.map { it.id })

        val custNotifs = com.example.util.NotificationFilterHelper.filterForWorkspace(
            notifications = listOf(
                com.example.model.AppNotification(id = "c1", recipientId = "u1", type = "PARTNER_COLLECTOR_PENDING"),
                com.example.model.AppNotification(id = "c2", recipientId = "u1", type = "PARTNER_COLLECTOR_APPROVED"),
                com.example.model.AppNotification(id = "c3", recipientId = "u1", type = "PARTNER_COLLECTOR_REJECTED"),
                com.example.model.AppNotification(id = "c4", recipientId = "u1", type = "PARTNER_PAYOUT_PAID")
            ),
            workspaceModeName = "CUSTOMER",
            currentUserId = "u1"
        )
        assertEquals(listOf("c4"), custNotifs.map { it.id })
    }

    @Test
    fun `resolveCollectorSaveStatus enforces pending hire for partner manager and approval for admin`() {
        assertEquals(
            "PENDING",
            com.example.model.PisoWifiPartnerHelper.resolveCollectorSaveStatus(
                requestedStatus = "ACTIVE",
                isAdmin = false,
                existingStatus = ""
            )
        )
        assertEquals(
            "PENDING",
            com.example.model.PisoWifiPartnerHelper.resolveCollectorSaveStatus(
                requestedStatus = "ACTIVE",
                isAdmin = false,
                existingStatus = "PENDING"
            )
        )
        assertEquals(
            "SUSPENDED",
            com.example.model.PisoWifiPartnerHelper.resolveCollectorSaveStatus(
                requestedStatus = "SUSPENDED",
                isAdmin = false,
                existingStatus = "ACTIVE"
            )
        )
        assertEquals(
            "PENDING",
            com.example.model.PisoWifiPartnerHelper.resolveCollectorSaveStatus(
                requestedStatus = "PENDING",
                isAdmin = false,
                existingStatus = "REJECTED"
            )
        )
        assertEquals(
            "ACTIVE",
            com.example.model.PisoWifiPartnerHelper.resolveCollectorSaveStatus(
                requestedStatus = "ACTIVE",
                isAdmin = true,
                existingStatus = "PENDING"
            )
        )
        assertEquals(
            "REJECTED",
            com.example.model.PisoWifiPartnerHelper.resolveCollectorSaveStatus(
                requestedStatus = "REJECTED",
                isAdmin = true,
                existingStatus = "PENDING"
            )
        )
    }

    @Test
    fun `language translations support English Tagalog and Bisaya`() {
        assertEquals(com.example.util.AppLanguage.TAGALOG, com.example.util.AppLanguage.fromCode("tl"))
        assertEquals(com.example.util.AppLanguage.TAGALOG, com.example.util.AppLanguage.fromCode("Tagalog"))
        assertEquals(com.example.util.AppLanguage.BISAYA, com.example.util.AppLanguage.fromCode("bis"))
        assertEquals(com.example.util.AppLanguage.BISAYA, com.example.util.AppLanguage.fromCode("cebuano"))
        assertEquals(com.example.util.AppLanguage.ENGLISH, com.example.util.AppLanguage.fromCode("en"))

        val en = com.example.util.AppTranslations.forLanguage(com.example.util.AppLanguage.ENGLISH)
        val tl = com.example.util.AppTranslations.forLanguage(com.example.util.AppLanguage.TAGALOG)
        val bis = com.example.util.AppTranslations.forLanguage(com.example.util.AppLanguage.BISAYA)

        assertNotEquals(en.partnerHistoryTitle, tl.partnerHistoryTitle)
        assertNotEquals(en.partnerHistoryTitle, bis.partnerHistoryTitle)
        assertNotEquals(tl.partnerHistoryTitle, bis.partnerHistoryTitle)
        assertTrue(tl.totalGrossAmountLabel.isNotBlank())
        assertTrue(bis.totalAmountSharedLabel.isNotBlank())
    }

    @Test
    fun `partner history summarizes gross amount and amount shared including derived payout gross`() {
        assertEquals(
            200_000L,
            com.example.model.PisoWifiPartnerHelper.resolvePayoutGrossCentavos(
                amountCentavos = 120_000L,
                sharePercent = 60.0
            )
        )
        assertEquals(
            250_000L,
            com.example.model.PisoWifiPartnerHelper.resolvePayoutGrossCentavos(
                amountCentavos = 120_000L,
                sharePercent = 60.0,
                explicitGrossCentavos = 250_000L
            )
        )

        val tCol = com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("2026-06-01")
        val tPay = com.example.model.PisoWifiPartnerHelper.parseDateIsoToMillis("2026-06-02")
        val history = com.example.model.PisoWifiPartnerHelper.buildUnifiedPartnerHistory(
            salesLogs = emptyList(),
            collections = listOf(
                com.example.model.PartnerCollectionRecord(
                    id = "c1",
                    partnerId = "p1",
                    collectedDateMillis = tCol,
                    grossSalesCentavos = 500_000L,
                    billsCentavos = 100_000L,
                    sharePercent = 60.0,
                    customerShareCentavos = 240_000L,
                    status = "COLLECTED"
                )
            ),
            payouts = listOf(
                com.example.model.PartnerPayout(
                    id = "pay1",
                    partnerId = "p1",
                    amountCentavos = 150_000L,
                    sharePercent = 60.0,
                    paidAtMillis = tPay
                )
            )
        )
        val payoutEntry = history.first { it.kind == "PAYOUT" }
        assertEquals(250_000L, payoutEntry.grossSalesCentavos)
        assertEquals(150_000L, payoutEntry.shareEarnedCentavos)

        val (totalGross, totalShared) = com.example.model.PisoWifiPartnerHelper.summarizeHistoryTotals(history)
        assertEquals(750_000L, totalGross)
        assertEquals(390_000L, totalShared)
    }

    @Test
    fun `technician reschedule or delay returns job order to open jobs board`() {
        assertTrue(
            com.example.util.WorkflowEngine.shouldReturnJobToOpenOnScheduleChange(
                isTechnicianActor = true,
                scheduleStatus = com.example.model.JobScheduleStatus.RESCHEDULED,
                rescheduledByCustomer = false
            )
        )
        assertTrue(
            com.example.util.WorkflowEngine.shouldReturnJobToOpenOnScheduleChange(
                isTechnicianActor = true,
                scheduleStatus = com.example.model.JobScheduleStatus.DELAYED,
                rescheduledByCustomer = false
            )
        )
        assertTrue(
            com.example.util.WorkflowEngine.shouldReturnJobToOpenOnScheduleChange(
                isTechnicianActor = true,
                scheduleStatus = com.example.model.JobScheduleStatus.ON_SCHEDULE,
                rescheduledByCustomer = true
            )
        )
        assertFalse(
            com.example.util.WorkflowEngine.shouldReturnJobToOpenOnScheduleChange(
                isTechnicianActor = true,
                scheduleStatus = com.example.model.JobScheduleStatus.ON_SCHEDULE,
                rescheduledByCustomer = false
            )
        )
        assertFalse(
            com.example.util.WorkflowEngine.shouldReturnJobToOpenOnScheduleChange(
                isTechnicianActor = false,
                scheduleStatus = com.example.model.JobScheduleStatus.RESCHEDULED,
                rescheduledByCustomer = true
            )
        )
    }

    @Test
    fun `pisowifi partners auto match area coverage and filter strictly per partner manager`() {
        val partnerDepts = listOf(
            com.example.model.PartnerDepartment(
                id = "pdept_lapu",
                name = "Lapu-Lapu PisoWiFi",
                coverageAreas = listOf("Lapu-Lapu City", "Mactan"),
                branchId = "br_lapu",
                branchName = "Lapu Hub",
                managerEmails = listOf("lapu.pm@wifast.ph"),
                active = true
            ),
            com.example.model.PartnerDepartment(
                id = "pdept_cebu",
                name = "Cebu PisoWiFi",
                coverageAreas = listOf("Cebu City", "Mandaue City"),
                branchId = "br_cebu",
                branchName = "Cebu Hub",
                managerEmails = listOf("cebu.pm@wifast.ph"),
                active = true
            )
        )
        val branches = listOf(
            com.example.model.Branch(
                id = "br_lapu",
                name = "Lapu Hub",
                cityArea = "Lapu-Lapu City",
                coverageAreas = listOf("Lapu-Lapu City", "Mactan"),
                partnerManagerEmails = listOf("lapu.pm@wifast.ph"),
                active = true
            ),
            com.example.model.Branch(
                id = "br_cebu",
                name = "Cebu Hub",
                cityArea = "Cebu City",
                coverageAreas = listOf("Cebu City", "Mandaue City"),
                partnerManagerEmails = listOf("cebu.pm@wifast.ph"),
                active = true
            )
        )
        val partnerMgrs = listOf(
            com.example.model.ManagerRecord(
                id = "lapu_pm",
                email = "lapu.pm@wifast.ph",
                displayName = "Lapu Partner Mgr",
                status = com.example.model.ManagerStatus.ACTIVE.name,
                managerType = com.example.model.ManagerType.PISOWIFI_PARTNER.name
            ),
            com.example.model.ManagerRecord(
                id = "cebu_pm",
                email = "cebu.pm@wifast.ph",
                displayName = "Cebu Partner Mgr",
                status = com.example.model.ManagerStatus.ACTIVE.name,
                managerType = com.example.model.ManagerType.PISOWIFI_PARTNER.name
            )
        )

        val resolved = com.example.model.PisoWifiPartnerHelper.resolvePartnerAssignmentForArea(
            cityArea = "Mactan",
            partnerDepartments = partnerDepts,
            branches = branches,
            partnerManagers = partnerMgrs
        )
        assertEquals("pdept_lapu", resolved.departmentId)
        assertEquals("br_lapu", resolved.branchId)
        assertEquals("lapu.pm@wifast.ph", resolved.assignedManagerEmail)
        assertEquals("Lapu Partner Mgr", resolved.assignedManagerName)

        val pLapu = com.example.model.PisoWifiPartner(
            id = "p1",
            cityArea = "Mactan",
            departmentId = "pdept_lapu",
            branchId = "br_lapu",
            assignedManagerEmail = "lapu.pm@wifast.ph"
        )
        val pSegregatedToCebu = com.example.model.PisoWifiPartner(
            id = "p2",
            cityArea = "Mactan",
            departmentId = "pdept_lapu",
            branchId = "br_lapu",
            assignedManagerEmail = "cebu.pm@wifast.ph"
        )
        val pAreaFallback = com.example.model.PisoWifiPartner(
            id = "p3",
            cityArea = "Mandaue City",
            departmentId = "",
            branchId = "",
            assignedManagerEmail = ""
        )
        val allPartners = listOf(pLapu, pSegregatedToCebu, pAreaFallback)

        val lapuScoped = com.example.model.PisoWifiPartnerHelper.filterPartnersForPartnerManager(
            managerEmail = "lapu.pm@wifast.ph",
            isAdmin = false,
            partners = allPartners,
            partnerDepartments = partnerDepts,
            branches = branches
        )
        assertEquals(listOf("p1"), lapuScoped.map { it.id })

        val cebuScoped = com.example.model.PisoWifiPartnerHelper.filterPartnersForPartnerManager(
            managerEmail = "cebu.pm@wifast.ph",
            isAdmin = false,
            partners = allPartners,
            partnerDepartments = partnerDepts,
            branches = branches
        )
        assertEquals(listOf("p2", "p3"), cebuScoped.map { it.id })

        val adminAll = com.example.model.PisoWifiPartnerHelper.filterPartnersForPartnerManager(
            managerEmail = "",
            isAdmin = true,
            partners = allPartners,
            partnerDepartments = partnerDepts,
            branches = branches
        )
        assertEquals(3, adminAll.size)
    }

    @Test
    fun `visitor monitor helper computes online idle offline counts filters by platform and formats labels`() {
        val now = 1_800_000_000_000L
        val sessions = listOf(
            com.example.model.VisitorSession(
                id = "web_guest_1",
                sessionId = "web_guest_1",
                visitorName = "Guest Visitor",
                visitorRole = "GUEST",
                platform = "WEB",
                surface = "STOREFRONT",
                activeTab = "public-storefront",
                status = "ONLINE",
                lastSeenAtMillis = now - 8_000L
            ),
            com.example.model.VisitorSession(
                id = "and_cust_1",
                sessionId = "and_cust_1",
                visitorName = "Maria",
                visitorRole = "CUSTOMER",
                platform = "ANDROID",
                surface = "CUSTOMER_WORKSPACE",
                activeTab = "HOME",
                status = "ONLINE",
                lastSeenAtMillis = now - (com.example.model.VisitorMonitorHelper.ONLINE_WINDOW_MILLIS + 10_000L)
            ),
            com.example.model.VisitorSession(
                id = "web_mgr_1",
                sessionId = "web_mgr_1",
                visitorName = "Ops Manager",
                visitorRole = "MANAGER",
                platform = "WEB",
                surface = "MANAGER_WORKSPACE",
                activeTab = "mgr-overview",
                status = "IDLE",
                lastSeenAtMillis = now - 25_000L
            ),
            com.example.model.VisitorSession(
                id = "web_expired_1",
                sessionId = "web_expired_1",
                visitorName = "Expired Web",
                visitorRole = "GUEST",
                platform = "WEB",
                surface = "STOREFRONT",
                status = "ONLINE",
                lastSeenAtMillis = now - (com.example.model.VisitorMonitorHelper.IDLE_WINDOW_MILLIS + 30_000L)
            ),
            com.example.model.VisitorSession(
                id = "and_signed_out",
                sessionId = "and_signed_out",
                visitorName = "Signed Out",
                visitorRole = "CUSTOMER",
                platform = "ANDROID",
                surface = "CUSTOMER_WORKSPACE",
                status = "OFFLINE",
                lastSeenAtMillis = now - 2_000L
            )
        )

        assertEquals("ONLINE", com.example.model.VisitorMonitorHelper.effectiveState(sessions[0], now))
        assertEquals("IDLE", com.example.model.VisitorMonitorHelper.effectiveState(sessions[1], now))
        assertEquals("IDLE", com.example.model.VisitorMonitorHelper.effectiveState(sessions[2], now))
        assertEquals("OFFLINE", com.example.model.VisitorMonitorHelper.effectiveState(sessions[3], now))
        assertEquals("OFFLINE", com.example.model.VisitorMonitorHelper.effectiveState(sessions[4], now))

        val summary = com.example.model.VisitorMonitorHelper.summarize(sessions, now)
        assertEquals(3, summary.liveTotal)
        assertEquals(1, summary.onlineCount)
        assertEquals(2, summary.idleCount)
        assertEquals(2, summary.offlineCount)
        assertEquals(2, summary.webCount)
        assertEquals(1, summary.androidCount)
        assertEquals(1, summary.guestCount)
        assertEquals(1, summary.customerCount)
        assertEquals(1, summary.managerCount)
        assertTrue(summary.topSurfaces.isNotEmpty())

        assertEquals(
            listOf("web_guest_1", "web_mgr_1", "and_cust_1"),
            com.example.model.VisitorMonitorHelper.filterSessions(sessions, "ALL_LIVE", includeOffline = false, nowMillis = now).map { it.id }
        )
        assertEquals(
            listOf("web_guest_1", "web_expired_1"),
            com.example.model.VisitorMonitorHelper.filterSessions(sessions, "GUESTS", includeOffline = true, nowMillis = now).map { it.id }
        )
        assertEquals(
            "Public Storefront • public-storefront",
            com.example.model.VisitorMonitorHelper.formatSurfaceLabel("STOREFRONT", "public-storefront")
        )
        assertEquals("Just now", com.example.model.VisitorMonitorHelper.formatRelativeLastSeen(now - 5_000L, now))
        assertEquals("3m ago", com.example.model.VisitorMonitorHelper.formatRelativeLastSeen(now - 180_000L, now))
    }

    @Test
    fun `web qr encoder matrix for android download url decodes with zxing`() {
        val rows = listOf(
            "111111100110001010111111001111111",
            "100000100100100110101100001000001",
            "101110101011101010001111101011101",
            "101110101011000000100100101011101",
            "101110101000101110001110001011101",
            "100000101100111001110111101000001",
            "111111101010101010101010101111111",
            "000000001010001010111101000000000",
            "101111100111111001110001001111100",
            "010010010110110011111001001101101",
            "010110101110011101001010010010110",
            "010110011111010111111000100011111",
            "101011110101001110001110110111011",
            "100011001010100101100000111000111",
            "001100101011110111001110111111110",
            "001010001101111100100110011011100",
            "011101111101011101001010110110001",
            "110011000110111010111101011101101",
            "010100100000000110100100100110110",
            "010110001100100010011111001111100",
            "001110101011001000110100110111011",
            "101111000011111110001011001001101",
            "101100110101100000110100010000110",
            "100111000111100010011100111100111",
            "100011101110001001010011111110001",
            "000000001010100001010010100010101",
            "111111100100101101000011101010110",
            "100000101101111101110001100011101",
            "101110101000000110001110111111011",
            "101110101000011100100101110011001",
            "101110101001000110101110001101100",
            "100000100110110100100110011011100",
            "111111101010111111000011111100010"
        )
        // Render scaled RGB luminance source with 4-module quiet zone for QRCodeReader
        val n = rows.size
        val scale = 8
        val quiet = 4
        val total = (n + quiet * 2) * scale
        val pixels = IntArray(total * total) { -0x1 }
        for (r in 0 until n) {
            val line = rows[r]
            for (c in 0 until line.length) {
                if (line[c] == '1') {
                    val y0 = (r + quiet) * scale
                    val x0 = (c + quiet) * scale
                    for (dy in 0 until scale) {
                        for (dx in 0 until scale) {
                            pixels[(y0 + dy) * total + (x0 + dx)] = -0x1000000
                        }
                    }
                }
            }
        }
        val source = com.google.zxing.RGBLuminanceSource(total, total, pixels)
        val bitmap = com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))
        val decoded = com.google.zxing.qrcode.QRCodeReader().decode(bitmap)
        assertEquals("https://wifast-hub.web.app/download-android", decoded.text)
    }

    @Test
    fun `legacy gen-lang-client invite links automatically upgrade to wifast-hub web app`() {
        assertEquals(
            "https://wifast-hub.web.app?ref=WFA3EGQ4FC",
            com.example.model.AffiliateCodeHelper.buildInviteLink(
                code = "WFA3EGQ4FC",
                targetType = com.example.model.AffiliateReferralType.APP_DOWNLOAD,
                customAppBaseUrl = "https://gen-lang-client-0101998663.web.app",
                customProductBaseUrl = "https://gen-lang-client-0101998663.web.app/product"
            )
        )
        assertEquals(
            "https://wifast-hub.web.app?ref=WFA3EGQ4FC&type=repair",
            com.example.model.AffiliateCodeHelper.buildInviteLink(
                code = "WFA3EGQ4FC",
                targetType = com.example.model.AffiliateReferralType.REPAIR_JOB,
                customAppBaseUrl = "https://gen-lang-client-0101998663.web.app",
                customProductBaseUrl = "https://gen-lang-client-0101998663.web.app/product"
            )
        )
        assertEquals(
            "https://wifast-hub.web.app/product?ref=WFA3EGQ4FC&type=product",
            com.example.model.AffiliateCodeHelper.buildInviteLink(
                code = "WFA3EGQ4FC",
                targetType = com.example.model.AffiliateReferralType.PRODUCT_ORDER,
                customAppBaseUrl = "https://gen-lang-client-0101998663.web.app",
                customProductBaseUrl = "https://gen-lang-client-0101998663.web.app/product"
            )
        )
    }

    @Test
    fun `notification beep presets strictly play once and announcement popup targets roles within 5s window`() {
        assertEquals(1L, com.example.model.PlatformSettings().notificationBeepRepeat)
        com.example.model.NotificationBeepPreset.entries.forEach { preset ->
            assertEquals("Preset ${preset.name} must play once only", 1L, preset.defaultRepeat)
        }

        assertEquals(
            "ca-pub-1234567890123456",
            com.example.model.AnnouncementHelper.normalizeAdSenseClientId("pub-1234567890123456")
        )
        assertEquals("", com.example.model.AnnouncementHelper.normalizeAdSenseClientId("invalid-id"))
        assertEquals("9876543210", com.example.model.AnnouncementHelper.normalizeAdSenseSlotId(" 9876543210 "))

        assertEquals(5_000L, com.example.model.AnnouncementHelper.POPUP_DURATION_MS)
        val now = 1_800_000_000_000L
        val ann = com.example.model.Announcement(
            id = "ann_android_1",
            title = "Dispatch Update",
            message = "All branches open today.",
            targetRoles = listOf("CUSTOMER", "TECHNICIAN", "MANAGER"),
            active = true,
            createdAtMillis = now - 1_500L
        )
        assertTrue(
            com.example.model.AnnouncementHelper.shouldShowPopup(
                announcement = ann,
                workspaceModeName = "CUSTOMER",
                isManager = false,
                seenIds = emptySet(),
                sessionStartedAtMillis = now - 5_000L,
                nowMillis = now
            )
        )
        assertTrue(
            com.example.model.AnnouncementHelper.shouldShowPopup(
                announcement = ann,
                workspaceModeName = "TECHNICIAN",
                isManager = false,
                seenIds = emptySet(),
                sessionStartedAtMillis = now - 5_000L,
                nowMillis = now
            )
        )
        assertTrue(
            com.example.model.AnnouncementHelper.shouldShowPopup(
                announcement = ann,
                workspaceModeName = "MANAGER",
                isManager = true,
                seenIds = emptySet(),
                sessionStartedAtMillis = now - 5_000L,
                nowMillis = now
            )
        )
        assertTrue(
            com.example.model.AnnouncementHelper.shouldShowPopup(
                announcement = ann,
                workspaceModeName = "PARTNER_MANAGER",
                isManager = false,
                seenIds = emptySet(),
                sessionStartedAtMillis = now - 5_000L,
                nowMillis = now
            )
        )
        assertTrue(
            com.example.model.AnnouncementHelper.shouldShowPopup(
                announcement = ann,
                workspaceModeName = "PARTNER_COLLECTOR",
                isManager = false,
                seenIds = emptySet(),
                sessionStartedAtMillis = now - 5_000L,
                nowMillis = now
            )
        )
        assertFalse(
            com.example.model.AnnouncementHelper.shouldShowPopup(
                announcement = ann,
                workspaceModeName = "ADMIN",
                isManager = false,
                seenIds = emptySet(),
                sessionStartedAtMillis = now - 5_000L,
                nowMillis = now
            )
        )
        assertFalse(
            com.example.model.AnnouncementHelper.shouldShowPopup(
                announcement = ann,
                workspaceModeName = "CUSTOMER",
                isManager = false,
                seenIds = setOf("ann_android_1"),
                sessionStartedAtMillis = now - 5_000L,
                nowMillis = now
            )
        )

        // Single-workspace checkbox targeting (e.g. Managers only must NOT show in Customer workspace even if user has isManager=true)
        val mgrOnly = ann.copy(id = "ann_mgr_only", targetRoles = listOf("MANAGER"))
        assertFalse(
            com.example.model.AnnouncementHelper.doesTargetWorkspace(
                announcement = mgrOnly,
                workspaceModeName = "CUSTOMER",
                isManager = true
            )
        )
        assertTrue(
            com.example.model.AnnouncementHelper.doesTargetWorkspace(
                announcement = mgrOnly,
                workspaceModeName = "MANAGER",
                isManager = true
            )
        )

        // Live arrival ignores client clock skew
        val skewedLive = ann.copy(id = "ann_skewed", createdAtMillis = now - 600_000L)
        assertTrue(
            com.example.model.AnnouncementHelper.shouldShowPopup(
                announcement = skewedLive,
                workspaceModeName = "TECHNICIAN",
                isLiveArrival = true,
                seenIds = emptySet(),
                sessionStartedAtMillis = now,
                nowMillis = now
            )
        )
    }
}




