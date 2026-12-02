import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { spawnSync } from "node:child_process";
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
  classifyFaqCategory,
  computeLast6MonthsCategoryAvgCosts,
  computeNewRatingAverage,
  computePartnerTier,
  computeRoiBreakEven,
  computeWarrantyStatus,
  doesManagerControlJobDepartment,
  estimateServiceCost,
  evaluateDiagnosticQuiz,
  exportPartnersCsv,
  extractReferralCodeFromInput,
  filterOpenJobsForTechnician,
  findNearestBranchForArea,
  formatActionableErrorWithNextStep,
  formatCentavos,
  generateAffiliateCodeForUid,
  generatePartnerCodeForUid,
  getDepartmentScopedTechnicians,
  isBranchCoveringArea,
  isPartnerHighRisk,
  normalizeBannerLinkUrl,
  normalizeBeepConfig,
  normalizeBrowserUrl,
  normalizeEmailId,
  parsePesosToCentavos,
  recommendAutoSchedule,
  renderQrSvg,
  resolveManagerType,
  resolveRepair5StepIndex,
  resolveRepairStage,
  searchKnowledgeBase,
  shouldTriggerAutoPayout,
  sortTechniciansOnlineFirst,
  validateProductOrderInput,
  validateRepairRequestInput
} from "../public/shared-logic.mjs";

import {
  HISTORY_JOB_STATUSES,
  computeRevenueBuckets,
  escapeHtml,
  renderRepairProgressBadgeSystem,
  renderRevenueSvgChart,
  statusPillClass
} from "../public/ui-helpers.mjs";

import { startWebAppServer } from "../server.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const WEB_APP_DIR = path.resolve(__dirname, "..");
const PUBLIC_DIR = path.join(WEB_APP_DIR, "public");

test("Web App Firebase config matches project, named DB, and Primary Admin", () => {
  assert.equal(FIREBASE_CONFIG.projectId, "gen-lang-client-0101998663");
  assert.equal(FIREBASE_CONFIG.authDomain, "gen-lang-client-0101998663.firebaseapp.com");
  assert.equal(
    FIRESTORE_DATABASE_ID,
    "ai-studio-android-wifastre-e80bcfbd-4fdf-4d3d-a776-5c66dd291b89"
  );
  assert.equal(PRIMARY_ADMIN_EMAIL, "a27glenn@gmail.com");
});

test("Shared catalog and pricing parity holds for Web App", () => {
  assert.equal(REPAIR_CATEGORIES.length, 8);
  assert.equal(PRODUCT_CATEGORIES.length, 7);
  assert.equal(DEVICE_ESTIMATE_CATALOG.length, 8);
  assert.equal(FAQ_ITEMS.length, 8);
  assert.ok(CITY_GPS_PRESETS.length >= 5);

  assert.equal(parsePesosToCentavos("700"), 70000);
  assert.match(formatCentavos(70000), /700\.00/);

  const breakdown = calculateCommissionBreakdown({
    laborCentavos: 70000,
    partsCentavos: 35000,
    travelCentavos: 15000,
    otherCentavos: 0,
    commissionRatePercent: 20,
    discountCentavos: 10000
  });
  assert.equal(breakdown.totalCustomerChargeCentavos, 110000);
  assert.equal(breakdown.commissionCentavos, 14000);

  const fee = calculateDeliveryFeeCentavos(5, 2500, 1500);
  assert.equal(fee, 10000);
  assert.equal(calculateOrderTotalCentavos(120000, 2, fee, 5000), 245000);

  assert.equal(normalizeEmailId("A27Glenn@gmail.com"), "a27glenn_gmail_com");
  assert.equal(normalizeBrowserUrl("wifast.example.com"), "https://wifast.example.com");
  assert.equal(generateAffiliateCodeForUid("abc12345xyz"), "WFABC12345");
  assert.equal(
    extractReferralCodeFromInput("https://gen-lang-client-0101998663.web.app/product?id=p1&ref=wf123abc&type=product"),
    "WF123ABC"
  );
  assert.equal(
    buildAffiliateInviteLink({ code: "WF9988", targetType: "APP_DOWNLOAD" }),
    `${APP_INVITE_BASE_URL}?ref=WF9988`
  );
  assert.equal(
    buildAffiliateInviteLink({ code: "WF9988", targetType: "PRODUCT_ORDER", productId: "prod_1" }),
    `${PRODUCT_SHARE_BASE_URL}?id=prod_1&ref=WF9988&type=product`
  );

  for (const device of DEVICE_ESTIMATE_CATALOG) {
    for (const issue of device.issues) {
      const est = estimateServiceCost(device.deviceType, issue.issueTitle);
      assert.ok(est.totalMaxCentavos >= est.totalMinCentavos);
      assert.ok(est.totalMinCentavos > 0);
    }
  }

  assert.ok(
    validateRepairRequestInput({
      deviceModel: "",
      problemDescription: "No power",
      cityArea: "Quezon City",
      fullAddress: "123 Main St",
      contactPhone: "09171234567"
    })
  );
  assert.ok(
    validateProductOrderInput({
      product: { active: true, stockCount: 2, unitLabel: "kit" },
      quantity: 5,
      contactPhone: "09171234567",
      deliveryAddress: "123 Main St",
      cityArea: "Cebu"
    })
  );
  assert.equal(computeNewRatingAverage(4.5, 2, 3).ratingAvg, 4);
});

