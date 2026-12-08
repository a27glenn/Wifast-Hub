const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CUSTOMER_UID = "cust_maria_01";
const TECH_UID = "tech_juan_02";
const OTHER_UID = "other_pedro_03";
const ADMIN_UID = "admin_glenn_04";
const ADMIN_EMAIL = "a27glenn@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const past = (ms = 5000) => new Date(Date.now() - ms);

function baseJobPayload(overrides = {}) {
  return {
    jobCode: "WF-2026-1001",
    customerId: CUSTOMER_UID,
    customerName: "Maria Santos",
    category: "PisoWiFi repair",
    deviceModel: "PisoWiFi V5 Orange Pi PC",
    problemDescription: "No portal screen and coin slot stops counting after 2 coins.",
    cityArea: "Quezon City, Metro Manila",
    preferredSchedule: "Tomorrow 2:00 PM",
    status: "OPEN",
    technicianId: "",
    technicianName: "",
    activeQuotationId: "",
    quotedLaborCentavos: 0,
    quotedPartsCentavos: 0,
    quotedTravelCentavos: 0,
    quotedOtherCentavos: 0,
    quotedTotalCentavos: 0,
    paymentStatus: "UNPAID",
    paidAmountCentavos: 0,
    commissionRatePercent: 20,
    commissionCentavos: 0,
    technicianEarningsCentavos: 0,
    hasReview: false,
    memberUids: [CUSTOMER_UID],
    latestNotes: "",
    createdAt: past(10000),
    updatedAt: past(10000),
    ...overrides,
  };
}

async function seedAdminDoc(uid = ADMIN_UID) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(uid).set({
      uid,
      email: ADMIN_EMAIL,
      displayName: "WiFast Admin",
      createdAt: past(20000),
    });
  });
}

async function seedApprovedTech(techId = TECH_UID) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("technicians").doc(techId).set({
      techId,
      displayName: "Juan Dela Cruz",
      serviceArea: "Quezon City & Caloocan",
      specialties: ["PisoWiFi repair", "Coinslot repair"],
      bio: "8 years PisoWiFi & micro-soldering specialist",
      approvalStatus: "APPROVED",
      ratingAvg: 0,
      ratingCount: 0,
      completedJobsCount: 0,
      lastReviewJobId: "",
      createdAt: past(20000),
      updatedAt: past(20000),
    });
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("repair_jobs").where("customerId", "==", CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("payments").where("customerId", "==", CUSTOMER_UID).get());
});

test("User profile isolation and anti-admin-escalation", async () => {
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  // Customer cannot self-assign ADMIN role
  await assertFails(
    custDb.collection("users").doc(CUSTOMER_UID).set({
      uid: CUSTOMER_UID,
      email: "maria@example.com",
      displayName: "Maria Santos",
      phone: "09171234567",
      address: "123 Commonwealth Ave",
      city: "Quezon City",
      role: "ADMIN",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Valid customer profile create succeeds
  await assertSucceeds(
    custDb.collection("users").doc(CUSTOMER_UID).set({
      uid: CUSTOMER_UID,
      email: "maria@example.com",
      displayName: "Maria Santos",
      phone: "09171234567",
      address: "123 Commonwealth Ave",
      city: "Quezon City",
      role: "CUSTOMER",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Another user cannot read Maria's PII profile
  await assertFails(otherDb.collection("users").doc(CUSTOMER_UID).get());

  // Customer cannot escalate to ADMIN via update
  await assertFails(
    custDb.collection("users").doc(CUSTOMER_UID).update({
      role: "ADMIN",
      updatedAt: past(1000),
    })
  );
});

test("Email spoofing test: unverified bootstrap admin email is rejected", async () => {
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(
    spoofAdminDb.collection("platform_settings").doc("config").set({
      commissionRatePercent: 10,
      paymentMethods: ["Cash", "GCash"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "Fake",
      gcashMerchantNumber: "09170000000",
      updatedBy: "spoof_uid",
      updatedAt: past(),
    })
  );

  const realAdminDb = testEnv.authenticatedContext("real_admin_uid", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    realAdminDb.collection("platform_settings").doc("config").set({
      commissionRatePercent: 20,
      paymentMethods: ["Cash", "GCash", "Bank Transfer"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast Network",
      gcashMerchantNumber: "09171112222",
      updatedBy: "real_admin_uid",
      updatedAt: past(),
    })
  );
});

test("Technician registration, PII isolation, and unapproved job block", async () => {
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  // Cannot self-approve on create
  await assertFails(
    techDb.collection("technicians").doc(TECH_UID).set({
      techId: TECH_UID,
      displayName: "Juan Dela Cruz",
      serviceArea: "Quezon City",
      specialties: ["PisoWiFi repair"],
      bio: "Tech",
      approvalStatus: "APPROVED",
      ratingAvg: 0,
      ratingCount: 0,
      completedJobsCount: 0,
      lastReviewJobId: "",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Valid PENDING registration + private verification doc succeed
  await assertSucceeds(
    techDb.collection("technicians").doc(TECH_UID).set({
      techId: TECH_UID,
      displayName: "Juan Dela Cruz",
      serviceArea: "Quezon City",
      specialties: ["PisoWiFi repair"],
      bio: "Experienced technician",
      approvalStatus: "PENDING",
      ratingAvg: 0,
      ratingCount: 0,
      completedJobsCount: 0,
      lastReviewJobId: "",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  await assertSucceeds(
    techDb.collection("technicians").doc(TECH_UID).collection("private").doc("verification").set({
      techId: TECH_UID,
      phone: "09181234567",
      address: "45 Katipunan Ave",
      govIdType: "UMID",
      govIdNumber: "1234-5678-9012",
      verificationDocBase64: "data:image/jpeg;base64,abc123",
      rejectionReason: "",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Other user cannot read private verification PII
  await assertFails(
    otherDb.collection("technicians").doc(TECH_UID).collection("private").doc("verification").get()
  );

  // Unapproved technician cannot list OPEN jobs
  await assertFails(
    techDb.collection("repair_jobs").where("status", "==", "OPEN").get()
  );
});

test("End-to-end repair job lifecycle, atomic contact unlock, quotation, commission math, payment & review", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  // 1. Customer creates job + private contact
  await assertSucceeds(
    custDb.collection("repair_jobs").doc("job_1").set(baseJobPayload())
  );
  await assertSucceeds(
    custDb.collection("repair_jobs").doc("job_1").collection("private").doc("contact").set({
      jobId: "job_1",
      customerId: CUSTOMER_UID,
      contactPhone: "09171234567",
      fullAddress: "123 Commonwealth Ave, Brgy Holy Spirit, QC",
      memberUids: [CUSTOMER_UID],
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );

  // Unrelated user cannot read job or unfiltered list
  await assertFails(otherDb.collection("repair_jobs").doc("job_1").get());
  await assertFails(otherDb.collection("repair_jobs").get());

  // 2. Approved tech lists OPEN jobs and atomically accepts job_1 + unlocks contact
  await assertSucceeds(
    techDb.collection("repair_jobs").where("status", "==", "OPEN").get()
  );

  const acceptBatch = techDb.batch();
  acceptBatch.update(techDb.collection("repair_jobs").doc("job_1"), {
    status: "ACCEPTED",
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    memberUids: [CUSTOMER_UID, TECH_UID],
    latestNotes: "On my way for inspection.",
    updatedAt: past(4000),
  });
  acceptBatch.update(techDb.collection("repair_jobs").doc("job_1").collection("private").doc("contact"), {
    memberUids: [CUSTOMER_UID, TECH_UID],
    updatedAt: past(4000),
  });
  await assertSucceeds(acceptBatch.commit());

  // Tech can now read customer private contact
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_1").collection("private").doc("contact").get()
  );

  // 3. Tech advances to INSPECTION and submits Quotation v1
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_1").update({
      status: "INSPECTION",
      latestNotes: "Inspecting Orange Pi power rail.",
      updatedAt: past(3000),
    })
  );

  // Quotation with mismatched total must fail
  await assertFails(
    techDb.collection("repair_jobs").doc("job_1").collection("quotations").doc("q_bad").set({
      jobId: "job_1",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      version: 1,
      laborCentavos: 100000,
      partsCentavos: 50000,
      travelCentavos: 10000,
      otherCentavos: 0,
      totalCentavos: 999999,
      notes: "Replace board capacitor and coinslot sensor",
      estimatedCompletion: "Same day (3 hours)",
      approvalStatus: "PENDING",
      rejectionReason: "",
      memberUids: [CUSTOMER_UID, TECH_UID],
      createdAt: past(2500),
      updatedAt: past(2500),
    })
  );

  // Valid quotation succeeds: Labor P1,000 + Parts P500 + Travel P100 = P1,600 (in centavos)
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_1").collection("quotations").doc("q_1").set({
      jobId: "job_1",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      version: 1,
      laborCentavos: 100000,
      partsCentavos: 50000,
      travelCentavos: 10000,
      otherCentavos: 0,
      totalCentavos: 160000,
      notes: "Replace power regulator & coinslot optical sensor",
      estimatedCompletion: "Same day (3 hours)",
      approvalStatus: "PENDING",
      rejectionReason: "",
      memberUids: [CUSTOMER_UID, TECH_UID],
      createdAt: past(2500),
      updatedAt: past(2500),
    })
  );

  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_1").update({
      status: "AWAITING_APPROVAL",
      activeQuotationId: "q_1",
      quotedLaborCentavos: 100000,
      quotedPartsCentavos: 50000,
      quotedTravelCentavos: 10000,
      quotedOtherCentavos: 0,
      quotedTotalCentavos: 160000,
      commissionRatePercent: 20,
      commissionCentavos: 20000,
      technicianEarningsCentavos: 140000,
      latestNotes: "Quotation submitted for customer approval.",
      updatedAt: past(2400),
    })
  );

  // Tech CANNOT skip customer approval straight to IN_PROGRESS
  await assertFails(
    techDb.collection("repair_jobs").doc("job_1").update({
      status: "IN_PROGRESS",
      updatedAt: past(2300),
    })
  );

  // 4. Customer approves quotation
  await assertSucceeds(
    custDb.collection("repair_jobs").doc("job_1").collection("quotations").doc("q_1").update({
      approvalStatus: "APPROVED",
      updatedAt: past(2200),
    })
  );
  await assertSucceeds(
    custDb.collection("repair_jobs").doc("job_1").update({
      status: "APPROVED",
      latestNotes: "Customer approved quotation.",
      updatedAt: past(2200),
    })
  );

  // 5. Tech progresses to IN_PROGRESS -> COMPLETED
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_1").update({
      status: "IN_PROGRESS",
      updatedAt: past(2000),
    })
  );
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_1").update({
      status: "COMPLETED",
      latestNotes: "Testing passed, PisoWiFi online.",
      updatedAt: past(1800),
    })
  );

  // 6. Commission ledger: wrong math (charging 20% on total instead of labor only) must FAIL
  await assertFails(
    techDb.collection("commission_ledger").doc("job_1").set({
      jobId: "job_1",
      jobCode: "WF-2026-1001",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      category: "PisoWiFi repair",
      laborCentavos: 100000,
      partsCentavos: 50000,
      travelCentavos: 10000,
      otherCentavos: 0,
      totalCustomerChargeCentavos: 160000,
      commissionRatePercent: 20,
      commissionCentavos: 32000, // INVALID! 20% of 160k instead of 100k labor
      technicianLaborEarningsCentavos: 68000,
      technicianTotalPayableCentavos: 128000,
      settlementStatus: "UNSETTLED",
      payoutRequestId: "",
      createdAt: past(1700),
      updatedAt: past(1700),
    })
  );

  // Exact commission (20% of P1,000 labor = P200) succeeds
  await assertSucceeds(
    techDb.collection("commission_ledger").doc("job_1").set({
      jobId: "job_1",
      jobCode: "WF-2026-1001",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      category: "PisoWiFi repair",
      laborCentavos: 100000,
      partsCentavos: 50000,
      travelCentavos: 10000,
      otherCentavos: 0,
      totalCustomerChargeCentavos: 160000,
      commissionRatePercent: 20,
      commissionCentavos: 20000,
      technicianLaborEarningsCentavos: 80000,
      technicianTotalPayableCentavos: 140000,
      settlementStatus: "UNSETTLED",
      payoutRequestId: "",
      createdAt: past(1700),
      updatedAt: past(1700),
    })
  );

  // 7. Customer cannot mark payment VERIFIED directly; must submit PENDING_VERIFICATION
  await assertFails(
    custDb.collection("payments").doc("pay_1").set({
      jobId: "job_1",
      jobCode: "WF-2026-1001",
      customerId: CUSTOMER_UID,
      customerName: "Maria Santos",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      amountCentavos: 160000,
      method: "GCash",
      referenceNumber: "GC-998877",
      receiptImageBase64: "",
      verificationStatus: "VERIFIED",
      verifiedBy: CUSTOMER_UID,
      notes: "Paid",
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );

  await assertSucceeds(
    custDb.collection("payments").doc("pay_1").set({
      jobId: "job_1",
      jobCode: "WF-2026-1001",
      customerId: CUSTOMER_UID,
      customerName: "Maria Santos",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      amountCentavos: 160000,
      method: "GCash",
      referenceNumber: "GC-998877",
      receiptImageBase64: "",
      verificationStatus: "PENDING_VERIFICATION",
      verifiedBy: "",
      notes: "Sent via GCash",
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );

  // Admin verifies payment
  await assertSucceeds(
    adminDb.collection("payments").doc("pay_1").update({
      verificationStatus: "VERIFIED",
      verifiedBy: ADMIN_UID,
      updatedAt: past(1400),
    })
  );

  // 8. Customer confirms job and submits atomic review + technician rating update
  await assertSucceeds(
    custDb.collection("repair_jobs").doc("job_1").update({
      status: "CUSTOMER_CONFIRMED",
      updatedAt: past(1300),
    })
  );

  const reviewBatch = custDb.batch();
  reviewBatch.set(custDb.collection("reviews").doc("job_1"), {
    jobId: "job_1",
    jobCode: "WF-2026-1001",
    customerId: CUSTOMER_UID,
    customerName: "Maria Santos",
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    rating: 5,
    comment: "Fast and clean PisoWiFi repair!",
    adminEditAuthorized: false,
    createdAt: past(1200),
    updatedAt: past(1200),
  });
  reviewBatch.update(custDb.collection("repair_jobs").doc("job_1"), {
    hasReview: true,
    updatedAt: past(1200),
  });
  reviewBatch.update(custDb.collection("technicians").doc(TECH_UID), {
    ratingAvg: 5,
    ratingCount: 1,
    lastReviewJobId: "job_1",
    updatedAt: past(1200),
  });
  await assertSucceeds(reviewBatch.commit());
});

test("Admin policy toggle allows technician to start work from QUOTATION_SUBMITTED when approval not required", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("platform_settings").doc("config").set({
      commissionRatePercent: 20,
      paymentMethods: ["Cash", "GCash"],
      requireCustomerQuotationApproval: false,
      gcashMerchantName: "WiFast Network",
      gcashMerchantNumber: "09171112222",
      updatedBy: ADMIN_UID,
      updatedAt: past(),
    })
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("repair_jobs").doc("job_2").set(baseJobPayload({
      status: "QUOTATION_SUBMITTED",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      memberUids: [CUSTOMER_UID, TECH_UID],
    }));
  });

  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_2").update({
      status: "IN_PROGRESS",
      latestNotes: "Starting work under pre-approved policy.",
      updatedAt: past(1000),
    })
  );
});

test("Verified technician live location update and public review listing succeed while blocking self-rating tamper", async () => {
  await seedApprovedTech();

  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();

  // Approved tech can share live GPS location
  await assertSucceeds(
    techDb.collection("technicians").doc(TECH_UID).update({
      latitude: 14.676,
      longitude: 121.0437,
      locationLabel: "Quezon City Hub",
      locationUpdatedAt: past(500),
      updatedAt: past(500),
    })
  );

  // Tech still cannot tamper with ratingAvg alongside location
  await assertFails(
    techDb.collection("technicians").doc(TECH_UID).update({
      latitude: 14.676,
      longitude: 121.0437,
      ratingAvg: 5,
      updatedAt: past(400),
    })
  );

  // Customer can book a repair with explicit date & coordinates
  await assertSucceeds(
    custDb.collection("repair_jobs").doc("job_dated").set({
      ...baseJobPayload(),
      preferredSchedule: "Nov 26, 2026 • Afternoon (1:00 PM - 5:00 PM)",
      preferredDateMillis: 1795651200000,
      customerLatitude: 14.6507,
      customerLongitude: 121.0493,
    })
  );

  // Customer browsing verified technician profile can list reviews for that technician
  await assertSucceeds(
    custDb.collection("reviews").where("technicianId", "==", TECH_UID).get()
  );
});

