import {
  ANNOUNCEMENT_POPUP_DURATION_MS,
  APP_INVITE_BASE_URL,
  CITY_GPS_PRESETS,
  DEVICE_ESTIMATE_CATALOG,
  DIAGNOSTIC_QUIZ_QUESTIONS,
  FAQ_ITEMS,
  FIELD_TRACKING_LABELS,
  JOB_STATUS_LABELS,
  ORDER_STATUS_LABELS,
  PISOWIFI_PARTNER_AGREEMENT_TEXT,
  PRODUCT_CATEGORIES,
  PRODUCT_SHARE_BASE_URL,
  REPAIR_CATEGORIES,
  STORAGE_LANG_PREF_KEY,
  SUPPORTED_LANGUAGES,
  TECH_KNOWLEDGE_BASE_ARTICLES,
  TIME_SLOTS,
  addRecentKbSearch,
  answerRepairAiAssistantQuery,
  buildAffiliateInviteLink,
  buildExternalBrowserLaunchUrl,
  buildRepairSummaryPrintHtml,
  buildUnifiedPartnerHistory,
  calculateDeliveryFeeCentavos,
  calculateOrderTotalCentavos,
  canAdminApproveJob,
  canTechnicianMarkCompleted,
  classifyFaqCategory,
  computeLast6MonthsCategoryAvgCosts,
  computePartnerTier,
  computeRoiBreakEven,
  computeWarrantyStatus,
  estimateServiceCost,
  evaluateDiagnosticQuiz,
  extractReferralCodeFromInput,
  filterNotificationsForWorkspace,
  findNearestBranchForArea,
  formatActionableErrorWithNextStep,
  formatCentavos,
  formatShortDate,
  generateAccountNumberForUid,
  generateAffiliateCodeForUid,
  generateDeterministicQrMatrix,
  generatePartnerCodeForUid,
  hasCustomerRecordedPayment,
  isInAppMessengerBrowser,
  isPartnerHighRisk,
  normalizeAdSenseConfig,
  normalizeBeepConfig,
  normalizeLanguageCode,
  parsePesosToCentavos,
  recommendAutoSchedule,
  renderQrSvg,
  searchKnowledgeBase,
  shouldShowAnnouncementPopup,
  sortTechniciansOnlineFirst,
  summarizePartnerHistory,
  translateUi
} from "./shared-logic.mjs";

import {
  acceptPartnerAgreement,
  adminApproveJobRequest,
  applyAsManagerFromPicker,
  applyForPisoWifiPartner,
  assignTechnicianToJob,
  cancelProductOrder,
  clearAllNotifications,
  createRepairJob,
  deleteNotification,
  deleteRecurringRepair,
  deleteRepairJob,
  emitActionableErrorNotification,
  ensureUserProfile,
  fetchRoleAuthState,
  handleAuthRedirectResult,
  loadPublicStorefrontData,
  managerMarkJobCompleted,
  markNotificationRead,
  observeAuth,
  placeProductOrder,
  publishJobToOpen,
  recordAffiliateVisitOrSignIn,
  redeemAppDownloadReferral,
  requestAffiliatePayout,
  resetCustomerPartnerHistory,
  respondToQuotation,
  reviewTechnicianClaim,
  saveRecurringRepair,
  sendJobChatMessage,
  signInWithGoogleCrossPlatform,
  signOutAccount,
  submitCustomerPayment,
  submitDeliveryReview,
  submitProductReview,
  submitQuotation,
  submitStageSurvey,
  submitTechnicianReview,
  subscribeCustomerWorkspace,
  subscribeJobDetails,
  subscribeJobMessages,
  subscribePrivilegedStreams,
  subscribeTechnicianStreams,
  updateCustomerInvoiceAsTechnician,
  updateJobScheduleAndRemarks,
  updateJobStatusAsCustomer,
  updateJobStatusAsTechnician,
  updateOwnAccountRole,
  updateOwnUserProfile,
  updateRepairFieldTracking,
  uploadRepairPhoto,
  uploadRepairPhotoAsRole,
  upsertVisitorSession
} from "./firebase-service.mjs";

import {
  HISTORY_JOB_STATUSES,
  escapeHtml,
  formatDateTime,
  renderAvatarBadge,
  renderRepair5StepProgressBar,
  renderRepairProgressBadgeSystem,
  renderWarrantyTermsBadge,
  statusPillClass,
  toSortMillis
} from "./ui-helpers.mjs";

import { mountCategoryCostAreaChart } from "./chart-renderer.mjs";
import { TECHNICIAN_TABS, renderTechnicianTab } from "./technician-workspace.mjs";
import {
  MANAGER_TABS,
  PARTNER_COLLECTOR_TABS,
  PARTNER_MANAGER_TABS,
  renderManagerTab,
  renderPartnerCollectorTab,
  renderPartnerManagerTab
} from "./manager-workspace.mjs";
import { ADMIN_TABS, renderAdminTab } from "./admin-workspace.mjs";

const STORAGE_INBOUND_REF_KEY = "wifast_inbound_ref";
const STORAGE_KB_RECENT_KEY = "wifast_kb_recent_searches";

const CUSTOMER_TABS = [
  { id: "repairs", icon: "🔧", labelKey: "navRepairs", titleKey: "navRepairsTitle", subtitleKey: "navRepairsSub", label: "My Repairs & Tracker", title: "My Repairs & Live Tracker", subtitle: "Synced in real time with WiFast Android & Web.", badgeId: "badgeActiveRepairs" },
  { id: "new-request", icon: "➕", labelKey: "navNewRequest", titleKey: "navNewRequestTitle", subtitleKey: "navNewRequestSub", label: "New Repair Request", title: "New Repair Request", subtitle: "Book a verified WiFast technician with Diagnostic Quiz, QR scan & AI Auto-Schedule." },
  { id: "estimator", icon: "🧮", labelKey: "navEstimator", titleKey: "navEstimatorTitle", subtitleKey: "navEstimatorSub", label: "Cost Estimator", title: "Service Cost Estimator", subtitle: "Transparent PH standard labor, parts, and travel estimates before booking." },
  { id: "shop", icon: "🛒", labelKey: "navShop", titleKey: "navShopTitle", subtitleKey: "navShopSub", label: "Parts & Tech Shop", title: "Parts & Tech Shop", subtitle: "Order PisoWiFi kits, coinslots, routers, and track live technician delivery.", badgeId: "badgeOrders" },
  { id: "techs", icon: "🛡️", labelKey: "navTechs", titleKey: "navTechsTitle", subtitleKey: "navTechsSub", label: "Verified Technicians", title: "Verified Technicians", subtitle: "Admin-approved WiFast technicians available across the Philippines." },
  { id: "affiliate", icon: "🎁", labelKey: "navAffiliate", titleKey: "navAffiliateTitle", subtitleKey: "navAffiliateSub", label: "Affiliate Partner", title: "Affiliate Partner Program", subtitle: "Share invite links, track clicks & sign-ins, and withdraw commissions." },
  { id: "pisowifi-partner", icon: "📡", labelKey: "navPartner", titleKey: "navPartnerTitle", subtitleKey: "navPartnerSub", label: "PisoWiFi Partner", title: "PisoWiFi Partner & Recurring Fleet", subtitle: "Partner ID, revenue share, machine QR generator, ROI calculator & recurring repairs." },
  { id: "alerts", icon: "🔔", labelKey: "navAlerts", titleKey: "navAlertsTitle", subtitleKey: "navAlertsSub", label: "Alerts & FAQ", title: "Alerts & Tech Knowledge Base", subtitle: "Real-time notifications, searchable troubleshooting guides & recent searches.", badgeId: "badgeUnreadAlerts" },
  { id: "profile", icon: "👤", labelKey: "navProfile", titleKey: "navProfileTitle", subtitleKey: "navProfileSub", label: "Account & Sync", title: "Account & Cloud Sync", subtitle: "Manage your WiFast WFA account, photo, and synced profile." }
];

const ORDER_MILESTONES = [
  { key: "CONFIRMED", label: "Confirmed" },
  { key: "SHIPPED", label: "On the Way" },
  { key: "NEAR_LOCATION", label: "Near Location" },
  { key: "ARRIVED", label: "Arrived" },
  { key: "DELIVERED", label: "Delivered" }
];

const TRACKING_MILESTONES = [
  { key: "NONE", label: "Scheduled" },
  { key: "ON_THE_WAY", label: "On the way" },
  { key: "NEAR_LOCATION", label: "Near location" },
  { key: "ARRIVED", label: "Arrived" }
];

const dom = {
  frontStoreView: document.getElementById("frontStoreView"),
  frontBannerTrack: document.getElementById("frontBannerTrack"),
  frontBannerDots: document.getElementById("frontBannerDots"),
  frontProductsGrid: document.getElementById("frontProductsGrid"),
  fsBranchCountNote: document.getElementById("fsBranchCountNote"),
  fsLangSelect: document.getElementById("fsLangSelect"),
  fsBookRepairBtn: document.getElementById("fsBookRepairBtn"),
  fsGoSignInBtn: document.getElementById("fsGoSignInBtn"),
  fsHeroBookBtn: document.getElementById("fsHeroBookBtn"),
  fsHeroShopBtn: document.getElementById("fsHeroShopBtn"),
  fsDownloadAndroidBtn: document.getElementById("fsDownloadAndroidBtn"),
  fsInstallWebBtn: document.getElementById("fsInstallWebBtn"),
  fsProductsSection: document.getElementById("fsProductsSection"),
  backToStoreBtn: document.getElementById("backToStoreBtn"),

  authView: document.getElementById("authView"),
  authLangSelect: document.getElementById("authLangSelect"),
  googleSignInBtn: document.getElementById("googleSignInBtn"),
  authStatusBanner: document.getElementById("authStatusBanner"),
  toggleRegisterBtn: document.getElementById("toggleRegisterBtn"),
  registerForm: document.getElementById("registerForm"),
  regName: document.getElementById("regName"),
  regPhone: document.getElementById("regPhone"),
  regCity: document.getElementById("regCity"),
  regAddress: document.getElementById("regAddress"),
  regRole: document.getElementById("regRole"),
  regRoleChips: document.getElementById("regRoleChips"),
  regReferralCode: document.getElementById("regReferralCode"),
  registerGoogleSubmitBtn: document.getElementById("registerGoogleSubmitBtn"),

  rolePickerView: document.getElementById("rolePickerView"),
  rolePickerCard: document.getElementById("rolePickerCard"),

  workspaceView: document.getElementById("workspaceView"),
  navList: document.getElementById("navList"),
  sidebarUserSummary: document.getElementById("sidebarUserSummary"),
  signOutBtn: document.getElementById("signOutBtn"),

  pageTitle: document.getElementById("pageTitle"),
  pageSubtitle: document.getElementById("pageSubtitle"),
  wsLangSelect: document.getElementById("wsLangSelect"),
  aiAssistantBtn: document.getElementById("aiAssistantBtn"),
  reopenRolePickerBtn: document.getElementById("reopenRolePickerBtn"),
  messengerSupportBtn: document.getElementById("messengerSupportBtn"),
  quickNewRepairBtn: document.getElementById("quickNewRepairBtn"),
  roleSwitcherBar: document.getElementById("roleSwitcherBar"),
  roleContextBanner: document.getElementById("roleContextBanner"),
  liveBannerHost: document.getElementById("liveBannerHost"),
  toastBanner: document.getElementById("toastBanner"),
  dynamicTabPanel: document.getElementById("tab-dynamic"),

  messengerInAppBanner: document.getElementById("messengerInAppBanner"),
  messengerOpenNewTabLink: document.getElementById("messengerOpenNewTabLink"),
  messengerDismissBtn: document.getElementById("messengerDismissBtn"),
  wifastAdsenseFrontHost: document.getElementById("wifastAdsenseFrontHost"),
  wifastAdsenseWsHost: document.getElementById("wifastAdsenseWsHost"),
  announcementPopupOverlay: document.getElementById("announcementPopupOverlay"),
  annPopupTitle: document.getElementById("annPopupTitle"),
  annPopupMessage: document.getElementById("annPopupMessage"),
  annPopupMeta: document.getElementById("annPopupMeta"),
  annPopupCountdown: document.getElementById("annPopupCountdown"),
  annPopupProgressBar: document.getElementById("annPopupProgressBar"),
  annPopupCloseBtn: document.getElementById("annPopupCloseBtn"),

  modalBackdrop: document.getElementById("modalBackdrop"),
  modalDialog: document.getElementById("modalDialog")
};

function loadLanguagePreference() {
  try {
    return normalizeLanguageCode(localStorage.getItem(STORAGE_LANG_PREF_KEY) || "en");
  } catch {
    return "en";
  }
}

function t(key) {
  return translateUi(key, state?.langPref || "en");
}

function syncLanguageSelectValues() {
  const code = normalizeLanguageCode(state?.langPref || "en");
  [
    dom.fsLangSelect,
    dom.authLangSelect,
    dom.wsLangSelect,
    document.getElementById("rolePickerLangSelect")
  ].forEach((sel) => {
    if (sel && sel.value !== code) sel.value = code;
  });
}

function formatWorkspaceModeShortLabel(mode) {
  switch (mode) {
    case "ADMIN":
      return "Admin";
    case "MANAGER":
      return "Operations Manager";
    case "PARTNER_MANAGER":
      return "Partner Manager";
    case "PARTNER_COLLECTOR":
      return "Collector Staff";
    case "TECHNICIAN":
      return "Technician";
    default:
      return "Customer";
  }
}

function updateUnifiedWorkspaceRoleButton() {
  if (!dom.reopenRolePickerBtn) return;
  const label = t("roleBtn");
  const mode = state?.workspaceMode;
  dom.reopenRolePickerBtn.textContent = mode
    ? `🔀 ${label} • ${formatWorkspaceModeShortLabel(mode)}`
    : `🔀 ${label}`;
}

function applyLanguageToStaticDom() {
  const code = normalizeLanguageCode(state?.langPref || "en");
  const langMeta = SUPPORTED_LANGUAGES.find((l) => l.code === code) || SUPPORTED_LANGUAGES[0];
  document.documentElement.setAttribute("lang", langMeta.htmlLang || "en");
  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const key = el.getAttribute("data-i18n");
    if (!key) return;
    el.textContent = translateUi(key, code);
  });
  if (dom.toggleRegisterBtn && dom.registerForm) {
    dom.toggleRegisterBtn.textContent = dom.registerForm.classList.contains("hidden")
      ? translateUi("createUserBtn", code)
      : translateUi("hideRegisterBtn", code);
  }
  updateUnifiedWorkspaceRoleButton();
  syncLanguageSelectValues();
}

function setLanguagePreference(lang, persist = true) {
  const safe = normalizeLanguageCode(lang);
  if (state) state.langPref = safe;
  if (persist) {
    try {
      localStorage.setItem(STORAGE_LANG_PREF_KEY, safe);
    } catch {
      // Ignore storage restrictions
    }
  }
  applyLanguageToStaticDom();
  renderPublicStorefront();
  if (state?.currentUser) {
    if (state.needsRoleSelection) renderRolePicker();
    const defs = getTabDefinitionsForMode(state.workspaceMode);
    const activeDef = defs.find((d) => d.id === state.activeTab) || defs[0];
    if (activeDef && dom.pageTitle && dom.pageSubtitle) {
      dom.pageTitle.textContent = activeDef.title;
      dom.pageSubtitle.textContent = activeDef.subtitle;
    }
    renderActiveTab(true);
  }
  syncVisitorPresence?.();
}

function loadRecentKbSearches() {
  try {
    const raw = localStorage.getItem(STORAGE_KB_RECENT_KEY);
    const parsed = raw ? JSON.parse(raw) : [];
    return Array.isArray(parsed) ? parsed.slice(0, 5) : [];
  } catch {
    return [];
  }
}

const STORAGE_THEME_PREF_KEY = "wifast_theme_pref";
let themeMediaQueryList = null;

function loadThemePreference() {
  try {
    const val = localStorage.getItem(STORAGE_THEME_PREF_KEY);
    return val === "light" || val === "dark" || val === "auto" ? val : "auto";
  } catch {
    return "auto";
  }
}

function getSystemPreferredTheme() {
  if (typeof window !== "undefined" && typeof window.matchMedia === "function") {
    return window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
  }
  return "dark";
}

function resolveEffectiveTheme(pref = state?.themePref || "auto") {
  if (pref === "light" || pref === "dark") return pref;
  return getSystemPreferredTheme();
}

function applyThemePreference(pref = loadThemePreference(), persist = false) {
  const safePref = pref === "light" || pref === "dark" || pref === "auto" ? pref : "auto";
  if (state) state.themePref = safePref;
  if (persist) {
    try {
      localStorage.setItem(STORAGE_THEME_PREF_KEY, safePref);
    } catch {
      // Ignore storage restrictions
    }
  }
  const effective = resolveEffectiveTheme(safePref);
  document.documentElement.setAttribute("data-theme", effective);
  return effective;
}

function initThemeController() {
  applyThemePreference(state.themePref || loadThemePreference(), false);
  if (typeof window !== "undefined" && typeof window.matchMedia === "function" && !themeMediaQueryList) {
    themeMediaQueryList = window.matchMedia("(prefers-color-scheme: dark)");
    themeMediaQueryList.addEventListener?.("change", () => {
      if ((state.themePref || "auto") === "auto") {
        applyThemePreference("auto", false);
        if (state.currentUser && state.activeTab === "profile") {
          renderProfileTab();
        }
      }
    });
  }
}

function loadWishlistIds(uid = "") {
  try {
    const raw = localStorage.getItem(`wifast_wishlist_${uid || "guest"}`);
    const parsed = raw ? JSON.parse(raw) : [];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function saveWishlistIds(uid = "", ids = []) {
  try {
    localStorage.setItem(`wifast_wishlist_${uid || "guest"}`, JSON.stringify(ids));
  } catch {
    // Ignore storage error
  }
}

function toggleWishlistProduct(productId) {
  const uid = state.currentUser?.uid || "guest";
  const next = new Set(state.wishlistIds || []);
  const added = !next.has(productId);
  if (added) next.add(productId);
  else next.delete(productId);
  state.wishlistIds = [...next];
  saveWishlistIds(uid, state.wishlistIds);
  showToast(added ? "Saved item to Wishlist ❤️" : "Removed item from Wishlist");
  renderShopTab();
}

function toggleCompareProduct(productId) {
  const cur = [...(state.compareProductIds || [])];
  const idx = cur.indexOf(productId);
  if (idx >= 0) {
    cur.splice(idx, 1);
  } else {
    if (cur.length >= 3) {
      showToast("You can compare up to 3 products at a time.", true);
      return;
    }
    cur.push(productId);
  }
  state.compareProductIds = cur;
  renderShopTab();
}

function observeLazyImages(root) {
  if (!root) return;
  const targets = Array.from(root.querySelectorAll("img[data-lazy-src]"));
  if (targets.length === 0) return;
  if (typeof IntersectionObserver !== "function") {
    targets.forEach((img) => {
      if (img.dataset.lazySrc) {
        img.src = img.dataset.lazySrc;
        img.removeAttribute("data-lazy-src");
      }
    });
    return;
  }
  const io = new IntersectionObserver(
    (entries, observer) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          const img = entry.target;
          if (img.dataset.lazySrc) {
            img.src = img.dataset.lazySrc;
            img.removeAttribute("data-lazy-src");
          }
          observer.unobserve(img);
        }
      });
    },
    { rootMargin: "120px 0px" }
  );
  targets.forEach((img) => io.observe(img));
}

function persistRecentKbSearches(list) {
  try {
    localStorage.setItem(STORAGE_KB_RECENT_KEY, JSON.stringify((list || []).slice(0, 5)));
  } catch {
    // Ignore storage error
  }
}

const STORAGE_VISITOR_SESSION_KEY = "wifast_visitor_session_id";
const STORAGE_VISITOR_STARTED_KEY = "wifast_visitor_started_at";

function createRandomVisitorSessionId(prefix = "web") {
  const rand =
    typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
      ? crypto.randomUUID().replace(/-/g, "").slice(0, 16)
      : `${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 10)}`;
  return `${prefix}_${rand}`;
}

function loadOrInitVisitorSession() {
  try {
    let id = sessionStorage.getItem(STORAGE_VISITOR_SESSION_KEY) || "";
    let started = Number(sessionStorage.getItem(STORAGE_VISITOR_STARTED_KEY) || 0);
    if (!id || id.length < 8) {
      id = createRandomVisitorSessionId("web");
      sessionStorage.setItem(STORAGE_VISITOR_SESSION_KEY, id);
    }
    if (!started || started <= 0) {
      started = Date.now();
      sessionStorage.setItem(STORAGE_VISITOR_STARTED_KEY, String(started));
    }
    return { id, started };
  } catch {
    return { id: createRandomVisitorSessionId("web"), started: Date.now() };
  }
}

const initialVisitorSession = loadOrInitVisitorSession();

const state = {
  themePref: loadThemePreference(),
  langPref: loadLanguagePreference(),
  visitorSessionId: initialVisitorSession.id,
  visitorSessionStartedAt: initialVisitorSession.started,
  visitorSurface: "STOREFRONT",
  visitorHeartbeatTimer: null,
  visitorSessions: [],
  currentUser: null,
  userProfile: null,
  platformSettings: null,
  jobs: [],
  technicians: [],
  products: [],
  productReviews: [],
  wishlistIds: loadWishlistIds("guest"),
  compareProductIds: [],
  orders: [],
  notifications: [],
  affiliateProfiles: [],
  affiliateReferrals: [],
  affiliatePayouts: [],
  categories: [],
  departments: [],
  banners: [],
  branches: [],
  stageSurveys: [],
  recurringRepairs: [],
  myPartnerProfiles: [],
  myPartnerSalesLogs: [],
  myPartnerPayouts: [],
  myPartnerCollections: [],
  expandedChatJobIds: {},
  inlineJobChats: {},
  inlineChatUnsubs: {},

  // Technician streams
  myTechProfile: null,
  myTechVerification: null,
  openJobs: [],
  techAssignedJobs: [],
  techLedger: [],
  techPayouts: [],
  techReviews: [],
  techDeliveries: [],

  // Manager / Admin / Collector streams
  allUsers: [],
  allTechnicians: [],
  allJobs: [],
  allPayments: [],
  allLedger: [],
  allDisputes: [],
  allManagers: [],
  allOrders: [],
  allAffiliateProfiles: [],
  allAffiliateReferrals: [],
  allAffiliatePayouts: [],
  allPayouts: [],
  auditLogs: [],
  allCoAdmins: [],
  partnerDepartments: [],
  pisoWifiPartners: [],
  partnerSalesLogs: [],
  partnerPayouts: [],
  partnerDocuments: [],
  partnerCollectors: [],
  partnerCollections: [],

  activeTab: "repairs",
  repairsFilter: "ACTIVE",
  newReqSubTab: "FORM",
  quizAnswers: {},
  quizResult: null,
  autoScheduleResult: null,
  shopSubTab: "CATALOG",
  shopSearch: "",
  shopCategory: "ALL",
  techSearch: "",
  techOnlineOnly: false,
  faqSearch: "",
  faqCategory: "ALL",
  recentKbSearches: loadRecentKbSearches(),
  aiAssistantMessages: [
    {
      role: "assistant",
      text: "Hi! I'm the WiFast AI Repair Assistant. Ask me about PisoWiFi troubleshooting, repair cost estimates, parts in our shop, or auto-scheduling."
    }
  ],
  roiInvestmentPesos: 18000,
  roiDailyNetPesos: 350,
  qrGenMachineName: "PisoWiFi Unit #1",
  qrGenCategory: REPAIR_CATEGORIES[1],
  qrGenPayload: "",
  estimatorDeviceType: DEVICE_ESTIMATE_CATALOG[0].deviceType,
  estimatorIssueTitle: DEVICE_ESTIMATE_CATALOG[0].issues[0].issueTitle,

  newReqDraft: {
    category: REPAIR_CATEGORIES[1],
    deviceModel: "",
    problemDescription: "",
    contactPhone: "",
    cityArea: "",
    fullAddress: "",
    preferredDateIso: "",
    preferredSlot: TIME_SLOTS[0],
    preferredSchedule: "Flexible (Morning / Afternoon)",
    urgency: "MEDIUM",
    qrMachineCode: "",
    recurringRepairId: "",
    latitude: "",
    longitude: "",
    referralCode: "",
    estimatedCostCentavos: 0,
    photosBase64: []
  },

  deferredInstallPrompt: null,
  pendingProductId: "",
  pendingDeepLinkType: "",
  pendingPostAuthTab: "",
  pendingRegOptions: null,
  justSignedInViaButton: false,
  pendingInboundReferral: "",
  storefrontProducts: [],
  storefrontBanners: [],
  storefrontBranches: [],
  storefrontCarouselIdx: 0,
  storefrontCarouselTimer: null,
  workspaceMode: "CUSTOMER",
  needsRoleSelection: false,
  roleAuth: {
    isPrimaryAdmin: false,
    isCoAdmin: false,
    isAdmin: false,
    isManager: false,
    isPartnerManager: false,
    managerType: "OPERATIONS",
    myManagerRecord: null,
    isPartnerCollector: false,
    myCollectorRecord: null
  },
  rolePickerError: "",
  showApplyManagerForm: false,
  roleBusy: false,
  workspaceUnsub: null,
  techUnsub: null,
  techApprovedKey: null,
  privUnsub: null,
  modalUnsub: null,
  activeJobModalId: null,
  modalData: {
    job: null,
    contact: null,
    quotations: [],
    messages: [],
    photos: []
  },
  activeOrderProductId: null,
  seenNotifIds: new Set(),
  notificationsInitialized: false,
  announcements: [],
  announcementsInitialized: false,
  seenAnnouncementIds: new Set(),
  announcementSessionStartedAt: Date.now(),
  activeAnnouncementTimer: null,
  activeAnnouncementCountdownTimer: null,
  storefrontPlatformSettings: null,
  toastTimer: null
};

function showToast(message, isError = false) {
  if (!dom.toastBanner) return;
  dom.toastBanner.textContent = message;
  dom.toastBanner.style.borderColor = isError ? "var(--danger)" : "var(--primary)";
  dom.toastBanner.classList.remove("hidden");
  clearTimeout(state.toastTimer);
  state.toastTimer = setTimeout(() => {
    dom.toastBanner.classList.add("hidden");
  }, 4500);
}

function setAuthBanner(message, type = "") {
  if (!message) {
    dom.authStatusBanner.className = "banner hidden";
    dom.authStatusBanner.textContent = "";
    return;
  }
  dom.authStatusBanner.className = `banner ${type}`.trim();
  dom.authStatusBanner.textContent = message;
}

function getNotificationPermission() {
  if (typeof window === "undefined" || !("Notification" in window)) return "unsupported";
  return window.Notification.permission;
}

async function requestBrowserNotificationPermission() {
  const perm = getNotificationPermission();
  if (perm === "unsupported") {
    showToast("Browser desktop notifications are not supported in this browser.", true);
    return "unsupported";
  }
  try {
    const result = await window.Notification.requestPermission();
    if (result === "granted") {
      showToast("Real-time browser notifications enabled!");
    } else if (result === "denied") {
      showToast("Browser notifications were blocked. Allow notifications in site settings if desired.", true);
    }
    renderActiveTab(true);
    return result;
  } catch (err) {
    showToast(err?.message || "Could not request notification permission.", true);
    return getNotificationPermission();
  }
}

function showBrowserNotification(title, body) {
  if (getNotificationPermission() !== "granted") return;
  try {
    new window.Notification(String(title || "WiFast Repair Hub"), {
      body: String(body || ""),
      icon: "/icon.svg"
    });
  } catch {
    // Ignore browser notification errors in restricted contexts
  }
}

function canInstallPwa() {
  return Boolean(state.deferredInstallPrompt);
}

async function triggerPwaInstall() {
  if (!state.deferredInstallPrompt) {
    openWebAppInstallGuideModal();
    return false;
  }
  try {
    state.deferredInstallPrompt.prompt();
    const choice = await state.deferredInstallPrompt.userChoice;
    state.deferredInstallPrompt = null;
    if (choice?.outcome === "accepted") {
      showToast("WiFast Repair Hub installed!");
    }
    if (state.currentUser) renderActiveTab(true);
    return choice?.outcome === "accepted";
  } catch (err) {
    showToast(err?.message || "Unable to open install prompt.", true);
    return false;
  }
}

function triggerAndroidApkDownload(customApkUrl = "") {
  const cleanCustom = String(customApkUrl || "").trim();
  const downloadHref = cleanCustom || "/download-android";
  const a = document.createElement("a");
  a.href = downloadHref;
  a.download = "WiFast-Repair-Hub.apk";
  a.rel = "noopener";
  a.style.display = "none";
  document.body.appendChild(a);
  a.click();
  a.remove();
  showToast("Downloading WiFast Android App (.apk)...");
}

function openAndroidDownloadModal() {
  closeModal();
  dom.modalBackdrop.classList.remove("hidden");
  const customApkUrl = String(
    state.platformSettings?.androidApkUrl || state.platformSettings?.appDownloadUrl || ""
  ).trim();
  const qrDownloadTarget = customApkUrl || `${APP_INVITE_BASE_URL}/download-android`;
  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <h3>🤖 Download WiFast Android App</h3>
      <button id="fsAndroidModalClose" class="btn btn-outline btn-sm" type="button">Close</button>
    </div>
    <p class="small muted mt-8">Install WiFast Repair Hub on your Android phone for push repair alerts, live QR scanning, GPS pins &amp; real-time Firebase sync.</p>
    <div class="card-inset mt-12" style="text-align:center;">
      ${renderQrSvg(qrDownloadTarget, 196, { ariaLabel: "WiFast Android App Download QR Code" })}
      <div class="small muted mt-8">Scan this QR code with your Android phone camera or tap Download below.</div>
    </div>
    <div class="row-gap mt-12" style="justify-content:center;">
      <button id="fsAndroidOpenBtn" class="btn btn-emerald" type="button">⬇ Download Android App</button>
      <button id="fsAndroidPwaBtn" class="btn btn-primary" type="button">🌐 Install Web App</button>
    </div>
  `;
  dom.modalDialog.querySelector("#fsAndroidModalClose")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelector("#fsAndroidOpenBtn")?.addEventListener("click", () => {
    triggerAndroidApkDownload(customApkUrl);
  });
  dom.modalDialog.querySelector("#fsAndroidPwaBtn")?.addEventListener("click", () => triggerPwaInstall());
}

function openWebAppInstallGuideModal() {
  closeModal();
  dom.modalBackdrop.classList.remove("hidden");
  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <h3>🌐 Install WiFast Web App (PWA)</h3>
      <button id="fsWebGuideClose" class="btn btn-outline btn-sm" type="button">Close</button>
    </div>
    <p class="small muted mt-8">Install WiFast Repair Hub directly onto your device desktop or home screen without needing an app store.</p>
    <div class="card-inset mt-12 small">
      <div><strong>• Chrome / Edge Desktop:</strong> Click the <strong>Install icon</strong> on the right side of the browser address bar, then select <em>Install</em>.</div>
      <div class="mt-8"><strong>• Android Chrome:</strong> Tap the <strong>⋮ Menu</strong> and choose <em>Add to Home screen</em> / <em>Install app</em>.</div>
      <div class="mt-8"><strong>• iPhone / iPad Safari:</strong> Tap the <strong>Share button</strong> and choose <em>Add to Home Screen</em>.</div>
    </div>
    <div class="row-gap mt-12">
      <button id="fsWebGuideSignIn" class="btn btn-primary" type="button">Continue to Sign In →</button>
      <button id="fsWebGuideOk" class="btn btn-outline" type="button">Got It</button>
    </div>
  `;
  dom.modalDialog.querySelector("#fsWebGuideClose")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelector("#fsWebGuideOk")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelector("#fsWebGuideSignIn")?.addEventListener("click", () => {
    closeModal();
    showAuthScreen();
  });
}

function saveInboundReferral(code) {
  const clean = extractReferralCodeFromInput(code);
  if (!clean) return;
  state.pendingInboundReferral = clean;
  if (dom.regReferralCode) dom.regReferralCode.value = clean;
  if (!state.newReqDraft.referralCode) state.newReqDraft.referralCode = clean;
  try {
    localStorage.setItem(STORAGE_INBOUND_REF_KEY, clean);
  } catch {
    // Ignore storage restrictions
  }
}

async function openExternalUrl(url) {
  const safe = String(url || "").trim();
  if (!/^(https?:|intent:)/i.test(safe)) {
    showToast("Invalid external URL.", true);
    return;
  }
  const launchUrl = /^https?:/i.test(safe)
    ? buildExternalBrowserLaunchUrl(safe, typeof navigator !== "undefined" ? navigator.userAgent : "")
    : safe;
  let win = null;
  try {
    win = window.open(launchUrl, "_blank", "noopener,noreferrer");
  } catch {
    win = null;
  }
  if (!win || win.closed) {
    const a = document.createElement("a");
    a.href = launchUrl;
    a.target = "_blank";
    a.rel = "noopener noreferrer";
    a.style.display = "none";
    document.body.appendChild(a);
    a.click();
    a.remove();
  }
}

function loadPersistedSeenSet(storageKey) {
  try {
    const raw = localStorage.getItem(storageKey);
    const parsed = raw ? JSON.parse(raw) : [];
    return new Set(Array.isArray(parsed) ? parsed.filter((x) => typeof x === "string" && x) : []);
  } catch {
    return new Set();
  }
}

function persistSeenSet(storageKey, idSet) {
  try {
    const arr = Array.from(idSet || []).slice(-300);
    localStorage.setItem(storageKey, JSON.stringify(arr));
  } catch {
    // Ignore storage error
  }
}

function getNotifiedStorageKey(uid = "") {
  return `wifast_notified_ids_${uid || "guest"}`;
}

function getSeenAnnStorageKey(uid = "") {
  return `wifast_seen_ann_${uid || "guest"}`;
}

