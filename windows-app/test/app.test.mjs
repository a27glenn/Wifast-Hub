import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath } from "node:url";

import {
  APP_INVITE_BASE_URL,
  BEEP_PRESETS,
  CITY_GPS_PRESETS,
  DEVICE_ESTIMATE_CATALOG,
  FAQ_ITEMS,
  FIREBASE_CONFIG,
  FIRESTORE_DATABASE_ID,
  PRIMARY_ADMIN_EMAIL,
  PRODUCT_CATEGORIES,
  PRODUCT_SHARE_BASE_URL,
  REPAIR_CATEGORIES,
  addRecentKbSearch,
  buildAffiliateInviteLink,
  buildPartnerRevenueAnalytics,
  buildRepairSummaryPrintHtml,
  calculateCommissionBreakdown,
  calculateDeliveryFeeCentavos,
  calculateOrderTotalCentavos,
  computeLast6MonthsCategoryAvgCosts,
  computeNewRatingAverage,
  computePartnerTier,
  computeRoiBreakEven,
  computeWarrantyStatus,
  doesPartnerManagerOwnPartner,
  estimateServiceCost,
  evaluateDiagnosticQuiz,
  exportPartnersCsv,
  extractReferralCodeFromInput,
  filterPartnersForPartnerManager,
  filterVisitorSessions,
  findNearestBranchForArea,
  formatActionableErrorWithNextStep,
  formatCentavos,
  formatRelativeLastSeen,
  formatVisitorSurfaceLabel,
  generateAffiliateCodeForUid,
  generatePartnerCodeForUid,
  getEffectiveVisitorState,
  isBranchCoveringArea,
  isPartnerHighRisk,
  normalizeBannerLinkUrl,
  normalizeBeepConfig,
  normalizeBrowserUrl,
  normalizeEmailId,
  parsePesosToCentavos,
  recommendAutoSchedule,
  renderQrSvg,
  resolvePartnerAssignmentForArea,
  resolveRepair5StepIndex,
  resolveRepairStage,
  searchKnowledgeBase,
  shouldReturnJobToOpenOnScheduleChange,
  shouldTriggerAutoPayout,
  sortTechniciansOnlineFirst,
  summarizeVisitorSessions,
  VISITOR_IDLE_WINDOW_MILLIS,
  VISITOR_ONLINE_WINDOW_MILLIS,
  validateProductOrderInput,
  validateRepairRequestInput
} from "../renderer/shared-logic.mjs";

import {
  HISTORY_JOB_STATUSES,
  computeRevenueBuckets,
  escapeHtml,
  renderRepairProgressBadgeSystem,
  renderRevenueSvgChart,
  statusPillClass
} from "../renderer/ui-helpers.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const WINDOWS_APP_DIR = path.resolve(__dirname, "..");

test("Firebase config and named Firestore database match Android project", () => {
  assert.equal(FIREBASE_CONFIG.projectId, "gen-lang-client-0101998663");
  assert.equal(FIREBASE_CONFIG.authDomain, "gen-lang-client-0101998663.firebaseapp.com");
  assert.equal(
    FIRESTORE_DATABASE_ID,
    "ai-studio-android-wifastre-e80bcfbd-4fdf-4d3d-a776-5c66dd291b89"
  );
  assert.equal(PRIMARY_ADMIN_EMAIL, "a27glenn@gmail.com");
});

test("Catalog parity: 8 repair categories, 7 product categories, 8 estimator devices, 8 FAQs", () => {
  assert.equal(REPAIR_CATEGORIES.length, 8);
  assert.deepEqual(REPAIR_CATEGORIES, [
    "New Installation",
    "Pisowifi Repair",
    "Tubig Machine Repair",
    "Cellphone Repair",
    "Aircon Repair",
    "Electronics Repair",
    "Computer Repair",
    "Other"
  ]);
  assert.equal(PRODUCT_CATEGORIES.length, 7);
  assert.equal(DEVICE_ESTIMATE_CATALOG.length, 8);
  assert.equal(FAQ_ITEMS.length, 8);
  assert.ok(CITY_GPS_PRESETS.length >= 5);
});