test("UI helpers, repair badge pills, beep settings, and online courier sorting match Windows parity", () => {
  assert.equal(escapeHtml(`<b>"hi"</b>`), "&lt;b&gt;&quot;hi&quot;&lt;/b&gt;");
  assert.equal(statusPillClass("COMPLETED"), "pill-success");
  assert.ok(HISTORY_JOB_STATUSES.has("COMPLETED"));

  assert.equal(resolveRepairStage({ status: "PENDING" }).stageKey, "PENDING");
  assert.equal(resolveRepairStage({ status: "ACCEPTED", fieldTrackingStatus: "ON_THE_WAY" }).stageKey, "ONGOING");
  assert.equal(resolveRepairStage({ status: "IN_PROGRESS" }).stageKey, "ONGOING");
  assert.equal(resolveRepairStage({ status: "COMPLETED" }).stageKey, "COMPLETED");

  const badgeHtml = renderRepairProgressBadgeSystem({ status: "IN_PROGRESS" });
  assert.ok(badgeHtml.includes("repair-badge-system"));
  assert.ok(badgeHtml.includes("repair-stage-badge--ongoing"));

  const buckets = computeRevenueBuckets(
    [{ status: "COMPLETED", quotedTotalCentavos: 125000, updatedAt: Date.now() }],
    [{ status: "DELIVERED", totalCentavos: 45000, deliveredAt: Date.now() }],
    "WEEKLY"
  );
  assert.equal(buckets.length, 7);
  assert.ok(renderRevenueSvgChart(buckets).includes("<svg"));

  const sorted = sortTechniciansOnlineFirst([
    { techId: "t1", displayName: "Offline", isOnline: false, ratingAvg: 5 },
    { techId: "t2", displayName: "Online", isOnline: true, ratingAvg: 4 }
  ]);
  assert.equal(sorted[0].techId, "t2");

  const beep = normalizeBeepConfig({ notificationBeepPreset: "CHIME", notificationBeepFreqHz: 1100 });
  assert.equal(beep.preset, "CHIME");
  assert.equal(beep.freqHz, 1100);
  assert.ok(BEEP_PRESETS.CHIME);
  assert.equal(normalizeBannerLinkUrl("promo.wifast.ph/deal"), "https://promo.wifast.ph/deal");
  assert.equal(normalizeBannerLinkUrl("javascript:alert(1)"), "");
});