function hideAnnouncementPopup() {
  if (state.activeAnnouncementTimer) {
    clearTimeout(state.activeAnnouncementTimer);
    state.activeAnnouncementTimer = null;
  }
  if (state.activeAnnouncementCountdownTimer) {
    clearInterval(state.activeAnnouncementCountdownTimer);
    state.activeAnnouncementCountdownTimer = null;
  }
  dom.announcementPopupOverlay?.classList.add("hidden");
}

function showAnnouncementPopup(announcement) {
  if (!announcement || !dom.announcementPopupOverlay) return;
  hideAnnouncementPopup();

  if (dom.annPopupTitle) {
    dom.annPopupTitle.textContent = String(announcement.title || "WiFast Announcement");
  }
  if (dom.annPopupMessage) {
    dom.annPopupMessage.textContent = String(announcement.message || "");
  }
  if (dom.annPopupMeta) {
    const who = announcement.senderName || announcement.sentByName || "WiFast Admin";
    const when = formatDateTime(announcement.createdAt || announcement.createdAtMillis || Date.now());
    dom.annPopupMeta.textContent = `From ${who} • ${when}`;
  }

  let remainingSec = Math.max(1, Math.round(ANNOUNCEMENT_POPUP_DURATION_MS / 1000));
  if (dom.annPopupCountdown) {
    dom.annPopupCountdown.textContent = `Closing in ${remainingSec}s…`;
  }
  if (dom.annPopupProgressBar) {
    dom.annPopupProgressBar.style.animation = "none";
    void dom.annPopupProgressBar.offsetWidth;
    dom.annPopupProgressBar.style.animation = "";
  }

  dom.announcementPopupOverlay.classList.remove("hidden");

  state.activeAnnouncementCountdownTimer = setInterval(() => {
    remainingSec = Math.max(0, remainingSec - 1);
    if (dom.annPopupCountdown) {
      dom.annPopupCountdown.textContent = remainingSec > 0 ? `Closing in ${remainingSec}s…` : "Closing…";
    }
  }, 1000);

  state.activeAnnouncementTimer = setTimeout(() => {
    hideAnnouncementPopup();
  }, ANNOUNCEMENT_POPUP_DURATION_MS);
}

function syncGoogleAdSense(overrideSettings = null) {
  const settings = overrideSettings || state.platformSettings || state.storefrontPlatformSettings;
  const cfg = normalizeAdSenseConfig(settings);
  const hosts = [dom.wifastAdsenseFrontHost, dom.wifastAdsenseWsHost].filter(Boolean);

  if (!cfg.shouldRenderAds) {
    document.querySelectorAll("script[data-wifast-adsense]").forEach((s) => s.remove());
    hosts.forEach((host) => {
      host.innerHTML = "";
      host.removeAttribute("data-rendered-key");
      host.classList.add("hidden");
    });
    return;
  }

  const existingScript = document.querySelector("script[data-wifast-adsense]");
  if (!existingScript || existingScript.dataset.clientId !== cfg.clientId) {
    existingScript?.remove();
    const scriptEl = document.createElement("script");
    scriptEl.async = true;
    scriptEl.crossOrigin = "anonymous";
    scriptEl.src = `https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=${encodeURIComponent(cfg.clientId)}`;
    scriptEl.setAttribute("data-wifast-adsense", "1");
    scriptEl.dataset.clientId = cfg.clientId;
    document.head.appendChild(scriptEl);
  }

  const frontVisible = Boolean(dom.frontStoreView && !dom.frontStoreView.classList.contains("hidden"));
  const wsVisible = Boolean(dom.workspaceView && !dom.workspaceView.classList.contains("hidden"));
  const targetHost = frontVisible ? dom.wifastAdsenseFrontHost : wsVisible ? dom.wifastAdsenseWsHost : null;
  const renderKey = `${cfg.clientId}|${cfg.slotId}`;

  hosts.forEach((host) => {
    if (host !== targetHost) {
      host.classList.add("hidden");
      return;
    }
    host.classList.remove("hidden");
    if (host.dataset.renderedKey === renderKey) return;
    host.dataset.renderedKey = renderKey;
    const slotAttr = cfg.slotId ? ` data-ad-slot="${escapeHtml(cfg.slotId)}"` : "";
    host.innerHTML = `
      <div class="adsense-slot-label">Sponsored Ad</div>
      <ins class="adsbygoogle"
           style="display:block;min-height:60px;"
           data-ad-client="${escapeHtml(cfg.clientId)}"${slotAttr}
           data-ad-format="auto"
           data-full-width-responsive="true"></ins>
    `;
    try {
      (window.adsbygoogle = window.adsbygoogle || []).push({});
    } catch {
      // AdSense script still loading or blocked by client extension
    }
  });
}

function initMessengerInAppSupport() {
  const ua = typeof navigator !== "undefined" ? navigator.userAgent : "";
  const inMessenger = isInAppMessengerBrowser(ua);
  if (inMessenger && dom.messengerInAppBanner && dom.messengerOpenNewTabLink) {
    dom.messengerOpenNewTabLink.href = buildExternalBrowserLaunchUrl(window.location.href, ua);
    dom.messengerInAppBanner.classList.remove("hidden");
  }
  dom.messengerDismissBtn?.addEventListener("click", () => {
    dom.messengerInAppBanner?.classList.add("hidden");
  });

  if (!document.body.dataset.messengerLinkInterceptorBound) {
    document.body.dataset.messengerLinkInterceptorBound = "1";
    document.addEventListener("click", (ev) => {
      const anchor = ev.target?.closest?.("a[href]");
      if (!anchor || anchor.hasAttribute("download")) return;
      const href = String(anchor.getAttribute("href") || "").trim();
      if (!href || href.startsWith("#") || href.startsWith("javascript:")) return;
      if (/^https?:/i.test(href)) {
        const isExternal = (() => {
          try {
            return new URL(href, window.location.href).origin !== window.location.origin;
          } catch {
            return false;
          }
        })();
        if (isExternal || inMessenger) {
          anchor.setAttribute("target", "_blank");
          anchor.setAttribute("rel", "noopener noreferrer");
          if (inMessenger && anchor.id !== "messengerOpenNewTabLink") {
            ev.preventDefault();
            openExternalUrl(href);
          }
        }
      }
    });
  }
}

async function copyText(text, label = "Copied to clipboard") {
  try {
    await navigator.clipboard.writeText(String(text || ""));
    showToast(label);
  } catch {
    showToast("Unable to copy automatically.", true);
  }
}

function playConfiguredNotificationBeep(overrideSettings = null, forcePlay = false) {
  try {
    const cfg = normalizeBeepConfig(overrideSettings || state.platformSettings);
    if (!cfg.enabled && !forcePlay) return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const start = ctx.currentTime;
    const durSec = Math.max(0.08, cfg.durationMs / 1000);
    const peakGain = Math.min(0.45, Math.max(0.03, (cfg.volume / 100) * 0.35));
    const oscType = cfg.preset === "URGENT_BUZZ" ? "triangle" : "sine";

    // Strict once-only notification tone — never repeat
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = oscType;
    osc.frequency.setValueAtTime(cfg.freqHz, start);
    gain.gain.setValueAtTime(0.001, start);
    gain.gain.exponentialRampToValueAtTime(peakGain, start + Math.min(0.03, durSec * 0.2));
    gain.gain.exponentialRampToValueAtTime(0.001, start + durSec);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(start);
    osc.stop(start + durSec + 0.02);

    const totalMs = Math.ceil(cfg.durationMs) + 250;
    setTimeout(() => ctx.close().catch(() => {}), totalMs);
  } catch {
    // Ignore browser autoplay restriction
  }
}

async function compressImageFileToBase64(file) {
  const dataUrl = await new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ""));
    reader.onerror = () => reject(new Error("Could not read selected image."));
    reader.readAsDataURL(file);
  });

  const img = await new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error("Invalid image file."));
    image.src = dataUrl;
  });

  const maxSide = 960;
  let width = img.naturalWidth || img.width;
  let height = img.naturalHeight || img.height;
  if (width > maxSide || height > maxSide) {
    const ratio = Math.min(maxSide / width, maxSide / height);
    width = Math.max(1, Math.round(width * ratio));
    height = Math.max(1, Math.round(height * ratio));
  }

  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext("2d");
  ctx.fillStyle = "#FFFFFF";
  ctx.fillRect(0, 0, width, height);
  ctx.drawImage(img, 0, 0, width, height);

  const qualities = [0.78, 0.62, 0.45, 0.32];
  for (const q of qualities) {
    const encoded = canvas.toDataURL("image/jpeg", q);
    if (encoded.length <= 180000) return encoded;
  }
  const smallest = canvas.toDataURL("image/jpeg", 0.22);
  if (smallest.length > 195000) {
    throw new Error("Image is still too large after compression. Choose a smaller photo.");
  }
  return smallest;
}

function getTechnicianById(techId) {
  if (!techId) return null;
  return (
    state.allTechnicians.find((t) => t.id === techId || t.uid === techId || t.techId === techId) ||
    state.technicians.find((t) => t.id === techId || t.uid === techId || t.techId === techId) ||
    null
  );
}

function getAvailableCategories() {
  const custom = state.categories
    .filter((c) => c.active !== false && c.name)
    .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0))
    .map((c) => c.name);
  return custom.length > 0 ? custom : REPAIR_CATEGORIES;
}

function getEffectiveAffiliateCode() {
  if (state.affiliateProfiles[0]?.code) return state.affiliateProfiles[0].code;
  if (state.userProfile?.affiliateCode) return state.userProfile.affiliateCode;
  if (state.currentUser?.uid) return generateAffiliateCodeForUid(state.currentUser.uid);
  return "";
}

function getActorName() {
  return (
    state.userProfile?.displayName ||
    state.currentUser?.displayName ||
    state.currentUser?.email?.split("@")[0] ||
    "WiFast Staff"
  );
}

function getActorRole() {
  if (state.roleAuth?.isAdmin) return "ADMIN";
  if (state.workspaceMode === "MANAGER" || state.workspaceMode === "PARTNER_MANAGER") return "MANAGER";
  if (state.workspaceMode === "PARTNER_COLLECTOR") return "PARTNER_COLLECTOR";
  if (state.workspaceMode === "TECHNICIAN") return "TECHNICIAN";
  return "CUSTOMER";
}

function getTabDefinitionsForMode(mode) {
  switch (mode) {
    case "ADMIN":
      return ADMIN_TABS.map((item) => ({ ...item, label: item.title }));
    case "MANAGER":
      return MANAGER_TABS.map((item) => ({ ...item, label: item.title }));
    case "PARTNER_MANAGER":
      return PARTNER_MANAGER_TABS.map((item) => ({ ...item, label: item.title }));
    case "PARTNER_COLLECTOR":
      return PARTNER_COLLECTOR_TABS.map((item) => ({ ...item, label: item.title }));
    case "TECHNICIAN":
      return TECHNICIAN_TABS.map((item) => ({ ...item, label: item.title }));
    default:
      return CUSTOMER_TABS.map((item) => ({
        ...item,
        label: item.labelKey ? t(item.labelKey) : item.label,
        title: item.titleKey ? t(item.titleKey) : item.title,
        subtitle: item.subtitleKey ? t(item.subtitleKey) : item.subtitle
      }));
  }
}

function getScopedNotifications() {
  return filterNotificationsForWorkspace(state.notifications, {
    workspaceMode: state.workspaceMode,
    uid: state.currentUser?.uid || "",
    customerJobs: state.jobs,
    allJobs: state.allJobs,
    customerOrders: state.orders,
    allOrders: state.allOrders
  });
}

function getBadgeCountForTab(tabId) {
  const unreadAlerts = getScopedNotifications().filter((n) => !n.read).length;
  switch (tabId) {
    case "repairs":
      return state.jobs.filter((j) => !HISTORY_JOB_STATUSES.has(j.status)).length;
    case "shop":
      return state.orders.filter((o) => !["DELIVERED", "CANCELLED"].includes(o.status)).length;
    case "alerts":
    case "tech-alerts":
    case "mgr-alerts":
    case "pm-alerts":
    case "col-alerts":
    case "adm-alerts":
      return unreadAlerts;
    case "col-collections":
      return state.partnerCollections.filter((c) => String(c.status || "").toUpperCase() === "SCHEDULED").length;
    case "tech-open":
      return state.openJobs.length;
    case "tech-jobs":
      return state.techAssignedJobs.filter((j) => !HISTORY_JOB_STATUSES.has(j.status)).length;
    case "tech-deliveries":
      return state.techDeliveries.filter((o) => !["DELIVERED", "CANCELLED"].includes(o.status)).length;
    case "mgr-techs":
    case "adm-techs":
      return state.allTechnicians.filter((t) => t.approvalStatus === "PENDING").length;
    case "mgr-repairs":
    case "adm-repairs":
      return state.allJobs.filter(
        (j) => j.status === "PENDING" || (j.requestedTechnicianId && j.managerApprovalStatus === "PENDING")
      ).length;
    case "mgr-shop":
    case "adm-shop":
      return state.allOrders.filter((o) => !["DELIVERED", "CANCELLED"].includes(o.status)).length;
    case "mgr-analytics":
      return state.allAffiliatePayouts.filter((p) => p.status === "PENDING").length;
    case "adm-finance":
      return (
        state.allPayments.filter((p) => p.verificationStatus === "PENDING_VERIFICATION").length +
        state.allPayouts.filter((p) => p.status === "PENDING").length +
        state.allAffiliatePayouts.filter((p) => p.status === "PENDING").length
      );
    case "adm-disputes":
      return state.allDisputes.filter((d) => !["RESOLVED", "CLOSED"].includes(d.status)).length;
    case "adm-managers":
      return state.allManagers.filter((m) => m.status === "PENDING").length;
    default:
      return 0;
  }
}

function renderSidebarNav() {
  const tabs = getTabDefinitionsForMode(state.workspaceMode);
  dom.navList.innerHTML = tabs
    .map((t) => {
      const count = getBadgeCountForTab(t.id);
      const badgeIdAttr = t.badgeId ? `id="${t.badgeId}"` : "";
      return `
        <button class="nav-item ${state.activeTab === t.id ? "active" : ""}" data-tab="${escapeHtml(t.id)}" type="button">
          <span>${t.icon}</span> ${escapeHtml(t.label)}
          <span ${badgeIdAttr} class="nav-badge ${count === 0 ? "hidden" : ""}">${count}</span>
        </button>
      `;
    })
    .join("");

  dom.navList.querySelectorAll(".nav-item").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });
}

function renderRoleSwitcherBar() {
  // Unified into 1 single topbar button (#reopenRolePickerBtn) that opens the Workspace / Role popup
  if (!dom.roleSwitcherBar) return;
  dom.roleSwitcherBar.classList.add("hidden");
  dom.roleSwitcherBar.innerHTML = "";
}

function switchTab(tabName) {
  const defs = getTabDefinitionsForMode(state.workspaceMode);
  const found = defs.find((d) => d.id === tabName) || defs[0];
  if (!found) return;
  state.activeTab = found.id;

  renderSidebarNav();

  if (state.workspaceMode === "CUSTOMER") {
    dom.dynamicTabPanel.classList.add("hidden");
    CUSTOMER_TABS.forEach((t) => {
      const panel = document.getElementById(`tab-${t.id}`);
      if (panel) panel.classList.toggle("hidden", t.id !== found.id);
    });
  } else {
    CUSTOMER_TABS.forEach((t) => {
      document.getElementById(`tab-${t.id}`)?.classList.add("hidden");
    });
    dom.dynamicTabPanel.classList.remove("hidden");
  }

  dom.quickNewRepairBtn?.classList.toggle("hidden", state.workspaceMode !== "CUSTOMER");
  dom.pageTitle.textContent = found.title;
  dom.pageSubtitle.textContent = found.subtitle;
  renderActiveTab();
  syncVisitorPresence("ONLINE");
}

function rotateVisitorSession() {
  const id = createRandomVisitorSessionId("web");
  const started = Date.now();
  state.visitorSessionId = id;
  state.visitorSessionStartedAt = started;
  try {
    sessionStorage.setItem(STORAGE_VISITOR_SESSION_KEY, id);
    sessionStorage.setItem(STORAGE_VISITOR_STARTED_KEY, String(started));
  } catch {
    // Ignore storage restrictions
  }
}

function resolveAuthorizedVisitorRole() {
  if (!state.currentUser) return "GUEST";
  if (state.roleAuth?.isPrimaryAdmin) return "ADMIN";
  if (state.roleAuth?.isCoAdmin || state.roleAuth?.isAdmin) return "CO_ADMIN";
  if (state.roleAuth?.isManager || state.roleAuth?.isPartnerManager) return "MANAGER";
  if (state.roleAuth?.isPartnerCollector) return "PARTNER_COLLECTOR";
  if (state.workspaceMode === "TECHNICIAN" || state.userProfile?.role === "TECHNICIAN") return "TECHNICIAN";
  return "CUSTOMER";
}

function resolveVisitorSurface() {
  if (!state.currentUser) {
    return state.visitorSurface === "AUTH" ? "AUTH" : "STOREFRONT";
  }
  if (state.activeJobModalId) return "JOB_DETAIL";
  switch (state.workspaceMode) {
    case "ADMIN":
      return "ADMIN_DASHBOARD";
    case "MANAGER":
      return "MANAGER_WORKSPACE";
    case "PARTNER_MANAGER":
      return "PARTNER_MANAGER_WORKSPACE";
    case "PARTNER_COLLECTOR":
      return "PARTNER_COLLECTOR_WORKSPACE";
    case "TECHNICIAN":
      return "TECHNICIAN_WORKSPACE";
    default:
      return "CUSTOMER_WORKSPACE";
  }
}

async function syncVisitorPresence(statusOverride = null) {
  try {
    const isHidden = typeof document !== "undefined" && document.visibilityState === "hidden";
    const effectiveStatus = statusOverride || (isHidden ? "IDLE" : "ONLINE");
    const uid = state.currentUser?.uid || "";
    const surface = resolveVisitorSurface();
    const activeTab = state.currentUser
      ? String(state.activeTab || "")
      : surface === "AUTH"
      ? "sign-in"
      : "public-storefront";
    const visitorName = uid
      ? state.userProfile?.displayName ||
        state.currentUser?.displayName ||
        state.currentUser?.email?.split("@")[0] ||
        "WiFast User"
      : "Guest Visitor";
    const ua = typeof navigator !== "undefined" ? String(navigator.userAgent || "") : "";
    const deviceSummary = /Mobile|Android|iPhone/i.test(ua) ? "Mobile Web Browser" : "Desktop Web Browser";
    await upsertVisitorSession({
      sessionId: state.visitorSessionId,
      visitorName,
      visitorRole: resolveAuthorizedVisitorRole(),
      surface,
      activeTab,
      cityArea: state.userProfile?.cityArea || "",
      language: state.langPref || "en",
      status: effectiveStatus,
      deviceSummary,
      startedAtMillis: state.visitorSessionStartedAt
    });
  } catch {
    // Ignore non-blocking visitor presence heartbeat error
  }
}

function updateSidebarAndBadges() {
  renderSidebarNav();
  renderRoleSwitcherBar();
  updateUnifiedWorkspaceRoleButton();

  const name = state.userProfile?.displayName || state.currentUser?.displayName || "WiFast User";
  const email = state.userProfile?.email || state.currentUser?.email || "";
  const mode = state.workspaceMode || state.userProfile?.role || "CUSTOMER";
  dom.sidebarUserSummary.innerHTML = `
    <div><strong>${escapeHtml(name)}</strong></div>
    <div class="muted small">${escapeHtml(email)}</div>
    <div class="mt-8"><span class="pill pill-info">${escapeHtml(mode)}</span></div>
  `;

  if (dom.roleContextBanner) {
    if (state.roleAuth.myManagerRecord?.status === "PENDING" && !state.roleAuth.isManager && !state.roleAuth.isPartnerManager && !state.roleAuth.isAdmin) {
      dom.roleContextBanner.innerHTML = `
        <div class="banner" style="margin-bottom:14px;">
          <span>⏳ Your <strong>Manager application</strong> (${escapeHtml(email)}) is pending Administrator approval.</span>
        </div>`;
    } else if (mode !== "CUSTOMER" && !state.roleAuth.isAdmin && !state.roleAuth.isManager && !state.roleAuth.isPartnerManager && !state.roleAuth.isPartnerCollector) {
      dom.roleContextBanner.innerHTML = `
        <div class="banner" style="margin-bottom:14px;">
          <span>Signed in as <strong>${escapeHtml(mode)}</strong> (${escapeHtml(name)}). Synced across Web &amp; Android. Use <strong>Workspace / Role</strong> above anytime to switch.</span>
        </div>`;
    } else {
      dom.roleContextBanner.innerHTML = "";
    }
  }
}

function renderLiveBanners() {
  if (state.workspaceMode !== "CUSTOMER") {
    dom.liveBannerHost.innerHTML = "";
    return;
  }
  const liveJobs = state.jobs.filter(
    (j) => !HISTORY_JOB_STATUSES.has(j.status) && ["ON_THE_WAY", "NEAR_LOCATION", "ARRIVED"].includes(j.fieldTrackingStatus)
  );
  const liveOrders = state.orders.filter((o) =>
    ["SHIPPED", "NEAR_LOCATION", "ARRIVED"].includes(o.status)
  );

  if (liveJobs.length === 0 && liveOrders.length === 0) {
    dom.liveBannerHost.innerHTML = "";
    return;
  }

  const items = [
    ...liveJobs.map(
      (j) => `
      <div class="live-arrival-banner">
        <div>
          <strong>🚚 Technician ${escapeHtml(FIELD_TRACKING_LABELS[j.fieldTrackingStatus] || j.fieldTrackingStatus)} — ${escapeHtml(j.jobCode)}</strong>
          <div class="small muted">${escapeHtml(j.technicianName || "Technician")} • ${escapeHtml(j.deviceModel)}</div>
        </div>
        <button class="btn btn-emerald btn-sm" data-open-job="${escapeHtml(j.id)}" type="button">Track Live</button>
      </div>`
    ),
    ...liveOrders.map(
      (o) => `
      <div class="live-arrival-banner">
        <div>
          <strong>📦 Delivery ${escapeHtml(ORDER_STATUS_LABELS[o.status] || o.status)} — ${escapeHtml(o.orderCode)}</strong>
          <div class="small muted">${escapeHtml(o.productName)} (${escapeHtml(o.quantity)}x) • Rider: ${escapeHtml(o.assignedTechnicianName || "Assigned")}</div>
        </div>
        <button class="btn btn-emerald btn-sm" data-jump-orders="1" type="button">View Order</button>
      </div>`
    )
  ];

  dom.liveBannerHost.innerHTML = items.join("");
  dom.liveBannerHost.querySelectorAll("[data-open-job]").forEach((btn) => {
    btn.addEventListener("click", () => openJobModal(btn.dataset.openJob));
  });
  dom.liveBannerHost.querySelectorAll("[data-jump-orders]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.shopSubTab = "ORDERS";
      switchTab("shop");
    });
  });
}

function renderRepairsTab() {
  const panel = document.getElementById("tab-repairs");
  const sorted = [...state.jobs].sort((a, b) => toSortMillis(b.updatedAt || b.createdAt) - toSortMillis(a.updatedAt || a.createdAt));
  const activeJobs = sorted.filter((j) => !HISTORY_JOB_STATUSES.has(j.status));
  const historyJobs = sorted.filter((j) => HISTORY_JOB_STATUSES.has(j.status));
  const list = state.repairsFilter === "ACTIVE" ? activeJobs : historyJobs;
  const costChartData = computeLast6MonthsCategoryAvgCosts(state.jobs);
  const repairServiceAmountCentavos = Number(state.platformSettings?.defaultLaborCentavos ?? 70000);
  const installationServiceCentavos = Number(state.platformSettings?.defaultInstallationCentavos ?? 150000);

  panel.innerHTML = `
    <div id="customerServiceRatesCard" class="card mb-12">
      <div class="row-between">
        <div>
          <h3 style="margin:0;">${escapeHtml(t("ratesTitle"))}</h3>
          <p class="muted small">${escapeHtml(t("ratesSub"))}</p>
        </div>
        <span class="pill pill-emerald">${escapeHtml(t("ratesBadge"))}</span>
      </div>
      <div class="grid-2 mt-12">
        <div class="card-inset">
          <div class="stat-label">${escapeHtml(t("repairServiceAmount"))}</div>
          <div class="row-between mt-8">
            <strong class="stat-value mono">${escapeHtml(formatCentavos(repairServiceAmountCentavos))}</strong>
            <button id="repairsQuickBookRepairBtn" class="btn btn-primary btn-sm" type="button">${escapeHtml(t("bookRepairShort"))}</button>
          </div>
          <div class="small muted mt-8">${escapeHtml(t("repairServiceDesc"))}</div>
        </div>
        <div class="card-inset">
          <div class="stat-label">${escapeHtml(t("installationService"))}</div>
          <div class="row-between mt-8">
            <strong class="stat-value mono">${escapeHtml(formatCentavos(installationServiceCentavos))}</strong>
            <button id="repairsQuickBookInstallBtn" class="btn btn-emerald btn-sm" type="button">${escapeHtml(t("bookInstallShort"))}</button>
          </div>
          <div class="small muted mt-8">${escapeHtml(t("installationServiceDesc"))}</div>
        </div>
      </div>
    </div>

    <div class="card mb-12">
      <div class="row-between">
        <div>
          <h3 style="margin:0;">📊 Average Repair Cost per Category (Last 6 Months)</h3>
          <p class="muted small">Track your monthly average maintenance spend by repair category.</p>
        </div>
        <span class="pill pill-info">${costChartData.categories.length} Categor${costChartData.categories.length === 1 ? "y" : "ies"}</span>
      </div>
      <div id="repairsCostChartHost" class="chart-mount mt-8"></div>
    </div>

    <div class="row-between mb-12">
      <div class="chip-row">
        <button class="chip ${state.repairsFilter === "ACTIVE" ? "active" : ""}" data-filter="ACTIVE" type="button">
          ${escapeHtml(t("activeRepairsFilter"))} (${activeJobs.length})
        </button>
        <button class="chip ${state.repairsFilter === "HISTORY" ? "active" : ""}" data-filter="HISTORY" type="button">
          ${escapeHtml(t("historyFilterLabel"))} (${historyJobs.length})
        </button>
      </div>
      <button class="btn btn-primary btn-sm" id="repairsNewBtn" type="button">${escapeHtml(t("newRequestCta"))}</button>
    </div>

    <div class="mt-12">
      ${
        list.length === 0
          ? `<div class="card">
              <h3>No ${state.repairsFilter === "ACTIVE" ? "active" : "completed or cancelled"} repair jobs yet</h3>
              <p class="muted small">Repair requests created on Android or Web appear here automatically.</p>
              <button class="btn btn-primary mt-8" id="emptyBookRepairBtn" type="button">${escapeHtml(t("bookRepairAction"))}</button>
            </div>`
          : list
              .map((job) => {
                const trackLabel = FIELD_TRACKING_LABELS[job.fieldTrackingStatus] || "Scheduled";
                const statusLabel = JOB_STATUS_LABELS[job.status] || job.status;
                const hasPin =
                  Number.isFinite(Number(job.customerLatitude)) &&
                  Number.isFinite(Number(job.customerLongitude)) &&
                  (Number(job.customerLatitude) !== 0 || Number(job.customerLongitude) !== 0);
                const jobSurveys = state.stageSurveys.filter((s) => s.jobId === job.id);
                const qcSurvey = jobSurveys.find((s) => (s.stageName || s.stage) === "Quality Check");
                const pickupSurvey = jobSurveys.find((s) => (s.stageName || s.stage) === "Pickup");
                const allowQcSurvey = ["IN_PROGRESS", "AWAITING_PARTS", "COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(job.status);
                const allowPickupSurvey = ["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(job.status);
                return `
                <div class="card">
                  <div class="card-header">
                    <div>
                      <div class="row-gap">
                        <strong class="mono">${escapeHtml(job.jobCode)}</strong>
                        <span class="pill ${statusPillClass(job.status)}">${escapeHtml(statusLabel)}</span>
                        ${
                          job.fieldTrackingStatus && job.fieldTrackingStatus !== "NONE"
                            ? `<span class="pill pill-success">📍 ${escapeHtml(trackLabel)}</span>`
                            : ""
                        }
                        ${
                          job.qrMachineCode
                            ? `<span class="pill pill-info mono">QR: ${escapeHtml(job.qrMachineCode)}</span>`
                            : ""
                        }
                      </div>
                      <div class="mt-8"><strong>${escapeHtml(job.category)}</strong> — ${escapeHtml(job.deviceModel)}</div>
                    </div>
                    <div class="row-gap">
                      ${
                        hasPin
                          ? `<button class="btn btn-outline btn-sm" data-map-lat="${escapeHtml(job.customerLatitude)}" data-map-lng="${escapeHtml(job.customerLongitude)}" type="button">📍 Map</button>`
                          : ""
                      }
                      <button class="btn btn-outline btn-sm" data-export-pdf="${escapeHtml(job.id)}" type="button">📄 Export PDF</button>
                      <button class="btn btn-outline btn-sm" data-toggle-inline-chat="${escapeHtml(job.id)}" type="button">💬 ${state.expandedChatJobIds[job.id] ? "Hide Chat" : "Message Tech"}</button>
                      <button class="btn btn-primary btn-sm" data-open-job="${escapeHtml(job.id)}" type="button">${escapeHtml(t("openDetailsBtn"))}</button>
                    </div>
                  </div>
                  ${renderRepairProgressBadgeSystem(job)}
                  ${renderRepair5StepProgressBar(job, jobSurveys)}
                  <div class="row-gap mt-8">${renderWarrantyTermsBadge(job)}</div>
                  <p class="muted small mt-8">${escapeHtml(job.problemDescription)}</p>
                  ${
                    state.expandedChatJobIds[job.id]
                      ? (() => {
                          const msgs = [...(state.inlineJobChats[job.id] || [])].sort(
                            (a, b) => toSortMillis(a.createdAt) - toSortMillis(b.createdAt)
                          );
                          return `
                      <div class="repair-card-chat">
                        <div class="row-between mb-8">
                          <strong class="small">💬 Live Technician Chat (${escapeHtml(job.technicianName || "Assigned Technician")})</strong>
                          <span class="pill pill-info">${msgs.length} msg${msgs.length === 1 ? "" : "s"}</span>
                        </div>
                        <div class="repair-card-chat-list">
                          ${
                            msgs.length === 0
                              ? `<div class="muted small">No messages yet. Say hello or share landmarks/issues with your technician.</div>`
                              : msgs
                                  .map(
                                    (m) => `
                                <div class="chat-bubble ${m.senderId === state.currentUser?.uid ? "me" : ""}">
                                  <div class="small"><strong>${escapeHtml(m.senderName || m.senderRole)}</strong></div>
                                  <div>${escapeHtml(m.text)}</div>
                                </div>`
                                  )
                                  .join("")
                          }
                        </div>
                        <form class="row-gap" data-inline-chat-form="${escapeHtml(job.id)}">
                          <input data-inline-chat-input="${escapeHtml(job.id)}" type="text" placeholder="Message your technician..." style="flex:1;" required />
                          <button class="btn btn-primary btn-sm" type="submit">Send</button>
                        </form>
                      </div>`;
                        })()
                      : ""
                  }
                  ${
                    allowQcSurvey || allowPickupSurvey
                      ? `<div class="card-inset mt-8">
                          <div class="row-between small">
                            <strong>📝 Stage Satisfaction Surveys</strong>
                            <span class="muted">Help improve Quality Check &amp; Pickup stages</span>
                          </div>
                          <div class="row-gap mt-8">
                            ${
                              allowQcSurvey
                                ? qcSurvey
                                  ? `<span class="pill pill-emerald">✓ Quality Check Rated: ${escapeHtml(qcSurvey.rating)}/5 ★</span>`
                                  : `<button class="btn btn-outline btn-sm" data-survey-job="${escapeHtml(job.id)}" data-survey-stage="Quality Check" type="button">Rate Quality Check</button>`
                                : ""
                            }
                            ${
                              allowPickupSurvey
                                ? pickupSurvey
                                  ? `<span class="pill pill-emerald">✓ Pickup Rated: ${escapeHtml(pickupSurvey.rating)}/5 ★</span>`
                                  : `<button class="btn btn-outline btn-sm" data-survey-job="${escapeHtml(job.id)}" data-survey-stage="Pickup" type="button">Rate Pickup</button>`
                                : ""
                            }
                          </div>
                        </div>`
                      : ""
                  }
                  <div class="row-between small muted mt-8">
                    <span>📍 ${escapeHtml(job.cityArea)} • 👷 ${escapeHtml(job.technicianName || "Awaiting assignment")}</span>
                    <span>
                      ${
                        Number(job.quotedTotalCentavos) > 0
                          ? `Invoice: <strong>${escapeHtml(formatCentavos(job.quotedTotalCentavos))}</strong> (${escapeHtml(job.paymentStatus || "UNPAID")})`
                          : ["APPROVED", "IN_PROGRESS", "AWAITING_PARTS", "COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(job.status)
                          ? "Quotation approved"
                          : "Quotation pending"
                      }
                      • Updated ${escapeHtml(formatDateTime(job.updatedAt || job.createdAt))}
                    </span>
                  </div>
                </div>`;
              })
              .join("")
      }
    </div>
  `;

  const chartHost = panel.querySelector("#repairsCostChartHost");
  if (chartHost) {
    mountCategoryCostAreaChart(chartHost, costChartData);
  }

  panel.querySelectorAll("[data-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.repairsFilter = btn.dataset.filter;
      renderRepairsTab();
    });
  });

  panel.querySelector("#repairsNewBtn")?.addEventListener("click", () => switchTab("new-request"));
  panel.querySelector("#repairsQuickBookRepairBtn")?.addEventListener("click", () => {
    state.newReqSubTab = "FORM";
    switchTab("new-request");
  });
  panel.querySelector("#repairsQuickBookInstallBtn")?.addEventListener("click", () => {
    state.newReqDraft.category = "New Installation";
    state.newReqSubTab = "FORM";
    switchTab("new-request");
  });
  panel.querySelector("#emptyBookRepairBtn")?.addEventListener("click", () => switchTab("new-request"));

  panel.querySelectorAll("[data-open-job]").forEach((btn) => {
    btn.addEventListener("click", () => openJobModal(btn.dataset.openJob));
  });

  panel.querySelectorAll("[data-toggle-inline-chat]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const jobId = btn.dataset.toggleInlineChat;
      if (!jobId) return;
      const nextOpen = !state.expandedChatJobIds[jobId];
      state.expandedChatJobIds[jobId] = nextOpen;
      if (nextOpen && !state.inlineChatUnsubs[jobId] && state.currentUser?.uid) {
        state.inlineChatUnsubs[jobId] = subscribeJobMessages(
          jobId,
          state.currentUser.uid,
          (messages) => {
            state.inlineJobChats[jobId] = messages;
            if (state.activeTab === "repairs" && state.expandedChatJobIds[jobId]) {
              renderRepairsTab();
            }
          },
          (err) => showToast(err?.message || "Chat sync paused.", true)
        );
      } else if (!nextOpen && state.inlineChatUnsubs[jobId]) {
        state.inlineChatUnsubs[jobId]();
        delete state.inlineChatUnsubs[jobId];
      }
      renderRepairsTab();
    });
  });

  panel.querySelectorAll("[data-inline-chat-form]").forEach((form) => {
    form.addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const jobId = form.dataset.inlineChatForm;
      const job = state.jobs.find((j) => j.id === jobId);
      const input = form.querySelector(`[data-inline-chat-input="${jobId}"]`);
      const text = input?.value?.trim() || "";
      if (!job || !text) return;
      try {
        await sendJobChatMessage(job, state.userProfile, text);
        if (input) input.value = "";
      } catch (err) {
        showToast(formatActionableErrorWithNextStep(err, "Send Message"), true);
      }
    });
  });

  panel.querySelectorAll("[data-export-pdf]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const job = state.jobs.find((j) => j.id === btn.dataset.exportPdf);
      if (!job) return;
      const surveys = state.stageSurveys.filter((s) => s.jobId === job.id);
      const html = buildRepairSummaryPrintHtml(job, null, surveys);
      const win = window.open("", "_blank", "width=840,height=720");
      if (!win) {
        showToast("Allow popups to preview & print your repair summary PDF.", true);
        return;
      }
      win.document.open();
      win.document.write(html);
      win.document.close();
      win.focus();
      setTimeout(() => win.print?.(), 300);
    });
  });

  panel.querySelectorAll("[data-survey-job]").forEach((btn) => {
    btn.addEventListener("click", () => {
      openStageSurveyModal(btn.dataset.surveyJob, btn.dataset.surveyStage);
    });
  });

  panel.querySelectorAll("[data-map-lat]").forEach((btn) => {
    btn.addEventListener("click", () => {
      openExternalUrl(`https://maps.google.com/?q=${encodeURIComponent(btn.dataset.mapLat)},${encodeURIComponent(btn.dataset.mapLng)}`);
    });
  });
}