test("Currency formatting and pesos-to-centavos parsing", () => {
  assert.equal(parsePesosToCentavos("700"), 70000);
  assert.equal(parsePesosToCentavos("₱1,250.50"), 125050);
  assert.equal(parsePesosToCentavos(""), 0);
  assert.equal(parsePesosToCentavos("-15"), -1);
  assert.match(formatCentavos(70000), /700\.00/);
});

test("Commission and discount breakdown handles discounts and clamping accurately", () => {
  const b = calculateCommissionBreakdown({
    laborCentavos: 70000,
    partsCentavos: 35000,
    travelCentavos: 15000,
    otherCentavos: 0,
    commissionRatePercent: 20,
    discountCentavos: 10000
  });
  assert.equal(b.totalCustomerChargeCentavos, 110000);
  assert.equal(b.commissionCentavos, 14000);
  assert.equal(b.technicianLaborEarningsCentavos, 56000);
  assert.equal(b.technicianTotalPayableCentavos, 96000);
});

test("Delivery fee and marketplace order totals", () => {
  const feeZero = calculateDeliveryFeeCentavos(0, 0, 1500);
  assert.equal(feeZero, 0);

  const feeFiveKm = calculateDeliveryFeeCentavos(5, 2500, 1500);
  assert.equal(feeFiveKm, 10000);

  const total = calculateOrderTotalCentavos(120000, 2, feeFiveKm, 5000);
  assert.equal(total, 245000);
});

test("Affiliate helpers normalize URLs, generate codes, and extract referral parameters", () => {
  assert.equal(normalizeEmailId("A27Glenn@gmail.com"), "a27glenn_gmail_com");
  assert.equal(normalizeBrowserUrl("wifast.example.com"), "https://wifast.example.com");

  const code = generateAffiliateCodeForUid("abc12345xyz");
  assert.equal(code, "WFABC12345");

  assert.equal(
    extractReferralCodeFromInput("https://gen-lang-client-0101998663.web.app?ref=wf123abc&type=repair"),
    "WF123ABC"
  );
  assert.equal(extractReferralCodeFromInput("wf-9988"), "WF9988");

  const appLink = buildAffiliateInviteLink({ code: "WF9988", targetType: "APP_DOWNLOAD" });
  assert.equal(appLink, `${APP_INVITE_BASE_URL}?ref=WF9988`);

  const prodLink = buildAffiliateInviteLink({
    code: "WF9988",
    targetType: "PRODUCT_ORDER",
    productId: "prod_1"
  });
  assert.equal(prodLink, `${PRODUCT_SHARE_BASE_URL}?id=prod_1&ref=WF9988&type=product`);
});

test("Service cost estimator returns valid min/max bounds for all device types", () => {
  for (const device of DEVICE_ESTIMATE_CATALOG) {
    for (const issue of device.issues) {
      const est = estimateServiceCost(device.deviceType, issue.issueTitle);
      assert.equal(est.repairCategory, device.repairCategory);
      assert.ok(est.totalMaxCentavos >= est.totalMinCentavos);
      assert.ok(est.totalMinCentavos > 0);
    }
  }
});

test("Repair request and product order validation reject invalid inputs", () => {
  assert.ok(
    validateRepairRequestInput({
      deviceModel: "",
      problemDescription: "No power",
      cityArea: "Quezon City",
      fullAddress: "123 Main St",
      contactPhone: "09171234567"
    })
  );
  assert.equal(
    validateRepairRequestInput({
      deviceModel: "Orange Pi PisoWiFi",
      problemDescription: "SD card boot failure",
      cityArea: "Quezon City",
      fullAddress: "123 Commonwealth Ave",
      contactPhone: "09171234567"
    }),
    null
  );

  const sampleProduct = { active: true, stockCount: 3, unitLabel: "kit" };
  assert.ok(
    validateProductOrderInput({
      product: sampleProduct,
      quantity: 5,
      contactPhone: "09171234567",
      deliveryAddress: "123 Main St",
      cityArea: "Cebu City"
    })
  );
  assert.equal(
    validateProductOrderInput({
      product: sampleProduct,
      quantity: 2,
      contactPhone: "09171234567",
      deliveryAddress: "123 Main St",
      cityArea: "Cebu City"
    }),
    null
  );
});