test("All Web App JS/MJS files pass syntax check and use relative browser module imports", () => {
  const serverRes = spawnSync(process.execPath, ["--check", path.join(WEB_APP_DIR, "server.mjs")], { encoding: "utf8" });
  assert.equal(serverRes.status, 0, serverRes.stderr);

  const browserScripts = [
    "shared-logic.mjs",
    "ui-helpers.mjs",
    "chart-renderer.mjs",
    "firebase-service.mjs",
    "technician-workspace.mjs",
    "manager-workspace.mjs",
    "admin-workspace.mjs",
    "app.js",
    "sw.js"
  ];
  for (const rel of browserScripts) {
    const filePath = path.join(PUBLIC_DIR, rel);
    assert.ok(fs.existsSync(filePath), `Missing ${rel}`);
    const check = spawnSync(process.execPath, ["--check", filePath], { encoding: "utf8" });
    assert.equal(check.status, 0, `Syntax check failed for ${rel}: ${check.stderr}`);

    const code = fs.readFileSync(filePath, "utf8");
    const bareRootImport = /from\s+["']\/[a-zA-Z0-9_-]+\.(mjs|js)["']/;
    assert.equal(bareRootImport.test(code), false, `${rel} should use relative ./ imports for Firebase Hosting compatibility`);
  }

  // Also ensure sw.js is valid classic script in a clean vm context
  new vm.Script(fs.readFileSync(path.join(PUBLIC_DIR, "sw.js"), "utf8"), { filename: "sw.js" });
});

test("Web App HTML, manifest, Firebase Hosting configs, and workflow parity assertions", () => {
  const indexHtml = fs.readFileSync(path.join(PUBLIC_DIR, "index.html"), "utf8");
  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(PUBLIC_DIR, "firebase-service.mjs"), "utf8");
  const techWs = fs.readFileSync(path.join(PUBLIC_DIR, "technician-workspace.mjs"), "utf8");
  const mgrWs = fs.readFileSync(path.join(PUBLIC_DIR, "manager-workspace.mjs"), "utf8");
  const admWs = fs.readFileSync(path.join(PUBLIC_DIR, "admin-workspace.mjs"), "utf8");
  const stylesCss = fs.readFileSync(path.join(PUBLIC_DIR, "styles.css"), "utf8");
  const manifest = JSON.parse(fs.readFileSync(path.join(PUBLIC_DIR, "manifest.webmanifest"), "utf8"));
  const hostingCfg = JSON.parse(fs.readFileSync(path.join(WEB_APP_DIR, "firebase.json"), "utf8"));

  assert.equal(manifest.name, "WiFast Repair Hub");
  assert.equal(hostingCfg.hosting.public, "public");
  assert.ok(firebaseSvc.includes("getFirestore(app, FIRESTORE_DATABASE_ID)"));
  assert.ok(firebaseSvc.includes("handleAuthRedirectResult"));
  assert.ok(firebaseSvc.includes("signInWithGoogleCrossPlatform"));
  assert.ok(firebaseSvc.includes("saveMarketplaceBanner"));
  assert.ok(firebaseSvc.includes("managerMarkJobCompleted"));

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
    assert.ok(indexHtml.includes(`id="${id}"`), `Missing #${id} in web-app index.html`);
  }

  assert.ok(appJs.includes("handleAuthRedirectResult"));
  assert.ok(appJs.includes("signInWithGoogleCrossPlatform"));
  assert.ok(appJs.includes("subscribeCustomerWorkspace"));
  assert.ok(appJs.includes("subscribeTechnicianStreams"));
  assert.ok(appJs.includes("subscribePrivilegedStreams"));
  assert.ok(appJs.includes("renderRepairProgressBadgeSystem"));
  assert.ok(appJs.includes("mScheduleForm"));
  assert.ok(!appJs.includes("modalChatForm"), "Job message form must stay removed from job modal");
  assert.ok(appJs.includes("openProductDetailModal"));
  assert.ok(appJs.includes("playConfiguredNotificationBeep"));
  assert.ok(appJs.includes("wifast_workspace_mode_"));
  assert.ok(appJs.includes("wifast_inbound_ref"));
  assert.ok(appJs.includes("managerMarkJobCompleted"));

  assert.ok(mgrWs.includes("mgrBannerForm"));
  assert.ok(mgrWs.includes("msTestBeepBtn"));
  assert.ok(mgrWs.includes("export const MANAGER_TABS"));
  assert.ok(techWs.includes("export const TECHNICIAN_TABS"));
  assert.ok(admWs.includes("export const ADMIN_TABS"));
  assert.ok(stylesCss.includes(".repair-stage-badge--ongoing"));

  assert.ok(indexHtml.includes('id="frontStoreView"'), "Web app must include #frontStoreView public storefront");
  assert.ok(indexHtml.includes('id="fsDownloadAndroidBtn"'), "Missing #fsDownloadAndroidBtn in index.html");
  assert.ok(indexHtml.includes('id="fsInstallWebBtn"'), "Missing #fsInstallWebBtn in index.html");
  assert.ok(indexHtml.includes("30-Day Warranty Terms"), "Footer must reflect 30-Day Warranty Terms");
  assert.ok(indexHtml.includes('id="aiAssistantBtn"'), "Missing #aiAssistantBtn in web-app index.html");
  assert.ok(indexHtml.includes('id="tab-pisowifi-partner"'), "Missing #tab-pisowifi-partner in web-app index.html");
  assert.ok(appJs.includes("mountCategoryCostAreaChart"));
  assert.ok(appJs.includes("submitStageSurvey"));
  assert.ok(appJs.includes("openQrScannerModal"));
  assert.ok(appJs.includes("prefers-color-scheme: dark"));
  assert.ok(appJs.includes("qrGenDownloadPngBtn"));
  assert.ok(appJs.includes("data-wishlist-toggle"));
  assert.ok(appJs.includes("data-compare-product"));
  assert.ok(appJs.includes("data-inline-chat-form"));
  assert.ok(appJs.includes("IntersectionObserver"));
  assert.ok(appJs.includes("transitionend"));
  assert.ok(stylesCss.includes("[data-theme=\"light\"]"));
  assert.ok(stylesCss.includes("object-fit: contain"));
  assert.ok(stylesCss.includes("qrLaserSweep"));
  assert.ok(stylesCss.includes("ai-chat-bubble--light"));
  assert.ok(firebaseSvc.includes("COMING_SOON"));
  assert.ok(firebaseSvc.includes("submitProductReview"));
  assert.ok(firebaseSvc.includes("applyForPisoWifiPartner"));
});