function renderNewRequestTab() {
  const panel = document.getElementById("tab-new-request");
  const d = state.newReqDraft;
  if (!d.contactPhone && state.userProfile?.phone) d.contactPhone = state.userProfile.phone;
  if (!d.cityArea && state.userProfile?.city) d.cityArea = state.userProfile.city;
  if (!d.fullAddress && state.userProfile?.address) d.fullAddress = state.userProfile.address;
  if (!d.referralCode && state.pendingInboundReferral) d.referralCode = state.pendingInboundReferral;
  if (!d.preferredDateIso) {
    d.preferredDateIso = new Date(Date.now() + 86_400_000).toISOString().slice(0, 10);
  }
  const categories = getAvailableCategories();
  const branchInfo = findNearestBranchForArea(state.branches, d.cityArea);

  panel.innerHTML = `
    <div class="chip-row mb-12">
      <button class="chip ${state.newReqSubTab === "FORM" ? "active" : ""}" data-nr-subtab="FORM" type="button">
        📝 Request Form
      </button>
      <button class="chip ${state.newReqSubTab === "QUIZ" ? "active" : ""}" data-nr-subtab="QUIZ" type="button">
        🤖 Diagnostic Quiz
      </button>
    </div>

    ${
      state.newReqSubTab === "QUIZ"
        ? `
      <div class="card">
        <h3>🤖 Interactive Hardware Diagnostic Quiz</h3>
        <p class="muted small">Answer 4 quick questions to identify likely issues, estimate costs, and pre-fill your repair request.</p>
        <div class="mt-12">
          ${DIAGNOSTIC_QUIZ_QUESTIONS.map(
            (q) => `
            <div class="card-inset mt-8">
              <strong>${escapeHtml(q.question)}</strong>
              <div class="chip-row mt-8">
                ${q.options
                  .map(
                    (opt) => `
                  <button class="chip ${state.quizAnswers[q.id] === opt.value ? "active" : ""}" data-quiz-q="${escapeHtml(q.id)}" data-quiz-v="${escapeHtml(opt.value)}" type="button">
                    ${escapeHtml(opt.label)}
                  </button>`
                  )
                  .join("")}
              </div>
            </div>`
          ).join("")}
        </div>
        <div class="row-gap mt-16">
          <button id="nrEvalQuizBtn" class="btn btn-primary" type="button">Run Diagnosis</button>
          <button id="nrResetQuizBtn" class="btn btn-outline" type="button">Reset</button>
        </div>
        ${
          state.quizResult
            ? `
          <div class="card-inset mt-12" style="border-left:4px solid var(--primary);">
            <div class="row-between">
              <strong>Diagnosis Ready: ${escapeHtml(state.quizResult.category)}</strong>
              <span class="pill pill-warn">Urgency: ${escapeHtml(state.quizResult.urgency)}</span>
            </div>
            <div class="small mt-8"><strong>Suggested Model:</strong> ${escapeHtml(state.quizResult.deviceModel)}</div>
            <div class="small mt-8"><strong>Estimated Range:</strong> ${escapeHtml(state.quizResult.estimateLabel)}</div>
            <p class="small muted mt-8">${escapeHtml(state.quizResult.problemDescription)}</p>
            <button id="nrApplyQuizBtn" class="btn btn-emerald mt-8" type="button">✓ Apply Diagnosis to Repair Form</button>
          </div>`
            : ""
        }
      </div>
      `
        : `
      <form id="newRepairForm" class="card">
        <div class="row-between mb-12">
          <div>
            <h3 style="margin:0;">Book Technician Service</h3>
            <span class="muted small">Scan a PisoWiFi machine QR code or fill in device details below.</span>
          </div>
          <button id="nrScanQrBtn" class="btn btn-outline btn-sm" type="button">📷 Scan Machine QR</button>
        </div>

        ${
          d.qrMachineCode
            ? `<div class="banner success mb-12">
                <span>📡 Linked Machine QR: <strong class="mono">${escapeHtml(d.qrMachineCode)}</strong></span>
                <button id="nrClearQrBtn" class="btn btn-outline btn-sm" type="button">Clear</button>
              </div>`
            : ""
        }

        <div class="form-grid">
          <label>
            Service Category *
            <select id="nrCategory">
              ${categories
                .map(
                  (c) => `<option value="${escapeHtml(c)}" ${d.category === c ? "selected" : ""}>${escapeHtml(c)}</option>`
                )
                .join("")}
            </select>
          </label>
          <label>
            Device / Machine Model *
            <input id="nrDeviceModel" type="text" value="${escapeHtml(d.deviceModel)}" placeholder="e.g., Orange Pi One PisoWiFi, Split Aircon" required />
          </label>
        </div>

        <label class="mt-12">
          Problem Description *
          <textarea id="nrDescription" rows="3" placeholder="Describe symptoms, error lights, or parts needed..." required>${escapeHtml(d.problemDescription)}</textarea>
        </label>

        <div class="form-grid mt-12">
          <label>
            Contact Phone *
            <input id="nrPhone" type="tel" value="${escapeHtml(d.contactPhone)}" placeholder="0917 123 4567" required />
          </label>
          <label>
            City / Barangay Area *
            <input id="nrCity" type="text" value="${escapeHtml(d.cityArea)}" placeholder="Quezon City" required />
          </label>
          <label>
            Urgency Level
            <select id="nrUrgency">
              <option value="LOW" ${d.urgency === "LOW" ? "selected" : ""}>Low (Routine Checkup)</option>
              <option value="MEDIUM" ${d.urgency === "MEDIUM" ? "selected" : ""}>Medium (Within 24–48h)</option>
              <option value="HIGH" ${d.urgency === "HIGH" ? "selected" : ""}>High (Urgent / Down)</option>
            </select>
          </label>
          <label>
            Affiliate / Referral ID (Optional)
            <input id="nrReferralCode" type="text" value="${escapeHtml(d.referralCode)}" placeholder="e.g., WF123456" />
          </label>
        </div>

        <div id="nrBranchCoverageBox" class="mt-12">
          ${
            d.cityArea.trim()
              ? branchInfo.covered
                ? `<div class="banner success">🏢 ${escapeHtml(branchInfo.message)}</div>`
                : `<div class="coming-soon-banner">🚧 ${escapeHtml(branchInfo.message)}</div>`
              : `<div class="small muted">Enter your City / Barangay to verify local branch coverage.</div>`
          }
        </div>

        <div class="card-inset mt-12">
          <div class="row-between">
            <strong>📅 Appointment Calendar &amp; Intelligent Auto-Schedule</strong>
            <button id="nrAutoScheduleBtn" class="btn btn-outline btn-sm" type="button">✨ Auto-Schedule</button>
          </div>
          ${
            state.autoScheduleResult
              ? `<div class="banner success mt-8">${escapeHtml(state.autoScheduleResult.reasoning)}</div>`
              : ""
          }
          <div class="form-grid mt-8">
            <label>
              Preferred Date
              <input id="nrDate" type="date" value="${escapeHtml(d.preferredDateIso)}" />
            </label>
            <label>
              Summary Schedule Label
              <input id="nrSchedule" type="text" value="${escapeHtml(d.preferredSchedule)}" placeholder="YYYY-MM-DD • Time Slot" />
            </label>
          </div>
          <div class="chip-row mt-8">
            ${TIME_SLOTS.map(
              (slot) =>
                `<button class="slot-chip ${d.preferredSlot === slot ? "active" : ""}" data-slot="${escapeHtml(slot)}" type="button">${escapeHtml(slot)}</button>`
            ).join("")}
          </div>
        </div>

        <label class="mt-12">
          Complete Street Address / Landmark *
          <input id="nrAddress" type="text" value="${escapeHtml(d.fullAddress)}" placeholder="House #, Street, Barangay, Landmark" required />
        </label>

        <div class="card-inset mt-12">
          <div class="row-between">
            <strong>📍 GPS Pin Coordinates (Optional)</strong>
            <div class="row-gap">
              <button id="nrGeoBtn" class="btn btn-outline btn-sm" type="button">Auto-Detect Location</button>
              <button id="nrOpenMapsBtn" class="btn btn-outline btn-sm" type="button">Open Pin in Google Maps</button>
            </div>
          </div>
          <div class="chip-row mt-8">
            ${CITY_GPS_PRESETS.map(
              (p) =>
                `<button class="chip" data-preset-city="${escapeHtml(p.city)}" data-preset-lat="${p.lat}" data-preset-lng="${p.lng}" type="button">${escapeHtml(p.label)}</button>`
            ).join("")}
          </div>
          <div class="form-grid mt-8">
            <label>
              Latitude
              <input id="nrLat" type="number" step="any" value="${escapeHtml(d.latitude)}" placeholder="14.5995" />
            </label>
            <label>
              Longitude
              <input id="nrLng" type="number" step="any" value="${escapeHtml(d.longitude)}" placeholder="120.9842" />
            </label>
          </div>
        </div>

        <div class="card-inset mt-12">
          <div class="row-between">
            <div>
              <strong>📷 Photos of Defective Equipment (Up to 4)</strong>
              <div class="muted small">Compressed automatically to JPEG for fast Firebase sync.</div>
            </div>
            <label class="btn btn-outline btn-sm" style="cursor:pointer;">
              + Add Photos
              <input id="nrPhotoInput" type="file" accept="image/*" multiple class="hidden" />
            </label>
          </div>
          <div id="nrPhotoPreviewRow" class="thumb-row mt-8">
            ${d.photosBase64
              .map(
                (src, idx) => `
              <div style="position:relative;">
                <img src="${src}" alt="Defect photo ${idx + 1}" class="thumb-img" />
                <button class="btn btn-danger btn-sm" data-remove-photo="${idx}" type="button" style="position:absolute;top:2px;right:2px;padding:2px 6px;">×</button>
              </div>`
              )
              .join("")}
          </div>
        </div>

        <div class="row-between mt-16">
          <span class="muted small">Requests go first to WiFast Managers for review &amp; technician assignment.</span>
          <button id="nrSubmitBtn" class="btn btn-primary" type="submit">${escapeHtml(t("submitRepairRequestBtn"))}</button>
        </div>
      </form>
      `
    }
  `;

  panel.querySelectorAll("[data-nr-subtab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.newReqSubTab = btn.dataset.nrSubtab;
      renderNewRequestTab();
    });
  });

  if (state.newReqSubTab === "QUIZ") {
    panel.querySelectorAll("[data-quiz-q]").forEach((btn) => {
      btn.addEventListener("click", () => {
        state.quizAnswers[btn.dataset.quizQ] = btn.dataset.quizV;
        renderNewRequestTab();
      });
    });
    panel.querySelector("#nrEvalQuizBtn")?.addEventListener("click", () => {
      state.quizResult = evaluateDiagnosticQuiz(state.quizAnswers);
      renderNewRequestTab();
    });
    panel.querySelector("#nrResetQuizBtn")?.addEventListener("click", () => {
      state.quizAnswers = {};
      state.quizResult = null;
      renderNewRequestTab();
    });
    panel.querySelector("#nrApplyQuizBtn")?.addEventListener("click", () => {
      if (!state.quizResult) return;
      d.category = state.quizResult.category;
      d.deviceModel = state.quizResult.deviceModel;
      d.problemDescription = state.quizResult.problemDescription;
      d.urgency = state.quizResult.urgency;
      d.estimatedCostCentavos = state.quizResult.estimatedCostCentavos || 0;
      state.newReqSubTab = "FORM";
      renderNewRequestTab();
      showToast("Diagnosis applied to repair form!");
    });
    return;
  }

  const syncDraft = () => {
    d.category = panel.querySelector("#nrCategory")?.value || d.category;
    d.deviceModel = panel.querySelector("#nrDeviceModel")?.value ?? d.deviceModel;
    d.problemDescription = panel.querySelector("#nrDescription")?.value ?? d.problemDescription;
    d.contactPhone = panel.querySelector("#nrPhone")?.value ?? d.contactPhone;
    d.cityArea = panel.querySelector("#nrCity")?.value ?? d.cityArea;
    d.urgency = panel.querySelector("#nrUrgency")?.value || d.urgency;
    d.preferredDateIso = panel.querySelector("#nrDate")?.value || d.preferredDateIso;
    d.preferredSchedule = panel.querySelector("#nrSchedule")?.value ?? d.preferredSchedule;
    d.referralCode = panel.querySelector("#nrReferralCode")?.value ?? d.referralCode;
    d.fullAddress = panel.querySelector("#nrAddress")?.value ?? d.fullAddress;
    d.latitude = panel.querySelector("#nrLat")?.value ?? d.latitude;
    d.longitude = panel.querySelector("#nrLng")?.value ?? d.longitude;
  };

  const refreshCoverageBox = () => {
    const box = panel.querySelector("#nrBranchCoverageBox");
    if (!box) return;
    const area = d.cityArea.trim();
    if (!area) {
      box.innerHTML = `<div class="small muted">Enter your City / Barangay to verify local branch coverage.</div>`;
      return;
    }
    const info = findNearestBranchForArea(state.branches, area);
    box.innerHTML = info.covered
      ? `<div class="banner success">🏢 ${escapeHtml(info.message)}</div>`
      : `<div class="coming-soon-banner">🚧 ${escapeHtml(info.message)}</div>`;
  };

  panel.querySelectorAll("input, select, textarea").forEach((el) => {
    el.addEventListener("input", () => {
      syncDraft();
      if (el.id === "nrCity") refreshCoverageBox();
    });
    el.addEventListener("change", syncDraft);
  });

  panel.querySelector("#nrScanQrBtn")?.addEventListener("click", () => {
    syncDraft();
    openQrScannerModal((parsedCode, parsedModel, parsedCategory) => {
      d.qrMachineCode = parsedCode;
      if (parsedModel && !d.deviceModel.trim()) d.deviceModel = parsedModel;
      if (parsedCategory) d.category = parsedCategory;
      renderNewRequestTab();
    });
  });

  panel.querySelector("#nrClearQrBtn")?.addEventListener("click", () => {
    syncDraft();
    d.qrMachineCode = "";
    renderNewRequestTab();
  });

  panel.querySelector("#nrAutoScheduleBtn")?.addEventListener("click", () => {
    syncDraft();
    const rec = recommendAutoSchedule({
      jobs: state.allJobs?.length ? state.allJobs : state.jobs,
      technicians: state.technicians,
      branches: state.branches,
      category: d.category,
      cityArea: d.cityArea,
      urgency: d.urgency || "MEDIUM"
    });
    state.autoScheduleResult = rec;
    d.preferredDateIso = rec.dateIso;
    d.preferredSlot = rec.slot;
    d.preferredSchedule = rec.preferredSchedule;
    renderNewRequestTab();
    showToast("AI Auto-Schedule applied optimal appointment slot!");
  });

  panel.querySelectorAll("[data-slot]").forEach((btn) => {
    btn.addEventListener("click", () => {
      syncDraft();
      d.preferredSlot = btn.dataset.slot;
      d.preferredSchedule = `${d.preferredDateIso || new Date().toISOString().slice(0, 10)} • ${d.preferredSlot}`;
      renderNewRequestTab();
    });
  });

  panel.querySelector("#nrDate")?.addEventListener("change", () => {
    syncDraft();
    d.preferredSchedule = `${d.preferredDateIso} • ${d.preferredSlot || TIME_SLOTS[0]}`;
    const schedInput = panel.querySelector("#nrSchedule");
    if (schedInput) schedInput.value = d.preferredSchedule;
  });

  panel.querySelectorAll("[data-preset-lat]").forEach((btn) => {
    btn.addEventListener("click", () => {
      syncDraft();
      d.latitude = btn.dataset.presetLat;
      d.longitude = btn.dataset.presetLng;
      if (!d.cityArea.trim()) d.cityArea = btn.dataset.presetCity;
      renderNewRequestTab();
    });
  });

  panel.querySelector("#nrGeoBtn")?.addEventListener("click", () => {
    if (!navigator.geolocation) {
      showToast("Geolocation is unavailable on this browser. Choose a city preset or enter coordinates.", true);
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        syncDraft();
        d.latitude = pos.coords.latitude.toFixed(6);
        d.longitude = pos.coords.longitude.toFixed(6);
        renderNewRequestTab();
        showToast("GPS coordinates pinned.");
      },
      (err) => {
        showToast(`Could not detect GPS: ${err.message}`, true);
      },
      { enableHighAccuracy: true, timeout: 10000 }
    );
  });

  panel.querySelector("#nrOpenMapsBtn")?.addEventListener("click", () => {
    syncDraft();
    const lat = Number(d.latitude);
    const lng = Number(d.longitude);
    if (!Number.isFinite(lat) || !Number.isFinite(lng) || (!lat && !lng)) {
      showToast("Enter or detect Latitude & Longitude first.", true);
      return;
    }
    openExternalUrl(`https://maps.google.com/?q=${encodeURIComponent(lat)},${encodeURIComponent(lng)}`);
  });

  panel.querySelector("#nrPhotoInput")?.addEventListener("change", async (ev) => {
    syncDraft();
    const files = Array.from(ev.target.files || []);
    for (const file of files) {
      if (d.photosBase64.length >= 4) {
        showToast("Maximum of 4 initial defect photos allowed.", true);
        break;
      }
      try {
        const compressed = await compressImageFileToBase64(file);
        d.photosBase64.push(compressed);
      } catch (err) {
        showToast(err.message, true);
      }
    }
    renderNewRequestTab();
  });

  panel.querySelectorAll("[data-remove-photo]").forEach((btn) => {
    btn.addEventListener("click", () => {
      syncDraft();
      const idx = Number(btn.dataset.removePhoto);
      d.photosBase64.splice(idx, 1);
      renderNewRequestTab();
    });
  });

  panel.querySelector("#newRepairForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    syncDraft();
    const submitBtn = panel.querySelector("#nrSubmitBtn");
    submitBtn.disabled = true;
    submitBtn.textContent = "Submitting...";
    try {
      const latNum = d.latitude !== "" ? Number(d.latitude) : null;
      const lngNum = d.longitude !== "" ? Number(d.longitude) : null;
      const dateMs = d.preferredDateIso ? Date.parse(d.preferredDateIso) || 0 : 0;
      const result = await createRepairJob({
        userProfile: state.userProfile,
        category: d.category,
        deviceModel: d.deviceModel,
        problemDescription: d.problemDescription,
        cityArea: d.cityArea,
        fullAddress: d.fullAddress,
        contactPhone: d.contactPhone,
        preferredSchedule: d.preferredSchedule,
        preferredDateMillis: dateMs,
        customerLatitude: Number.isFinite(latNum) ? latNum : null,
        customerLongitude: Number.isFinite(lngNum) ? lngNum : null,
        initialPhotosBase64: d.photosBase64,
        platformSettings: state.platformSettings,
        referralCodeInput: d.referralCode,
        estimatedCostCentavos: d.estimatedCostCentavos || 0,
        qrMachineCode: d.qrMachineCode || "",
        recurringRepairId: d.recurringRepairId || "",
        branches: state.branches,
        departments: state.departments
      });
      const submittedArea = d.cityArea;
      state.autoScheduleResult = null;
      state.newReqDraft = {
        category: REPAIR_CATEGORIES[1],
        deviceModel: "",
        problemDescription: "",
        contactPhone: state.userProfile?.phone || "",
        cityArea: state.userProfile?.city || "",
        fullAddress: state.userProfile?.address || "",
        preferredDateIso: new Date(Date.now() + 86_400_000).toISOString().slice(0, 10),
        preferredSlot: TIME_SLOTS[0],
        preferredSchedule: "Flexible (Morning / Afternoon)",
        urgency: "MEDIUM",
        qrMachineCode: "",
        recurringRepairId: "",
        latitude: "",
        longitude: "",
        referralCode: state.pendingInboundReferral || "",
        estimatedCostCentavos: 0,
        photosBase64: []
      };
      showToast(
        result.comingSoonArea
          ? `Repair ${result.jobCode} submitted! Coming Soon notice added for ${submittedArea}.`
          : `Repair Request ${result.jobCode} submitted!`
      );
      switchTab("repairs");
    } catch (err) {
      const friendly = formatActionableErrorWithNextStep(err, "Repair Request");
      showToast(friendly, true);
      emitActionableErrorNotification("Repair Submission Warning", err);
      submitBtn.disabled = false;
      submitBtn.textContent = "Submit Repair Request";
    }
  });
}

function renderEstimatorTab() {
  const panel = document.getElementById("tab-estimator");
  const selectedDevice =
    DEVICE_ESTIMATE_CATALOG.find((c) => c.deviceType === state.estimatorDeviceType) ||
    DEVICE_ESTIMATE_CATALOG[0];
  const issues = selectedDevice.issues;
  const est = estimateServiceCost(selectedDevice.deviceType, state.estimatorIssueTitle);

  panel.innerHTML = `
    <div class="card">
      <div class="form-grid">
        <label>
          Device Type
          <select id="estDeviceSelect">
            ${DEVICE_ESTIMATE_CATALOG.map(
              (c) => `<option value="${escapeHtml(c.deviceType)}" ${c.deviceType === selectedDevice.deviceType ? "selected" : ""}>${escapeHtml(c.deviceType)}</option>`
            ).join("")}
          </select>
        </label>
        <label>
          Common Issue
          <select id="estIssueSelect">
            ${issues
              .map(
                (i) => `<option value="${escapeHtml(i.issueTitle)}" ${i.issueTitle === est.issueTitle ? "selected" : ""}>${escapeHtml(i.issueTitle)}</option>`
              )
              .join("")}
          </select>
        </label>
      </div>

      <div class="card-inset mt-16">
        <div class="row-between">
          <div>
            <span class="pill pill-info">${escapeHtml(est.repairCategory)}</span>
            <h3 class="mt-8">${escapeHtml(est.issueTitle)}</h3>
            <p class="muted small">${escapeHtml(est.descriptionHint)}</p>
          </div>
          <div style="text-align:right;">
            <div class="stat-label">Estimated Total</div>
            <div class="stat-value">${escapeHtml(formatCentavos(est.totalMinCentavos))} – ${escapeHtml(formatCentavos(est.totalMaxCentavos))}</div>
          </div>
        </div>

        <div class="grid-3 mt-12">
          <div class="stat-card">
            <div class="stat-label">Standard Labor</div>
            <div class="mt-8"><strong>${escapeHtml(formatCentavos(est.laborMinCentavos))} – ${escapeHtml(formatCentavos(est.laborMaxCentavos))}</strong></div>
          </div>
          <div class="stat-card">
            <div class="stat-label">Estimated Parts</div>
            <div class="mt-8"><strong>${escapeHtml(formatCentavos(est.partsMinCentavos))} – ${escapeHtml(formatCentavos(est.partsMaxCentavos))}</strong></div>
          </div>
          <div class="stat-card">
            <div class="stat-label">Travel &amp; Turnaround</div>
            <div class="mt-8"><strong>${escapeHtml(formatCentavos(est.standardTravelCentavos))}</strong> • ${escapeHtml(est.turnaround)}</div>
          </div>
        </div>

        <p class="muted small mt-12">ℹ️ ${escapeHtml(est.notes)}</p>
        <button id="estBookBtn" class="btn btn-primary mt-8" type="button">Book This Repair →</button>
      </div>
    </div>
  `;

  panel.querySelector("#estDeviceSelect")?.addEventListener("change", (ev) => {
    state.estimatorDeviceType = ev.target.value;
    const nextCat = DEVICE_ESTIMATE_CATALOG.find((c) => c.deviceType === state.estimatorDeviceType);
    state.estimatorIssueTitle = nextCat?.issues[0]?.issueTitle || "";
    renderEstimatorTab();
  });

  panel.querySelector("#estIssueSelect")?.addEventListener("change", (ev) => {
    state.estimatorIssueTitle = ev.target.value;
    renderEstimatorTab();
  });

  panel.querySelector("#estBookBtn")?.addEventListener("click", () => {
    state.newReqDraft.category = est.repairCategory;
    state.newReqDraft.deviceModel = est.deviceType;
    state.newReqDraft.problemDescription = `${est.issueTitle} — ${est.descriptionHint}`;
    state.newReqDraft.estimatedCostCentavos = Math.round((est.totalMinCentavos + est.totalMaxCentavos) / 2);
    switchTab("new-request");
  });
}