test("Rating average computation rounds cleanly", () => {
  const res = computeNewRatingAverage(4.5, 2, 3);
  assert.equal(res.ratingCount, 3);
  assert.equal(res.ratingAvg, 4);
});

test("UI helpers: HTML escaping, status pills, revenue buckets & SVG chart rendering", () => {
  assert.equal(escapeHtml(`<script>alert("x")</script>`), "&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;");
  assert.equal(statusPillClass("COMPLETED"), "pill-success");
  assert.equal(statusPillClass("SUSPENDED"), "pill-danger");
  assert.equal(statusPillClass("PENDING"), "pill-warning");
  assert.ok(HISTORY_JOB_STATUSES.has("COMPLETED"));

  const nowMs = Date.now();
  const buckets = computeRevenueBuckets(
    [{ status: "COMPLETED", quotedTotalCentavos: 125000, updatedAt: nowMs }],
    [{ status: "DELIVERED", totalCentavos: 45000, deliveredAt: nowMs }],
    "WEEKLY"
  );
  assert.equal(buckets.length, 7);
  const repairSum = buckets.reduce((s, b) => s + b.repairCentavos, 0);
  const orderSum = buckets.reduce((s, b) => s + b.orderCentavos, 0);
  assert.equal(repairSum, 125000);
  assert.equal(orderSum, 45000);

  const svgHtml = renderRevenueSvgChart(buckets);
  assert.ok(svgHtml.includes("<svg"));
  assert.ok(svgHtml.includes("Repairs Revenue"));
  assert.ok(svgHtml.includes("Product Deliveries Revenue"));
});

test("CommonJS Electron scripts compile without syntax errors", () => {
  for (const rel of ["main.js", "preload.js"]) {
    const code = fs.readFileSync(path.join(WINDOWS_APP_DIR, rel), "utf8");
    new vm.Script(code, { filename: rel });
  }
});

test("HTML, manifest, and role workspaces (Admin, Manager, Technician, Customer) exist and wire consistent IDs", () => {
  const indexHtml = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/index.html"), "utf8");
  const appJs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/app.js"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/firebase-service.mjs"), "utf8");
  const techWs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/technician-workspace.mjs"), "utf8");
  const mgrWs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/manager-workspace.mjs"), "utf8");
  const admWs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/admin-workspace.mjs"), "utf8");
  const manifest = JSON.parse(fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/manifest.webmanifest"), "utf8"));

  assert.equal(manifest.name, "WiFast Repair Hub");
  assert.ok(firebaseSvc.includes("getFirestore(app, FIRESTORE_DATABASE_ID)"));

  const requiredIds = [
    "authView",
    "googleSignInBtn",
    "authStatusBanner",
    "toggleRegisterBtn",
    "registerForm",
    "regName",
    "regPhone",
    "regCity",
    "regAddress",
    "regRole",
    "regRoleChips",
    "regReferralCode",
    "registerGoogleSubmitBtn",
    "rolePickerView",
    "rolePickerCard",
    "workspaceView",
    "navList",
    "badgeActiveRepairs",
    "badgeOrders",
    "badgeUnreadAlerts",
    "sidebarUserSummary",
    "signOutBtn",
    "pageTitle",
    "pageSubtitle",
    "reopenRolePickerBtn",
    "messengerSupportBtn",
    "quickNewRepairBtn",
    "roleSwitcherBar",
    "roleContextBanner",
    "liveBannerHost",
    "toastBanner",
    "modalBackdrop",
    "modalDialog",
    "tab-repairs",
    "tab-new-request",
    "tab-estimator",
    "tab-shop",
    "tab-techs",
    "tab-affiliate",
    "tab-alerts",
    "tab-profile",
    "tab-dynamic"
  ];
  for (const id of requiredIds) {
    assert.ok(indexHtml.includes(`id="${id}"`), `Missing #${id} in index.html`);
  }

  assert.ok(appJs.includes("subscribeCustomerWorkspace"));
  assert.ok(appJs.includes("subscribeTechnicianStreams"));
  assert.ok(appJs.includes("subscribePrivilegedStreams"));
  assert.ok(appJs.includes("signInWithGoogleCrossPlatform"));
  assert.ok(appJs.includes("fetchRoleAuthState"));
  assert.ok(appJs.includes("createDesktopShortcut"));
  assert.ok(appJs.includes("renderRoleSwitcherBar"));
  assert.ok(appJs.includes("wifast_workspace_mode_"));
  assert.ok(appJs.includes("enterWorkspaceWithMode"));

  assert.ok(techWs.includes("export const TECHNICIAN_TABS"));
  assert.ok(techWs.includes("export function renderTechnicianTab"));
  assert.ok(mgrWs.includes("export const MANAGER_TABS"));
  assert.ok(mgrWs.includes("export function renderManagerTab"));
  assert.ok(admWs.includes("export const ADMIN_TABS"));
  assert.ok(admWs.includes("export function renderAdminTab"));
});