test("Batch B shared-logic parity: 5-step tracker, warranty, 6-mo avg cost, quiz, auto-schedule, branch coverage, KB, QR & partners", () => {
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
  const preWarranty = computeWarrantyStatus({ status: "IN_PROGRESS" }, nowMs);
  assert.equal(preWarranty.warrantyDays, 30);
  assert.match(preWarranty.label, /30-day standard warranty/);
  const activeWarranty = computeWarrantyStatus(
    { status: "COMPLETED", completedAtMillis: nowMs - 10 * 86_400_000 },
    nowMs
  );
  assert.equal(activeWarranty.isExpired, false);
  assert.equal(activeWarranty.remainingDays, 20);
  const expiredWarranty = computeWarrantyStatus(
    { status: "COMPLETED", warrantyDays: 30, completedAtMillis: nowMs - 40 * 86_400_000 },
    nowMs
  );
  assert.equal(expiredWarranty.isExpired, true);
  assert.equal(expiredWarranty.remainingDays, 0);

  const chartData = computeLast6MonthsCategoryAvgCosts(
    [
      { category: "Pisowifi Repair", quotedTotalCentavos: 100000, updatedAt: nowMs },
      { category: "Pisowifi Repair", quotedTotalCentavos: 200000, updatedAt: nowMs }
    ],
    nowMs
  );
  assert.equal(chartData.series.length, 6);
  assert.ok(chartData.categories.includes("Pisowifi Repair"));
  assert.equal(chartData.series[5]["Pisowifi Repair"], 1500);

  const quizRes = evaluateDiagnosticQuiz({ device: "pisowifi", symptom: "coinslot_portal", when: "today", env: "surge" });
  assert.equal(quizRes.category, "Pisowifi Repair");
  assert.equal(quizRes.urgency, "HIGH");
  assert.ok(quizRes.estimatedCostCentavos > 0);

  const branches = [{ id: "b1", name: "QC Hub", cityArea: "Quezon City", coverageAreas: ["Commonwealth"], active: true }];
  assert.equal(isBranchCoveringArea(branches, "Quezon City"), true);
  assert.equal(isBranchCoveringArea(branches, "Davao City"), false);
  assert.equal(findNearestBranchForArea(branches, "Quezon City").covered, true);
  const uncovered = findNearestBranchForArea(branches, "Baguio");
  assert.equal(uncovered.covered, false);
  assert.match(uncovered.message, /Coming Soon/i);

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
  assert.equal(sched.coveredByBranch, true);

  let recents = [];
  for (const term of ["coinslot", "sd card", "tubig", "aircon", "mikrotik", "Coinslot", "psu"]) {
    recents = addRecentKbSearch(recents, term, 5);
  }
  assert.equal(recents.length, 5);
  assert.equal(recents[0], "psu");
  assert.equal(recents[1], "Coinslot");
  assert.ok(searchKnowledgeBase("coinslot").length >= 1);
  assert.equal(classifyFaqCategory({ topic: "PisoWiFi Billing", title: "Payout & Payment", summary: "GCash invoice fee" }), "Billing");
  assert.equal(classifyFaqCategory({ topic: "PisoWiFi Network", title: "Portal Voucher", summary: "SSID hotspot" }), "PisoWiFi");
  assert.ok(searchKnowledgeBase("", "Billing").length >= 1);

  const errStr = formatActionableErrorWithNextStep(new Error("permission-denied"), "Save partner");
  assert.equal(typeof errStr, "string");
  assert.match(errStr, /Save partner failed:/);
  assert.match(errStr, /Next step:/);

  assert.match(generatePartnerCodeForUid("uid_abc123"), /^WFP-/);
  assert.equal(computePartnerTier(3_500_000), "GOLD");
  assert.equal(isPartnerHighRisk({ liabilityBalanceCentavos: 600_000, highRiskThresholdCentavos: 500_000 }), true);
  assert.equal(isPartnerHighRisk({ liabilityBalanceCentavos: 200_000, highRiskThresholdCentavos: 500_000 }), false);
  const roi = computeRoiBreakEven({ machineCostPesos: 18000, monthlyGrossSalesPesos: 9000, sharePercent: 60, monthlyMaintenancePesos: 600 });
  assert.equal(roi.monthlyNetSharePesos, 4800);
  assert.ok(roi.paybackMonths > 0);
  const payoutCheck = shouldTriggerAutoPayout({
    autoPayoutEnabled: true,
    autoPayoutMilestoneCentavos: 100_000,
    autoPayoutMinRating: 4.0,
    totalShareCentavos: 150_000,
    totalPaidOutCentavos: 0,
    serviceRatingAvg: 4.8
  });
  assert.equal(payoutCheck.trigger, true);

  const analytics = buildPartnerRevenueAnalytics(
    [{ partnerCode: "WFP-1", customerName: "Partner A", totalSalesCentavos: 500_000, totalShareCentavos: 300_000, sharePercent: 60 }],
    [],
    [],
    nowMs
  );
  assert.equal(analytics.monthlySeries.length, 6);
  assert.equal(analytics.predictiveTrendSeries.length, 3);
  assert.match(exportPartnersCsv([{ partnerCode: "WFP-1", customerName: "Partner A", liabilityBalanceCentavos: 600_000 }]), /HIGH_RISK/);

  const qrSvg = renderQrSvg("WFP-TEST-01");
  assert.ok(qrSvg.includes("<svg"));
  const reportHtml = buildRepairSummaryPrintHtml(
    { id: "j1", jobCode: "WF-1", status: "COMPLETED", completedAtMillis: nowMs },
    null,
    [{ jobId: "j1", stageName: "Quality Check", rating: 5, feedback: "Clean work" }]
  );
  assert.ok(reportHtml.includes("Quality Check: 5★"));
});