function renderShopTab() {
  const panel = document.getElementById("tab-shop");
  const sortedOrders = [...state.orders].sort((a, b) => toSortMillis(b.updatedAt || b.createdAt) - toSortMillis(a.updatedAt || a.createdAt));
  const wishlistSet = new Set(state.wishlistIds || []);
  const compareSet = new Set(state.compareProductIds || []);
  const reviewsByProduct = new Map();
  (state.productReviews || []).forEach((rev) => {
    if (!rev?.productId) return;
    if (!reviewsByProduct.has(rev.productId)) reviewsByProduct.set(rev.productId, []);
    reviewsByProduct.get(rev.productId).push(rev);
  });

  const q = state.shopSearch.trim().toLowerCase();
  const activeBanners = [...(state.banners || [])]
    .filter((b) => b.active !== false)
    .sort((a, b) => (Number(a.sortOrder) || 0) - (Number(b.sortOrder) || 0));
  const filteredProducts = state.products.filter((p) => {
    if (p.active === false) return false;
    if (state.shopCategory === "WISHLIST" && !wishlistSet.has(p.id)) return false;
    if (state.shopCategory !== "ALL" && state.shopCategory !== "WISHLIST" && p.category !== state.shopCategory) return false;
    if (q) {
      const hay = `${p.name || ""} ${p.description || ""} ${p.category || ""}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  panel.innerHTML = `
    <div class="row-between">
      <div class="chip-row">
        <button class="chip ${state.shopSubTab === "CATALOG" ? "active" : ""}" data-shop-sub="CATALOG" type="button">
          Marketplace (${state.products.filter((p) => p.active !== false).length})
        </button>
        <button class="chip ${state.shopSubTab === "ORDERS" ? "active" : ""}" data-shop-sub="ORDERS" type="button">
          🚚 Track Order (${sortedOrders.length})
        </button>
      </div>
    </div>

    ${
      state.shopSubTab === "CATALOG"
        ? `
      ${
        activeBanners.length > 0
          ? `<div class="banner-carousel">
              ${activeBanners
                .map((b) => {
                  const bannerImg = b.imageBase64 || b.imageUrl || "";
                  return `
                <button class="marketplace-banner-card" data-banner-link="${escapeHtml(b.linkUrl || "")}" type="button">
                  ${bannerImg ? `<img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7" data-lazy-src="${escapeHtml(bannerImg)}" alt="${escapeHtml(b.title)}" class="marketplace-banner-media" />` : ""}
                  <div>
                    <div class="row-between">
                      <strong style="font-size:1rem;">${escapeHtml(b.title)}</strong>
                      ${b.badgeText ? `<span class="pill pill-info">${escapeHtml(b.badgeText)}</span>` : ""}
                    </div>
                    ${b.subtitle ? `<p class="small muted mt-8" style="margin-bottom:0;">${escapeHtml(b.subtitle)}</p>` : ""}
                    ${b.linkUrl ? `<div class="small mt-8" style="color:#93C5FD;font-weight:600;">Open Link ↗</div>` : ""}
                  </div>
                </button>`;
                })
                .join("")}
            </div>`
          : ""
      }

      <div class="card mt-12">
        <div class="form-grid">
          <input id="shopSearchInput" type="search" value="${escapeHtml(state.shopSearch)}" placeholder="Search PisoWiFi kits, coinslots, routers, parts..." />
        </div>
        <div class="chip-row mt-8">
          <button class="chip ${state.shopCategory === "ALL" ? "active" : ""}" data-shop-cat="ALL" type="button">All</button>
          <button class="chip ${state.shopCategory === "WISHLIST" ? "active" : ""}" data-shop-cat="WISHLIST" type="button">❤️ Wishlist (${wishlistSet.size})</button>
          ${PRODUCT_CATEGORIES.map(
            (cat) => `<button class="chip ${state.shopCategory === cat ? "active" : ""}" data-shop-cat="${escapeHtml(cat)}" type="button">${escapeHtml(cat)}</button>`
          ).join("")}
        </div>
      </div>

      <div class="grid-2 mt-12">
        ${
          filteredProducts.length === 0
            ? `<div class="card"><p class="muted">${state.shopCategory === "WISHLIST" ? "Your Wishlist is empty. Tap the heart icon on any item to save it for later." : "No marketplace items match your filter."}</p></div>`
            : filteredProducts
                .map((p) => {
                  const stock = Number(p.stockCount) || 0;
                  const imgSrc = p.imageBase64 || p.imageUrl || p.photoBase64 || "";
                  const inWishlist = wishlistSet.has(p.id);
                  const inCompare = compareSet.has(p.id);
                  const revs = reviewsByProduct.get(p.id) || [];
                  const avgRating =
                    revs.length > 0
                      ? (revs.reduce((s, r) => s + Number(r.rating || 5), 0) / revs.length).toFixed(1)
                      : null;
                  return `
                  <div class="card">
                    <div class="row-gap" style="align-items:flex-start;">
                      ${
                        imgSrc
                          ? `<img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7" data-lazy-src="${escapeHtml(imgSrc)}" alt="${escapeHtml(p.name)}" class="product-img" data-buy-product="${escapeHtml(p.id)}" style="cursor:pointer;" />`
                          : `<div class="product-img" data-buy-product="${escapeHtml(p.id)}" style="display:grid;place-items:center;font-size:1.5rem;cursor:pointer;">📦</div>`
                      }
                      <div style="flex:1;min-width:0;">
                        <div class="row-between">
                          <strong data-buy-product="${escapeHtml(p.id)}" style="cursor:pointer;">${escapeHtml(p.name)}</strong>
                          <button class="wishlist-heart-btn ${inWishlist ? "active" : ""}" data-wishlist-toggle="${escapeHtml(p.id)}" type="button" title="${inWishlist ? "Remove from Wishlist" : "Save to Wishlist"}" aria-label="Toggle Wishlist">
                            ${inWishlist ? "❤️" : "🤍"}
                          </button>
                        </div>
                        <div class="row-gap mt-8">
                          <span class="pill pill-info">${escapeHtml(p.category || "Parts")}</span>
                          ${avgRating ? `<span class="pill pill-warn">⭐ ${escapeHtml(avgRating)} (${revs.length})</span>` : ""}
                        </div>
                        <div class="mt-8 mono" style="font-size:1.15rem;font-weight:700;color:#6EE7B7;">
                          ${escapeHtml(formatCentavos(p.priceCentavos))}
                          <span class="muted small">/ ${escapeHtml(p.unitLabel || "pc")}</span>
                        </div>
                        <p class="muted small">${escapeHtml(p.description || "Verified WiFast component.")}</p>
                        <div class="row-between mt-8">
                          <span class="small ${stock > 0 ? "muted" : ""}">${stock > 0 ? `${stock} in stock` : "Out of stock"}</span>
                          <div class="row-gap">
                            <button class="btn btn-outline btn-sm" data-compare-product="${escapeHtml(p.id)}" type="button">
                              ${inCompare ? "✓ Comparing" : "+ Compare"}
                            </button>
                            <button class="btn btn-primary btn-sm" data-buy-product="${escapeHtml(p.id)}" ${stock <= 0 ? "disabled" : ""} type="button">
                              ${stock > 0 ? "View & Buy" : "Sold Out"}
                            </button>
                          </div>
                        </div>
                      </div>
                    </div>
                  </div>`;
                })
                .join("")
        }
      </div>

      ${
        state.compareProductIds.length > 0
          ? `<div class="compare-dock">
              <div class="small">
                <strong>Product Comparison (${state.compareProductIds.length}/3):</strong>
                ${state.compareProductIds
                  .map((cid) => escapeHtml(state.products.find((pr) => pr.id === cid)?.name || cid))
                  .join(" • ")}
              </div>
              <div class="row-gap">
                <button id="shopClearCompareBtn" class="btn btn-outline btn-sm" type="button">Clear</button>
                <button id="shopOpenCompareBtn" class="btn btn-primary btn-sm" type="button">Compare Selected (${state.compareProductIds.length}/3)</button>
              </div>
            </div>`
          : ""
      }
    `
        : `
      <div class="card mt-12">
        <div class="row-between">
          <div>
            <h3 style="margin:0;">🚚 Track Order &amp; Live Shipment Status</h3>
            <p class="small muted">Monitor every ordered hardware shipment from Confirmation through Courier Arrival and Delivery.</p>
          </div>
          <span class="pill pill-info">${sortedOrders.filter((o) => !["DELIVERED", "CANCELLED"].includes(o.status)).length} Active Shipment(s)</span>
        </div>
      </div>

      <div class="mt-12">
        ${
          sortedOrders.length === 0
            ? `<div class="card"><p class="muted">No product orders yet. Browse the marketplace to order parts.</p></div>`
            : sortedOrders
                .map((o) => {
                  const currentIdx = ORDER_MILESTONES.findIndex((m) => m.key === o.status);
                  const tech = getTechnicianById(o.assignedTechnicianId);
                  return `
                  <div class="card">
                    <div class="card-header">
                      <div>
                        <div class="row-gap">
                          <strong class="mono">${escapeHtml(o.orderCode)}</strong>
                          <span class="pill ${statusPillClass(o.status)}">${escapeHtml(ORDER_STATUS_LABELS[o.status] || o.status)}</span>
                        </div>
                        <div class="mt-8"><strong>${escapeHtml(o.productName)}</strong> × ${escapeHtml(o.quantity)}</div>
                      </div>
                      <div style="text-align:right;">
                        <div class="mono" style="font-size:1.1rem;font-weight:700;">${escapeHtml(formatCentavos(o.totalCentavos))}</div>
                        <div class="muted small">${escapeHtml(o.paymentMethod || "COD")}</div>
                      </div>
                    </div>

                    ${
                      o.status !== "CANCELLED"
                        ? `<div class="milestone-strip">
                            ${ORDER_MILESTONES.map((m, idx) => {
                              const cls = idx < currentIdx ? "done" : idx === currentIdx ? "current" : "";
                              return `<span class="milestone-step ${cls}">${escapeHtml(m.label)}</span>`;
                            }).join("")}
                          </div>`
                        : ""
                    }

                    <div class="small muted">
                      📍 ${escapeHtml(o.deliveryAddress)}, ${escapeHtml(o.cityArea)}
                      ${Number(o.deliveryFeeCentavos) > 0 ? ` • Delivery fee: ${escapeHtml(formatCentavos(o.deliveryFeeCentavos))} (${escapeHtml(o.distanceKm || 0)} km)` : ""}
                      ${o.assignedTechnicianName ? ` • Courier: ${escapeHtml(o.assignedTechnicianName)}` : ""}
                    </div>
                    ${o.deliveryNotes ? `<div class="small mt-8">📝 Rider note: ${escapeHtml(o.deliveryNotes)}</div>` : ""}

                    <div class="row-gap mt-12">
                      ${
                        o.status === "PENDING"
                          ? `<button class="btn btn-danger btn-sm" data-cancel-order="${escapeHtml(o.id)}" type="button">Cancel Order</button>`
                          : ""
                      }
                      ${
                        o.status === "DELIVERED" && o.assignedTechnicianId && !o.hasTechReview
                          ? `<button class="btn btn-emerald btn-sm" data-rate-order="${escapeHtml(o.id)}" type="button">⭐ Rate Delivery (${escapeHtml(tech?.displayName || o.assignedTechnicianName || "Technician")})</button>`
                          : o.hasTechReview
                          ? `<span class="pill pill-success">⭐ Rated ${escapeHtml(o.techRating)}/5</span>`
                          : ""
                      }
                    </div>
                  </div>`;
                })
                .join("")
        }
      </div>
    `
    }
  `;

  observeLazyImages(panel);

  panel.querySelectorAll("[data-shop-sub]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.shopSubTab = btn.dataset.shopSub;
      renderShopTab();
    });
  });

  panel.querySelectorAll("[data-banner-link]").forEach((card) => {
    card.addEventListener("click", () => {
      const url = card.dataset.bannerLink;
      if (url) openExternalUrl(url);
      else showToast("Promo banner highlighted — check featured parts below!");
    });
  });

  panel.querySelector("#shopSearchInput")?.addEventListener("input", (ev) => {
    state.shopSearch = ev.target.value;
    renderShopTab();
    const input = panel.querySelector("#shopSearchInput");
    if (input) {
      input.focus();
      input.setSelectionRange(input.value.length, input.value.length);
    }
  });

  panel.querySelectorAll("[data-shop-cat]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.shopCategory = btn.dataset.shopCat;
      renderShopTab();
    });
  });

  panel.querySelectorAll("[data-wishlist-toggle]").forEach((btn) => {
    btn.addEventListener("click", (ev) => {
      ev.stopPropagation();
      toggleWishlistProduct(btn.dataset.wishlistToggle);
    });
  });

  panel.querySelectorAll("[data-compare-product]").forEach((btn) => {
    btn.addEventListener("click", () => toggleCompareProduct(btn.dataset.compareProduct));
  });

  panel.querySelector("#shopClearCompareBtn")?.addEventListener("click", () => {
    state.compareProductIds = [];
    renderShopTab();
  });

  panel.querySelector("#shopOpenCompareBtn")?.addEventListener("click", () => {
    openProductCompareModal();
  });

  panel.querySelectorAll("[data-buy-product]").forEach((btn) => {
    btn.addEventListener("click", () => openProductDetailModal(btn.dataset.buyProduct));
  });

  panel.querySelectorAll("[data-cancel-order]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const order = state.orders.find((o) => o.id === btn.dataset.cancelOrder);
      if (!order) return;
      btn.disabled = true;
      try {
        await cancelProductOrder(order);
        showToast(`Order ${order.orderCode} cancelled.`);
      } catch (err) {
        showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

  panel.querySelectorAll("[data-rate-order]").forEach((btn) => {
    btn.addEventListener("click", () => openDeliveryReviewModal(btn.dataset.rateOrder));
  });
}

function openProductCompareModal() {
  const items = (state.compareProductIds || [])
    .map((id) => state.products.find((p) => p.id === id))
    .filter(Boolean);
  if (items.length === 0) return;
  closeModal();
  dom.modalBackdrop.classList.remove("hidden");
  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <h3>⚖️ Product Comparison (${items.length}/3)</h3>
      <button id="cmpModalClose" class="btn btn-outline btn-sm" type="button">Close</button>
    </div>
    <div style="overflow-x:auto;" class="mt-12">
      <table style="width:100%;border-collapse:collapse;font-size:0.86rem;">
        <thead>
          <tr style="border-bottom:1px solid var(--border);text-align:left;">
            <th style="padding:8px;">Spec</th>
            ${items.map((p) => `<th style="padding:8px;">${escapeHtml(p.name)}</th>`).join("")}
          </tr>
        </thead>
        <tbody>
          <tr style="border-bottom:1px solid var(--border);">
            <td style="padding:8px;" class="muted">Category</td>
            ${items.map((p) => `<td style="padding:8px;">${escapeHtml(p.category || "Parts")}</td>`).join("")}
          </tr>
          <tr style="border-bottom:1px solid var(--border);">
            <td style="padding:8px;" class="muted">Price</td>
            ${items.map((p) => `<td style="padding:8px;" class="mono"><strong>${escapeHtml(formatCentavos(p.priceCentavos))}</strong></td>`).join("")}
          </tr>
          <tr style="border-bottom:1px solid var(--border);">
            <td style="padding:8px;" class="muted">Stock</td>
            ${items.map((p) => `<td style="padding:8px;">${escapeHtml(Number(p.stockCount) || 0)} ${escapeHtml(p.unitLabel || "pc")}</td>`).join("")}
          </tr>
          <tr style="border-bottom:1px solid var(--border);">
            <td style="padding:8px;" class="muted">Brand / Model</td>
            ${items.map((p) => `<td style="padding:8px;">${escapeHtml(p.brandModel || "WiFast Standard")}</td>`).join("")}
          </tr>
          <tr>
            <td style="padding:8px;" class="muted">Action</td>
            ${items.map((p) => `<td style="padding:8px;"><button class="btn btn-primary btn-sm" data-cmp-buy="${escapeHtml(p.id)}" type="button">View &amp; Buy</button></td>`).join("")}
          </tr>
        </tbody>
      </table>
    </div>
  `;
  dom.modalDialog.querySelector("#cmpModalClose")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelectorAll("[data-cmp-buy]").forEach((btn) => {
    btn.addEventListener("click", () => openProductDetailModal(btn.dataset.cmpBuy));
  });
}

function renderTechsTab() {
  const panel = document.getElementById("tab-techs");
  const q = state.techSearch.trim().toLowerCase();
  const list = state.technicians.filter((t) => {
    if (t.suspended) return false;
    if (state.techOnlineOnly && !t.isOnline) return false;
    if (q) {
      const hay = `${t.displayName || ""} ${t.cityArea || ""} ${t.serviceArea || ""} ${(t.specialties || []).join(" ")}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <input id="techSearchInput" type="search" style="max-width:420px;" value="${escapeHtml(state.techSearch)}" placeholder="Filter by name, city, or specialty..." />
        <label style="flex-direction:row;align-items:center;gap:8px;cursor:pointer;">
          <input id="techOnlineToggle" type="checkbox" style="width:auto;" ${state.techOnlineOnly ? "checked" : ""} />
          Active / Online Only
        </label>
      </div>
    </div>

    <div class="grid-2 mt-12">
      ${
        list.length === 0
          ? `<div class="card"><p class="muted">No approved technicians match your filter right now.</p></div>`
          : list
              .map((t) => {
                const rating = Number(t.ratingAvg || 0).toFixed(1);
                const hasPin = Number.isFinite(Number(t.latitude)) && Number.isFinite(Number(t.longitude)) && (Number(t.latitude) !== 0 || Number(t.longitude) !== 0);
                return `
                <div class="card">
                  <div class="card-header">
                    <div class="row-gap">
                      ${
                        t.photoBase64
                          ? `<img src="${escapeHtml(t.photoBase64)}" alt="${escapeHtml(t.displayName)}" class="product-img" style="width:56px;height:56px;border-radius:50%;" />`
                          : `<div class="product-img" style="width:56px;height:56px;border-radius:50%;display:grid;place-items:center;">👷</div>`
                      }
                      <div>
                        <strong>${escapeHtml(t.displayName || "WiFast Technician")}</strong>
                        <div class="small muted">⭐ ${escapeHtml(rating)} (${escapeHtml(t.ratingCount || 0)} reviews) • ${escapeHtml(t.completedJobsCount || 0)} jobs</div>
                      </div>
                    </div>
                    <span class="pill ${t.isOnline ? "pill-success" : "pill-warning"}">
                      ${t.isOnline ? "● Online" : "Offline"}
                    </span>
                  </div>
                  <div class="small muted mt-8">
                    📍 ${escapeHtml(t.cityArea || t.serviceArea || "Philippines")}
                    ${t.phone ? ` • 📞 ${escapeHtml(t.phone)}` : ""}
                  </div>
                  ${
                    Array.isArray(t.specialties) && t.specialties.length > 0
                      ? `<div class="chip-row mt-8">${t.specialties.map((s) => `<span class="pill pill-info">${escapeHtml(s)}</span>`).join("")}</div>`
                      : ""
                  }
                  ${t.bio ? `<p class="small muted mt-8">${escapeHtml(t.bio)}</p>` : ""}
                  <div class="row-gap mt-8">
                    ${
                      hasPin
                        ? `<button class="btn btn-outline btn-sm" data-tech-map="${escapeHtml(t.latitude)},${escapeHtml(t.longitude)}" type="button">Open GPS Pin</button>`
                        : ""
                    }
                    <button class="btn btn-primary btn-sm" data-book-area="${escapeHtml(t.cityArea || t.serviceArea || "")}" type="button">Book in ${escapeHtml(t.cityArea || t.serviceArea || "Area")}</button>
                  </div>
                </div>`;
              })
              .join("")
      }
    </div>
  `;

  panel.querySelector("#techSearchInput")?.addEventListener("input", (ev) => {
    state.techSearch = ev.target.value;
    renderTechsTab();
    const input = panel.querySelector("#techSearchInput");
    if (input) {
      input.focus();
      input.setSelectionRange(input.value.length, input.value.length);
    }
  });

  panel.querySelector("#techOnlineToggle")?.addEventListener("change", (ev) => {
    state.techOnlineOnly = ev.target.checked;
    renderTechsTab();
  });

  panel.querySelectorAll("[data-tech-map]").forEach((btn) => {
    btn.addEventListener("click", () => {
      openExternalUrl(`https://maps.google.com/?q=${encodeURIComponent(btn.dataset.techMap)}`);
    });
  });

  panel.querySelectorAll("[data-book-area]").forEach((btn) => {
    btn.addEventListener("click", () => {
      if (btn.dataset.bookArea) state.newReqDraft.cityArea = btn.dataset.bookArea;
      switchTab("new-request");
    });
  });
}

function renderAffiliateTab() {
  const panel = document.getElementById("tab-affiliate");
  const code = getEffectiveAffiliateCode();
  const profile = state.affiliateProfiles[0] || { clickCount: 0, signInCount: 0 };
  const referrals = [...state.affiliateReferrals].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const payouts = [...state.affiliatePayouts].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));

  const customApp = state.platformSettings?.appInviteBaseUrl || APP_INVITE_BASE_URL;
  const customProd = state.platformSettings?.productShareBaseUrl || PRODUCT_SHARE_BASE_URL;
  const appLink = buildAffiliateInviteLink({ code, targetType: "APP_DOWNLOAD", customAppBaseUrl: customApp, customProductBaseUrl: customProd });
  const repairLink = buildAffiliateInviteLink({ code, targetType: "REPAIR_JOB", customAppBaseUrl: customApp, customProductBaseUrl: customProd });
  const productLink = buildAffiliateInviteLink({ code, targetType: "PRODUCT_ORDER", customAppBaseUrl: customApp, customProductBaseUrl: customProd });

  const approvedUnpaid = referrals.filter((r) => r.status === "APPROVED");
  const readyCentavos = approvedUnpaid.reduce((sum, r) => sum + Number(r.commissionCentavos || 0), 0);
  const paidCentavos = referrals.filter((r) => r.status === "PAID").reduce((sum, r) => sum + Number(r.commissionCentavos || 0), 0);
  const totalSalesCentavos = referrals.reduce((sum, r) => sum + Number(r.transactionAmountCentavos || 0), 0);

  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div>
          <span class="muted small">Your Affiliate Partner ID</span>
          <div class="mono" style="font-size:1.6rem;font-weight:800;color:#6EE7B7;">${escapeHtml(code)}</div>
        </div>
        <button id="affCopyCodeBtn" class="btn btn-primary btn-sm" type="button">Copy Affiliate ID</button>
      </div>

      <div class="grid-3 mt-16">
        <div class="stat-card">
          <div class="stat-label">Link Clicks / Sign-Ins</div>
          <div class="stat-value">${escapeHtml(profile.clickCount || 0)} / ${escapeHtml(profile.signInCount || 0)}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">Referred Bookings &amp; Sales</div>
          <div class="stat-value">${escapeHtml(referrals.length)} (${escapeHtml(formatCentavos(totalSalesCentavos))})</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">Approved Ready / Paid</div>
          <div class="stat-value">${escapeHtml(formatCentavos(readyCentavos))} / ${escapeHtml(formatCentavos(paidCentavos))}</div>
        </div>
      </div>

      <div class="card-inset mt-16">
        <strong>Shareable Browser Links (₱50.00 commission per qualified booking/order)</strong>
        <div class="mt-8">
          <div class="row-between mt-8">
            <span class="small mono" style="word-break:break-all;">App Invite: <a href="${escapeHtml(appLink)}" target="_blank" rel="noopener noreferrer">${escapeHtml(appLink)}</a></span>
            <div class="row-gap">
              <button class="btn btn-outline btn-sm" data-copy-link="${escapeHtml(appLink)}" type="button">Copy</button>
              <button class="btn btn-outline btn-sm" data-open-link="${escapeHtml(appLink)}" type="button">Open</button>
            </div>
          </div>
          <div class="row-between mt-8">
            <span class="small mono" style="word-break:break-all;">Repair Invite: <a href="${escapeHtml(repairLink)}" target="_blank" rel="noopener noreferrer">${escapeHtml(repairLink)}</a></span>
            <div class="row-gap">
              <button class="btn btn-outline btn-sm" data-copy-link="${escapeHtml(repairLink)}" type="button">Copy</button>
              <button class="btn btn-outline btn-sm" data-open-link="${escapeHtml(repairLink)}" type="button">Open</button>
            </div>
          </div>
          <div class="row-between mt-8">
            <span class="small mono" style="word-break:break-all;">Product Shop: <a href="${escapeHtml(productLink)}" target="_blank" rel="noopener noreferrer">${escapeHtml(productLink)}</a></span>
            <div class="row-gap">
              <button class="btn btn-outline btn-sm" data-copy-link="${escapeHtml(productLink)}" type="button">Copy</button>
              <button class="btn btn-outline btn-sm" data-open-link="${escapeHtml(productLink)}" type="button">Open</button>
            </div>
          </div>
        </div>
      </div>
    </div>

    ${
      !state.userProfile?.referredByUid
        ? `
      <form id="affRedeemForm" class="card mt-12">
        <strong>Redeem a Referrer's Affiliate ID</strong>
        <div class="row-gap mt-8">
          <input id="affRedeemInput" type="text" style="max-width:340px;" placeholder="Enter Affiliate ID or invite URL" />
          <button class="btn btn-emerald btn-sm" type="submit">Redeem Code</button>
        </div>
      </form>`
        : `<div class="card mt-12"><span class="pill pill-success">Referred by: ${escapeHtml(state.userProfile.referredByCode)}</span></div>`
    }

    <div class="card mt-12">
      <div class="row-between">
        <strong>Request Commission Payout (${escapeHtml(formatCentavos(readyCentavos))} available)</strong>
      </div>
      <form id="affPayoutForm" class="form-grid mt-8">
        <label>
          Payout Method
          <select id="affPayoutMethod">
            <option value="GCash">GCash</option>
            <option value="Bank Transfer">Bank Transfer</option>
          </select>
        </label>
        <label>
          Account Number / Name
          <input id="affPayoutAccount" type="text" placeholder="0917 123 4567 — Juan Dela Cruz" required />
        </label>
        <div style="display:flex;align-items:flex-end;">
          <button id="affPayoutBtn" class="btn btn-emerald" type="submit" ${readyCentavos <= 0 ? "disabled" : ""}>Request Payout</button>
        </div>
      </form>
    </div>

    <div class="grid-2 mt-12">
      <div class="card">
        <strong>Recent Referrals (${referrals.length})</strong>
        <div class="mt-8">
          ${
            referrals.length === 0
              ? `<p class="muted small">No referrals recorded yet.</p>`
              : referrals
                  .slice(0, 15)
                  .map(
                    (r) => `
                <div class="row-between mt-8" style="border-bottom:1px solid var(--border);padding-bottom:6px;">
                  <div class="small">
                    <strong>${escapeHtml(r.referredName || "User")}</strong> • ${escapeHtml(r.referralType)}
                    <div class="muted">${escapeHtml(r.relatedCode || "")}</div>
                  </div>
                  <div style="text-align:right;">
                    <div class="mono">${escapeHtml(formatCentavos(r.commissionCentavos))}</div>
                    <span class="pill ${statusPillClass(r.status)}">${escapeHtml(r.status)}</span>
                  </div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>

      <div class="card">
        <strong>Payout Requests (${payouts.length})</strong>
        <div class="mt-8">
          ${
            payouts.length === 0
              ? `<p class="muted small">No payout requests submitted yet.</p>`
              : payouts
                  .slice(0, 15)
                  .map(
                    (p) => `
                <div class="row-between mt-8" style="border-bottom:1px solid var(--border);padding-bottom:6px;">
                  <div class="small">
                    <strong>${escapeHtml(p.method)}</strong> • ${escapeHtml(p.accountDetails)}
                    <div class="muted">${escapeHtml(formatDateTime(p.createdAt))}</div>
                  </div>
                  <div style="text-align:right;">
                    <div class="mono">${escapeHtml(formatCentavos(p.amountCentavos))}</div>
                    <span class="pill ${statusPillClass(p.status)}">${escapeHtml(p.status)}</span>
                  </div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>
    </div>
  `;

  panel.querySelector("#affCopyCodeBtn")?.addEventListener("click", () => copyText(code, `Copied Affiliate ID ${code}`));

  panel.querySelectorAll("[data-copy-link]").forEach((btn) => {
    btn.addEventListener("click", () => copyText(btn.dataset.copyLink, "Invite link copied!"));
  });

  panel.querySelectorAll("[data-open-link]").forEach((btn) => {
    btn.addEventListener("click", () => openExternalUrl(btn.dataset.openLink));
  });

  panel.querySelector("#affRedeemForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const val = panel.querySelector("#affRedeemInput").value;
    try {
      await redeemAppDownloadReferral(
        val,
        state.userProfile,
        state.platformSettings?.affiliateAppBonusCentavos ?? 5000
      );
      showToast("Referrer Affiliate ID redeemed!");
    } catch (err) {
      showToast(err.message, true);
    }
  });

  panel.querySelector("#affPayoutForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#affPayoutBtn");
    btn.disabled = true;
    try {
      await requestAffiliatePayout({
        affiliateCode: code,
        userProfile: state.userProfile,
        referrals: state.affiliateReferrals,
        method: panel.querySelector("#affPayoutMethod").value,
        accountDetails: panel.querySelector("#affPayoutAccount").value
      });
      showToast("Payout request sent to WiFast Managers!");
    } catch (err) {
      showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function renderAlertsTab() {
  const panel = document.getElementById("tab-alerts");
  const sortedAlerts = [...getScopedNotifications()].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const kbArticles = searchKnowledgeBase(state.faqSearch, state.faqCategory);
  const notifPerm = getNotificationPermission();
  const faqCategories = [
    { key: "ALL", label: "All Topics" },
    { key: "PisoWiFi", label: "PisoWiFi" },
    { key: "Hardware", label: "Hardware" },
    { key: "Billing", label: "Billing" }
  ];

  panel.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <div class="row-between">
          <h3>🔔 Live Notifications (${sortedAlerts.length})</h3>
          <div class="row-gap">
            ${
              sortedAlerts.length > 0
                ? `<button id="custClearAllAlertsBtn" class="btn btn-outline btn-sm" type="button">🗑️ Clear All</button>`
                : ""
            }
            ${
              notifPerm !== "granted" && notifPerm !== "unsupported"
                ? `<button id="custAlertsPermBtn" class="btn btn-outline btn-sm" type="button">🔔 Enable Browser Alerts</button>`
                : notifPerm === "granted"
                ? `<span class="pill pill-success">🔔 Browser Alerts Active</span>`
                : ""
            }
          </div>
        </div>
        <div class="mt-8">
          ${
            sortedAlerts.length === 0
              ? `<p class="muted small">No notifications yet. Arrival, quotation, coming-soon, and order updates appear here live.</p>`
              : sortedAlerts
                  .slice(0, 30)
                  .map(
                    (n) => `
                <div class="card-inset" style="border-left: 3px solid ${n.type === "COMING_SOON" ? "#f59e0b" : n.read ? "var(--border)" : "var(--primary)"};">
                  <div class="row-between">
                    <strong>${escapeHtml(n.title)}</strong>
                    <div class="row-gap">
                      ${
                        !n.read
                          ? `<button class="btn btn-outline btn-sm" data-mark-read="${escapeHtml(n.id)}" type="button">Mark Read</button>`
                          : `<span class="muted small">Read</span>`
                      }
                      <button class="btn btn-ghost btn-sm" data-del-notif="${escapeHtml(n.id)}" type="button" title="Delete notification">✕</button>
                    </div>
                  </div>
                  <p class="small muted mt-8">${escapeHtml(n.body)}</p>
                  <div class="row-between small muted">
                    <span>${escapeHtml(formatDateTime(n.createdAt))}</span>
                    ${
                      n.relatedJobId
                        ? `<button class="btn btn-ghost btn-sm" data-alert-job="${escapeHtml(n.relatedJobId)}" type="button">Open Job →</button>`
                        : ""
                    }
                  </div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>

      <div class="card">
        <h3>📘 Tech Knowledge Base &amp; FAQ Filter</h3>
        <form id="kbSearchForm" class="row-gap mt-8">
          <input id="faqSearchInput" type="search" value="${escapeHtml(state.faqSearch)}" placeholder="Search PisoWiFi, Hardware, Billing..." style="flex:1;" />
          <button id="kbSearchBtn" class="btn btn-primary btn-sm" type="submit">Search</button>
        </form>

        <div class="chip-row mt-8">
          ${faqCategories
            .map(
              (c) => `<button class="chip ${state.faqCategory === c.key ? "active" : ""}" data-faq-cat="${escapeHtml(c.key)}" type="button">${escapeHtml(c.label)}</button>`
            )
            .join("")}
        </div>

        <div class="mt-8">
          <div class="small muted">Recent Searches (Last 5):</div>
          <div class="chip-row mt-8">
            ${
              state.recentKbSearches.length === 0
                ? `<span class="small muted">No recent searches yet.</span>`
                : state.recentKbSearches
                    .map(
                      (term) =>
                        `<button class="recent-chip-btn" data-recent-kb="${escapeHtml(term)}" type="button">🕒 ${escapeHtml(term)}</button>`
                    )
                    .join("")
            }
          </div>
        </div>

        <div class="mt-12">
          ${
            kbArticles.length === 0
              ? `<div class="card-inset muted small">No matching Knowledge Base articles found for "${escapeHtml(state.faqSearch)}" in ${escapeHtml(state.faqCategory)}.</div>`
              : kbArticles
                  .map(
                    (art) => `
                  <div class="card-inset">
                    <div class="row-gap">
                      <span class="pill pill-info">${escapeHtml(art.topic)}</span>
                      <span class="pill pill-neutral">${escapeHtml(classifyFaqCategory(art))}</span>
                    </div>
                    <div class="mt-8"><strong>${escapeHtml(art.title)}</strong></div>
                    <p class="small muted mt-8">${escapeHtml(art.summary)}</p>
                    ${
                      Array.isArray(art.steps) && art.steps.length > 0
                        ? `<ul class="small muted" style="margin:6px 0 6px 18px;padding:0;">
                            ${art.steps.map((st) => `<li>${escapeHtml(st)}</li>`).join("")}
                          </ul>`
                        : ""
                    }
                    <button class="btn btn-outline btn-sm mt-8" data-kb-book="${escapeHtml(art.topic)}" type="button">Book Related Repair →</button>
                  </div>`
                  )
                  .join("")
          }
        </div>
      </div>
    </div>
  `;

  panel.querySelector("#custAlertsPermBtn")?.addEventListener("click", () => {
    requestBrowserNotificationPermission();
  });

  panel.querySelector("#custClearAllAlertsBtn")?.addEventListener("click", async () => {
    try {
      await clearAllNotifications(state.notifications);
      showToast("All notifications cleared.");
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Clear Alerts"), true);
    }
  });

  panel.querySelectorAll("[data-del-notif]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      try {
        await deleteNotification(btn.dataset.delNotif);
      } catch (err) {
        showToast(formatActionableErrorWithNextStep(err, "Delete Notification"), true);
      }
    });
  });

  panel.querySelectorAll("[data-mark-read]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      try {
        await markNotificationRead(btn.dataset.markRead);
      } catch (err) {
        showToast(err.message, true);
      }
    });
  });

  panel.querySelectorAll("[data-alert-job]").forEach((btn) => {
    btn.addEventListener("click", () => openJobModal(btn.dataset.alertJob));
  });

  panel.querySelectorAll("[data-faq-cat]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.faqCategory = btn.dataset.faqCat || "ALL";
      renderAlertsTab();
    });
  });

  const recordKbTopic = (term) => {
    const clean = String(term || "").trim();
    if (!clean) return;
    state.recentKbSearches = addRecentKbSearch(state.recentKbSearches, clean, 5);
    persistRecentKbSearches(state.recentKbSearches);
  };

  panel.querySelector("#kbSearchForm")?.addEventListener("submit", (ev) => {
    ev.preventDefault();
    const val = panel.querySelector("#faqSearchInput")?.value || "";
    state.faqSearch = val;
    recordKbTopic(val);
    renderAlertsTab();
  });

  panel.querySelector("#faqSearchInput")?.addEventListener("input", (ev) => {
    state.faqSearch = ev.target.value;
    renderAlertsTab();
    const input = panel.querySelector("#faqSearchInput");
    if (input) {
      input.focus();
      input.setSelectionRange(input.value.length, input.value.length);
    }
  });

  panel.querySelectorAll("[data-recent-kb]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.faqSearch = btn.dataset.recentKb || "";
      recordKbTopic(state.faqSearch);
      renderAlertsTab();
    });
  });

  panel.querySelectorAll("[data-kb-book]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const topic = btn.dataset.kbBook || "";
      const matched = REPAIR_CATEGORIES.find((c) => topic.toLowerCase().includes(c.split(" ")[0].toLowerCase()));
      if (matched) state.newReqDraft.category = matched;
      switchTab("new-request");
    });
  });
}

function renderProfileTab() {
  const panel = document.getElementById("tab-profile");
  const u = state.userProfile || {};
  const uid = state.currentUser?.uid || "";
  const accountNo = u.accountNumber || (uid ? generateAccountNumberForUid(uid) : "WFA-PENDING");
  const notifPerm = getNotificationPermission();

  const effectiveTheme = resolveEffectiveTheme(state.themePref);
  const sysTheme = getSystemPreferredTheme();

  panel.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <div class="row-gap">
          ${renderAvatarBadge({ ...u, displayName: u.displayName || state.currentUser?.displayName || "WiFast User" }, 56)}
          <div>
            <h3 style="margin:0;">Cloud Sync Status &amp; Web App</h3>
            <div class="row-gap mt-8">
              <span class="pill pill-info mono">${escapeHtml(accountNo)}</span>
              <span class="pill pill-success">${escapeHtml(state.workspaceMode || u.role || "CUSTOMER")}</span>
            </div>
          </div>
        </div>
        <div class="card-inset mt-12">
          <div class="row-between">
            <div>
              <strong>🎨 Appearance &amp; System Theme</strong>
              <div class="small muted">Detected OS theme: ${escapeHtml(sysTheme)} • Active: ${escapeHtml(effectiveTheme)}</div>
            </div>
          </div>
          <div class="chip-row mt-8">
            <button class="chip ${state.themePref === "auto" ? "active" : ""}" data-theme-pref="auto" type="button">🖥️ Auto (${escapeHtml(sysTheme)})</button>
            <button class="chip ${state.themePref === "dark" ? "active" : ""}" data-theme-pref="dark" type="button">🌙 Dark</button>
            <button class="chip ${state.themePref === "light" ? "active" : ""}" data-theme-pref="light" type="button">☀️ Light</button>
          </div>
        </div>
        <div class="mt-12 small">
          <div class="mt-8"><span class="muted">Account Number:</span> <strong class="mono">${escapeHtml(accountNo)}</strong></div>
          <div class="mt-8"><span class="muted">Google Account:</span> <strong>${escapeHtml(u.email || state.currentUser?.email || "")}</strong></div>
        </div>
        <div class="row-gap mt-16">
          ${
            notifPerm !== "granted" && notifPerm !== "unsupported"
              ? `<button id="profileNotifPermBtn" class="btn btn-outline btn-sm" type="button">🔔 Enable Browser Alerts</button>`
              : notifPerm === "granted"
              ? `<span class="pill pill-success">🔔 Browser Alerts Active</span>`
              : ""
          }
          <button id="profileDownloadAndroidBtn" class="btn btn-emerald btn-sm" type="button">🤖 Download Android App</button>
          <button id="profileInstallPwaBtn" class="btn btn-primary btn-sm" type="button">📲 Install Web App</button>
        </div>
        <div class="banner mt-12">Running on WiFast Web: install to your desktop or home screen from your browser's address bar menu for one-click access with full Firebase cloud sync.</div>
      </div>

      <form id="profileUpdateForm" class="card">
        <h3>Edit Profile Information</h3>
        <div class="row-between card-inset mt-12">
          <div>
            <strong>Profile Photo</strong>
            <div class="muted small">Synced as compressed avatar across Web &amp; Android.</div>
          </div>
          <label class="btn btn-outline btn-sm" style="cursor:pointer;">
            Upload Photo
            <input id="profPhotoInput" type="file" accept="image/*" class="hidden" />
          </label>
        </div>
        <label class="mt-12">
          Display Name *
          <input id="profName" type="text" value="${escapeHtml(u.displayName || state.currentUser?.displayName || "")}" required />
        </label>
        <label class="mt-12">
          Contact Email
          <input id="profEmail" type="email" value="${escapeHtml(u.email || state.currentUser?.email || "")}" placeholder="you@example.com" />
        </label>
        <label class="mt-12">
          Mobile Number
          <input id="profPhone" type="tel" value="${escapeHtml(u.phone || "")}" placeholder="0917 123 4567" />
        </label>
        <label class="mt-12">
          City / Municipality
          <input id="profCity" type="text" value="${escapeHtml(u.city || "")}" placeholder="Quezon City" />
        </label>
        <label class="mt-12">
          Complete Address
          <input id="profAddress" type="text" value="${escapeHtml(u.address || "")}" placeholder="House #, Street, Barangay" />
        </label>
        <button id="profSaveBtn" class="btn btn-primary mt-16" type="submit">Save &amp; Sync Profile</button>
      </form>
    </div>
  `;

  panel.querySelectorAll("[data-theme-pref]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const nextPref = btn.dataset.themePref || "auto";
      const eff = applyThemePreference(nextPref, true);
      showToast(`Theme set to ${nextPref.toUpperCase()} (${eff})`);
      renderProfileTab();
    });
  });

  panel.querySelector("#profileNotifPermBtn")?.addEventListener("click", () => {
    requestBrowserNotificationPermission();
  });
  panel.querySelector("#profileDownloadAndroidBtn")?.addEventListener("click", () => {
    openAndroidDownloadModal();
  });
  panel.querySelector("#profileInstallPwaBtn")?.addEventListener("click", () => {
    triggerPwaInstall();
  });

  panel.querySelector("#profPhotoInput")?.addEventListener("change", async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    try {
      const encoded = await compressImageFileToBase64(file);
      await updateOwnUserProfile(uid, {
        displayName: panel.querySelector("#profName")?.value || u.displayName || "WiFast User",
        phone: panel.querySelector("#profPhone")?.value ?? u.phone ?? "",
        city: panel.querySelector("#profCity")?.value ?? u.city ?? "",
        address: panel.querySelector("#profAddress")?.value ?? u.address ?? "",
        email: panel.querySelector("#profEmail")?.value ?? u.email ?? "",
        photoBase64: encoded
      });
      showToast("Profile avatar updated!");
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Upload Photo"), true);
    }
  });

  panel.querySelector("#profileUpdateForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#profSaveBtn");
    btn.disabled = true;
    try {
      await updateOwnUserProfile(uid, {
        displayName: panel.querySelector("#profName").value,
        email: panel.querySelector("#profEmail").value,
        phone: panel.querySelector("#profPhone").value,
        city: panel.querySelector("#profCity").value,
        address: panel.querySelector("#profAddress").value
      });
      showToast("Profile updated across Web & Android!");
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Profile Update"), true);
    } finally {
      btn.disabled = false;
    }
  });
}

function buildWorkspaceContext() {
  return {
    state,
    t,
    langPref: state.langPref,
    showToast,
    openExternalUrl,
    copyText,
    compressImageFileToBase64,
    getTechnicianById,
    getAvailableCategories,
    getEffectiveAffiliateCode,
    getActorName,
    getActorRole,
    switchTab,
    renderActiveTab,
    openJobModal,
    canInstallPwa,
    triggerPwaInstall,
    getNotificationPermission,
    requestBrowserNotificationPermission,
    testNotificationBeep: (overrideSettings) => playConfiguredNotificationBeep(overrideSettings, true)
  };
}

let deferredTabRender = false;
let deferredBlurBound = false;

function isUserTypingInActivePanel() {
  const el = document.activeElement;
  if (!el || !el.tagName) return false;
  const tag = el.tagName.toUpperCase();
  if (tag !== "INPUT" && tag !== "TEXTAREA" && tag !== "SELECT") return false;
  if (el.type === "checkbox" || el.type === "radio" || el.type === "search") return false;
  if (dom.modalBackdrop && !dom.modalBackdrop.classList.contains("hidden")) return false;
  const activePanel =
    state.workspaceMode === "CUSTOMER"
      ? document.getElementById(`tab-${state.activeTab}`)
      : dom.dynamicTabPanel;
  return Boolean(activePanel && activePanel.contains(el));
}

function renderActiveTab(forceImmediate = false) {
  updateSidebarAndBadges();
  renderLiveBanners();

  if (!forceImmediate && isUserTypingInActivePanel()) {
    deferredTabRender = true;
    if (!deferredBlurBound && document.activeElement) {
      deferredBlurBound = true;
      document.activeElement.addEventListener(
        "blur",
        () => {
          deferredBlurBound = false;
          if (deferredTabRender) {
            deferredTabRender = false;
            renderActiveTab(true);
          }
        },
        { once: true }
      );
    }
    return;
  }
  deferredTabRender = false;

  if (state.workspaceMode === "TECHNICIAN") {
    renderTechnicianTab(dom.dynamicTabPanel, state.activeTab, buildWorkspaceContext());
    return;
  }
  if (state.workspaceMode === "MANAGER") {
    renderManagerTab(dom.dynamicTabPanel, state.activeTab, buildWorkspaceContext());
    return;
  }
  if (state.workspaceMode === "PARTNER_MANAGER") {
    renderPartnerManagerTab(dom.dynamicTabPanel, state.activeTab, buildWorkspaceContext());
    return;
  }
  if (state.workspaceMode === "PARTNER_COLLECTOR") {
    renderPartnerCollectorTab(dom.dynamicTabPanel, state.activeTab, buildWorkspaceContext());
    return;
  }
  if (state.workspaceMode === "ADMIN") {
    renderAdminTab(dom.dynamicTabPanel, state.activeTab, buildWorkspaceContext());
    return;
  }

  switch (state.activeTab) {
    case "repairs":
      renderRepairsTab();
      break;
    case "new-request":
      renderNewRequestTab();
      break;
    case "estimator":
      renderEstimatorTab();
      break;
    case "shop":
      renderShopTab();
      break;
    case "techs":
      renderTechsTab();
      break;
    case "affiliate":
      renderAffiliateTab();
      break;
    case "pisowifi-partner":
      renderPisoWifiPartnerCustomerTab();
      break;
    case "alerts":
      renderAlertsTab();
      break;
    case "profile":
      renderProfileTab();
      break;
    default:
      renderRepairsTab();
  }
}

function closeModal() {
  if (state.modalUnsub) {
    state.modalUnsub();
    state.modalUnsub = null;
  }
  state.activeJobModalId = null;
  state.activeOrderProductId = null;
  dom.modalBackdrop.classList.add("hidden");
  dom.modalDialog.innerHTML = "";
}

function findJobInAllLists(jobId) {
  return (
    state.allJobs.find((j) => j.id === jobId) ||
    state.techAssignedJobs.find((j) => j.id === jobId) ||
    state.openJobs.find((j) => j.id === jobId) ||
    state.jobs.find((j) => j.id === jobId) ||
    null
  );
}

function openJobModal(jobId) {
  closeModal();
  const cached = findJobInAllLists(jobId);
  state.activeJobModalId = jobId;
  state.modalData = {
    job: cached,
    contact: null,
    quotations: [],
    messages: [],
    photos: []
  };
  dom.modalBackdrop.classList.remove("hidden");
  renderJobModal();

  if (state.currentUser?.uid) {
    state.modalUnsub = subscribeJobDetails(jobId, state.currentUser.uid, {
      onJob: (job) => {
        state.modalData.job = job;
        renderJobModal();
      },
      onContact: (contact) => {
        state.modalData.contact = contact;
        renderJobModal();
      },
      onQuotations: (quotations) => {
        state.modalData.quotations = quotations;
        renderJobModal();
      },
      onMessages: (messages) => {
        state.modalData.messages = messages;
        renderJobModal();
      },
      onPhotos: (photos) => {
        state.modalData.photos = photos;
        renderJobModal();
      },
      onError: (err) => {
        showToast(err?.message || "Sync warning on job details.", true);
      }
    });
  }
}

function renderJobModal() {
  if (!state.activeJobModalId) return;
  const job = state.modalData.job;
  if (!job) {
    dom.modalDialog.innerHTML = `
      <div class="row-between">
        <h3>Loading Job Order...</h3>
        <button id="modalCloseBtn" class="btn btn-outline btn-sm" type="button">Close</button>
      </div>`;
    dom.modalDialog.querySelector("#modalCloseBtn")?.addEventListener("click", closeModal);
    return;
  }

  const uid = state.currentUser?.uid;
  const tech = getTechnicianById(job.technicianId);
  const quotations = [...state.modalData.quotations].sort((a, b) => (b.version || 0) - (a.version || 0));
  const photos = [...state.modalData.photos].sort((a, b) => toSortMillis(a.createdAt) - toSortMillis(b.createdAt));

  const trackIdx = TRACKING_MILESTONES.findIndex((m) => m.key === (job.fieldTrackingStatus || "NONE"));
  const hasPin =
    Number.isFinite(Number(job.customerLatitude)) &&
    Number.isFinite(Number(job.customerLongitude)) &&
    (Number(job.customerLatitude) !== 0 || Number(job.customerLongitude) !== 0);

  const quotedTotal = Number(job.quotedTotalCentavos || 0);
  const paidAmount = Number(job.paidAmountCentavos || 0);
  const balanceCentavos = Math.max(0, quotedTotal - paidAmount);
  const payMethods = state.platformSettings?.paymentMethods || ["Cash", "GCash", "Bank Transfer"];

  const isAssignedTech = job.technicianId === uid && ["TECHNICIAN", "MANAGER", "ADMIN"].includes(state.workspaceMode);
  const isStaffWorkspace =
    (state.roleAuth.isManager || state.roleAuth.isAdmin) && ["MANAGER", "ADMIN"].includes(state.workspaceMode);
  const approvedTechs = sortTechniciansOnlineFirst(state.allTechnicians.filter((t) => t.approvalStatus === "APPROVED"));
  const defaultLaborPesos = (Number(state.platformSettings?.defaultLaborCentavos ?? 70000) / 100).toFixed(2);
  const contactPhone = state.modalData.contact?.contactPhone || "";
  const canEditSchedule = (isAssignedTech || isStaffWorkspace) && !HISTORY_JOB_STATUSES.has(job.status);

  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <div>
        <div class="row-gap">
          <strong class="mono" style="font-size:1.15rem;">${escapeHtml(job.jobCode)}</strong>
          <span class="pill ${statusPillClass(job.status)}">${escapeHtml(JOB_STATUS_LABELS[job.status] || job.status)}</span>
        </div>
        <div class="mt-8"><strong>${escapeHtml(job.category)}</strong> — ${escapeHtml(job.deviceModel)}</div>
      </div>
      <button id="modalCloseBtn" class="btn btn-outline btn-sm" type="button">Close</button>
    </div>

    ${renderRepairProgressBadgeSystem(job)}

    <div class="milestone-strip mt-12">
      ${TRACKING_MILESTONES.map((m, idx) => {
        const cls = idx < trackIdx ? "done" : idx === trackIdx ? "current" : "";
        return `<span class="milestone-step ${cls}">${escapeHtml(m.label)}</span>`;
      }).join("")}
    </div>

    <div class="card-inset">
      <p>${escapeHtml(job.problemDescription)}</p>
      <div class="small muted">
        👤 Customer: <strong>${escapeHtml(job.customerName || "Customer")}</strong> •
        📍 ${escapeHtml(state.modalData.contact?.fullAddress || job.cityArea)} (${escapeHtml(job.cityArea)})
        ${contactPhone ? ` • 📞 ${escapeHtml(contactPhone)}` : ""}
        • Schedule: ${escapeHtml(job.preferredSchedule || "Flexible")}
      </div>
      <div class="row-gap mt-8">
        ${
          hasPin
            ? `<button id="modalMapBtn" class="btn btn-outline btn-sm" type="button">📍 Open Pin in Google Maps</button>`
            : ""
        }
        ${
          contactPhone && (isAssignedTech || isStaffWorkspace)
            ? `<a class="btn btn-outline btn-sm" href="tel:${escapeHtml(contactPhone)}">📞 Call Customer</a>
               <a class="btn btn-outline btn-sm" href="sms:${escapeHtml(contactPhone)}">💬 Text Customer</a>`
            : ""
        }
      </div>
      ${
        job.technicianName
          ? `<div class="mt-8 small">👷 Assigned Technician: <strong>${escapeHtml(job.technicianName)}</strong> ${tech?.phone ? `(${escapeHtml(tech.phone)})` : ""}</div>`
          : ""
      }
      ${job.latestNotes ? `<div class="mt-8 small muted">📝 ${escapeHtml(job.latestNotes)}</div>` : ""}
    </div>

    <!-- Schedule, Reschedule & Delay Remarks -->
    <div class="card-inset">
      <div class="row-between">
        <h4>📅 Schedule, Reschedule &amp; Delay Remarks</h4>
        <span class="pill ${statusPillClass(job.scheduleStatus || "ON_SCHEDULE")}">${escapeHtml(String(job.scheduleStatus || "ON_SCHEDULE").replace(/_/g, " "))}</span>
      </div>
      <div class="small muted mt-8">
        Preferred Slot: <strong>${escapeHtml(job.preferredSchedule || "Flexible")}</strong>
        ${job.rescheduledByCustomer ? ` • <span style="color:#FCD34D;">Customer requested reschedule</span>` : ""}
      </div>
      ${job.scheduleRemarks ? `<div class="small mt-8">🗒️ Delay / Schedule Remarks: <strong>${escapeHtml(job.scheduleRemarks)}</strong></div>` : ""}
      ${
        canEditSchedule
          ? `
        <form id="mScheduleForm" class="mt-12">
          <div class="form-grid">
            <label>
              Schedule Status
              <select id="mSchedStatus">
                <option value="ON_SCHEDULE" ${(job.scheduleStatus || "ON_SCHEDULE") === "ON_SCHEDULE" ? "selected" : ""}>On Schedule</option>
                <option value="RESCHEDULED" ${job.scheduleStatus === "RESCHEDULED" ? "selected" : ""}>Rescheduled</option>
                <option value="DELAYED" ${job.scheduleStatus === "DELAYED" ? "selected" : ""}>Delayed</option>
              </select>
            </label>
            <label>
              Preferred Schedule Slot
              <input id="mSchedSlot" type="text" value="${escapeHtml(job.preferredSchedule || "")}" placeholder="e.g., Tomorrow 2:00 PM" />
            </label>
          </div>
          <label class="mt-8" style="flex-direction:row;align-items:center;gap:8px;">
            <input id="mSchedCustResched" type="checkbox" ${job.rescheduledByCustomer ? "checked" : ""} style="width:auto;" />
            <span>Customer requested reschedule</span>
          </label>
          <label class="mt-8">
            Delay / Reschedule Remarks
            <textarea id="mSchedRemarks" rows="2" placeholder="Explain any delay, parts lead time, or new schedule...">${escapeHtml(job.scheduleRemarks || "")}</textarea>
          </label>
          ${
            !isStaffWorkspace && isAssignedTech
              ? `<div id="mSchedOpenNotice" class="small mt-8" style="color:#FCD34D;">Note: Marking this job order as Rescheduled or Delayed automatically returns it to the Open Jobs Board so another available technician can claim it.</div>`
              : ""
          }
          <button id="mSchedSaveBtn" class="btn btn-primary btn-sm mt-8" type="submit">Save Schedule / Delay Remarks</button>
        </form>`
          : ""
      }
    </div>

    ${
      isStaffWorkspace
        ? `
      <div class="card-inset">
        <h4>🛡️ Manager / Admin Dispatch Controls</h4>
        <div class="row-gap mt-8">
          ${state.roleAuth?.isAdmin && canAdminApproveJob(job) ? `<button id="mJobApproveReqBtn" class="btn btn-emerald btn-sm" type="button">✓ Approve Job Request</button>` : ""}
          ${job.status === "PENDING" ? `<button id="mJobPublishBtn" class="btn btn-emerald btn-sm" type="button">Open for Technicians</button>` : ""}
          ${
            job.requestedTechnicianId && job.managerApprovalStatus === "PENDING"
              ? `<button id="mJobApproveClaimBtn" class="btn btn-emerald btn-sm" type="button">Approve Claim (${escapeHtml(job.requestedTechnicianName)})</button>
                 <button id="mJobDeclineClaimBtn" class="btn btn-danger btn-sm" type="button">Decline Claim</button>`
              : ""
          }
          <select id="mJobAssignSel" style="max-width:240px;">
            <option value="">Assign Technician...</option>
            ${approvedTechs
              .map(
                (t) => `<option value="${escapeHtml(t.techId || t.id)}" ${job.technicianId === (t.techId || t.id) ? "selected" : ""}>${t.isOnline ? "🟢 Online" : "⚪ Offline"} — ${escapeHtml(t.displayName)}</option>`
              )
              .join("")}
          </select>
          <button id="mJobAssignBtn" class="btn btn-primary btn-sm" type="button">Assign</button>
          ${!HISTORY_JOB_STATUSES.has(job.status) ? `<button id="mJobCompleteBtn" class="btn btn-emerald btn-sm" type="button">✓ Mark Completed</button>` : ""}
          <button id="mJobDeleteBtn" class="btn btn-danger btn-sm" type="button">Delete Job</button>
        </div>
      </div>`
        : ""
    }

    ${
      isAssignedTech && (!HISTORY_JOB_STATUSES.has(job.status) || canTechnicianMarkCompleted(job))
        ? `
      <div class="card-inset">
        <h4>👷 Technician Field &amp; Repair Controls</h4>
        ${
          hasCustomerRecordedPayment(job)
            ? `<div class="pill pill-emerald mt-8">💳 Customer recorded ${escapeHtml(job.paymentStatus)} payment (${escapeHtml(formatCentavos(job.paidAmountCentavos || 0))}) — ready to mark Completed</div>`
            : ""
        }
        <div class="row-gap mt-8">
          <button class="btn btn-outline btn-sm" data-m-track="ON_THE_WAY" type="button">🚚 On the Way</button>
          <button class="btn btn-outline btn-sm" data-m-track="NEAR_LOCATION" type="button">📍 Near Location</button>
          <button class="btn btn-outline btn-sm" data-m-track="ARRIVED" type="button">🏁 Arrived</button>
          ${job.status === "ACCEPTED" ? `<button class="btn btn-emerald btn-sm" data-m-status="INSPECTION" type="button">Start Inspection</button>` : ""}
          ${["INSPECTION", "APPROVED", "QUOTATION_SUBMITTED", "AWAITING_PARTS"].includes(job.status) ? `<button class="btn btn-emerald btn-sm" data-m-status="IN_PROGRESS" type="button">Start Repair</button>` : ""}
          ${canTechnicianMarkCompleted(job) ? `<button class="btn btn-primary btn-sm" data-m-status="COMPLETED" type="button">✓ Mark Completed</button>` : ""}
        </div>

        <form id="mSubmitQuoteForm" class="card mt-12">
          <strong>Submit New Quotation</strong>
          <div class="form-grid mt-8">
            <label>Labor (₱) <input id="mqLabor" type="number" step="0.01" min="0" value="${escapeHtml(quotedTotal > 0 ? (Number(job.quotedLaborCentavos || 0) / 100).toFixed(2) : defaultLaborPesos)}" required /></label>
            <label>Parts (₱) <input id="mqParts" type="number" step="0.01" min="0" value="${escapeHtml((Number(job.quotedPartsCentavos || 0) / 100).toFixed(2))}" /></label>
            <label>Travel (₱) <input id="mqTravel" type="number" step="0.01" min="0" value="${escapeHtml((Number(job.quotedTravelCentavos || 0) / 100).toFixed(2))}" /></label>
            <label>Other (₱) <input id="mqOther" type="number" step="0.01" min="0" value="${escapeHtml((Number(job.quotedOtherCentavos || 0) / 100).toFixed(2))}" /></label>
            <label>Discount (₱) <input id="mqDisc" type="number" step="0.01" min="0" value="0" /></label>
            <label>Est. Completion * <input id="mqEst" type="text" value="Same day (2-3 hrs)" required /></label>
          </div>
          <label class="mt-8">Notes / Discount Reason <input id="mqNotes" type="text" placeholder="Scope of work or discount reason..." /></label>
          <button id="mqSubmitBtn" class="btn btn-primary btn-sm mt-8" type="submit">Send Quotation to Customer</button>
        </form>

        <form id="mEditInvoiceForm" class="card mt-12">
          <strong>Edit Customer Invoice / Add Extra Replacement Parts</strong>
          <div class="form-grid mt-8">
            <label>Labor (₱) <input id="miLabor" type="number" step="0.01" min="0" value="${escapeHtml((Number(job.quotedLaborCentavos || 70000) / 100).toFixed(2))}" /></label>
            <label>Base Parts (₱) <input id="miParts" type="number" step="0.01" min="0" value="${escapeHtml((Number(job.quotedPartsCentavos || 0) / 100).toFixed(2))}" /></label>
            <label>Extra Parts (₱) <input id="miExtraParts" type="number" step="0.01" min="0" value="${escapeHtml((Number(job.extraPartsCentavos || 0) / 100).toFixed(2))}" /></label>
            <label>Travel (₱) <input id="miTravel" type="number" step="0.01" min="0" value="${escapeHtml((Number(job.quotedTravelCentavos || 0) / 100).toFixed(2))}" /></label>
            <label>Discount (₱) <input id="miDisc" type="number" step="0.01" min="0" value="${escapeHtml((Number(job.discountCentavos || 0) / 100).toFixed(2))}" /></label>
            <label>Extra Parts Description <input id="miExtraDesc" type="text" value="${escapeHtml(job.extraPartsDescription || "")}" placeholder="e.g., Replacement 12V 5A PSU" /></label>
          </div>
          <button id="miSubmitBtn" class="btn btn-emerald btn-sm mt-8" type="submit">Update Invoice Total</button>
        </form>
      </div>`
        : ""
    }

    <!-- Quotations -->
    <div class="card-inset">
      <h4>📄 Quotations (${quotations.length})</h4>
      ${(() => {
        const jobAlreadyApproved = ["APPROVED", "IN_PROGRESS", "AWAITING_PARTS", "COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(job.status);
        const hasApprovedQuote = quotations.some((x) => x.approvalStatus === "APPROVED");
        if (quotations.length === 0) {
          return `<p class="small muted">No quotation submitted by technician yet.</p>`;
        }
        return quotations
          .map((q) => {
            const effectiveStatus =
              q.approvalStatus === "PENDING" && (hasApprovedQuote || jobAlreadyApproved)
                ? hasApprovedQuote
                  ? "SUPERSEDED"
                  : "APPROVED"
                : q.approvalStatus;
            const canAct =
              q.approvalStatus === "PENDING" &&
              !hasApprovedQuote &&
              !jobAlreadyApproved &&
              job.customerId === uid &&
              state.workspaceMode === "CUSTOMER";
            return `
            <div class="card mt-8">
              <div class="row-between">
                <strong>Quotation v${escapeHtml(q.version || 1)}</strong>
                <span class="pill ${statusPillClass(effectiveStatus)}">${escapeHtml(effectiveStatus)}</span>
              </div>
              <div class="small muted mt-8">
                Labor: ${escapeHtml(formatCentavos(q.laborCentavos))} • Parts: ${escapeHtml(formatCentavos(q.partsCentavos))} • Travel: ${escapeHtml(formatCentavos(q.travelCentavos))}
                ${Number(q.otherCentavos) > 0 ? ` • Other: ${escapeHtml(formatCentavos(q.otherCentavos))}` : ""}
                ${Number(q.discountCentavos) > 0 ? ` • Discount: -${escapeHtml(formatCentavos(q.discountCentavos))}` : ""}
              </div>
              <div class="mt-8 mono"><strong>Total: ${escapeHtml(formatCentavos(q.totalCentavos))}</strong></div>
              ${q.notes ? `<p class="small muted mt-8">${escapeHtml(q.notes)}</p>` : ""}
              ${
                canAct
                  ? `
                <div class="row-gap mt-8">
                  <button class="btn btn-emerald btn-sm" data-approve-quote="${escapeHtml(q.id)}" type="button">Approve Quotation</button>
                  <input id="rejectReason-${escapeHtml(q.id)}" type="text" style="max-width:260px;" placeholder="Reason if rejecting..." />
                  <button class="btn btn-danger btn-sm" data-reject-quote="${escapeHtml(q.id)}" type="button">Reject</button>
                </div>`
                  : ""
              }
            </div>`;
          })
          .join("");
      })()}
    </div>

    <!-- Customer Invoice & Payment -->
    ${
      quotedTotal > 0
        ? `
      <div class="card-inset">
        <div class="row-between">
          <h4>🧾 Customer Invoice #INV-${escapeHtml(job.jobCode)}</h4>
          <span class="pill ${statusPillClass(job.paymentStatus)}">${escapeHtml(job.paymentStatus || "UNPAID")}</span>
        </div>
        <div class="small muted mt-8">
          Labor: ${escapeHtml(formatCentavos(job.quotedLaborCentavos))} • Parts: ${escapeHtml(formatCentavos(Number(job.quotedPartsCentavos || 0) + Number(job.extraPartsCentavos || 0)))} • Travel: ${escapeHtml(formatCentavos(job.quotedTravelCentavos))} • Other: ${escapeHtml(formatCentavos(job.quotedOtherCentavos))}
          ${job.extraPartsDescription ? `<div class="mt-8">Extra Parts: ${escapeHtml(job.extraPartsDescription)}</div>` : ""}
        </div>
        <div class="row-between mt-8">
          <div>Total Due: <strong class="mono">${escapeHtml(formatCentavos(quotedTotal))}</strong> • Paid: <strong class="mono">${escapeHtml(formatCentavos(paidAmount))}</strong></div>
          <div>Remaining: <strong class="mono">${escapeHtml(formatCentavos(balanceCentavos))}</strong></div>
        </div>
        ${
          state.platformSettings?.gcashMerchantNumber
            ? `<div class="small muted mt-8">GCash Merchant: ${escapeHtml(state.platformSettings.gcashMerchantName || "WiFast")} — ${escapeHtml(state.platformSettings.gcashMerchantNumber)}</div>`
            : ""
        }
        ${
          balanceCentavos > 0 && job.customerId === uid && state.workspaceMode === "CUSTOMER" && !["CLOSED", "CANCELLED"].includes(String(job.status || "").toUpperCase())
            ? `
          <form id="jobPaymentForm" class="form-grid mt-12">
            <label>
              Amount (₱)
              <input id="payAmountInput" type="number" step="0.01" min="1" value="${(balanceCentavos / 100).toFixed(2)}" required />
            </label>
            <label>
              Payment Method
              <select id="payMethodSelect">
                ${payMethods.map((m) => `<option value="${escapeHtml(m)}">${escapeHtml(m)}</option>`).join("")}
              </select>
            </label>
            <label>
              Reference Number
              <input id="payRefInput" type="text" placeholder="GCash / Bank Ref #" />
            </label>
            <label>
              Receipt Photo (Optional)
              <input id="payReceiptInput" type="file" accept="image/*" />
            </label>
            <button id="paySubmitBtn" class="btn btn-primary btn-sm" type="submit">Record Payment</button>
          </form>`
            : ""
        }
      </div>`
        : ""
    }

    <!-- Customer Confirmation / Cancel Actions -->
    ${
      job.customerId === uid && state.workspaceMode === "CUSTOMER"
        ? `
      <div class="row-gap mt-12">
        ${
          job.status === "COMPLETED"
            ? `<button id="confirmDoneBtn" class="btn btn-emerald btn-sm" type="button">✓ Confirm Repair Completed</button>
               <button id="disputeJobBtn" class="btn btn-danger btn-sm" type="button">Flag Issue / Dispute</button>`
            : ""
        }
        ${
          ["PENDING", "OPEN"].includes(job.status)
            ? `<button id="cancelJobBtn" class="btn btn-danger btn-sm" type="button">Cancel Repair Request</button>`
            : ""
        }
      </div>`
        : ""
    }

    <!-- Rate Technician -->
    ${
      job.customerId === uid &&
      state.workspaceMode === "CUSTOMER" &&
      job.technicianId &&
      ["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(job.status) &&
      !job.hasReview
        ? `
      <form id="jobReviewForm" class="card-inset">
        <h4>⭐ Rate Technician (${escapeHtml(job.technicianName || "Technician")})</h4>
        <div class="form-grid mt-8">
          <label>
            Rating (1–5 Stars)
            <select id="jobRatingSelect">
              <option value="5">★★★★★ (5 - Excellent)</option>
              <option value="4">★★★★☆ (4 - Good)</option>
              <option value="3">★★★☆☆ (3 - Okay)</option>
              <option value="2">★★☆☆☆ (2 - Fair)</option>
              <option value="1">★☆☆☆☆ (1 - Poor)</option>
            </select>
          </label>
          <label>
            Feedback Comment
            <input id="jobReviewComment" type="text" placeholder="Share your repair experience..." />
          </label>
        </div>
        <button id="jobReviewBtn" class="btn btn-emerald btn-sm mt-8" type="submit">Submit Rating</button>
      </form>`
        : ""
    }

    <!-- Photos -->
    <div class="card-inset">
      <div class="row-between">
        <h4>📷 Job Photos (${photos.length})</h4>
        <label class="btn btn-outline btn-sm" style="cursor:pointer;">
          + Upload Photo
          <input id="modalPhotoUpload" type="file" accept="image/*" class="hidden" />
        </label>
      </div>
      <div class="thumb-row mt-8">
        ${
          photos.length === 0
            ? `<span class="small muted">No photos uploaded yet.</span>`
            : photos
                .map(
                  (p) => `
              <div>
                <img src="${escapeHtml(p.imageBase64)}" alt="${escapeHtml(p.caption || "Job photo")}" class="thumb-img" />
                <div class="small muted">${escapeHtml(p.stage || "")}</div>
              </div>`
                )
                .join("")
        }
      </div>
    </div>
  `;

  dom.modalDialog.querySelector("#modalCloseBtn")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelector("#modalMapBtn")?.addEventListener("click", () => {
    openExternalUrl(`https://maps.google.com/?q=${encodeURIComponent(job.customerLatitude)},${encodeURIComponent(job.customerLongitude)}`);
  });

  // Schedule & Delay Remarks handler
  dom.modalDialog.querySelector("#mScheduleForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = dom.modalDialog.querySelector("#mSchedSaveBtn");
    btn.disabled = true;
    try {
      const schedStatus = dom.modalDialog.querySelector("#mSchedStatus").value;
      const scheduleActorRole = !isStaffWorkspace && isAssignedTech ? "TECHNICIAN" : getActorRole();
      const res = await updateJobScheduleAndRemarks(
        job,
        {
          scheduleStatus: schedStatus,
          preferredSchedule: dom.modalDialog.querySelector("#mSchedSlot").value,
          scheduleRemarks: dom.modalDialog.querySelector("#mSchedRemarks").value,
          rescheduledByCustomer: Boolean(dom.modalDialog.querySelector("#mSchedCustResched")?.checked)
        },
        getActorName(),
        scheduleActorRole
      );
      if (res?.returnedToOpen) {
        closeModal();
        showToast(`${job.jobCode} (${schedStatus}) returned to Open Jobs Board.`);
      } else {
        showToast(`Updated schedule & delay remarks for ${job.jobCode}.`);
      }
    } catch (err) {
      showToast(err.message, true);
      btn.disabled = false;
    }
  });

  // Staff modal handlers
  dom.modalDialog.querySelector("#mJobApproveReqBtn")?.addEventListener("click", async () => {
    try {
      await adminApproveJobRequest(job, getActorName());
      showToast(`Approved job request ${job.jobCode}!`);
    } catch (err) {
      showToast(err.message, true);
    }
  });
  dom.modalDialog.querySelector("#mJobPublishBtn")?.addEventListener("click", async () => {
    try {
      await publishJobToOpen(job, getActorName(), job.departmentId || "", getActorRole(), state.departments);
      showToast(`${job.jobCode} published to Open Jobs!`);
    } catch (err) {
      showToast(err.message, true);
    }
  });
  dom.modalDialog.querySelector("#mJobApproveClaimBtn")?.addEventListener("click", async () => {
    try {
      await reviewTechnicianClaim(job, true, getActorName(), getActorRole(), state.departments);
      showToast("Technician claim approved!");
    } catch (err) {
      showToast(err.message, true);
    }
  });
  dom.modalDialog.querySelector("#mJobDeclineClaimBtn")?.addEventListener("click", async () => {
    try {
      await reviewTechnicianClaim(job, false, getActorName(), getActorRole(), state.departments);
      showToast("Technician claim declined.");
    } catch (err) {
      showToast(err.message, true);
    }
  });
  dom.modalDialog.querySelector("#mJobAssignBtn")?.addEventListener("click", async () => {
    const tid = dom.modalDialog.querySelector("#mJobAssignSel")?.value;
    const targetTech = approvedTechs.find((t) => (t.techId || t.id) === tid);
    if (!targetTech) return showToast("Choose a technician first.", true);
    try {
      await assignTechnicianToJob(job, targetTech, getActorName(), getActorRole());
      showToast(`Assigned ${targetTech.displayName}!`);
    } catch (err) {
      showToast(err.message, true);
    }
  });
  dom.modalDialog.querySelector("#mJobCompleteBtn")?.addEventListener("click", async () => {
    if (!window.confirm(`Mark repair job ${job.jobCode} as COMPLETED?`)) return;
    try {
      await managerMarkJobCompleted(job, getActorName(), getActorRole());
      showToast(`Job ${job.jobCode} marked COMPLETED!`);
      closeModal();
    } catch (err) {
      showToast(err.message, true);
    }
  });
  dom.modalDialog.querySelector("#mJobDeleteBtn")?.addEventListener("click", async () => {
    if (!window.confirm(`Delete job order ${job.jobCode}?`)) return;
    try {
      await deleteRepairJob(job, getActorName(), getActorRole());
      closeModal();
      showToast(`Deleted ${job.jobCode}.`);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  // Technician modal handlers
  dom.modalDialog.querySelectorAll("[data-m-track]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      try {
        await updateRepairFieldTracking(job, btn.dataset.mTrack);
        showToast(`Notified customer: ${FIELD_TRACKING_LABELS[btn.dataset.mTrack]}`);
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );
  dom.modalDialog.querySelectorAll("[data-m-status]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      try {
        await updateJobStatusAsTechnician(job, btn.dataset.mStatus);
        showToast(`Job status updated to ${JOB_STATUS_LABELS[btn.dataset.mStatus] || btn.dataset.mStatus}`);
        if (HISTORY_JOB_STATUSES.has(btn.dataset.mStatus)) closeModal();
      } catch (err) {
        showToast(err.message, true);
      }
    })
  );
  dom.modalDialog.querySelector("#mSubmitQuoteForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = dom.modalDialog.querySelector("#mqSubmitBtn");
    btn.disabled = true;
    try {
      await submitQuotation(
        job,
        state.myTechProfile?.displayName || getActorName(),
        quotations,
        {
          laborCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#mqLabor").value),
          partsCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#mqParts").value),
          travelCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#mqTravel").value),
          otherCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#mqOther").value),
          discountCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#mqDisc").value),
          estimatedCompletion: dom.modalDialog.querySelector("#mqEst").value,
          notes: dom.modalDialog.querySelector("#mqNotes").value,
          commissionRatePercent: state.platformSettings?.commissionRatePercent ?? 20,
          requireCustomerApproval: state.platformSettings?.requireCustomerQuotationApproval !== false
        }
      );
      showToast("Quotation submitted to customer!");
    } catch (err) {
      showToast(err.message, true);
      btn.disabled = false;
    }
  });
  dom.modalDialog.querySelector("#mEditInvoiceForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = dom.modalDialog.querySelector("#miSubmitBtn");
    btn.disabled = true;
    try {
      await updateCustomerInvoiceAsTechnician(job, {
        laborCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#miLabor").value),
        basePartsCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#miParts").value),
        extraPartsCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#miExtraParts").value),
        extraPartsDescription: dom.modalDialog.querySelector("#miExtraDesc").value,
        travelCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#miTravel").value),
        otherCentavos: Number(job.quotedOtherCentavos || 0),
        discountCentavos: parsePesosToCentavos(dom.modalDialog.querySelector("#miDisc").value)
      });
      showToast("Customer invoice updated!");
    } catch (err) {
      showToast(err.message, true);
      btn.disabled = false;
    }
  });

  // Customer modal handlers
  dom.modalDialog.querySelectorAll("[data-approve-quote]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const q = quotations.find((item) => item.id === btn.dataset.approveQuote);
      if (!q) return;
      btn.disabled = true;
      try {
        await respondToQuotation(job, q, true);
        showToast(`Quotation v${q.version || 1} approved!`);
      } catch (err) {
        showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

  dom.modalDialog.querySelectorAll("[data-reject-quote]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const q = quotations.find((item) => item.id === btn.dataset.rejectQuote);
      if (!q) return;
      const reason = dom.modalDialog.querySelector(`#rejectReason-${q.id}`)?.value || "Requested revision";
      btn.disabled = true;
      try {
        await respondToQuotation(job, q, false, reason);
        showToast(`Quotation v${q.version || 1} rejected.`);
      } catch (err) {
        showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

  dom.modalDialog.querySelector("#jobPaymentForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = dom.modalDialog.querySelector("#paySubmitBtn");
    btn.disabled = true;
    try {
      const amountCentavos = parsePesosToCentavos(dom.modalDialog.querySelector("#payAmountInput").value);
      const method = dom.modalDialog.querySelector("#payMethodSelect").value;
      const referenceNumber = dom.modalDialog.querySelector("#payRefInput").value;
      const receiptFile = dom.modalDialog.querySelector("#payReceiptInput")?.files?.[0];
      const receiptImageBase64 = receiptFile ? await compressImageFileToBase64(receiptFile) : "";
      await submitCustomerPayment(job, {
        amountCentavos,
        method,
        referenceNumber,
        receiptImageBase64
      });
      showToast("Payment submitted for admin verification!");
    } catch (err) {
      showToast(err.message, true);
      btn.disabled = false;
    }
  });

  dom.modalDialog.querySelector("#confirmDoneBtn")?.addEventListener("click", async () => {
    try {
      await updateJobStatusAsCustomer(job, "CUSTOMER_CONFIRMED", "Customer confirmed repair completed on Web.");
      showToast("Repair confirmed complete!");
    } catch (err) {
      showToast(err.message, true);
    }
  });

  dom.modalDialog.querySelector("#disputeJobBtn")?.addEventListener("click", async () => {
    try {
      await updateJobStatusAsCustomer(job, "DISPUTED", "Customer flagged an issue on Web.");
      showToast("Dispute recorded for Manager review.");
    } catch (err) {
      showToast(err.message, true);
    }
  });

  dom.modalDialog.querySelector("#cancelJobBtn")?.addEventListener("click", async () => {
    try {
      await updateJobStatusAsCustomer(job, "CANCELLED", "Cancelled by customer on Web.");
      showToast(`Job ${job.jobCode} cancelled.`);
    } catch (err) {
      showToast(err.message, true);
    }
  });

  dom.modalDialog.querySelector("#jobReviewForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = dom.modalDialog.querySelector("#jobReviewBtn");
    btn.disabled = true;
    try {
      await submitTechnicianReview(job, tech, {
        rating: Number(dom.modalDialog.querySelector("#jobRatingSelect").value),
        comment: dom.modalDialog.querySelector("#jobReviewComment").value
      });
      showToast("Thank you for rating your technician!");
    } catch (err) {
      showToast(err.message, true);
      btn.disabled = false;
    }
  });

  dom.modalDialog.querySelector("#modalPhotoUpload")?.addEventListener("change", async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    try {
      const encoded = await compressImageFileToBase64(file);
      if (state.workspaceMode === "CUSTOMER") {
        await uploadRepairPhoto(job, state.userProfile, "CUSTOMER_FOLLOWUP", "Uploaded from Web", encoded);
      } else {
        await uploadRepairPhotoAsRole(job, state.userProfile, getActorRole(), "DIAGNOSTIC", "Uploaded from Web", encoded);
      }
      showToast("Photo uploaded to job order!");
    } catch (err) {
      showToast(err.message, true);
    }
  });
}

function openProductDetailModal(productId) {
  const product = state.products.find((p) => p.id === productId);
  if (!product) return;
  closeModal();
  state.activeOrderProductId = productId;
  dom.modalBackdrop.classList.remove("hidden");
  const stock = Number(product.stockCount) || 0;
  const imgSrc = product.imageBase64 || product.imageUrl || product.photoBase64 || "";
  const inWishlist = (state.wishlistIds || []).includes(product.id);
  const reviews = (state.productReviews || [])
    .filter((r) => r.productId === product.id)
    .sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const avgRating =
    reviews.length > 0
      ? (reviews.reduce((s, r) => s + Number(r.rating || 5), 0) / reviews.length).toFixed(1)
      : null;
  const eligibleOrder = state.orders.find(
    (o) => o.productId === product.id && o.status !== "CANCELLED"
  );
  const alreadyReviewed = reviews.some((r) => r.customerId === state.currentUser?.uid);

  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <div>
        <div class="row-gap">
          <h3>${escapeHtml(product.name)}</h3>
          <span class="pill pill-info">${escapeHtml(product.category || "Parts")}</span>
          ${avgRating ? `<span class="pill pill-warn">⭐ ${escapeHtml(avgRating)} (${reviews.length})</span>` : ""}
        </div>
        ${product.brandModel ? `<div class="small muted mt-8">Brand / Model: <strong>${escapeHtml(product.brandModel)}</strong></div>` : ""}
      </div>
      <div class="row-gap">
        <button id="prodDetailWishBtn" class="wishlist-heart-btn ${inWishlist ? "active" : ""}" type="button" title="Toggle Wishlist">${inWishlist ? "❤️" : "🤍"}</button>
        <button id="prodDetailClose" class="btn btn-outline btn-sm" type="button">Close</button>
      </div>
    </div>

    ${
      imgSrc
        ? `<img src="${escapeHtml(imgSrc)}" alt="${escapeHtml(product.name)}" class="product-detail-hero mt-12" />`
        : `<div class="product-detail-hero mt-12" style="height:150px;display:grid;place-items:center;font-size:3rem;">📦</div>`
    }

    <div class="card-inset mt-12">
      <div class="row-between">
        <div>
          <div class="mono" style="font-size:1.35rem;font-weight:700;color:#6EE7B7;">
            ${escapeHtml(formatCentavos(product.priceCentavos))}
            <span class="muted small">/ ${escapeHtml(product.unitLabel || "piece")}</span>
          </div>
          <div class="small muted mt-8">Seller: ${escapeHtml(product.createdByName || "WiFast Store")}</div>
        </div>
        <span class="pill ${stock > 0 ? "pill-success" : "pill-danger"}">
          ${stock > 0 ? `${stock} in stock` : "Sold Out"}
        </span>
      </div>

      <h4 class="mt-16">Product Description &amp; Specs</h4>
      <p class="mt-8" style="line-height:1.5;white-space:pre-wrap;">${escapeHtml(product.description || "Verified WiFast Network Philippines replacement part / hardware module.")}</p>
    </div>

    <div class="card-inset mt-12">
      <div class="row-between">
        <strong>⭐ Verified Customer Reviews (${reviews.length})</strong>
        ${avgRating ? `<span class="small muted">Avg Rating: ${escapeHtml(avgRating)} / 5.0</span>` : `<span class="small muted">No reviews yet</span>`}
      </div>
      ${
        eligibleOrder && !alreadyReviewed
          ? `
        <form id="prodReviewForm" class="mt-8">
          <div class="form-grid">
            <label>
              Rating *
              <select id="prodRevRating">
                <option value="5">5 ★ — Excellent</option>
                <option value="4">4 ★ — Good</option>
                <option value="3">3 ★ — Fair</option>
                <option value="2">2 ★ — Poor</option>
                <option value="1">1 ★ — Issue</option>
              </select>
            </label>
            <label>
              Review Comment
              <input id="prodRevComment" type="text" placeholder="Share part quality & performance..." />
            </label>
          </div>
          <button id="prodRevSubmitBtn" class="btn btn-emerald btn-sm mt-8" type="submit">Submit Verified Review</button>
        </form>`
          : !eligibleOrder
          ? `<div class="small muted mt-8">Order this item to submit a verified customer review.</div>`
          : `<div class="small muted mt-8">✓ You reviewed this item.</div>`
      }
      <div class="mt-8">
        ${reviews
          .slice(0, 6)
          .map(
            (rev) => `
          <div style="border-top:1px solid var(--border);padding-top:8px;margin-top:8px;">
            <div class="row-between small">
              <strong>${escapeHtml(rev.customerName || "Customer")}</strong>
              <span>${"★".repeat(Math.max(1, Math.min(5, Number(rev.rating) || 5)))}</span>
            </div>
            ${rev.comment ? `<div class="small muted mt-4">${escapeHtml(rev.comment)}</div>` : ""}
          </div>`
          )
          .join("")}
      </div>
    </div>

    <div class="row-between mt-16">
      <button id="prodDetailBack" class="btn btn-outline" type="button">Back to Marketplace</button>
      <button id="prodDetailProceed" class="btn btn-primary" type="button" ${stock <= 0 ? "disabled" : ""}>
        ${stock > 0 ? "Proceed to Buy →" : "Out of Stock"}
      </button>
    </div>
  `;

  dom.modalDialog.querySelector("#prodDetailWishBtn")?.addEventListener("click", () => {
    toggleWishlistProduct(product.id);
    openProductDetailModal(product.id);
  });
  dom.modalDialog.querySelector("#prodDetailClose")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelector("#prodDetailBack")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelector("#prodDetailProceed")?.addEventListener("click", () => {
    openOrderModal(product.id);
  });
  dom.modalDialog.querySelector("#prodReviewForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!eligibleOrder) return;
    const btn = dom.modalDialog.querySelector("#prodRevSubmitBtn");
    btn.disabled = true;
    try {
      await submitProductReview({
        productId: product.id,
        orderId: eligibleOrder.id,
        customerName: state.userProfile?.displayName || state.currentUser?.displayName || "Customer",
        rating: Number(dom.modalDialog.querySelector("#prodRevRating")?.value || 5),
        comment: dom.modalDialog.querySelector("#prodRevComment")?.value || ""
      });
      showToast("Product review submitted!");
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Submit Review"), true);
      btn.disabled = false;
    }
  });
}

function openOrderModal(productId) {
  const product = state.products.find((p) => p.id === productId);
  if (!product) return;
  closeModal();
  state.activeOrderProductId = productId;
  dom.modalBackdrop.classList.remove("hidden");

  const baseFee = Number(state.platformSettings?.deliveryBaseFeeCentavos ?? 0);
  const perKmFee = Number(state.platformSettings?.deliveryPerKmFeeCentavos ?? 1500);

  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <div>
        <h3>Order ${escapeHtml(product.name)}</h3>
        <div class="small muted">Unit Price: ${escapeHtml(formatCentavos(product.priceCentavos))} • Stock: ${escapeHtml(product.stockCount)}</div>
      </div>
      <button id="orderModalClose" class="btn btn-outline btn-sm" type="button">Close</button>
    </div>

    <form id="placeOrderForm" class="mt-12">
      <div class="form-grid">
        <label>
          Quantity (1–${escapeHtml(product.stockCount)})
          <input id="ordQty" type="number" min="1" max="${escapeHtml(product.stockCount)}" value="1" required />
        </label>
        <label>
          Estimated Distance (km)
          <input id="ordDist" type="number" min="0" max="500" value="3" />
        </label>
        <label>
          Contact Phone *
          <input id="ordPhone" type="tel" value="${escapeHtml(state.userProfile?.phone || "")}" required />
        </label>
        <label>
          City / Area *
          <input id="ordCity" type="text" value="${escapeHtml(state.userProfile?.city || "")}" required />
        </label>
      </div>

      <label class="mt-12">
        Delivery Address *
        <input id="ordAddress" type="text" value="${escapeHtml(state.userProfile?.address || "")}" required />
      </label>

      <div class="form-grid mt-12">
        <label>
          Payment Method
          <select id="ordPayMethod">
            <option value="Cash on Delivery">Cash on Delivery</option>
            <option value="GCash">GCash</option>
            <option value="Bank Transfer">Bank Transfer</option>
          </select>
        </label>
        <label>
          Payment Reference (if GCash/Bank)
          <input id="ordPayRef" type="text" placeholder="Optional reference #" />
        </label>
        <label>
          Affiliate Referral ID (Optional)
          <input id="ordRefCode" type="text" value="${escapeHtml(state.pendingInboundReferral || "")}" placeholder="e.g., WF123456" />
        </label>
      </div>

      <div id="ordBranchBox" class="mt-8"></div>
      <div id="ordTotalsBox" class="card-inset mt-12"></div>

      <button id="ordSubmitBtn" class="btn btn-primary btn-lg mt-12" type="submit">Confirm Product Order</button>
    </form>
  `;

  const updateOrderBranchBanner = () => {
    const cityArea = dom.modalDialog.querySelector("#ordCity")?.value || "";
    const box = dom.modalDialog.querySelector("#ordBranchBox");
    if (!box) return;
    if (!cityArea.trim()) {
      box.innerHTML = "";
      return;
    }
    const info = findNearestBranchForArea(state.branches, cityArea);
    box.innerHTML = info.covered
      ? `<div class="banner success">🏢 ${escapeHtml(info.message)}</div>`
      : `<div class="coming-soon-banner">🚧 ${escapeHtml(info.message)}</div>`;
  };

  const updateOrderTotals = () => {
    const qty = Math.max(1, Number(dom.modalDialog.querySelector("#ordQty").value) || 1);
    const dist = Math.max(0, Number(dom.modalDialog.querySelector("#ordDist").value) || 0);
    const fee = calculateDeliveryFeeCentavos(dist, baseFee, perKmFee);
    const total = calculateOrderTotalCentavos(product.priceCentavos, qty, fee, 0);
    dom.modalDialog.querySelector("#ordTotalsBox").innerHTML = `
      <div class="row-between small">
        <span>Subtotal (${qty}×): ${escapeHtml(formatCentavos(product.priceCentavos * qty))} • Delivery (${dist} km): ${escapeHtml(formatCentavos(fee))}</span>
        <strong class="mono" style="font-size:1.1rem;">Total: ${escapeHtml(formatCentavos(total))}</strong>
      </div>
    `;
  };

  updateOrderTotals();
  updateOrderBranchBanner();
  dom.modalDialog.querySelector("#ordQty")?.addEventListener("input", updateOrderTotals);
  dom.modalDialog.querySelector("#ordDist")?.addEventListener("input", updateOrderTotals);
  dom.modalDialog.querySelector("#ordCity")?.addEventListener("input", updateOrderBranchBanner);
  dom.modalDialog.querySelector("#orderModalClose")?.addEventListener("click", closeModal);

  dom.modalDialog.querySelector("#placeOrderForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = dom.modalDialog.querySelector("#ordSubmitBtn");
    btn.disabled = true;
    try {
      const cityArea = dom.modalDialog.querySelector("#ordCity").value;
      const branchInfo = findNearestBranchForArea(state.branches, cityArea);
      const code = await placeProductOrder({
        product,
        userProfile: state.userProfile,
        contactPhone: dom.modalDialog.querySelector("#ordPhone").value,
        deliveryAddress: dom.modalDialog.querySelector("#ordAddress").value,
        cityArea,
        quantity: Number(dom.modalDialog.querySelector("#ordQty").value),
        distanceKm: Number(dom.modalDialog.querySelector("#ordDist").value),
        paymentMethod: dom.modalDialog.querySelector("#ordPayMethod").value,
        paymentReference: dom.modalDialog.querySelector("#ordPayRef").value,
        referralCodeInput: dom.modalDialog.querySelector("#ordRefCode").value,
        platformSettings: state.platformSettings,
        branches: state.branches
      });
      closeModal();
      state.shopSubTab = "ORDERS";
      switchTab("shop");
      showToast(
        branchInfo.covered
          ? `Order ${code} placed!`
          : `Order ${code} placed! Branch delivery is Coming Soon for ${cityArea}.`
      );
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Product Order"), true);
      btn.disabled = false;
    }
  });
}

function openDeliveryReviewModal(orderId) {
  const order = state.orders.find((o) => o.id === orderId);
  if (!order) return;
  const tech = getTechnicianById(order.assignedTechnicianId);
  closeModal();
  dom.modalBackdrop.classList.remove("hidden");

  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <h3>⭐ Rate Delivery — ${escapeHtml(order.orderCode)}</h3>
      <button id="delivRateClose" class="btn btn-outline btn-sm" type="button">Close</button>
    </div>
    <p class="small muted mt-8">Rider: ${escapeHtml(tech?.displayName || order.assignedTechnicianName || "WiFast Rider")}</p>
    <form id="delivRateForm" class="mt-12">
      <label>
        Rating (1–5 Stars)
        <select id="delivRatingSelect">
          <option value="5">★★★★★ (5 - Excellent)</option>
          <option value="4">★★★★☆ (4 - Good)</option>
          <option value="3">★★★☆☆ (3 - Okay)</option>
          <option value="2">★★☆☆☆ (2 - Fair)</option>
          <option value="1">★☆☆☆☆ (1 - Poor)</option>
        </select>
      </label>
      <label class="mt-12">
        Delivery Feedback
        <input id="delivRatingComment" type="text" placeholder="On-time delivery, friendly rider..." />
      </label>
      <button id="delivRateSubmit" class="btn btn-emerald mt-12" type="submit">Submit Delivery Rating</button>
    </form>
  `;

  dom.modalDialog.querySelector("#delivRateClose")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelector("#delivRateForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = dom.modalDialog.querySelector("#delivRateSubmit");
    btn.disabled = true;
    try {
      await submitDeliveryReview(order, tech, {
        rating: Number(dom.modalDialog.querySelector("#delivRatingSelect").value),
        comment: dom.modalDialog.querySelector("#delivRatingComment").value
      });
      closeModal();
      showToast("Delivery rating submitted!");
    } catch (err) {
      showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function restartTechnicianSubscription(uid, isApproved) {
  if (state.techUnsub) {
    state.techUnsub();
    state.techUnsub = null;
  }
  state.techApprovedKey = Boolean(isApproved);
  state.techUnsub = subscribeTechnicianStreams(
    uid,
    { isApproved: Boolean(isApproved) },
    {
      onMyTechProfile: (profile) => {
        state.myTechProfile = profile;
        const nowApproved = profile?.approvalStatus === "APPROVED";
        if (state.techApprovedKey !== nowApproved) {
          restartTechnicianSubscription(uid, nowApproved);
          return;
        }
        renderActiveTab();
      },
      onMyTechVerification: (ver) => {
        state.myTechVerification = ver;
        renderActiveTab();
      },
      onOpenJobs: (jobs) => {
        state.openJobs = jobs;
        renderActiveTab();
      },
      onTechAssignedJobs: (jobs) => {
        state.techAssignedJobs = jobs;
        renderActiveTab();
      },
      onTechLedger: (entries) => {
        state.techLedger = entries;
        renderActiveTab();
      },
      onTechPayouts: (payouts) => {
        state.techPayouts = payouts;
        renderActiveTab();
      },
      onTechReviews: (reviews) => {
        state.techReviews = reviews;
        renderActiveTab();
      },
      onTechDeliveries: (orders) => {
        state.techDeliveries = orders;
        renderActiveTab();
      },
      onError: () => {}
    }
  );
}

function startPrivilegedSubscription(roleAuth) {
  if (state.privUnsub) {
    state.privUnsub();
    state.privUnsub = null;
  }
  if (!roleAuth.isAdmin && !roleAuth.isManager && !roleAuth.isPartnerManager && !roleAuth.isPartnerCollector) return;

  state.privUnsub = subscribePrivilegedStreams(
    {
      isAdmin: roleAuth.isAdmin,
      isManager: roleAuth.isManager,
      isPartnerManager: roleAuth.isPartnerManager,
      isPartnerCollector: roleAuth.isPartnerCollector
    },
    {
      onAllUsers: (list) => {
        state.allUsers = list;
        renderActiveTab();
      },
      onAllTechnicians: (list) => {
        state.allTechnicians = list;
        renderActiveTab();
      },
      onAllJobs: (list) => {
        state.allJobs = list;
        renderActiveTab();
      },
      onAllPayments: (list) => {
        state.allPayments = list;
        renderActiveTab();
      },
      onAllLedger: (list) => {
        state.allLedger = list;
        renderActiveTab();
      },
      onAllDisputes: (list) => {
        state.allDisputes = list;
        renderActiveTab();
      },
      onAllManagers: (list) => {
        state.allManagers = list;
        renderActiveTab();
      },
      onAllOrders: (list) => {
        state.allOrders = list;
        renderActiveTab();
      },
      onAllAffiliateProfiles: (list) => {
        state.allAffiliateProfiles = list;
        renderActiveTab();
      },
      onAllAffiliateReferrals: (list) => {
        state.allAffiliateReferrals = list;
        renderActiveTab();
      },
      onAllAffiliatePayouts: (list) => {
        state.allAffiliatePayouts = list;
        renderActiveTab();
      },
      onAllPayouts: (list) => {
        state.allPayouts = list;
        renderActiveTab();
      },
      onAuditLogs: (list) => {
        state.auditLogs = list;
        renderActiveTab();
      },
      onAllCoAdmins: (list) => {
        state.allCoAdmins = list;
        renderActiveTab();
      },
      onBranches: (list) => {
        state.branches = list;
        renderActiveTab();
      },
      onStageSurveys: (list) => {
        state.stageSurveys = list;
        renderActiveTab();
      },
      onRecurringRepairs: (list) => {
        state.recurringRepairs = list;
        renderActiveTab();
      },
      onPartnerDepartments: (list) => {
        state.partnerDepartments = list;
        renderActiveTab();
      },
      onPisoWifiPartners: (list) => {
        state.pisoWifiPartners = list;
        renderActiveTab();
      },
      onPartnerSalesLogs: (list) => {
        state.partnerSalesLogs = list;
        renderActiveTab();
      },
      onPartnerPayouts: (list) => {
        state.partnerPayouts = list;
        renderActiveTab();
      },
      onPartnerDocuments: (list) => {
        state.partnerDocuments = list;
        renderActiveTab();
      },
      onPartnerCollectors: (list) => {
        state.partnerCollectors = list;
        renderActiveTab();
      },
      onPartnerCollections: (list) => {
        state.partnerCollections = list;
        renderActiveTab();
      },
      onVisitorSessions: (list) => {
        state.visitorSessions = list;
        renderActiveTab();
      },
      onError: (err) => {
        showToast(err?.message || "Staff sync warning.", true);
      }
    }
  );
}

function stopAllSubscriptions() {
  if (state.workspaceUnsub) {
    state.workspaceUnsub();
    state.workspaceUnsub = null;
  }
  if (state.techUnsub) {
    state.techUnsub();
    state.techUnsub = null;
  }
  if (state.privUnsub) {
    state.privUnsub();
    state.privUnsub = null;
  }
  Object.values(state.inlineChatUnsubs || {}).forEach((unsub) => {
    try {
      unsub?.();
    } catch {
      // Ignore cleanup errors
    }
  });
  state.inlineChatUnsubs = {};
  state.inlineJobChats = {};
  state.expandedChatJobIds = {};
  state.techApprovedKey = null;
}

function maybeOpenPendingDeepLink() {
  if (state.workspaceMode !== "CUSTOMER") return;
  if (state.pendingProductId) {
    const match = state.products.find((p) => p.id === state.pendingProductId && p.active !== false);
    if (match) {
      const targetId = match.id;
      state.pendingProductId = "";
      state.pendingDeepLinkType = "";
      state.shopSubTab = "CATALOG";
      switchTab("shop");
      openProductDetailModal(targetId);
      return;
    }
  }
  if (state.pendingDeepLinkType === "repair" || state.pendingPostAuthTab) {
    const targetTab = state.pendingPostAuthTab || "new-request";
    state.pendingDeepLinkType = "";
    state.pendingPostAuthTab = "";
    switchTab(targetTab);
  }
}

function startWorkspaceSubscription(uid, roleAuth) {
  stopAllSubscriptions();
  state.wishlistIds = loadWishlistIds(uid);
  state.seenNotifIds = loadPersistedSeenSet(getNotifiedStorageKey(uid));
  state.notificationsInitialized = false;
  state.announcements = [];
  state.announcementsInitialized = false;
  state.seenAnnouncementIds = loadPersistedSeenSet(getSeenAnnStorageKey(uid));
  state.announcementSessionStartedAt = Date.now();

  state.workspaceUnsub = subscribeCustomerWorkspace(uid, {
    onUserProfile: (profile) => {
      state.userProfile = profile;
      renderActiveTab();
    },
    onPlatformSettings: (settings) => {
      state.platformSettings = settings;
      syncGoogleAdSense(settings);
      renderActiveTab();
    },
    onJobs: (jobs) => {
      state.jobs = jobs;
      renderActiveTab();
    },
    onTechnicians: (techs) => {
      state.technicians = techs;
      renderActiveTab();
    },
    onProducts: (products) => {
      state.products = products;
      renderActiveTab();
      maybeOpenPendingDeepLink();
    },
    onProductReviews: (reviews) => {
      state.productReviews = reviews;
      if (state.activeTab === "shop") renderShopTab();
    },
    onOrders: (orders) => {
      state.orders = orders;
      renderActiveTab();
    },
    onNotifications: (notifications) => {
      state.notifications = notifications;
      const seenKey = getNotifiedStorageKey(uid);
      if (!state.notificationsInitialized) {
        let changed = false;
        notifications.forEach((n) => {
          if (n?.id && !state.seenNotifIds.has(n.id)) {
            state.seenNotifIds.add(n.id);
            changed = true;
          }
        });
        if (changed) persistSeenSet(seenKey, state.seenNotifIds);
        state.notificationsInitialized = true;
      } else {
        let shouldBeep = false;
        let changed = false;
        notifications.forEach((n) => {
          if (n?.id && !state.seenNotifIds.has(n.id)) {
            state.seenNotifIds.add(n.id);
            changed = true;
            if (!n.read) {
              shouldBeep = true;
              showBrowserNotification(n.title || "WiFast Update", n.body || "");
              showToast(`🔔 ${n.title || "New Alert"}${n.body ? `: ${n.body}` : ""}`);
            }
          }
        });
        if (changed) persistSeenSet(seenKey, state.seenNotifIds);
        if (shouldBeep) {
          playConfiguredNotificationBeep();
        }
      }
      renderActiveTab();
    },
    onAffiliateProfiles: (profiles) => {
      state.affiliateProfiles = profiles;
      renderActiveTab();
    },
    onAffiliateReferrals: (referrals) => {
      state.affiliateReferrals = referrals;
      renderActiveTab();
    },
    onAffiliatePayouts: (payouts) => {
      state.affiliatePayouts = payouts;
      renderActiveTab();
    },
    onCategories: (categories) => {
      state.categories = categories;
      renderActiveTab();
    },
    onDepartments: (departments) => {
      state.departments = departments;
      renderActiveTab();
    },
    onBanners: (banners) => {
      state.banners = banners;
      renderActiveTab();
    },
    onBranches: (branches) => {
      state.branches = branches;
      renderActiveTab();
    },
    onAnnouncements: (announcements) => {
      const list = Array.isArray(announcements) ? announcements : [];
      state.announcements = list;
      const isLiveArrival = state.announcementsInitialized;
      state.announcementsInitialized = true;
      evaluatePendingAnnouncements(isLiveArrival);
      if (state.workspaceMode === "ADMIN" && state.activeTab === "adm-overview") {
        renderActiveTab();
      }
    },
    onStageSurveys: (surveys) => {
      state.stageSurveys = surveys;
      renderActiveTab();
    },
    onRecurringRepairs: (list) => {
      state.recurringRepairs = list;
      renderActiveTab();
    },
    onMyPartnerProfiles: (list) => {
      state.myPartnerProfiles = list;
      renderActiveTab();
    },
    onMyPartnerSalesLogs: (list) => {
      state.myPartnerSalesLogs = list;
      renderActiveTab();
    },
    onMyPartnerPayouts: (list) => {
      state.myPartnerPayouts = list;
      renderActiveTab();
    },
    onMyPartnerCollections: (list) => {
      state.myPartnerCollections = list;
      renderActiveTab();
    },
    onError: (err) => {
      showToast(err?.message || "Firestore sync interrupted.", true);
    }
  });

  restartTechnicianSubscription(uid, false);
  startPrivilegedSubscription(roleAuth);
}

function setNeedsRoleSelection(flag) {
  state.needsRoleSelection = Boolean(flag);
}

function reopenRolePicker() {
  if (!state.currentUser) return;
  closeModal();
  state.rolePickerError = "";
  setNeedsRoleSelection(true);
  // Keep workspace visible behind the popup backdrop if already open; otherwise keep auth/storefront softly behind it
  const hasWorkspaceOpen = !dom.workspaceView.classList.contains("hidden");
  const hasAuthOrFrontOpen =
    !dom.authView.classList.contains("hidden") || !dom.frontStoreView?.classList.contains("hidden");
  if (!hasWorkspaceOpen && !hasAuthOrFrontOpen) {
    dom.authView.classList.remove("hidden");
  }
  dom.rolePickerView.classList.remove("hidden");
  renderRolePicker();
  syncVisitorPresence("ONLINE");
}

function closeRolePickerPopup() {
  if (dom.workspaceView.classList.contains("hidden")) return;
  setNeedsRoleSelection(false);
  state.rolePickerError = "";
  dom.rolePickerView.classList.add("hidden");
}

function isTabValidForMode(tabId, mode) {
  return getTabDefinitionsForMode(mode).some((t) => t.id === tabId);
}

function defaultTabForMode(mode) {
  switch (mode) {
    case "ADMIN":
      return "adm-overview";
    case "MANAGER":
      return "mgr-overview";
    case "PARTNER_MANAGER":
      return "pm-partners";
    case "PARTNER_COLLECTOR":
      return "col-collections";
    case "TECHNICIAN":
      return state.myTechProfile?.approvalStatus === "APPROVED" ? "tech-jobs" : "tech-open";
    default:
      return "repairs";
  }
}

function enterWorkspaceWithMode(mode) {
  if (mode === "ADMIN" && !state.roleAuth.isAdmin) {
    mode = state.roleAuth.isManager
      ? "MANAGER"
      : state.roleAuth.isPartnerManager
      ? "PARTNER_MANAGER"
      : state.roleAuth.isPartnerCollector
      ? "PARTNER_COLLECTOR"
      : "CUSTOMER";
  }
  if (mode === "MANAGER" && !state.roleAuth.isManager && !state.roleAuth.isAdmin) {
    mode = state.roleAuth.isPartnerManager
      ? "PARTNER_MANAGER"
      : state.roleAuth.isPartnerCollector
      ? "PARTNER_COLLECTOR"
      : "CUSTOMER";
  }
  if (mode === "PARTNER_MANAGER" && !state.roleAuth.isPartnerManager && !state.roleAuth.isAdmin) {
    mode = state.roleAuth.isManager
      ? "MANAGER"
      : state.roleAuth.isPartnerCollector
      ? "PARTNER_COLLECTOR"
      : "CUSTOMER";
  }
  if (mode === "PARTNER_COLLECTOR" && !state.roleAuth.isPartnerCollector && !state.roleAuth.isAdmin) {
    mode = state.roleAuth.isPartnerManager
      ? "PARTNER_MANAGER"
      : state.roleAuth.isManager
      ? "MANAGER"
      : "CUSTOMER";
  }

  state.workspaceMode = mode;
  state.rolePickerError = "";
  setNeedsRoleSelection(false);
  if (state.currentUser?.uid) {
    try {
      localStorage.setItem(`wifast_workspace_mode_${state.currentUser.uid}`, mode);
    } catch {
      // Ignore storage error
    }
  }

  dom.frontStoreView?.classList.add("hidden");
  dom.authView.classList.add("hidden");
  dom.rolePickerView.classList.add("hidden");
  dom.workspaceView.classList.remove("hidden");

  syncGoogleAdSense();
  const nextTab = isTabValidForMode(state.activeTab, mode) ? state.activeTab : defaultTabForMode(mode);
  switchTab(nextTab);
  maybeOpenPendingDeepLink();
  evaluatePendingAnnouncements(false);
}

function evaluatePendingAnnouncements(isLiveArrival = false) {
  const uid = state.currentUser?.uid;
  if (!uid) return;
  const list = Array.isArray(state.announcements) ? state.announcements : [];
  if (list.length === 0) return;
  const annSeenKey = getSeenAnnStorageKey(uid);
  const nowMs = Date.now();
  const sorted = [...list].sort(
    (a, b) => toSortMillis(a.createdAt || a.createdAtMillis) - toSortMillis(b.createdAt || b.createdAtMillis)
  );
  let latestMatch = null;
  let changed = false;
  sorted.forEach((ann) => {
    if (
      shouldShowAnnouncementPopup(ann, {
        workspaceMode: state.workspaceMode,
        seenIds: state.seenAnnouncementIds,
        sessionStartedAtMillis: state.announcementSessionStartedAt,
        nowMillis: nowMs,
        isLiveArrival
      })
    ) {
      state.seenAnnouncementIds.add(ann.id);
      changed = true;
      latestMatch = ann;
    }
  });
  if (changed) {
    persistSeenSet(annSeenKey, state.seenAnnouncementIds);
  }
  if (latestMatch) {
    playConfiguredNotificationBeep();
    showAnnouncementPopup(latestMatch);
  }
}

function openStageSurveyModal(jobId, stageName) {
  const job = state.jobs.find((j) => j.id === jobId);
  if (!job) return;
  closeModal();
  dom.modalBackdrop.classList.remove("hidden");
  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <h3>📝 ${escapeHtml(stageName)} Satisfaction Survey</h3>
      <button id="surveyCloseBtn" class="btn btn-outline btn-sm" type="button">Close</button>
    </div>
    <p class="small muted mt-8">Job <strong class="mono">${escapeHtml(job.jobCode)}</strong> — ${escapeHtml(job.deviceModel)}</p>
    <form id="stageSurveyForm" class="mt-12">
      <label>
        How satisfied were you with the ${escapeHtml(stageName)} stage? *
        <select id="surveyRating">
          <option value="5">★★★★★ (5 - Excellent)</option>
          <option value="4">★★★★☆ (4 - Good)</option>
          <option value="3">★★★☆☆ (3 - Fair)</option>
          <option value="2">★★☆☆☆ (2 - Needs Improvement)</option>
          <option value="1">★☆☆☆☆ (1 - Poor)</option>
        </select>
      </label>
      <label class="mt-12">
        Additional Notes (Optional)
        <textarea id="surveyNotes" rows="3" placeholder="Share how we handled ${escapeHtml(stageName.toLowerCase())}..."></textarea>
      </label>
      <button id="surveySubmitBtn" class="btn btn-emerald mt-12" type="submit">Submit Stage Survey</button>
    </form>
  `;
  dom.modalDialog.querySelector("#surveyCloseBtn")?.addEventListener("click", closeModal);
  dom.modalDialog.querySelector("#stageSurveyForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = dom.modalDialog.querySelector("#surveySubmitBtn");
    btn.disabled = true;
    try {
      await submitStageSurvey({
        jobId: job.id,
        jobCode: job.jobCode || "",
        stageName,
        rating: Number(dom.modalDialog.querySelector("#surveyRating").value),
        feedback: dom.modalDialog.querySelector("#surveyNotes").value
      });
      closeModal();
      showToast(`${stageName} survey submitted! Thank you.`);
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Stage Survey"), true);
      btn.disabled = false;
    }
  });
}