test("Admin provisions managers who can monitor customers, technicians, and jobs without admin write privileges", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  const managerEmail = "manager.ops@wifast.ph";
  const managerDocId = "manager_ops_wifast_ph";

  // Non-admin cannot create manager records
  await assertFails(
    custDb.collection("managers").doc(managerDocId).set({
      email: managerEmail,
      displayName: "Ops Manager",
      notes: "Metro Manila",
      status: "ACTIVE",
      createdBy: CUSTOMER_UID,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Admin creates ACTIVE manager record
  await assertSucceeds(
    adminDb.collection("managers").doc(managerDocId).set({
      email: managerEmail,
      displayName: "Ops Manager",
      notes: "Metro Manila",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Seed customer & job for monitoring
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(CUSTOMER_UID).set({
      uid: CUSTOMER_UID,
      email: "maria@example.com",
      displayName: "Maria Santos",
      phone: "09171234567",
      address: "123 Commonwealth Ave",
      city: "Quezon City",
      role: "CUSTOMER",
      createdAt: past(10000),
      updatedAt: past(10000),
    });
    await ctx.firestore().collection("repair_jobs").doc("job_mon").set(baseJobPayload());
  });

  // Unverified manager email token is denied
  const unverifiedMgrDb = testEnv.authenticatedContext("mgr_unverified", {
    email: managerEmail,
    email_verified: false,
  }).firestore();
  await assertFails(unverifiedMgrDb.collection("users").get());

  // Verified manager can read own manager record and monitor users, technicians, and repair_jobs
  const mgrDb = testEnv.authenticatedContext("mgr_uid_01", {
    email: managerEmail,
    email_verified: true,
  }).firestore();
  await assertSucceeds(mgrDb.collection("managers").doc(managerDocId).get());
  await assertSucceeds(
    mgrDb.collection("users").doc("mgr_uid_01").set({
      uid: "mgr_uid_01",
      email: managerEmail,
      displayName: "Ops Manager",
      phone: "",
      address: "",
      city: "",
      role: "MANAGER",
      createdAt: past(),
      updatedAt: past(),
    })
  );
  await assertSucceeds(mgrDb.collection("users").get());
  await assertSucceeds(mgrDb.collection("technicians").get());
  await assertSucceeds(mgrDb.collection("repair_jobs").get());

  // Manager CANNOT mutate admin settings, but CAN suspend/update technician status
  await assertFails(
    mgrDb.collection("platform_settings").doc("config").set({
      commissionRatePercent: 5,
      paymentMethods: ["Cash"],
      requireCustomerQuotationApproval: false,
      gcashMerchantName: "Test",
      gcashMerchantNumber: "0917",
      updatedBy: "mgr_uid_01",
      updatedAt: past(),
    })
  );
  await assertSucceeds(
    mgrDb.collection("technicians").doc(TECH_UID).update({
      approvalStatus: "SUSPENDED",
      updatedAt: past(),
    })
  );
});

test("Admin can create and edit repair categories and other services while non-admins can only read", async () => {
  await seedAdminDoc();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // Customer cannot create category
  await assertFails(
    custDb.collection("repair_categories").doc("cat_solar").set({
      name: "Solar Inverter Setup",
      description: "Hybrid solar setup",
      serviceType: "OTHER_SERVICE",
      active: true,
      sortOrder: 10,
      updatedBy: CUSTOMER_UID,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Admin creates category and edits it
  await assertSucceeds(
    adminDb.collection("repair_categories").doc("cat_solar").set({
      name: "Solar Inverter Setup",
      description: "Hybrid solar & battery backup",
      serviceType: "OTHER_SERVICE",
      active: true,
      sortOrder: 10,
      updatedBy: ADMIN_UID,
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );

  await assertSucceeds(
    adminDb.collection("repair_categories").doc("cat_solar").update({
      name: "Solar & UPS Backup Service",
      active: true,
      updatedBy: ADMIN_UID,
      updatedAt: past(1000),
    })
  );

  // Customer can list categories
  await assertSucceeds(custDb.collection("repair_categories").get());
});

test("Assigned technician can update customer-rescheduled job schedule, add delay/reschedule remarks, and mark approved job completed", async () => {
  await seedApprovedTech();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("repair_jobs").doc("job_sched").set(baseJobPayload({
      status: "APPROVED",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      memberUids: [CUSTOMER_UID, TECH_UID],
      customerLatitude: 14.6507,
      customerLongitude: 121.0493,
    }));
  });

  // Unassigned user cannot modify schedule or remarks
  await assertFails(
    otherDb.collection("repair_jobs").doc("job_sched").update({
      scheduleStatus: "DELAYED",
      scheduleRemarks: "Unauthorized tamper",
      updatedAt: past(1000),
    })
  );

  // Assigned technician updates schedule due to customer reschedule and adds remarks
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_sched").update({
      preferredDateMillis: 1795737600000,
      preferredSchedule: "Nov 27, 2026 • Afternoon (1PM-5PM)",
      scheduleStatus: "RESCHEDULED",
      scheduleRemarks: "Customer requested afternoon slot due to work.",
      rescheduledByCustomer: true,
      latestNotes: "[Rescheduled] Rescheduled by customer • Afternoon",
      updatedAt: past(900),
    })
  );

  // Assigned technician can add DELAYED remarks
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_sched").update({
      scheduleStatus: "DELAYED",
      scheduleRemarks: "Heavy rain delay on Commonwealth Ave; ETA +30 mins.",
      updatedAt: past(800),
    })
  );

  // Assigned technician can mark APPROVED job as COMPLETED when work is done
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_sched").update({
      status: "COMPLETED",
      latestNotes: "Repair completed and tested.",
      updatedAt: past(700),
    })
  );
});

