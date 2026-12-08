import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

import {
  ANNOUNCEMENT_POPUP_DURATION_MS,
  AI_UNKNOWN_FALLBACK,
  APP_INVITE_BASE_URL,
  BEEP_PRESETS,
  CITY_GPS_PRESETS,
  DEVICE_ESTIMATE_CATALOG,
  FAQ_ITEMS,
  FIREBASE_CONFIG,
  FIRESTORE_DATABASE_ID,
  MANAGER_WORKFLOW_FAQS,
  MAX_COLLECTORS_PER_PARTNER_MANAGER,
  PARTNER_MANAGER_WORKFLOW_FAQS,
  PRIMARY_ADMIN_EMAIL,
  PRODUCT_CATEGORIES,
  PRODUCT_SHARE_BASE_URL,
  REPAIR_CATEGORIES,
  TECHNICIAN_WORKFLOW_FAQS,
  addRecentKbSearch,
  answerRepairAiAssistantQuery,
  buildAffiliateInviteLink,
  buildExternalBrowserLaunchUrl,
  buildPartnerRevenueAnalytics,
  buildRepairSummaryPrintHtml,
  buildUnifiedPartnerHistory,
  calculateCommissionBreakdown,
  canAdminApproveJob,
  canTechnicianMarkCompleted,
  calculateDeliveryFeeCentavos,
  calculateOrderTotalCentavos,
  classifyFaqCategory,
  computeCollectionBreakdown,
  computeLast6MonthsCategoryAvgCosts,
  computeNewRatingAverage,
  computePartnerTier,
  computeRoiBreakEven,
  computeWarrantyStatus,
  doesAnnouncementTargetWorkspace,
  doesManagerControlJobDepartment,
  doesPartnerManagerOwnPartner,
  estimateServiceCost,
  evaluateDiagnosticQuiz,
  exportPartnersCsv,
  extractReferralCodeFromInput,
  filterNotificationsForWorkspace,
  filterOpenJobsForTechnician,
  filterPartnerHistoryAfterReset,
  filterPartnersForPartnerManager,
  filterVisitorSessions,
  findNearestBranchForArea,
  formatActionableErrorWithNextStep,
  formatCentavos,
  formatRelativeLastSeen,
  formatShortDate,
  formatVisitorSurfaceLabel,
  generateAffiliateCodeForUid,
  generatePartnerCodeForUid,
  getDepartmentScopedTechnicians,
  getEffectiveVisitorState,
  hasCustomerRecordedPayment,
  isBranchCoveringArea,
  isInAppMessengerBrowser,
  isPartnerHighRisk,
  normalizeAdSenseConfig,
  normalizeBannerLinkUrl,
  normalizeBeepConfig,
  normalizeBrowserUrl,
  normalizeEmailId,
  parseDateInputToMillis,
  parsePesosToCentavos,
  recommendAutoSchedule,
  generateDeterministicQrMatrix,
  renderQrSvg,
  resolveCollectorSaveStatus,
  resolveDepartmentAndBranchForRepair,
  resolveManagerRecipientUidsForRepair,
  resolveManagerType,
  resolvePartnerAssignmentForArea,
  resolvePayoutGrossCentavos,
  resolveRepair5StepIndex,
  resolveRepairStage,
  searchKnowledgeBase,
  shouldShowAnnouncementPopup,
  shouldReturnJobToOpenOnScheduleChange,
  shouldTriggerAutoPayout,
  sortTechniciansOnlineFirst,
  summarizePartnerHistory,
  summarizeVisitorSessions,
  VISITOR_IDLE_WINDOW_MILLIS,
  VISITOR_ONLINE_WINDOW_MILLIS,
  validateProductOrderInput,
  validateRepairRequestInput
} from "../public/shared-logic.mjs";

import {
  SUPPORTED_LANGUAGES,
  normalizeLanguageCode,
  translateUi
} from "../public/i18n.mjs";