function openQrScannerModal(onScanned) {
  closeModal();
  let streamRef = null;
  let scanInterval = null;
  const stopCamera = () => {
    if (scanInterval) {
      clearInterval(scanInterval);
      scanInterval = null;
    }
    if (streamRef) {
      streamRef.getTracks().forEach((t) => t.stop());
      streamRef = null;
    }
  };
  const closeQrModal = () => {
    stopCamera();
    closeModal();
  };

  dom.modalBackdrop.classList.remove("hidden");
  dom.modalDialog.innerHTML = `
    <div class="row-between">
      <h3>📷 Scan PisoWiFi Machine QR Code</h3>
      <button id="qrScanCloseBtn" class="btn btn-outline btn-sm" type="button">Close</button>
    </div>
    <p class="small muted mt-8">Point your camera at a machine QR tag or paste the QR payload / partner machine ID below.</p>
    <div id="qrCamWrap" class="card-inset mt-12">
      <div class="qr-scanner-stage">
        <video id="qrVideo" class="qr-scanner-video" autoplay playsinline muted style="display:none;"></video>
        <div id="qrLaserLine" class="qr-laser-line" style="display:none;"></div>
      </div>
      <div id="qrCamStatus" class="small muted mt-8">Starting camera scanner...</div>
    </div>
    <form id="qrManualForm" class="mt-12">
      <label>
        Machine QR Code or Link *
        <input id="qrManualInput" type="text" placeholder="e.g., WFP-102934-UNIT1 or https://...?qr=WFP-..." required />
      </label>
      <button class="btn btn-primary mt-8" type="submit">Apply QR Code to Repair Form</button>
    </form>
  `;

  const applyScannedValue = (rawVal) => {
    const raw = String(rawVal || "").trim();
    if (!raw) return;
    let code = raw;
    let model = "";
    let cat = "";
    try {
      if (/^https?:\/\//i.test(raw)) {
        const u = new URL(raw);
        code = u.searchParams.get("qr") || raw;
        model = u.searchParams.get("model") || "";
        cat = u.searchParams.get("cat") || "";
      }
    } catch {
      // Keep raw string
    }
    closeQrModal();
    onScanned(code.slice(0, 64), model, cat);
    showToast(`Machine QR linked: ${code}`);
  };

  dom.modalDialog.querySelector("#qrScanCloseBtn")?.addEventListener("click", closeQrModal);
  dom.modalDialog.querySelector("#qrManualForm")?.addEventListener("submit", (ev) => {
    ev.preventDefault();
    applyScannedValue(dom.modalDialog.querySelector("#qrManualInput")?.value);
  });

  if (navigator.mediaDevices?.getUserMedia) {
    navigator.mediaDevices
      .getUserMedia({ video: { facingMode: "environment" } })
      .then((stream) => {
        streamRef = stream;
        const vid = dom.modalDialog.querySelector("#qrVideo");
        const laser = dom.modalDialog.querySelector("#qrLaserLine");
        const statusEl = dom.modalDialog.querySelector("#qrCamStatus");
        if (!vid) {
          stopCamera();
          return;
        }
        vid.srcObject = stream;
        vid.style.display = "block";
        if (laser) laser.style.display = "block";
        if ("BarcodeDetector" in window) {
          const detector = new window.BarcodeDetector({ formats: ["qr_code"] });
          if (statusEl) statusEl.textContent = "Camera active — align QR code inside the laser frame...";
          scanInterval = setInterval(async () => {
            try {
              if (!vid || vid.readyState < 2) return;
              const codes = await detector.detect(vid);
              if (codes?.[0]?.rawValue) {
                applyScannedValue(codes[0].rawValue);
              }
            } catch {
              // Keep polling
            }
          }, 450);
        } else if (statusEl) {
          statusEl.textContent = "Camera preview active. Enter machine QR code manually below if auto-detect is unsupported.";
        }
      })
      .catch(() => {
        const statusEl = dom.modalDialog.querySelector("#qrCamStatus");
        if (statusEl) statusEl.textContent = "Camera permission not granted or unavailable. Paste machine QR code below.";
      });
  } else {
    const statusEl = dom.modalDialog.querySelector("#qrCamStatus");
    if (statusEl) statusEl.textContent = "Camera API unavailable on this device. Paste machine QR code below.";
  }
}