test("Primary admin a27glenn@gmail.com manages co-admins, and co-admins manage categories and jobs but cannot promote co-admins", async () => {
  await seedAdminDoc();
  const primaryAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const coAdminEmail = "lead.coadmin@wifast.ph";
  const coAdminDocId = "lead_coadmin_wifast_ph";
  const coAdminUid = "co_admin_uid_01";
  const coAdminDb = testEnv.authenticatedContext(coAdminUid, {
    email: coAdminEmail,
    email_verified: true,
  }).firestore();
  const mgrDb = testEnv.authenticatedContext("mgr_uid_01", {
    email: "manager@wifast.ph",
    email_verified: true,
  }).firestore();

  // Manager cannot create a co-admin
  await assertFails(
    mgrDb.collection("co_admins").doc(coAdminDocId).set({
      email: coAdminEmail,
      displayName: "Lead Co-Admin",
      notes: "Operations",
      status: "ACTIVE",
      createdBy: "mgr_uid_01",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Primary admin creates ACTIVE co-admin
  await assertSucceeds(
    primaryAdminDb.collection("co_admins").doc(coAdminDocId).set({
      email: coAdminEmail,
      displayName: "Lead Co-Admin",
      notes: "National Operations",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Co-admin creates their CO_ADMIN user profile and manages repair categories
  await assertSucceeds(
    coAdminDb.collection("users").doc(coAdminUid).set({
      uid: coAdminUid,
      email: coAdminEmail,
      displayName: "Lead Co-Admin",
      phone: "",
      address: "",
      city: "Manila",
      role: "CO_ADMIN",
      createdAt: past(),
      updatedAt: past(),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("repair_categories").doc("cat_fiber").set({
      name: "Fiber Patch Repair",
      description: "FTTH fiber splicing",
      serviceType: "OTHER_SERVICE",
      active: true,
      sortOrder: 12,
      updatedBy: coAdminUid,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Co-admin CANNOT create another co-admin (reserved for a27glenn@gmail.com)
  await assertFails(
    coAdminDb.collection("co_admins").doc("second_coadmin_gmail_com").set({
      email: "second.coadmin@gmail.com",
      displayName: "Rogue Co-Admin",
      notes: "",
      status: "ACTIVE",
      createdBy: coAdminUid,
      createdAt: past(),
      updatedAt: past(),
    })
  );
});

test("Customer, technician, manager, and admin can send direct and support text messages while blocking outsiders", async () => {
  await seedAdminDoc();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  const dmConvId = `dm_${CUSTOMER_UID}_${TECH_UID}`;
  await assertSucceeds(
    custDb.collection("conversations").doc(dmConvId).set({
      channelType: "DIRECT",
      participantIds: [CUSTOMER_UID, TECH_UID],
      participantNames: { [CUSTOMER_UID]: "Maria Santos", [TECH_UID]: "Juan Dela Cruz" },
      participantRoles: { [CUSTOMER_UID]: "CUSTOMER", [TECH_UID]: "TECHNICIAN" },
      subject: "PisoWiFi inquiry",
      relatedJobId: "",
      lastMessageText: "Hello Juan, are you available today?",
      lastSenderId: CUSTOMER_UID,
      lastSenderName: "Maria Santos",
      unreadBy: [TECH_UID],
      createdAt: past(2000),
      updatedAt: past(2000),
    })
  );

  await assertSucceeds(
    custDb.collection("conversations").doc(dmConvId).collection("messages").doc("m1").set({
      conversationId: dmConvId,
      senderId: CUSTOMER_UID,
      senderName: "Maria Santos",
      senderRole: "CUSTOMER",
      text: "Hello Juan, are you available today?",
      attachmentBase64: "",
      participantIds: [CUSTOMER_UID, TECH_UID],
      readBy: [CUSTOMER_UID],
      createdAt: past(1500),
    })
  );

  await assertSucceeds(
    techDb.collection("conversations").doc(dmConvId).collection("messages").doc("m2").set({
      conversationId: dmConvId,
      senderId: TECH_UID,
      senderName: "Juan Dela Cruz",
      senderRole: "TECHNICIAN",
      text: "Yes ma'am, I can visit at 2 PM.",
      attachmentBase64: "",
      participantIds: [CUSTOMER_UID, TECH_UID],
      readBy: [TECH_UID],
      createdAt: past(1000),
    })
  );

  // Outsider cannot read or write to direct conversation
  await assertFails(outsiderDb.collection("conversations").doc(dmConvId).get());
  await assertFails(
    outsiderDb.collection("conversations").doc(dmConvId).collection("messages").get()
  );

  // Customer creates SUPPORT thread and Primary Admin replies
  const supportConvId = `support_${CUSTOMER_UID}`;
  await assertSucceeds(
    custDb.collection("conversations").doc(supportConvId).set({
      channelType: "SUPPORT",
      participantIds: [CUSTOMER_UID],
      participantNames: { [CUSTOMER_UID]: "Maria Santos" },
      participantRoles: { [CUSTOMER_UID]: "CUSTOMER" },
      subject: "WiFast Support",
      relatedJobId: "",
      lastMessageText: "Need help with my booking receipt.",
      lastSenderId: CUSTOMER_UID,
      lastSenderName: "Maria Santos",
      unreadBy: ["SUPPORT_TEAM"],
      createdAt: past(1000),
      updatedAt: past(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("conversations").doc(supportConvId).collection("messages").doc("sup_reply").set({
      conversationId: supportConvId,
      senderId: ADMIN_UID,
      senderName: "WiFast Admin",
      senderRole: "ADMIN",
      text: "We checked your GCash receipt and verified it.",
      attachmentBase64: "",
      participantIds: [CUSTOMER_UID, ADMIN_UID],
      readBy: [ADMIN_UID],
      createdAt: past(500),
    })
  );
});

test("Technicians and managers can upload profile photos, sync manager UID, and exchange direct messages", async () => {
  await seedAdminDoc();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const mgrUid = "mgr_uid_1";
  const mgrEmail = "manager.ops@wifast.ph";
  const mgrId = "manager_ops_wifast_ph";
  const mgrDb = testEnv.authenticatedContext(mgrUid, {
    email: mgrEmail,
    email_verified: true,
  }).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const tech2Uid = "tech_uid_2";
  const tech2Db = testEnv.authenticatedContext(tech2Uid).firestore();

  await assertSucceeds(
    adminDb.collection("managers").doc(mgrId).set({
      email: mgrEmail,
      displayName: "Ops Manager",
      notes: "Luzon dispatch",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(4000),
      updatedAt: past(4000),
    })
  );

  // Manager syncs own uid & uploads profile photo, but cannot elevate status or overwrite createdBy
  await assertSucceeds(
    mgrDb.collection("managers").doc(mgrId).update({
      uid: mgrUid,
      photoBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      updatedAt: past(3000),
    })
  );
  await assertFails(
    mgrDb.collection("managers").doc(mgrId).update({
      createdBy: mgrUid,
      updatedAt: past(2500),
    })
  );

  // Technician creates profile with photoBase64 and updates photoBase64
  await assertSucceeds(
    techDb.collection("technicians").doc(TECH_UID).set({
      techId: TECH_UID,
      displayName: "Juan Tech",
      serviceArea: "Quezon City",
      specialties: ["PisoWiFi repair"],
      bio: "PisoWiFi & LAN specialist",
      approvalStatus: "PENDING",
      ratingAvg: 0,
      ratingCount: 0,
      completedJobsCount: 0,
      lastReviewJobId: "",
      photoBase64: "data:image/jpeg;base64,abc123",
      createdAt: past(3000),
      updatedAt: past(3000),
    })
  );
  await assertSucceeds(
    techDb.collection("technicians").doc(TECH_UID).update({
      photoBase64: "data:image/jpeg;base64,updatedPhoto",
      updatedAt: past(2000),
    })
  );

  // Signed-in technician can read active managers directory to start a conversation
  await assertSucceeds(techDb.collection("managers").doc(mgrId).get());

  // Tech <-> Manager direct message
  const tmConvId = `dm_${mgrUid}_${TECH_UID}`;
  await assertSucceeds(
    techDb.collection("conversations").doc(tmConvId).set({
      channelType: "DIRECT",
      participantIds: [TECH_UID, mgrUid],
      participantNames: { [TECH_UID]: "Juan Tech", [mgrUid]: "Ops Manager" },
      participantRoles: { [TECH_UID]: "TECHNICIAN", [mgrUid]: "MANAGER" },
      subject: "Dispatch update",
      relatedJobId: "",
      lastMessageText: "On my way to QC site",
      lastSenderId: TECH_UID,
      lastSenderName: "Juan Tech",
      unreadBy: [mgrUid],
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );
  await assertSucceeds(
    mgrDb.collection("conversations").doc(tmConvId).collection("messages").doc("tm1").set({
      conversationId: tmConvId,
      senderId: mgrUid,
      senderName: "Ops Manager",
      senderRole: "MANAGER",
      text: "Copy, keep customer posted.",
      attachmentBase64: "",
      participantIds: [TECH_UID, mgrUid],
      readBy: [mgrUid],
      createdAt: past(1000),
    })
  );

  // Tech <-> Tech direct message
  const ttConvId = `dm_${TECH_UID}_${tech2Uid}`;
  await assertSucceeds(
    techDb.collection("conversations").doc(ttConvId).set({
      channelType: "DIRECT",
      participantIds: [TECH_UID, tech2Uid],
      participantNames: { [TECH_UID]: "Juan Tech", [tech2Uid]: "Pedro Tech" },
      participantRoles: { [TECH_UID]: "TECHNICIAN", [tech2Uid]: "TECHNICIAN" },
      subject: "Parts check",
      relatedJobId: "",
      lastMessageText: "Do you have spare Orange Pi One?",
      lastSenderId: TECH_UID,
      lastSenderName: "Juan Tech",
      unreadBy: [tech2Uid],
      createdAt: past(900),
      updatedAt: past(900),
    })
  );
  await assertSucceeds(
    tech2Db.collection("conversations").doc(ttConvId).collection("messages").doc("tt1").set({
      conversationId: ttConvId,
      senderId: tech2Uid,
      senderName: "Pedro Tech",
      senderRole: "TECHNICIAN",
      text: "Yes, 2 units available.",
      attachmentBase64: "",
      participantIds: [TECH_UID, tech2Uid],
      readBy: [tech2Uid],
      createdAt: past(500),
    })
  );
});

test("Assigned technician can edit customer invoice with extra replacement parts while outsiders and negative amounts are blocked", async () => {
  await seedAdminDoc();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminFs = ctx.firestore();
    await adminFs.collection("technicians").doc(TECH_UID).set({
      techId: TECH_UID,
      displayName: "Juan Tech",
      serviceArea: "Quezon City",
      specialties: ["Pisowifi Repair"],
      bio: "PisoWiFi Specialist",
      approvalStatus: "APPROVED",
      ratingAvg: 4.9,
      ratingCount: 3,
      completedJobsCount: 5,
      lastReviewJobId: "",
      createdAt: past(5000),
      updatedAt: past(5000),
    });
    await adminFs.collection("repair_jobs").doc("job_invoice_1").set({
      jobCode: "WF-2026-5001",
      customerId: CUSTOMER_UID,
      customerName: "Maria Santos",
      category: "Pisowifi Repair",
      deviceModel: "Orange Pi One",
      problemDescription: "No power and failing coinslot",
      cityArea: "Quezon City",
      preferredSchedule: "Morning (9AM-12PM)",
      status: "IN_PROGRESS",
      technicianId: TECH_UID,
      technicianName: "Juan Tech",
      activeQuotationId: "q1",
      quotedLaborCentavos: 50000,
      quotedPartsCentavos: 30000,
      extraPartsCentavos: 0,
      extraPartsDescription: "",
      quotedTravelCentavos: 15000,
      quotedOtherCentavos: 0,
      quotedTotalCentavos: 95000,
      paymentStatus: "UNPAID",
      paidAmountCentavos: 0,
      commissionRatePercent: 20,
      commissionCentavos: 10000,
      technicianEarningsCentavos: 85000,
      hasReview: false,
      memberUids: [CUSTOMER_UID, TECH_UID],
      latestNotes: "Quote approved",
      createdAt: past(4000),
      updatedAt: past(4000),
    });
  });

  // Assigned technician adds extra replacement parts (+₱450.00 = 45000 centavos)
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_invoice_1").update({
      quotedLaborCentavos: 50000,
      quotedPartsCentavos: 30000,
      extraPartsCentavos: 45000,
      extraPartsDescription: "Universal 4-coin acceptor + 12V 5A PSU",
      quotedTravelCentavos: 15000,
      quotedOtherCentavos: 0,
      quotedTotalCentavos: 140000,
      commissionCentavos: 10000,
      technicianEarningsCentavos: 130000,
      latestNotes: "Invoice updated with replacement parts.",
      updatedAt: past(2000),
    })
  );

  // Negative extraPartsCentavos must fail
  await assertFails(
    techDb.collection("repair_jobs").doc("job_invoice_1").update({
      extraPartsCentavos: -100,
      updatedAt: past(1000),
    })
  );

  // Technician cannot mark paymentStatus VERIFIED directly
  await assertFails(
    techDb.collection("repair_jobs").doc("job_invoice_1").update({
      paymentStatus: "VERIFIED",
      updatedAt: past(1000),
    })
  );

  // Customer cannot tamper with extraPartsCentavos or quotedTotalCentavos
  await assertFails(
    custDb.collection("repair_jobs").doc("job_invoice_1").update({
      extraPartsCentavos: 0,
      quotedTotalCentavos: 100,
      updatedAt: past(1000),
    })
  );

  // Outsider cannot update the invoice
  await assertFails(
    outsiderDb.collection("repair_jobs").doc("job_invoice_1").update({
      extraPartsCentavos: 1000,
      updatedAt: past(1000),
    })
  );
});

test("First-sign-in manager application, phone updates, suspended tech deletion, and job deletion rules", async () => {
  await seedAdminDoc();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();

  const applicantUid = "mgr_applicant_01";
  const applicantEmail = "applicant.mgr@wifast.ph";
  const applicantDocId = "applicant_mgr_wifast_ph";
  const applicantDb = testEnv.authenticatedContext(applicantUid, {
    email: applicantEmail,
    email_verified: true,
  }).firestore();

  // First-sign-in user CANNOT self-activate as ACTIVE manager
  await assertFails(
    applicantDb.collection("managers").doc(applicantDocId).set({
      email: applicantEmail,
      displayName: "Applicant Manager",
      phone: "09171230001",
      notes: "Metro Manila",
      status: "ACTIVE",
      uid: applicantUid,
      createdBy: applicantUid,
      createdAt: past(4000),
      updatedAt: past(4000),
    })
  );

  // First-sign-in user CAN apply as PENDING manager with phone number
  await assertSucceeds(
    applicantDb.collection("managers").doc(applicantDocId).set({
      email: applicantEmail,
      displayName: "Applicant Manager",
      phone: "09171230001",
      notes: "Metro Manila",
      status: "PENDING",
      uid: applicantUid,
      createdBy: applicantUid,
      createdAt: past(4000),
      updatedAt: past(4000),
    })
  );

  // Pending manager does NOT yet have manager privileges to delete jobs or read all users
  await assertFails(applicantDb.collection("users").get());

  // Admin approves pending manager to ACTIVE
  await assertSucceeds(
    adminDb.collection("managers").doc(applicantDocId).update({
      status: "ACTIVE",
      updatedAt: past(3000),
    })
  );

  // Active manager updates own phone number
  await assertSucceeds(
    applicantDb.collection("managers").doc(applicantDocId).update({
      phone: "09179998888",
      updatedAt: past(2500),
    })
  );

  // Seed an APPROVED tech, a SUSPENDED tech, and a repair job
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsDb = ctx.firestore();
    await fsDb.collection("technicians").doc(TECH_UID).set({
      techId: TECH_UID,
      displayName: "Approved Tech",
      serviceArea: "Quezon City",
      specialties: ["Pisowifi Repair"],
      bio: "Experienced",
      phone: "09180001111",
      approvalStatus: "APPROVED",
      ratingAvg: 4.5,
      ratingCount: 2,
      completedJobsCount: 2,
      lastReviewJobId: "",
      createdAt: past(5000),
      updatedAt: past(5000),
    });
    await fsDb.collection("technicians").doc("tech_suspended_09").set({
      techId: "tech_suspended_09",
      displayName: "Suspended Tech",
      serviceArea: "Manila",
      specialties: ["Computer Repair"],
      bio: "Suspended account",
      phone: "09180002222",
      approvalStatus: "SUSPENDED",
      ratingAvg: 2.0,
      ratingCount: 1,
      completedJobsCount: 1,
      lastReviewJobId: "",
      createdAt: past(5000),
      updatedAt: past(5000),
    });
    await fsDb.collection("technicians").doc("tech_suspended_09").collection("private").doc("verification").set({
      techId: "tech_suspended_09",
      phone: "09180002222",
      address: "Manila",
      govIdType: "UMID",
      govIdNumber: "0001-0002",
      verificationDocBase64: "",
      rejectionReason: "Policy violation",
      createdAt: past(5000),
      updatedAt: past(5000),
    });
    await fsDb.collection("repair_jobs").doc("job_del_1").set(baseJobPayload());
  });

  // Approved tech can update own public phone number
  await assertSucceeds(
    techDb.collection("technicians").doc(TECH_UID).update({
      phone: "09181119999",
      updatedAt: past(2000),
    })
  );

  // Customer CANNOT delete a technician, but active Manager CAN suspend or delete technicians
  await assertFails(custDb.collection("technicians").doc(TECH_UID).delete());
  await assertSucceeds(
    applicantDb.collection("technicians").doc("tech_suspended_09").collection("private").doc("verification").delete()
  );
  await assertSucceeds(applicantDb.collection("technicians").doc("tech_suspended_09").delete());
  await assertSucceeds(applicantDb.collection("technicians").doc(TECH_UID).delete());

  // Customer CANNOT delete a repair job, but ACTIVE Manager CAN
  await assertFails(custDb.collection("repair_jobs").doc("job_del_1").delete());
  await assertSucceeds(applicantDb.collection("repair_jobs").doc("job_del_1").delete());
});

test("Admin reset earnings/history deletes ledger, payouts, and completed history jobs; customers can rate active jobs", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsDb = ctx.firestore();
    await fsDb.collection("repair_jobs").doc("job_active_rate").set(baseJobPayload({
      status: "IN_PROGRESS",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      memberUids: [CUSTOMER_UID, TECH_UID],
    }));
    await fsDb.collection("repair_jobs").doc("job_hist_done").set(baseJobPayload({
      status: "COMPLETED",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      memberUids: [CUSTOMER_UID, TECH_UID],
    }));
    await fsDb.collection("commission_ledger").doc("job_hist_done").set({
      jobId: "job_hist_done",
      jobCode: "WF-2026-1001",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      category: "Pisowifi Repair",
      laborCentavos: 100000,
      partsCentavos: 0,
      travelCentavos: 0,
      otherCentavos: 0,
      totalCustomerChargeCentavos: 100000,
      commissionRatePercent: 20,
      commissionCentavos: 20000,
      technicianLaborEarningsCentavos: 80000,
      technicianTotalPayableCentavos: 80000,
      settlementStatus: "UNSETTLED",
      payoutRequestId: "",
      createdAt: past(5000),
      updatedAt: past(5000),
    });
    await fsDb.collection("payout_requests").doc("payout_1").set({
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      amountCentavos: 80000,
      method: "GCash",
      accountDetails: "09171234567",
      status: "PENDING",
      payoutReference: "",
      adminNotes: "",
      ledgerJobIds: ["job_hist_done"],
      createdAt: past(4000),
      updatedAt: past(4000),
    });
  });

  // Customer rates assigned technician's performance during active IN_PROGRESS repair
  const rateBatch = custDb.batch();
  rateBatch.set(custDb.collection("reviews").doc("job_active_rate"), {
    jobId: "job_active_rate",
    jobCode: "WF-2026-1001",
    customerId: CUSTOMER_UID,
    customerName: "Maria Santos",
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    rating: 5,
    comment: "Very punctual and thorough troubleshooting.",
    adminEditAuthorized: false,
    createdAt: past(1000),
    updatedAt: past(1000),
  });
  rateBatch.update(custDb.collection("repair_jobs").doc("job_active_rate"), {
    hasReview: true,
    updatedAt: past(1000),
  });
  rateBatch.update(custDb.collection("technicians").doc(TECH_UID), {
    ratingAvg: 5,
    ratingCount: 1,
    lastReviewJobId: "job_active_rate",
    updatedAt: past(1000),
  });
  await assertSucceeds(rateBatch.commit());

  // Non-admin cannot reset commission_ledger or payout_requests
  await assertFails(custDb.collection("commission_ledger").doc("job_hist_done").delete());
  await assertFails(custDb.collection("payout_requests").doc("payout_1").delete());

  // Admin can reset earnings and completed history
  await assertSucceeds(adminDb.collection("commission_ledger").doc("job_hist_done").delete());
  await assertSucceeds(adminDb.collection("payout_requests").doc("payout_1").delete());
  await assertSucceeds(adminDb.collection("repair_jobs").doc("job_hist_done").delete());
});

test("Product marketplace: manager creates/edits products, customer orders with atomic stock decrement", async () => {
  await seedAdminDoc();
  const mgrUid = "mgr_shop_01";
  const mgrEmail = "shop.mgr@wifast.ph";
  const mgrDocId = "shop_mgr_wifast_ph";
  const mgrDb = testEnv.authenticatedContext(mgrUid, {
    email: mgrEmail,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("managers").doc(mgrDocId).set({
      email: mgrEmail,
      displayName: "Shop Manager",
      phone: "09175551234",
      notes: "Inventory",
      status: "ACTIVE",
      uid: mgrUid,
      createdBy: ADMIN_UID,
      createdAt: past(6000),
      updatedAt: past(6000),
    });
  });

  // Customer cannot add a marketplace product
  await assertFails(
    custDb.collection("products").doc("prod_1").set({
      name: "Allan Universal Coinslot",
      category: "Coinslots & Timers",
      description: "Multi-coin acceptor for PisoWiFi",
      brandModel: "Allan 1239",
      priceCentavos: 35000,
      stockCount: 10,
      unitLabel: "piece",
      imageBase64: "",
      active: true,
      sellerId: CUSTOMER_UID,
      sellerName: "Maria",
      createdAt: past(3000),
      updatedAt: past(3000),
    })
  );

  // Manager creates product
  await assertSucceeds(
    mgrDb.collection("products").doc("prod_1").set({
      name: "Allan Universal Coinslot",
      category: "Coinslots & Timers",
      description: "Multi-coin acceptor for PisoWiFi & Tubig Machine",
      brandModel: "Allan 1239",
      priceCentavos: 35000,
      stockCount: 10,
      unitLabel: "piece",
      imageBase64: "",
      active: true,
      sellerId: mgrUid,
      sellerName: "Shop Manager",
      createdAt: past(3000),
      updatedAt: past(3000),
    })
  );

  // Customer can browse catalog
  await assertSucceeds(custDb.collection("products").get());

  // Customer CANNOT forge lower unit price on order
  await assertFails(
    custDb.collection("product_orders").doc("ord_bad").set({
      orderCode: "WFP-1001",
      customerId: CUSTOMER_UID,
      customerName: "Maria Santos",
      contactPhone: "09171234567",
      deliveryAddress: "123 Commonwealth Ave",
      cityArea: "Quezon City",
      productId: "prod_1",
      productName: "Allan Universal Coinslot",
      productCategory: "Coinslots & Timers",
      unitPriceCentavos: 100,
      quantity: 2,
      totalCentavos: 200,
      paymentMethod: "Cash on Delivery",
      paymentReference: "",
      status: "PENDING",
      notes: "",
      createdAt: past(2000),
      updatedAt: past(2000),
    })
  );

  // Valid customer purchase batch: create order + decrement stockCount (10 -> 8)
  const orderBatch = custDb.batch();
  orderBatch.set(custDb.collection("product_orders").doc("ord_1"), {
    orderCode: "WFP-1001",
    customerId: CUSTOMER_UID,
    customerName: "Maria Santos",
    contactPhone: "09171234567",
    deliveryAddress: "123 Commonwealth Ave",
    cityArea: "Quezon City",
    productId: "prod_1",
    productName: "Allan Universal Coinslot",
    productCategory: "Coinslots & Timers",
    unitPriceCentavos: 35000,
    quantity: 2,
    totalCentavos: 70000,
    paymentMethod: "Cash on Delivery",
    paymentReference: "",
    status: "PENDING",
    notes: "Call upon arrival",
    createdAt: past(2000),
    updatedAt: past(2000),
  });
  orderBatch.update(custDb.collection("products").doc("prod_1"), {
    stockCount: 8,
    updatedAt: past(2000),
  });
  await assertSucceeds(orderBatch.commit());

  // Outsider cannot read customer's order
  await assertFails(otherDb.collection("product_orders").doc("ord_1").get());

  // Manager can confirm & ship order
  await assertSucceeds(
    mgrDb.collection("product_orders").doc("ord_1").update({
      status: "CONFIRMED",
      updatedAt: past(1000),
    })
  );

  // Manager can delete product
  await assertSucceeds(mgrDb.collection("products").doc("prod_1").delete());
});

test("Customer batch job+GPS+photo creation succeeds, manager reviews/assigns/approves claims, tech toggles online, and only Admin/Co-Admin can mutate departments", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const mgrUid = "mgr_dept_01";
  const mgrEmail = "dept.mgr@wifast.ph";
  const mgrDocId = "dept_mgr_wifast_ph";
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const mgrDb = testEnv.authenticatedContext(mgrUid, {
    email: mgrEmail,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("managers").doc(mgrDocId).set({
      email: mgrEmail,
      displayName: "Dept Manager",
      phone: "09171239999",
      notes: "Ops",
      status: "ACTIVE",
      uid: mgrUid,
      createdBy: ADMIN_UID,
      createdAt: past(6000),
      updatedAt: past(6000),
    });
  });

  // 1. Customer submits batch: repair_job (PENDING) + private/contact + photos/p1 with GPS coordinates
  const jobId = "job_gps_photo_1";
  const createBatch = custDb.batch();
  createBatch.set(custDb.collection("repair_jobs").doc(jobId), baseJobPayload({
    status: "PENDING",
    customerLatitude: 10.31128,
    customerLongitude: 123.99207,
    cityArea: "Cebu City",
    managerApprovalStatus: "NONE",
    requestedTechnicianId: "",
    requestedTechnicianName: "",
    assignedByManagerId: "",
    departmentId: "",
  }));
  createBatch.set(
    custDb.collection("repair_jobs").doc(jobId).collection("private").doc("contact"),
    {
      jobId,
      customerId: CUSTOMER_UID,
      contactPhone: "09171234567",
      fullAddress: "Mactan / Cebu City (10.31128, 123.99207)",
      memberUids: [CUSTOMER_UID],
      createdAt: past(5000),
      updatedAt: past(5000),
    }
  );
  createBatch.set(
    custDb.collection("repair_jobs").doc(jobId).collection("photos").doc("photo_1"),
    {
      jobId,
      uploaderId: CUSTOMER_UID,
      uploaderName: "Maria Santos",
      uploaderRole: "CUSTOMER",
      stage: "CUSTOMER_PROBLEM",
      caption: "Defective equipment photo 1",
      imageBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQEASABIAAD/",
      mimeType: "image/jpeg",
      memberUids: [CUSTOMER_UID],
      createdAt: past(5000),
    }
  );
  await assertSucceeds(createBatch.commit());

  // 2. Technician toggles Active (Online) / Offline availability
  await assertSucceeds(
    techDb.collection("technicians").doc(TECH_UID).update({
      isOnline: true,
      availabilityUpdatedAt: past(4500),
      updatedAt: past(4500),
    })
  );

  // 3. Manager edits job details & remarks, then opens it to board (OPEN)
  await assertSucceeds(
    mgrDb.collection("repair_jobs").doc(jobId).update({
      deviceModel: "PisoWiFi V5 Orange Pi PC + Coinslot",
      scheduleRemarks: "Verified location in Lapu-Lapu / Cebu",
      latestNotes: "Reviewed by Dept Manager",
      status: "OPEN",
      updatedAt: past(4000),
    })
  );

  // 4. Technician requests acceptance of OPEN job (needs Manager approval)
  await assertSucceeds(
    techDb.collection("repair_jobs").doc(jobId).update({
      requestedTechnicianId: TECH_UID,
      requestedTechnicianName: "Juan Dela Cruz",
      managerApprovalStatus: "PENDING",
      latestNotes: "Juan Dela Cruz requested to accept job (awaiting manager approval)",
      updatedAt: past(3000),
    })
  );

  // 5. Manager approves Technician's claim and unlocks private contact in a batch
  const approveBatch = mgrDb.batch();
  approveBatch.update(mgrDb.collection("repair_jobs").doc(jobId), {
    status: "ACCEPTED",
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    memberUids: [CUSTOMER_UID, TECH_UID],
    managerApprovalStatus: "APPROVED",
    assignedByManagerId: mgrUid,
    latestNotes: "Approved by Dept Manager",
    updatedAt: past(2000),
  });
  approveBatch.update(
    mgrDb.collection("repair_jobs").doc(jobId).collection("private").doc("contact"),
    {
      memberUids: [CUSTOMER_UID, TECH_UID],
      updatedAt: past(2000),
    }
  );
  await assertSucceeds(approveBatch.commit());

  // 6. Department CRUD: Only Admin/Co-Admin creates/updates departments; Operations Manager & Customer are denied
  await assertFails(
    custDb.collection("departments").doc("dept_pisowifi").set({
      name: "PisoWiFi & Networking",
      description: "Unauthorized",
      serviceCategories: ["Pisowifi Repair"],
      managerEmails: [mgrEmail],
      managerNames: { [mgrEmail]: "Dept Manager" },
      maxManagers: 2,
      active: true,
      updatedBy: CUSTOMER_UID,
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );
  await assertFails(
    mgrDb.collection("departments").doc("dept_pisowifi").set({
      name: "PisoWiFi & Networking",
      description: "Operations manager cannot create departments",
      serviceCategories: ["Pisowifi Repair", "New Installation"],
      managerEmails: [mgrEmail],
      managerNames: { [mgrEmail]: "Dept Manager" },
      maxManagers: 2,
      active: true,
      updatedBy: mgrUid,
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );
  await assertSucceeds(
    adminDb.collection("departments").doc("dept_pisowifi").set({
      name: "PisoWiFi & Networking",
      description: "Covers PisoWiFi & New Installation",
      serviceCategories: ["Pisowifi Repair", "New Installation"],
      managerEmails: [mgrEmail, "second.mgr@wifast.ph"],
      managerNames: { [mgrEmail]: "Dept Manager", "second.mgr@wifast.ph": "Second Manager" },
      maxManagers: 2,
      active: true,
      updatedBy: ADMIN_UID,
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );
  await assertFails(
    mgrDb.collection("departments").doc("dept_pisowifi").update({
      maxManagers: 4,
      updatedBy: mgrUid,
      updatedAt: past(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("departments").doc("dept_pisowifi").update({
      maxManagers: 4,
      managerEmails: [mgrEmail, "second.mgr@wifast.ph", "third.mgr@wifast.ph"],
      updatedBy: ADMIN_UID,
      updatedAt: past(1000),
    })
  );
  await assertSucceeds(custDb.collection("departments").get());
});

test("Product delivery assignment, technician delivery updates, customer delivery rating, department technicians, and affiliate referrals", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const mgrUid = "mgr_deliv_01";
  const mgrEmail = "deliv.mgr@wifast.ph";
  const mgrDocId = "deliv_mgr_wifast_ph";
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const mgrDb = testEnv.authenticatedContext(mgrUid, {
    email: mgrEmail,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("managers").doc(mgrDocId).set({
      email: mgrEmail,
      displayName: "Delivery Manager",
      phone: "09171230001",
      notes: "Logistics",
      status: "ACTIVE",
      uid: mgrUid,
      createdBy: ADMIN_UID,
      createdAt: past(6000),
      updatedAt: past(6000),
    });
    await ctx.firestore().collection("products").doc("prod_router").set({
      name: "MikroTik hAP ax lite",
      category: "Routers & Networking",
      description: "WiFi 6 PisoWiFi router",
      brandModel: "L41G-2axD",
      priceCentavos: 220000,
      stockCount: 5,
      unitLabel: "unit",
      imageBase64: "",
      active: true,
      sellerId: mgrUid,
      sellerName: "Delivery Manager",
      createdAt: past(6000),
      updatedAt: past(6000),
    });
  });

  // 1. Admin creates Department with both Managers and Technicians assigned
  await assertSucceeds(
    adminDb.collection("departments").doc("dept_logistics").set({
      name: "Logistics & Field Delivery",
      description: "Hardware delivery and field repair ops",
      serviceCategories: ["Pisowifi Repair", "New Installation"],
      managerEmails: [mgrEmail, "backup.mgr@wifast.ph"],
      managerNames: { [mgrEmail]: "Delivery Manager", "backup.mgr@wifast.ph": "Backup Manager" },
      maxManagers: 2,
      technicianIds: [TECH_UID],
      technicianNames: { [TECH_UID]: "Juan Dela Cruz" },
      maxTechnicians: 10,
      active: true,
      updatedBy: ADMIN_UID,
      createdAt: past(5500),
      updatedAt: past(5500),
    })
  );

  // 2. Affiliate profiles: Tech & Customer create their affiliate codes; Customer redeems Tech's code for APP_DOWNLOAD
  await assertSucceeds(
    techDb.collection("affiliate_profiles").doc("WFTECH001").set({
      code: "WFTECH001",
      ownerUid: TECH_UID,
      ownerName: "Juan Dela Cruz",
      ownerRole: "TECHNICIAN",
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );
  await assertSucceeds(
    custDb.collection("affiliate_profiles").doc("WFCUST001").set({
      code: "WFCUST001",
      ownerUid: CUSTOMER_UID,
      ownerName: "Maria Santos",
      ownerRole: "CUSTOMER",
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );
  // Customer can look up Tech's affiliate code
  await assertSucceeds(custDb.collection("affiliate_profiles").doc("WFTECH001").get());

  // Self-referral fails
  await assertFails(
    custDb.collection("affiliate_referrals").doc(`app_self_${CUSTOMER_UID}`).set({
      referrerUid: CUSTOMER_UID,
      referrerCode: "WFCUST001",
      referrerName: "Maria Santos",
      referrerRole: "CUSTOMER",
      referredUid: CUSTOMER_UID,
      referredName: "Maria Santos",
      referralType: "APP_DOWNLOAD",
      relatedEntityId: CUSTOMER_UID,
      relatedCode: "APP",
      transactionAmountCentavos: 0,
      commissionPercent: 0,
      commissionCentavos: 5000,
      status: "APPROVED",
      createdAt: past(4800),
      updatedAt: past(4800),
    })
  );

  // Valid APP_DOWNLOAD referral for Customer referred by Tech
  await assertSucceeds(
    custDb.collection("affiliate_referrals").doc(`app_${CUSTOMER_UID}`).set({
      referrerUid: TECH_UID,
      referrerCode: "WFTECH001",
      referrerName: "Juan Dela Cruz",
      referrerRole: "TECHNICIAN",
      referredUid: CUSTOMER_UID,
      referredName: "Maria Santos",
      referralType: "APP_DOWNLOAD",
      relatedEntityId: CUSTOMER_UID,
      relatedCode: "APP",
      transactionAmountCentavos: 0,
      commissionPercent: 0,
      commissionCentavos: 5000,
      status: "APPROVED",
      createdAt: past(4800),
      updatedAt: past(4800),
    })
  );

  // 3. Customer places product order with Affiliate referral + stock decrement
  const orderId = "ord_deliv_1";
  const buyBatch = custDb.batch();
  buyBatch.set(custDb.collection("product_orders").doc(orderId), {
    orderCode: "WFO-2026-7001",
    customerId: CUSTOMER_UID,
    customerName: "Maria Santos",
    contactPhone: "09171234567",
    deliveryAddress: "88 Katipunan Ave",
    cityArea: "Quezon City",
    productId: "prod_router",
    productName: "MikroTik hAP ax lite",
    productCategory: "Routers & Networking",
    unitPriceCentavos: 220000,
    quantity: 1,
    totalCentavos: 220000,
    paymentMethod: "GCash",
    paymentReference: "GC-778899",
    status: "PENDING",
    notes: "Deliver before 5pm",
    assignedTechnicianId: "",
    assignedTechnicianName: "",
    assignedByManagerId: "",
    deliveryNotes: "",
    hasTechReview: false,
    techRating: 0,
    techReviewComment: "",
    referredByCode: "WFTECH001",
    referredByUid: TECH_UID,
    createdAt: past(4500),
    updatedAt: past(4500),
  });
  buyBatch.update(custDb.collection("products").doc("prod_router"), {
    stockCount: 4,
    updatedAt: past(4500),
  });
  buyBatch.set(custDb.collection("affiliate_referrals").doc(`order_${orderId}`), {
    referrerUid: TECH_UID,
    referrerCode: "WFTECH001",
    referrerName: "Juan Dela Cruz",
    referrerRole: "TECHNICIAN",
    referredUid: CUSTOMER_UID,
    referredName: "Maria Santos",
    referralType: "PRODUCT_ORDER",
    relatedEntityId: orderId,
    relatedCode: "WFO-2026-7001",
    transactionAmountCentavos: 220000,
    commissionPercent: 5,
    commissionCentavos: 11000,
    status: "PENDING",
    createdAt: past(4500),
    updatedAt: past(4500),
  });
  await assertSucceeds(buyBatch.commit());

  // Unassigned outsider tech cannot read or update this order
  await assertFails(otherDb.collection("product_orders").doc(orderId).get());

  // 4. Manager assigns Technician to deliver the product order (CONFIRMED)
  await assertSucceeds(
    mgrDb.collection("product_orders").doc(orderId).update({
      assignedTechnicianId: TECH_UID,
      assignedTechnicianName: "Juan Dela Cruz",
      assignedByManagerId: mgrUid,
      status: "CONFIRMED",
      deliveryNotes: "Assigned to Juan Dela Cruz for delivery",
      updatedAt: past(4000),
    })
  );

  // Assigned Tech can list and advance order CONFIRMED -> SHIPPED -> DELIVERED (+ approve order referral)
  await assertSucceeds(
    techDb.collection("product_orders").where("assignedTechnicianId", "==", TECH_UID).get()
  );
  await assertSucceeds(
    techDb.collection("product_orders").doc(orderId).update({
      status: "SHIPPED",
      deliveryNotes: "On the way to Katipunan Ave",
      updatedAt: past(3500),
    })
  );
  const deliverBatch = techDb.batch();
  deliverBatch.update(techDb.collection("product_orders").doc(orderId), {
    status: "DELIVERED",
    deliveryNotes: "Received by Maria Santos",
    deliveredAt: past(3000),
    updatedAt: past(3000),
  });
  deliverBatch.update(techDb.collection("affiliate_referrals").doc(`order_${orderId}`), {
    status: "APPROVED",
    updatedAt: past(3000),
  });
  await assertSucceeds(deliverBatch.commit());

  // 5. Customer rates delivery Technician atomically (updates product_order + creates review + updates technician rating)
  const reviewId = `order_${orderId}`;
  const rateBatch = custDb.batch();
  rateBatch.set(custDb.collection("reviews").doc(reviewId), {
    jobId: reviewId,
    jobCode: "WFO-2026-7001",
    orderId,
    customerId: CUSTOMER_UID,
    customerName: "Maria Santos",
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    rating: 5,
    comment: "Fast delivery and tested the router before leaving!",
    adminEditAuthorized: false,
    createdAt: past(2000),
    updatedAt: past(2000),
  });
  rateBatch.update(custDb.collection("product_orders").doc(orderId), {
    hasTechReview: true,
    techRating: 5,
    techReviewComment: "Fast delivery and tested the router before leaving!",
    updatedAt: past(2000),
  });
  rateBatch.update(custDb.collection("technicians").doc(TECH_UID), {
    ratingAvg: 5,
    ratingCount: 1,
    lastReviewJobId: reviewId,
    updatedAt: past(2000),
  });
  await assertSucceeds(rateBatch.commit());

  // Duplicate rating on the same order fails
  await assertFails(
    custDb.collection("product_orders").doc(orderId).update({
      hasTechReview: true,
      techRating: 1,
      techReviewComment: "Duplicate",
      updatedAt: past(1000),
    })
  );

  // Outsider cannot read Tech's affiliate referrals, Tech & Admin can
  await assertFails(otherDb.collection("affiliate_referrals").where("referrerUid", "==", TECH_UID).get());
  await assertSucceeds(techDb.collection("affiliate_referrals").where("referrerUid", "==", TECH_UID).get());
  await assertSucceeds(
    adminDb.collection("affiliate_referrals").doc(`order_${orderId}`).update({
      status: "PAID",
      updatedAt: past(500),
    })
  );
});

test("Manager operational settings (links, delivery per km, ₱700 labor, ₱50 affiliate), custom discounts, On the way/Near/Arrived milestones, affiliate payout requests, and FCM tokens", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const mgrUid = "mgr_ops_99";
  const mgrEmail = "ops.mgr@wifast.ph";
  const mgrDocId = "ops_mgr_wifast_ph";
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const mgrDb = testEnv.authenticatedContext(mgrUid, {
    email: mgrEmail,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("managers").doc(mgrDocId).set({
      email: mgrEmail,
      displayName: "Ops Analytics Manager",
      phone: "09171238888",
      notes: "Analytics",
      status: "ACTIVE",
      uid: mgrUid,
      createdBy: ADMIN_UID,
      createdAt: past(6000),
      updatedAt: past(6000),
    });
    await ctx.firestore().collection("platform_settings").doc("config").set({
      commissionRatePercent: 10,
      paymentMethods: ["GCash", "Cash"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast Hub",
      gcashMerchantNumber: "09171234567",
      facebookPageUrl: "https://www.facebook.com/wifastrepairhub",
      appInviteBaseUrl: "https://wifastrepairhub.web.app",
      productShareBaseUrl: "https://wifastrepairhub.web.app/product",
      deliveryBaseFeeCentavos: 0,
      deliveryPerKmFeeCentavos: 1500,
      defaultLaborCentavos: 70000,
      affiliateFlatCommissionCentavos: 5000,
      updatedBy: ADMIN_UID,
      updatedAt: past(6000),
    });
    await ctx.firestore().collection("products").doc("prod_antenna").set({
      name: "Outdoor CPE Antenna",
      category: "Antennas",
      description: "5GHz outdoor bridge",
      brandModel: "CPE510",
      priceCentavos: 180000,
      stockCount: 6,
      unitLabel: "unit",
      imageBase64: "",
      active: true,
      sellerId: mgrUid,
      sellerName: "Ops Analytics Manager",
      createdAt: past(6000),
      updatedAt: past(6000),
    });
  });

  // 1. Manager CAN update links, delivery fee per km, ₱700 labor, ₱50 affiliate commission, but CANNOT alter admin commissionRatePercent
  await assertFails(
    mgrDb.collection("platform_settings").doc("config").update({
      commissionRatePercent: 5,
      updatedBy: mgrUid,
      updatedAt: past(5000),
    })
  );
  await assertSucceeds(
    mgrDb.collection("platform_settings").doc("config").update({
      facebookPageUrl: "https://www.facebook.com/WiFastPH",
      appInviteBaseUrl: "https://wifast-hub.web.app",
      productShareBaseUrl: "https://wifast-hub.web.app/shop",
      deliveryBaseFeeCentavos: 2000,
      deliveryPerKmFeeCentavos: 2500,
      defaultLaborCentavos: 70000,
      affiliateFlatCommissionCentavos: 5000,
      updatedBy: mgrUid,
      updatedAt: past(5000),
    })
  );

  // 2. Customer registers FCM token and tracks affiliate click/signIn count +1
  await assertSucceeds(
    custDb.collection("user_fcm_tokens").doc(CUSTOMER_UID).set({
      uid: CUSTOMER_UID,
      token: "fcm_android_token_sample_12345",
      platform: "ANDROID",
      role: "CUSTOMER",
      updatedAt: past(4800),
    })
  );
  await assertSucceeds(
    techDb.collection("affiliate_profiles").doc("WFTECH99").set({
      code: "WFTECH99",
      ownerUid: TECH_UID,
      ownerName: "Juan Dela Cruz",
      ownerRole: "TECHNICIAN",
      clickCount: 0,
      signInCount: 0,
      createdAt: past(4800),
      updatedAt: past(4800),
    })
  );
  await assertSucceeds(
    custDb.collection("affiliate_profiles").doc("WFTECH99").update({
      clickCount: 1,
      signInCount: 1,
      updatedAt: past(4700),
    })
  );
  await assertFails(
    custDb.collection("affiliate_profiles").doc("WFTECH99").update({
      clickCount: 99,
      updatedAt: past(4600),
    })
  );

  // 3. Repair job tracking milestones: On the way -> Near location -> Arrived + FCM outbox + Discounted quote/ledger
  const jobId = "job_track_disc";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("repair_jobs").doc(jobId).set(baseJobPayload({
      status: "APPROVED",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      memberUids: [CUSTOMER_UID, TECH_UID],
      quotedLaborCentavos: 70000,
      quotedPartsCentavos: 30000,
      discountCentavos: 10000,
      discountReason: "Senior Discount",
      quotedTotalCentavos: 90000,
    }));
  });
  await assertSucceeds(
    techDb.collection("repair_jobs").doc(jobId).update({
      fieldTrackingStatus: "ON_THE_WAY",
      fieldTrackingNote: "Technician is heading to your address",
      fieldTrackingUpdatedAt: past(4500),
      updatedAt: past(4500),
    })
  );
  await assertSucceeds(
    techDb.collection("push_outbox").doc("push_1").set({
      targetUid: CUSTOMER_UID,
      senderUid: TECH_UID,
      title: "Technician On the way",
      body: "Juan Dela Cruz is on the way for job WF-2026-0001",
      eventType: "FIELD_ON_THE_WAY",
      relatedId: jobId,
      status: "QUEUED",
      channel: "FCM",
      createdAt: past(4500),
    })
  );
  await assertSucceeds(
    techDb.collection("repair_jobs").doc(jobId).update({
      fieldTrackingStatus: "NEAR_LOCATION",
      fieldTrackingUpdatedAt: past(4400),
      updatedAt: past(4400),
    })
  );
  await assertSucceeds(
    techDb.collection("repair_jobs").doc(jobId).update({
      fieldTrackingStatus: "ARRIVED",
      status: "COMPLETED",
      fieldTrackingUpdatedAt: past(4300),
      updatedAt: past(4300),
    })
  );
  // Commission ledger with discount (70000 + 30000 - 10000 = 90000, 10% of 70000 = 7000, tech payable = 83000)
  await assertSucceeds(
    techDb.collection("commission_ledger").doc(jobId).set({
      jobId,
      jobCode: "WF-2026-0001",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      category: "Pisowifi Repair",
      laborCentavos: 70000,
      partsCentavos: 30000,
      travelCentavos: 0,
      otherCentavos: 0,
      discountCentavos: 10000,
      discountReason: "Senior Discount",
      totalCustomerChargeCentavos: 90000,
      commissionRatePercent: 10,
      commissionCentavos: 7000,
      technicianLaborEarningsCentavos: 63000,
      technicianTotalPayableCentavos: 83000,
      settlementStatus: "UNSETTLED",
      payoutRequestId: "",
      createdAt: past(4200),
      updatedAt: past(4200),
    })
  );

  // 4. Product order with delivery km fee & discount + NEAR_LOCATION / ARRIVED milestones
  const ordId = "ord_track_99";
  const ordBatch = custDb.batch();
  ordBatch.set(custDb.collection("product_orders").doc(ordId), {
    orderCode: "WFO-2026-9901",
    customerId: CUSTOMER_UID,
    customerName: "Maria Santos",
    contactPhone: "09171234567",
    deliveryAddress: "123 Commonwealth Ave",
    cityArea: "Quezon City",
    productId: "prod_antenna",
    productName: "Outdoor CPE Antenna",
    productCategory: "Antennas",
    unitPriceCentavos: 180000,
    quantity: 1,
    distanceKm: 4,
    deliveryFeeCentavos: 12000,
    discountCentavos: 5000,
    discountReason: "Promo",
    totalCentavos: 187000,
    paymentMethod: "GCash",
    paymentReference: "GC991",
    status: "PENDING",
    notes: "",
    createdAt: past(4100),
    updatedAt: past(4100),
  });
  ordBatch.update(custDb.collection("products").doc("prod_antenna"), {
    stockCount: 5,
    updatedAt: past(4100),
  });
  await assertSucceeds(ordBatch.commit());

  await assertSucceeds(
    mgrDb.collection("product_orders").doc(ordId).update({
      assignedTechnicianId: TECH_UID,
      assignedTechnicianName: "Juan Dela Cruz",
      assignedByManagerId: mgrUid,
      status: "CONFIRMED",
      updatedAt: past(4000),
    })
  );
  await assertSucceeds(
    techDb.collection("product_orders").doc(ordId).update({
      status: "SHIPPED",
      deliveryStageUpdatedAt: past(3900),
      updatedAt: past(3900),
    })
  );
  await assertSucceeds(
    techDb.collection("product_orders").doc(ordId).update({
      status: "NEAR_LOCATION",
      deliveryStageUpdatedAt: past(3800),
      updatedAt: past(3800),
    })
  );
  await assertSucceeds(
    techDb.collection("product_orders").doc(ordId).update({
      status: "ARRIVED",
      deliveryStageUpdatedAt: past(3700),
      updatedAt: past(3700),
    })
  );
  await assertSucceeds(
    techDb.collection("product_orders").doc(ordId).update({
      status: "DELIVERED",
      deliveredAt: past(3600),
      deliveryStageUpdatedAt: past(3600),
      updatedAt: past(3600),
    })
  );

  // 5. Affiliate payout request created by affiliate, processed by Manager
  await assertSucceeds(
    techDb.collection("affiliate_payout_requests").doc("aff_pay_1").set({
      affiliateUid: TECH_UID,
      affiliateCode: "WFTECH99",
      affiliateName: "Juan Dela Cruz",
      affiliateRole: "TECHNICIAN",
      amountCentavos: 5000,
      method: "GCash",
      accountDetails: "09171234567",
      status: "PENDING",
      payoutReference: "",
      managerNotes: "",
      processedBy: "",
      referralIds: ["ref_1"],
      createdAt: past(3500),
      updatedAt: past(3500),
    })
  );
  await assertSucceeds(
    mgrDb.collection("affiliate_payout_requests").doc("aff_pay_1").update({
      status: "PAID",
      payoutReference: "GC-AFF-991",
      managerNotes: "Disbursed ₱50 affiliate commission",
      processedBy: mgrUid,
      updatedAt: past(3400),
    })
  );
});

test("Managers can edit notification beep sound settings, manage marketplace banners with clickable links, and mark forgotten jobs as COMPLETED", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const mgrUid = "mgr_banners_10";
  const mgrEmail = "banners.mgr@wifast.ph";
  const mgrDocId = "banners_mgr_wifast_ph";
  const mgrDb = testEnv.authenticatedContext(mgrUid, {
    email: mgrEmail,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsDb = ctx.firestore();
    await fsDb.collection("managers").doc(mgrDocId).set({
      email: mgrEmail,
      displayName: "Ops Banner Manager",
      phone: "09171237777",
      notes: "Marketplace & Dispatch",
      status: "ACTIVE",
      uid: mgrUid,
      createdBy: ADMIN_UID,
      createdAt: past(6000),
      updatedAt: past(6000),
    });
    await fsDb.collection("platform_settings").doc("config").set({
      commissionRatePercent: 10,
      paymentMethods: ["GCash", "Cash"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast Hub",
      gcashMerchantNumber: "09171234567",
      updatedBy: ADMIN_UID,
      updatedAt: past(6000),
    });
    await fsDb.collection("repair_jobs").doc("job_mgr_complete_1").set(baseJobPayload({
      status: "IN_PROGRESS",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      memberUids: [CUSTOMER_UID, TECH_UID],
      quotedLaborCentavos: 70000,
      quotedPartsCentavos: 30000,
      discountCentavos: 0,
      quotedTotalCentavos: 100000,
    }));
  });

  // 1. Manager edits beep settings; customer is denied
  await assertFails(
    custDb.collection("platform_settings").doc("config").update({
      notificationBeepPreset: "CHIME",
      updatedBy: CUSTOMER_UID,
      updatedAt: past(5000),
    })
  );
  await assertSucceeds(
    mgrDb.collection("platform_settings").doc("config").update({
      notificationBeepEnabled: true,
      notificationBeepPreset: "DOUBLE_ALERT",
      notificationBeepFreqHz: 960,
      notificationBeepDurationMs: 260,
      notificationBeepRepeat: 2,
      notificationBeepVolume: 85,
      updatedBy: mgrUid,
      updatedAt: past(5000),
    })
  );

  // 2. Manager creates, updates, and deletes marketplace_banners; signed-in Customer & Tech can read, unauth cannot
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID, { email: "juan@example.com", email_verified: true }).firestore();

  await assertFails(
    custDb.collection("marketplace_banners").doc("ban_1").set({
      title: "Unauthorized Promo",
      subtitle: "Should fail",
      badgeText: "PROMO",
      linkUrl: "https://example.com",
      imageBase64: "",
      imageUrl: "",
      active: true,
      sortOrder: 1,
      updatedBy: CUSTOMER_UID,
      createdAt: past(4000),
      updatedAt: past(4000),
    })
  );
  // Matches client payload omitting optional imageUrl
  await assertSucceeds(
    mgrDb.collection("marketplace_banners").doc("ban_1").set({
      title: "PisoWiFi Bundle Sale",
      subtitle: "Save 15% on Orange Pi + Coinslot starter kits",
      badgeText: "HOT PROMO",
      linkUrl: "https://wifastrepairhub.web.app/shop",
      imageBase64: "",
      active: true,
      sortOrder: 1,
      updatedBy: mgrUid,
      createdAt: past(4000),
      updatedAt: past(4000),
    })
  );
  await assertFails(unauthDb.collection("marketplace_banners").get());
  await assertSucceeds(custDb.collection("marketplace_banners").get());
  await assertSucceeds(custDb.collection("marketplace_banners").doc("ban_1").get());
  await assertSucceeds(techDb.collection("marketplace_banners").get());
  await assertSucceeds(
    mgrDb.collection("marketplace_banners").doc("ban_1").update({
      title: "PisoWiFi Bundle Sale Extended",
      linkUrl: "https://www.facebook.com/WiFastRepairHub",
      sortOrder: 2,
      updatedBy: mgrUid,
      updatedAt: past(3500),
    })
  );

  // 3. Manager marks repair job COMPLETED & atomically writes commission_ledger when tech forgets
  const completeBatch = mgrDb.batch();
  completeBatch.update(mgrDb.collection("repair_jobs").doc("job_mgr_complete_1"), {
    status: "COMPLETED",
    latestNotes: "Marked completed by Ops Banner Manager",
    updatedAt: past(3000),
  });
  completeBatch.set(mgrDb.collection("commission_ledger").doc("job_mgr_complete_1"), {
    jobId: "job_mgr_complete_1",
    jobCode: "WF-2026-0001",
    customerId: CUSTOMER_UID,
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    category: "Pisowifi Repair",
    laborCentavos: 70000,
    partsCentavos: 30000,
    travelCentavos: 0,
    otherCentavos: 0,
    discountCentavos: 0,
    discountReason: "",
    totalCustomerChargeCentavos: 100000,
    commissionRatePercent: 10,
    commissionCentavos: 7000,
    technicianLaborEarningsCentavos: 63000,
    technicianTotalPayableCentavos: 93000,
    settlementStatus: "UNSETTLED",
    payoutRequestId: "",
    createdAt: past(3000),
    updatedAt: past(3000),
  });
  await assertSucceeds(completeBatch.commit());

  await assertSucceeds(mgrDb.collection("marketplace_banners").doc("ban_1").delete());
});

test("Manager payment verification, customer quotation approval reliability, manager-created customer repairs, user accountNumber/photoBase64/email, clear notifications, public active storefront, and tech rewards", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const mgrUid = "mgr_phase2_01";
  const mgrEmail = "phase2.mgr@wifast.ph";
  const mgrDocId = "phase2_mgr_wifast_ph";
  const phoneCustUid = "cust_phone_01";

  const mgrDb = testEnv.authenticatedContext(mgrUid, {
    email: mgrEmail,
    email_verified: true,
  }).firestore();
  const phoneCustDb = testEnv.authenticatedContext(phoneCustUid, {
    phone_number: "+639171234567",
  }).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID, {
    email: "juan@example.com",
    email_verified: true,
  }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fsDb = ctx.firestore();
    await fsDb.collection("managers").doc(mgrDocId).set({
      email: mgrEmail,
      displayName: "Phase2 Manager",
      phone: "09171230009",
      notes: "Payments & Dispatch",
      status: "ACTIVE",
      uid: mgrUid,
      createdBy: ADMIN_UID,
      createdAt: past(6000),
      updatedAt: past(6000),
    });
    await fsDb.collection("platform_settings").doc("config").set({
      commissionRatePercent: 10,
      paymentMethods: ["GCash", "Cash"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast Hub",
      gcashMerchantNumber: "09171234567",
      facebookPageUrl: "https://www.facebook.com/WiFastPH",
      updatedBy: ADMIN_UID,
      updatedAt: past(6000),
    });
    await fsDb.collection("products").doc("prod_pub_active").set({
      name: "Vendo Coin Acceptor",
      category: "Coinslots & Timers",
      description: "Multi-coin acceptor",
      brandModel: "Allan",
      priceCentavos: 45000,
      stockCount: 8,
      unitLabel: "pc",
      imageBase64: "",
      active: true,
      sellerId: mgrUid,
      sellerName: "Phase2 Manager",
      createdAt: past(6000),
      updatedAt: past(6000),
    });
    await fsDb.collection("products").doc("prod_pub_hidden").set({
      name: "Draft Hidden Item",
      category: "Coinslots & Timers",
      description: "Inactive draft",
      brandModel: "Draft",
      priceCentavos: 45000,
      stockCount: 0,
      unitLabel: "pc",
      imageBase64: "",
      active: false,
      sellerId: mgrUid,
      sellerName: "Phase2 Manager",
      createdAt: past(6000),
      updatedAt: past(6000),
    });
    await fsDb.collection("marketplace_banners").doc("ban_pub_active").set({
      title: "Weekend PisoWiFi Sale",
      subtitle: "Book repair or shop kits",
      badgeText: "PROMO",
      linkUrl: "https://wifast.ph/promo",
      imageBase64: "",
      active: true,
      sortOrder: 1,
      updatedBy: mgrUid,
      createdAt: past(6000),
      updatedAt: past(6000),
    });
    await fsDb.collection("notifications").doc("notif_clear_1").set({
      recipientId: phoneCustUid,
      title: "Repair Reminder",
      body: "Tech scheduled tomorrow",
      type: "SCHEDULE",
      relatedJobId: "",
      read: false,
      createdAt: past(5000),
    });
  });

  // 1. Public storefront unauthenticated reads for active items & config
  await assertSucceeds(unauthDb.collection("platform_settings").doc("config").get());
  await assertSucceeds(unauthDb.collection("products").where("active", "==", true).get());
  await assertSucceeds(unauthDb.collection("marketplace_banners").where("active", "==", true).get());
  await assertFails(unauthDb.collection("products").doc("prod_pub_hidden").get());

  // 2. Phone-auth Customer creates profile with accountNumber + photoBase64 + editable email; accountNumber immutable once set
  await assertSucceeds(
    phoneCustDb.collection("users").doc(phoneCustUid).set({
      uid: phoneCustUid,
      email: "",
      displayName: "Ana Reyes",
      phone: "+639171234567",
      address: "12 Ayala Ave",
      city: "Makati",
      role: "CUSTOMER",
      accountNumber: "WFA-102030",
      photoBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      createdAt: past(4000),
      updatedAt: past(4000),
    })
  );
  await assertSucceeds(
    phoneCustDb.collection("users").doc(phoneCustUid).update({
      email: "ana.reyes@gmail.com",
      updatedAt: past(3800),
    })
  );
  await assertFails(
    phoneCustDb.collection("users").doc(phoneCustUid).update({
      accountNumber: "WFA-999999",
      updatedAt: past(3700),
    })
  );

  // 3. Manager creates a repair job on behalf of phone customer (SMS/text request)
  const mgrJobId = "job_mgr_sms_1";
  const mgrCreateBatch = mgrDb.batch();
  mgrCreateBatch.set(mgrDb.collection("repair_jobs").doc(mgrJobId), baseJobPayload({
    jobCode: "WF-2026-8801",
    customerId: phoneCustUid,
    customerName: "Ana Reyes",
    createdByManagerId: mgrUid,
    assignedByManagerId: mgrUid,
    memberUids: [phoneCustUid],
    status: "OPEN",
  }));
  mgrCreateBatch.set(mgrDb.collection("repair_jobs").doc(mgrJobId).collection("private").doc("contact"), {
    jobId: mgrJobId,
    customerId: phoneCustUid,
    contactPhone: "+639171234567",
    fullAddress: "12 Ayala Ave, Makati",
    memberUids: [phoneCustUid],
    createdAt: past(3500),
    updatedAt: past(3500),
  });
  await assertSucceeds(mgrCreateBatch.commit());

  // 4. Tech accepts, inspects, submits quotation -> Customer approves even if job status transitioned
  await assertSucceeds(
    techDb.collection("repair_jobs").doc(mgrJobId).update({
      status: "ACCEPTED",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      memberUids: [phoneCustUid, TECH_UID],
      updatedAt: past(3400),
    })
  );
  const quoteId = "quote_v1";
  await assertSucceeds(
    techDb.collection("repair_jobs").doc(mgrJobId).collection("quotations").doc(quoteId).set({
      jobId: mgrJobId,
      customerId: phoneCustUid,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      version: 1,
      laborCentavos: 70000,
      partsCentavos: 30000,
      travelCentavos: 0,
      otherCentavos: 0,
      totalCentavos: 100000,
      notes: "Replace coinslot harness",
      estimatedCompletion: "2 hours",
      approvalStatus: "PENDING",
      rejectionReason: "",
      memberUids: [phoneCustUid, TECH_UID],
      createdAt: past(3300),
      updatedAt: past(3300),
    })
  );
  await assertSucceeds(
    techDb.collection("repair_jobs").doc(mgrJobId).update({
      status: "AWAITING_APPROVAL",
      activeQuotationId: quoteId,
      quotedLaborCentavos: 70000,
      quotedPartsCentavos: 30000,
      quotedTotalCentavos: 100000,
      updatedAt: past(3200),
    })
  );
  const approveQuoteBatch = phoneCustDb.batch();
  approveQuoteBatch.update(
    phoneCustDb.collection("repair_jobs").doc(mgrJobId).collection("quotations").doc(quoteId),
    { approvalStatus: "APPROVED", rejectionReason: "", updatedAt: past(3100) }
  );
  approveQuoteBatch.update(
    phoneCustDb.collection("repair_jobs").doc(mgrJobId),
    { status: "APPROVED", latestNotes: "Approved", updatedAt: past(3100) }
  );
  await assertSucceeds(approveQuoteBatch.commit());

  // 5. Tech completes job with reward points; Manager verifies customer payment & settles ledger
  const completeTechBatch = techDb.batch();
  completeTechBatch.update(techDb.collection("repair_jobs").doc(mgrJobId), {
    status: "COMPLETED",
    updatedAt: past(3000),
  });
  completeTechBatch.update(techDb.collection("technicians").doc(TECH_UID), {
    completedJobsCount: 1,
    rewardPoints: 50,
    rewardTier: "BRONZE",
    rewardBadges: ["First Finish"],
    lastRewardJobId: mgrJobId,
    updatedAt: past(3000),
  });
  await assertSucceeds(completeTechBatch.commit());

  await assertSucceeds(
    phoneCustDb.collection("payments").doc("pay_mgr_1").set({
      jobId: mgrJobId,
      jobCode: "WF-2026-8801",
      customerId: phoneCustUid,
      customerName: "Ana Reyes",
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      amountCentavos: 100000,
      method: "GCash",
      referenceNumber: "GC-102938",
      receiptImageBase64: "",
      verificationStatus: "PENDING_VERIFICATION",
      verifiedBy: "",
      notes: "Paid via GCash",
      createdAt: past(2900),
      updatedAt: past(2900),
    })
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("commission_ledger").doc(mgrJobId).set({
      jobId: mgrJobId,
      jobCode: "WF-2026-8801",
      customerId: phoneCustUid,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      category: "Pisowifi Repair",
      laborCentavos: 70000,
      partsCentavos: 30000,
      travelCentavos: 0,
      otherCentavos: 0,
      totalCustomerChargeCentavos: 100000,
      commissionRatePercent: 10,
      commissionCentavos: 7000,
      technicianLaborEarningsCentavos: 63000,
      technicianTotalPayableCentavos: 93000,
      settlementStatus: "UNSETTLED",
      payoutRequestId: "",
      createdAt: past(2900),
      updatedAt: past(2900),
    });
  });

  const mgrVerifyBatch = mgrDb.batch();
  mgrVerifyBatch.update(mgrDb.collection("payments").doc("pay_mgr_1"), {
    verificationStatus: "VERIFIED",
    verifiedBy: mgrUid,
    notes: "Confirmed in GCash",
    updatedAt: past(2500),
  });
  mgrVerifyBatch.update(mgrDb.collection("repair_jobs").doc(mgrJobId), {
    paymentStatus: "VERIFIED",
    updatedAt: past(2500),
  });
  mgrVerifyBatch.update(mgrDb.collection("commission_ledger").doc(mgrJobId), {
    settlementStatus: "SETTLED",
    updatedAt: past(2500),
  });
  await assertSucceeds(mgrVerifyBatch.commit());

  // 6. User can clear/delete own notification; outsider cannot
  await assertFails(otherDb.collection("notifications").doc("notif_clear_1").delete());
  await assertSucceeds(phoneCustDb.collection("notifications").doc("notif_clear_1").delete());
});

test("Manager creates technician, creates repair job with customerAccountNumber/Batch B fields, and manages branches", async () => {
  await seedAdminDoc(ADMIN_UID);
  const mgrEmail = "ops_mgr_b@wifast.ph";
  const mgrUid = "mgr_batchb_01";
  const newTechId = "tech_onboarded_01";
  const custUid = "cust_walkin_01";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("managers").doc("ops_mgr_b_wifast_ph").set({
      email: mgrEmail,
      displayName: "Ops Manager B",
      phone: "09171112233",
      notes: "Active manager",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      uid: mgrUid,
      createdAt: past(50000),
      updatedAt: past(50000),
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const mgrDb = testEnv.authenticatedContext(mgrUid, { email: mgrEmail, email_verified: true }).firestore();
  const custDb = testEnv.authenticatedContext(custUid, { email: "walkin@wifast.ph", email_verified: true }).firestore();
  const outsiderDb = testEnv.authenticatedContext(OTHER_UID, { email: "outsider@wifast.ph", email_verified: true }).firestore();

  // Manager can create technician profile + verification doc
  await assertSucceeds(
    mgrDb.collection("technicians").doc(newTechId).set({
      techId: newTechId,
      displayName: "Carlo Tech",
      email: "carlo@wifast.ph",
      phone: "09172223344",
      serviceArea: "Makati City",
      specialties: ["PisoWiFi repair"],
      bio: "Onboarded by manager",
      approvalStatus: "APPROVED",
      ratingAvg: 0,
      ratingCount: 0,
      completedJobsCount: 0,
      lastReviewJobId: "",
      createdByManagerId: mgrUid,
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );
  await assertSucceeds(
    mgrDb.collection("technicians").doc(newTechId).collection("private").doc("verification").set({
      techId: newTechId,
      phone: "09172223344",
      address: "Makati Ave",
      govIdType: "PhilID",
      govIdNumber: "ID-9988",
      verificationDocBase64: "",
      rejectionReason: "",
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );

  // Manager can create repair job with customerAccountNumber and Batch B fields
  await assertSucceeds(
    mgrDb.collection("repair_jobs").doc("job_mgr_batchb_1").set(
      baseJobPayload({
        customerId: custUid,
        customerName: "Walk-in Customer",
        customerAccountNumber: "WFA-102938",
        createdByManagerId: mgrUid,
        memberUids: [custUid],
        qrMachineCode: "WFP-MNL-001",
        warrantyDays: 90,
        branchId: "branch_makati",
        recurringRepairId: "",
      })
    )
  );

  // Branches: Operations Manager & customer CANNOT create, Admin CAN create, unauth/public can read
  await assertFails(
    mgrDb.collection("branches").doc("branch_makati").set({
      name: "Makati Hub",
      cityArea: "Makati City",
      address: "Ayala Ave",
      phone: "09170001111",
      active: true,
      updatedBy: mgrUid,
      createdAt: past(9000),
      updatedAt: past(9000),
    })
  );
  await assertSucceeds(
    adminDb.collection("branches").doc("branch_makati").set({
      name: "Makati Hub",
      cityArea: "Makati City",
      coverageAreas: ["Makati City", "BGC"],
      partnerManagerEmails: [],
      address: "Ayala Ave",
      phone: "09170001111",
      active: true,
      updatedBy: ADMIN_UID,
      createdAt: past(9000),
      updatedAt: past(9000),
    })
  );
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("branches").doc("branch_makati").get());
  await assertFails(
    custDb.collection("branches").doc("branch_hack").set({
      name: "Rogue Branch",
      cityArea: "Nowhere",
      active: true,
      createdAt: past(9000),
      updatedAt: past(9000),
    })
  );

  // Stage survey: customer owns QUALITY_CHECK and PICKUP, invalid stage fails, outsider fails
  await assertSucceeds(
    custDb.collection("stage_surveys").doc("survey_qc_1").set({
      jobId: "job_mgr_batchb_1",
      customerId: custUid,
      stage: "QUALITY_CHECK",
      rating: 5,
      feedback: "Clean coin slot test",
      createdAt: past(5000),
    })
  );
  await assertSucceeds(
    custDb.collection("stage_surveys").doc("survey_pickup_1").set({
      jobId: "job_mgr_batchb_1",
      customerId: custUid,
      stage: "PICKUP",
      rating: 5,
      feedback: "Fast pickup",
      createdAt: past(4000),
    })
  );
  await assertFails(
    custDb.collection("stage_surveys").doc("survey_bad").set({
      jobId: "job_mgr_batchb_1",
      customerId: custUid,
      stage: "OTHER_STAGE",
      rating: 5,
      createdAt: past(4000),
    })
  );
  await assertFails(outsiderDb.collection("stage_surveys").doc("survey_qc_1").get());
});

test("PisoWiFi partners, partner department scoping, sales logs, payouts, documents, and recurring repairs", async () => {
  await seedAdminDoc(ADMIN_UID);
  const mgr1Email = "partner_mgr1@wifast.ph";
  const mgr1Uid = "mgr_p1";
  const mgr2Email = "partner_mgr2@wifast.ph";
  const mgr2Uid = "mgr_p2";
  const partnerCustUid = "cust_partner_01";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("managers").doc("partner_mgr1_wifast_ph").set({
      email: mgr1Email, displayName: "Partner Mgr 1", notes: "North", managerType: "PISOWIFI_PARTNER", status: "ACTIVE",
      createdBy: ADMIN_UID, uid: mgr1Uid, createdAt: past(50000), updatedAt: past(50000),
    });
    await ctx.firestore().collection("managers").doc("partner_mgr2_wifast_ph").set({
      email: mgr2Email, displayName: "Partner Mgr 2", notes: "South", managerType: "PISOWIFI_PARTNER", status: "ACTIVE",
      createdBy: ADMIN_UID, uid: mgr2Uid, createdAt: past(50000), updatedAt: past(50000),
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const mgr1Db = testEnv.authenticatedContext(mgr1Uid, { email: mgr1Email, email_verified: true }).firestore();
  const mgr2Db = testEnv.authenticatedContext(mgr2Uid, { email: mgr2Email, email_verified: true }).firestore();
  const partnerDb = testEnv.authenticatedContext(partnerCustUid, { email: "partner@wifast.ph", email_verified: true }).firestore();
  const outsiderDb = testEnv.authenticatedContext(OTHER_UID, { email: "outsider2@wifast.ph", email_verified: true }).firestore();

  // Partner department scoped to mgr1 only — only Admin/Co-Admin can create partner_departments
  await assertFails(
    mgr1Db.collection("partner_departments").doc("pdept_north").set({
      name: "North Luzon PisoWiFi",
      managerEmails: [mgr1Email],
      active: true,
      updatedBy: mgr1Uid,
      createdAt: past(20000),
      updatedAt: past(20000),
    })
  );
  await assertSucceeds(
    adminDb.collection("partner_departments").doc("pdept_north").set({
      name: "North Luzon PisoWiFi",
      managerEmails: [mgr1Email],
      coverageAreas: ["Baguio", "Pangasinan"],
      branchId: "",
      branchName: "",
      active: true,
      updatedBy: ADMIN_UID,
      createdAt: past(20000),
      updatedAt: past(20000),
    })
  );

  // mgr1 can create partner in pdept_north; mgr2 cannot
  await assertFails(
    mgr2Db.collection("pisowifi_partners").doc(partnerCustUid).set({
      partnerCode: "WFP-778899",
      customerUid: partnerCustUid,
      customerName: "Ramon Partner",
      departmentId: "pdept_north",
      sharePercent: 60,
      status: "ACTIVE",
      createdAt: past(15000),
      updatedAt: past(15000),
    })
  );

  await assertSucceeds(
    mgr1Db.collection("pisowifi_partners").doc(partnerCustUid).set({
      partnerCode: "WFP-778899",
      customerUid: partnerCustUid,
      customerName: "Ramon Partner",
      departmentId: "pdept_north",
      sharePercent: 60,
      totalSalesCentavos: 250000,
      totalShareCentavos: 150000,
      liabilityBalanceCentavos: 50000,
      highRiskThresholdCentavos: 100000,
      tier: "SILVER",
      agreementAccepted: false,
      status: "ACTIVE",
      createdAt: past(15000),
      updatedAt: past(15000),
    })
  );

  // Partner customer can read own record and accept agreement, cannot tamper with sharePercent
  await assertSucceeds(partnerDb.collection("pisowifi_partners").doc(partnerCustUid).get());
  await assertSucceeds(
    partnerDb.collection("pisowifi_partners").doc(partnerCustUid).update({
      agreementAccepted: true,
      agreementAcceptedAtMillis: Date.now(),
      agreementVersion: "v1.0",
      updatedAt: past(10000),
    })
  );
  await assertFails(
    partnerDb.collection("pisowifi_partners").doc(partnerCustUid).update({
      sharePercent: 80,
      updatedAt: past(9000),
    })
  );
  await assertFails(outsiderDb.collection("pisowifi_partners").doc(partnerCustUid).get());

  // Sales log & payout & document scoped by department
  await assertFails(
    mgr2Db.collection("partner_sales_logs").doc("sale_1").set({
      partnerId: partnerCustUid,
      customerUid: partnerCustUid,
      departmentId: "pdept_north",
      grossSalesCentavos: 100000,
      shareEarnedCentavos: 60000,
      createdAt: past(8000),
    })
  );
  await assertSucceeds(
    mgr1Db.collection("partner_sales_logs").doc("sale_1").set({
      partnerId: partnerCustUid,
      customerUid: partnerCustUid,
      departmentId: "pdept_north",
      grossSalesCentavos: 100000,
      shareEarnedCentavos: 60000,
      createdAt: past(8000),
    })
  );
  await assertSucceeds(
    mgr1Db.collection("partner_payouts").doc("payout_1").set({
      partnerId: partnerCustUid,
      customerUid: partnerCustUid,
      departmentId: "pdept_north",
      amountCentavos: 60000,
      status: "PAID",
      createdAt: past(7000),
      updatedAt: past(7000),
    })
  );
  await assertSucceeds(
    partnerDb.collection("partner_documents").doc("doc_1").set({
      partnerId: partnerCustUid,
      customerUid: partnerCustUid,
      departmentId: "pdept_north",
      docType: "CONTRACT",
      title: "Signed PisoWiFi Agreement",
      fileName: "agreement.pdf",
      uploadedBy: partnerCustUid,
      createdAt: past(6000),
    })
  );

  // Recurring repair
  await assertSucceeds(
    partnerDb.collection("recurring_repairs").doc("rec_1").set({
      customerUid: partnerCustUid,
      frequency: "MONTHLY",
      maintenanceType: "Coin Slot & Firmware Check",
      machineCode: "WFP-778899-M1",
      active: true,
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );
  await assertFails(outsiderDb.collection("recurring_repairs").doc("rec_1").get());
});

test("Customer PisoWiFi partner self-application & verified product reviews", async () => {
  await seedAdminDoc(ADMIN_UID);
  const custUid = "cust_apply_01";
  const custDb = testEnv.authenticatedContext(custUid, { email: "apply@wifast.ph", email_verified: true }).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID, { email: "other@wifast.ph", email_verified: true }).firestore();

  // Customer cannot self-approve ACTIVE status
  await assertFails(
    custDb.collection("pisowifi_partners").doc(custUid).set({
      partnerId: custUid,
      customerUid: custUid,
      customerName: "Applicant",
      partnerCode: "WFP-APPLY01",
      cityArea: "Quezon City",
      sharePercent: 60,
      status: "ACTIVE",
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );

  // Customer CAN self-apply with PENDING status and <= 60% share
  await assertSucceeds(
    custDb.collection("pisowifi_partners").doc(custUid).set({
      partnerId: custUid,
      customerUid: custUid,
      customerName: "Applicant",
      partnerCode: "WFP-APPLY01",
      cityArea: "Quezon City",
      sharePercent: 60,
      status: "PENDING",
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );

  // Seed product orders for review verification
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("product_orders").doc("ord_delivered_1").set({
      productId: "prod_coinslot_1",
      customerId: custUid,
      status: "DELIVERED",
    });
    await ctx.firestore().collection("product_orders").doc("ord_cancelled_1").set({
      productId: "prod_coinslot_1",
      customerId: custUid,
      status: "CANCELLED",
    });
  });

  // Review fails for CANCELLED order or outsider
  await assertFails(
    custDb.collection("product_reviews").doc("rev_bad_cancel").set({
      productId: "prod_coinslot_1",
      orderId: "ord_cancelled_1",
      customerId: custUid,
      customerName: "Applicant",
      rating: 5,
      comment: "Cancelled order test",
      createdAt: past(8000),
    })
  );
  await assertFails(
    otherDb.collection("product_reviews").doc("rev_bad_other").set({
      productId: "prod_coinslot_1",
      orderId: "ord_delivered_1",
      customerId: OTHER_UID,
      customerName: "Other",
      rating: 5,
      comment: "Not my order",
      createdAt: past(8000),
    })
  );

  // Valid purchaser review succeeds and is readable by signed-in users
  await assertSucceeds(
    custDb.collection("product_reviews").doc("rev_good_1").set({
      productId: "prod_coinslot_1",
      orderId: "ord_delivered_1",
      customerId: custUid,
      customerName: "Applicant",
      rating: 5,
      comment: "Solid multi-coinslot build",
      createdAt: past(7000),
    })
  );
  await assertSucceeds(otherDb.collection("product_reviews").doc("rev_good_1").get());
});

test("Operations Manager can update defaultInstallationCentavos & defaultLaborCentavos in platform_settings", async () => {
  await seedAdminDoc(ADMIN_UID);
  const opsMgrUid = "ops_mgr_settings_1";
  const opsMgrEmail = "opsmgr@wifast.ph";
  const opsMgrKey = "opsmgr_wifast_ph";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("managers").doc(opsMgrKey).set({
      email: opsMgrEmail,
      displayName: "Ops Manager",
      status: "ACTIVE",
      managerType: "OPERATIONS",
      assignedBy: ADMIN_UID,
      createdAt: past(60000),
      updatedAt: past(60000),
    });
    await ctx.firestore().collection("platform_settings").doc("config").set({
      commissionRatePercent: 10,
      paymentMethods: ["CASH", "GCASH"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast",
      gcashMerchantNumber: "09171234567",
      defaultLaborCentavos: 70000,
      defaultInstallationCentavos: 150000,
      updatedBy: ADMIN_UID,
      updatedAt: past(50000),
    });
  });

  const opsDb = testEnv.authenticatedContext(opsMgrUid, { email: opsMgrEmail, email_verified: true }).firestore();

  await assertSucceeds(
    opsDb.collection("platform_settings").doc("config").update({
      defaultLaborCentavos: 85000,
      defaultInstallationCentavos: 175000,
      updatedBy: opsMgrUid,
      updatedAt: past(1000),
    })
  );

  // Invalid negative or over-limit installation service amount fails
  await assertFails(
    opsDb.collection("platform_settings").doc("config").update({
      defaultInstallationCentavos: -100,
      updatedBy: opsMgrUid,
      updatedAt: past(500),
    })
  );
  await assertFails(
    opsDb.collection("platform_settings").doc("config").update({
      defaultInstallationCentavos: 20000000,
      updatedBy: opsMgrUid,
      updatedAt: past(500),
    })
  );
});

test("PisoWiFi Partner Manager isolation: can manage partners only, denied repairs/shop/settings & self-promotion", async () => {
  await seedAdminDoc(ADMIN_UID);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: "a27glenn@gmail.com", email_verified: true }).firestore();
  const partnerMgrUid = "partner_mgr_01";
  const partnerMgrEmail = "partnermgr@wifast.ph";
  const partnerMgrKey = "partnermgr_wifast_ph";
  const partnerCustUid = "partner_target_01";

  // Admin can create a PISOWIFI_PARTNER manager
  await assertSucceeds(
    adminDb.collection("managers").doc(partnerMgrKey).set({
      email: partnerMgrEmail,
      displayName: "Partner Fleet Lead",
      notes: "Manages PisoWiFi partners only",
      status: "ACTIVE",
      managerType: "PISOWIFI_PARTNER",
      createdBy: ADMIN_UID,
      createdAt: past(40000),
      updatedAt: past(40000),
    })
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(partnerCustUid).set({
      uid: partnerCustUid,
      email: "partneruser@wifast.ph",
      displayName: "Partner User",
      role: "CUSTOMER",
      createdAt: past(50000),
      updatedAt: past(50000),
    });
    await db.collection("repair_jobs").doc("job_secret_1").set({
      jobCode: "WF-9911",
      customerId: partnerCustUid,
      customerName: "Partner User",
      category: "PisoWiFi",
      deviceModel: "Dual Coin",
      problemDescription: "No power",
      cityArea: "Manila",
      fullAddress: "123 St Manila",
      contactPhone: "09170001122",
      status: "OPEN",
      memberUids: [partnerCustUid],
      createdAt: past(30000),
      updatedAt: past(30000),
    });
    await db.collection("products").doc("prod_1").set({
      name: "Coin Acceptor",
      category: "Parts",
      description: "Multi coin slot",
      brandModel: "Allan",
      priceCentavos: 65000,
      stockCount: 10,
      unitLabel: "pc",
      imageBase64: "",
      active: true,
      sellerId: ADMIN_UID,
      sellerName: "Admin",
      createdAt: past(30000),
      updatedAt: past(30000),
    });
    await db.collection("platform_settings").doc("config").set({
      commissionRatePercent: 10,
      paymentMethods: ["CASH"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast",
      gcashMerchantNumber: "09171234567",
      defaultLaborCentavos: 70000,
      defaultInstallationCentavos: 150000,
      updatedBy: ADMIN_UID,
      updatedAt: past(30000),
    });
  });

  const pMgrDb = testEnv.authenticatedContext(partnerMgrUid, { email: partnerMgrEmail, email_verified: true }).firestore();

  // Partner Manager CAN manage partners in assigned area/department & read users, CANNOT create partner_departments
  await assertSucceeds(pMgrDb.collection("users").doc(partnerCustUid).get());
  await assertFails(
    pMgrDb.collection("partner_departments").doc("pdept_south").set({
      name: "South Luzon Partners",
      managerEmails: [partnerMgrEmail],
      active: true,
      updatedBy: partnerMgrUid,
      createdAt: past(20000),
      updatedAt: past(20000),
    })
  );
  await assertSucceeds(
    adminDb.collection("partner_departments").doc("pdept_south").set({
      name: "South Luzon Partners",
      managerEmails: [partnerMgrEmail],
      coverageAreas: ["Laguna", "Cavite"],
      active: true,
      updatedBy: ADMIN_UID,
      createdAt: past(20000),
      updatedAt: past(20000),
    })
  );
  await assertSucceeds(
    pMgrDb.collection("pisowifi_partners").doc(partnerCustUid).set({
      partnerCode: "WFP-PARTNER1",
      customerUid: partnerCustUid,
      customerName: "Partner User",
      departmentId: "pdept_south",
      sharePercent: 60,
      totalSalesCentavos: 0,
      totalShareCentavos: 0,
      liabilityBalanceCentavos: 0,
      highRiskThresholdCentavos: 1000000,
      tier: "BRONZE",
      status: "ACTIVE",
      createdAt: past(15000),
      updatedAt: past(15000),
    })
  );

  // Partner Manager CANNOT access private repair_jobs or product_orders, nor mutate products, technicians, departments, or platform_settings
  await assertFails(pMgrDb.collection("repair_jobs").doc("job_secret_1").get());
  await assertFails(pMgrDb.collection("repair_jobs").get());
  await assertFails(pMgrDb.collection("product_orders").get());
  await assertFails(pMgrDb.collection("payments").get());
  await assertFails(pMgrDb.collection("products").doc("prod_1").delete());
  await assertFails(
    pMgrDb.collection("departments").doc("dept_hack").set({
      name: "Hack Dept",
      description: "",
      serviceCategories: ["Pisowifi Repair"],
      managerEmails: [partnerMgrEmail],
      managerNames: {},
      maxManagers: 2,
      active: true,
      updatedBy: partnerMgrUid,
      createdAt: past(1000),
      updatedAt: past(1000),
    })
  );
  await assertFails(
    pMgrDb.collection("technicians").doc("tech_hack").delete()
  );
  await assertFails(
    pMgrDb.collection("platform_settings").doc("config").update({
      defaultLaborCentavos: 50000,
      updatedBy: partnerMgrUid,
      updatedAt: past(1000),
    })
  );

  // Partner Manager CANNOT promote self to OPERATIONS
  await assertFails(
    pMgrDb.collection("managers").doc(partnerMgrKey).update({
      managerType: "OPERATIONS",
      updatedAt: past(1000),
    })
  );
});

test("Departments support serviceAreas, technician can mark COMPLETED from AWAITING_APPROVAL, and customer can supersede stale pending quotations", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();

  await assertSucceeds(
    adminDb.collection("departments").doc("dept_lapu").set({
      name: "Lapu-Lapu City Department",
      description: "Handles Lapu-Lapu City repairs",
      serviceCategories: ["PisoWiFi repair"],
      serviceAreas: ["Lapu-Lapu City", "Mactan"],
      managerEmails: ["lapu.mgr@wifast.ph"],
      managerNames: { "lapu.mgr@wifast.ph": "Lapu Manager" },
      maxManagers: 2,
      technicianIds: [TECH_UID],
      technicianNames: { [TECH_UID]: "Juan Dela Cruz" },
      maxTechnicians: 10,
      active: true,
      updatedBy: ADMIN_UID,
      createdAt: past(15000),
      updatedAt: past(15000),
    })
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("repair_jobs").doc("job_await_complete").set(
      baseJobPayload({
        status: "AWAITING_APPROVAL",
        technicianId: TECH_UID,
        technicianName: "Juan Dela Cruz",
        departmentId: "dept_lapu",
        memberUids: [CUSTOMER_UID, TECH_UID],
      })
    );
  });
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_await_complete").collection("quotations").doc("q_v1").set({
      jobId: "job_await_complete",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      version: 1,
      laborCentavos: 70000,
      partsCentavos: 0,
      travelCentavos: 0,
      otherCentavos: 0,
      totalCentavos: 70000,
      notes: "Initial quote",
      estimatedCompletion: "Same day",
      approvalStatus: "PENDING",
      rejectionReason: "",
      memberUids: [CUSTOMER_UID, TECH_UID],
      createdAt: past(8000),
      updatedAt: past(8000),
    })
  );
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_await_complete").collection("quotations").doc("q_v2").set({
      jobId: "job_await_complete",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      version: 2,
      laborCentavos: 80000,
      partsCentavos: 0,
      travelCentavos: 0,
      otherCentavos: 0,
      totalCentavos: 80000,
      notes: "Revised quote",
      estimatedCompletion: "Same day",
      approvalStatus: "PENDING",
      rejectionReason: "",
      memberUids: [CUSTOMER_UID, TECH_UID],
      createdAt: past(7000),
      updatedAt: past(7000),
    })
  );

  // Customer approves v2 and marks v1 SUPERSEDED
  const approveBatch = custDb.batch();
  approveBatch.update(custDb.collection("repair_jobs").doc("job_await_complete").collection("quotations").doc("q_v2"), {
    approvalStatus: "APPROVED",
    rejectionReason: "",
    updatedAt: past(5000),
  });
  approveBatch.update(custDb.collection("repair_jobs").doc("job_await_complete").collection("quotations").doc("q_v1"), {
    approvalStatus: "SUPERSEDED",
    updatedAt: past(5000),
  });
  await assertSucceeds(approveBatch.commit());

  // Assigned technician can mark COMPLETED even from AWAITING_APPROVAL
  await assertSucceeds(
    techDb.collection("repair_jobs").doc("job_await_complete").update({
      status: "COMPLETED",
      latestNotes: "Completed on site while customer approval pending.",
      completedAtMillis: Date.now(),
      updatedAt: past(2000),
    })
  );
});

test("Admin/Co-Admin can approve any non-terminal job request, Technician can atomically complete with customer payment, and Operations Manager can post messages & photos", async () => {
  await seedAdminDoc();
  await seedApprovedTech();

  const coAdminUid = "co_admin_01";
  const coAdminEmail = "coadmin1@wifast.ph";
  const opsMgrUid = "ops_mgr_01";
  const opsMgrEmail = "opsmgr1@wifast.ph";
  const partnerMgrUid = "partner_mgr_02";
  const partnerMgrEmail = "partnermgr2@wifast.ph";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("co_admins").doc("coadmin1_wifast_ph").set({
      uid: coAdminUid,
      email: coAdminEmail,
      displayName: "Co Admin One",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(25000),
      updatedAt: past(25000),
    });
    await db.collection("managers").doc("opsmgr1_wifast_ph").set({
      uid: opsMgrUid,
      email: opsMgrEmail,
      displayName: "Ops Manager One",
      departmentIds: ["dept_qc"],
      managerType: "OPERATIONS",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(25000),
      updatedAt: past(25000),
    });
    await db.collection("managers").doc("partnermgr2_wifast_ph").set({
      uid: partnerMgrUid,
      email: partnerMgrEmail,
      displayName: "Partner Manager Two",
      departmentIds: ["pdept_1"],
      managerType: "PISOWIFI_PARTNER",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(25000),
      updatedAt: past(25000),
    });
    await db.collection("platform_settings").doc("config").set({
      commissionRatePercent: 20,
      paymentMethods: ["CASH", "GCASH"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast",
      gcashMerchantNumber: "09171234567",
      updatedBy: ADMIN_UID,
      updatedAt: past(25000),
    });

    // Job 1: OPEN job with pending technician claim
    await db.collection("repair_jobs").doc("job_admin_claim").set(
      baseJobPayload({
        status: "OPEN",
        requestedTechnicianId: TECH_UID,
        requestedTechnicianName: "Juan Dela Cruz",
        managerApprovalStatus: "PENDING",
        memberUids: [CUSTOMER_UID],
      })
    );
    await db.collection("repair_jobs").doc("job_admin_claim").collection("private").doc("contact").set({
      jobId: "job_admin_claim",
      customerId: CUSTOMER_UID,
      contactPhone: "09171234567",
      fullAddress: "123 Commonwealth Ave, QC",
      memberUids: [CUSTOMER_UID],
      createdAt: past(10000),
      updatedAt: past(10000),
    });

    // Job 2: AWAITING_APPROVAL job with a pending quotation
    await db.collection("repair_jobs").doc("job_admin_quote").set(
      baseJobPayload({
        status: "AWAITING_APPROVAL",
        technicianId: TECH_UID,
        technicianName: "Juan Dela Cruz",
        memberUids: [CUSTOMER_UID, TECH_UID],
      })
    );
    await db.collection("repair_jobs").doc("job_admin_quote").collection("quotations").doc("q_pending").set({
      jobId: "job_admin_quote",
      customerId: CUSTOMER_UID,
      technicianId: TECH_UID,
      technicianName: "Juan Dela Cruz",
      version: 1,
      laborCentavos: 70000,
      partsCentavos: 20000,
      travelCentavos: 0,
      otherCentavos: 0,
      totalCentavos: 90000,
      notes: "Repair coin acceptor & board",
      estimatedCompletion: "Same day",
      approvalStatus: "PENDING",
      rejectionReason: "",
      memberUids: [CUSTOMER_UID, TECH_UID],
      createdAt: past(9000),
      updatedAt: past(9000),
    });

    // Job 3: DISPUTED job for customer payment + technician atomic completion batch
    await db.collection("repair_jobs").doc("job_disputed_pay").set(
      baseJobPayload({
        status: "DISPUTED",
        technicianId: TECH_UID,
        technicianName: "Juan Dela Cruz",
        quotedLaborCentavos: 70000,
        quotedPartsCentavos: 30000,
        quotedTotalCentavos: 100000,
        commissionRatePercent: 20,
        commissionCentavos: 14000,
        technicianEarningsCentavos: 86000,
        memberUids: [CUSTOMER_UID, TECH_UID],
      })
    );
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const coAdminDb = testEnv.authenticatedContext(coAdminUid, { email: coAdminEmail, email_verified: true }).firestore();
  const opsMgrDb = testEnv.authenticatedContext(opsMgrUid, { email: opsMgrEmail, email_verified: true }).firestore();
  const partnerMgrDb = testEnv.authenticatedContext(partnerMgrUid, { email: partnerMgrEmail, email_verified: true }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();

  // 1a. Primary Admin approves OPEN job + promotes technician claim + updates private/contact
  const adminBatch = adminDb.batch();
  adminBatch.update(adminDb.collection("repair_jobs").doc("job_admin_claim"), {
    status: "APPROVED",
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    requestedTechnicianId: "",
    requestedTechnicianName: "",
    managerApprovalStatus: "APPROVED",
    assignedByManagerId: ADMIN_UID,
    memberUids: [CUSTOMER_UID, TECH_UID],
    latestNotes: "Approved by Admin",
    updatedAt: past(2000),
  });
  adminBatch.update(adminDb.collection("repair_jobs").doc("job_admin_claim").collection("private").doc("contact"), {
    memberUids: [CUSTOMER_UID, TECH_UID],
    updatedAt: past(2000),
  });
  await assertSucceeds(adminBatch.commit());

  // 1b. Active Co-Admin can approve AWAITING_APPROVAL job and its PENDING quotation
  const coAdminBatch = coAdminDb.batch();
  coAdminBatch.update(coAdminDb.collection("repair_jobs").doc("job_admin_quote"), {
    status: "APPROVED",
    managerApprovalStatus: "APPROVED",
    assignedByManagerId: coAdminUid,
    latestNotes: "Approved by Co-Admin",
    updatedAt: past(2000),
  });
  coAdminBatch.update(coAdminDb.collection("repair_jobs").doc("job_admin_quote").collection("quotations").doc("q_pending"), {
    approvalStatus: "APPROVED",
    rejectionReason: "",
    updatedAt: past(2000),
  });
  await assertSucceeds(coAdminBatch.commit());

  // 1c. Partner Manager cannot approve or update repair_jobs
  await assertFails(
    partnerMgrDb.collection("repair_jobs").doc("job_disputed_pay").update({
      status: "APPROVED",
      updatedAt: past(2000),
    })
  );

  // 2a. Customer records payment on DISPUTED job (payments + repair_jobs paymentStatus=PAID)
  const payBatch = custDb.batch();
  payBatch.set(custDb.collection("payments").doc("pay_disputed_1"), {
    jobId: "job_disputed_pay",
    jobCode: "WF-2026-1001",
    customerId: CUSTOMER_UID,
    customerName: "Maria Santos",
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    amountCentavos: 100000,
    method: "GCASH",
    referenceNumber: "GC-998877",
    receiptImageBase64: "",
    verificationStatus: "PENDING_VERIFICATION",
    verifiedBy: "",
    notes: "Paid full invoice via GCash",
    createdAt: past(1500),
    updatedAt: past(1500),
  });
  payBatch.update(custDb.collection("repair_jobs").doc("job_disputed_pay"), {
    paymentStatus: "PAID",
    paidAmountCentavos: 100000,
    latestNotes: "Customer submitted GCash payment",
    updatedAt: past(1500),
  });
  await assertSucceeds(payBatch.commit());

  // 2b. Assigned Technician atomically marks DISPUTED -> COMPLETED and creates commission_ledger/{jobId} in a single batch
  const techCompleteBatch = techDb.batch();
  techCompleteBatch.update(techDb.collection("repair_jobs").doc("job_disputed_pay"), {
    status: "COMPLETED",
    warrantyDays: 7,
    completedAtMillis: Date.now(),
    latestNotes: "Payment received and repair marked completed.",
    updatedAt: past(1000),
  });
  techCompleteBatch.set(techDb.collection("commission_ledger").doc("job_disputed_pay"), {
    jobId: "job_disputed_pay",
    jobCode: "WF-2026-1001",
    customerId: CUSTOMER_UID,
    technicianId: TECH_UID,
    technicianName: "Juan Dela Cruz",
    category: "PisoWiFi repair",
    laborCentavos: 70000,
    partsCentavos: 30000,
    travelCentavos: 0,
    otherCentavos: 0,
    totalCustomerChargeCentavos: 100000,
    commissionRatePercent: 20,
    commissionCentavos: 14000,
    technicianLaborEarningsCentavos: 56000,
    technicianTotalPayableCentavos: 86000,
    settlementStatus: "UNSETTLED",
    payoutRequestId: "",
    createdAt: past(1000),
    updatedAt: past(1000),
  });
  await assertSucceeds(techCompleteBatch.commit());

  // 3. Operations Manager CAN create & mark-read messages and upload photos on repair_jobs, while Partner Manager is denied
  await assertSucceeds(
    opsMgrDb.collection("repair_jobs").doc("job_admin_quote").collection("messages").doc("msg_mgr_1").set({
      jobId: "job_admin_quote",
      senderId: opsMgrUid,
      senderName: "Ops Manager One",
      senderRole: "MANAGER",
      text: "Dispatch confirmed.",
      attachmentBase64: "",
      memberUids: [CUSTOMER_UID, TECH_UID],
      readBy: [opsMgrUid],
      createdAt: past(1000),
    })
  );
  await assertSucceeds(
    opsMgrDb.collection("repair_jobs").doc("job_admin_quote").collection("messages").doc("msg_mgr_1").update({
      readBy: [opsMgrUid, TECH_UID],
    })
  );
  await assertSucceeds(
    opsMgrDb.collection("repair_jobs").doc("job_admin_quote").collection("photos").doc("photo_mgr_1").set({
      jobId: "job_admin_quote",
      uploaderId: opsMgrUid,
      uploaderName: "Ops Manager One",
      uploaderRole: "MANAGER",
      stage: "INSPECTION",
      caption: "Manager note photo",
      imageBase64: "data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==",
      mimeType: "image/png",
      memberUids: [CUSTOMER_UID, TECH_UID],
      createdAt: past(1000),
    })
  );
  await assertFails(
    partnerMgrDb.collection("repair_jobs").doc("job_admin_quote").collection("messages").doc("msg_partner_fail").set({
      jobId: "job_admin_quote",
      senderId: partnerMgrUid,
      senderName: "Partner Manager Two",
      senderRole: "MANAGER",
      text: "Should fail",
      attachmentBase64: "",
      memberUids: [CUSTOMER_UID, TECH_UID],
      readBy: [partnerMgrUid],
      createdAt: past(1000),
    })
  );
});

test("Partner Manager 2-collector slots, collector coin reports, and customer/manager history resets", async () => {
  const partnerMgrUid = "pmgr_collect_01";
  const partnerMgrEmail = "partner.mgr@wifast.ph";
  const partnerMgrDocId = "partner_mgr_wifast_ph";
  const otherMgrUid = "pmgr_collect_02";
  const otherMgrEmail = "other.mgr@wifast.ph";
  const otherMgrDocId = "other_mgr_wifast_ph";
  const col1Uid = "collector_uid_01";
  const col1Email = "col1@wifast.ph";
  const col1DocId = "col1_wifast_ph";
  const col2Uid = "collector_uid_02";
  const col2Email = "col2@wifast.ph";
  const col2DocId = "col2_wifast_ph";
  const col3Email = "col3@wifast.ph";
  const col3DocId = "col3_wifast_ph";

  await seedAdminDoc();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("managers").doc(partnerMgrDocId).set({
      email: partnerMgrEmail,
      displayName: "Partner Manager One",
      managerType: "PISOWIFI_PARTNER",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(20000),
      updatedAt: past(20000),
    });
    await db.collection("managers").doc(otherMgrDocId).set({
      email: otherMgrEmail,
      displayName: "Other Partner Manager",
      managerType: "PISOWIFI_PARTNER",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(20000),
      updatedAt: past(20000),
    });
    await db.collection("partner_departments").doc("pdept_lapu_1").set({
      name: "Lapu-Lapu PisoWiFi",
      managerEmails: [partnerMgrEmail],
      coverageAreas: ["Lapu-Lapu City", "Mactan"],
      branchId: "",
      branchName: "",
      active: true,
      updatedBy: ADMIN_UID,
      createdAt: past(25000),
      updatedAt: past(25000),
    });
    await db.collection("pisowifi_partners").doc(CUSTOMER_UID).set({
      partnerCode: "WFP-MARIA01",
      customerUid: CUSTOMER_UID,
      customerName: "Maria Santos",
      customerEmail: "maria@wifast.ph",
      cityArea: "Lapu-Lapu City",
      departmentId: "pdept_lapu_1",
      assignedManagerEmail: partnerMgrEmail,
      assignedManagerName: "Partner Manager One",
      machineCount: 2,
      sharePercent: 60,
      baseServiceFeeCentavos: 50000,
      totalSalesCentavos: 100000,
      totalShareCentavos: 60000,
      totalPaidOutCentavos: 0,
      liabilityBalanceCentavos: 60000,
      lastShareAmountCentavos: 0,
      lastSharePercent: 60,
      lastShareDateMillis: 0,
      customerHistoryResetAtMillis: 0,
      managerHistoryResetAtMillis: 0,
      status: "ACTIVE",
      createdAt: past(20000),
      updatedAt: past(20000),
    });
    await db.collection("partner_payouts").doc("payout_seed_1").set({
      partnerId: CUSTOMER_UID,
      customerUid: CUSTOMER_UID,
      partnerCode: "WFP-MARIA01",
      partnerName: "Maria Santos",
      departmentId: "pdept_lapu_1",
      amountCentavos: 25000,
      sharePercent: 60,
      paidAtMillis: Date.now() - 86400000,
      method: "GCash",
      referenceNumber: "GC-101",
      status: "PAID",
      createdAt: past(15000),
      updatedAt: past(15000),
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const pmDb = testEnv.authenticatedContext(partnerMgrUid, { email: partnerMgrEmail, email_verified: true }).firestore();
  const otherPmDb = testEnv.authenticatedContext(otherMgrUid, { email: otherMgrEmail, email_verified: true }).firestore();
  const col1Db = testEnv.authenticatedContext(col1Uid, { email: col1Email, email_verified: true }).firestore();
  const col2Db = testEnv.authenticatedContext(col2Uid, { email: col2Email, email_verified: true }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // 1a. Partner Manager CANNOT self-activate a collector directly to ACTIVE
  const badActiveBatch = pmDb.batch();
  badActiveBatch.set(pmDb.collection("partner_collector_slots").doc(`${partnerMgrDocId}_slot_1`), {
    managerEmail: partnerMgrEmail,
    slotNumber: 1,
    collectorEmail: col1Email,
    collectorId: col1DocId,
    updatedAt: past(2000),
  });
  badActiveBatch.set(pmDb.collection("partner_collectors").doc(col1DocId), {
    collectorEmail: col1Email,
    displayName: "Collector One",
    phone: "09171110001",
    managerEmail: partnerMgrEmail,
    managerUid: partnerMgrUid,
    managerName: "Partner Manager One",
    slotNumber: 1,
    departmentId: "",
    status: "ACTIVE",
    notes: "Mactan route",
    createdBy: partnerMgrUid,
    createdAt: past(2000),
    updatedAt: past(2000),
  });
  await assertFails(badActiveBatch.commit());

  // 1a-ii. Partner Manager hires Slot 1 and Slot 2 atomically in PENDING status (awaiting Admin approval)
  const slot1Batch = pmDb.batch();
  slot1Batch.set(pmDb.collection("partner_collector_slots").doc(`${partnerMgrDocId}_slot_1`), {
    managerEmail: partnerMgrEmail,
    slotNumber: 1,
    collectorEmail: col1Email,
    collectorId: col1DocId,
    updatedAt: past(2000),
  });
  slot1Batch.set(pmDb.collection("partner_collectors").doc(col1DocId), {
    collectorEmail: col1Email,
    displayName: "Collector One",
    phone: "09171110001",
    managerEmail: partnerMgrEmail,
    managerUid: partnerMgrUid,
    managerName: "Partner Manager One",
    slotNumber: 1,
    departmentId: "",
    status: "PENDING",
    notes: "Mactan route",
    createdBy: partnerMgrUid,
    createdAt: past(2000),
    updatedAt: past(2000),
  });
  await assertSucceeds(slot1Batch.commit());

  const slot2Batch = pmDb.batch();
  slot2Batch.set(pmDb.collection("partner_collector_slots").doc(`${partnerMgrDocId}_slot_2`), {
    managerEmail: partnerMgrEmail,
    slotNumber: 2,
    collectorEmail: col2Email,
    collectorId: col2DocId,
    updatedAt: past(2000),
  });
  slot2Batch.set(pmDb.collection("partner_collectors").doc(col2DocId), {
    collectorEmail: col2Email,
    displayName: "Collector Two",
    phone: "09171110002",
    managerEmail: partnerMgrEmail,
    managerUid: partnerMgrUid,
    managerName: "Partner Manager One",
    slotNumber: 2,
    departmentId: "",
    status: "PENDING",
    notes: "Cordova route",
    createdBy: partnerMgrUid,
    createdAt: past(2000),
    updatedAt: past(2000),
  });
  await assertSucceeds(slot2Batch.commit());

  // Partner Manager cannot self-promote a PENDING collector to ACTIVE, and PENDING collector cannot access collections
  await assertFails(
    pmDb.collection("partner_collectors").doc(col1DocId).update({
      status: "ACTIVE",
      updatedAt: past(1800),
    })
  );
  await assertFails(col1Db.collection("partner_collections").get());

  // Admin rejects Slot 2 first, Manager resubmits Slot 2 to PENDING, then Admin approves both Slot 1 & Slot 2 to ACTIVE
  await assertSucceeds(
    adminDb.collection("partner_collectors").doc(col2DocId).update({
      status: "REJECTED",
      updatedAt: past(1750),
    })
  );
  await assertSucceeds(
    pmDb.collection("partner_collectors").doc(col2DocId).update({
      status: "PENDING",
      notes: "Resubmitted with verified phone",
      updatedAt: past(1700),
    })
  );
  await assertSucceeds(
    adminDb.collection("partner_collectors").doc(col1DocId).update({
      status: "ACTIVE",
      updatedAt: past(1650),
    })
  );
  await assertSucceeds(
    adminDb.collection("partner_collectors").doc(col2DocId).update({
      status: "ACTIVE",
      updatedAt: past(1650),
    })
  );

  // 1b. Slot 3 is strictly rejected and creating a collector without a matching slot fails
  await assertFails(
    pmDb.collection("partner_collector_slots").doc(`${partnerMgrDocId}_slot_3`).set({
      managerEmail: partnerMgrEmail,
      slotNumber: 3,
      collectorEmail: col3Email,
      collectorId: col3DocId,
      updatedAt: past(2000),
    })
  );
  await assertFails(
    pmDb.collection("partner_collectors").doc(col3DocId).set({
      collectorEmail: col3Email,
      displayName: "Collector Three",
      managerEmail: partnerMgrEmail,
      slotNumber: 1,
      status: "PENDING",
      createdBy: partnerMgrUid,
      createdAt: past(2000),
      updatedAt: past(2000),
    })
  );

  // 1c. Other Partner Manager cannot spoof or overwrite Partner Manager One's collector slot
  await assertFails(
    otherPmDb.collection("partner_collector_slots").doc(`${partnerMgrDocId}_slot_1`).set({
      managerEmail: partnerMgrEmail,
      slotNumber: 1,
      collectorEmail: "spoof@wifast.ph",
      collectorId: "spoof_wifast_ph",
      updatedAt: past(1000),
    })
  );

  // 1d. Collector cannot list all users collection
  await assertFails(col1Db.collection("users").get());

  // 2a. Partner Manager schedules a coin collection for Collector 1
  const scheduledMs = Date.now() + 86400000;
  await assertSucceeds(
    pmDb.collection("partner_collections").doc("col_sched_1").set({
      partnerId: CUSTOMER_UID,
      customerUid: CUSTOMER_UID,
      partnerCode: "WFP-MARIA01",
      partnerName: "Maria Santos",
      cityArea: "Lapu-Lapu City",
      departmentId: "pdept_lapu_1",
      managerEmail: partnerMgrEmail,
      managerUid: partnerMgrUid,
      collectorEmail: col1Email,
      collectorName: "Collector One",
      collectorUid: "",
      scheduledDateMillis: scheduledMs,
      collectedDateMillis: 0,
      grossSalesCentavos: 0,
      billsCentavos: 0,
      netCollectibleCentavos: 0,
      sharePercent: 60,
      customerShareCentavos: 0,
      companyShareCentavos: 0,
      status: "SCHEDULED",
      notes: "Weekly coin box pickup",
      createdAt: past(1500),
      updatedAt: past(1500),
    })
  );

  // 2b. Collector 1 reads assigned schedule and atomically submits COLLECTED report + linked sales log + partner totals
  await assertSucceeds(col1Db.collection("partner_collections").doc("col_sched_1").get());
  const collectedMs = Date.now() - 3600000;
  const collectBatch = col1Db.batch();
  collectBatch.update(col1Db.collection("partner_collections").doc("col_sched_1"), {
    collectorUid: col1Uid,
    collectorName: "Collector One",
    collectedDateMillis: collectedMs,
    grossSalesCentavos: 500000,
    billsCentavos: 100000,
    netCollectibleCentavos: 400000,
    sharePercent: 60,
    customerShareCentavos: 240000,
    companyShareCentavos: 160000,
    status: "COLLECTED",
    notes: "Coins counted cleanly",
    updatedAt: past(500),
  });
  collectBatch.set(col1Db.collection("partner_sales_logs").doc("log_col_1"), {
    partnerId: CUSTOMER_UID,
    customerUid: CUSTOMER_UID,
    partnerCode: "WFP-MARIA01",
    departmentId: "",
    entryType: "COLLECTION",
    sourceType: "COLLECTOR",
    collectionId: "col_sched_1",
    grossSalesCentavos: 500000,
    billsCentavos: 100000,
    sharePercent: 60,
    shareEarnedCentavos: 240000,
    logDateMillis: collectedMs,
    scheduledDateMillis: scheduledMs,
    collectorName: "Collector One",
    description: "Coins counted cleanly",
    notes: "Coins counted cleanly",
    recordedByName: "Collector One",
    createdAt: past(500),
  });
  collectBatch.update(col1Db.collection("pisowifi_partners").doc(CUSTOMER_UID), {
    totalSalesCentavos: 600000,
    totalShareCentavos: 300000,
    totalEarnedShareCentavos: 300000,
    liabilityBalanceCentavos: 300000,
    tier: "BRONZE",
    highRiskStatus: false,
    lastShareAmountCentavos: 240000,
    lastSharePercent: 60,
    lastShareDateMillis: collectedMs,
    lastCollectionAtMillis: collectedMs,
    updatedAt: past(500),
  });
  await assertSucceeds(collectBatch.commit());

  // 2c. Collector cannot tamper with disallowed fields (e.g. sharePercent) or lower totalSalesCentavos
  await assertFails(
    col2Db.collection("pisowifi_partners").doc(CUSTOMER_UID).update({
      sharePercent: 90,
      updatedAt: past(300),
    })
  );
  await assertFails(
    col2Db.collection("pisowifi_partners").doc(CUSTOMER_UID).update({
      totalSalesCentavos: 1000,
      updatedAt: past(300),
    })
  );

  // 3a. Customer resets own partner history timestamp & deletes own logs/payouts/collections, but cannot tamper with totals
  await assertFails(
    custDb.collection("pisowifi_partners").doc(CUSTOMER_UID).update({
      totalSalesCentavos: 9999999,
      updatedAt: past(200),
    })
  );
  const custResetBatch = custDb.batch();
  custResetBatch.update(custDb.collection("pisowifi_partners").doc(CUSTOMER_UID), {
    customerHistoryResetAtMillis: Date.now(),
    updatedAt: past(200),
  });
  custResetBatch.delete(custDb.collection("partner_sales_logs").doc("log_col_1"));
  custResetBatch.delete(custDb.collection("partner_payouts").doc("payout_seed_1"));
  custResetBatch.delete(custDb.collection("partner_collections").doc("col_sched_1"));
  await assertSucceeds(custResetBatch.commit());

  // 3b. Partner Manager resets manager history & totals (Other Partner Manager is denied)
  await assertFails(
    otherPmDb.collection("pisowifi_partners").doc(CUSTOMER_UID).update({
      managerHistoryResetAtMillis: Date.now(),
      updatedAt: past(100),
    })
  );
  await assertSucceeds(
    pmDb.collection("pisowifi_partners").doc(CUSTOMER_UID).update({
      managerHistoryResetAtMillis: Date.now(),
      totalSalesCentavos: 0,
      totalShareCentavos: 0,
      totalPaidOutCentavos: 0,
      liabilityBalanceCentavos: 0,
      lastShareAmountCentavos: 0,
      lastShareDateMillis: 0,
      updatedAt: past(100),
    })
  );
});

test("Admin/Co-Admin exclusive control over Departments & Area Coverage, Operations denied Partner writes, and Admin Partner Segregation", async () => {
  await seedAdminDoc();
  const coAdminUid = "co_admin_seg_01";
  const coAdminEmail = "coadmin.seg@wifast.ph";
  const opsMgrUid = "ops_seg_01";
  const opsMgrEmail = "ops.seg@wifast.ph";
  const pmLapuUid = "pm_lapu_01";
  const pmLapuEmail = "pm.lapu@wifast.ph";
  const pmCebuUid = "pm_cebu_01";
  const pmCebuEmail = "pm.cebu@wifast.ph";
  const partnerUid = "partner_seg_cust_01";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("co_admins").doc("coadmin_seg_wifast_ph").set({
      uid: coAdminUid,
      email: coAdminEmail,
      displayName: "Co-Admin Segregation",
      notes: "Active co-admin",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(30000),
      updatedAt: past(30000),
    });
    await db.collection("managers").doc("ops_seg_wifast_ph").set({
      uid: opsMgrUid,
      email: opsMgrEmail,
      displayName: "Ops Manager",
      notes: "Operations only",
      managerType: "OPERATIONS",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(30000),
      updatedAt: past(30000),
    });
    await db.collection("managers").doc("pm_lapu_wifast_ph").set({
      uid: pmLapuUid,
      email: pmLapuEmail,
      displayName: "Lapu Partner Mgr",
      notes: "Lapu-Lapu",
      managerType: "PISOWIFI_PARTNER",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(30000),
      updatedAt: past(30000),
    });
    await db.collection("managers").doc("pm_cebu_wifast_ph").set({
      uid: pmCebuUid,
      email: pmCebuEmail,
      displayName: "Cebu Partner Mgr",
      notes: "Cebu",
      managerType: "PISOWIFI_PARTNER",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(30000),
      updatedAt: past(30000),
    });
  });

  const coAdminDb = testEnv.authenticatedContext(coAdminUid, { email: coAdminEmail, email_verified: true }).firestore();
  const opsMgrDb = testEnv.authenticatedContext(opsMgrUid, { email: opsMgrEmail, email_verified: true }).firestore();
  const pmLapuDb = testEnv.authenticatedContext(pmLapuUid, { email: pmLapuEmail, email_verified: true }).firestore();
  const pmCebuDb = testEnv.authenticatedContext(pmCebuUid, { email: pmCebuEmail, email_verified: true }).firestore();

  // 1. Co-Admin CAN create departments, branches (+area coverage + partnerManagerEmails), and partner_departments; Ops & Partner Managers CANNOT
  await assertSucceeds(
    coAdminDb.collection("branches").doc("br_lapu_seg").set({
      name: "Lapu-Lapu Hub",
      cityArea: "Lapu-Lapu City",
      coverageAreas: ["Lapu-Lapu City", "Mactan", "Cordova"],
      partnerManagerEmails: [pmLapuEmail],
      active: true,
      updatedBy: coAdminUid,
      createdAt: past(20000),
      updatedAt: past(20000),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("branches").doc("br_cebu_seg").set({
      name: "Cebu Mainland Hub",
      cityArea: "Cebu City",
      coverageAreas: ["Cebu City", "Mandaue City"],
      partnerManagerEmails: [pmCebuEmail],
      active: true,
      updatedBy: coAdminUid,
      createdAt: past(20000),
      updatedAt: past(20000),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("partner_departments").doc("pdept_cebu_seg").set({
      name: "Cebu Mainland Partners",
      coverageAreas: ["Cebu City", "Mandaue City"],
      branchId: "br_cebu_seg",
      branchName: "Cebu Mainland Hub",
      managerEmails: [pmCebuEmail],
      active: true,
      updatedBy: coAdminUid,
      createdAt: past(20000),
      updatedAt: past(20000),
    })
  );
  await assertFails(
    opsMgrDb.collection("departments").doc("dept_ops_forbidden").set({
      name: "Forbidden Dept",
      description: "",
      serviceCategories: ["Pisowifi Repair"],
      managerEmails: [opsMgrEmail],
      managerNames: {},
      maxManagers: 2,
      active: true,
      updatedBy: opsMgrUid,
      createdAt: past(15000),
      updatedAt: past(15000),
    })
  );
  await assertFails(
    opsMgrDb.collection("branches").doc("br_ops_forbidden").set({
      name: "Forbidden Branch",
      cityArea: "Talisay",
      active: true,
      createdAt: past(15000),
      updatedAt: past(15000),
    })
  );
  await assertFails(
    pmLapuDb.collection("partner_departments").doc("pdept_pm_forbidden").set({
      name: "Forbidden Partner Dept",
      managerEmails: [pmLapuEmail],
      active: true,
      updatedBy: pmLapuUid,
      createdAt: past(15000),
      updatedAt: past(15000),
    })
  );

  // 2. Partner in Lapu-Lapu branch created by Lapu Partner Manager; Operations Manager & Cebu Partner Manager cannot touch it
  await assertSucceeds(
    pmLapuDb.collection("pisowifi_partners").doc(partnerUid).set({
      partnerCode: "WFP-LAPU01",
      customerUid: partnerUid,
      customerName: "Mactan Hub",
      cityArea: "Lapu-Lapu City",
      branchId: "br_lapu_seg",
      branchName: "Lapu-Lapu Hub",
      departmentId: "",
      assignedManagerEmail: pmLapuEmail,
      assignedManagerName: "Lapu Partner Mgr",
      sharePercent: 60,
      status: "ACTIVE",
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );
  await assertFails(opsMgrDb.collection("pisowifi_partners").doc(partnerUid).get());
  await assertFails(
    pmCebuDb.collection("pisowifi_partners").doc(partnerUid).update({
      sharePercent: 55,
      updatedAt: past(8000),
    })
  );

  // 3. Partner Manager CANNOT self-reassign/segregate a partner to another manager or branch; Co-Admin CAN segregate to Cebu
  await assertFails(
    pmLapuDb.collection("pisowifi_partners").doc(partnerUid).update({
      assignedManagerEmail: pmCebuEmail,
      branchId: "br_cebu_seg",
      departmentId: "pdept_cebu_seg",
      updatedAt: past(7000),
    })
  );
  await assertSucceeds(
    coAdminDb.collection("pisowifi_partners").doc(partnerUid).update({
      assignedManagerEmail: pmCebuEmail,
      assignedManagerName: "Cebu Partner Mgr",
      branchId: "br_cebu_seg",
      branchName: "Cebu Mainland Hub",
      departmentId: "pdept_cebu_seg",
      cityArea: "Cebu City",
      updatedAt: past(6000),
    })
  );

  // 4. After segregation, Cebu Partner Manager owns the partner and Lapu Partner Manager no longer can mutate it
  await assertSucceeds(
    pmCebuDb.collection("pisowifi_partners").doc(partnerUid).update({
      sharePercent: 65,
      updatedAt: past(5000),
    })
  );
  await assertFails(
    pmLapuDb.collection("pisowifi_partners").doc(partnerUid).update({
      sharePercent: 50,
      updatedAt: past(4000),
    })
  );
});

test("Visitor sessions track unauthenticated Web guests and authenticated users while restricting read/list/delete to Admin & Co-Admin", async () => {
  await seedAdminDoc();
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const coAdminUid = "co_admin_vis_01";
  const coAdminEmail = "coadmin.vis@wifast.ph";
  const coAdminDb = testEnv.authenticatedContext(coAdminUid, {
    email: coAdminEmail,
    email_verified: true,
  }).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("co_admins").doc("coadmin_vis_wifast_ph").set({
      email: coAdminEmail,
      displayName: "Co-Admin Visitor Monitor",
      notes: "Active",
      status: "ACTIVE",
      createdBy: ADMIN_UID,
      createdAt: past(20000),
      updatedAt: past(20000),
    });
  });

  const startedAt = Date.now() - 60_000;
  const guestSessionId = "web_guest_001";

  // 1. Unauthenticated Web Guest can create and update their own WEB GUEST session
  await assertSucceeds(
    anonDb.collection("visitor_sessions").doc(guestSessionId).set({
      sessionId: guestSessionId,
      visitorUid: "",
      visitorName: "Guest Visitor",
      visitorRole: "GUEST",
      platform: "WEB",
      surface: "STOREFRONT",
      activeTab: "public-storefront",
      cityArea: "",
      language: "en",
      status: "ONLINE",
      deviceSummary: "Desktop Web Browser",
      startedAtMillis: startedAt,
      lastSeenAtMillis: startedAt + 5_000,
      createdAt: past(15000),
      updatedAt: past(15000),
    })
  );
  await assertSucceeds(
    anonDb.collection("visitor_sessions").doc(guestSessionId).update({
      surface: "AUTH",
      activeTab: "sign-in",
      status: "IDLE",
      lastSeenAtMillis: startedAt + 10_000,
      updatedAt: past(10000),
    })
  );

  // Unauthenticated cannot spoof non-WEB platform, ADMIN role, or read/list/delete sessions
  await assertFails(
    anonDb.collection("visitor_sessions").doc("android_spoof_001").set({
      sessionId: "android_spoof_001",
      visitorUid: "",
      visitorName: "Guest Visitor",
      visitorRole: "GUEST",
      platform: "ANDROID",
      surface: "STOREFRONT",
      status: "ONLINE",
      startedAtMillis: startedAt,
      lastSeenAtMillis: startedAt,
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );
  await assertFails(
    anonDb.collection("visitor_sessions").doc("web_spoof_admin").set({
      sessionId: "web_spoof_admin",
      visitorUid: "",
      visitorName: "Admin Spoof",
      visitorRole: "ADMIN",
      platform: "WEB",
      surface: "ADMIN_DASHBOARD",
      status: "ONLINE",
      startedAtMillis: startedAt,
      lastSeenAtMillis: startedAt,
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );
  await assertFails(anonDb.collection("visitor_sessions").doc(guestSessionId).get());
  await assertFails(anonDb.collection("visitor_sessions").get());
  await assertFails(anonDb.collection("visitor_sessions").doc(guestSessionId).delete());

  // 2. Customer can claim their empty-UID Web guest session on sign-in and create Android/Web sessions
  await assertSucceeds(
    custDb.collection("visitor_sessions").doc(guestSessionId).update({
      visitorUid: CUSTOMER_UID,
      visitorName: "Maria Santos",
      visitorRole: "CUSTOMER",
      surface: "CUSTOMER_WORKSPACE",
      activeTab: "repairs",
      status: "ONLINE",
      lastSeenAtMillis: startedAt + 20_000,
      updatedAt: past(5000),
    })
  );
  await assertSucceeds(
    custDb.collection("visitor_sessions").doc(`and_${CUSTOMER_UID}_1`).set({
      sessionId: `and_${CUSTOMER_UID}_1`,
      visitorUid: CUSTOMER_UID,
      visitorName: "Maria Santos",
      visitorRole: "CUSTOMER",
      platform: "ANDROID",
      surface: "CUSTOMER_WORKSPACE",
      activeTab: "HOME",
      cityArea: "Quezon City",
      language: "tl",
      status: "ONLINE",
      deviceSummary: "Android App",
      startedAtMillis: startedAt,
      lastSeenAtMillis: startedAt + 25_000,
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );

  // Customer cannot impersonate ADMIN/MANAGER role, create deprecated WINDOWS platform sessions, read other user's session, or list all visitor sessions
  await assertFails(
    custDb.collection("visitor_sessions").doc(`win_${CUSTOMER_UID}_bad`).set({
      sessionId: `win_${CUSTOMER_UID}_bad`,
      visitorUid: CUSTOMER_UID,
      visitorName: "Maria Santos",
      visitorRole: "CUSTOMER",
      platform: "WINDOWS",
      surface: "CUSTOMER_WORKSPACE",
      status: "ONLINE",
      startedAtMillis: startedAt,
      lastSeenAtMillis: startedAt,
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );
  await assertFails(
    custDb.collection("visitor_sessions").doc(`and_${CUSTOMER_UID}_bad`).set({
      sessionId: `and_${CUSTOMER_UID}_bad`,
      visitorUid: CUSTOMER_UID,
      visitorName: "Maria Santos",
      visitorRole: "ADMIN",
      platform: "ANDROID",
      surface: "ADMIN_DASHBOARD",
      status: "ONLINE",
      startedAtMillis: startedAt,
      lastSeenAtMillis: startedAt,
      createdAt: past(5000),
      updatedAt: past(5000),
    })
  );
  await assertFails(custDb.collection("visitor_sessions").get());
  await assertFails(otherDb.collection("visitor_sessions").doc(guestSessionId).get());
  await assertFails(otherDb.collection("visitor_sessions").doc(guestSessionId).delete());

  // 3. Primary Admin & Active Co-Admin can list/get all sessions and clear offline sessions
  await assertSucceeds(adminDb.collection("visitor_sessions").get());
  await assertSucceeds(coAdminDb.collection("visitor_sessions").get());
  await assertSucceeds(coAdminDb.collection("visitor_sessions").doc(guestSessionId).get());
  await assertSucceeds(adminDb.collection("visitor_sessions").doc(guestSessionId).delete());
});

test("Admin can configure/remove/return Google AdSense and broadcast announcements to customers, technicians, and managers while blocking non-admins", async () => {
  await seedAdminDoc();
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const techDb = testEnv.authenticatedContext(TECH_UID).firestore();
  const mgrUid = "mgr_ann_uid_1";
  const mgrEmail = "mgr.ann@wifast.ph";
  const mgrDb = testEnv.authenticatedContext(mgrUid, {
    email: mgrEmail,
    email_verified: true,
  }).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const fs = ctx.firestore();
    await fs.collection("managers").doc("mgr_ann_wifast_ph").set({
      email: mgrEmail,
      displayName: "Ops Manager Ann",
      notes: "Active",
      status: "ACTIVE",
      managerType: "OPERATIONS",
      createdBy: ADMIN_UID,
      createdAt: past(20000),
      updatedAt: past(20000),
    });
  });

  // Admin enables & configures Google AdSense on platform_settings/config, then removes & returns it
  await assertSucceeds(
    adminDb.collection("platform_settings").doc("config").set({
      commissionRatePercent: 20,
      paymentMethods: ["Cash", "GCash"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast Network",
      gcashMerchantNumber: "09171234567",
      adsenseEnabled: true,
      adsenseClientId: "ca-pub-1234567890123456",
      adsenseSlotId: "9876543210",
      updatedBy: ADMIN_UID,
      updatedAt: past(5000),
    })
  );
  // Manager CANNOT toggle/remove AdSense
  await assertFails(
    mgrDb.collection("platform_settings").doc("config").update({
      adsenseEnabled: false,
      updatedBy: mgrUid,
      updatedAt: past(4000),
    })
  );
  // Admin removes and returns AdSense cleanly
  await assertSucceeds(
    adminDb.collection("platform_settings").doc("config").update({
      adsenseEnabled: false,
      updatedBy: ADMIN_UID,
      updatedAt: past(3000),
    })
  );
  await assertSucceeds(
    adminDb.collection("platform_settings").doc("config").update({
      adsenseEnabled: true,
      updatedBy: ADMIN_UID,
      updatedAt: past(2000),
    })
  );

  // Announcements: Admin creates valid announcement for CUSTOMER, TECHNICIAN, MANAGER
  const annRef = adminDb.collection("announcements").doc("ann_001");
  await assertSucceeds(
    annRef.set({
      title: "Scheduled Hub Maintenance",
      message: "Quick system upgrade at 11:00 PM tonight.",
      targetRoles: ["CUSTOMER", "TECHNICIAN", "MANAGER"],
      senderId: ADMIN_UID,
      senderName: "Glenn Admin",
      active: true,
      createdAtMillis: Date.now() - 1000,
      createdAt: past(1000),
    })
  );

  // Customer, Technician, and Manager can read; Unauthenticated cannot read or write
  await assertSucceeds(custDb.collection("announcements").doc("ann_001").get());
  await assertSucceeds(techDb.collection("announcements").get());
  await assertSucceeds(mgrDb.collection("announcements").doc("ann_001").get());
  await assertFails(anonDb.collection("announcements").get());

  // Non-admins cannot create, update, or delete announcements
  await assertFails(
    custDb.collection("announcements").doc("ann_bad").set({
      title: "Fake Notice",
      message: "Unauthorized announcement",
      targetRoles: ["CUSTOMER"],
      senderId: CUSTOMER_UID,
      senderName: "Fake",
      active: true,
      createdAtMillis: Date.now(),
      createdAt: past(500),
    })
  );
  await assertFails(
    mgrDb.collection("announcements").doc("ann_bad2").set({
      title: "Mgr Notice",
      message: "Only admin can broadcast",
      targetRoles: ["CUSTOMER"],
      senderId: mgrUid,
      senderName: "Mgr",
      active: true,
      createdAtMillis: Date.now(),
      createdAt: past(500),
    })
  );
  await assertFails(techDb.collection("announcements").doc("ann_001").delete());

  // Admin can delete announcement
  await assertSucceeds(adminDb.collection("announcements").doc("ann_001").delete());
});