import { normalizePartnerChartData } from "../public/chart-renderer.mjs";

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
  assert.equal(APP_INVITE_BASE_URL, "https://wifast-hub.web.app");
  assert.equal(PRODUCT_SHARE_BASE_URL, "https://wifast-hub.web.app/product");
  assert.equal(
    extractReferralCodeFromInput("https://wifast-hub.web.app/product?id=p1&ref=wf123abc&type=product"),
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
  assert.equal(
    buildAffiliateInviteLink({
      code: "WFA3EGQ4FC",
      targetType: "APP_DOWNLOAD",
      customAppBaseUrl: "https://gen-lang-client-0101998663.web.app",
      customProductBaseUrl: "https://gen-lang-client-0101998663.web.app/product"
    }),
    "https://wifast-hub.web.app?ref=WFA3EGQ4FC"
  );
  assert.equal(
    buildAffiliateInviteLink({
      code: "WFA3EGQ4FC",
      targetType: "REPAIR_JOB",
      customAppBaseUrl: "https://gen-lang-client-0101998663.web.app",
      customProductBaseUrl: "https://gen-lang-client-0101998663.web.app/product"
    }),
    "https://wifast-hub.web.app?ref=WFA3EGQ4FC&type=repair"
  );
  assert.equal(
    buildAffiliateInviteLink({
      code: "WFA3EGQ4FC",
      targetType: "PRODUCT_ORDER",
      customAppBaseUrl: "https://gen-lang-client-0101998663.web.app",
      customProductBaseUrl: "https://gen-lang-client-0101998663.web.app/product"
    }),
    "https://wifast-hub.web.app/product?ref=WFA3EGQ4FC&type=product"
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

test("UI helpers, repair badge pills, beep settings, and online courier sorting match Android parity", () => {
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
    "i18n.mjs",
    "qr-encoder.mjs",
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
  const rootHostingCfg = JSON.parse(fs.readFileSync(path.resolve(WEB_APP_DIR, "../firebase.json"), "utf8"));

  assert.equal(manifest.name, "WiFast Repair Hub");
  assert.equal(hostingCfg.hosting.public, "public");
  assert.equal(hostingCfg.hosting.site, "wifast-hub");
  assert.equal(rootHostingCfg.hosting.site, "wifast-hub");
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
  assert.ok(stylesCss.includes(".role-picker-backdrop"));
  assert.ok(stylesCss.includes(".role-picker-modal"));
  assert.ok(indexHtml.includes('class="modal-backdrop role-picker-backdrop hidden"'));
  assert.ok(appJs.includes("closeRolePickerPopup"));
  assert.ok(appJs.includes("updateUnifiedWorkspaceRoleButton"));
  assert.ok(appJs.includes("Account Number:"));
  assert.ok(appJs.includes("Google Account:"));
  assert.ok(!appJs.includes("User UID:"));
  assert.ok(!appJs.includes("Firebase Project:"));
  assert.ok(!appJs.includes("Firestore DB:"));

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

test("City/Branch auto-routing, Manager claim approval, Customer notification scoping, AI fallback, Chart normalization, FAQs & 50-product limit", () => {
  const departments = [
    {
      id: "dept_lapu",
      name: "Lapu-Lapu City Branch Operations",
      active: true,
      serviceCategories: ["Pisowifi Repair", "New Installation"],
      serviceAreas: ["Lapu-Lapu City", "Mactan", "Cordova"],
      managerEmails: ["lapu.mgr@wifast.ph"]
    },
    {
      id: "dept_cebu",
      name: "Cebu Mainland Ops",
      active: true,
      serviceCategories: ["Pisowifi Repair"],
      serviceAreas: ["Cebu City", "Mandaue City"],
      managerEmails: ["cebu.mgr@wifast.ph"]
    }
  ];
  const branches = [
    { id: "br_lapu", name: "Lapu-Lapu City Hub", cityArea: "Lapu-Lapu City", active: true }
  ];

  // Auto-routes "lapu-lapu city" repair request to Lapu-Lapu Department + Manager
  const route = resolveDepartmentAndBranchForRepair({
    category: "Pisowifi Repair",
    cityArea: "lapu-lapu city",
    fullAddress: "Basak, Lapu-Lapu City",
    departments,
    branches
  });
  assert.equal(route.departmentId, "dept_lapu");
  assert.equal(route.branchId, "br_lapu");
  assert.equal(route.matchedBy, "CITY_OR_BRANCH");

  const managers = [
    { uid: "u_lapu", email: "lapu.mgr@wifast.ph", status: "ACTIVE", managerType: "OPERATIONS" },
    { uid: "u_cebu", email: "cebu.mgr@wifast.ph", status: "ACTIVE", managerType: "OPERATIONS" },
    { uid: "u_partner", email: "partner.mgr@wifast.ph", status: "ACTIVE", managerType: "PISOWIFI_PARTNER" }
  ];
  const recipientUids = resolveManagerRecipientUidsForRepair({
    jobDepartmentId: route.departmentId,
    department: route.department,
    departments,
    managers,
    excludeUid: "cust_1"
  });
  assert.deepEqual(recipientUids, ["u_lapu"]);

  // Customer notifications strictly filter out staff alerts and other customers' jobs/orders
  const notifications = [
    { id: "n1", type: "NEW_JOB_PENDING", relatedJobId: "j_other", title: "New Job" },
    { id: "n2", type: "TECH_CLAIM_APPROVAL", relatedJobId: "j_mine", title: "Approve Claim" },
    { id: "n3", type: "JOB_ACCEPTED", relatedJobId: "j_mine", title: "Tech Confirmed" },
    { id: "n4", type: "PROGRESS_UPDATE", relatedJobId: "j_other", title: "Other Cust Update" },
    { id: "n5", type: "PARTNER_HIGH_RISK", relatedJobId: "", title: "Partner Alert" }
  ];
  const custVisible = filterNotificationsForWorkspace(notifications, {
    workspaceMode: "CUSTOMER",
    uid: "cust_1",
    customerJobs: [{ id: "j_mine", customerId: "cust_1" }],
    allJobs: [
      { id: "j_mine", customerId: "cust_1" },
      { id: "j_other", customerId: "cust_2" }
    ]
  });
  assert.deepEqual(custVisible.map((n) => n.id), ["n3"]);

  const partnerMgrVisible = filterNotificationsForWorkspace(notifications, {
    workspaceMode: "PARTNER_MANAGER",
    uid: "u_partner"
  });
  assert.equal(partnerMgrVisible.some((n) => n.id === "n1" || n.id === "n2"), false);
  assert.equal(partnerMgrVisible.some((n) => n.id === "n5"), true);

  // Strict unknown AI fallback & valid WiFast answer
  const unknown = answerRepairAiAssistantQuery({ prompt: "Who won the NBA finals in 1998?" });
  assert.equal(unknown.replyText, AI_UNKNOWN_FALLBACK);
  assert.equal(unknown.suggestedAction, "NONE");

  const validFaq = answerRepairAiAssistantQuery({ prompt: "How does Lapu-Lapu City manager claim approval work?" });
  assert.notEqual(validFaq.replyText, AI_UNKNOWN_FALLBACK);
  assert.ok(validFaq.replyText.length > 20);

  // Partner chart normalization handles salesPesos/payoutsPesos aliases
  const norm = normalizePartnerChartData({
    monthlySeries: [{ month: "Jan", salesPesos: 12000, payoutsPesos: 7200 }],
    forecastSeries: [{ month: "Apr", forecastPesos: 13500 }],
    growthSeries: [{ month: "Apr", mau: 42, uptimePercent: 98.5 }]
  });
  assert.equal(norm.monthly[0].salesPesos, 12000);
  assert.equal(norm.monthly[0].payoutsPesos, 7200);
  assert.equal(norm.forecast[0].forecastPesos, 13500);
  assert.equal(norm.growth[0].uptimePercent, 98.5);

  // Workflow FAQs present for Managers, Partner Managers, and Technicians
  assert.ok(MANAGER_WORKFLOW_FAQS.length >= 3);
  assert.ok(PARTNER_MANAGER_WORKFLOW_FAQS.length >= 3);
  assert.ok(TECHNICIAN_WORKFLOW_FAQS.length >= 3);

  // Check storefront 50-item limit, Edit Job pop-up modal, and Technician Mark Completed from AWAITING_APPROVAL
  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const mgrWs = fs.readFileSync(path.join(PUBLIC_DIR, "manager-workspace.mjs"), "utf8");
  const techWs = fs.readFileSync(path.join(PUBLIC_DIR, "technician-workspace.mjs"), "utf8");
  assert.ok(appJs.includes("state.storefrontProducts.slice(0, 50)"));
  assert.ok(mgrWs.includes("mgrEditJobModalBackdrop"));
  assert.equal(canTechnicianMarkCompleted({ status: "AWAITING_APPROVAL" }), true);
  assert.ok(techWs.includes("canTechnicianMarkCompleted(job)"));
});

test("Admin approve-any-job helpers, Technician mark-completed on customer payment, and permission guard wiring", () => {
  // Admin can approve any non-terminal job or pending tech claim
  assert.equal(canAdminApproveJob({ status: "PENDING" }), true);
  assert.equal(canAdminApproveJob({ status: "OPEN" }), true);
  assert.equal(canAdminApproveJob({ status: "DISPUTED" }), true);
  assert.equal(canAdminApproveJob({ status: "APPROVED", managerApprovalStatus: "PENDING" }), true);
  assert.equal(canAdminApproveJob({ status: "APPROVED", managerApprovalStatus: "APPROVED" }), false);
  assert.equal(canAdminApproveJob({ status: "COMPLETED" }), false);
  assert.equal(canAdminApproveJob({ status: "CUSTOMER_CONFIRMED" }), false);
  assert.equal(canAdminApproveJob({ status: "CLOSED" }), false);
  assert.equal(canAdminApproveJob({ status: "CANCELLED" }), false);

  // Payment-recorded detection and technician completion gate
  assert.equal(hasCustomerRecordedPayment({ paymentStatus: "UNPAID" }), false);
  assert.equal(hasCustomerRecordedPayment({ paymentStatus: "PARTIAL" }), true);
  assert.equal(hasCustomerRecordedPayment({ paymentStatus: "PAID" }), true);
  assert.equal(hasCustomerRecordedPayment({ paymentStatus: "VERIFIED" }), true);

  // Technician cannot complete ACCEPTED or DISPUTED while UNPAID, but CAN when customer recorded payment
  assert.equal(canTechnicianMarkCompleted({ status: "ACCEPTED", paymentStatus: "UNPAID" }), false);
  assert.equal(canTechnicianMarkCompleted({ status: "DISPUTED", paymentStatus: "UNPAID" }), false);
  assert.equal(canTechnicianMarkCompleted({ status: "ACCEPTED", paymentStatus: "PAID" }), true);
  assert.equal(canTechnicianMarkCompleted({ status: "DISPUTED", paymentStatus: "PARTIAL" }), true);
  assert.equal(canTechnicianMarkCompleted({ status: "IN_PROGRESS", paymentStatus: "UNPAID" }), true);
  assert.equal(canTechnicianMarkCompleted({ status: "AWAITING_APPROVAL", paymentStatus: "UNPAID" }), true);
  assert.equal(canTechnicianMarkCompleted({ status: "CLOSED", paymentStatus: "PAID" }), false);

  // Verify Web service & UI wiring
  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const mgrWs = fs.readFileSync(path.join(PUBLIC_DIR, "manager-workspace.mjs"), "utf8");
  const techWs = fs.readFileSync(path.join(PUBLIC_DIR, "technician-workspace.mjs"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(PUBLIC_DIR, "firebase-service.mjs"), "utf8");

  assert.ok(firebaseSvc.includes("export async function adminApproveJobRequest("));
  assert.ok(firebaseSvc.includes('currentStatus === "CANCELLED"'));
  assert.ok(firebaseSvc.includes('currentStatus !== "CLOSED"'));
  assert.ok(firebaseSvc.includes("commission_ledger"));
  assert.ok(mgrWs.includes("adminApproveJobRequest"));
  assert.ok(mgrWs.includes("canAdminApproveJob"));
  assert.ok(techWs.includes("canTechnicianMarkCompleted(job)"));
  assert.ok(appJs.includes("adminApproveJobRequest"));
  assert.ok(appJs.includes("mJobApproveReqBtn"));
});

test("Partner share date & resettable history, 2 dedicated collectors per Partner Manager, and collector collection math", () => {
  assert.equal(MAX_COLLECTORS_PER_PARTNER_MANAGER, 2);

  // Date parsing & formatting
  const fallback = 1700000000000;
  const parsedValid = parseDateInputToMillis("2026-05-15", fallback);
  assert.ok(parsedValid > fallback);
  assert.equal(parseDateInputToMillis("", fallback), fallback);
  assert.equal(formatShortDate(0), "Not dated");
  assert.ok(formatShortDate(parsedValid).includes("2026"));

  // Collection breakdown deducts bills before applying customer share %
  const breakdown = computeCollectionBreakdown({
    grossSalesCentavos: 500000, // ₱5,000.00
    billsCentavos: 100000,      // ₱1,000.00
    sharePercent: 60
  });
  assert.equal(breakdown.netCollectibleCentavos, 400000);
  assert.equal(breakdown.customerShareCentavos, 240000); // 60% of ₱4,000 = ₱2,400
  assert.equal(breakdown.companyShareCentavos, 160000);

  // Unified partner history deduplicates linked collection sales logs and respects reset timestamp
  const tOld = Date.parse("2026-04-01T12:00:00Z");
  const tReset = Date.parse("2026-04-15T12:00:00Z");
  const tNewCol = Date.parse("2026-05-01T12:00:00Z");
  const tNewRate = Date.parse("2026-05-02T12:00:00Z");
  const tNewPay = Date.parse("2026-05-03T12:00:00Z");

  const collections = [
    {
      id: "col_old",
      status: "COLLECTED",
      collectedDateMillis: tOld,
      grossSalesCentavos: 200000,
      billsCentavos: 50000,
      customerShareCentavos: 90000,
      sharePercent: 60,
      collectorName: "Col One",
      partnerCode: "WFP-1"
    },
    {
      id: "col_new",
      status: "COLLECTED",
      collectedDateMillis: tNewCol,
      grossSalesCentavos: 500000,
      billsCentavos: 100000,
      customerShareCentavos: 240000,
      sharePercent: 60,
      collectorName: "Col One",
      partnerCode: "WFP-1"
    }
  ];
  const salesLogs = [
    // Linked duplicate for col_new -> must be skipped when col_new is present
    {
      id: "log_linked",
      collectionId: "col_new",
      logDateMillis: tNewCol,
      grossSalesCentavos: 500000,
      billsCentavos: 100000,
      sharePercent: 60,
      shareEarnedCentavos: 240000,
      sourceType: "COLLECTOR"
    },
    {
      id: "log_rate",
      sourceType: "RATE_UPDATE",
      logDateMillis: tNewRate,
      grossSalesCentavos: 0,
      billsCentavos: 0,
      sharePercent: 65,
      shareEarnedCentavos: 0,
      description: "Updated share rate to 65%"
    }
  ];
  const payouts = [
    {
      id: "pay_1",
      amountCentavos: 150000,
      sharePercent: 65,
      paidAtMillis: tNewPay,
      method: "GCash",
      referenceNumber: "GC-7788"
    }
  ];

  const allEntries = buildUnifiedPartnerHistory({ salesLogs, payouts, collections, resetAtMillis: 0 });
  assert.equal(allEntries.length, 4);
  assert.equal(allEntries.some((e) => e.id === "log_log_linked"), false);

  const afterReset = buildUnifiedPartnerHistory({ salesLogs, payouts, collections, resetAtMillis: tReset });
  assert.equal(afterReset.length, 3);
  assert.deepEqual(
    afterReset.map((e) => e.type),
    ["PAYOUT", "SHARE_RATE", "COLLECTION"]
  );
  assert.equal(filterPartnerHistoryAfterReset(collections, tReset).length, 1);

  // PARTNER_COLLECTOR notifications only show collection and collector approval alerts
  const colNotifs = filterNotificationsForWorkspace(
    [
      { id: "n1", type: "NEW_JOB_PENDING" },
      { id: "n2", type: "COLLECTION_SCHEDULED" },
      { id: "n3", type: "PARTNER_COLLECTION_REPORTED" },
      { id: "n4", type: "JOB_COMPLETED" },
      { id: "n5", type: "PARTNER_COLLECTOR_APPROVED" },
      { id: "n6", type: "PARTNER_COLLECTOR_PENDING" }
    ],
    { workspaceMode: "PARTNER_COLLECTOR", uid: "col_1" }
  );
  assert.deepEqual(colNotifs.map((n) => n.id), ["n2", "n3", "n5"]);

  const custHiddenCollectorNotifs = filterNotificationsForWorkspace(
    [
      { id: "nc1", type: "PARTNER_COLLECTOR_PENDING" },
      { id: "nc2", type: "PARTNER_COLLECTOR_APPROVED" },
      { id: "nc3", type: "PARTNER_COLLECTOR_REJECTED" },
      { id: "nc4", type: "PARTNER_PAYOUT_PAID" }
    ],
    { workspaceMode: "CUSTOMER", uid: "cust_1" }
  );
  assert.deepEqual(custHiddenCollectorNotifs.map((n) => n.id), ["nc4"]);

  // Collector status resolution enforces Partner Manager PENDING hires and prevents self-activation
  assert.equal(resolveCollectorSaveStatus({ requestedStatus: "ACTIVE", actorRole: "MANAGER", existingStatus: "" }), "PENDING");
  assert.equal(resolveCollectorSaveStatus({ requestedStatus: "ACTIVE", actorRole: "MANAGER", existingStatus: "PENDING" }), "PENDING");
  assert.equal(resolveCollectorSaveStatus({ requestedStatus: "SUSPENDED", actorRole: "MANAGER", existingStatus: "ACTIVE" }), "SUSPENDED");
  assert.equal(resolveCollectorSaveStatus({ requestedStatus: "PENDING", actorRole: "MANAGER", existingStatus: "REJECTED" }), "PENDING");
  assert.equal(resolveCollectorSaveStatus({ requestedStatus: "ACTIVE", actorRole: "ADMIN", existingStatus: "PENDING" }), "ACTIVE");
  assert.equal(resolveCollectorSaveStatus({ requestedStatus: "REJECTED", actorRole: "CO_ADMIN", existingStatus: "PENDING" }), "REJECTED");

  // Verify Web modules wire collector hiring & Admin approval flows cleanly
  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const mgrWs = fs.readFileSync(path.join(PUBLIC_DIR, "manager-workspace.mjs"), "utf8");
  const admWs = fs.readFileSync(path.join(PUBLIC_DIR, "admin-workspace.mjs"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(PUBLIC_DIR, "firebase-service.mjs"), "utf8");

  assert.ok(mgrWs.includes("export const PARTNER_COLLECTOR_TABS"));
  assert.ok(mgrWs.includes("export function renderPartnerCollectorTab"));
  assert.ok(mgrWs.includes("adminApprovePartnerCollector"));
  assert.ok(admWs.includes("adminApprovePartnerCollector"));
  assert.ok(admWs.includes("data-adm-col-st"));
  assert.ok(admWs.includes("Pending Collector Hires"));
  assert.ok(firebaseSvc.includes("export async function savePartnerCollector("));
  assert.ok(firebaseSvc.includes("export async function adminApprovePartnerCollector("));
  assert.ok(firebaseSvc.includes("export async function schedulePartnerCollection("));
  assert.ok(firebaseSvc.includes("export async function submitCollectorCollectionReport("));
  assert.ok(firebaseSvc.includes("export async function resetCustomerPartnerHistory("));
  assert.ok(firebaseSvc.includes("export async function resetManagerPartnerHistory("));
  assert.ok(appJs.includes("PARTNER_COLLECTOR"));
  assert.ok(appJs.includes("custResetPartnerHistoryBtn"));
});

test("Header Language Switcher (Tagalog/English/Bisaya), Partner Gross+Shared History, and Tech Reschedule -> Open Jobs", () => {
  // 1. i18n languages
  assert.deepEqual(
    SUPPORTED_LANGUAGES.map((l) => l.code),
    ["en", "tl", "bis"]
  );
  assert.equal(normalizeLanguageCode("tagalog"), "tl");
  assert.equal(normalizeLanguageCode("cebuano"), "bis");
  assert.equal(normalizeLanguageCode("unknown"), "en");
  assert.notEqual(translateUi("partnerHistoryHeading", "tl"), translateUi("partnerHistoryHeading", "en"));
  assert.notEqual(translateUi("partnerHistoryHeading", "bis"), translateUi("partnerHistoryHeading", "en"));

  const indexHtml = fs.readFileSync(path.join(PUBLIC_DIR, "index.html"), "utf8");
  assert.ok(indexHtml.includes('id="fsLangSelect"'));
  assert.ok(indexHtml.includes('id="authLangSelect"'));
  assert.ok(indexHtml.includes('id="wsLangSelect"'));

  // 2. Partner history resolves gross amount + amount shared on payouts & summarizes totals
  assert.equal(resolvePayoutGrossCentavos({ amountCentavos: 120_000, sharePercent: 60 }), 200_000);
  assert.equal(
    resolvePayoutGrossCentavos({ amountCentavos: 120_000, sharePercent: 60, grossSalesCentavos: 250_000 }),
    250_000
  );
  const unified = buildUnifiedPartnerHistory({
    collections: [
      {
        id: "c1",
        status: "COLLECTED",
        collectedDateMillis: 1_780_000_000_000,
        grossSalesCentavos: 500_000,
        billsCentavos: 100_000,
        customerShareCentavos: 240_000,
        sharePercent: 60
      }
    ],
    payouts: [
      {
        id: "p1",
        amountCentavos: 150_000,
        sharePercent: 60,
        paidAtMillis: 1_780_100_000_000
      }
    ]
  });
  const payoutEntry = unified.find((e) => e.type === "PAYOUT");
  assert.ok(payoutEntry);
  assert.equal(payoutEntry.grossCentavos, 250_000);
  assert.equal(payoutEntry.shareAmountCentavos, 150_000);
  const totals = summarizePartnerHistory(unified);
  assert.equal(totals.totalGrossCentavos, 750_000);
  assert.equal(totals.totalSharedCentavos, 390_000);

  const mgrWs = fs.readFileSync(path.join(PUBLIC_DIR, "manager-workspace.mjs"), "utf8");
  assert.ok(mgrWs.includes("summarizePartnerHistory"));
  assert.ok(mgrWs.includes("resolvePayoutGrossCentavos"));

  // 3. Technician rescheduled or delayed returns to Open Jobs
  assert.equal(shouldReturnJobToOpenOnScheduleChange("TECHNICIAN", "RESCHEDULED", false), true);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("TECHNICIAN", "DELAYED", false), true);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("TECHNICIAN", "ON_SCHEDULE", true), true);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("TECHNICIAN", "ON_SCHEDULE", false), false);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("MANAGER", "RESCHEDULED", false), false);
  assert.equal(shouldReturnJobToOpenOnScheduleChange("ADMIN", "DELAYED", false), false);

  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(PUBLIC_DIR, "firebase-service.mjs"), "utf8");
  const rulesText = fs.readFileSync(path.join(WEB_APP_DIR, "..", "firestore.rules"), "utf8");
  assert.ok(firebaseSvc.includes("shouldReturnJobToOpenOnScheduleChange"));
  assert.ok(firebaseSvc.includes("updates.status = \"OPEN\""));
  assert.ok(appJs.includes("mSchedOpenNotice"));
  assert.ok(appJs.includes("res?.returnedToOpen"));
  assert.ok(rulesText.includes("incoming().status == 'OPEN'"));
  assert.ok(rulesText.includes("incoming().scheduleStatus in ['RESCHEDULED', 'DELAYED']"));
});

test("Admin/Co-Admin-only Departments & Area Coverage, Operations isolation, Partner Manager area scoping, and Admin Segregation", () => {
  const partnerDepartments = [
    {
      id: "pdept_lapu",
      name: "Lapu-Lapu PisoWiFi",
      coverageAreas: ["Lapu-Lapu City", "Mactan"],
      branchId: "br_lapu",
      branchName: "Lapu Hub",
      managerEmails: ["lapu.pm@wifast.ph"],
      active: true
    },
    {
      id: "pdept_cebu",
      name: "Cebu PisoWiFi",
      coverageAreas: ["Cebu City", "Mandaue City"],
      branchId: "br_cebu",
      branchName: "Cebu Hub",
      managerEmails: ["cebu.pm@wifast.ph"],
      active: true
    }
  ];
  const branches = [
    {
      id: "br_lapu",
      name: "Lapu Hub",
      cityArea: "Lapu-Lapu City",
      coverageAreas: ["Lapu-Lapu City", "Mactan"],
      partnerManagerEmails: ["lapu.pm@wifast.ph"],
      active: true
    },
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

  // Auto-resolve area assignment for Mactan -> Lapu Partner Dept + Branch + Partner Manager
  const resolved = resolvePartnerAssignmentForArea({
    cityArea: "Mactan",
    partnerDepartments,
    branches,
    partnerManagers
  });
  assert.equal(resolved.departmentId, "pdept_lapu");
  assert.equal(resolved.branchId, "br_lapu");
  assert.equal(resolved.assignedManagerEmail, "lapu.pm@wifast.ph");
  assert.equal(resolved.assignedManagerName, "Lapu PM");

  // Explicit assignedManagerEmail overrides cityArea/department fallback when Admin segregates a partner
  const partners = [
    { id: "p1", cityArea: "Mactan", departmentId: "pdept_lapu", branchId: "br_lapu", assignedManagerEmail: "lapu.pm@wifast.ph" },
    { id: "p2", cityArea: "Mactan", departmentId: "pdept_lapu", branchId: "br_lapu", assignedManagerEmail: "cebu.pm@wifast.ph" },
    { id: "p3", cityArea: "Cebu City", departmentId: "", branchId: "", assignedManagerEmail: "" }
  ];
  assert.equal(doesPartnerManagerOwnPartner({ managerEmail: "lapu.pm@wifast.ph", partner: partners[0], partnerDepartments, branches }), true);
  assert.equal(doesPartnerManagerOwnPartner({ managerEmail: "lapu.pm@wifast.ph", partner: partners[1], partnerDepartments, branches }), false);
  assert.deepEqual(
    filterPartnersForPartnerManager({ managerEmail: "lapu.pm@wifast.ph", partners, partnerDepartments, branches }).map((p) => p.id),
    ["p1"]
  );
  assert.deepEqual(
    filterPartnersForPartnerManager({ managerEmail: "cebu.pm@wifast.ph", partners, partnerDepartments, branches }).map((p) => p.id),
    ["p2", "p3"]
  );
  assert.equal(
    filterPartnersForPartnerManager({ managerEmail: "", isAdmin: true, partners, partnerDepartments, branches }).length,
    3
  );

  // Source wiring checks for Operations removal + Admin Segregation UI + assertAdminActor guards
  const mgrWs = fs.readFileSync(path.join(PUBLIC_DIR, "manager-workspace.mjs"), "utf8");
  const admWs = fs.readFileSync(path.join(PUBLIC_DIR, "admin-workspace.mjs"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(PUBLIC_DIR, "firebase-service.mjs"), "utf8");

  assert.ok(!mgrWs.includes('id: "mgr-depts"'), "Operations Manager tabs must not expose Departments");
  assert.ok(!mgrWs.includes('id: "mgr-branches"'), "Operations Manager tabs must not expose Branches & Area Coverage");
  assert.ok(admWs.includes('id: "adm-branches"'));
  assert.ok(admWs.includes('id: "adm-partners"'));
  assert.ok(admWs.includes("renderAdminPartnerSegregationTab"));
  assert.ok(firebaseSvc.includes("assertAdminActor"));
  assert.ok(firebaseSvc.includes("export async function adminSegregatePisoWifiPartner("));
});

test("Realtime Visitors Monitoring summarizes live/idle/offline sessions across Web/Android and Admin UI renders", () => {
  const now = 1_800_000_000_000;
  const sessions = [
    {
      id: "web_guest_1",
      visitorName: "Guest Visitor",
      visitorRole: "GUEST",
      platform: "WEB",
      surface: "STOREFRONT",
      activeTab: "public-storefront",
      status: "ONLINE",
      lastSeenAtMillis: now - 10_000
    },
    {
      id: "and_cust_1",
      visitorName: "Maria",
      visitorRole: "CUSTOMER",
      platform: "ANDROID",
      surface: "CUSTOMER_WORKSPACE",
      activeTab: "HOME",
      status: "ONLINE",
      lastSeenAtMillis: now - (VISITOR_ONLINE_WINDOW_MILLIS + 15_000) // > 90s -> IDLE
    },
    {
      id: "web_tech_1",
      visitorName: "Juan Tech",
      visitorRole: "TECHNICIAN",
      platform: "WEB",
      surface: "TECHNICIAN_WORKSPACE",
      activeTab: "tech-jobs",
      status: "IDLE",
      lastSeenAtMillis: now - 20_000
    },
    {
      id: "web_stale_1",
      visitorName: "Old Visitor",
      visitorRole: "GUEST",
      platform: "WEB",
      surface: "STOREFRONT",
      status: "ONLINE",
      lastSeenAtMillis: now - (VISITOR_IDLE_WINDOW_MILLIS + 60_000) // > 5m -> OFFLINE
    },
    {
      id: "and_off_1",
      visitorName: "Signed Out User",
      visitorRole: "CUSTOMER",
      platform: "ANDROID",
      surface: "CUSTOMER_WORKSPACE",
      status: "OFFLINE",
      lastSeenAtMillis: now - 5_000
    }
  ];

  assert.equal(getEffectiveVisitorState(sessions[0], now), "ONLINE");
  assert.equal(getEffectiveVisitorState(sessions[1], now), "IDLE");
  assert.equal(getEffectiveVisitorState(sessions[2], now), "IDLE");
  assert.equal(getEffectiveVisitorState(sessions[3], now), "OFFLINE");
  assert.equal(getEffectiveVisitorState(sessions[4], now), "OFFLINE");

  const summary = summarizeVisitorSessions(sessions, now);
  assert.equal(summary.liveTotal, 3);
  assert.equal(summary.onlineCount, 1);
  assert.equal(summary.idleCount, 2);
  assert.equal(summary.offlineCount, 2);
  assert.equal(summary.webCount, 2);
  assert.equal(summary.androidCount, 1);
  assert.equal(summary.guestCount, 1);
  assert.equal(summary.customerCount, 1);
  assert.equal(summary.techCount, 1);
  assert.ok(summary.topSurfaces.length >= 1);

  assert.deepEqual(
    filterVisitorSessions(sessions, { filter: "ALL_LIVE", includeOffline: false, nowMillis: now }).map((s) => s.id),
    ["web_guest_1", "web_tech_1", "and_cust_1"]
  );
  assert.deepEqual(
    filterVisitorSessions(sessions, { filter: "GUESTS", includeOffline: true, nowMillis: now }).map((s) => s.id),
    ["web_guest_1", "web_stale_1"]
  );
  assert.equal(formatVisitorSurfaceLabel("STOREFRONT", "public-storefront"), "Public Storefront • public-storefront");
  assert.equal(formatRelativeLastSeen(now - 5_000, now), "Just now");
  assert.equal(formatRelativeLastSeen(now - 120_000, now), "2m ago");

  // Verify Web modules wire presence heartbeats, subscription, and Admin Monitor UI
  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const firebaseSvc = fs.readFileSync(path.join(PUBLIC_DIR, "firebase-service.mjs"), "utf8");
  const admWs = fs.readFileSync(path.join(PUBLIC_DIR, "admin-workspace.mjs"), "utf8");

  assert.ok(firebaseSvc.includes("export async function upsertVisitorSession("));
  assert.ok(firebaseSvc.includes("export async function adminClearOfflineVisitors("));
  assert.ok(firebaseSvc.includes('collection(db, "visitor_sessions")'));
  assert.ok(appJs.includes("syncVisitorPresence"));
  assert.ok(appJs.includes("onVisitorSessions"));
  assert.ok(admWs.includes("Realtime Visitors Monitor"));
  assert.ok(admWs.includes("admClearOfflineVisitorsBtn"));
  assert.ok(admWs.includes("Live Visitors Now"));
});

test("Android APK /download-android route serves APK cleanly, hides URL behind button & QR, and generates standard ISO-18004 QR codes", async () => {
  const targetUrl = "https://wifast-hub.web.app/download-android";
  const matrix = generateDeterministicQrMatrix(targetUrl);
  const n = matrix.length;
  // 43 UTF-8 bytes fits Version 4-M (33x33)
  assert.equal(n, 33);
  // Check top-left 7x7 finder corners and center, plus dark module at (n-8, 8)
  assert.equal(matrix[0][0], true);
  assert.equal(matrix[3][3], true);
  assert.equal(matrix[1][1], false);
  assert.equal(matrix[0][n - 1], true);
  assert.equal(matrix[n - 1][0], true);
  assert.equal(matrix[n - 8][8], true);

  // Check SVG hides URL when custom ariaLabel is supplied
  const hiddenSvg = renderQrSvg(targetUrl, 196, { ariaLabel: "WiFast Android App Download QR Code" });
  assert.ok(hiddenSvg.includes('aria-label="WiFast Android App Download QR Code"'));
  assert.ok(!hiddenSvg.includes("wifast-hub.web.app"));
  assert.ok(!hiddenSvg.includes("gen-lang-client-0101998663"));

  // Check openAndroidDownloadModal hides URL and Copy Link button
  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const modalStart = appJs.indexOf("function openAndroidDownloadModal()");
  const modalEnd = appJs.indexOf("function openWebAppInstallGuideModal()");
  const modalSrc = appJs.slice(modalStart, modalEnd);
  assert.ok(modalSrc.includes("renderQrSvg(qrDownloadTarget"));
  assert.ok(modalSrc.includes("triggerAndroidApkDownload"));
  assert.ok(!modalSrc.includes("fsAndroidCopyBtn"));
  assert.ok(!modalSrc.includes("escapeHtml(apkUrl)"));
  assert.ok(!modalSrc.includes("Copy Link"));
  assert.ok(appJs.includes('id="profileDownloadAndroidBtn"'));

  // Check service worker bypasses /download-android and .apk files
  const swJs = fs.readFileSync(path.join(PUBLIC_DIR, "sw.js"), "utf8");
  assert.ok(swJs.includes('url.pathname === "/download-android"'));
  assert.ok(swJs.includes('url.pathname.endsWith(".apk")'));

  // Check Firebase Hosting configs rewrite /download-android to /downloads/wifast-repair-hub.apk before catch-all
  for (const cfgPath of [
    path.resolve(PUBLIC_DIR, "../../firebase.json"),
    path.resolve(PUBLIC_DIR, "../firebase.json")
  ]) {
    const cfg = JSON.parse(fs.readFileSync(cfgPath, "utf8"));
    const rewrites = cfg.hosting?.rewrites || [];
    const dlIdx = rewrites.findIndex((r) => r.source === "/download-android");
    const catchAllIdx = rewrites.findIndex((r) => r.source === "**");
    assert.ok(dlIdx >= 0 && dlIdx < catchAllIdx, `${cfgPath} must rewrite /download-android before **`);
    assert.equal(rewrites[dlIdx].destination, "/downloads/wifast-repair-hub.apk");
    const hdrs = cfg.hosting?.headers || [];
    assert.ok(hdrs.some((h) => h.source === "/download-android"));
    assert.ok(hdrs.some((h) => h.source === "**/*.apk"));
  }

  // Check live HTTP server serves /download-android with Android APK headers and valid ZIP/APK magic bytes
  const { server, port, host } = await startWebAppServer({ port: 0, host: "127.0.0.1" });
  try {
    const res = await fetch(`http://${host}:${port}/download-android`, { method: "HEAD" });
    assert.equal(res.status, 200);
    assert.equal(res.headers.get("content-type"), "application/vnd.android.package-archive");
    assert.ok((res.headers.get("content-disposition") || "").includes("WiFast-Repair-Hub.apk"));
    assert.ok(Number(res.headers.get("content-length") || 0) > 1_000_000);

    const apkRes = await fetch(`http://${host}:${port}/download-android`);
    assert.equal(apkRes.status, 200);
    const reader = apkRes.body.getReader();
    const firstChunk = await reader.read();
    await reader.cancel();
    assert.ok(firstChunk.value && firstChunk.value[0] === 0x50 && firstChunk.value[1] === 0x4b);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("Messenger new-tab links, removable/returnable AdSense, 1-time-only beep alerts, and 5s announcement pop-up", () => {
  // 1. Messenger / in-app browser detection and Android Chrome intent fallback
  const fbAndroidUa = "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 [FBAN/MessengerForiOS;FB_IAB/FB4A;FBAV/450.0.0.1]";
  const iosMessengerUa = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) MessengerForiOS FBAN/Messenger";
  const chromeUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/125.0.0.0 Safari/537.36";

  assert.equal(isInAppMessengerBrowser(fbAndroidUa), true);
  assert.equal(isInAppMessengerBrowser(iosMessengerUa), true);
  assert.equal(isInAppMessengerBrowser(chromeUa), false);

  const androidLaunch = buildExternalBrowserLaunchUrl("https://wifast-hub.web.app?ref=WF123", fbAndroidUa);
  assert.ok(androidLaunch.startsWith("intent://wifast-hub.web.app/?ref=WF123#Intent;scheme=https;package=com.android.chrome;"));
  assert.equal(buildExternalBrowserLaunchUrl("https://wifast-hub.web.app?ref=WF123", chromeUa), "https://wifast-hub.web.app?ref=WF123");

  // 2. Strict 1-time-only alert sound repeat lock
  Object.values(BEEP_PRESETS).forEach((preset) => {
    assert.equal(preset.repeat, 1);
  });
  const forcedOnce = normalizeBeepConfig({
    notificationBeepEnabled: true,
    notificationBeepPreset: "URGENT_BUZZ",
    notificationBeepRepeat: 5
  });
  assert.equal(forcedOnce.repeat, 1);

  // 3. Google AdSense remove & return config normalization
  const removedAd = normalizeAdSenseConfig({
    adsenseEnabled: false,
    adsenseClientId: "ca-pub-1234567890123456",
    adsenseSlotId: "9876543210"
  });
  assert.equal(removedAd.enabled, false);
  assert.equal(removedAd.shouldRenderAds, false);

  const activeAd = normalizeAdSenseConfig({
    adsenseEnabled: true,
    adsenseClientId: "pub-1234567890123456",
    adsenseSlotId: "9876543210"
  });
  assert.equal(activeAd.enabled, true);
  assert.equal(activeAd.clientId, "ca-pub-1234567890123456");
  assert.equal(activeAd.slotId, "9876543210");
  assert.equal(activeAd.shouldRenderAds, true);

  // 4. Announcement Pop-Up 5-second duration & role targeting for Customers, Technicians, Managers
  assert.equal(ANNOUNCEMENT_POPUP_DURATION_MS, 5000);
  const now = 1_800_000_000_000;
  const ann = {
    id: "ann_1",
    title: "Maintenance Notice",
    message: "Server upgrade complete.",
    targetRoles: ["CUSTOMER", "TECHNICIAN", "MANAGER"],
    active: true,
    createdAtMillis: now - 2_000
  };
  assert.equal(doesAnnouncementTargetWorkspace(ann, "CUSTOMER"), true);
  assert.equal(doesAnnouncementTargetWorkspace(ann, "TECHNICIAN"), true);
  assert.equal(doesAnnouncementTargetWorkspace(ann, "MANAGER"), true);
  assert.equal(doesAnnouncementTargetWorkspace(ann, "PARTNER_MANAGER"), true);
  assert.equal(doesAnnouncementTargetWorkspace(ann, "PARTNER_COLLECTOR"), true);
  assert.equal(doesAnnouncementTargetWorkspace(ann, "ADMIN"), false);

  // Pressing only a single workspace checkbox routes exclusively to that workspace
  assert.equal(doesAnnouncementTargetWorkspace({ ...ann, targetRoles: ["CUSTOMER"] }, "CUSTOMER"), true);
  assert.equal(doesAnnouncementTargetWorkspace({ ...ann, targetRoles: ["CUSTOMER"] }, "TECHNICIAN"), false);
  assert.equal(doesAnnouncementTargetWorkspace({ ...ann, targetRoles: ["TECHNICIAN"] }, "TECHNICIAN"), true);
  assert.equal(doesAnnouncementTargetWorkspace({ ...ann, targetRoles: ["TECHNICIAN"] }, "MANAGER"), false);
  assert.equal(doesAnnouncementTargetWorkspace({ ...ann, targetRoles: ["MANAGER"] }, "MANAGER"), true);
  assert.equal(doesAnnouncementTargetWorkspace({ ...ann, targetRoles: ["MANAGER"] }, "CUSTOMER"), false);

  assert.equal(
    shouldShowAnnouncementPopup(ann, {
      workspaceMode: "CUSTOMER",
      seenIds: new Set(),
      sessionStartedAtMillis: now - 5_000,
      nowMillis: now
    }),
    true
  );
  // Never repeat after seen once
  assert.equal(
    shouldShowAnnouncementPopup(ann, {
      workspaceMode: "CUSTOMER",
      seenIds: new Set(["ann_1"]),
      sessionStartedAtMillis: now - 5_000,
      nowMillis: now
    }),
    false
  );
  // Stale announcement (> 120s before session start) does not pop up repeatedly on reload
  assert.equal(
    shouldShowAnnouncementPopup(
      { ...ann, createdAtMillis: now - 180_000 },
      {
        workspaceMode: "TECHNICIAN",
        seenIds: new Set(),
        sessionStartedAtMillis: now,
        nowMillis: now
      }
    ),
    false
  );
  // Live arrival during active session delivers even under device clock skew
  assert.equal(
    shouldShowAnnouncementPopup(
      { ...ann, createdAtMillis: now - 600_000 },
      {
        workspaceMode: "MANAGER",
        seenIds: new Set(),
        sessionStartedAtMillis: now,
        nowMillis: now,
        isLiveArrival: true
      }
    ),
    true
  );

  // 5. Verify Web HTML, CSS, JS, Admin, Manager & Rules wiring
  const indexHtml = fs.readFileSync(path.join(PUBLIC_DIR, "index.html"), "utf8");
  const stylesCss = fs.readFileSync(path.join(PUBLIC_DIR, "styles.css"), "utf8");
  const appJs = fs.readFileSync(path.join(PUBLIC_DIR, "app.js"), "utf8");
  const admWs = fs.readFileSync(path.join(PUBLIC_DIR, "admin-workspace.mjs"), "utf8");
  const mgrWs = fs.readFileSync(path.join(PUBLIC_DIR, "manager-workspace.mjs"), "utf8");
  const fbSvc = fs.readFileSync(path.join(PUBLIC_DIR, "firebase-service.mjs"), "utf8");

  assert.ok(indexHtml.includes('id="messengerInAppBanner"'));
  assert.ok(indexHtml.includes('id="messengerOpenNewTabLink"'));
  assert.ok(indexHtml.includes('id="wifastAdsenseFrontHost"'));
  assert.ok(indexHtml.includes('id="wifastAdsenseWsHost"'));
  assert.ok(indexHtml.includes('id="announcementPopupOverlay"'));
  assert.ok(stylesCss.includes(".announcement-popup-overlay"));
  assert.ok(stylesCss.includes("announcementCountdownBar"));
  assert.ok(appJs.includes("initMessengerInAppSupport"));
  assert.ok(appJs.includes("syncGoogleAdSense"));
  assert.ok(appJs.includes("showAnnouncementPopup"));
  assert.ok(appJs.includes("evaluatePendingAnnouncements"));
  assert.ok(appJs.includes("wifast_notified_ids_"));
  assert.ok(admWs.includes("admAdRemoveBtn"));
  assert.ok(admWs.includes("admAdReturnBtn"));
  assert.ok(admWs.includes("admBroadcastAnnouncementForm"));
  assert.ok(admWs.includes('id="annTargetCust"'));
  assert.ok(admWs.includes('id="annTargetTech"'));
  assert.ok(admWs.includes('id="annTargetMgr"'));
  assert.ok(mgrWs.includes("Once Only"));
  assert.ok(fbSvc.includes("adminSaveAdSenseConfig"));
  assert.ok(fbSvc.includes("adminSendAnnouncement"));
  assert.ok(fbSvc.includes('collection(db, "announcements")'));
});