function openAiAssistantModal() {
  closeModal();
  dom.modalBackdrop.classList.remove("hidden");

  const renderChatBody = () => {
    const isDarkTheme = resolveEffectiveTheme(state.themePref) === "dark";
    dom.modalDialog.innerHTML = `
      <div class="row-between">
        <div>
          <h3 style="margin:0;">✨ WiFast AI Repair Assistant</h3>
          <div class="small muted">Instant diagnostics, price estimates, shop matching &amp; booking guidance</div>
        </div>
        <button id="aiCloseBtn" class="btn btn-outline btn-sm" type="button">Close</button>
      </div>
      <div class="chip-row mt-8">
        <button class="chip" data-ai-quick="PisoWiFi coinslot not crediting" type="button">PisoWiFi Coinslot</button>
        <button class="chip" data-ai-quick="How much for Aircon repair?" type="button">Aircon Estimate</button>
        <button class="chip" data-ai-quick="Buy spare router or coinslot" type="button">Shop Parts</button>
      </div>
      <div id="aiMsgList" class="card-inset mt-12" style="max-height:300px;overflow:auto;">
        ${state.aiAssistantMessages
          .map((m) => {
            const bubbleClass =
              m.role === "user"
                ? isDarkTheme
                  ? "ai-chat-bubble--dark"
                  : "ai-chat-bubble--light"
                : isDarkTheme
                ? "ai-chat-bubble--dark"
                : "ai-chat-bubble--light";
            const bgInline =
              m.role === "user"
                ? isDarkTheme
                  ? "#1e3a8a"
                  : "#e0ecff"
                : isDarkTheme
                ? "#0f172a"
                : "#ffffff";
            const textColorInline = isDarkTheme ? "#f8fafc" : "#0f172a";
            return `
          <div class="${bubbleClass}" style="margin-bottom:10px;padding:10px 12px;border-radius:10px;background:${bgInline};color:${textColorInline};border:1px solid var(--border);">
            <div class="small" style="color:${textColorInline};"><strong>${m.role === "user" ? "You" : "WiFast AI"}</strong></div>
            <div class="small mt-8" style="white-space:pre-line;color:${textColorInline};">${escapeHtml(m.text)}</div>
            ${
              m.suggestedAction && m.suggestedAction !== "NONE"
                ? `<div class="mt-8"><button class="btn btn-outline btn-sm" data-ai-act="${escapeHtml(m.suggestedAction)}" data-ai-cat="${escapeHtml(m.suggestedCategory || "")}" type="button">${
                    m.suggestedAction === "OPEN_SHOP"
                      ? "Open Parts Shop →"
                      : m.suggestedAction === "OPEN_ESTIMATOR"
                      ? "Open Cost Estimator →"
                      : "Book Repair →"
                  }</button></div>`
                : ""
            }
          </div>`;
          })
          .join("")}
      </div>
      <form id="aiPromptForm" class="row-gap mt-12">
        <input id="aiPromptInput" type="text" placeholder="Ask about a symptom, estimate, or PisoWiFi part..." style="flex:1;" required />
        <button class="btn btn-primary" type="submit">Ask AI</button>
      </form>
    `;

    const msgBox = dom.modalDialog.querySelector("#aiMsgList");
    if (msgBox) msgBox.scrollTop = msgBox.scrollHeight;

    dom.modalDialog.querySelector("#aiCloseBtn")?.addEventListener("click", closeModal);
    const sendPrompt = (text) => {
      const clean = String(text || "").trim();
      if (!clean) return;
      state.aiAssistantMessages.push({ role: "user", text: clean });
      const res = answerRepairAiAssistantQuery({
        prompt: clean,
        products: state.products,
        categories: state.categories,
        platformSettings: state.platformSettings
      });
      state.aiAssistantMessages.push({
        role: "assistant",
        text: res.replyText,
        suggestedAction: res.suggestedAction,
        suggestedCategory: res.suggestedCategory
      });
      renderChatBody();
    };

    dom.modalDialog.querySelectorAll("[data-ai-quick]").forEach((btn) => {
      btn.addEventListener("click", () => sendPrompt(btn.dataset.aiQuick));
    });
    dom.modalDialog.querySelectorAll("[data-ai-act]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const act = btn.dataset.aiAct;
        const cat = btn.dataset.aiCat;
        closeModal();
        if (act === "OPEN_SHOP") switchTab("shop");
        else if (act === "OPEN_ESTIMATOR") switchTab("estimator");
        else {
          if (cat) state.newReqDraft.category = cat;
          switchTab("new-request");
        }
      });
    });
    dom.modalDialog.querySelector("#aiPromptForm")?.addEventListener("submit", (ev) => {
      ev.preventDefault();
      const input = dom.modalDialog.querySelector("#aiPromptInput");
      sendPrompt(input?.value);
    });
  };

  renderChatBody();
}