test("Web App HTTP server serves assets, COOP header, SPA routes, icon fallback, and 404s cleanly", async () => {
  const { server, port, host } = await startWebAppServer({ port: 0, host: "127.0.0.1" });
  const baseUrl = `http://${host}:${port}`;

  try {
    const healthRes = await fetch(`${baseUrl}/health`);
    assert.equal(healthRes.status, 200);
    const healthJson = await healthRes.json();
    assert.equal(healthJson.ok, true);

    const rootRes = await fetch(`${baseUrl}/`);
    assert.equal(rootRes.status, 200);
    assert.match(rootRes.headers.get("content-type") || "", /text\/html/);
    assert.equal(rootRes.headers.get("cross-origin-opener-policy"), "same-origin-allow-popups");
    const rootHtml = await rootRes.text();
    assert.ok(rootHtml.includes("WiFast Repair Hub"));

    const spaRes = await fetch(`${baseUrl}/product?id=prod_1&ref=WF9988&type=product`);
    assert.equal(spaRes.status, 200);
    assert.match(spaRes.headers.get("content-type") || "", /text\/html/);
    assert.ok((await spaRes.text()).includes('id="workspaceView"'));

    const assetChecks = [
      ["/styles.css", /text\/css/],
      ["/app.js", /application\/javascript/],
      ["/firebase-service.mjs", /application\/javascript/],
      ["/technician-workspace.mjs", /application\/javascript/],
      ["/manager-workspace.mjs", /application\/javascript/],
      ["/admin-workspace.mjs", /application\/javascript/],
      ["/manifest.webmanifest", /application\/manifest\+json/],
      ["/sw.js", /application\/javascript/],
      ["/icon.svg", /image\/svg\+xml/],
      ["/hero-repair-hub.svg", /image\/svg\+xml/],
      ["/icon.png", /image\/svg\+xml/]
    ];

    for (const [route, typePattern] of assetChecks) {
      const res = await fetch(`${baseUrl}${route}`);
      assert.equal(res.status, 200, `Expected 200 for ${route}`);
      assert.match(res.headers.get("content-type") || "", typePattern, `Unexpected content-type for ${route}`);
    }

    const missingAsset = await fetch(`${baseUrl}/does-not-exist.js`);
    assert.equal(missingAsset.status, 404);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("Department-scoped open jobs, claim approval fallback, Partner Manager isolation, and Service Rates parity", () => {
  const departments = [
    {
      id: "dept_piso",
      name: "PisoWiFi Ops",
      active: true,
      serviceCategories: ["Pisowifi Repair"],
      managerEmails: ["ops.mgr@wifast.ph"],
      technicianIds: ["tech_a"]
    },
    {
      id: "dept_aircon",
      name: "Aircon Ops",
      active: true,
      serviceCategories: ["Aircon Repair"],
      managerEmails: ["aircon.mgr@wifast.ph"],
      technicianIds: ["tech_b"]
    }
  ];

  // Department manager controls matching category even when job.departmentId is blank
  assert.equal(
    doesManagerControlJobDepartment("ops.mgr@wifast.ph", false, { category: "Pisowifi Repair", departmentId: "" }, departments),
    true
  );
  assert.equal(
    doesManagerControlJobDepartment("aircon.mgr@wifast.ph", false, { category: "Pisowifi Repair", departmentId: "" }, departments),
    false
  );
  assert.equal(
    doesManagerControlJobDepartment("anyone@wifast.ph", true, { category: "Pisowifi Repair", departmentId: "dept_aircon" }, departments),
    true
  );

  // Department-scoped technicians list matches serviceCategories
  const scoped = getDepartmentScopedTechnicians(
    [
      { techId: "tech_a", displayName: "Tech A" },
      { techId: "tech_b", displayName: "Tech B" }
    ],
    { departmentId: "dept_piso", category: "Pisowifi Repair" },
    "ops.mgr@wifast.ph",
    false,
    departments
  );
  assert.deepEqual(scoped.map((t) => t.techId), ["tech_a"]);

  // Open jobs only appear to technicians belonging to the job's department (plus un-scoped or own claim)
  const openJobs = [
    { id: "j_piso", status: "OPEN", category: "Pisowifi Repair", departmentId: "dept_piso" },
    { id: "j_aircon", status: "OPEN", category: "Aircon Repair", departmentId: "dept_aircon" },
    { id: "j_general", status: "OPEN", category: "Hardware Repair", departmentId: "" }
  ];
  const visibleToTechA = filterOpenJobsForTechnician(openJobs, "tech_a", departments);
  assert.deepEqual(visibleToTechA.map((j) => j.id), ["j_piso", "j_general"]);

  // Partner Manager isolation and rate editability across web modules
  assert.equal(resolveManagerType({ managerType: "PISOWIFI_PARTNER" }), "PISOWIFI_PARTNER");
  assert.equal(resolveManagerType({}), "OPERATIONS");

  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const mgrWs = fs.readFileSync(path.join(PUBLIC_DIR, "manager-workspace.mjs"), "utf8");
  const admWs = fs.readFileSync(path.join(PUBLIC_DIR, "admin-workspace.mjs"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(PUBLIC_DIR, "firebase-service.mjs"), "utf8");

  assert.ok(mgrWs.includes("export const PARTNER_MANAGER_TABS"));
  assert.ok(mgrWs.includes("export function renderPartnerManagerTab"));
  assert.ok(!mgrWs.includes('id: "mgr-partners"'), "Operations MANAGER_TABS must not contain PisoWiFi Partners");
  assert.ok(mgrWs.includes("msInstallation"));
  assert.ok(admWs.includes("amPresetPartnerBtn"));
  assert.ok(admWs.includes("asInstallation"));
  assert.ok(appJs.includes("customerServiceRatesCard"));
  assert.ok(appJs.includes("repairsQuickBookInstallBtn"));
  assert.ok(appJs.includes("PARTNER_MANAGER"));
  assert.ok(firebaseSvc.includes("isPartnerManager"));
  assert.ok(firebaseSvc.includes("defaultInstallationCentavos"));
});