test("Windows desktop shortcut scripts, userData persistence, and one-shot shortcut flag guards are valid", () => {
  const pkg = JSON.parse(fs.readFileSync(path.join(WINDOWS_APP_DIR, "package.json"), "utf8"));
  const mainJs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "main.js"), "utf8");
  const preloadJs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "preload.js"), "utf8");
  const shortcutBat = fs.readFileSync(path.join(WINDOWS_APP_DIR, "Create-Desktop-Shortcut.bat"), "utf8");
  const launchBat = fs.readFileSync(path.join(WINDOWS_APP_DIR, "Launch-WiFast-Windows.bat"), "utf8");

  assert.equal(pkg.build.win.icon, "assets/icon.ico");
  assert.equal(pkg.build.nsis.createDesktopShortcut, true);
  assert.ok(mainJs.includes('app.setPath("userData", USER_DATA_DIR)'));
  assert.ok(mainJs.includes("SHORTCUT_FLAG_PATH"));
  assert.ok(mainJs.includes("PREFERRED_PORT = 4173"));
  assert.ok(mainJs.includes("wifast:create-desktop-shortcut"));
  assert.ok(preloadJs.includes("createDesktopShortcut"));

  // Shortcut creator must write .shortcut-created and NEVER launch Launch-WiFast-Windows.bat or npm start
  assert.ok(shortcutBat.includes("WiFast Repair Hub.lnk"));
  assert.ok(shortcutBat.includes("assets\\icon.ico"));
  assert.ok(shortcutBat.includes(".shortcut-created"));
  assert.ok(!shortcutBat.includes("npm start"));
  assert.ok(launchBat.includes(".shortcut-created"));

  const icoBuf = fs.readFileSync(path.join(WINDOWS_APP_DIR, "assets/icon.ico"));
  assert.ok(icoBuf.length > 1000);
  // Windows ICO magic bytes: reserved=0x0000, type=0x0001
  assert.equal(icoBuf.readUInt16LE(0), 0);
  assert.equal(icoBuf.readUInt16LE(2), 1);

  for (const assetRel of ["assets/icon.png", "renderer/icon.png", "renderer/hero-repair-hub.jpg"]) {
    assert.ok(fs.existsSync(path.join(WINDOWS_APP_DIR, assetRel)), `Missing ${assetRel}`);
  }
});