function downloadPartnerQrPng(payload, filename, machineLabel) {
  const matrix = generateDeterministicQrMatrix(payload, 25);
  const n = matrix.length;
  const modulePx = 12;
  const quiet = 24;
  const labelHeight = 44;
  const width = n * modulePx + quiet * 2;
  const height = n * modulePx + quiet * 2 + labelHeight;
  const canvas = document.createElement("canvas");
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext("2d");
  if (!ctx) return false;
  ctx.fillStyle = "#ffffff";
  ctx.fillRect(0, 0, width, height);
  ctx.fillStyle = "#0f172a";
  for (let r = 0; r < n; r++) {
    for (let c = 0; c < n; c++) {
      if (matrix[r][c]) {
        ctx.fillRect(quiet + c * modulePx, quiet + r * modulePx, modulePx, modulePx);
      }
    }
  }
  ctx.font = "bold 14px sans-serif";
  ctx.textAlign = "center";
  ctx.fillText(String(machineLabel || "WiFast Machine QR").slice(0, 34), width / 2, n * modulePx + quiet + 22);
  ctx.font = "11px monospace";
  ctx.fillStyle = "#475569";
  ctx.fillText("Scan to book WiFast maintenance", width / 2, n * modulePx + quiet + 38);
  const dataUrl = canvas.toDataURL("image/png");
  const a = document.createElement("a");
  a.href = dataUrl;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  return true;
}

