package com.example

import com.example.model.CommissionEntry
import com.example.model.JobStatus
import com.example.model.RepairCategories
import com.example.model.RepairJob
import com.example.util.CommissionCalculator
import com.example.util.CsvReportGenerator
import com.example.util.CurrencyFormatter
import com.example.util.WorkflowEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