test("Repair stage CSS badge system, beep config, online courier sort, banner links & Setup-WiFast-Windows.bat", () => {
  assert.equal(resolveRepairStage({ status: "PENDING" }).stageKey, "PENDING");
  assert.equal(resolveRepairStage({ status: "ACCEPTED", fieldTrackingStatus: "ON_THE_WAY" }).stageKey, "ONGOING");
  assert.equal(resolveRepairStage({ status: "IN_PROGRESS" }).stageKey, "ONGOING");
  assert.equal(resolveRepairStage({ status: "COMPLETED" }).stageKey, "COMPLETED");

  const badgeHtml = renderRepairProgressBadgeSystem({ status: "IN_PROGRESS" });
  assert.ok(badgeHtml.includes("repair-badge-system"));
  assert.ok(badgeHtml.includes("repair-stage-badge--ongoing"));
  assert.ok(badgeHtml.includes("pipeline-pill current stage-ongoing"));

  const beepCfg = normalizeBeepConfig({
    notificationBeepEnabled: true,
    notificationBeepPreset: "URGENT_BUZZ",
    notificationBeepFreqHz: 1450,
    notificationBeepDurationMs: 250,
    notificationBeepRepeat: 3,
    notificationBeepVolume: 90
  });
  assert.equal(beepCfg.enabled, true);
  assert.equal(beepCfg.preset, "URGENT_BUZZ");
  assert.equal(beepCfg.freqHz, 1450);
  assert.ok(BEEP_PRESETS.CLASSIC_BEEP);

  const sortedTechs = sortTechniciansOnlineFirst([
    { techId: "t1", displayName: "Offline Pro", isOnline: false, ratingAvg: 5 },
    { techId: "t2", displayName: "Online Pro", isOnline: true, ratingAvg: 4.5 }
  ]);
  assert.equal(sortedTechs[0].techId, "t2");

  assert.equal(normalizeBannerLinkUrl("promo.wifast.ph/deal"), "https://promo.wifast.ph/deal");
  assert.equal(normalizeBannerLinkUrl("javascript:alert(1)"), "");

  const setupBat = fs.readFileSync(path.join(WINDOWS_APP_DIR, "Setup-WiFast-Windows.bat"), "utf8");
  assert.ok(setupBat.includes("NODE_MAJOR"));
  assert.ok(setupBat.includes("Create-Desktop-Shortcut.bat"));
  assert.ok(setupBat.includes("assets\\icon.ico"));

  const appJs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/app.js"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/firebase-service.mjs"), "utf8");
  const mgrWs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/manager-workspace.mjs"), "utf8");
  const stylesCss = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/styles.css"), "utf8");

  assert.ok(!appJs.includes("modalChatForm"), "Job messages chat form should be removed from job modal");
  assert.ok(appJs.includes("mScheduleForm"), "Schedule/delay remarks form must be restored in job modal");
  assert.ok(appJs.includes("openProductDetailModal"));
  assert.ok(appJs.includes("playConfiguredNotificationBeep"));
  assert.ok(firebaseSvc.includes("saveMarketplaceBanner"));
  assert.ok(firebaseSvc.includes("managerMarkJobCompleted"));
  assert.ok(mgrWs.includes("mgrBannerForm"));
  assert.ok(mgrWs.includes("msTestBeepBtn"));
  assert.ok(stylesCss.includes(".repair-stage-badge--ongoing"));

  const pkg = JSON.parse(fs.readFileSync(path.join(WINDOWS_APP_DIR, "package.json"), "utf8"));
  assert.equal(Boolean(pkg.dependencies?.electron), false, "electron must be in devDependencies for electron-builder");
  assert.ok(pkg.devDependencies?.electron);
  assert.ok(pkg.devDependencies?.["electron-builder"]);

  const mainJs = fs.readFileSync(path.join(WINDOWS_APP_DIR, "main.js"), "utf8");
  assert.ok(mainJs.includes("ELECTRON_RUN_AS_NODE"));
  assert.ok(mainJs.includes("isLoopbackAddress"));
  assert.ok(mainJs.includes("did-fail-load"));

  const launchBat = fs.readFileSync(path.join(WINDOWS_APP_DIR, "Launch-WiFast-Windows.bat"), "utf8");
  assert.ok(setupBat.includes("electron.exe"));
  assert.ok(setupBat.includes("ELECTRON_RUN_AS_NODE="));
  assert.ok(launchBat.includes("electron.exe"));
  assert.ok(launchBat.includes("ELECTRON_RUN_AS_NODE="));

  const indexHtml = fs.readFileSync(path.join(WINDOWS_APP_DIR, "renderer/index.html"), "utf8");
  assert.ok(!indexHtml.includes('id="frontStoreView"'), "Windows app must NOT include #frontStoreView");
  assert.ok(indexHtml.includes('id="aiAssistantBtn"'), "Missing #aiAssistantBtn in Windows index.html");
  assert.ok(indexHtml.includes('id="tab-pisowifi-partner"'), "Missing #tab-pisowifi-partner in Windows index.html");
  assert.ok(appJs.includes("mountCategoryCostAreaChart"));
  assert.ok(appJs.includes("submitStageSurvey"));
  assert.ok(appJs.includes("openQrScannerModal"));
  assert.ok(firebaseSvc.includes("COMING_SOON"));
});