function renderPisoWifiPartnerCustomerTab() {
  const panel = document.getElementById("tab-pisowifi-partner");
  const uid = state.currentUser?.uid || "";
  const partner = state.myPartnerProfiles[0] || null;
  const partnerCode = partner?.partnerCode || generatePartnerCodeForUid(uid);
  const sharePct = Number(partner?.sharePercent ?? partner?.commissionSharePercent ?? 60);
  const totalSales = Number(partner?.totalSalesCentavos || 0);
  const earned = Number(partner?.totalShareCentavos ?? partner?.totalEarnedShareCentavos ?? partner?.totalPartnerShareCentavos ?? 0);
  const liability = Number(partner?.liabilityBalanceCentavos || 0);
  const highRisk = partner ? isPartnerHighRisk(partner) : false;
  const resetAtMs = Number(partner?.customerHistoryResetAtMillis || 0);
  const partnerHistoryRows = partner
    ? buildUnifiedPartnerHistory({
        salesLogs: state.myPartnerSalesLogs.filter((s) => !s.partnerId || s.partnerId === partner.id),
        payouts: state.myPartnerPayouts.filter((p) => !p.partnerId || p.partnerId === partner.id),
        collections: state.myPartnerCollections.filter((c) => !c.partnerId || c.partnerId === partner.id),
        resetAtMillis: resetAtMs
      })
    : [];
  const latestDatedRow = partnerHistoryRows.find((r) => Number(r.shareEarnedCentavos || 0) > 0) || partnerHistoryRows[0] || null;
  const historySummary = summarizePartnerHistory(partnerHistoryRows);
  const lastShareAmt = Number(partner?.lastShareAmountCentavos ?? latestDatedRow?.shareEarnedCentavos ?? 0);
  const lastSharePct = Number(partner?.lastSharePercent ?? latestDatedRow?.sharePercent ?? sharePct);
  const lastShareDateMs = Number(partner?.lastShareDateMillis ?? latestDatedRow?.dateMillis ?? 0);
  const monthlyGrossSalesPesos = Math.max(0, (Number(state.roiDailyNetPesos) || 0) * 30);
  const roi = computeRoiBreakEven({
    machineCostPesos: Number(state.roiInvestmentPesos) || 18000,
    monthlyGrossSalesPesos,
    sharePercent: sharePct
  });
  const machineName = state.qrGenMachineName || "PisoWiFi Unit #1";
  const machinePayload =
    state.qrGenPayload ||
    `${APP_INVITE_BASE_URL}/?type=repair&qr=${encodeURIComponent(`${partnerCode}-${machineName.replace(/\s+/g, "-").toUpperCase()}`)}&model=${encodeURIComponent(machineName)}&cat=${encodeURIComponent(state.qrGenCategory || REPAIR_CATEGORIES[1])}`;

  panel.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <div class="row-between">
          <h3>📡 PisoWiFi Partner Hub</h3>
          <span class="pill pill-info mono">${escapeHtml(partnerCode)}</span>
        </div>
        ${
          partner
            ? `
          <div class="row-gap mt-8">
            <span class="pill pill-emerald">Tier: ${escapeHtml(computePartnerTier(totalSales))}</span>
            <span class="pill pill-info">Share: ${sharePct}%</span>
            <span class="pill ${String(partner.status || "ACTIVE").toUpperCase() === "PENDING" ? "pill-warn" : highRisk ? "pill-red" : "pill-emerald"}">${
              String(partner.status || "ACTIVE").toUpperCase() === "PENDING"
                ? "⏳ Application Pending"
                : highRisk
                ? "⚠ High-Risk Threshold"
                : "✓ Active Good Standing"
            }</span>
          </div>
          <div class="kpi-grid mt-12">
            <div class="kpi-box"><div class="kpi-value">${escapeHtml(formatCentavos(totalSales))}</div><div class="kpi-label">Total Sales</div></div>
            <div class="kpi-box"><div class="kpi-value">${escapeHtml(formatCentavos(earned))}</div><div class="kpi-label">Partner Share (${sharePct}%)</div></div>
            <div class="kpi-box"><div class="kpi-value">${escapeHtml(formatCentavos(lastShareAmt))}</div><div class="kpi-label">Latest Share (${lastSharePct}%) • ${escapeHtml(lastShareDateMs ? formatShortDate(lastShareDateMs) : "Pending")}</div></div>
            <div class="kpi-box"><div class="kpi-value">${escapeHtml(formatCentavos(liability))}</div><div class="kpi-label">Liability Balance</div></div>
          </div>
          <div class="card-inset mt-12">
            <div class="row-between">
              <strong>📜 Partner Agreement</strong>
              ${
                partner.agreementAccepted
                  ? `<span class="pill pill-emerald">Accepted</span>`
                  : `<button id="custAcceptPartnerAgrBtn" class="btn btn-primary btn-sm" type="button">Accept Agreement</button>`
              }
            </div>
            <p class="small muted mt-8">${escapeHtml(PISOWIFI_PARTNER_AGREEMENT_TEXT)}</p>
          </div>
          `
            : `
          <p class="small muted mt-8">Partner Code <strong class="mono">${escapeHtml(partnerCode)}</strong> is reserved for you. Join the PisoWiFi Partner Network below to unlock fleet monitoring, revenue share, and technician-scannable QR maintenance tags.</p>
          <form id="custApplyPartnerForm" class="card-inset mt-12">
            <strong>🤝 Join PisoWiFi Partner Network</strong>
            <div class="form-grid mt-8">
              <label>
                Service City / Barangay *
                <input id="custPartnerCity" type="text" value="${escapeHtml(state.userProfile?.city || "")}" placeholder="e.g., Quezon City" required />
              </label>
              <label>
                Machine Count / Fleet Notes
                <input id="custPartnerNotes" type="text" placeholder="e.g., 3 PisoWiFi vendo units in barangay hub" />
              </label>
            </div>
            <button id="custApplyPartnerBtn" class="btn btn-emerald btn-sm mt-8" type="submit">Apply as PisoWiFi Partner</button>
          </form>
          <div class="card-inset mt-12">
            <strong>📜 PisoWiFi Partner Terms Summary</strong>
            <p class="small muted mt-8">${escapeHtml(PISOWIFI_PARTNER_AGREEMENT_TEXT)}</p>
          </div>
          `
        }
      </div>

      <div class="card">
        <h3>📱 Machine QR Code Generator</h3>
        <p class="small muted">Generate downloadable PNG or SVG QR stickers for your PisoWiFi units so technicians can scan and log maintenance instantly.</p>
        <div class="form-grid mt-8">
          <label>
            Machine Label / ID
            <input id="qrGenNameInput" type="text" value="${escapeHtml(machineName)}" placeholder="e.g., Brgy-SanJose-Unit-1" />
          </label>
          <label>
            Service Category
            <select id="qrGenCatSelect">
              ${getAvailableCategories()
                .map((c) => `<option value="${escapeHtml(c)}" ${state.qrGenCategory === c ? "selected" : ""}>${escapeHtml(c)}</option>`)
                .join("")}
            </select>
          </label>
        </div>
        <div class="row-between mt-12">
          <div id="partnerQrPreviewBox" class="qr-card-frame">
            ${renderQrSvg(machinePayload, 148)}
            <span class="small mono">${escapeHtml(machineName)}</span>
          </div>
          <div style="flex:1;padding-left:14px;">
            <div class="small muted">Encoded Machine Tag:</div>
            <div class="mono small mt-8" style="word-break:break-all;">${escapeHtml(machinePayload)}</div>
            <div class="row-gap mt-12">
              <button id="qrGenRefreshBtn" class="btn btn-primary btn-sm" type="button">Generate QR</button>
              <button id="qrGenDownloadPngBtn" class="btn btn-emerald btn-sm" type="button">Download PNG</button>
              <button id="qrGenDownloadBtn" class="btn btn-outline btn-sm" type="button">Download SVG</button>
              <button id="qrGenTestRepairBtn" class="btn btn-outline btn-sm" type="button">Book via QR</button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="grid-2 mt-12">
      <div class="card">
        <h3>🔄 Recurring Maintenance Scheduler</h3>
        <form id="recurringRepairForm" class="form-grid mt-8">
          <label>
            Machine / Device Model *
            <input id="recDeviceModel" type="text" placeholder="e.g., Orange Pi PisoWiFi Unit #2" required />
          </label>
          <label>
            Machine QR / Code
            <input id="recMachineCode" type="text" value="${escapeHtml(partnerCode)}-U1" placeholder="WFP-..." />
          </label>
          <label>
            Frequency
            <select id="recFrequency">
              <option value="MONTHLY">Monthly Maintenance</option>
              <option value="QUARTERLY">Quarterly Deep Service</option>
            </select>
          </label>
          <label>
            Next Due Date *
            <input id="recDueDate" type="date" value="${new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10)}" required />
          </label>
          <label>
            City / Area *
            <input id="recCity" type="text" value="${escapeHtml(state.userProfile?.city || "")}" required />
          </label>
          <label>
            Contact Phone *
            <input id="recPhone" type="tel" value="${escapeHtml(state.userProfile?.phone || "")}" required />
          </label>
          <button id="recSaveBtn" class="btn btn-primary btn-sm" type="submit">Schedule Recurring Service</button>
        </form>
        <div class="mt-12">
          ${
            state.recurringRepairs.length === 0
              ? `<p class="small muted">No recurring schedules configured yet.</p>`
              : state.recurringRepairs
                  .map(
                    (rec) => `
                  <div class="card-inset">
                    <div class="row-between">
                      <div>
                        <strong>${escapeHtml(rec.deviceModel)}</strong>
                        <span class="pill pill-info">${escapeHtml(rec.frequency)}</span>
                        ${rec.machineCode ? `<span class="pill pill-neutral mono">${escapeHtml(rec.machineCode)}</span>` : ""}
                      </div>
                      <div class="row-gap">
                        <button class="btn btn-outline btn-sm" data-book-rec="${escapeHtml(rec.id)}" type="button">Book Now</button>
                        <button class="btn btn-danger btn-sm" data-del-rec="${escapeHtml(rec.id)}" type="button">Delete</button>
                      </div>
                    </div>
                    <div class="small muted mt-8">📍 ${escapeHtml(rec.cityArea)} • Next due: ${escapeHtml(new Date(Number(rec.nextDueDateMillis || Date.now())).toLocaleDateString())}</div>
                  </div>`
                  )
                  .join("")
          }
        </div>
      </div>

      <div class="card">
        <h3>📈 Partner ROI Break-Even Calculator</h3>
        <div class="form-grid mt-8">
          <label>
            Unit Setup Investment (₱)
            <input id="custRoiInv" type="number" min="1000" value="${escapeHtml(state.roiInvestmentPesos)}" />
          </label>
          <label>
            Est. Daily Gross Coin Revenue (₱)
            <input id="custRoiDaily" type="number" min="50" value="${escapeHtml(state.roiDailyNetPesos)}" />
          </label>
        </div>
        <div class="kpi-grid mt-12">
          <div class="kpi-box"><div class="kpi-value">${roi.paybackMonths > 0 ? `${roi.paybackMonths} mo` : "—"}</div><div class="kpi-label">Break-Even Months</div></div>
          <div class="kpi-box"><div class="kpi-value">₱${escapeHtml(Number(roi.monthlyNetSharePesos || 0).toFixed(0))}</div><div class="kpi-label">Est. Monthly Net (${sharePct}%)</div></div>
          <div class="kpi-box"><div class="kpi-value">${escapeHtml(roi.annualRoiPercent)}%</div><div class="kpi-label">Est. Annual ROI</div></div>
        </div>
      </div>
    </div>

    ${
      partner
        ? `
      <div class="card mt-12" id="custPartnerHistoryCard">
        <div class="row-between">
          <div>
            <h3 style="margin:0;">📜 ${escapeHtml(t("partnerHistoryHeading"))} (${partnerHistoryRows.length})</h3>
            <p class="small muted">${resetAtMs > 0 ? `Showing entries since reset on ${escapeHtml(formatShortDate(resetAtMs))}.` : escapeHtml(t("partnerHistorySub"))}</p>
          </div>
          <button id="custResetPartnerHistoryBtn" class="btn btn-danger btn-sm" type="button">${escapeHtml(t("resetHistoryBtn"))}</button>
        </div>
        <div class="history-summary-strip">
          <div class="history-summary-box">
            <span class="small muted">${escapeHtml(t("totalGrossAmount"))}</span>
            <strong>${escapeHtml(formatCentavos(historySummary.totalGrossCentavos))}</strong>
          </div>
          <div class="history-summary-box">
            <span class="small muted">${escapeHtml(t("totalAmountShared"))}</span>
            <strong style="color:#6EE7B7;">${escapeHtml(formatCentavos(historySummary.totalSharedCentavos))}</strong>
          </div>
          <div class="history-summary-box">
            <span class="small muted">${escapeHtml(t("totalBillsDeducted"))}</span>
            <strong>${escapeHtml(formatCentavos(historySummary.totalBillsCentavos))}</strong>
          </div>
        </div>
        <div style="overflow-x:auto;" class="mt-8">
          <table style="width:100%;border-collapse:collapse;font-size:0.84rem;">
            <thead>
              <tr style="border-bottom:1px solid var(--border);text-align:left;color:#94A3B8;">
                <th style="padding:8px;">${escapeHtml(t("colDate"))}</th>
                <th style="padding:8px;">${escapeHtml(t("colType"))}</th>
                <th style="padding:8px;">${escapeHtml(t("colGrossAmount"))}</th>
                <th style="padding:8px;">${escapeHtml(t("colBills"))}</th>
                <th style="padding:8px;">${escapeHtml(t("colSharePct"))}</th>
                <th style="padding:8px;">${escapeHtml(t("colAmountShared"))}</th>
                <th style="padding:8px;">${escapeHtml(t("colDetailsNotes"))}</th>
              </tr>
            </thead>
            <tbody>
              ${
                partnerHistoryRows.length === 0
                  ? `<tr><td colspan="7" class="muted" style="padding:12px;">${escapeHtml(t("noPartnerHistoryMsg"))}</td></tr>`
                  : partnerHistoryRows
                      .slice(0, 30)
                      .map((row) => {
                        const grossVal = Number(row.grossCentavos ?? row.grossSalesCentavos ?? 0);
                        const sharedVal = Number(row.shareAmountCentavos ?? row.shareEarnedCentavos ?? 0);
                        const rowType = row.type || row.kind || "";
                        const rowLabel = row.typeLabel || row.label || rowType;
                        return `
                    <tr style="border-bottom:1px solid rgba(148,163,184,0.12);">
                      <td style="padding:8px;">${escapeHtml(formatShortDate(row.dateMillis))}</td>
                      <td style="padding:8px;"><span class="pill ${rowType === "PAYOUT" ? "pill-emerald" : rowType === "COLLECTION" ? "pill-info" : rowType === "SHARE_RATE" || rowType === "RATE_UPDATE" ? "pill-warn" : "pill-neutral"}">${escapeHtml(rowLabel)}</span></td>
                      <td style="padding:8px;"><strong>${grossVal > 0 ? escapeHtml(formatCentavos(grossVal)) : "₱0.00"}</strong></td>
                      <td style="padding:8px;">${row.billsCentavos > 0 ? escapeHtml(formatCentavos(row.billsCentavos)) : "₱0.00"}</td>
                      <td style="padding:8px;"><strong>${escapeHtml(row.sharePercent)}%</strong></td>
                      <td style="padding:8px;"><strong style="color:#6EE7B7;">${sharedVal > 0 ? escapeHtml(formatCentavos(sharedVal)) : rowType === "SHARE_RATE" || rowType === "RATE_UPDATE" ? "Rate Updated" : "₱0.00"}</strong></td>
                      <td style="padding:8px;" class="small muted">${escapeHtml(row.notes || "—")}${row.actorName ? ` • ${escapeHtml(row.actorName)}` : ""}</td>
                    </tr>`;
                      })
                      .join("")
              }
            </tbody>
          </table>
        </div>
      </div>`
        : ""
    }
  `;

  panel.querySelector("#custResetPartnerHistoryBtn")?.addEventListener("click", async () => {
    if (!partner) return;
    if (!window.confirm("Reset your Partner Share & Payout history view? You can clear old entries from your dashboard.")) return;
    try {
      await resetCustomerPartnerHistory(partner);
      showToast("Customer partner history has been reset.");
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Reset History"), true);
    }
  });

  panel.querySelector("#custApplyPartnerForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#custApplyPartnerBtn");
    btn.disabled = true;
    try {
      const code = await applyForPisoWifiPartner({
        userProfile: state.userProfile,
        cityArea: panel.querySelector("#custPartnerCity")?.value || "",
        notes: panel.querySelector("#custPartnerNotes")?.value || "",
        partnerDepartments: state.partnerDepartments || [],
        branches: state.branches || [],
        partnerManagers: state.allManagers || []
      });
      showToast(`PisoWiFi Partner application (${code}) submitted for approval!`);
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Partner Application"), true);
      btn.disabled = false;
    }
  });

  panel.querySelector("#custAcceptPartnerAgrBtn")?.addEventListener("click", async () => {
    if (!partner) return;
    try {
      await acceptPartnerAgreement(partner);
      showToast("PisoWiFi Partner Agreement accepted!");
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Partner Agreement"), true);
    }
  });

  panel.querySelector("#qrGenRefreshBtn")?.addEventListener("click", () => {
    state.qrGenMachineName = panel.querySelector("#qrGenNameInput")?.value || "PisoWiFi Unit #1";
    state.qrGenCategory = panel.querySelector("#qrGenCatSelect")?.value || REPAIR_CATEGORIES[1];
    const cleanSlug = state.qrGenMachineName.trim().replace(/\s+/g, "-").toUpperCase();
    state.qrGenPayload = `${APP_INVITE_BASE_URL}/?type=repair&qr=${encodeURIComponent(`${partnerCode}-${cleanSlug}`)}&model=${encodeURIComponent(state.qrGenMachineName)}&cat=${encodeURIComponent(state.qrGenCategory)}`;
    renderPisoWifiPartnerCustomerTab();
  });

  panel.querySelector("#qrGenDownloadPngBtn")?.addEventListener("click", () => {
    const ok = downloadPartnerQrPng(
      machinePayload,
      `${partnerCode}-machine-qr.png`,
      panel.querySelector("#qrGenNameInput")?.value || machineName
    );
    if (ok) showToast("PNG QR code sticker downloaded!");
  });

  panel.querySelector("#qrGenDownloadBtn")?.addEventListener("click", () => {
    const svg = renderQrSvg(machinePayload, 320);
    const blob = new Blob([svg], { type: "image/svg+xml" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `${partnerCode}-machine-qr.svg`;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  });

  panel.querySelector("#qrGenTestRepairBtn")?.addEventListener("click", () => {
    const cleanSlug = (panel.querySelector("#qrGenNameInput")?.value || machineName).trim().replace(/\s+/g, "-").toUpperCase();
    state.newReqDraft.qrMachineCode = `${partnerCode}-${cleanSlug}`;
    state.newReqDraft.deviceModel = panel.querySelector("#qrGenNameInput")?.value || machineName;
    state.newReqDraft.category = panel.querySelector("#qrGenCatSelect")?.value || REPAIR_CATEGORIES[1];
    switchTab("new-request");
  });

  panel.querySelector("#recurringRepairForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#recSaveBtn");
    btn.disabled = true;
    try {
      const dueStr = panel.querySelector("#recDueDate").value;
      await saveRecurringRepair(null, {
        deviceModel: panel.querySelector("#recDeviceModel").value,
        machineCode: panel.querySelector("#recMachineCode").value,
        category: "Pisowifi Repair",
        frequency: panel.querySelector("#recFrequency").value,
        nextDueDateMillis: dueStr ? Date.parse(dueStr) : Date.now() + 30 * 86_400_000,
        cityArea: panel.querySelector("#recCity").value,
        fullAddress: state.userProfile?.address || panel.querySelector("#recCity").value,
        contactPhone: panel.querySelector("#recPhone").value,
        active: true
      });
      showToast("Recurring maintenance schedule saved!");
    } catch (err) {
      showToast(formatActionableErrorWithNextStep(err, "Recurring Schedule"), true);
    } finally {
      btn.disabled = false;
    }
  });

  panel.querySelectorAll("[data-del-rec]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      try {
        await deleteRecurringRepair(btn.dataset.delRec);
        showToast("Recurring schedule removed.");
      } catch (err) {
        showToast(formatActionableErrorWithNextStep(err, "Delete Schedule"), true);
      }
    });
  });

  panel.querySelectorAll("[data-book-rec]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const rec = state.recurringRepairs.find((r) => r.id === btn.dataset.bookRec);
      if (!rec) return;
      state.newReqDraft.deviceModel = rec.deviceModel;
      state.newReqDraft.category = rec.category || "Pisowifi Repair";
      state.newReqDraft.qrMachineCode = rec.machineCode || "";
      state.newReqDraft.cityArea = rec.cityArea || state.newReqDraft.cityArea;
      state.newReqDraft.fullAddress = rec.fullAddress || state.newReqDraft.fullAddress;
      state.newReqDraft.contactPhone = rec.contactPhone || state.newReqDraft.contactPhone;
      state.newReqDraft.recurringRepairId = rec.id;
      state.newReqDraft.problemDescription = `Scheduled ${rec.frequency || "MONTHLY"} recurring maintenance checkup.`;
      switchTab("new-request");
    });
  });

  panel.querySelector("#custRoiInv")?.addEventListener("input", (ev) => {
    state.roiInvestmentPesos = Number(ev.target.value) || 0;
    renderPisoWifiPartnerCustomerTab();
    const el = panel.querySelector("#custRoiInv");
    if (el) el.focus();
  });
  panel.querySelector("#custRoiDaily")?.addEventListener("input", (ev) => {
    state.roiDailyNetPesos = Number(ev.target.value) || 0;
    renderPisoWifiPartnerCustomerTab();
    const el = panel.querySelector("#custRoiDaily");
    if (el) el.focus();
  });
}

function getStorefrontBannersList() {
  return state.storefrontBanners.length > 0
    ? state.storefrontBanners
    : [
        {
          title: "WiFast Verified Repair & PisoWiFi Hub",
          subtitle: "Same-day PisoWiFi, Tubig Vendo, Aircon, Phone & PC technician dispatch",
          imageUrl: "/hero-repair-hub.svg",
          ctaLabel: "Book a Repair"
        },
        {
          title: "30-Day Service Warranty & Quality Check",
          subtitle: "Transparent quotations, 5-step tracker, and stage satisfaction surveys",
          imageUrl: "/hero-repair-hub.svg",
          ctaLabel: "Browse Shop"
        }
      ];
}

function updateFrontBannerSlidePosition(bannersLength, animate = true) {
  const track = dom.frontBannerTrack;
  if (!track || bannersLength <= 0) return;
  track.style.transition = animate ? "transform 0.65s cubic-bezier(0.22, 1, 0.36, 1)" : "none";
  track.style.transform = `translateX(-${state.storefrontCarouselIdx * 100}%)`;
  if (dom.frontBannerDots) {
    const activeDotIdx = state.storefrontCarouselIdx % bannersLength;
    dom.frontBannerDots.querySelectorAll("[data-banner-dot]").forEach((dot, i) => {
      dot.classList.toggle("active", i === activeDotIdx);
    });
  }
}

function renderPublicStorefront() {
  if (!dom.frontStoreView) return;
  const banners = getStorefrontBannersList();
  const loopSlides = [...banners, banners[0]];

  if (dom.frontBannerTrack) {
    dom.frontBannerTrack.innerHTML = loopSlides
      .map((b) => {
        const bannerImg = b.imageBase64 || b.imageUrl || "/hero-repair-hub.svg";
        return `
      <div class="front-banner-slide">
        <div style="flex:1;min-width:220px;">
          <strong style="font-size:1.1rem;">${escapeHtml(b.title || "WiFast Repair Hub")}</strong>
          <div class="small muted mt-8">${escapeHtml(b.subtitle || b.body || "")}</div>
          <button class="btn btn-emerald btn-sm fs-banner-cta mt-12" type="button">${escapeHtml(b.ctaLabel || "Get Started")}</button>
        </div>
        <img src="${escapeHtml(bannerImg)}" alt="${escapeHtml(b.title || "WiFast Promo Banner")}" />
      </div>`;
      })
      .join("");
    state.storefrontCarouselIdx = state.storefrontCarouselIdx % banners.length;
    updateFrontBannerSlidePosition(banners.length, false);
    dom.frontBannerTrack.querySelectorAll(".fs-banner-cta").forEach((btn) => {
      btn.addEventListener("click", () => showAuthScreen());
    });
    if (!dom.frontBannerTrack.dataset.loopBound) {
      dom.frontBannerTrack.dataset.loopBound = "1";
      dom.frontBannerTrack.addEventListener("transitionend", () => {
        const listLen = getStorefrontBannersList().length;
        if (state.storefrontCarouselIdx >= listLen) {
          state.storefrontCarouselIdx = 0;
          updateFrontBannerSlidePosition(listLen, false);
          void dom.frontBannerTrack.offsetWidth;
        }
      });
    }
  }
  if (dom.frontBannerDots) {
    dom.frontBannerDots.innerHTML = banners
      .map(
        (_, i) => `<button class="front-banner-dot ${i === (state.storefrontCarouselIdx % banners.length) ? "active" : ""}" data-banner-dot="${i}" type="button" aria-label="Slide ${i + 1}"></button>`
      )
      .join("");
    dom.frontBannerDots.querySelectorAll("[data-banner-dot]").forEach((btn) => {
      btn.addEventListener("click", () => {
        state.storefrontCarouselIdx = Number(btn.dataset.bannerDot) || 0;
        updateFrontBannerSlidePosition(banners.length, true);
      });
    });
  }

  if (dom.frontProductsGrid) {
    const prods = state.storefrontProducts.slice(0, 50);
    dom.frontProductsGrid.innerHTML = prods.length === 0
      ? `<div class="card"><p class="muted small">Sign in to explore live Parts &amp; PisoWiFi hardware inventory.</p></div>`
      : prods
          .map((p) => {
            const imgSrc = p.imageBase64 || p.imageUrl || p.photoBase64 || "";
            return `
          <div class="card">
            ${
              imgSrc
                ? `<img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7" data-lazy-src="${escapeHtml(imgSrc)}" alt="${escapeHtml(p.name)}" class="front-product-img" />`
                : `<div class="front-product-img" style="display:grid;place-items:center;font-size:2rem;">📦</div>`
            }
            <span class="pill pill-info">${escapeHtml(p.category || "Parts")}</span>
            <h4 class="mt-8" style="margin-bottom:4px;">${escapeHtml(p.name)}</h4>
            <div class="mono" style="font-weight:700;color:var(--primary);">${escapeHtml(formatCentavos(p.priceCentavos))}</div>
            <p class="small muted mt-8">${escapeHtml((p.description || "").slice(0, 110))}</p>
            <button class="btn btn-primary btn-sm mt-8" data-fs-product="${escapeHtml(p.id)}" type="button">${escapeHtml(t("orderDetailsBtn"))}</button>
          </div>`;
          })
          .join("");
    observeLazyImages(dom.frontProductsGrid);

    dom.frontProductsGrid.querySelectorAll("[data-fs-product]").forEach((btn) => {
      btn.addEventListener("click", () => {
        state.pendingProductId = btn.dataset.fsProduct;
        state.pendingDeepLinkType = "product";
        showAuthScreen();
      });
    });
  }

  if (dom.fsBranchCountNote) {
    const activeCount = state.storefrontBranches.filter((b) => b.active !== false).length;
    dom.fsBranchCountNote.textContent =
      activeCount > 0
        ? `${activeCount} active regional branch${activeCount === 1 ? "" : "es"} • Synced across Android & Web.`
        : "Synced across Android & Web.";
  }
}

function startStorefrontCarousel() {
  if (state.storefrontCarouselTimer) clearInterval(state.storefrontCarouselTimer);
  state.storefrontCarouselTimer = setInterval(() => {
    if (dom.frontStoreView?.classList.contains("hidden")) return;
    const count = getStorefrontBannersList().length;
    if (count <= 1) return;
    if (state.storefrontCarouselIdx >= count) {
      state.storefrontCarouselIdx = 0;
      updateFrontBannerSlidePosition(count, false);
      void dom.frontBannerTrack?.offsetWidth;
    }
    state.storefrontCarouselIdx += 1;
    updateFrontBannerSlidePosition(count, true);
  }, 2600);
}

function showPublicStorefrontScreen() {
  state.visitorSurface = "STOREFRONT";
  dom.workspaceView.classList.add("hidden");
  dom.rolePickerView.classList.add("hidden");
  dom.authView.classList.add("hidden");
  dom.frontStoreView?.classList.remove("hidden");
  renderPublicStorefront();
  syncGoogleAdSense();
  syncVisitorPresence("ONLINE");
}

function showAuthScreen() {
  state.visitorSurface = "AUTH";
  dom.frontStoreView?.classList.add("hidden");
  dom.workspaceView.classList.add("hidden");
  dom.rolePickerView.classList.add("hidden");
  dom.authView.classList.remove("hidden");
  syncGoogleAdSense();
  syncVisitorPresence("ONLINE");
}

function renderRolePicker() {
  const user = state.currentUser;
  if (!user || !dom.rolePickerCard) return;

  const { isPrimaryAdmin, isCoAdmin, isAdmin, isManager, isPartnerManager, isPartnerCollector, myManagerRecord } = state.roleAuth;
  const mgrStatus = myManagerRecord?.status || "";
  const userName = state.userProfile?.displayName || user.displayName || user.email?.split("@")[0] || "WiFast User";
  const userEmail = user.email || "";

  const colStatus = String(state.roleAuth.myCollectorRecord?.status || "").toUpperCase();

  let statusBadgeHtml = "";
  if (isPrimaryAdmin) {
    statusBadgeHtml = `<span class="pill pill-success">Primary Admin Recognized (a27glenn@gmail.com)</span>`;
  } else if (isCoAdmin) {
    statusBadgeHtml = `<span class="pill pill-success">Authorized Co-Admin</span>`;
  } else if (isPartnerManager) {
    statusBadgeHtml = `<span class="pill pill-emerald">Authorized PisoWiFi Partner Manager</span>`;
  } else if (isPartnerCollector) {
    statusBadgeHtml = `<span class="pill pill-emerald">Authorized PisoWiFi Collector Staff</span>`;
  } else if (colStatus === "PENDING") {
    statusBadgeHtml = `<span class="pill pill-warning">Partner Collector Hire Pending Admin Approval</span>`;
  } else if (isManager) {
    statusBadgeHtml = `<span class="pill pill-info">Authorized Operations Manager</span>`;
  } else if (mgrStatus === "PENDING") {
    statusBadgeHtml = `<span class="pill pill-warning">Manager Application Pending Approval</span>`;
  }

  const managerBadgeText =
    isManager || isAdmin
      ? "Active Operations Manager"
      : mgrStatus === "PENDING"
      ? "Pending Approval"
      : mgrStatus === "SUSPENDED"
      ? "Suspended"
      : "Apply / Sign In";
  const managerBadgeClass =
    isManager || isAdmin
      ? "pill-success"
      : mgrStatus === "PENDING"
      ? "pill-warning"
      : mgrStatus === "SUSPENDED"
      ? "pill-danger"
      : "pill-info";

  const adminBadgeText = isPrimaryAdmin
    ? "Primary Admin"
    : isCoAdmin
    ? "Co-Admin"
    : isAdmin
    ? "Admin"
    : isPartnerManager
    ? "Partner Manager"
    : isPartnerCollector
    ? "Collector Staff"
    : isManager
    ? "Manager"
    : "Authorized Staff Only";

  const canDismissPopup = !dom.workspaceView.classList.contains("hidden");
  const activeMode = canDismissPopup ? state.workspaceMode : "";

  dom.rolePickerCard.innerHTML = `
    <div class="row-between mb-8">
      <span class="pill pill-info">${escapeHtml(t("langLabel"))}</span>
      <div class="row-gap">
        <select id="rolePickerLangSelect" class="lang-select" aria-label="Language">
          ${SUPPORTED_LANGUAGES.map((l) => `<option value="${l.code}" ${state.langPref === l.code ? "selected" : ""}>🌐 ${l.shortLabel} • ${l.label}</option>`).join("")}
        </select>
        ${
          canDismissPopup
            ? `<button id="rolePickerCloseBtn" class="btn btn-outline btn-sm" type="button" aria-label="Close Workspace Picker">✕ Close</button>`
            : ""
        }
      </div>
    </div>
    <div class="auth-hero">
      <img src="/icon.svg" alt="WiFast Repair Hub Logo" class="brand-logo" />
      <div style="flex:1;">
        <h2 style="margin:0;">Welcome, ${escapeHtml(userName)}</h2>
        ${userEmail ? `<div class="muted small mt-8">${escapeHtml(userEmail)}</div>` : ""}
        ${statusBadgeHtml ? `<div class="mt-8">${statusBadgeHtml}</div>` : ""}
      </div>
    </div>

    <p id="rolePickerHeading" style="margin:0 0 14px;font-weight:600;">${escapeHtml(t("rolePickerPrompt"))}</p>

    ${
      state.rolePickerError
        ? `<div class="banner error" style="margin-bottom:14px;">${escapeHtml(state.rolePickerError)}</div>`
        : ""
    }

    <div style="display:flex;flex-direction:column;gap:12px;">
      <button class="role-card ${activeMode === "CUSTOMER" ? "active-workspace" : ""}" id="pickRoleCustomer" ${state.roleBusy ? "disabled" : ""} type="button">
        <div class="role-icon-box">👤</div>
        <div style="flex:1;">
          <div class="row-between">
            <strong>Customer</strong>
            <span class="pill pill-info">Customers</span>
          </div>
          <div class="muted small mt-8">Submit repair requests, explore verified technicians &amp; product shop, approve quotes &amp; pay.</div>
        </div>
      </button>

      <button class="role-card ${activeMode === "TECHNICIAN" ? "active-workspace" : ""}" id="pickRoleTechnician" ${state.roleBusy ? "disabled" : ""} type="button">
        <div class="role-icon-box">👷</div>
        <div style="flex:1;">
          <div class="row-between">
            <strong>Technician</strong>
            <span class="pill pill-success">Apply / Sign In</span>
          </div>
          <div class="muted small mt-8">Apply or log in as a technician, toggle Active/Offline status, view job pins, quote &amp; complete repairs.</div>
        </div>
      </button>

      <button class="role-card ${activeMode === "MANAGER" ? "active-workspace" : ""}" id="pickRoleManager" ${state.roleBusy ? "disabled" : ""} type="button">
        <div class="role-icon-box">🧑‍💼</div>
        <div style="flex:1;">
          <div class="row-between">
            <strong>Operations Manager</strong>
            <span class="pill ${managerBadgeClass}">${escapeHtml(managerBadgeText)}</span>
          </div>
          <div class="muted small mt-8">
            ${
              isManager || isAdmin
                ? "Authorized Operations Manager workspace for Repairs, Technicians &amp; Shop."
                : isPartnerManager
                ? "Your account is assigned to PisoWiFi Partner Manager (separate workspace below)."
                : "First-time sign in? Click here to apply as an Operations Manager with your contact number."
            }
          </div>
        </div>
      </button>

      ${
        isPartnerManager || isAdmin
          ? `
        <button class="role-card ${activeMode === "PARTNER_MANAGER" ? "active-workspace" : ""}" id="pickRolePartnerManager" ${state.roleBusy ? "disabled" : ""} type="button">
          <div class="role-icon-box">📡</div>
          <div style="flex:1;">
            <div class="row-between">
              <strong>PisoWiFi Partner Manager</strong>
              <span class="pill pill-emerald">Partners Only</span>
            </div>
            <div class="muted small mt-8">Dedicated workspace exclusively for PisoWiFi Business Partners, collectors, collection schedules &amp; dated shares.</div>
          </div>
        </button>`
          : ""
      }

      ${
        isPartnerCollector || isAdmin
          ? `
        <button class="role-card ${activeMode === "PARTNER_COLLECTOR" ? "active-workspace" : ""}" id="pickRolePartnerCollector" ${state.roleBusy ? "disabled" : ""} type="button">
          <div class="role-icon-box">🪙</div>
          <div style="flex:1;">
            <div class="row-between">
              <strong>Partner Collector Staff</strong>
              <span class="pill pill-emerald">Coin Collections</span>
            </div>
            <div class="muted small mt-8">Dedicated staff workspace to collect PisoWiFi coins on scheduled dates and report gross sales, bills &amp; partner shares.</div>
          </div>
        </button>`
          : ""
      }

      ${
        state.showApplyManagerForm && !isManager && !isPartnerManager && !isAdmin
          ? `
        <form id="applyManagerPickerForm" class="card-inset">
          <h3>${mgrStatus === "PENDING" ? "Manager Application Pending Review" : "Apply as Operations Manager"}</h3>
          <p class="muted small">
            ${
              mgrStatus === "PENDING"
                ? `Your Manager request (${escapeHtml(userEmail)}) has been sent to the WiFast Administrator. You can continue as Customer while waiting.`
                : "Provide your contact number and department/branch details. Admin will review and activate your Manager account."
            }
          </p>
          <div class="form-grid mt-12">
            <label>
              Full Name *
              <input id="applyMgrName" type="text" value="${escapeHtml(myManagerRecord?.displayName || userName)}" required />
            </label>
            <label>
              Contact Number *
              <input id="applyMgrPhone" type="tel" value="${escapeHtml(myManagerRecord?.phone || state.userProfile?.phone || "")}" placeholder="0917 123 4567" required />
            </label>
          </div>
          <label class="mt-8">
            Branch / Department Preference
            <input id="applyMgrNotes" type="text" value="${escapeHtml(myManagerRecord?.notes || "")}" placeholder="e.g., Cebu Operations / Field Dispatch" />
          </label>
          <button id="applyMgrSubmitBtn" class="btn btn-emerald mt-12" ${state.roleBusy ? "disabled" : ""} type="submit">
            ${mgrStatus === "PENDING" ? "Update Pending Application" : "Submit Manager Application"}
          </button>
        </form>`
          : ""
      }

      <button class="role-card ${activeMode === "ADMIN" ? "active-workspace" : ""}" id="pickRoleAdmin" ${state.roleBusy ? "disabled" : ""} type="button">
        <div class="role-icon-box">🛡️</div>
        <div style="flex:1;">
          <div class="row-between">
            <strong>Admin</strong>
            <span class="pill ${isAdmin || isManager || isPartnerManager ? "pill-success" : "pill-warning"}">${escapeHtml(adminBadgeText)}</span>
          </div>
          <div class="muted small mt-8">For Primary Admin (a27glenn@gmail.com), Co-Admins, and Managers to manage operations.</div>
        </div>
      </button>
    </div>

    <button id="rolePickerSignOutBtn" class="btn btn-outline btn-lg mt-16" type="button">
      ${escapeHtml(t("useDiffGoogleBtn"))}
    </button>
    <p class="muted small mt-12" style="text-align:center;">Protected by WiFast Role-Based Security.</p>
  `;

  dom.rolePickerCard.querySelector("#rolePickerCloseBtn")?.addEventListener("click", () => {
    closeRolePickerPopup();
  });

  dom.rolePickerCard.querySelector("#rolePickerLangSelect")?.addEventListener("change", (ev) => {
    setLanguagePreference(ev.target.value, true);
  });

  dom.rolePickerCard.querySelector("#pickRoleCustomer")?.addEventListener("click", async () => {
    state.roleBusy = true;
    renderRolePicker();
    await updateOwnAccountRole(user.uid, "CUSTOMER");
    state.roleBusy = false;
    enterWorkspaceWithMode("CUSTOMER");
  });

  dom.rolePickerCard.querySelector("#pickRoleTechnician")?.addEventListener("click", async () => {
    state.roleBusy = true;
    renderRolePicker();
    await updateOwnAccountRole(user.uid, "TECHNICIAN");
    state.roleBusy = false;
    enterWorkspaceWithMode("TECHNICIAN");
  });

  dom.rolePickerCard.querySelector("#pickRoleManager")?.addEventListener("click", () => {
    if (isAdmin || isManager) {
      enterWorkspaceWithMode("MANAGER");
    } else if (isPartnerManager) {
      enterWorkspaceWithMode("PARTNER_MANAGER");
    } else {
      state.showApplyManagerForm = !state.showApplyManagerForm;
      renderRolePicker();
    }
  });

  dom.rolePickerCard.querySelector("#pickRolePartnerManager")?.addEventListener("click", () => {
    if (isAdmin || isPartnerManager) {
      enterWorkspaceWithMode("PARTNER_MANAGER");
    }
  });

  dom.rolePickerCard.querySelector("#pickRolePartnerCollector")?.addEventListener("click", () => {
    if (isAdmin || isPartnerCollector) {
      enterWorkspaceWithMode("PARTNER_COLLECTOR");
    }
  });

  dom.rolePickerCard.querySelector("#applyManagerPickerForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    state.roleBusy = true;
    state.rolePickerError = "";
    renderRolePicker();
    try {
      const updated = await applyAsManagerFromPicker(user, {
        displayName: dom.rolePickerCard.querySelector("#applyMgrName").value,
        phone: dom.rolePickerCard.querySelector("#applyMgrPhone").value,
        notes: dom.rolePickerCard.querySelector("#applyMgrNotes").value
      });
      state.roleAuth.myManagerRecord = updated;
      showToast("Manager application submitted! Waiting for Administrator approval.");
    } catch (err) {
      state.rolePickerError = err?.message || "Failed to submit Manager application.";
    } finally {
      state.roleBusy = false;
      renderRolePicker();
    }
  });

  dom.rolePickerCard.querySelector("#pickRoleAdmin")?.addEventListener("click", () => {
    if (isAdmin) {
      enterWorkspaceWithMode("ADMIN");
    } else if (isManager) {
      enterWorkspaceWithMode("MANAGER");
    } else if (isPartnerManager) {
      enterWorkspaceWithMode("PARTNER_MANAGER");
    } else {
      state.rolePickerError =
        "Administrator access is restricted to Primary Admin (a27glenn@gmail.com), active Co-Admins, and approved Managers.";
      renderRolePicker();
    }
  });

  dom.rolePickerCard.querySelector("#rolePickerSignOutBtn")?.addEventListener("click", async () => {
    setNeedsRoleSelection(false);
    await syncVisitorPresence("OFFLINE");
    rotateVisitorSession();
    await signOutAccount();
  });
}

async function handleGoogleSignInClick(regOptions = null) {
  state.pendingRegOptions = regOptions;
  state.justSignedInViaButton = !regOptions;
  dom.googleSignInBtn.disabled = true;
  dom.registerGoogleSubmitBtn.disabled = true;
  setAuthBanner("Opening Google Sign-In...");

  try {
    const signedInUser = await signInWithGoogleCrossPlatform(regOptions);
    if (signedInUser) {
      setAuthBanner("Signed in! Syncing your WiFast cloud workspace...", "success");
    } else {
      setAuthBanner("Redirecting to Google Sign-In...");
    }
  } catch (err) {
    state.pendingRegOptions = null;
    state.justSignedInViaButton = false;
    setNeedsRoleSelection(false);
    setAuthBanner(formatActionableErrorWithNextStep(err, "Google Sign-In"), "error");
    dom.googleSignInBtn.disabled = false;
    dom.registerGoogleSubmitBtn.disabled = false;
  }
}

async function initApp() {
  if ("serviceWorker" in navigator) {
    navigator.serviceWorker.register("/sw.js").catch(() => {});
  }

  window.addEventListener("beforeinstallprompt", (ev) => {
    ev.preventDefault();
    state.deferredInstallPrompt = ev;
    if (state.currentUser) {
      renderActiveTab(true);
    }
  });

  window.addEventListener("appinstalled", () => {
    state.deferredInstallPrompt = null;
    if (state.currentUser) {
      renderActiveTab(true);
    }
  });

  const urlParams = new URLSearchParams(window.location.search);
  const urlRef = extractReferralCodeFromInput(urlParams.get("ref") || "");
  let storedRef = "";
  try {
    storedRef = extractReferralCodeFromInput(localStorage.getItem(STORAGE_INBOUND_REF_KEY) || "");
  } catch {
    storedRef = "";
  }
  const initialRef = urlRef || storedRef;
  if (initialRef) {
    saveInboundReferral(initialRef);
  }

  const deepLinkId = String(urlParams.get("id") || "").trim();
  const deepLinkType = String(urlParams.get("type") || "").trim().toLowerCase();
  const qrParam = String(urlParams.get("qr") || "").trim();
  if (deepLinkId) state.pendingProductId = deepLinkId;
  if (deepLinkType) state.pendingDeepLinkType = deepLinkType;
  if (qrParam) {
    state.newReqDraft.qrMachineCode = qrParam;
    if (urlParams.get("model")) state.newReqDraft.deviceModel = urlParams.get("model");
    if (urlParams.get("cat")) state.newReqDraft.category = urlParams.get("cat");
    state.pendingPostAuthTab = "new-request";
  }

  // Theme & Language controllers
  initThemeController();
  initMessengerInAppSupport();
  dom.annPopupCloseBtn?.addEventListener("click", () => hideAnnouncementPopup());
  applyLanguageToStaticDom();
  [dom.fsLangSelect, dom.authLangSelect, dom.wsLangSelect].forEach((sel) => {
    sel?.addEventListener("change", (ev) => {
      setLanguagePreference(ev.target.value, true);
    });
  });

  // Web Public Storefront Setup
  dom.fsBookRepairBtn?.addEventListener("click", () => {
    state.pendingPostAuthTab = "new-request";
    showAuthScreen();
  });
  dom.fsHeroBookBtn?.addEventListener("click", () => {
    state.pendingPostAuthTab = "new-request";
    showAuthScreen();
  });
  dom.fsHeroShopBtn?.addEventListener("click", () => {
    dom.fsProductsSection?.scrollIntoView({ behavior: "smooth" });
  });
  dom.fsDownloadAndroidBtn?.addEventListener("click", () => openAndroidDownloadModal());
  dom.fsInstallWebBtn?.addEventListener("click", () => triggerPwaInstall());
  dom.fsGoSignInBtn?.addEventListener("click", () => showAuthScreen());
  dom.backToStoreBtn?.addEventListener("click", () => showPublicStorefrontScreen());
  if (window.location.pathname.replace(/\/+$/, "") === "/download-android") {
    openAndroidDownloadModal();
  }

  renderPublicStorefront();
  startStorefrontCarousel();
  loadPublicStorefrontData()
    .then(({ products, banners, branches, platformSettings }) => {
      state.storefrontProducts = products || [];
      state.storefrontBanners = banners || [];
      state.storefrontBranches = branches || [];
      state.storefrontPlatformSettings = platformSettings || null;
      renderPublicStorefront();
      syncGoogleAdSense(platformSettings);
    })
    .catch(() => {});

  dom.toggleRegisterBtn.addEventListener("click", () => {
    const isHidden = dom.registerForm.classList.toggle("hidden");
    dom.toggleRegisterBtn.textContent = isHidden ? t("createUserBtn") : t("hideRegisterBtn");
  });

  const updateRegisterSubmitLabel = (role) => {
    if (role === "TECHNICIAN") {
      dom.registerGoogleSubmitBtn.textContent = "Create Technician with Google";
    } else if (role === "MANAGER") {
      dom.registerGoogleSubmitBtn.textContent = "Apply as Manager with Google";
    } else {
      dom.registerGoogleSubmitBtn.textContent = "Create Customer with Google";
    }
  };

  dom.regRoleChips?.querySelectorAll("[data-reg-role]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const role = btn.dataset.regRole || "CUSTOMER";
      dom.regRole.value = role;
      dom.regRoleChips.querySelectorAll("[data-reg-role]").forEach((chip) => {
        chip.classList.toggle("active", chip === btn);
      });
      updateRegisterSubmitLabel(role);
    });
  });

  dom.googleSignInBtn.addEventListener("click", () => handleGoogleSignInClick(null));

  dom.registerForm.addEventListener("submit", (ev) => {
    ev.preventDefault();
    const refInput = extractReferralCodeFromInput(dom.regReferralCode.value);
    if (refInput) {
      saveInboundReferral(refInput);
    }
    handleGoogleSignInClick({
      hasPendingRegistration: true,
      preferredRole: dom.regRole.value || "CUSTOMER",
      pendingName: dom.regName.value,
      pendingPhone: dom.regPhone.value,
      pendingCity: dom.regCity.value,
      pendingAddress: dom.regAddress.value
    });
  });

  dom.signOutBtn.addEventListener("click", async () => {
    closeModal();
    setNeedsRoleSelection(false);
    state.justSignedInViaButton = false;
    await syncVisitorPresence("OFFLINE");
    rotateVisitorSession();
    await signOutAccount();
  });

  if (typeof document !== "undefined") {
    document.addEventListener("visibilitychange", () => {
      syncVisitorPresence(document.visibilityState === "hidden" ? "IDLE" : "ONLINE");
    });
  }
  window.addEventListener("pagehide", () => {
    syncVisitorPresence("OFFLINE");
  });
  if (state.visitorHeartbeatTimer) clearInterval(state.visitorHeartbeatTimer);
  state.visitorHeartbeatTimer = setInterval(() => {
    if (typeof document === "undefined" || document.visibilityState !== "hidden") {
      syncVisitorPresence("ONLINE");
    }
    if (state.workspaceMode === "ADMIN" && state.activeTab === "adm-overview") {
      renderActiveTab();
    }
  }, 25000);

  dom.aiAssistantBtn?.addEventListener("click", () => openAiAssistantModal());
  dom.reopenRolePickerBtn?.addEventListener("click", () => reopenRolePicker());

  dom.quickNewRepairBtn.addEventListener("click", () => switchTab("new-request"));

  dom.messengerSupportBtn.addEventListener("click", () => {
    const fbUrl = state.platformSettings?.facebookPageUrl || "https://www.facebook.com/WiFastRepairHub";
    openExternalUrl(fbUrl);
  });

  dom.modalBackdrop.addEventListener("click", (ev) => {
    if (ev.target === dom.modalBackdrop) {
      closeModal();
    }
  });

  dom.rolePickerView?.addEventListener("click", (ev) => {
    if (ev.target === dom.rolePickerView) {
      closeRolePickerPopup();
    }
  });

  document.addEventListener("keydown", (ev) => {
    if (ev.key === "Escape" && dom.rolePickerView && !dom.rolePickerView.classList.contains("hidden")) {
      closeRolePickerPopup();
    }
  });

  try {
    const redirectRes = await handleAuthRedirectResult();
    if (redirectRes?.redirected) {
      if (redirectRes.pendingReg) {
        state.pendingRegOptions = redirectRes.pendingReg;
      }
      if (redirectRes.justSignedIn) {
        state.justSignedInViaButton = true;
      }
      if (redirectRes.error) {
        setAuthBanner(redirectRes.error.message || "Google Sign-In redirect failed.", "error");
      }
    }
  } catch (err) {
    setAuthBanner(err?.message || "Google Sign-In check failed.", "error");
  }

  observeAuth(async (user) => {
    dom.googleSignInBtn.disabled = false;
    dom.registerGoogleSubmitBtn.disabled = false;

    if (!user) {
      state.currentUser = null;
      state.userProfile = null;
      state.visitorSessions = [];
      state.justSignedInViaButton = false;
      state.roleAuth = {
        isPrimaryAdmin: false,
        isCoAdmin: false,
        isAdmin: false,
        isManager: false,
        isPartnerManager: false,
        managerType: "OPERATIONS",
        myManagerRecord: null,
        isPartnerCollector: false,
        myCollectorRecord: null
      };
      state.rolePickerError = "";
      state.showApplyManagerForm = false;
      setNeedsRoleSelection(false);
      stopAllSubscriptions();
      closeModal();
      showPublicStorefrontScreen();
      return;
    }

    state.currentUser = user;
    const regOpts = state.pendingRegOptions || {};
    const clickedSignInBtn = state.justSignedInViaButton;
    state.pendingRegOptions = null;
    state.justSignedInViaButton = false;

    let resolvedRole = "CUSTOMER";
    try {
      resolvedRole = await ensureUserProfile(user, regOpts);
      state.roleAuth = await fetchRoleAuthState(user);
      if (state.pendingInboundReferral) {
        await recordAffiliateVisitOrSignIn(state.pendingInboundReferral, true);
      }
    } catch (err) {
      showToast(err?.message || "Profile initialization warning.", true);
    }

    setAuthBanner("");
    startWorkspaceSubscription(user.uid, state.roleAuth);

    const roleDefaultMode = state.roleAuth.isAdmin
      ? "ADMIN"
      : state.roleAuth.isPartnerManager
      ? "PARTNER_MANAGER"
      : state.roleAuth.isPartnerCollector
      ? "PARTNER_COLLECTOR"
      : state.roleAuth.isManager
      ? "MANAGER"
      : resolvedRole === "TECHNICIAN"
      ? "TECHNICIAN"
      : "CUSTOMER";

    let savedMode = "";
    try {
      savedMode = localStorage.getItem(`wifast_workspace_mode_${user.uid}`) || "";
    } catch {
      savedMode = "";
    }

    const isSavedModeAuthorized =
      (savedMode === "ADMIN" && state.roleAuth.isAdmin) ||
      (savedMode === "MANAGER" && (state.roleAuth.isManager || state.roleAuth.isAdmin)) ||
      (savedMode === "PARTNER_MANAGER" && (state.roleAuth.isPartnerManager || state.roleAuth.isAdmin)) ||
      (savedMode === "PARTNER_COLLECTOR" && (state.roleAuth.isPartnerCollector || state.roleAuth.isAdmin)) ||
      savedMode === "TECHNICIAN" ||
      savedMode === "CUSTOMER";

    if (regOpts.hasPendingRegistration) {
      if (regOpts.preferredRole === "MANAGER" && !state.roleAuth.isManager && !state.roleAuth.isPartnerManager && !state.roleAuth.isAdmin) {
        state.showApplyManagerForm = true;
        reopenRolePicker();
        showToast("Manager application submitted for Admin approval.");
      } else {
        enterWorkspaceWithMode(
          regOpts.preferredRole === "TECHNICIAN" ? "TECHNICIAN" : roleDefaultMode
        );
      }
      return;
    }

    if (state.pendingPostAuthTab || state.pendingProductId) {
      enterWorkspaceWithMode("CUSTOMER");
      return;
    }

    // Fresh manual Sign-In button click:
    if (clickedSignInBtn) {
      if (roleDefaultMode !== "CUSTOMER") {
        enterWorkspaceWithMode(roleDefaultMode);
      } else if (isSavedModeAuthorized) {
        enterWorkspaceWithMode(savedMode);
      } else {
        reopenRolePicker();
      }
      return;
    }

    // Reload / PWA launch while already signed in:
    const launchMode = isSavedModeAuthorized ? savedMode : roleDefaultMode;
    enterWorkspaceWithMode(launchMode);
  });
  window.__wifastAppBooted = true;
}

initApp();