test("Windows Batch B shared-logic parity: 5-step tracker, warranty, 6-mo avg cost, quiz, auto-schedule, branch coverage, KB, QR & partners", () => {
  assert.equal(resolveRepair5StepIndex({ status: "PENDING" }), 0);
  assert.equal(resolveRepair5StepIndex({ status: "ACCEPTED" }), 1);
  assert.equal(resolveRepair5StepIndex({ status: "IN_PROGRESS" }), 2);
  assert.equal(resolveRepair5StepIndex({ status: "COMPLETED", paymentStatus: "UNPAID" }, []), 3);
  assert.equal(
    resolveRepair5StepIndex(
      { id: "job1", status: "COMPLETED", paymentStatus: "UNPAID" },
      [{ jobId: "job1", stageName: "Pickup", rating: 5 }]
    ),
    4
  );

  const nowMs = Date.UTC(2026, 10, 30, 0, 0, 0);
  const activeWarranty = computeWarrantyStatus(
    { status: "COMPLETED", warrantyDays: 90, completedAtMillis: nowMs - 10 * 86_400_000 },
    nowMs
  );
  assert.equal(activeWarranty.isExpired, false);
  assert.equal(activeWarranty.remainingDays, 80);

  const chartData = computeLast6MonthsCategoryAvgCosts(
    [
      { category: "Pisowifi Repair", quotedTotalCentavos: 100000, updatedAt: nowMs },
      { category: "Pisowifi Repair", quotedTotalCentavos: 200000, updatedAt: nowMs }
    ],
    nowMs
  );
  assert.equal(chartData.series.length, 6);
  assert.equal(chartData.series[5]["Pisowifi Repair"], 1500);

  const quizRes = evaluateDiagnosticQuiz({ device: "pisowifi", symptom: "coinslot_portal", when: "today", env: "surge" });
  assert.equal(quizRes.category, "Pisowifi Repair");
  assert.equal(quizRes.urgency, "HIGH");

  const branches = [{ id: "b1", name: "QC Hub", cityArea: "Quezon City", coverageAreas: ["Commonwealth"], active: true }];
  assert.equal(isBranchCoveringArea(branches, "Quezon City"), true);
  assert.equal(findNearestBranchForArea(branches, "Baguio").covered, false);

  const sched = recommendAutoSchedule({
    jobs: [{ technicianId: "t1", status: "IN_PROGRESS" }],
    technicians: [
      { techId: "t1", displayName: "Busy Tech", serviceArea: "Quezon City", specialties: ["Pisowifi Repair"], isOnline: true, ratingAvg: 4.5, approvalStatus: "APPROVED" },
      { techId: "t2", displayName: "Free Tech", serviceArea: "Quezon City", specialties: ["Pisowifi Repair"], isOnline: true, ratingAvg: 4.9, approvalStatus: "APPROVED" }
    ],
    branches,
    category: "Pisowifi Repair",
    cityArea: "Quezon City",
    urgency: "HIGH",
    nowMs
  });
  assert.equal(sched.technicianId, "t2");

  let recents = [];
  for (const term of ["coinslot", "sd card", "tubig", "aircon", "mikrotik", "Coinslot", "psu"]) {
    recents = addRecentKbSearch(recents, term, 5);
  }
  assert.equal(recents.length, 5);
  assert.equal(recents[0], "psu");
  assert.ok(searchKnowledgeBase("coinslot").length >= 1);

  const errStr = formatActionableErrorWithNextStep(new Error("permission-denied"), "Save partner");
  assert.equal(typeof errStr, "string");
  assert.match(errStr, /Next step:/);

  assert.match(generatePartnerCodeForUid("uid_abc123"), /^WFP-/);
  assert.equal(computePartnerTier(3_500_000), "GOLD");
  assert.equal(isPartnerHighRisk({ liabilityBalanceCentavos: 600_000, highRiskThresholdCentavos: 500_000 }), true);
  const roi = computeRoiBreakEven({ machineCostPesos: 18000, monthlyGrossSalesPesos: 9000, sharePercent: 60, monthlyMaintenancePesos: 600 });
  assert.equal(roi.monthlyNetSharePesos, 4800);
  assert.equal(
    shouldTriggerAutoPayout({
      autoPayoutEnabled: true,
      autoPayoutMilestoneCentavos: 100_000,
      autoPayoutMinRating: 4.0,
      totalShareCentavos: 150_000,
      totalPaidOutCentavos: 0,
      serviceRatingAvg: 4.8
    }).trigger,
    true
  );

  const analytics = buildPartnerRevenueAnalytics(
    [{ partnerCode: "WFP-1", customerName: "Partner A", totalSalesCentavos: 500_000, totalShareCentavos: 300_000, sharePercent: 60 }],
    [],
    [],
    nowMs
  );
  assert.equal(analytics.monthlySeries.length, 6);
  assert.match(exportPartnersCsv([{ partnerCode: "WFP-1", customerName: "Partner A", liabilityBalanceCentavos: 600_000 }]), /HIGH_RISK/);
  assert.ok(renderQrSvg("WFP-TEST-01").includes("<svg"));
  assert.ok(
    buildRepairSummaryPrintHtml(
      { id: "j1", jobCode: "WF-1", status: "COMPLETED", completedAtMillis: nowMs },
      null,
      [{ jobId: "j1", stageName: "Pickup", rating: 5, feedback: "Fast" }]
    ).includes("Pickup: 5★")
  );
});

test("Windows Desktop Technician Reschedule/Delay returns job order to Open Jobs", () => {
  assert.equal(shouldReturnJobToOpenOnScheduleChange("TECHNICIAN", "RESCHEDULED", false), true);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("TECHNICIAN", "DELAYED", false), true);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("TECHNICIAN", "ON_SCHEDULE", true), true);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("TECHNICIAN", "ON_SCHEDULE", false), false);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("MANAGER", "RESCHEDULED", false), false);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("ADMIN", "DELAYED", false), false);

  const rendererDir = path.join(WINDOWS_APP_DIR, "renderer");
  const firebaseSvc = fs.readFileSync(path.join(rendererDir, "firebase-service.mjs"), "utf8");
  const appJs = fs.readFileSync(path.join(rendererDir, "app.js"), "utf8");
  assert.ok(firebaseSvc.includes('from "/shared-logic.mjs"'));
  assert.ok(firebaseSvc.includes("shouldReturnJobToOpenOnScheduleChange"));
  assert.ok(firebaseSvc.includes('updates.status = "OPEN"'));
  assert.ok(appJs.includes("mSchedOpenNotice"));
  assert.ok(appJs.includes("res?.returnedToOpen"));
});

test("Windows Desktop: Admin/Co-Admin-only Departments & Area Coverage, Operations isolation, and Partner Segregation", () => {
  const partnerDepartments = [
    {
      id: "pdept_lapu",
      name: "Lapu-Lapu PisoWiFi",
      coverageAreas: ["Lapu-Lapu City", "Mactan"],
      branchId: "br_lapu",
      branchName: "Lapu Hub",
      managerEmails: ["lapu.pm@wifast.ph"],
      active: true
    }
  ];
  const branches = [
    {
      id: "br_cebu",
      name: "Cebu Hub",
      cityArea: "Cebu City",
      coverageAreas: ["Cebu City", "Mandaue City"],
      partnerManagerEmails: ["cebu.pm@wifast.ph"],
      active: true
    }
  ];
  const partnerManagers = [
    { email: "lapu.pm@wifast.ph", displayName: "Lapu PM", managerType: "PISOWIFI_PARTNER", status: "ACTIVE" },
    { email: "cebu.pm@wifast.ph", displayName: "Cebu PM", managerType: "PISOWIFI_PARTNER", status: "ACTIVE" }
  ];

  const resolved = resolvePartnerAssignmentForArea({
    cityArea: "Mandaue City",
    partnerDepartments,
    branches,
    partnerManagers
  });
  assert.equal(resolved.branchId, "br_cebu");
  assert.equal(resolved.assignedManagerEmail, "cebu.pm@wifast.ph");

  const partners = [
    { id: "p1", cityArea: "Mactan", departmentId: "pdept_lapu", assignedManagerEmail: "lapu.pm@wifast.ph" },
    { id: "p2", cityArea: "Cebu City", branchId: "br_cebu", assignedManagerEmail: "cebu.pm@wifast.ph" }
  ];
  assert.equal(doesPartnerManagerOwnPartner({ managerEmail: "lapu.pm@wifast.ph", partner: partners[0], partnerDepartments, branches }), true);
  assert.deepEqual(
    filterPartnersForPartnerManager({ managerEmail: "cebu.pm@wifast.ph", partners, partnerDepartments, branches }).map((p) => p.id),
    ["p2"]
  );

  const rendererDir = path.join(WINDOWS_APP_DIR, "renderer");
  const mgrWs = fs.readFileSync(path.join(rendererDir, "manager-workspace.mjs"), "utf8");
  const admWs = fs.readFileSync(path.join(rendererDir, "admin-workspace.mjs"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(rendererDir, "firebase-service.mjs"), "utf8");

  assert.ok(!mgrWs.includes('id: "mgr-depts"'));
  assert.ok(!mgrWs.includes('id: "mgr-branches"'));
  assert.ok(admWs.includes('id: "adm-branches"'));
  assert.ok(admWs.includes('id: "adm-partners"'));
  assert.ok(admWs.includes("renderAdminPartnerSegregationTab"));
  assert.ok(firebaseSvc.includes("assertAdminActor"));
  assert.ok(firebaseSvc.includes("export async function adminSegregatePisoWifiPartner("));
});

test("Windows Desktop: Realtime Visitors Monitoring summarizes sessions and wires presence + Admin UI", () => {
  const now = 1_800_000_000_000;
  const sessions = [
    {
      id: "win_admin_1",
      visitorName: "Glenn Admin",
      visitorRole: "ADMIN",
      platform: "WINDOWS",
      surface: "ADMIN_DASHBOARD",
      activeTab: "adm-overview",
      status: "ONLINE",
      lastSeenAtMillis: now - 10_000
    },
    {
      id: "web_guest_1",
      visitorName: "Guest Visitor",
      visitorRole: "GUEST",
      platform: "WEB",
      surface: "STOREFRONT",
      status: "ONLINE",
      lastSeenAtMillis: now - (VISITOR_ONLINE_WINDOW_MILLIS + 10_000)
    },
    {
      id: "and_off_1",
      visitorName: "Offline Android",
      visitorRole: "CUSTOMER",
      platform: "ANDROID",
      surface: "CUSTOMER_WORKSPACE",
      status: "ONLINE",
      lastSeenAtMillis: now - (VISITOR_IDLE_WINDOW_MILLIS + 10_000)
    }
  ];

  const summary = summarizeVisitorSessions(sessions, now);
  assert.equal(summary.liveTotal, 2);
  assert.equal(summary.onlineCount, 1);
  assert.equal(summary.idleCount, 1);
  assert.equal(summary.offlineCount, 1);
  assert.equal(summary.windowsCount, 1);
  assert.equal(summary.webCount, 1);
  assert.equal(summary.adminCount, 1);
  assert.equal(summary.guestCount, 1);

  assert.deepEqual(
    filterVisitorSessions(sessions, { filter: "WINDOWS", includeOffline: false, nowMillis: now }).map((s) => s.id),
    ["win_admin_1"]
  );
  assert.equal(getEffectiveVisitorState(sessions[2], now), "OFFLINE");
  assert.equal(formatVisitorSurfaceLabel("ADMIN_DASHBOARD", "adm-overview"), "Admin Hub • adm-overview");
  assert.equal(formatRelativeLastSeen(now - 5_000, now), "Just now");

  const rendererDir = path.join(WINDOWS_APP_DIR, "renderer");
  const appJs = fs.readFileSync(path.join(rendererDir, "app.js"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(rendererDir, "firebase-service.mjs"), "utf8");
  const admWs = fs.readFileSync(path.join(rendererDir, "admin-workspace.mjs"), "utf8");

  assert.ok(firebaseSvc.includes("export async function upsertVisitorSession("));
  assert.ok(firebaseSvc.includes("export async function adminClearOfflineVisitors("));
  assert.ok(appJs.includes("syncVisitorPresence"));
  assert.ok(appJs.includes("onVisitorSessions"));
  assert.ok(admWs.includes("Realtime Visitors Monitor"));
  assert.ok(admWs.includes("admClearOfflineVisitorsBtn"));
});






