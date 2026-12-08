import { initializeApp } from "https://www.gstatic.com/firebasejs/11.1.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  RecaptchaVerifier,
  signInWithPopup,
  signInWithRedirect,
  signInWithPhoneNumber,
  getRedirectResult,
  signOut,
  onAuthStateChanged,
  browserLocalPersistence,
  setPersistence
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  getDocs,
  query,
  where,
  onSnapshot,
  writeBatch,
  setDoc,
  updateDoc,
  deleteDoc,
  serverTimestamp
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-firestore.js";

import {
  FIREBASE_CONFIG,
  FIRESTORE_DATABASE_ID,
  PRIMARY_ADMIN_EMAIL,
  APP_INVITE_BASE_URL,
  PRODUCT_SHARE_BASE_URL,
  TECH_REWARD_POINTS,
  calculateCommissionBreakdown,
  calculateDeliveryFeeCentavos,
  calculateOrderTotalCentavos,
  computeNewRatingAverage,
  computeTechRewardUpdate,
  doesManagerControlJobDepartment,
  extractReferralCodeFromInput,
  generateAccountNumberForUid,
  generateAffiliateCodeForUid,
  getDepartmentScopedTechnicians,
  normalizeBeepConfig,
  normalizeBannerLinkUrl,
  normalizeBrowserUrl,
  normalizeEmailId,
  normalizePhoneToE164,
  validateProductOrderInput,
  validateRepairRequestInput,
  findNearestBranchForArea,
  generatePartnerCodeForUid,
  computePartnerTier,
  isPartnerHighRisk,
  shouldTriggerAutoPayout,
  formatActionableErrorWithNextStep,
  resolveDepartmentAndBranchForRepair,
  resolveManagerRecipientUidsForRepair,
  canTechnicianMarkCompleted,
  MAX_COLLECTORS_PER_PARTNER_MANAGER,
  resolveCollectorSaveStatus,
  computeCollectionBreakdown,
  resolvePayoutGrossCentavos,
  formatShortDate,
  shouldReturnJobToOpenOnScheduleChange,
  resolvePartnerAssignmentForArea,
  getEffectiveVisitorState,
  normalizeAdSenseClientId,
  normalizeAdSenseSlotId,
  PISOWIFI_PARTNER_AGREEMENT_TEXT
} from "./shared-logic.mjs";

function assertAdminActor(actorRole, actionLabel = "modify this configuration") {
  const roleUpper = String(actorRole || "").trim().toUpperCase();
  if (roleUpper !== "ADMIN" && roleUpper !== "CO_ADMIN") {
    throw new Error(`Permission denied: Only Admin or Co-Admin can ${actionLabel}.`);
  }
}

const app = initializeApp(FIREBASE_CONFIG);
export const auth = getAuth(app);
export const db = getFirestore(app, FIRESTORE_DATABASE_ID);

setPersistence(auth, browserLocalPersistence).catch(() => {});

const SESSION_PENDING_REG_KEY = "wifast_pending_reg";
const SESSION_JUST_SIGNED_IN_KEY = "wifast_just_signed_in";

function mapDoc(snap) {
  return { id: snap.id, ...snap.data() };
}

function mapSnapshotList(snap) {
  return snap.docs.map(mapDoc);
}

export function observeAuth(callback) {
  return onAuthStateChanged(auth, callback);
}

export async function handleAuthRedirectResult() {
  let pendingReg = null;
  let justSignedIn = false;
  try {
    const rawReg = sessionStorage.getItem(SESSION_PENDING_REG_KEY);
    if (rawReg) pendingReg = JSON.parse(rawReg);
    justSignedIn = sessionStorage.getItem(SESSION_JUST_SIGNED_IN_KEY) === "1";
  } catch {
    pendingReg = null;
    justSignedIn = false;
  }

  try {
    const result = await getRedirectResult(auth);
    if (result?.user) {
      try {
        sessionStorage.removeItem(SESSION_PENDING_REG_KEY);
        sessionStorage.removeItem(SESSION_JUST_SIGNED_IN_KEY);
      } catch {
        // Ignore storage cleanup error
      }
      return { user: result.user, pendingReg, justSignedIn, redirected: true, error: null };
    }
    return { user: null, pendingReg: null, justSignedIn: false, redirected: false, error: null };
  } catch (err) {
    try {
      sessionStorage.removeItem(SESSION_PENDING_REG_KEY);
      sessionStorage.removeItem(SESSION_JUST_SIGNED_IN_KEY);
    } catch {
      // Ignore storage cleanup error
    }
    return { user: null, pendingReg: null, justSignedIn: false, redirected: true, error: err };
  }
}

export async function signInWithGoogleCrossPlatform(pendingReg = null) {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });

  try {
    const res = await signInWithPopup(auth, provider);
    return res.user;
  } catch (err) {
    const code = String(err?.code || "");
    if (
      code === "auth/popup-blocked" ||
      code === "auth/operation-not-supported-in-this-environment" ||
      code === "auth/web-storage-unsupported"
    ) {
      try {
        if (pendingReg) {
          sessionStorage.setItem(SESSION_PENDING_REG_KEY, JSON.stringify(pendingReg));
          sessionStorage.setItem(SESSION_JUST_SIGNED_IN_KEY, "0");
        } else {
          sessionStorage.removeItem(SESSION_PENDING_REG_KEY);
          sessionStorage.setItem(SESSION_JUST_SIGNED_IN_KEY, "1");
        }
      } catch {
        // Ignore sessionStorage restriction
      }
      await signInWithRedirect(auth, provider);
      return null;
    }
    throw err;
  }
}

let activeRecaptchaVerifier = null;
let activeRecaptchaContainerId = "";

export function setupPhoneRecaptcha(containerId = "recaptchaContainer") {
  const host = typeof document !== "undefined" ? document.getElementById(containerId) : null;
  if (!host) throw new Error("reCAPTCHA container not found.");
  if (activeRecaptchaVerifier && activeRecaptchaContainerId === containerId) {
    return activeRecaptchaVerifier;
  }
  if (activeRecaptchaVerifier) {
    try {
      activeRecaptchaVerifier.clear();
    } catch {
      // Ignore clear failure
    }
  }
  activeRecaptchaVerifier = new RecaptchaVerifier(auth, containerId, { size: "invisible" });
  activeRecaptchaContainerId = containerId;
  return activeRecaptchaVerifier;
}

export async function sendPhoneOtpCode(rawPhone, containerId = "recaptchaContainer") {
  const e164 = normalizePhoneToE164(rawPhone);
  if (!e164) {
    throw new Error("Enter a valid mobile number (e.g., 0917 123 4567 or +639171234567).");
  }
  const verifier = setupPhoneRecaptcha(containerId);
  return await signInWithPhoneNumber(auth, e164, verifier);
}

export async function confirmPhoneOtpCode(confirmationResult, otpCode) {
  if (!confirmationResult) throw new Error("Request an SMS verification code first.");
  const cleanCode = String(otpCode || "").trim();
  if (cleanCode.length < 4) throw new Error("Enter the 6-digit SMS verification code.");
  const cred = await confirmationResult.confirm(cleanCode);
  return cred.user;
}

export async function signOutAccount() {
  try {
    sessionStorage.removeItem(SESSION_PENDING_REG_KEY);
    sessionStorage.removeItem(SESSION_JUST_SIGNED_IN_KEY);
  } catch {
    // Ignore
  }
  await signOut(auth);
}

export async function ensureUserProfile(user, options = {}) {
  const uid = user.uid;
  const email = String(user.email || "").trim();
  const displayName = String(user.displayName || "").trim();
  const avatarUrl = String(user.photoURL || "").trim();
  const isBootstrapAdmin = email.toLowerCase() === PRIMARY_ADMIN_EMAIL.toLowerCase();
  const emailId = email ? normalizeEmailId(email) : "";

  const {
    preferredRole = "CUSTOMER",
    pendingName = "",
    pendingPhone = "",
    pendingCity = "",
    pendingAddress = "",
    hasPendingRegistration = false
  } = options;

  let isActiveCoAdmin = false;
  if (!isBootstrapAdmin && emailId) {
    try {
      const coSnap = await getDoc(doc(db, "co_admins", emailId));
      isActiveCoAdmin = coSnap.exists() && coSnap.data()?.status === "ACTIVE";
    } catch {
      isActiveCoAdmin = false;
    }
  }

  let isAdminDoc = isBootstrapAdmin || isActiveCoAdmin;
  if (!isAdminDoc) {
    try {
      const admSnap = await getDoc(doc(db, "admins", uid));
      isAdminDoc = admSnap.exists();
    } catch {
      isAdminDoc = false;
    }
  }

  let isActiveManager = false;
  if (!isAdminDoc && emailId) {
    try {
      const mgrRef = doc(db, "managers", emailId);
      const mgrSnap = await getDoc(mgrRef);
      if (mgrSnap.exists() && mgrSnap.data()?.status === "ACTIVE") {
        isActiveManager = true;
        if (!mgrSnap.data()?.uid) {
          await updateDoc(mgrRef, { uid, updatedAt: serverTimestamp() });
        }
      }
    } catch {
      isActiveManager = false;
    }
  }

  const userRef = doc(db, "users", uid);
  const existing = await getDoc(userRef);
  const existingRole = existing.exists() ? existing.data()?.role : null;

  let targetRole = "CUSTOMER";
  if (isBootstrapAdmin || isAdminDoc || existingRole === "ADMIN") {
    targetRole = "ADMIN";
  } else if (isActiveCoAdmin) {
    targetRole = "CO_ADMIN";
  } else if (isActiveManager) {
    targetRole = "MANAGER";
  } else if (preferredRole === "TECHNICIAN") {
    targetRole = "TECHNICIAN";
  } else if (!hasPendingRegistration && existingRole) {
    targetRole = existingRole;
  }

  const phoneNum = String(user.phoneNumber || "").trim();
  const resolvedName = (
    pendingName.trim() ||
    displayName ||
    email.split("@")[0] ||
    (phoneNum ? `WiFast Customer (${phoneNum.slice(-4)})` : "WiFast Customer")
  ).slice(0, 80);

  const myAffiliateCode = generateAffiliateCodeForUid(uid);
  const myAccountNumber = generateAccountNumberForUid(uid);

  if (!existing.exists()) {
    await setDoc(userRef, {
      uid,
      email: email.slice(0, 160),
      displayName: resolvedName,
      phone: (pendingPhone.trim() || phoneNum).slice(0, 30),
      address: pendingAddress.trim().slice(0, 250),
      city: pendingCity.trim().slice(0, 80),
      role: targetRole,
      avatarUrl: avatarUrl.slice(0, 500),
      photoBase64: "",
      accountNumber: myAccountNumber,
      affiliateCode: myAffiliateCode,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    const data = existing.data() || {};
    const updates = {};
    if (
      existingRole !== "ADMIN" &&
      existingRole !== targetRole &&
      (["CO_ADMIN", "MANAGER"].includes(targetRole) ||
        ["CUSTOMER", "TECHNICIAN"].includes(existingRole || "CUSTOMER"))
    ) {
      updates.role = targetRole;
    }
    if (!data.affiliateCode) {
      updates.affiliateCode = myAffiliateCode;
    }
    if (!data.accountNumber) {
      updates.accountNumber = myAccountNumber;
    }
    if (!data.phone && phoneNum) {
      updates.phone = phoneNum.slice(0, 30);
    }
    if (hasPendingRegistration) {
      if (pendingName.trim()) updates.displayName = pendingName.trim().slice(0, 80);
      if (pendingPhone.trim()) updates.phone = pendingPhone.trim().slice(0, 30);
      if (pendingCity.trim()) updates.city = pendingCity.trim().slice(0, 80);
      if (pendingAddress.trim()) updates.address = pendingAddress.trim().slice(0, 250);
    }
    if (Object.keys(updates).length > 0) {
      updates.updatedAt = serverTimestamp();
      await updateDoc(userRef, updates);
    }
  }

  const activeAffiliateCode = (existing.exists() && existing.data()?.affiliateCode) || myAffiliateCode;
  try {
    const affRef = doc(db, "affiliate_profiles", activeAffiliateCode);
    const affSnap = await getDoc(affRef);
    if (!affSnap.exists()) {
      await setDoc(affRef, {
        code: activeAffiliateCode,
        ownerUid: uid,
        ownerName: resolvedName,
        ownerRole: targetRole,
        clickCount: 0,
        signInCount: 0,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      });
    }
  } catch {
    // Non-fatal if already initialized concurrently
  }

  if (isBootstrapAdmin) {
    try {
      const adminRef = doc(db, "admins", uid);
      if (!(await getDoc(adminRef)).exists()) {
        await setDoc(adminRef, {
          uid,
          email: email.slice(0, 160),
          displayName: (displayName || "WiFast Admin").slice(0, 80),
          createdAt: serverTimestamp()
        });
      }
      const cfgRef = doc(db, "platform_settings", "config");
      const cfgSnap = await getDoc(cfgRef);
      if (!cfgSnap.exists()) {
        await setDoc(cfgRef, {
          commissionRatePercent: 20,
          paymentMethods: ["Cash", "GCash", "Bank Transfer"],
          requireCustomerQuotationApproval: true,
          gcashMerchantName: "WiFast Network Philippines",
          gcashMerchantNumber: "",
          facebookPageUrl: "https://www.facebook.com/WiFastRepairHub",
          appInviteBaseUrl: APP_INVITE_BASE_URL,
          productShareBaseUrl: PRODUCT_SHARE_BASE_URL,
          deliveryBaseFeeCentavos: 0,
          deliveryPerKmFeeCentavos: 1500,
          defaultLaborCentavos: 70000,
          defaultInstallationCentavos: 150000,
          affiliateFlatCommissionCentavos: 5000,
          affiliateRepairPercent: 5,
          affiliateProductPercent: 5,
          affiliateAppBonusCentavos: 5000,
          updatedBy: uid,
          updatedAt: serverTimestamp()
        });
      } else {
        const cfgData = cfgSnap.data() || {};
        const nextAppUrl = normalizeBrowserUrl(cfgData.appInviteBaseUrl, APP_INVITE_BASE_URL).slice(0, 300);
        const nextProdUrl = normalizeBrowserUrl(cfgData.productShareBaseUrl, PRODUCT_SHARE_BASE_URL).slice(0, 300);
        if (nextAppUrl !== cfgData.appInviteBaseUrl || nextProdUrl !== cfgData.productShareBaseUrl) {
          await updateDoc(cfgRef, {
            appInviteBaseUrl: nextAppUrl,
            productShareBaseUrl: nextProdUrl,
            updatedBy: uid,
            updatedAt: serverTimestamp()
          });
        }
      }
    } catch {
      // Ignore bootstrap collision
    }
  } else if (
    hasPendingRegistration &&
    preferredRole === "MANAGER" &&
    !isAdminDoc &&
    !isActiveCoAdmin &&
    !isActiveManager &&
    emailId
  ) {
    try {
      const mgrRef = doc(db, "managers", emailId);
      const mgrSnap = await getDoc(mgrRef);
      if (!mgrSnap.exists()) {
        const notes = [pendingCity.trim(), pendingAddress.trim()]
          .filter(Boolean)
          .join(" • ") || "Applied from Web app";
        await setDoc(mgrRef, {
          email: email.toLowerCase().slice(0, 160),
          displayName: resolvedName,
          phone: pendingPhone.trim().slice(0, 30),
          notes: notes.slice(0, 200),
          managerType: "OPERATIONS",
          status: "PENDING",
          uid,
          createdBy: uid,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        });
      }
    } catch {
      // Non-fatal
    }
  }

  return targetRole;
}

export async function updateOwnUserProfile(
  uid,
  { displayName, phone, address, city, email = undefined, photoBase64 = undefined }
) {
  if (!String(displayName || "").trim()) {
    throw new Error("Display name is required.");
  }
  const updates = {
    displayName: String(displayName).trim().slice(0, 80),
    phone: String(phone || "").trim().slice(0, 30),
    address: String(address || "").trim().slice(0, 250),
    city: String(city || "").trim().slice(0, 80),
    updatedAt: serverTimestamp()
  };
  if (email !== undefined) {
    updates.email = String(email || "").trim().slice(0, 160);
  }
  if (photoBase64 !== undefined) {
    updates.photoBase64 = String(photoBase64 || "").slice(0, 200000);
  }
  await updateDoc(doc(db, "users", uid), updates);
}

export async function fetchRoleAuthState(user) {
  if (!user) {
    return {
      isPrimaryAdmin: false,
      isCoAdmin: false,
      isAdmin: false,
      isManager: false,
      myManagerRecord: null
    };
  }
  const uid = user.uid;
  const email = String(user.email || "").trim();
  const emailId = email ? normalizeEmailId(email) : "";
  const isPrimaryAdmin =
    email.toLowerCase() === PRIMARY_ADMIN_EMAIL.toLowerCase() && user.emailVerified !== false;

  let isCoAdmin = false;
  if (!isPrimaryAdmin && emailId) {
    try {
      const coSnap = await getDoc(doc(db, "co_admins", emailId));
      isCoAdmin = coSnap.exists() && coSnap.data()?.status === "ACTIVE";
    } catch {
      isCoAdmin = false;
    }
  }

  let hasAdminDoc = false;
  if (!isPrimaryAdmin && !isCoAdmin) {
    try {
      const admSnap = await getDoc(doc(db, "admins", uid));
      hasAdminDoc = admSnap.exists();
    } catch {
      hasAdminDoc = false;
    }
  }

  let myManagerRecord = null;
  if (emailId) {
    try {
      const mgrSnap = await getDoc(doc(db, "managers", emailId));
      if (mgrSnap.exists()) {
        myManagerRecord = mapDoc(mgrSnap);
      }
    } catch {
      myManagerRecord = null;
    }
  }

  let myCollectorRecord = null;
  if (emailId) {
    try {
      const colRef = doc(db, "partner_collectors", emailId);
      const colSnap = await getDoc(colRef);
      if (colSnap.exists()) {
        myCollectorRecord = mapDoc(colSnap);
        if (myCollectorRecord.status === "ACTIVE" && !myCollectorRecord.uid && uid) {
          await updateDoc(colRef, { uid, updatedAt: serverTimestamp() }).catch(() => {});
          myCollectorRecord.uid = uid;
        }
      }
    } catch {
      myCollectorRecord = null;
    }
  }

  const isAdmin = isPrimaryAdmin || isCoAdmin || hasAdminDoc;
  const managerType = String(myManagerRecord?.managerType || "OPERATIONS").trim().toUpperCase() === "PISOWIFI_PARTNER"
    ? "PISOWIFI_PARTNER"
    : "OPERATIONS";
  const isActiveMgr = myManagerRecord?.status === "ACTIVE";
  const isPartnerManager = !isAdmin && isActiveMgr && managerType === "PISOWIFI_PARTNER";
  const isManager = isAdmin || (isActiveMgr && managerType !== "PISOWIFI_PARTNER");
  const isPartnerCollector = myCollectorRecord?.status === "ACTIVE";

  return {
    isPrimaryAdmin,
    isCoAdmin,
    isAdmin,
    isManager,
    isPartnerManager,
    isPartnerCollector,
    managerType,
    myManagerRecord,
    myCollectorRecord
  };
}

export async function updateOwnAccountRole(uid, role) {
  if (!uid || !["CUSTOMER", "TECHNICIAN", "MANAGER", "CO_ADMIN", "ADMIN"].includes(role)) {
    return;
  }
  try {
    await updateDoc(doc(db, "users", uid), {
      role,
      updatedAt: serverTimestamp()
    });
  } catch {
    // Non-fatal if rule restricts role elevation
  }
}

export async function applyAsManagerFromPicker(user, { displayName, phone, notes }) {
  if (!user?.uid) throw new Error("Not signed in.");
  const email = String(user.email || "").trim();
  const emailId = email ? normalizeEmailId(email) : "";
  if (!emailId) throw new Error("Google email is required to apply as Manager.");

  const cleanName = String(displayName || user.displayName || "Manager Applicant").trim().slice(0, 80);
  const cleanPhone = String(phone || "").trim().slice(0, 30);
  const cleanNotes = String(notes || "").trim().slice(0, 200);
  if (cleanName.length < 2) throw new Error("Full name is required.");
  if (cleanPhone.length < 5) throw new Error("Valid contact number is required.");

  const mgrRef = doc(db, "managers", emailId);
  const existing = await getDoc(mgrRef);
  if (!existing.exists()) {
    await setDoc(mgrRef, {
      email: email.toLowerCase().slice(0, 160),
      displayName: cleanName,
      phone: cleanPhone,
      notes: cleanNotes || "Applied from Web app",
      managerType: "OPERATIONS",
      status: "PENDING",
      uid: user.uid,
      createdBy: user.uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    const curStatus = existing.data()?.status;
    if (curStatus === "ACTIVE") {
      throw new Error("Your Manager account is already ACTIVE.");
    }
    if (curStatus === "SUSPENDED") {
      throw new Error("This Manager account is suspended. Contact Admin.");
    }
    await updateDoc(mgrRef, {
      uid: user.uid,
      displayName: cleanName,
      phone: cleanPhone,
      notes: cleanNotes || existing.data()?.notes || "Applied from Web app",
      status: "PENDING",
      updatedAt: serverTimestamp()
    });
  }
  return mapDoc(await getDoc(mgrRef));
}

function normalizePlatformSettingsDoc(data) {
  if (!data) return null;
  return {
    ...data,
    appInviteBaseUrl: normalizeBrowserUrl(data.appInviteBaseUrl, APP_INVITE_BASE_URL),
    productShareBaseUrl: normalizeBrowserUrl(data.productShareBaseUrl, PRODUCT_SHARE_BASE_URL),
    adsenseEnabled: Boolean(data.adsenseEnabled),
    adsenseClientId: String(data.adsenseClientId || "").trim(),
    adsenseSlotId: String(data.adsenseSlotId || "").trim()
  };
}

export function subscribeCustomerWorkspace(uid, handlers) {
  const unsubs = [];

  unsubs.push(
    onSnapshot(doc(db, "users", uid), (snap) => {
      handlers.onUserProfile(snap.exists() ? mapDoc(snap) : null);
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(doc(db, "platform_settings", "config"), (snap) => {
      handlers.onPlatformSettings(snap.exists() ? normalizePlatformSettingsDoc(mapDoc(snap)) : null);
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "repair_jobs"), where("customerId", "==", uid)),
      (snap) => handlers.onJobs(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "technicians"), where("approvalStatus", "==", "APPROVED")),
      (snap) => handlers.onTechnicians(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(collection(db, "products"), (snap) => {
      handlers.onProducts(mapSnapshotList(snap));
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "product_orders"), where("customerId", "==", uid)),
      (snap) => handlers.onOrders(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "notifications"), where("recipientId", "==", uid)),
      (snap) => handlers.onNotifications(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "affiliate_profiles"), where("ownerUid", "==", uid)),
      (snap) => handlers.onAffiliateProfiles(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "affiliate_referrals"), where("referrerUid", "==", uid)),
      (snap) => handlers.onAffiliateReferrals(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "affiliate_payout_requests"), where("affiliateUid", "==", uid)),
      (snap) => handlers.onAffiliatePayouts(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(collection(db, "repair_categories"), (snap) => {
      handlers.onCategories?.(mapSnapshotList(snap));
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(collection(db, "departments"), (snap) => {
      handlers.onDepartments?.(mapSnapshotList(snap));
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(collection(db, "marketplace_banners"), (snap) => {
      handlers.onBanners?.(mapSnapshotList(snap));
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(collection(db, "branches"), (snap) => {
      handlers.onBranches?.(mapSnapshotList(snap));
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(collection(db, "announcements"), (snap) => {
      handlers.onAnnouncements?.(mapSnapshotList(snap));
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "stage_surveys"), where("customerId", "==", uid)),
      (snap) => handlers.onStageSurveys?.(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "recurring_repairs"), where("customerUid", "==", uid)),
      (snap) => handlers.onRecurringRepairs?.(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "pisowifi_partners"), where("customerUid", "==", uid)),
      (snap) => handlers.onMyPartnerProfiles?.(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "partner_sales_logs"), where("customerUid", "==", uid)),
      (snap) => handlers.onMyPartnerSalesLogs?.(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "partner_payouts"), where("customerUid", "==", uid)),
      (snap) => handlers.onMyPartnerPayouts?.(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "partner_documents"), where("customerUid", "==", uid)),
      (snap) => handlers.onMyPartnerDocuments?.(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "partner_collections"), where("customerUid", "==", uid)),
      (snap) => handlers.onMyPartnerCollections?.(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, "product_reviews"),
      (snap) => handlers.onProductReviews?.(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  return () => unsubs.forEach((fn) => fn());
}

export function subscribeJobDetails(jobId, uid, handlers) {
  const unsubs = [];
  unsubs.push(
    onSnapshot(doc(db, "repair_jobs", jobId), (snap) => {
      handlers.onJob(snap.exists() ? mapDoc(snap) : null);
    }, handlers.onError)
  );
  unsubs.push(
    onSnapshot(doc(db, "repair_jobs", jobId, "private", "contact"), (snap) => {
      handlers.onContact(snap.exists() ? mapDoc(snap) : null);
    }, handlers.onError)
  );
  unsubs.push(
    onSnapshot(
      query(collection(db, "repair_jobs", jobId, "quotations"), where("memberUids", "array-contains", uid)),
      (snap) => handlers.onQuotations(mapSnapshotList(snap)),
      handlers.onError
    )
  );
  unsubs.push(
    onSnapshot(
      query(collection(db, "repair_jobs", jobId, "messages"), where("memberUids", "array-contains", uid)),
      (snap) => handlers.onMessages(mapSnapshotList(snap)),
      handlers.onError
    )
  );
  unsubs.push(
    onSnapshot(
      query(collection(db, "repair_jobs", jobId, "photos"), where("memberUids", "array-contains", uid)),
      (snap) => handlers.onPhotos(mapSnapshotList(snap)),
      handlers.onError
    )
  );
  return () => unsubs.forEach((fn) => fn());
}

export function subscribeJobMessages(jobId, uid, onMessages, onError) {
  if (!jobId || !uid) return () => {};
  return onSnapshot(
    query(collection(db, "repair_jobs", jobId, "messages"), where("memberUids", "array-contains", uid)),
    (snap) => onMessages?.(mapSnapshotList(snap)),
    onError
  );
}

async function fetchActiveManagerUids(excludeUid, routing = {}) {
  try {
    const snap = await getDocs(query(collection(db, "managers"), where("status", "==", "ACTIVE")));
    const managers = mapSnapshotList(snap);
    return resolveManagerRecipientUidsForRepair({
      jobDepartmentId: routing.departmentId || "",
      department: routing.department || null,
      departments: Array.isArray(routing.departments) ? routing.departments : [],
      managers,
      excludeUid
    });
  } catch {
    return [];
  }
}

export async function createRepairJob({
  userProfile,
  category,
  deviceModel,
  problemDescription,
  cityArea,
  fullAddress,
  contactPhone,
  preferredSchedule,
  preferredDateMillis = 0,
  customerLatitude = null,
  customerLongitude = null,
  initialPhotosBase64 = [],
  platformSettings = null,
  referralCodeInput = "",
  estimatedCostCentavos = 0,
  qrMachineCode = "",
  warrantyDays = 30,
  branchId = "",
  recurringRepairId = "",
  branches = [],
  departments = []
}) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Please sign in with Google first.");

  const validationErr = validateRepairRequestInput({
    deviceModel,
    problemDescription,
    cityArea,
    fullAddress,
    contactPhone
  });
  if (validationErr) throw new Error(validationErr);

  const effectiveInput = String(referralCodeInput || "").trim() || String(userProfile?.referredByCode || "").trim();
  const normalizedRefCode = extractReferralCodeFromInput(effectiveInput);
  let resolvedReferrer = null;
  if (normalizedRefCode) {
    const affSnap = await getDoc(doc(db, "affiliate_profiles", normalizedRefCode));
    const prof = affSnap.exists() ? mapDoc(affSnap) : null;
    if (String(referralCodeInput || "").trim()) {
      if (!prof) throw new Error(`Referral ID '${normalizedRefCode}' was not found.`);
      if (prof.ownerUid === uid) throw new Error("You cannot apply your own Affiliate ID.");
    }
    if (prof && prof.ownerUid !== uid) {
      resolvedReferrer = prof;
    }
  }

  const jobRef = doc(collection(db, "repair_jobs"));
  const jobCode = `WF-2026-${Math.floor(1000 + Math.random() * 9000)}`;
  const customerName = String(userProfile?.displayName || auth.currentUser?.displayName || "Customer").trim().slice(0, 80);
  const commissionRate = Math.min(50, Math.max(0, Number(platformSettings?.commissionRatePercent ?? 20)));

  const jobPayload = {
    jobCode,
    customerId: uid,
    customerName,
    customerAccountNumber: String(userProfile?.accountNumber || generateAccountNumberForUid(uid)).slice(0, 24),
    category: String(category || "Other").slice(0, 80),
    deviceModel: String(deviceModel).trim().slice(0, 120),
    problemDescription: String(problemDescription).trim().slice(0, 1500),
    cityArea: String(cityArea).trim().slice(0, 120),
    preferredSchedule: String(preferredSchedule || "Flexible").trim().slice(0, 120),
    status: "PENDING",
    technicianId: "",
    technicianName: "",
    requestedTechnicianId: "",
    requestedTechnicianName: "",
    managerApprovalStatus: "NONE",
    assignedByManagerId: "",
    departmentId: "",
    activeQuotationId: "",
    quotedLaborCentavos: 0,
    quotedPartsCentavos: 0,
    quotedTravelCentavos: 0,
    quotedOtherCentavos: 0,
    quotedTotalCentavos: 0,
    paymentStatus: "UNPAID",
    paidAmountCentavos: 0,
    commissionRatePercent: commissionRate,
    commissionCentavos: 0,
    technicianEarningsCentavos: 0,
    hasReview: false,
    qrMachineCode: String(qrMachineCode || "").trim().slice(0, 64),
    warrantyDays: Math.min(3650, Math.max(0, Math.trunc(Number(warrantyDays) || 30))),
    branchId: String(branchId || "").trim().slice(0, 80),
    recurringRepairId: String(recurringRepairId || "").trim().slice(0, 80),
    memberUids: [uid],
    latestNotes: "Submitted from Web app for Manager review and assignment.",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };

  if (resolvedReferrer) {
    jobPayload.referredByCode = resolvedReferrer.code;
    jobPayload.referredByUid = resolvedReferrer.ownerUid;
  }
  if (preferredDateMillis > 0) {
    jobPayload.preferredDateMillis = Math.trunc(preferredDateMillis);
  }
  if (customerLatitude !== null && customerLongitude !== null && Number.isFinite(customerLatitude) && Number.isFinite(customerLongitude)) {
    jobPayload.customerLatitude = Math.max(-90, Math.min(90, customerLatitude));
    jobPayload.customerLongitude = Math.max(-180, Math.min(180, customerLongitude));
  }

  let effectiveBranches = Array.isArray(branches) && branches.length > 0 ? branches : [];
  if (effectiveBranches.length === 0) {
    try {
      const brSnap = await getDocs(collection(db, "branches"));
      effectiveBranches = mapSnapshotList(brSnap);
    } catch {
      effectiveBranches = [];
    }
  }
  let effectiveDepartments = Array.isArray(departments) && departments.length > 0 ? departments : [];
  if (effectiveDepartments.length === 0) {
    try {
      const deptSnap = await getDocs(collection(db, "departments"));
      effectiveDepartments = mapSnapshotList(deptSnap);
    } catch {
      effectiveDepartments = [];
    }
  }
  const branchInfo = findNearestBranchForArea(effectiveBranches, cityArea);
  const deptRoute = resolveDepartmentAndBranchForRepair({
    category,
    cityArea,
    fullAddress,
    departments: effectiveDepartments,
    branches: effectiveBranches
  });
  const matchedBranch = deptRoute.branch || (branchInfo?.covered ? branchInfo.branch : null);
  if (matchedBranch && !jobPayload.branchId) {
    jobPayload.branchId = matchedBranch.id;
  }
  if (deptRoute.departmentId) {
    jobPayload.departmentId = deptRoute.departmentId.slice(0, 128);
  }
  const comingSoonArea = !branchInfo?.covered;

  const activeManagerUids = await fetchActiveManagerUids(uid, {
    departmentId: jobPayload.departmentId,
    department: deptRoute.department,
    departments: effectiveDepartments
  });
  const batch = writeBatch(db);
  batch.set(jobRef, jobPayload);
  batch.set(doc(db, "repair_jobs", jobRef.id, "private", "contact"), {
    jobId: jobRef.id,
    customerId: uid,
    contactPhone: String(contactPhone).trim().slice(0, 30),
    fullAddress: String(fullAddress).trim().slice(0, 250),
    memberUids: [uid],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  initialPhotosBase64.slice(0, 4).forEach((encoded, idx) => {
    const photoRef = doc(collection(db, "repair_jobs", jobRef.id, "photos"));
    batch.set(photoRef, {
      jobId: jobRef.id,
      uploaderId: uid,
      uploaderName: customerName,
      uploaderRole: "CUSTOMER",
      stage: "CUSTOMER_PROBLEM",
      caption: `Problem photo #${idx + 1}`,
      imageBase64: encoded,
      mimeType: "image/jpeg",
      memberUids: [uid],
      createdAt: serverTimestamp()
    });
  });

  activeManagerUids.forEach((mgrUid) => {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: mgrUid,
      title: `New Job Order (${jobCode})`,
      body: `${category.slice(0, 60)} in ${cityArea.slice(0, 60)} needs Manager review & assignment.`,
      type: "NEW_JOB_PENDING",
      relatedJobId: jobRef.id,
      read: false,
      createdAt: serverTimestamp()
    });
  });

  if (resolvedReferrer) {
    const flatComm = Number(platformSettings?.affiliateFlatCommissionCentavos ?? 5000);
    const pct = flatComm > 0 ? 0 : Math.min(50, Math.max(0, Number(platformSettings?.affiliateRepairPercent ?? 5)));
    const safeAmt = Math.max(0, Math.trunc(estimatedCostCentavos));
    const comm = flatComm > 0 ? flatComm : Math.floor((safeAmt * pct) / 100);
    batch.set(doc(db, "affiliate_referrals", `repair_${jobRef.id}`), {
      referrerUid: resolvedReferrer.ownerUid,
      referrerCode: resolvedReferrer.code,
      referrerName: String(resolvedReferrer.ownerName || "Partner").slice(0, 80),
      referrerRole: resolvedReferrer.ownerRole || "CUSTOMER",
      referredUid: uid,
      referredName: customerName,
      referralType: "REPAIR_JOB",
      relatedEntityId: jobRef.id,
      relatedCode: jobCode,
      transactionAmountCentavos: safeAmt,
      commissionPercent: pct,
      commissionCentavos: comm,
      status: "PENDING",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }

  if (comingSoonArea) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: uid,
      title: `Coming Soon in ${String(cityArea).trim().slice(0, 60)}`,
      body: `No active WiFast branch covers ${String(cityArea).trim().slice(0, 80)} yet. We've saved ${jobCode} and marked your area for upcoming service expansion!`,
      type: "COMING_SOON",
      relatedJobId: jobRef.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }

  await batch.commit();
  return { id: jobRef.id, jobCode, comingSoonArea };
}

export async function respondToQuotation(job, quotation, approve, rejectionReason = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (job.customerId !== uid) throw new Error("Only the job customer can approve or reject quotations.");
  const advancedStatuses = new Set([
    "APPROVED",
    "IN_PROGRESS",
    "AWAITING_PARTS",
    "COMPLETED",
    "CUSTOMER_CONFIRMED",
    "CLOSED"
  ]);
  if (quotation.approvalStatus === "APPROVED" && approve && advancedStatuses.has(job.status)) {
    throw new Error("This quotation has already been approved.");
  }
  if (quotation.approvalStatus === "REJECTED" && !approve) {
    throw new Error("This quotation has already been rejected.");
  }

  const nextJobStatus = approve
    ? advancedStatuses.has(job.status)
      ? job.status
      : "APPROVED"
    : advancedStatuses.has(job.status)
    ? job.status
    : "INSPECTION";

  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id, "quotations", quotation.id), {
    approvalStatus: approve ? "APPROVED" : "REJECTED",
    rejectionReason: approve ? "" : String(rejectionReason).trim().slice(0, 500),
    updatedAt: serverTimestamp()
  });

  if (approve) {
    try {
      const qSnap = await getDocs(collection(db, "repair_jobs", job.id, "quotations"));
      qSnap.docs.forEach((d) => {
        if (d.id !== quotation.id && d.data()?.approvalStatus === "PENDING") {
          batch.update(d.ref, {
            approvalStatus: "SUPERSEDED",
            updatedAt: serverTimestamp()
          });
        }
      });
    } catch {
      // Non-fatal if list query fails; primary quotation & job status still advance
    }
  }

  batch.update(doc(db, "repair_jobs", job.id), {
    status: nextJobStatus,
    latestNotes: approve
      ? `Customer approved Quotation v${quotation.version} on Web.`
      : `Quotation v${quotation.version} rejected: ${String(rejectionReason).trim()}`,
    updatedAt: serverTimestamp()
  });

  if (job.technicianId) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.technicianId,
      title: approve ? `Quotation Approved (${job.jobCode})` : `Quotation Rejected (${job.jobCode})`,
      body: approve
        ? `Customer approved Quotation v${quotation.version}. You may start repair.`
        : `Customer requested revision: ${String(rejectionReason).trim()}`,
      type: "QUOTATION_APPROVAL",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }

  await batch.commit();
}

export async function updateJobStatusAsCustomer(job, nextStatus, notes = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), {
    status: nextStatus,
    latestNotes: String(notes).trim() || `Customer updated status to ${nextStatus} on Web.`,
    updatedAt: serverTimestamp()
  });
  if (job.technicianId) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.technicianId,
      title: `${job.jobCode}: ${nextStatus}`,
      body: String(notes).trim() || `Customer updated job status to ${nextStatus}.`,
      type: "CUSTOMER_CONFIRMATION",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
}

export async function submitCustomerPayment(job, {
  amountCentavos,
  method,
  referenceNumber,
  receiptImageBase64 = "",
  notes = ""
}) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const currentStatus = String(job?.status || "").toUpperCase();
  if (currentStatus === "CANCELLED") {
    throw new Error("Cannot record payment on a cancelled job.");
  }
  const amount = Math.trunc(Number(amountCentavos) || 0);
  if (amount <= 0) throw new Error("Payment amount must be greater than ₱0.00.");

  const batch = writeBatch(db);
  batch.set(doc(collection(db, "payments")), {
    jobId: job.id,
    jobCode: job.jobCode,
    customerId: uid,
    customerName: job.customerName || "Customer",
    technicianId: job.technicianId || "",
    technicianName: job.technicianName || "",
    amountCentavos: amount,
    method: String(method || "Cash").trim().slice(0, 40),
    referenceNumber: String(referenceNumber || "").trim().slice(0, 80),
    receiptImageBase64: receiptImageBase64 || "",
    verificationStatus: "PENDING_VERIFICATION",
    verifiedBy: "",
    notes: String(notes || "").trim().slice(0, 400),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  const newPaid = (Number(job.paidAmountCentavos) || 0) + amount;
  const quoted = Number(job.quotedTotalCentavos) || 0;
  const nextPayStatus = quoted > 0 && newPaid >= quoted ? "PAID" : "PARTIAL";

  if (currentStatus !== "CLOSED") {
    batch.update(doc(db, "repair_jobs", job.id), {
      paymentStatus: nextPayStatus,
      paidAmountCentavos: newPaid,
      updatedAt: serverTimestamp()
    });
  }

  if (job.technicianId) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.technicianId,
      title: `Payment Recorded (${job.jobCode})`,
      body: `Customer submitted ${method} payment from Web (pending admin verification).`,
      type: "PAYMENT_UPDATE",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }

  await batch.commit();
}

export async function sendJobChatMessage(job, userProfile, text, attachmentBase64 = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanText = String(text || "").trim();
  if (!cleanText && !attachmentBase64) throw new Error("Enter a message or attach an image.");

  const senderName = String(userProfile?.displayName || auth.currentUser?.displayName || "Customer").slice(0, 80);
  const batch = writeBatch(db);
  batch.set(doc(collection(db, "repair_jobs", job.id, "messages")), {
    jobId: job.id,
    senderId: uid,
    senderName,
    senderRole: "CUSTOMER",
    text: cleanText.slice(0, 2000),
    attachmentBase64: attachmentBase64 || "",
    memberUids: job.memberUids || [uid],
    readBy: [uid],
    createdAt: serverTimestamp()
  });
  if (job.technicianId) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.technicianId,
      title: `New Message on ${job.jobCode}`,
      body: `${senderName}: ${cleanText || "[Photo attachment]"}`.slice(0, 200),
      type: "NEW_MESSAGE",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
}

export async function uploadRepairPhoto(job, userProfile, stage, caption, imageBase64) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!imageBase64 || imageBase64.length < 10) throw new Error("Please select an image.");

  await setDoc(doc(collection(db, "repair_jobs", job.id, "photos")), {
    jobId: job.id,
    uploaderId: uid,
    uploaderName: String(userProfile?.displayName || "Customer").slice(0, 80),
    uploaderRole: "CUSTOMER",
    stage,
    caption: String(caption || stage).trim().slice(0, 200),
    imageBase64,
    mimeType: "image/jpeg",
    memberUids: job.memberUids || [uid],
    createdAt: serverTimestamp()
  });
}

export async function submitTechnicianReview(job, tech, { rating, comment }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (job.hasReview) throw new Error("A review has already been submitted for this job.");
  if (!job.technicianId) throw new Error("Cannot review an unassigned job.");

  const { ratingAvg, ratingCount } = computeNewRatingAverage(
    tech?.ratingAvg ?? 0,
    tech?.ratingCount ?? 0,
    rating
  );
  const intRating = Math.trunc(rating);
  const rewardDelta =
    intRating >= 5
      ? TECH_REWARD_POINTS.FIVE_STAR_REVIEW
      : intRating === 4
      ? TECH_REWARD_POINTS.FOUR_STAR_REVIEW
      : 0;
  const techSnap = await getDoc(doc(db, "technicians", job.technicianId)).catch(() => null);
  const techData = techSnap?.exists() ? techSnap.data() : tech || {};
  const rewardUpdate = computeTechRewardUpdate({
    currentPoints: techData.rewardPoints || 0,
    existingBadges: techData.rewardBadges || [],
    deltaPoints: techData.lastRewardJobId === `rev_${job.id}` ? 0 : rewardDelta,
    isFiveStarReview: intRating >= 5,
    completedCount: techData.completedJobsCount || 0
  });

  const batch = writeBatch(db);
  batch.set(doc(db, "reviews", job.id), {
    jobId: job.id,
    jobCode: job.jobCode,
    customerId: uid,
    customerName: job.customerName || "Customer",
    technicianId: job.technicianId,
    technicianName: job.technicianName || "Technician",
    rating: intRating,
    comment: String(comment || "").trim().slice(0, 1000),
    adminEditAuthorized: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  batch.update(doc(db, "repair_jobs", job.id), {
    hasReview: true,
    updatedAt: serverTimestamp()
  });
  batch.update(doc(db, "technicians", job.technicianId), {
    ratingAvg,
    ratingCount,
    lastReviewJobId: job.id,
    rewardPoints: rewardUpdate.rewardPoints,
    rewardTier: rewardUpdate.rewardTier,
    rewardBadges: rewardUpdate.rewardBadges,
    ...(rewardDelta > 0 ? { lastRewardJobId: `rev_${job.id}` } : {}),
    updatedAt: serverTimestamp()
  });
  await batch.commit();
}

export async function placeProductOrder({
  product,
  userProfile,
  contactPhone,
  deliveryAddress,
  cityArea,
  quantity,
  distanceKm = 0,
  paymentMethod = "Cash on Delivery",
  paymentReference = "",
  notes = "",
  referralCodeInput = "",
  platformSettings = null,
  branches = []
}) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");

  const err = validateProductOrderInput({
    product,
    quantity,
    contactPhone,
    deliveryAddress,
    cityArea
  });
  if (err) throw new Error(err);

  const effectiveInput = String(referralCodeInput || "").trim() || String(userProfile?.referredByCode || "").trim();
  const normalizedRefCode = extractReferralCodeFromInput(effectiveInput);
  let resolvedReferrer = null;
  if (normalizedRefCode) {
    const affSnap = await getDoc(doc(db, "affiliate_profiles", normalizedRefCode));
    const prof = affSnap.exists() ? mapDoc(affSnap) : null;
    if (String(referralCodeInput || "").trim()) {
      if (!prof) throw new Error(`Referral ID '${normalizedRefCode}' was not found.`);
      if (prof.ownerUid === uid) throw new Error("You cannot apply your own Affiliate ID.");
    }
    if (prof && prof.ownerUid !== uid) resolvedReferrer = prof;
  }

  const orderRef = doc(collection(db, "product_orders"));
  const orderCode = `WFP-${Math.floor(1000 + Math.random() * 9000)}`;
  const customerName = String(userProfile?.displayName || auth.currentUser?.displayName || "Customer").slice(0, 80);
  const safeQty = Math.trunc(Number(quantity));
  const safeDistance = Math.min(10000, Math.max(0, Math.trunc(Number(distanceKm) || 0)));
  const deliveryFeeCentavos = calculateDeliveryFeeCentavos(
    safeDistance,
    platformSettings?.deliveryBaseFeeCentavos ?? 0,
    platformSettings?.deliveryPerKmFeeCentavos ?? 1500
  );
  const totalCentavos = calculateOrderTotalCentavos(product.priceCentavos, safeQty, deliveryFeeCentavos, 0);
  const remainingStock = Math.max(0, Number(product.stockCount) - safeQty);

  const orderMap = {
    orderCode,
    customerId: uid,
    customerName,
    contactPhone: String(contactPhone).trim().slice(0, 30),
    deliveryAddress: String(deliveryAddress).trim().slice(0, 250),
    cityArea: String(cityArea).trim().slice(0, 100),
    productId: product.id,
    productName: String(product.name).slice(0, 120),
    productCategory: String(product.category || "Accessories").slice(0, 80),
    unitPriceCentavos: Number(product.priceCentavos),
    quantity: safeQty,
    distanceKm: safeDistance,
    deliveryFeeCentavos,
    discountCentavos: 0,
    discountReason: "",
    totalCentavos,
    paymentMethod: String(paymentMethod || "Cash on Delivery").slice(0, 40),
    paymentReference: String(paymentReference || "").trim().slice(0, 80),
    status: "PENDING",
    notes: String(notes || "").trim().slice(0, 400),
    assignedTechnicianId: "",
    assignedTechnicianName: "",
    assignedByManagerId: "",
    deliveryNotes: "",
    hasTechReview: false,
    techRating: 0,
    techReviewComment: "",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (resolvedReferrer) {
    orderMap.referredByCode = resolvedReferrer.code;
    orderMap.referredByUid = resolvedReferrer.ownerUid;
  }

  const activeManagers = await fetchActiveManagerUids(uid);
  const batch = writeBatch(db);
  batch.set(orderRef, orderMap);
  batch.update(doc(db, "products", product.id), {
    stockCount: remainingStock,
    updatedAt: serverTimestamp()
  });

  if (resolvedReferrer) {
    const flatComm = Number(platformSettings?.affiliateFlatCommissionCentavos ?? 5000);
    const pct = flatComm > 0 ? 0 : Math.min(50, Math.max(0, Number(platformSettings?.affiliateProductPercent ?? 5)));
    const comm = flatComm > 0 ? flatComm : Math.floor((totalCentavos * pct) / 100);
    batch.set(doc(db, "affiliate_referrals", `order_${orderRef.id}`), {
      referrerUid: resolvedReferrer.ownerUid,
      referrerCode: resolvedReferrer.code,
      referrerName: String(resolvedReferrer.ownerName || "Partner").slice(0, 80),
      referrerRole: resolvedReferrer.ownerRole || "CUSTOMER",
      referredUid: uid,
      referredName: customerName,
      referralType: "PRODUCT_ORDER",
      relatedEntityId: orderRef.id,
      relatedCode: orderCode,
      transactionAmountCentavos: totalCentavos,
      commissionPercent: pct,
      commissionCentavos: comm,
      status: "PENDING",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }

  activeManagers.forEach((mgrUid) => {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: mgrUid,
      title: `New Product Order (${orderCode})`,
      body: `${customerName} ordered ${safeQty}x ${product.name} (Web).`,
      type: "PRODUCT_ORDER",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  });

  let effectiveBranches = Array.isArray(branches) && branches.length > 0 ? branches : [];
  if (effectiveBranches.length === 0) {
    try {
      const brSnap = await getDocs(collection(db, "branches"));
      effectiveBranches = mapSnapshotList(brSnap);
    } catch {
      effectiveBranches = [];
    }
  }
  const branchInfo = findNearestBranchForArea(effectiveBranches, cityArea);
  if (!branchInfo?.covered) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: uid,
      title: `Coming Soon for ${String(cityArea).trim().slice(0, 60)}`,
      body: `Direct local branch delivery is not yet available in ${String(cityArea).trim().slice(0, 80)}. Your order ${orderCode} has been logged and branch expansion is coming soon to your area.`,
      type: "COMING_SOON",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  }

  await batch.commit();
  return orderCode;
}

export async function cancelProductOrder(order) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (order.status !== "PENDING") throw new Error("Only pending orders can be cancelled.");

  const batch = writeBatch(db);
  batch.update(doc(db, "product_orders", order.id), {
    status: "CANCELLED",
    notes: "Cancelled by customer from Web app",
    updatedAt: serverTimestamp()
  });

  const prodSnap = await getDoc(doc(db, "products", order.productId));
  if (prodSnap.exists()) {
    const curStock = Math.max(0, Number(prodSnap.data()?.stockCount ?? 0));
    batch.update(doc(db, "products", order.productId), {
      stockCount: Math.min(100000, curStock + Number(order.quantity || 1)),
      updatedAt: serverTimestamp()
    });
  }
  await batch.commit();
}

export async function submitDeliveryReview(order, tech, { rating, comment }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (order.hasTechReview) throw new Error("Delivery technician rating already submitted.");

  const reviewId = `order_${order.id}`;
  const { ratingAvg, ratingCount } = computeNewRatingAverage(
    tech?.ratingAvg ?? 0,
    tech?.ratingCount ?? 0,
    rating
  );
  const intRating = Math.trunc(rating);
  const rewardDelta =
    intRating >= 5
      ? TECH_REWARD_POINTS.FIVE_STAR_REVIEW
      : intRating === 4
      ? TECH_REWARD_POINTS.FOUR_STAR_REVIEW
      : 0;
  const techSnap = await getDoc(doc(db, "technicians", order.assignedTechnicianId)).catch(() => null);
  const techData = techSnap?.exists() ? techSnap.data() : tech || {};
  const rewardUpdate = computeTechRewardUpdate({
    currentPoints: techData.rewardPoints || 0,
    existingBadges: techData.rewardBadges || [],
    deltaPoints: techData.lastRewardJobId === `rev_${reviewId}` ? 0 : rewardDelta,
    isFiveStarReview: intRating >= 5,
    completedCount: techData.completedJobsCount || 0
  });

  const cleanComment = String(comment || "").trim().slice(0, 500);
  const batch = writeBatch(db);
  batch.set(doc(db, "reviews", reviewId), {
    jobId: reviewId,
    jobCode: order.orderCode,
    orderId: order.id,
    customerId: uid,
    customerName: order.customerName || "Customer",
    technicianId: order.assignedTechnicianId,
    technicianName: order.assignedTechnicianName || "Technician",
    rating: intRating,
    comment: cleanComment,
    adminEditAuthorized: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  batch.update(doc(db, "product_orders", order.id), {
    hasTechReview: true,
    techRating: intRating,
    techReviewComment: cleanComment,
    updatedAt: serverTimestamp()
  });
  batch.update(doc(db, "technicians", order.assignedTechnicianId), {
    ratingAvg,
    ratingCount,
    lastReviewJobId: reviewId,
    rewardPoints: rewardUpdate.rewardPoints,
    rewardTier: rewardUpdate.rewardTier,
    rewardBadges: rewardUpdate.rewardBadges,
    ...(rewardDelta > 0 ? { lastRewardJobId: `rev_${reviewId}` } : {}),
    updatedAt: serverTimestamp()
  });
  await batch.commit();
}

export async function recordAffiliateVisitOrSignIn(codeInput, isSignIn) {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  const code = extractReferralCodeFromInput(codeInput);
  if (code.length < 4) return;
  try {
    const ref = doc(db, "affiliate_profiles", code);
    const snap = await getDoc(ref);
    if (snap.exists() && snap.data()?.ownerUid !== uid) {
      const curClicks = Math.max(0, Number(snap.data()?.clickCount ?? 0));
      const curSignIns = Math.max(0, Number(snap.data()?.signInCount ?? 0));
      await updateDoc(ref, {
        clickCount: curClicks + 1,
        signInCount: curSignIns + (isSignIn ? 1 : 0),
        updatedAt: serverTimestamp()
      });
    }
  } catch {
    // Silent non-blocking metric update
  }
}

export async function redeemAppDownloadReferral(codeInput, userProfile, bonusCentavos = 5000) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const code = extractReferralCodeFromInput(codeInput);
  if (code.length < 4) throw new Error("Enter a valid Affiliate ID or invitation link.");

  const affSnap = await getDoc(doc(db, "affiliate_profiles", code));
  if (!affSnap.exists()) throw new Error(`Affiliate ID '${code}' was not found.`);
  const prof = mapDoc(affSnap);
  if (prof.ownerUid === uid) throw new Error("You cannot redeem your own Affiliate ID.");

  const userSnap = await getDoc(doc(db, "users", uid));
  if (userSnap.exists() && userSnap.data()?.referredByUid) {
    throw new Error("You have already redeemed a referrer Affiliate ID.");
  }

  const referralId = `app_${uid}`;
  const batch = writeBatch(db);
  batch.update(doc(db, "users", uid), {
    referredByCode: prof.code,
    referredByUid: prof.ownerUid,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(db, "affiliate_referrals", referralId), {
    referrerUid: prof.ownerUid,
    referrerCode: prof.code,
    referrerName: String(prof.ownerName || "Partner").slice(0, 80),
    referrerRole: prof.ownerRole || "CUSTOMER",
    referredUid: uid,
    referredName: String(userProfile?.displayName || "WiFast User").slice(0, 80),
    referralType: "APP_DOWNLOAD",
    relatedEntityId: uid,
    relatedCode: "APP-INVITE",
    transactionAmountCentavos: 0,
    commissionPercent: 0,
    commissionCentavos: Math.min(1000000, Math.max(0, Math.trunc(bonusCentavos))),
    status: "APPROVED",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: prof.ownerUid,
    title: "New Affiliate App Referral!",
    body: `${userProfile?.displayName || "A user"} joined using your Affiliate ID (${prof.code}).`,
    type: "AFFILIATE_REFERRAL",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function requestAffiliatePayout({
  affiliateCode,
  userProfile,
  referrals,
  method,
  accountDetails
}) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const approved = referrals.filter((r) => r.status === "APPROVED" && Number(r.commissionCentavos) > 0);
  if (approved.length === 0) throw new Error("No approved unpaid affiliate commissions ready for payout.");
  if (String(accountDetails || "").trim().length < 3) {
    throw new Error("Enter your payout account details (GCash number or bank account).");
  }

  const totalCentavos = approved.reduce((sum, r) => sum + Number(r.commissionCentavos || 0), 0);
  const safeCode = extractReferralCodeFromInput(affiliateCode) || generateAffiliateCodeForUid(uid);
  const safeName = String(userProfile?.displayName || "WiFast Partner").slice(0, 80);
  const payoutRef = doc(collection(db, "affiliate_payout_requests"));
  const activeManagers = await fetchActiveManagerUids(uid);

  const batch = writeBatch(db);
  batch.set(payoutRef, {
    affiliateUid: uid,
    affiliateCode: safeCode,
    affiliateName: safeName,
    affiliateRole: userProfile?.role || "CUSTOMER",
    amountCentavos: totalCentavos,
    method: String(method || "GCash").slice(0, 40),
    accountDetails: String(accountDetails).trim().slice(0, 200),
    status: "PENDING",
    payoutReference: "",
    managerNotes: "",
    processedBy: "",
    referralIds: approved.map((r) => r.id).slice(0, 200),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  activeManagers.forEach((mgrUid) => {
    const title = `Affiliate Payout Request (${safeCode})`;
    const body = `${safeName} requested ₱${(totalCentavos / 100).toFixed(2)} payout via ${method}.`;
    batch.set(doc(collection(db, "notifications")), {
      recipientId: mgrUid,
      title,
      body,
      type: "AFFILIATE_PAYOUT_REQUEST",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
    batch.set(doc(collection(db, "push_outbox")), {
      targetUid: mgrUid,
      senderUid: uid,
      title,
      body,
      eventType: "AFFILIATE_PAYOUT_REQUEST",
      relatedId: payoutRef.id,
      status: "QUEUED",
      channel: "FCM",
      createdAt: serverTimestamp()
    });
  });

  await batch.commit();
}

export async function markNotificationRead(notifId) {
  await updateDoc(doc(db, "notifications", notifId), { read: true });
}

export async function markAllNotificationsRead(notifications) {
  const unread = (notifications || []).filter((n) => !n.read);
  if (unread.length === 0) return;
  const batch = writeBatch(db);
  unread.slice(0, 200).forEach((n) => {
    batch.update(doc(db, "notifications", n.id), { read: true });
  });
  await batch.commit();
}

export async function deleteNotification(notifId) {
  if (!notifId) return;
  await deleteDoc(doc(db, "notifications", notifId));
}

export async function clearAllNotifications(notifications = []) {
  const list = Array.isArray(notifications) ? notifications.filter((n) => n?.id) : [];
  if (list.length === 0) return;
  for (let i = 0; i < list.length; i += 350) {
    const chunk = list.slice(i, i + 350);
    const batch = writeBatch(db);
    chunk.forEach((n) => batch.delete(doc(db, "notifications", n.id)));
    await batch.commit();
  }
}

export function subscribeTechnicianStreams(uid, { isApproved }, handlers) {
  const unsubs = [];

  unsubs.push(
    onSnapshot(doc(db, "technicians", uid), (snap) => {
      handlers.onMyTechProfile(snap.exists() ? mapDoc(snap) : null);
    }, handlers.onError)
  );

  unsubs.push(
    onSnapshot(doc(db, "technicians", uid, "private", "verification"), (snap) => {
      handlers.onMyTechVerification(snap.exists() ? mapDoc(snap) : null);
    }, handlers.onError)
  );

  if (isApproved) {
    unsubs.push(
      onSnapshot(
        query(collection(db, "repair_jobs"), where("status", "==", "OPEN")),
        (snap) => handlers.onOpenJobs(mapSnapshotList(snap)),
        handlers.onError
      )
    );
  } else {
    handlers.onOpenJobs([]);
  }

  unsubs.push(
    onSnapshot(
      query(collection(db, "repair_jobs"), where("technicianId", "==", uid)),
      (snap) => handlers.onTechAssignedJobs(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "commission_ledger"), where("technicianId", "==", uid)),
      (snap) => handlers.onTechLedger(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "payout_requests"), where("technicianId", "==", uid)),
      (snap) => handlers.onTechPayouts(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "reviews"), where("technicianId", "==", uid)),
      (snap) => handlers.onTechReviews(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, "product_orders"), where("assignedTechnicianId", "==", uid)),
      (snap) => handlers.onTechDeliveries(mapSnapshotList(snap)),
      handlers.onError
    )
  );

  return () => unsubs.forEach((fn) => fn());
}

export function subscribePrivilegedStreams({ isAdmin, isManager, isPartnerManager = false, isPartnerCollector = false }, handlers) {
  if (!isAdmin && !isManager && !isPartnerManager && !isPartnerCollector) return () => {};
  const unsubs = [];

  if (isAdmin || isManager || isPartnerManager) {
    unsubs.push(
      onSnapshot(collection(db, "users"), (snap) => handlers.onAllUsers(mapSnapshotList(snap)), handlers.onError)
    );
  }
  unsubs.push(
    onSnapshot(collection(db, "managers"), (snap) => handlers.onAllManagers(mapSnapshotList(snap)), handlers.onError)
  );

  if (isAdmin || isManager) {
    unsubs.push(
      onSnapshot(collection(db, "technicians"), (snap) => handlers.onAllTechnicians(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "repair_jobs"), (snap) => handlers.onAllJobs(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "payments"), (snap) => handlers.onAllPayments(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "commission_ledger"), (snap) => handlers.onAllLedger(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "disputes"), (snap) => handlers.onAllDisputes(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "product_orders"), (snap) => handlers.onAllOrders(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "affiliate_profiles"), (snap) => handlers.onAllAffiliateProfiles(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "affiliate_referrals"), (snap) => handlers.onAllAffiliateReferrals(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "affiliate_payout_requests"), (snap) => handlers.onAllAffiliatePayouts(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "branches"), (snap) => handlers.onBranches?.(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "stage_surveys"), (snap) => handlers.onStageSurveys?.(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "recurring_repairs"), (snap) => handlers.onRecurringRepairs?.(mapSnapshotList(snap)), handlers.onError)
    );
  }

  if (isAdmin || isPartnerManager || isPartnerCollector) {
    unsubs.push(
      onSnapshot(collection(db, "pisowifi_partners"), (snap) => handlers.onPisoWifiPartners?.(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "partner_sales_logs"), (snap) => handlers.onPartnerSalesLogs?.(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "partner_collectors"), (snap) => handlers.onPartnerCollectors?.(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "partner_collections"), (snap) => handlers.onPartnerCollections?.(mapSnapshotList(snap)), handlers.onError)
    );
  }

  if (isAdmin || isPartnerManager) {
    unsubs.push(
      onSnapshot(collection(db, "partner_departments"), (snap) => handlers.onPartnerDepartments?.(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "partner_payouts"), (snap) => handlers.onPartnerPayouts?.(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "partner_documents"), (snap) => handlers.onPartnerDocuments?.(mapSnapshotList(snap)), handlers.onError)
    );
  }

  if (isAdmin) {
    unsubs.push(
      onSnapshot(collection(db, "payout_requests"), (snap) => handlers.onAllPayouts(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "audit_logs"), (snap) => handlers.onAuditLogs(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "co_admins"), (snap) => handlers.onAllCoAdmins(mapSnapshotList(snap)), handlers.onError)
    );
    unsubs.push(
      onSnapshot(collection(db, "visitor_sessions"), (snap) => handlers.onVisitorSessions?.(mapSnapshotList(snap)), handlers.onError)
    );
  }

  return () => unsubs.forEach((fn) => fn());
}

// --- TECHNICIAN ACTIONS ---
export async function registerOrUpdateTechnician({
  displayName,
  phone,
  address,
  serviceArea,
  specialties,
  bio,
  govIdType,
  govIdNumber,
  verificationDocBase64 = "",
  photoBase64 = ""
}) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanName = String(displayName || "").trim().slice(0, 80);
  const cleanPhone = String(phone || "").trim().slice(0, 30);
  const cleanAddr = String(address || "").trim().slice(0, 250);
  const cleanArea = String(serviceArea || "").trim().slice(0, 120);
  const cleanSpecs = Array.isArray(specialties) ? specialties.filter(Boolean).slice(0, 12) : [];
  if (cleanName.length < 2) throw new Error("Full name is required.");
  if (cleanPhone.length < 5) throw new Error("Valid phone number is required.");
  if (cleanAddr.length < 3) throw new Error("Complete address is required.");
  if (cleanArea.length < 2) throw new Error("Service area is required.");
  if (cleanSpecs.length === 0) throw new Error("Select at least one repair specialty.");
  if (String(govIdType || "").trim().length < 2 || String(govIdNumber || "").trim().length < 3) {
    throw new Error("Government ID type and ID number are required.");
  }

  const techRef = doc(db, "technicians", uid);
  const verRef = doc(db, "technicians", uid, "private", "verification");
  const [techSnap, verSnap] = await Promise.all([getDoc(techRef), getDoc(verRef)]);

  const batch = writeBatch(db);
  if (!techSnap.exists()) {
    const payload = {
      techId: uid,
      displayName: cleanName,
      serviceArea: cleanArea,
      specialties: cleanSpecs,
      bio: String(bio || "").trim().slice(0, 500),
      phone: cleanPhone,
      isOnline: true,
      availabilityUpdatedAt: serverTimestamp(),
      approvalStatus: "PENDING",
      ratingAvg: 0,
      ratingCount: 0,
      completedJobsCount: 0,
      lastReviewJobId: "",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (photoBase64) payload.photoBase64 = photoBase64;
    batch.set(techRef, payload);
  } else {
    const updates = {
      displayName: cleanName,
      serviceArea: cleanArea,
      specialties: cleanSpecs,
      bio: String(bio || "").trim().slice(0, 500),
      phone: cleanPhone,
      updatedAt: serverTimestamp()
    };
    if (photoBase64) updates.photoBase64 = photoBase64;
    batch.update(techRef, updates);
  }

  const cleanDoc = String(verificationDocBase64 || (verSnap.exists() ? verSnap.data()?.verificationDocBase64 : "") || "");
  if (!verSnap.exists()) {
    batch.set(verRef, {
      techId: uid,
      phone: cleanPhone,
      address: cleanAddr,
      govIdType: String(govIdType).trim().slice(0, 60),
      govIdNumber: String(govIdNumber).trim().slice(0, 60),
      verificationDocBase64: cleanDoc,
      rejectionReason: "",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    batch.update(verRef, {
      phone: cleanPhone,
      address: cleanAddr,
      govIdType: String(govIdType).trim().slice(0, 60),
      govIdNumber: String(govIdNumber).trim().slice(0, 60),
      verificationDocBase64: cleanDoc,
      updatedAt: serverTimestamp()
    });
  }

  await batch.commit();
}

export async function updateTechnicianOnlineStatus(isOnline) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  await updateDoc(doc(db, "technicians", uid), {
    isOnline: Boolean(isOnline),
    availabilityUpdatedAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function updateTechnicianPhoto(photoBase64) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!photoBase64) throw new Error("Select a photo first.");
  await updateDoc(doc(db, "technicians", uid), {
    photoBase64,
    updatedAt: serverTimestamp()
  });
}

export async function updateTechnicianLocation(latitude, longitude, locationLabel = "Web GPS Pin") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const lat = Number(latitude);
  const lng = Number(longitude);
  if (!Number.isFinite(lat) || !Number.isFinite(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
    throw new Error("Invalid GPS coordinates.");
  }
  await updateDoc(doc(db, "technicians", uid), {
    latitude: lat,
    longitude: lng,
    locationLabel: String(locationLabel || "GPS Pin").trim().slice(0, 120),
    locationUpdatedAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function acceptOpenJob(job, techName, departments = []) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (job.status !== "OPEN") throw new Error("Job is no longer open.");
  if (job.technicianId) throw new Error("A technician is already assigned.");
  const safeName = String(techName || "Technician").trim().slice(0, 80);
  let scopedDepts = Array.isArray(departments) ? departments : [];
  if (scopedDepts.length === 0) {
    try {
      scopedDepts = mapSnapshotList(await getDocs(collection(db, "departments")));
    } catch {
      scopedDepts = [];
    }
  }
  const route = !job.departmentId
    ? resolveDepartmentAndBranchForRepair({
        category: job.category || "",
        cityArea: job.cityArea || "",
        departments: scopedDepts
      })
    : { departmentId: job.departmentId, department: null };
  const activeMgrs = await fetchActiveManagerUids(uid, {
    departmentId: job.departmentId || route.departmentId || "",
    department: route.department || null,
    departments: scopedDepts
  });

  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), {
    requestedTechnicianId: uid,
    requestedTechnicianName: safeName,
    managerApprovalStatus: "PENDING",
    latestNotes: `${safeName} requested to accept job order (awaiting Manager approval).`,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: job.customerId,
    title: `Technician Request (${job.jobCode})`,
    body: `${safeName} requested your ${job.category} job. Pending Manager approval.`,
    type: "JOB_CLAIM_PENDING",
    relatedJobId: job.id,
    read: false,
    createdAt: serverTimestamp()
  });
  activeMgrs.forEach((mgrUid) => {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: mgrUid,
      title: `Approve Tech Claim (${job.jobCode})`,
      body: `${safeName} requested ${job.category} in ${job.cityArea}. Open Repairs to approve or decline.`,
      type: "TECH_CLAIM_APPROVAL",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  });
  await batch.commit();
}

export async function updateJobStatusAsTechnician(job, nextStatus, notes = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (job.technicianId !== uid) throw new Error("Only the assigned technician can update this job.");
  if (nextStatus === "COMPLETED" && !canTechnicianMarkCompleted(job)) {
    throw new Error(`Cannot mark job COMPLETED from ${job.status || "current"} status.`);
  }

  const batch1 = writeBatch(db);
  batch1.update(doc(db, "repair_jobs", job.id), {
    status: nextStatus,
    ...(nextStatus === "COMPLETED"
      ? { completedAtMillis: Date.now(), warrantyDays: Number(job.warrantyDays || 30) }
      : {}),
    latestNotes: String(notes || `Technician set status to ${nextStatus}`).trim().slice(0, 1000),
    updatedAt: serverTimestamp()
  });
  if (nextStatus === "COMPLETED" && Number(job.quotedTotalCentavos || 0) > 0) {
    try {
      const ledgerRef = doc(db, "commission_ledger", job.id);
      if (!(await getDoc(ledgerRef)).exists()) {
        const calc = calculateCommissionBreakdown({
          laborCentavos: job.quotedLaborCentavos || 0,
          partsCentavos: Number(job.quotedPartsCentavos || 0) + Number(job.extraPartsCentavos || 0),
          travelCentavos: job.quotedTravelCentavos || 0,
          otherCentavos: job.quotedOtherCentavos || 0,
          commissionRatePercent: job.commissionRatePercent ?? 20,
          discountCentavos: job.discountCentavos || 0
        });
        batch1.set(ledgerRef, {
          jobId: job.id,
          jobCode: job.jobCode,
          customerId: job.customerId,
          technicianId: uid,
          technicianName: job.technicianName || "Technician",
          category: job.category || "Other",
          laborCentavos: calc.laborCentavos,
          partsCentavos: calc.partsCentavos,
          travelCentavos: calc.travelCentavos,
          otherCentavos: calc.otherCentavos,
          discountCentavos: calc.discountCentavos,
          discountReason: String(job.discountReason || "").slice(0, 300),
          totalCustomerChargeCentavos: calc.totalCustomerChargeCentavos,
          commissionRatePercent: calc.commissionRatePercent,
          commissionCentavos: calc.commissionCentavos,
          technicianLaborEarningsCentavos: calc.technicianLaborEarningsCentavos,
          technicianTotalPayableCentavos: calc.technicianTotalPayableCentavos,
          settlementStatus: "UNSETTLED",
          payoutRequestId: "",
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp()
        });
      }
    } catch {
      // Non-fatal pre-check fallback
    }
  }
  batch1.set(doc(collection(db, "notifications")), {
    recipientId: job.customerId,
    title: `Repair Update: ${nextStatus} (${job.jobCode})`.slice(0, 120),
    body: String(notes || `Job ${job.jobCode} updated to ${nextStatus}.`).trim().slice(0, 400),
    type: nextStatus === "COMPLETED" ? "JOB_COMPLETED" : "PROGRESS_UPDATE",
    relatedJobId: job.id,
    read: false,
    createdAt: serverTimestamp()
  });
  await batch1.commit();

  if (nextStatus === "COMPLETED") {
    try {
      const affRef = doc(db, "affiliate_referrals", `repair_${job.id}`);
      const affSnap = await getDoc(affRef);
      if (affSnap.exists()) {
        const pct = Math.min(50, Math.max(0, Number(affSnap.data()?.commissionPercent ?? 0)));
        const amt = Math.max(Number(job.quotedTotalCentavos || 0), Number(affSnap.data()?.transactionAmountCentavos || 0));
        const curComm = Math.max(0, Number(affSnap.data()?.commissionCentavos || 0));
        const comm = pct === 0 && curComm > 0 ? curComm : Math.floor((amt * pct) / 100);
        await updateDoc(affRef, {
          transactionAmountCentavos: amt,
          commissionCentavos: comm,
          status: "APPROVED",
          updatedAt: serverTimestamp()
        });
      }
      const techRef = doc(db, "technicians", uid);
      const techSnap = await getDoc(techRef).catch(() => null);
      if (techSnap && techSnap.exists() && techSnap.data()?.lastRewardJobId !== job.id) {
        const td = techSnap.data() || {};
        const nextCompleted = Math.max(0, Number(td.completedJobsCount || 0)) + 1;
        const rew = computeTechRewardUpdate({
          currentPoints: td.rewardPoints || 0,
          existingBadges: td.rewardBadges || [],
          deltaPoints: TECH_REWARD_POINTS.REPAIR_COMPLETED,
          isJobCompletion: true,
          completedCount: nextCompleted
        });
        await updateDoc(techRef, {
          rewardPoints: rew.rewardPoints,
          rewardTier: rew.rewardTier,
          rewardBadges: rew.rewardBadges,
          completedJobsCount: nextCompleted,
          lastRewardJobId: job.id,
          updatedAt: serverTimestamp()
        });
      }
    } catch {
      // Non-fatal auxiliary ledger/affiliate/reward sync
    }
  }
}

export async function updateRepairFieldTracking(job, trackingStatus, note = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (job.technicianId !== uid) throw new Error("Only assigned technician can update field tracking.");

  const defaults = {
    ON_THE_WAY: `${job.technicianName || "Technician"} is on the way to your location.`,
    NEAR_LOCATION: `${job.technicianName || "Technician"} is near your location.`,
    ARRIVED: `${job.technicianName || "Technician"} has arrived at your location.`,
    NONE: "Field tracking reset to scheduled."
  };
  const cleanNote = String(note || "").trim().slice(0, 300) || defaults[trackingStatus] || "Arrival update";
  const labelMap = {
    NONE: "Scheduled",
    ON_THE_WAY: "On the way",
    NEAR_LOCATION: "Near location",
    ARRIVED: "Arrived"
  };
  const title = `${job.jobCode}: ${labelMap[trackingStatus] || trackingStatus}`.slice(0, 120);

  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), {
    fieldTrackingStatus: trackingStatus,
    fieldTrackingNote: cleanNote,
    fieldTrackingUpdatedAt: serverTimestamp(),
    latestNotes: `[Live Status: ${labelMap[trackingStatus] || trackingStatus}] ${cleanNote}`.slice(0, 1000),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: job.customerId,
    title,
    body: cleanNote.slice(0, 400),
    type: "FIELD_TRACKING_UPDATE",
    relatedJobId: job.id,
    read: false,
    createdAt: serverTimestamp()
  });
  if (trackingStatus !== "NONE") {
    batch.set(doc(collection(db, "push_outbox")), {
      targetUid: job.customerId,
      senderUid: uid,
      title,
      body: cleanNote.slice(0, 400),
      eventType: `FIELD_${trackingStatus}`,
      relatedId: job.id,
      status: "QUEUED",
      channel: "FCM",
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
}

export async function submitQuotation(
  job,
  techName,
  existingQuotations,
  {
    laborCentavos,
    partsCentavos,
    travelCentavos,
    otherCentavos,
    discountCentavos = 0,
    discountReason = "",
    estimatedCompletion,
    notes = "",
    commissionRatePercent = 20,
    requireCustomerApproval = true
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (job.technicianId !== uid) throw new Error("Only the assigned technician can submit quotations.");
  if (!String(estimatedCompletion || "").trim()) throw new Error("Estimated completion time is required.");

  const calc = calculateCommissionBreakdown({
    laborCentavos,
    partsCentavos,
    travelCentavos,
    otherCentavos,
    commissionRatePercent,
    discountCentavos
  });
  if (calc.totalCustomerChargeCentavos <= 0) throw new Error("Total quotation must be greater than ₱0.00.");

  const nextVersion = existingQuotations.reduce((m, q) => Math.max(m, Number(q.version || 0)), 0) + 1;
  const quoteRef = doc(collection(db, "repair_jobs", job.id, "quotations"));
  const nextStatus = requireCustomerApproval ? "AWAITING_APPROVAL" : "QUOTATION_SUBMITTED";
  const cleanDiscReason = String(discountReason || "").trim().slice(0, 300);

  const batch = writeBatch(db);
  existingQuotations
    .filter((q) => q.approvalStatus === "PENDING")
    .forEach((old) => {
      batch.update(doc(db, "repair_jobs", job.id, "quotations", old.id), {
        approvalStatus: "SUPERSEDED",
        updatedAt: serverTimestamp()
      });
    });

  batch.set(quoteRef, {
    jobId: job.id,
    customerId: job.customerId,
    technicianId: uid,
    technicianName: String(techName || "Technician").trim().slice(0, 80),
    version: nextVersion,
    laborCentavos: calc.laborCentavos,
    partsCentavos: calc.partsCentavos,
    travelCentavos: calc.travelCentavos,
    otherCentavos: calc.otherCentavos,
    discountCentavos: calc.discountCentavos,
    discountReason: cleanDiscReason,
    totalCentavos: calc.totalCustomerChargeCentavos,
    notes: String(notes || "").trim().slice(0, 1000),
    estimatedCompletion: String(estimatedCompletion).trim().slice(0, 120),
    approvalStatus: "PENDING",
    rejectionReason: "",
    memberUids: job.memberUids || [job.customerId, uid],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  batch.update(doc(db, "repair_jobs", job.id), {
    status: nextStatus,
    activeQuotationId: quoteRef.id,
    quotedLaborCentavos: calc.laborCentavos,
    quotedPartsCentavos: calc.partsCentavos,
    extraPartsCentavos: 0,
    extraPartsDescription: "",
    quotedTravelCentavos: calc.travelCentavos,
    quotedOtherCentavos: calc.otherCentavos,
    discountCentavos: calc.discountCentavos,
    discountReason: cleanDiscReason,
    quotedTotalCentavos: calc.totalCustomerChargeCentavos,
    commissionRatePercent: calc.commissionRatePercent,
    commissionCentavos: calc.commissionCentavos,
    technicianEarningsCentavos: calc.technicianTotalPayableCentavos,
    latestNotes: `Quotation v${nextVersion} submitted on Web.`,
    updatedAt: serverTimestamp()
  });

  batch.set(doc(collection(db, "notifications")), {
    recipientId: job.customerId,
    title: `Quotation Ready (${job.jobCode})`,
    body: `Quotation v${nextVersion} submitted by ${techName}. Review and approve.`,
    type: "QUOTATION_SUBMITTED",
    relatedJobId: job.id,
    read: false,
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function updateCustomerInvoiceAsTechnician(
  job,
  {
    laborCentavos,
    basePartsCentavos,
    extraPartsCentavos,
    extraPartsDescription,
    travelCentavos,
    otherCentavos,
    discountCentavos = 0,
    discountReason = "",
    notes = ""
  }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (job.technicianId !== uid) throw new Error("Only the assigned technician can update the invoice.");
  const safeExtra = Math.max(0, Math.trunc(extraPartsCentavos || 0));
  const cleanExtraDesc = String(extraPartsDescription || "").trim().slice(0, 400);
  if (safeExtra > 0 && !cleanExtraDesc) {
    throw new Error("Describe the extra replacement parts added to the invoice.");
  }

  const calc = calculateCommissionBreakdown({
    laborCentavos,
    partsCentavos: Math.max(0, Math.trunc(basePartsCentavos || 0)) + safeExtra,
    travelCentavos,
    otherCentavos,
    commissionRatePercent: job.commissionRatePercent ?? 20,
    discountCentavos
  });
  if (calc.totalCustomerChargeCentavos <= 0) {
    throw new Error("Invoice total must be greater than ₱0.00.");
  }

  const summary = `Invoice updated: ₱${(calc.totalCustomerChargeCentavos / 100).toFixed(2)}${
    safeExtra > 0 ? ` (extra parts ₱${(safeExtra / 100).toFixed(2)}: ${cleanExtraDesc})` : ""
  }${notes ? ` — ${notes}` : ""}`.slice(0, 1000);

  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), {
    quotedLaborCentavos: calc.laborCentavos,
    quotedPartsCentavos: Math.max(0, Math.trunc(basePartsCentavos || 0)),
    extraPartsCentavos: safeExtra,
    extraPartsDescription: cleanExtraDesc,
    quotedTravelCentavos: calc.travelCentavos,
    quotedOtherCentavos: calc.otherCentavos,
    discountCentavos: calc.discountCentavos,
    discountReason: String(discountReason || "").trim().slice(0, 300),
    quotedTotalCentavos: calc.totalCustomerChargeCentavos,
    commissionCentavos: calc.commissionCentavos,
    technicianEarningsCentavos: calc.technicianTotalPayableCentavos,
    latestNotes: summary,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: job.customerId,
    title: `Invoice Updated (${job.jobCode})`,
    body: summary.slice(0, 400),
    type: "INVOICE_UPDATED",
    relatedJobId: job.id,
    read: false,
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function requestTechnicianPayout(techName, unsettledEntries, { method, accountDetails }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const eligible = (unsettledEntries || []).filter(
    (e) => e.settlementStatus !== "PAID_OUT" && !e.payoutRequestId
  );
  if (eligible.length === 0) throw new Error("No unsettled earnings available for payout.");
  if (String(accountDetails || "").trim().length < 3) {
    throw new Error("Provide valid GCash number or bank account details.");
  }
  const amount = eligible.reduce((s, e) => s + Number(e.technicianTotalPayableCentavos || 0), 0);
  if (amount <= 0) throw new Error("Payable amount must be greater than ₱0.00.");

  await setDoc(doc(collection(db, "payout_requests")), {
    technicianId: uid,
    technicianName: String(techName || "Technician").trim().slice(0, 80),
    amountCentavos: amount,
    method: String(method || "GCash").trim().slice(0, 40),
    accountDetails: String(accountDetails).trim().slice(0, 200),
    status: "PENDING",
    payoutReference: "",
    adminNotes: "",
    ledgerJobIds: eligible.map((e) => e.jobId).slice(0, 100),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function technicianUpdateDeliveryStatus(order, newStatus, deliveryNotes = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (order.assignedTechnicianId !== uid) throw new Error("Only the assigned courier can update this delivery.");
  if (!["SHIPPED", "NEAR_LOCATION", "ARRIVED", "DELIVERED"].includes(newStatus)) {
    throw new Error("Invalid delivery status.");
  }

  const labelMap = {
    SHIPPED: "On the Way",
    NEAR_LOCATION: "Near Location",
    ARRIVED: "Arrived",
    DELIVERED: "Delivered"
  };
  const updates = {
    status: newStatus,
    deliveryNotes: String(deliveryNotes || `Status updated to ${labelMap[newStatus]}`).trim().slice(0, 400),
    deliveryStageUpdatedAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (newStatus === "DELIVERED") updates.deliveredAt = serverTimestamp();

  const batch = writeBatch(db);
  batch.update(doc(db, "product_orders", order.id), updates);

  if (newStatus === "DELIVERED") {
    try {
      const affRef = doc(db, "affiliate_referrals", `order_${order.id}`);
      if ((await getDoc(affRef)).exists()) {
        batch.update(affRef, { status: "APPROVED", updatedAt: serverTimestamp() });
      }
      const rewardKey = `deliv_${order.id}`;
      const techRef = doc(db, "technicians", uid);
      const techSnap = await getDoc(techRef).catch(() => null);
      if (techSnap && techSnap.exists() && techSnap.data()?.lastRewardJobId !== rewardKey) {
        const td = techSnap.data() || {};
        const rew = computeTechRewardUpdate({
          currentPoints: td.rewardPoints || 0,
          existingBadges: td.rewardBadges || [],
          deltaPoints: TECH_REWARD_POINTS.DELIVERY_COMPLETED,
          isDeliveryCompletion: true,
          completedCount: td.completedJobsCount || 0
        });
        batch.update(techRef, {
          rewardPoints: rew.rewardPoints,
          rewardTier: rew.rewardTier,
          rewardBadges: rew.rewardBadges,
          lastRewardJobId: rewardKey,
          updatedAt: serverTimestamp()
        });
      }
    } catch {
      // Non-fatal
    }
  }

  const courier = order.assignedTechnicianName || "Your delivery technician";
  const title = `Delivery (${order.orderCode}): ${labelMap[newStatus]}`.slice(0, 120);
  const body =
    newStatus === "SHIPPED"
      ? `${courier} is on the way with ${order.productName}.`
      : newStatus === "NEAR_LOCATION"
      ? `${courier} is near your location with ${order.productName}.`
      : newStatus === "ARRIVED"
      ? `${courier} has arrived at your location with ${order.productName}.`
      : `${order.productName} has been delivered by ${courier}. You can now rate your delivery technician.`;

  batch.set(doc(collection(db, "notifications")), {
    recipientId: order.customerId,
    title,
    body: body.slice(0, 400),
    type: newStatus === "DELIVERED" ? "PRODUCT_ORDER" : "ORDER_DELIVERY_UPDATE",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "push_outbox")), {
    targetUid: order.customerId,
    senderUid: uid,
    title,
    body: body.slice(0, 400),
    eventType: `ORDER_${newStatus}`,
    relatedId: order.id,
    status: "QUEUED",
    channel: "FCM",
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function uploadRepairPhotoAsRole(job, userProfile, role, stage, caption, imageBase64) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!imageBase64) throw new Error("Choose an image first.");
  await setDoc(doc(collection(db, "repair_jobs", job.id, "photos")), {
    jobId: job.id,
    uploaderId: uid,
    uploaderName: String(userProfile?.displayName || role).slice(0, 80),
    uploaderRole: role,
    stage,
    caption: String(caption || stage).trim().slice(0, 200),
    imageBase64,
    mimeType: "image/jpeg",
    memberUids: job.memberUids || [job.customerId, uid],
    createdAt: serverTimestamp()
  });
}

export async function sendJobChatMessageAsRole(job, userProfile, role, text, attachmentBase64 = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanText = String(text || "").trim();
  if (!cleanText && !attachmentBase64) throw new Error("Enter a message.");
  const senderName = String(userProfile?.displayName || role).slice(0, 80);
  const recipientId = role === "TECHNICIAN" ? job.customerId : job.technicianId;

  const batch = writeBatch(db);
  batch.set(doc(collection(db, "repair_jobs", job.id, "messages")), {
    jobId: job.id,
    senderId: uid,
    senderName,
    senderRole: role,
    text: cleanText.slice(0, 2000),
    attachmentBase64: attachmentBase64 || "",
    memberUids: job.memberUids || [job.customerId, uid],
    readBy: [uid],
    createdAt: serverTimestamp()
  });
  if (recipientId && recipientId !== uid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId,
      title: `New Message on ${job.jobCode}`,
      body: `${senderName}: ${cleanText || "[Photo]"}`.slice(0, 200),
      type: "NEW_MESSAGE",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
}

// --- MANAGER & ADMIN ACTIONS ---
export async function setTechnicianApprovalStatus(tech, newStatus, reason, actorName, actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  const techId = tech.techId || tech.id;
  batch.update(doc(db, "technicians", techId), {
    approvalStatus: newStatus,
    updatedAt: serverTimestamp()
  });
  const verRef = doc(db, "technicians", techId, "private", "verification");
  try {
    if ((await getDoc(verRef)).exists()) {
      batch.update(verRef, {
        rejectionReason: String(reason || "").trim().slice(0, 300),
        updatedAt: serverTimestamp()
      });
    }
  } catch {
    // Skip if absent
  }
  batch.set(doc(collection(db, "notifications")), {
    recipientId: techId,
    title: `Technician Status: ${newStatus}`,
    body: String(reason || "").trim() || `Your technician account status is now ${newStatus}.`,
    type: "TECH_APPROVAL",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Staff").slice(0, 80),
    actorRole,
    action: `TECH_STATUS_${newStatus}`,
    targetType: "TECHNICIAN",
    targetId: techId,
    summary: `Set ${tech.displayName} to ${newStatus}. ${String(reason || "").trim()}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function deleteTechnicianAccount(tech, actorName, actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const techId = tech.techId || tech.id;
  const verRef = doc(db, "technicians", techId, "private", "verification");
  const batch = writeBatch(db);
  try {
    if ((await getDoc(verRef)).exists()) batch.delete(verRef);
  } catch {
    // Ignore
  }
  batch.delete(doc(db, "technicians", techId));
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Staff").slice(0, 80),
    actorRole,
    action: "TECH_DELETED",
    targetType: "TECHNICIAN",
    targetId: techId,
    summary: `Deleted technician ${tech.displayName} (${tech.approvalStatus})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function assignTechnicianToJob(job, tech, actorName, actorRole = "MANAGER", departments = []) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (actorRole === "MANAGER" && Array.isArray(departments) && departments.length > 0) {
    const actorEmail = auth.currentUser?.email || "";
    if (!doesManagerControlJobDepartment(actorEmail, false, job, departments)) {
      throw new Error("Restricted: This repair job belongs to a different department outside your management.");
    }
    const allowed = getDepartmentScopedTechnicians([tech], job, actorEmail, false, departments);
    if (allowed.length === 0) {
      throw new Error(`Restricted: ${tech.displayName || "Technician"} is not registered under your managed department.`);
    }
  }
  const techId = tech.techId || tech.id;
  const members = [...new Set([job.customerId, techId].filter(Boolean))];
  const nextStatus = ["OPEN", "PENDING"].includes(job.status) ? "ACCEPTED" : job.status;
  const roleLabel = actorRole === "MANAGER" ? "Manager" : "Administrator";

  const batch = writeBatch(db);
  const jobRef = doc(db, "repair_jobs", job.id);
  batch.update(jobRef, {
    technicianId: techId,
    technicianName: String(tech.displayName || "Technician").slice(0, 80),
    requestedTechnicianId: "",
    requestedTechnicianName: "",
    managerApprovalStatus: "APPROVED",
    assignedByManagerId: uid,
    status: nextStatus,
    memberUids: members,
    latestNotes: `Assigned to ${tech.displayName} by ${roleLabel} (${actorName}).`.slice(0, 1000),
    updatedAt: serverTimestamp()
  });
  const contactRef = doc(db, "repair_jobs", job.id, "private", "contact");
  try {
    if ((await getDoc(contactRef)).exists()) {
      batch.update(contactRef, { memberUids: members, updatedAt: serverTimestamp() });
    }
  } catch {
    // Ignore
  }
  batch.set(doc(collection(db, "notifications")), {
    recipientId: techId,
    title: `Job Assigned (${job.jobCode})`,
    body: `${roleLabel} assigned you to ${job.category} in ${job.cityArea}.`.slice(0, 400),
    type: "TECH_ASSIGNED",
    relatedJobId: job.id,
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "push_outbox")), {
    targetUid: techId,
    senderUid: uid,
    title: `New Job Assigned (${job.jobCode})`.slice(0, 120),
    body: `${roleLabel} assigned you to ${job.category} in ${job.cityArea}.`.slice(0, 400),
    eventType: "TECH_JOB_ASSIGNED",
    relatedId: job.id,
    status: "QUEUED",
    channel: "FCM",
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: job.customerId,
    title: `Technician Assigned (${job.jobCode})`,
    body: `${tech.displayName} has been assigned to your ${job.category} request.`.slice(0, 400),
    type: "JOB_ACCEPTED",
    relatedJobId: job.id,
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || roleLabel).slice(0, 80),
    actorRole,
    action: "TECHNICIAN_ASSIGNED",
    targetType: "JOB",
    targetId: job.id,
    summary: `Assigned ${job.jobCode} to ${tech.displayName}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function reviewTechnicianClaim(job, approve, managerName, actorRole = "MANAGER", departments = []) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const reqId = job.requestedTechnicianId;
  const reqName = job.requestedTechnicianName || "Technician";
  if (!reqId) throw new Error("No pending technician claim on this job.");
  const safeActorRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";

  let scopedDepts = Array.isArray(departments) ? departments : [];
  if (safeActorRole === "MANAGER" && approve && scopedDepts.length === 0) {
    try {
      scopedDepts = mapSnapshotList(await getDocs(collection(db, "departments")));
    } catch {
      scopedDepts = [];
    }
  }
  if (safeActorRole === "MANAGER" && approve && scopedDepts.length > 0) {
    const actorEmail = auth.currentUser?.email || "";
    if (!doesManagerControlJobDepartment(actorEmail, false, job, scopedDepts)) {
      throw new Error("Restricted: This repair job belongs to a different department outside your management.");
    }
  }

  const jobRef = doc(db, "repair_jobs", job.id);
  const batch = writeBatch(db);
  if (approve) {
    const members = [...new Set([job.customerId, reqId].filter(Boolean))];
    batch.update(jobRef, {
      status: "ACCEPTED",
      technicianId: reqId,
      technicianName: reqName.slice(0, 80),
      requestedTechnicianId: "",
      requestedTechnicianName: "",
      memberUids: members,
      managerApprovalStatus: "APPROVED",
      assignedByManagerId: uid,
      latestNotes: `Approved by ${managerName}: ${reqName} assigned.`.slice(0, 1000),
      updatedAt: serverTimestamp()
    });
    const contactRef = doc(db, "repair_jobs", job.id, "private", "contact");
    try {
      if ((await getDoc(contactRef)).exists()) {
        batch.update(contactRef, { memberUids: members, updatedAt: serverTimestamp() });
      }
    } catch {
      // Ignore
    }
    batch.set(doc(collection(db, "notifications")), {
      recipientId: reqId,
      title: `Job Approved (${job.jobCode})`,
      body: `${managerName} approved your acceptance of ${job.category} in ${job.cityArea}.`.slice(0, 400),
      type: "TECH_ASSIGNED",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
    batch.set(doc(collection(db, "push_outbox")), {
      targetUid: reqId,
      senderUid: uid,
      title: `Job Approved (${job.jobCode})`.slice(0, 120),
      body: `${managerName} approved your acceptance of ${job.category}.`.slice(0, 400),
      eventType: "TECH_JOB_ASSIGNED",
      relatedId: job.id,
      status: "QUEUED",
      channel: "FCM",
      createdAt: serverTimestamp()
    });
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.customerId,
      title: `Technician Confirmed (${job.jobCode})`,
      body: `${reqName} is approved and assigned to your repair request.`.slice(0, 400),
      type: "JOB_ACCEPTED",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  } else {
    batch.update(jobRef, {
      requestedTechnicianId: "",
      requestedTechnicianName: "",
      managerApprovalStatus: "REJECTED",
      latestNotes: `Claim by ${reqName} declined by ${managerName}; job stays OPEN.`.slice(0, 1000),
      updatedAt: serverTimestamp()
    });
    batch.set(doc(collection(db, "notifications")), {
      recipientId: reqId,
      title: `Job Claim Declined (${job.jobCode})`,
      body: `${managerName} kept ${job.jobCode} open for reassignment.`,
      type: "JOB_CLAIM_DECLINED",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(managerName || safeActorRole).slice(0, 80),
    actorRole: safeActorRole,
    action: approve ? "TECH_CLAIM_APPROVED" : "TECH_CLAIM_DECLINED",
    targetType: "JOB",
    targetId: job.id,
    summary: `${job.jobCode} claim by ${reqName} (${approve ? "Approved" : "Declined"})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function publishJobToOpen(job, managerName, departmentId = "", actorRole = "MANAGER", departments = []) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const safeActorRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";
  let resolvedDeptId = String(departmentId || job.departmentId || "").trim();
  if (!resolvedDeptId) {
    let deptList = Array.isArray(departments) ? departments : [];
    if (deptList.length === 0) {
      try {
        deptList = mapSnapshotList(await getDocs(collection(db, "departments")));
      } catch {
        deptList = [];
      }
    }
    const route = resolveDepartmentAndBranchForRepair({
      category: job?.category || "",
      cityArea: job?.cityArea || "",
      departments: deptList
    });
    if (route.departmentId) resolvedDeptId = route.departmentId;
  }

  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), {
    status: "OPEN",
    departmentId: resolvedDeptId.slice(0, 128),
    requestedTechnicianId: "",
    requestedTechnicianName: "",
    managerApprovalStatus: "NONE",
    latestNotes: `Reviewed by ${managerName} and opened for technician claims.`.slice(0, 1000),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: job.customerId,
    title: `Job Reviewed (${job.jobCode})`,
    body: `A Manager reviewed your ${job.category} request and opened it for technicians.`,
    type: "PROGRESS_UPDATE",
    relatedJobId: job.id,
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(managerName || safeActorRole).slice(0, 80),
    actorRole: safeActorRole,
    action: "JOB_OPENED_BY_MANAGER",
    targetType: "JOB",
    targetId: job.id,
    summary: `Opened ${job.jobCode} for technician board`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function updateJobInfoAndRemarks(
  job,
  { deviceModel, problemDescription, cityArea, preferredSchedule, scheduleStatus = "ON_SCHEDULE", scheduleRemarks = "", latestNotes = "", departmentId = "" },
  actorName,
  actorRole = "MANAGER",
  departments = []
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!String(deviceModel || "").trim()) throw new Error("Device model cannot be blank.");
  if (String(problemDescription || "").trim().length < 5) throw new Error("Description must be at least 5 characters.");
  if (String(cityArea || "").trim().length < 2) throw new Error("City / Area is required.");
  const safeActorRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";
  const safeScheduleStatus = ["ON_SCHEDULE", "RESCHEDULED", "DELAYED"].includes(scheduleStatus)
    ? scheduleStatus
    : "ON_SCHEDULE";
  let resolvedDeptId = String(departmentId || "").trim();
  if (!resolvedDeptId && Array.isArray(departments) && departments.length > 0) {
    const route = resolveDepartmentAndBranchForRepair({
      category: job.category || "",
      cityArea,
      departments
    });
    if (route.departmentId) resolvedDeptId = route.departmentId;
  }

  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), {
    deviceModel: String(deviceModel).trim().slice(0, 120),
    problemDescription: String(problemDescription).trim().slice(0, 1500),
    cityArea: String(cityArea).trim().slice(0, 120),
    preferredSchedule: String(preferredSchedule || job.preferredSchedule || "Flexible").trim().slice(0, 120),
    scheduleStatus: safeScheduleStatus,
    scheduleRemarks: String(scheduleRemarks || "").trim().slice(0, 500),
    departmentId: resolvedDeptId.slice(0, 128),
    latestNotes: String(latestNotes || `Updated by ${actorName}.`).trim().slice(0, 1000),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeActorRole).slice(0, 80),
    actorRole: safeActorRole,
    action: "JOB_EDITED_BY_MANAGER",
    targetType: "JOB",
    targetId: job.id,
    summary: `Edited ${job.jobCode} info/remarks`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

async function commitDeletesInChunks(refs) {
  for (let i = 0; i < refs.length; i += 350) {
    const batch = writeBatch(db);
    refs.slice(i, i + 350).forEach((r) => batch.delete(r));
    await batch.commit();
  }
}

export async function deleteRepairJob(job, actorName, actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const jobRef = doc(db, "repair_jobs", job.id);
  const refs = [];
  for (const sub of ["private", "quotations", "messages", "photos"]) {
    try {
      const snap = await getDocs(collection(db, "repair_jobs", job.id, sub));
      snap.docs.forEach((d) => refs.push(d.ref));
    } catch {
      // Ignore empty
    }
  }
  refs.push(jobRef);
  await commitDeletesInChunks(refs);
  await setDoc(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Staff").slice(0, 80),
    actorRole,
    action: "JOB_DELETED",
    targetType: "JOB",
    targetId: job.id,
    summary: `Deleted job order ${job.jobCode} (${job.category})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
}

export async function saveDepartment(
  deptId,
  { name, description, serviceCategories, serviceAreas = [], managerEmails, managerNames, maxManagers = 2, technicianIds = [], technicianNames = {}, maxTechnicians = 10, active = true },
  actorName,
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  assertAdminActor(actorRole, "create or update departments");
  const cleanName = String(name || "").trim();
  if (cleanName.length < 2 || cleanName.length > 80) throw new Error("Department name must be 2–80 characters.");
  const safeActorRole = "ADMIN";
  const safeMax = Math.min(20, Math.max(2, Math.trunc(Number(maxManagers) || 2)));
  const safeMaxTechs = Math.min(50, Math.max(1, Math.trunc(Number(maxTechnicians) || 10)));
  const cleanEmails = [...new Set((managerEmails || []).map((e) => String(e).trim().toLowerCase()).filter((e) => e.includes("@")))];
  if (cleanEmails.length > safeMax) throw new Error(`Assigned managers (${cleanEmails.length}) exceed Max Managers (${safeMax}).`);
  const cleanTechs = [...new Set((technicianIds || []).map((t) => String(t).trim()).filter(Boolean))];
  if (cleanTechs.length > safeMaxTechs) throw new Error(`Assigned technicians (${cleanTechs.length}) exceed Max Technicians (${safeMaxTechs}).`);
  const cleanAreas = [...new Set((serviceAreas || []).map((a) => String(a || "").trim().slice(0, 60)).filter(Boolean))].slice(0, 30);

  const docRef = deptId ? doc(db, "departments", deptId) : doc(collection(db, "departments"));
  const existing = await getDoc(docRef);
  const batch = writeBatch(db);
  const payload = {
    name: cleanName,
    description: String(description || "").trim().slice(0, 300),
    serviceCategories: (serviceCategories || []).slice(0, 25),
    serviceAreas: cleanAreas,
    managerEmails: cleanEmails,
    managerNames: managerNames || {},
    maxManagers: safeMax,
    technicianIds: cleanTechs,
    technicianNames: technicianNames || {},
    maxTechnicians: safeMaxTechs,
    active: Boolean(active),
    updatedBy: uid,
    updatedAt: serverTimestamp()
  };
  if (!existing.exists()) {
    payload.createdAt = serverTimestamp();
    batch.set(docRef, payload);
  } else {
    batch.update(docRef, payload);
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Staff").slice(0, 80),
    actorRole: safeActorRole,
    action: existing.exists() ? "DEPARTMENT_UPDATED" : "DEPARTMENT_CREATED",
    targetType: "DEPARTMENT",
    targetId: docRef.id,
    summary: `Department '${cleanName}' (${cleanEmails.length}/${safeMax} managers, ${cleanTechs.length}/${safeMaxTechs} techs)`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function deleteDepartment(dept, actorName, actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  assertAdminActor(actorRole, "delete departments");
  const batch = writeBatch(db);
  batch.delete(doc(db, "departments", dept.id));
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "DEPARTMENT_DELETED",
    targetType: "DEPARTMENT",
    targetId: dept.id,
    summary: `Deleted department '${dept.name}'`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function saveProduct(
  productId,
  { name, category, description, brandModel, priceCentavos, stockCount, unitLabel, imageBase64 = "", active = true },
  sellerName
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanName = String(name || "").trim();
  if (cleanName.length < 2 || cleanName.length > 120) throw new Error("Product name must be 2–120 characters.");
  if (Number(priceCentavos) <= 0) throw new Error("Price must be greater than ₱0.00.");
  if (Number(stockCount) < 0) throw new Error("Stock cannot be negative.");

  const docRef = productId ? doc(db, "products", productId) : doc(collection(db, "products"));
  const existing = await getDoc(docRef);
  if (!existing.exists()) {
    await setDoc(docRef, {
      name: cleanName,
      category: String(category || "Spare Parts").trim().slice(0, 80),
      description: String(description || "").trim().slice(0, 1000),
      brandModel: String(brandModel || "").trim().slice(0, 120),
      priceCentavos: Math.trunc(priceCentavos),
      stockCount: Math.trunc(stockCount),
      unitLabel: String(unitLabel || "piece").trim().slice(0, 40) || "piece",
      imageBase64: imageBase64 || "",
      active: Boolean(active),
      sellerId: uid,
      sellerName: String(sellerName || "WiFast Hub").trim().slice(0, 80),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    await updateDoc(docRef, {
      name: cleanName,
      category: String(category || "Spare Parts").trim().slice(0, 80),
      description: String(description || "").trim().slice(0, 1000),
      brandModel: String(brandModel || "").trim().slice(0, 120),
      priceCentavos: Math.trunc(priceCentavos),
      stockCount: Math.trunc(stockCount),
      unitLabel: String(unitLabel || "piece").trim().slice(0, 40) || "piece",
      imageBase64: imageBase64 || existing.data()?.imageBase64 || "",
      active: Boolean(active),
      updatedAt: serverTimestamp()
    });
  }
}

export async function deleteProduct(product) {
  await deleteDoc(doc(db, "products", product.id));
}

export async function updateProductOrderStatus(order, newStatus, notes = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  const updates = {
    status: newStatus,
    notes: String(notes || order.notes || "").trim().slice(0, 400),
    updatedAt: serverTimestamp()
  };
  if (["SHIPPED", "NEAR_LOCATION", "ARRIVED", "DELIVERED"].includes(newStatus)) {
    updates.deliveryStageUpdatedAt = serverTimestamp();
  }
  if (newStatus === "DELIVERED") {
    updates.deliveredAt = serverTimestamp();
    try {
      const affRef = doc(db, "affiliate_referrals", `order_${order.id}`);
      if ((await getDoc(affRef)).exists()) {
        batch.update(affRef, { status: "APPROVED", updatedAt: serverTimestamp() });
      }
      if (order.assignedTechnicianId) {
        const rewardKey = `deliv_${order.id}`;
        const techRef = doc(db, "technicians", order.assignedTechnicianId);
        const techSnap = await getDoc(techRef).catch(() => null);
        if (techSnap && techSnap.exists() && techSnap.data()?.lastRewardJobId !== rewardKey) {
          const td = techSnap.data() || {};
          const rew = computeTechRewardUpdate({
            currentPoints: td.rewardPoints || 0,
            existingBadges: td.rewardBadges || [],
            deltaPoints: TECH_REWARD_POINTS.DELIVERY_COMPLETED,
            isDeliveryCompletion: true,
            completedCount: td.completedJobsCount || 0
          });
          batch.update(techRef, {
            rewardPoints: rew.rewardPoints,
            rewardTier: rew.rewardTier,
            rewardBadges: rew.rewardBadges,
            lastRewardJobId: rewardKey,
            updatedAt: serverTimestamp()
          });
        }
      }
    } catch {
      // Non-fatal
    }
  }
  batch.update(doc(db, "product_orders", order.id), updates);

  if (newStatus === "CANCELLED" && order.status !== "CANCELLED") {
    const prodRef = doc(db, "products", order.productId);
    const prodSnap = await getDoc(prodRef);
    if (prodSnap.exists()) {
      const curStock = Math.max(0, Number(prodSnap.data()?.stockCount || 0));
      batch.update(prodRef, {
        stockCount: Math.min(100000, curStock + Number(order.quantity || 1)),
        updatedAt: serverTimestamp()
      });
    }
  }

  const title = `Order ${order.orderCode}: ${newStatus}`.slice(0, 120);
  const body = `${order.quantity}x ${order.productName} is now ${newStatus}.`.slice(0, 400);
  batch.set(doc(collection(db, "notifications")), {
    recipientId: order.customerId,
    title,
    body,
    type: ["SHIPPED", "NEAR_LOCATION", "ARRIVED"].includes(newStatus) ? "ORDER_DELIVERY_UPDATE" : "PRODUCT_ORDER",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  if (["SHIPPED", "NEAR_LOCATION", "ARRIVED"].includes(newStatus)) {
    batch.set(doc(collection(db, "push_outbox")), {
      targetUid: order.customerId,
      senderUid: uid,
      title,
      body,
      eventType: `ORDER_${newStatus}`,
      relatedId: order.id,
      status: "QUEUED",
      channel: "FCM",
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
}

export async function assignTechnicianToProductOrder(order, tech, actorName, actorRole = "MANAGER", departments = []) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (tech.approvalStatus !== "APPROVED") throw new Error("Only verified technicians can deliver orders.");
  const techId = tech.techId || tech.id;
  if (actorRole === "MANAGER" && Array.isArray(departments) && departments.length > 0) {
    const actorEmail = String(auth.currentUser?.email || "").trim().toLowerCase();
    const myDepts = departments.filter(
      (d) =>
        Array.isArray(d.managerEmails) &&
        d.managerEmails.some((e) => String(e || "").trim().toLowerCase() === actorEmail)
    );
    const anyMgrAssigned = departments.some((d) => Array.isArray(d.managerEmails) && d.managerEmails.length > 0);
    if (anyMgrAssigned && myDepts.length === 0) {
      throw new Error("Restricted: You are not assigned to manage any technician department.");
    }
    const allowedIds = new Set(myDepts.flatMap((d) => d.technicianIds || []).filter(Boolean));
    if (allowedIds.size > 0 && !allowedIds.has(techId)) {
      throw new Error(`Restricted: ${tech.displayName || "Courier"} is not assigned to your managed department.`);
    }
  }
  const nextStatus = order.status === "PENDING" ? "CONFIRMED" : order.status;
  const techTitle = `New Product Delivery (${order.orderCode})`.slice(0, 120);
  const techBody = `Deliver ${order.quantity}x ${order.productName} to ${order.customerName} (${order.cityArea}).`.slice(0, 400);

  const batch = writeBatch(db);
  batch.update(doc(db, "product_orders", order.id), {
    assignedTechnicianId: techId,
    assignedTechnicianName: String(tech.displayName || "Technician").slice(0, 80),
    assignedByManagerId: uid,
    status: nextStatus,
    deliveryNotes: `Assigned to ${tech.displayName} for delivery`.slice(0, 400),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: techId,
    title: techTitle,
    body: techBody,
    type: "DELIVERY_ASSIGNED",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "push_outbox")), {
    targetUid: techId,
    senderUid: uid,
    title: techTitle,
    body: techBody,
    eventType: "TECH_DELIVERY_ASSIGNED",
    relatedId: order.id,
    status: "QUEUED",
    channel: "FCM",
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: order.customerId,
    title: `Delivery Technician Assigned (${order.orderCode})`,
    body: `${tech.displayName} will deliver your ${order.productName}.`.slice(0, 400),
    type: "PRODUCT_ORDER",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Staff").slice(0, 80),
    actorRole,
    action: "DELIVERY_TECH_ASSIGNED",
    targetType: "PRODUCT_ORDER",
    targetId: order.id,
    summary: `Assigned ${tech.displayName} to deliver ${order.orderCode}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function saveManagerOperationalSettings(
  {
    facebookPageUrl,
    appInviteBaseUrl,
    productShareBaseUrl,
    deliveryBaseFeeCentavos,
    deliveryPerKmFeeCentavos,
    defaultLaborCentavos,
    defaultInstallationCentavos,
    affiliateFlatCommissionCentavos,
    notificationBeepEnabled,
    notificationBeepPreset,
    notificationBeepFreqHz,
    notificationBeepDurationMs,
    notificationBeepRepeat,
    notificationBeepVolume
  },
  managerName
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const safeFb = String(facebookPageUrl || "").trim().slice(0, 300) || "https://www.facebook.com/WiFastRepairHub";
  const safeAppUrl = normalizeBrowserUrl(appInviteBaseUrl, APP_INVITE_BASE_URL).slice(0, 300);
  const safeProdUrl = normalizeBrowserUrl(productShareBaseUrl, PRODUCT_SHARE_BASE_URL).slice(0, 300);
  const safeBaseDeliv = Math.min(1000000, Math.max(0, Math.trunc(deliveryBaseFeeCentavos || 0)));
  const safePerKm = Math.min(100000, Math.max(0, Math.trunc(deliveryPerKmFeeCentavos || 0)));
  const safeLabor = Math.min(10000000, Math.max(0, Math.trunc(defaultLaborCentavos ?? 70000)));
  const safeInstallation = Math.min(10000000, Math.max(0, Math.trunc(defaultInstallationCentavos ?? 150000)));
  const safeFlat = Math.min(1000000, Math.max(0, Math.trunc(affiliateFlatCommissionCentavos || 5000)));
  const beep = normalizeBeepConfig({
    notificationBeepEnabled,
    notificationBeepPreset,
    notificationBeepFreqHz,
    notificationBeepDurationMs,
    notificationBeepRepeat: 1,
    notificationBeepVolume
  });

  const cfgRef = doc(db, "platform_settings", "config");
  const existing = await getDoc(cfgRef);
  const batch = writeBatch(db);
  if (!existing.exists()) {
    batch.set(cfgRef, {
      commissionRatePercent: 10,
      paymentMethods: ["Cash", "GCash", "Bank Transfer"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast Network Philippines",
      gcashMerchantNumber: "",
      facebookPageUrl: safeFb,
      appInviteBaseUrl: safeAppUrl,
      productShareBaseUrl: safeProdUrl,
      deliveryBaseFeeCentavos: safeBaseDeliv,
      deliveryPerKmFeeCentavos: safePerKm,
      defaultLaborCentavos: safeLabor,
      defaultInstallationCentavos: safeInstallation,
      affiliateFlatCommissionCentavos: safeFlat,
      affiliateRepairPercent: 5,
      affiliateProductPercent: 5,
      affiliateAppBonusCentavos: safeFlat,
      notificationBeepEnabled: beep.enabled,
      notificationBeepPreset: beep.preset,
      notificationBeepFreqHz: beep.freqHz,
      notificationBeepDurationMs: beep.durationMs,
      notificationBeepRepeat: beep.repeat,
      notificationBeepVolume: beep.volume,
      updatedBy: uid,
      updatedAt: serverTimestamp()
    });
  } else {
    batch.update(cfgRef, {
      facebookPageUrl: safeFb,
      appInviteBaseUrl: safeAppUrl,
      productShareBaseUrl: safeProdUrl,
      deliveryBaseFeeCentavos: safeBaseDeliv,
      deliveryPerKmFeeCentavos: safePerKm,
      defaultLaborCentavos: safeLabor,
      defaultInstallationCentavos: safeInstallation,
      affiliateFlatCommissionCentavos: safeFlat,
      affiliateAppBonusCentavos: safeFlat,
      notificationBeepEnabled: beep.enabled,
      notificationBeepPreset: beep.preset,
      notificationBeepFreqHz: beep.freqHz,
      notificationBeepDurationMs: beep.durationMs,
      notificationBeepRepeat: beep.repeat,
      notificationBeepVolume: beep.volume,
      updatedBy: uid,
      updatedAt: serverTimestamp()
    });
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(managerName || "Manager").slice(0, 80),
    actorRole: "MANAGER",
    action: "MANAGER_SETTINGS_UPDATED",
    targetType: "SETTINGS",
    targetId: "config",
    summary: `Updated links, fees & beep preset=${beep.preset} (${beep.freqHz}Hz)`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function updateManagerProfileSelf(email, { phone, photoBase64 = "" }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const managerId = normalizeEmailId(email);
  const updates = {
    uid,
    phone: String(phone || "").trim().slice(0, 30),
    updatedAt: serverTimestamp()
  };
  if (photoBase64) updates.photoBase64 = photoBase64;
  await updateDoc(doc(db, "managers", managerId), updates);
}

export async function processAffiliatePayout(request, newStatus, { reference = "", notes = "" }, actorName, actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  batch.update(doc(db, "affiliate_payout_requests", request.id), {
    status: newStatus,
    payoutReference: String(reference || "").trim().slice(0, 80),
    managerNotes: String(notes || "").trim().slice(0, 400),
    processedBy: uid,
    updatedAt: serverTimestamp()
  });
  if (newStatus === "PAID") {
    (request.referralIds || []).forEach((refId) => {
      batch.update(doc(db, "affiliate_referrals", refId), {
        status: "PAID",
        updatedAt: serverTimestamp()
      });
    });
  }
  const title = `Affiliate Payout ${newStatus}`.slice(0, 120);
  const body = `Your payout request of ₱${(Number(request.amountCentavos || 0) / 100).toFixed(2)} is now ${newStatus}.${reference ? ` Ref: ${reference}` : ""}`.slice(0, 400);
  batch.set(doc(collection(db, "notifications")), {
    recipientId: request.affiliateUid,
    title,
    body,
    type: "AFFILIATE_PAYOUT",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "push_outbox")), {
    targetUid: request.affiliateUid,
    senderUid: uid,
    title,
    body,
    eventType: `AFFILIATE_PAYOUT_${newStatus}`,
    relatedId: request.id,
    status: "QUEUED",
    channel: "FCM",
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Manager").slice(0, 80),
    actorRole,
    action: `AFFILIATE_PAYOUT_${newStatus}`,
    targetType: "AFFILIATE_PAYOUT",
    targetId: request.id,
    summary: `${request.affiliateCode} -> ${newStatus}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function updateAffiliateReferralStatus(referral, newStatus, actorName, actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  batch.update(doc(db, "affiliate_referrals", referral.id), {
    status: newStatus,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: referral.referrerUid,
    title: `Affiliate Commission ${newStatus}`,
    body: `Referral (${referral.relatedCode}) commission updated to ${newStatus}.`.slice(0, 400),
    type: "AFFILIATE_REFERRAL",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Staff").slice(0, 80),
    actorRole,
    action: `AFFILIATE_REF_${newStatus}`,
    targetType: "AFFILIATE_REFERRAL",
    targetId: referral.id,
    summary: `${referral.referrerCode} -> ${newStatus}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

// --- ADMIN EXCLUSIVE ACTIONS ---
export async function adminOverrideJobStatus(job, newStatus, notes, adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), {
    status: newStatus,
    latestNotes: String(notes || `Admin set status to ${newStatus}.`).trim().slice(0, 1000),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "STATUS_CHANGED",
    targetType: "JOB",
    targetId: job.id,
    summary: `${job.jobCode} -> ${newStatus}: ${String(notes || "").trim()}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminApproveJobRequest(job, adminName, notes = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const status = String(job?.status || "").toUpperCase();
  if (["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED", "CANCELLED"].includes(status)) {
    throw new Error(`Cannot approve a job that is already ${status}.`);
  }
  const safeAdminName = String(adminName || "Admin").trim().slice(0, 80) || "Admin";
  const promotedClaim = Boolean(job.requestedTechnicianId && !job.technicianId);
  const effectiveTechId = job.technicianId || job.requestedTechnicianId || "";
  const effectiveTechName = job.technicianName || (promotedClaim ? job.requestedTechnicianName || "Technician" : "");
  const members = [...new Set([job.customerId, effectiveTechId].filter(Boolean))].slice(0, 2);
  const approvalNote = String(notes || "").trim() || (
    promotedClaim
      ? `Approved by Admin (${safeAdminName}): request approved and ${effectiveTechName} assigned.`
      : `Approved by Admin (${safeAdminName}).`
  );

  const batch = writeBatch(db);
  const jobRef = doc(db, "repair_jobs", job.id);
  const jobUpdates = {
    status: "APPROVED",
    managerApprovalStatus: "APPROVED",
    assignedByManagerId: uid,
    latestNotes: approvalNote.slice(0, 1000),
    updatedAt: serverTimestamp()
  };
  if (promotedClaim) {
    jobUpdates.technicianId = effectiveTechId;
    jobUpdates.technicianName = String(effectiveTechName || "Technician").slice(0, 80);
    jobUpdates.requestedTechnicianId = "";
    jobUpdates.requestedTechnicianName = "";
    jobUpdates.memberUids = members;
  }
  batch.update(jobRef, jobUpdates);

  if (promotedClaim) {
    const contactRef = doc(db, "repair_jobs", job.id, "private", "contact");
    try {
      if ((await getDoc(contactRef)).exists()) {
        batch.update(contactRef, { memberUids: members, updatedAt: serverTimestamp() });
      }
    } catch {
      // Ignore missing private contact
    }
  }

  try {
    const quoteSnap = await getDocs(
      query(collection(db, "repair_jobs", job.id, "quotations"), where("approvalStatus", "==", "PENDING"))
    );
    quoteSnap.docs.forEach((qd) => {
      batch.update(qd.ref, {
        approvalStatus: "APPROVED",
        rejectionReason: "",
        updatedAt: serverTimestamp()
      });
    });
  } catch {
    // Non-fatal if quotation lookup is unavailable
  }

  if (job.customerId) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.customerId,
      title: `Job Request Approved (${job.jobCode})`.slice(0, 120),
      body: `Administrator ${safeAdminName} approved your ${job.category} request.`.slice(0, 400),
      type: "JOB_APPROVED",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }

  if (effectiveTechId) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: effectiveTechId,
      title: `Job Approved (${job.jobCode})`.slice(0, 120),
      body: `Administrator ${safeAdminName} approved job ${job.jobCode} (${job.category} in ${job.cityArea}).`.slice(0, 400),
      type: promotedClaim ? "TECH_ASSIGNED" : "JOB_APPROVED",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
    if (promotedClaim) {
      batch.set(doc(collection(db, "push_outbox")), {
        targetUid: effectiveTechId,
        senderUid: uid,
        title: `Job Approved (${job.jobCode})`.slice(0, 120),
        body: `Administrator ${safeAdminName} approved your claim on ${job.category} in ${job.cityArea}.`.slice(0, 400),
        eventType: "TECH_JOB_ASSIGNED",
        relatedId: job.id,
        status: "QUEUED",
        channel: "FCM",
        createdAt: serverTimestamp()
      });
    }
  }

  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: safeAdminName,
    actorRole: "ADMIN",
    action: "ADMIN_JOB_APPROVED",
    targetType: "JOB",
    targetId: job.id,
    summary: `Admin approved ${job.jobCode} (${status} -> APPROVED)`.slice(0, 500),
    createdAt: serverTimestamp()
  });

  await batch.commit();
}

export async function adminVerifyPayment(payment, verify, notes, actorName, actorRole = "ADMIN") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const safeActorRole = actorRole === "MANAGER" ? "MANAGER" : "ADMIN";
  const batch = writeBatch(db);
  batch.update(doc(db, "payments", payment.id), {
    verificationStatus: verify ? "VERIFIED" : "REJECTED",
    verifiedBy: uid,
    notes: String(notes || payment.notes || "").trim().slice(0, 400),
    updatedAt: serverTimestamp()
  });
  if (verify) {
    batch.update(doc(db, "repair_jobs", payment.jobId), {
      paymentStatus: "VERIFIED",
      updatedAt: serverTimestamp()
    });
    const ledgerRef = doc(db, "commission_ledger", payment.jobId);
    if ((await getDoc(ledgerRef)).exists()) {
      batch.update(ledgerRef, { settlementStatus: "SETTLED", updatedAt: serverTimestamp() });
    }
  }
  batch.set(doc(collection(db, "notifications")), {
    recipientId: payment.customerId,
    title: verify ? `Payment Verified (${payment.jobCode})` : `Payment Rejected (${payment.jobCode})`,
    body: verify ? `Your ${payment.method} payment was verified.` : `Payment rejected: ${String(notes || "").trim()}`,
    type: "PAYMENT_UPDATE",
    relatedJobId: payment.jobId,
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeActorRole).slice(0, 80),
    actorRole: safeActorRole,
    action: verify ? "PAYMENT_VERIFIED" : "PAYMENT_REJECTED",
    targetType: "PAYMENT",
    targetId: payment.id,
    summary: `${payment.jobCode} ${payment.method} (${payment.referenceNumber})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminProcessTechPayout(payout, newStatus, { reference = "", adminNotes = "" }, adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  batch.update(doc(db, "payout_requests", payout.id), {
    status: newStatus,
    payoutReference: String(reference || "").trim().slice(0, 80),
    adminNotes: String(adminNotes || "").trim().slice(0, 400),
    updatedAt: serverTimestamp()
  });
  if (newStatus === "PAID") {
    (payout.ledgerJobIds || []).forEach((jId) => {
      batch.update(doc(db, "commission_ledger", jId), {
        settlementStatus: "PAID_OUT",
        payoutRequestId: payout.id,
        updatedAt: serverTimestamp()
      });
    });
  }
  batch.set(doc(collection(db, "notifications")), {
    recipientId: payout.technicianId,
    title: `Payout ${newStatus}`,
    body: `Payout (${payout.method}) updated to ${newStatus}. Ref: ${reference || "N/A"}`.slice(0, 400),
    type: "PAYOUT_UPDATE",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: `PAYOUT_${newStatus}`,
    targetType: "PAYOUT",
    targetId: payout.id,
    summary: `${payout.technicianName} -> ${newStatus} Ref: ${reference}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminResolveDispute(dispute, newStatus, resolutionNotes, adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  batch.update(doc(db, "disputes", dispute.id), {
    status: newStatus,
    resolutionNotes: String(resolutionNotes || "").trim().slice(0, 1000),
    resolvedBy: uid,
    updatedAt: serverTimestamp()
  });
  if (["RESOLVED", "CLOSED"].includes(newStatus)) {
    batch.update(doc(db, "repair_jobs", dispute.jobId), {
      status: "CLOSED",
      latestNotes: `Dispute resolved by admin: ${String(resolutionNotes || "").trim()}`.slice(0, 1000),
      updatedAt: serverTimestamp()
    });
  }
  [dispute.customerId, dispute.technicianId].filter(Boolean).forEach((tUid) => {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: tUid,
      title: `Dispute Update (${dispute.jobCode})`,
      body: `${newStatus}: ${String(resolutionNotes || "").trim()}`.slice(0, 400),
      type: "DISPUTE_UPDATE",
      relatedJobId: dispute.jobId,
      read: false,
      createdAt: serverTimestamp()
    });
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "DISPUTE_RESOLVED",
    targetType: "DISPUTE",
    targetId: dispute.id,
    summary: `${dispute.jobCode} -> ${newStatus}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminSavePlatformSettings(
  {
    commissionRatePercent,
    paymentMethods,
    requireCustomerQuotationApproval,
    gcashMerchantName,
    gcashMerchantNumber,
    facebookPageUrl,
    appInviteBaseUrl,
    productShareBaseUrl,
    deliveryBaseFeeCentavos,
    deliveryPerKmFeeCentavos,
    defaultLaborCentavos,
    defaultInstallationCentavos,
    affiliateFlatCommissionCentavos,
    notificationBeepEnabled,
    notificationBeepPreset,
    notificationBeepFreqHz,
    notificationBeepDurationMs,
    notificationBeepRepeat,
    notificationBeepVolume,
    adsenseEnabled,
    adsenseClientId,
    adsenseSlotId
  },
  adminName
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const safeRate = Math.min(50, Math.max(0, Math.trunc(Number(commissionRatePercent) ?? 20)));
  const cleanMethods = (paymentMethods || ["Cash", "GCash", "Bank Transfer"]).map((s) => String(s).trim()).filter(Boolean).slice(0, 10);
  if (cleanMethods.length === 0) throw new Error("Provide at least one payment method.");
  const beep = normalizeBeepConfig({
    notificationBeepEnabled,
    notificationBeepPreset,
    notificationBeepFreqHz,
    notificationBeepDurationMs,
    notificationBeepRepeat: 1,
    notificationBeepVolume
  });

  const cfgRef = doc(db, "platform_settings", "config");
  const existingSnap = await getDoc(cfgRef);
  const existingData = existingSnap.exists() ? existingSnap.data() : {};
  const finalAdSenseEnabled =
    adsenseEnabled !== undefined ? Boolean(adsenseEnabled) : Boolean(existingData.adsenseEnabled);
  const rawClientInput =
    adsenseClientId !== undefined ? String(adsenseClientId || "").trim() : String(existingData.adsenseClientId || "").trim();
  const normalizedClient = rawClientInput ? normalizeAdSenseClientId(rawClientInput) : "";
  if (rawClientInput && !normalizedClient) {
    throw new Error("AdSense Publisher Client ID must look like ca-pub-1234567890123456.");
  }
  const rawSlotInput =
    adsenseSlotId !== undefined ? String(adsenseSlotId || "").trim() : String(existingData.adsenseSlotId || "").trim();
  const normalizedSlot = rawSlotInput ? normalizeAdSenseSlotId(rawSlotInput) : "";

  const batch = writeBatch(db);
  batch.set(cfgRef, {
    commissionRatePercent: safeRate,
    paymentMethods: cleanMethods,
    requireCustomerQuotationApproval: Boolean(requireCustomerQuotationApproval),
    gcashMerchantName: String(gcashMerchantName || "WiFast Network Philippines").trim().slice(0, 100),
    gcashMerchantNumber: String(gcashMerchantNumber || "").trim().slice(0, 40),
    facebookPageUrl: String(facebookPageUrl || "").trim().slice(0, 300) || "https://www.facebook.com/WiFastRepairHub",
    appInviteBaseUrl: normalizeBrowserUrl(appInviteBaseUrl, APP_INVITE_BASE_URL).slice(0, 300),
    productShareBaseUrl: normalizeBrowserUrl(productShareBaseUrl, PRODUCT_SHARE_BASE_URL).slice(0, 300),
    deliveryBaseFeeCentavos: Math.min(1000000, Math.max(0, Math.trunc(deliveryBaseFeeCentavos || 0))),
    deliveryPerKmFeeCentavos: Math.min(100000, Math.max(0, Math.trunc(deliveryPerKmFeeCentavos || 0))),
    defaultLaborCentavos: Math.min(10000000, Math.max(0, Math.trunc(defaultLaborCentavos ?? 70000))),
    defaultInstallationCentavos: Math.min(10000000, Math.max(0, Math.trunc(defaultInstallationCentavos ?? 150000))),
    affiliateFlatCommissionCentavos: Math.min(1000000, Math.max(0, Math.trunc(affiliateFlatCommissionCentavos || 5000))),
    affiliateRepairPercent: 5,
    affiliateProductPercent: 5,
    affiliateAppBonusCentavos: Math.min(1000000, Math.max(0, Math.trunc(affiliateFlatCommissionCentavos || 5000))),
    notificationBeepEnabled: beep.enabled,
    notificationBeepPreset: beep.preset,
    notificationBeepFreqHz: beep.freqHz,
    notificationBeepDurationMs: beep.durationMs,
    notificationBeepRepeat: 1,
    notificationBeepVolume: beep.volume,
    adsenseEnabled: finalAdSenseEnabled,
    adsenseClientId: normalizedClient.slice(0, 64),
    adsenseSlotId: normalizedSlot.slice(0, 64),
    updatedBy: uid,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "COMMISSION_RATE_CHANGED",
    targetType: "SETTINGS",
    targetId: "config",
    summary: `Platform settings saved: commission=${safeRate}%, adsense=${finalAdSenseEnabled ? "ON" : "REMOVED"}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminSaveAdSenseConfig(
  { adsenseEnabled, adsenseClientId = "", adsenseSlotId = "" },
  adminName = "Admin"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const rawClient = String(adsenseClientId || "").trim();
  const normalizedClient = rawClient ? normalizeAdSenseClientId(rawClient) : "";
  if (rawClient && !normalizedClient) {
    throw new Error("AdSense Publisher Client ID must look like ca-pub-1234567890123456.");
  }
  const rawSlot = String(adsenseSlotId || "").trim();
  const normalizedSlot = rawSlot ? normalizeAdSenseSlotId(rawSlot) : "";

  const cfgRef = doc(db, "platform_settings", "config");
  const snap = await getDoc(cfgRef);
  const existing = snap.exists() ? snap.data() : {};
  const batch = writeBatch(db);
  if (!snap.exists()) {
    batch.set(cfgRef, {
      commissionRatePercent: 20,
      paymentMethods: ["Cash", "GCash", "Bank Transfer"],
      requireCustomerQuotationApproval: true,
      gcashMerchantName: "WiFast Network Philippines",
      gcashMerchantNumber: "",
      facebookPageUrl: "https://www.facebook.com/WiFastRepairHub",
      appInviteBaseUrl: APP_INVITE_BASE_URL,
      productShareBaseUrl: PRODUCT_SHARE_BASE_URL,
      adsenseEnabled: Boolean(adsenseEnabled),
      adsenseClientId: normalizedClient.slice(0, 64),
      adsenseSlotId: normalizedSlot.slice(0, 64),
      updatedBy: uid,
      updatedAt: serverTimestamp()
    });
  } else {
    batch.update(cfgRef, {
      adsenseEnabled: Boolean(adsenseEnabled),
      adsenseClientId: (normalizedClient || String(existing.adsenseClientId || "")).slice(0, 64),
      adsenseSlotId: (adsenseSlotId !== undefined ? normalizedSlot : String(existing.adsenseSlotId || "")).slice(0, 64),
      updatedBy: uid,
      updatedAt: serverTimestamp()
    });
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: Boolean(adsenseEnabled) ? "ADSENSE_RETURNED" : "ADSENSE_REMOVED",
    targetType: "SETTINGS",
    targetId: "config",
    summary: Boolean(adsenseEnabled)
      ? `Google AdSense returned/enabled (${normalizedClient || existing.adsenseClientId || "no client ID"})`.slice(0, 500)
      : "Google AdSense removed from website by Admin".slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminSendAnnouncement(
  { title, message, targetRoles = ["CUSTOMER", "TECHNICIAN", "MANAGER"] },
  adminName = "Admin"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanTitle = String(title || "").trim().slice(0, 120);
  const cleanMsg = String(message || "").trim().slice(0, 600);
  if (cleanTitle.length < 2) throw new Error("Announcement title must be at least 2 characters.");
  if (cleanMsg.length < 2) throw new Error("Announcement message must be at least 2 characters.");
  const allowedTargets = new Set(["CUSTOMER", "TECHNICIAN", "MANAGER", "ADMIN", "ALL"]);
  const cleanTargets = (Array.isArray(targetRoles) ? targetRoles : [])
    .map((r) => String(r || "").trim().toUpperCase())
    .filter((r) => allowedTargets.has(r));
  const finalTargets = cleanTargets.length > 0 ? cleanTargets : ["CUSTOMER", "TECHNICIAN", "MANAGER"];

  const annRef = doc(collection(db, "announcements"));
  const batch = writeBatch(db);
  batch.set(annRef, {
    title: cleanTitle,
    message: cleanMsg,
    targetRoles: finalTargets,
    senderId: uid,
    senderName: String(adminName || "Admin").trim().slice(0, 80) || "Admin",
    active: true,
    createdAtMillis: Date.now(),
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "ANNOUNCEMENT_BROADCAST",
    targetType: "ANNOUNCEMENT",
    targetId: annRef.id,
    summary: `Announcement broadcast: ${cleanTitle} (${finalTargets.join(", ")})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
  return annRef.id;
}

export async function adminDeleteAnnouncement(announcementId) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!announcementId) return;
  await deleteDoc(doc(db, "announcements", announcementId));
}

export async function adminResetEarnings(adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const [ledgerSnap, payoutSnap, paySnap] = await Promise.all([
    getDocs(collection(db, "commission_ledger")),
    getDocs(collection(db, "payout_requests")),
    getDocs(collection(db, "payments"))
  ]);
  const refs = [
    ...ledgerSnap.docs.map((d) => d.ref),
    ...payoutSnap.docs.map((d) => d.ref),
    ...paySnap.docs.map((d) => d.ref)
  ];
  await commitDeletesInChunks(refs);
  await setDoc(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "EARNINGS_RESET",
    targetType: "SETTINGS",
    targetId: "earnings_reset",
    summary: `Reset ${ledgerSnap.size} ledger entries, ${payoutSnap.size} payouts, ${paySnap.size} payments.`.slice(0, 500),
    createdAt: serverTimestamp()
  });
}

export async function adminResetHistory(adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const historySet = new Set(["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED", "CANCELLED"]);
  const jobDocs = (await getDocs(collection(db, "repair_jobs"))).docs.filter((d) =>
    historySet.has(d.data()?.status)
  );
  const refs = [];
  for (const jobDoc of jobDocs) {
    for (const sub of ["private", "quotations", "messages", "photos"]) {
      try {
        const subDocs = await getDocs(collection(db, "repair_jobs", jobDoc.id, sub));
        subDocs.docs.forEach((d) => refs.push(d.ref));
      } catch {
        // Ignore
      }
    }
    refs.push(jobDoc.ref);
  }
  await commitDeletesInChunks(refs);
  await setDoc(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "HISTORY_RESET",
    targetType: "JOB",
    targetId: "history_reset",
    summary: `Reset ${jobDocs.length} historical repair jobs.`.slice(0, 500),
    createdAt: serverTimestamp()
  });
}

export async function adminSaveManager(
  { email, displayName, phone = "", notes = "", status = "ACTIVE", managerType = "OPERATIONS" },
  adminName
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanEmail = String(email || "").trim().toLowerCase();
  if (!cleanEmail.includes("@")) throw new Error("Enter a valid Google email.");
  if (!String(displayName || "").trim()) throw new Error("Manager name is required.");
  const safeType = String(managerType || "OPERATIONS").trim().toUpperCase() === "PISOWIFI_PARTNER"
    ? "PISOWIFI_PARTNER"
    : "OPERATIONS";
  const managerId = normalizeEmailId(cleanEmail);
  const docRef = doc(db, "managers", managerId);
  const existing = await getDoc(docRef);
  const batch = writeBatch(db);
  if (!existing.exists()) {
    batch.set(docRef, {
      email: cleanEmail,
      displayName: String(displayName).trim().slice(0, 80),
      phone: String(phone || "").trim().slice(0, 30),
      notes: String(notes || "").trim().slice(0, 200),
      managerType: safeType,
      status,
      createdBy: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    batch.update(docRef, {
      email: cleanEmail,
      displayName: String(displayName).trim().slice(0, 80),
      phone: String(phone || "").trim().slice(0, 30),
      notes: String(notes || "").trim().slice(0, 200),
      managerType: safeType,
      status,
      updatedAt: serverTimestamp()
    });
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: existing.exists() ? "MANAGER_UPDATED" : "MANAGER_CREATED",
    targetType: "MANAGER",
    targetId: managerId,
    summary: `Manager ${cleanEmail} (${safeType}) set to ${status}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminDeleteManager(manager, adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const managerId = manager.id || normalizeEmailId(manager.email);
  const batch = writeBatch(db);
  batch.delete(doc(db, "managers", managerId));
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "MANAGER_DELETED",
    targetType: "MANAGER",
    targetId: managerId,
    summary: `Removed manager ${manager.email}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminSaveCoAdmin({ email, displayName, notes = "", status = "ACTIVE" }, adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanEmail = String(email || "").trim().toLowerCase();
  if (!cleanEmail.includes("@")) throw new Error("Enter a valid Google email.");
  if (cleanEmail === PRIMARY_ADMIN_EMAIL.toLowerCase()) {
    throw new Error(`${PRIMARY_ADMIN_EMAIL} is already the Primary Administrator.`);
  }
  if (!String(displayName || "").trim()) throw new Error("Co-Admin name is required.");
  const coId = normalizeEmailId(cleanEmail);
  const docRef = doc(db, "co_admins", coId);
  const existing = await getDoc(docRef);
  const batch = writeBatch(db);
  if (!existing.exists()) {
    batch.set(docRef, {
      email: cleanEmail,
      displayName: String(displayName).trim().slice(0, 80),
      notes: String(notes || "").trim().slice(0, 200),
      status,
      createdBy: uid,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    batch.update(docRef, {
      email: cleanEmail,
      displayName: String(displayName).trim().slice(0, 80),
      notes: String(notes || "").trim().slice(0, 200),
      status,
      updatedAt: serverTimestamp()
    });
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Primary Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: existing.exists() ? "COADMIN_UPDATED" : "COADMIN_CREATED",
    targetType: "CO_ADMIN",
    targetId: coId,
    summary: `Co-Admin ${cleanEmail} set to ${status}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminDeleteCoAdmin(coAdmin, adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const coId = coAdmin.id || normalizeEmailId(coAdmin.email);
  const batch = writeBatch(db);
  batch.delete(doc(db, "co_admins", coId));
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Primary Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "COADMIN_DELETED",
    targetType: "CO_ADMIN",
    targetId: coId,
    summary: `Removed Co-Admin ${coAdmin.email}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminSaveRepairCategory(categoryId, { name, description = "", serviceType = "REPAIR_CATEGORY", active = true, sortOrder = 10 }, adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanName = String(name || "").trim();
  if (cleanName.length < 2 || cleanName.length > 80) throw new Error("Category name must be 2–80 characters.");
  const docRef = categoryId ? doc(db, "repair_categories", categoryId) : doc(collection(db, "repair_categories"));
  const existing = await getDoc(docRef);
  const batch = writeBatch(db);
  const payload = {
    name: cleanName,
    description: String(description || "").trim().slice(0, 300),
    serviceType,
    active: Boolean(active),
    sortOrder: Math.min(1000, Math.max(0, Math.trunc(Number(sortOrder) || 0))),
    updatedBy: uid,
    updatedAt: serverTimestamp()
  };
  if (!existing.exists()) {
    payload.createdAt = serverTimestamp();
    batch.set(docRef, payload);
  } else {
    batch.update(docRef, payload);
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: existing.exists() ? "CATEGORY_UPDATED" : "CATEGORY_CREATED",
    targetType: "CATEGORY",
    targetId: docRef.id,
    summary: `${serviceType}: ${cleanName}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function adminDeleteRepairCategory(category, adminName) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  batch.delete(doc(db, "repair_categories", category.id));
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(adminName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "CATEGORY_DELETED",
    targetType: "CATEGORY",
    targetId: category.id,
    summary: `Deleted ${category.name}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function updateJobScheduleAndRemarks(
  job,
  {
    scheduleStatus = "ON_SCHEDULE",
    preferredSchedule = "",
    scheduleRemarks = "",
    preferredDateMillis = 0,
    rescheduledByCustomer = false
  },
  actorName,
  actorRole = "TECHNICIAN"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const safeStatus = ["ON_SCHEDULE", "RESCHEDULED", "DELAYED"].includes(scheduleStatus)
    ? scheduleStatus
    : "ON_SCHEDULE";
  const cleanSched = String(preferredSchedule || job.preferredSchedule || "").trim().slice(0, 120);
  const cleanRemarks = String(scheduleRemarks || "").trim().slice(0, 500);
  const returnToOpen = shouldReturnJobToOpenOnScheduleChange(
    actorRole,
    safeStatus,
    rescheduledByCustomer
  );
  if (returnToOpen && !cleanRemarks) {
    throw new Error(`Please enter remarks explaining why the job order is ${safeStatus.toLowerCase()}.`);
  }
  const summaryNote = `[${safeStatus.replace(/_/g, " ")}] ${rescheduledByCustomer ? "Rescheduled by customer • " : ""}${cleanSched || "Flexible"}${cleanRemarks ? ` — Remarks: ${cleanRemarks}` : ""}${returnToOpen ? " • Returned to Open Jobs Board" : ""}`.slice(0, 1000);

  const updates = {
    scheduleStatus: safeStatus,
    preferredSchedule: cleanSched,
    scheduleRemarks: cleanRemarks,
    rescheduledByCustomer: Boolean(rescheduledByCustomer),
    latestNotes: summaryNote,
    updatedAt: serverTimestamp()
  };
  if (Number(preferredDateMillis) > 0) {
    updates.preferredDateMillis = Number(preferredDateMillis);
  }
  if (returnToOpen) {
    updates.status = "OPEN";
    updates.technicianId = "";
    updates.technicianName = "";
    updates.requestedTechnicianId = "";
    updates.requestedTechnicianName = "";
    updates.managerApprovalStatus = "NONE";
    updates.fieldTrackingStatus = "NONE";
    updates.fieldTrackingNote = "";
    if (job.customerId) {
      updates.memberUids = [job.customerId];
    }
  }

  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), updates);
  if (returnToOpen && job.customerId) {
    batch.update(doc(db, "repair_jobs", job.id, "private", "contact"), {
      memberUids: [job.customerId],
      updatedAt: serverTimestamp()
    });
  }
  if (job.customerId && job.customerId !== uid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.customerId,
      title: (returnToOpen
        ? `${safeStatus.replace(/_/g, " ")} — Returned to Open Jobs (${job.jobCode})`
        : `Schedule Update: ${safeStatus.replace(/_/g, " ")} (${job.jobCode})`
      ).slice(0, 120),
      body: summaryNote.slice(0, 400),
      type: returnToOpen ? "NEW_JOB_OPEN" : "PROGRESS_UPDATE",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }
  if (returnToOpen && job.assignedByManagerId && job.assignedByManagerId !== uid && job.assignedByManagerId !== job.customerId) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.assignedByManagerId,
      title: `${job.jobCode} returned to Open Jobs`.slice(0, 120),
      body: summaryNote.slice(0, 400),
      type: "NEW_JOB_OPEN",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }
  if (!returnToOpen && job.technicianId && job.technicianId !== uid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.technicianId,
      title: `Dispatch Schedule Update (${job.jobCode})`.slice(0, 120),
      body: (cleanRemarks || `${actorName || actorRole} set schedule to ${safeStatus}.`).slice(0, 400),
      type: "PROGRESS_UPDATE",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
  return { returnedToOpen: returnToOpen };
}

export async function managerMarkJobCompleted(job, actorName, actorRole = "MANAGER", notes = "") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanNotes = String(notes || `${actorRole === "ADMIN" ? "Admin" : "Manager"} marked job ${job.jobCode} completed.`)
    .trim()
    .slice(0, 1000);

  const ledgerRef = doc(db, "commission_ledger", job.id);
  const affRef = doc(db, "affiliate_referrals", `repair_${job.id}`);
  const techRef = job.technicianId ? doc(db, "technicians", job.technicianId) : null;
  const [ledgerSnap, affSnap, techSnap] = await Promise.all([
    Number(job.quotedTotalCentavos || 0) > 0 && job.technicianId ? getDoc(ledgerRef) : Promise.resolve(null),
    getDoc(affRef),
    techRef ? getDoc(techRef).catch(() => null) : Promise.resolve(null)
  ]);

  const batch = writeBatch(db);
  batch.update(doc(db, "repair_jobs", job.id), {
    status: "COMPLETED",
    completedAtMillis: Date.now(),
    warrantyDays: Number(job.warrantyDays || 30),
    latestNotes: cleanNotes,
    updatedAt: serverTimestamp()
  });

  if (techRef && techSnap && techSnap.exists() && techSnap.data()?.lastRewardJobId !== job.id) {
    const td = techSnap.data() || {};
    const nextCompleted = Math.max(0, Number(td.completedJobsCount || 0)) + 1;
    const rew = computeTechRewardUpdate({
      currentPoints: td.rewardPoints || 0,
      existingBadges: td.rewardBadges || [],
      deltaPoints: TECH_REWARD_POINTS.REPAIR_COMPLETED,
      isJobCompletion: true,
      completedCount: nextCompleted
    });
    batch.update(techRef, {
      rewardPoints: rew.rewardPoints,
      rewardTier: rew.rewardTier,
      rewardBadges: rew.rewardBadges,
      completedJobsCount: nextCompleted,
      lastRewardJobId: job.id,
      updatedAt: serverTimestamp()
    });
  }

  if (ledgerSnap && !ledgerSnap.exists() && job.technicianId) {
    const calc = calculateCommissionBreakdown({
      laborCentavos: job.quotedLaborCentavos || 0,
      partsCentavos: Number(job.quotedPartsCentavos || 0) + Number(job.extraPartsCentavos || 0),
      travelCentavos: job.quotedTravelCentavos || 0,
      otherCentavos: job.quotedOtherCentavos || 0,
      commissionRatePercent: job.commissionRatePercent ?? 20,
      discountCentavos: job.discountCentavos || 0
    });
    batch.set(ledgerRef, {
      jobId: job.id,
      jobCode: job.jobCode,
      customerId: job.customerId,
      technicianId: job.technicianId,
      technicianName: job.technicianName || "Technician",
      category: job.category || "Other",
      laborCentavos: calc.laborCentavos,
      partsCentavos: calc.partsCentavos,
      travelCentavos: calc.travelCentavos,
      otherCentavos: calc.otherCentavos,
      discountCentavos: calc.discountCentavos,
      discountReason: String(job.discountReason || "").slice(0, 300),
      totalCustomerChargeCentavos: calc.totalCustomerChargeCentavos,
      commissionRatePercent: calc.commissionRatePercent,
      commissionCentavos: calc.commissionCentavos,
      technicianLaborEarningsCentavos: calc.technicianLaborEarningsCentavos,
      technicianTotalPayableCentavos: calc.technicianTotalPayableCentavos,
      settlementStatus: "UNSETTLED",
      payoutRequestId: "",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }

  if (affSnap.exists()) {
    const pct = Math.min(50, Math.max(0, Number(affSnap.data()?.commissionPercent ?? 0)));
    const amt = Math.max(Number(job.quotedTotalCentavos || 0), Number(affSnap.data()?.transactionAmountCentavos || 0));
    const curComm = Math.max(0, Number(affSnap.data()?.commissionCentavos || 0));
    const comm = pct === 0 && curComm > 0 ? curComm : Math.floor((amt * pct) / 100);
    batch.update(affRef, {
      transactionAmountCentavos: amt,
      commissionCentavos: comm,
      status: "APPROVED",
      updatedAt: serverTimestamp()
    });
  }

  if (job.customerId && job.customerId !== uid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.customerId,
      title: `Repair Completed: ${job.jobCode}`.slice(0, 120),
      body: cleanNotes.slice(0, 400),
      type: "JOB_COMPLETED",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }

  if (job.technicianId && job.technicianId !== uid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: job.technicianId,
      title: `Job Marked Completed: ${job.jobCode}`.slice(0, 120),
      body: `${actorName || actorRole} marked ${job.jobCode} as completed.`.slice(0, 400),
      type: "JOB_COMPLETED",
      relatedJobId: job.id,
      read: false,
      createdAt: serverTimestamp()
    });
  }

  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || actorRole).slice(0, 80),
    actorRole,
    action: "JOB_MARKED_COMPLETED",
    targetType: "REPAIR_JOB",
    targetId: job.id,
    summary: `${actorRole} marked ${job.jobCode} COMPLETED`.slice(0, 500),
    createdAt: serverTimestamp()
  });

  await batch.commit();
}

export async function saveMarketplaceBanner(
  bannerId,
  { title, subtitle = "", badgeText = "PROMO", imageBase64 = "", linkUrl = "", sortOrder = 0, active = true },
  actorName,
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanTitle = String(title || "").trim().slice(0, 120);
  if (cleanTitle.length < 2) throw new Error("Banner title must be at least 2 characters.");
  const cleanLink = normalizeBannerLinkUrl(linkUrl);
  if (String(linkUrl || "").trim() && !cleanLink) {
    throw new Error("Banner link must be a valid https:// or http:// URL.");
  }
  const safeImage = String(imageBase64 || "").slice(0, 200000);
  const docRef = bannerId ? doc(db, "marketplace_banners", bannerId) : doc(collection(db, "marketplace_banners"));
  const existing = bannerId ? await getDoc(docRef) : null;

  const batch = writeBatch(db);
  const payload = {
    title: cleanTitle,
    subtitle: String(subtitle || "").trim().slice(0, 250),
    badgeText: String(badgeText || "").trim().slice(0, 40),
    imageBase64: safeImage,
    imageUrl: "",
    linkUrl: cleanLink,
    sortOrder: Math.min(1000, Math.max(0, Math.trunc(Number(sortOrder) || 0))),
    active: Boolean(active),
    updatedBy: uid,
    updatedAt: serverTimestamp()
  };
  if (!existing || !existing.exists()) {
    payload.createdAt = serverTimestamp();
    batch.set(docRef, payload);
  } else {
    batch.update(docRef, payload);
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || actorRole).slice(0, 80),
    actorRole,
    action: existing?.exists() ? "BANNER_UPDATED" : "BANNER_CREATED",
    targetType: "BANNER",
    targetId: docRef.id,
    summary: `Marketplace banner: ${cleanTitle}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function deleteMarketplaceBanner(banner, actorName, actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const batch = writeBatch(db);
  batch.delete(doc(db, "marketplace_banners", banner.id));
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || actorRole).slice(0, 80),
    actorRole,
    action: "BANNER_DELETED",
    targetType: "BANNER",
    targetId: banner.id,
    summary: `Deleted banner ${banner.title || banner.id}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function managerCreateCustomerRepairJob({
  customer,
  category,
  deviceModel,
  problemDescription,
  cityArea,
  fullAddress,
  contactPhone,
  preferredSchedule = "Flexible (Morning / Afternoon)",
  preferredDateMillis = 0,
  platformSettings = null,
  actorName = "Operations Manager",
  actorRole = "MANAGER",
  qrMachineCode = "",
  warrantyDays = 30,
  branchId = ""
}) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const customerUid = customer?.uid || customer?.id;
  if (!customerUid) throw new Error("Select a valid customer account first.");

  const validationErr = validateRepairRequestInput({
    deviceModel,
    problemDescription,
    cityArea,
    fullAddress,
    contactPhone
  });
  if (validationErr) throw new Error(validationErr);

  const jobRef = doc(collection(db, "repair_jobs"));
  const jobCode = `WF-2026-${Math.floor(1000 + Math.random() * 9000)}`;
  const customerName = String(customer.displayName || customer.email || "Customer").trim().slice(0, 80);
  const commissionRate = Math.min(50, Math.max(0, Number(platformSettings?.commissionRatePercent ?? 20)));
  const safeActorRole = actorRole === "ADMIN" ? "ADMIN" : "MANAGER";

  const jobPayload = {
    jobCode,
    customerId: customerUid,
    customerName,
    customerAccountNumber: String(customer.accountNumber || generateAccountNumberForUid(customerUid)).slice(0, 24),
    createdByManagerId: uid,
    category: String(category || "Other").slice(0, 80),
    deviceModel: String(deviceModel).trim().slice(0, 120),
    problemDescription: String(problemDescription).trim().slice(0, 1500),
    cityArea: String(cityArea).trim().slice(0, 120),
    preferredSchedule: String(preferredSchedule || "Flexible").trim().slice(0, 120),
    status: "PENDING",
    technicianId: "",
    technicianName: "",
    requestedTechnicianId: "",
    requestedTechnicianName: "",
    managerApprovalStatus: "NONE",
    assignedByManagerId: "",
    departmentId: "",
    activeQuotationId: "",
    quotedLaborCentavos: 0,
    quotedPartsCentavos: 0,
    quotedTravelCentavos: 0,
    quotedOtherCentavos: 0,
    quotedTotalCentavos: 0,
    paymentStatus: "UNPAID",
    paidAmountCentavos: 0,
    commissionRatePercent: commissionRate,
    commissionCentavos: 0,
    technicianEarningsCentavos: 0,
    hasReview: false,
    qrMachineCode: String(qrMachineCode || "").trim().slice(0, 64),
    warrantyDays: Math.min(3650, Math.max(0, Math.trunc(Number(warrantyDays) || 30))),
    branchId: String(branchId || "").trim().slice(0, 80),
    memberUids: [customerUid],
    latestNotes: `Booked by ${safeActorRole} (${actorName}) on behalf of ${customerName}.`.slice(0, 1000),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (preferredDateMillis > 0) {
    jobPayload.preferredDateMillis = Math.trunc(preferredDateMillis);
  }

  const batch = writeBatch(db);
  batch.set(jobRef, jobPayload);
  batch.set(doc(db, "repair_jobs", jobRef.id, "private", "contact"), {
    jobId: jobRef.id,
    customerId: customerUid,
    contactPhone: String(contactPhone).trim().slice(0, 30),
    fullAddress: String(fullAddress).trim().slice(0, 250),
    memberUids: [customerUid],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: customerUid,
    title: `Repair Created: ${jobCode}`.slice(0, 120),
    body: `${actorName} created a repair job for your ${deviceModel} (${category}).`.slice(0, 400),
    type: "NEW_JOB_PENDING",
    relatedJobId: jobRef.id,
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeActorRole).slice(0, 80),
    actorRole: safeActorRole,
    action: "MANAGER_CREATED_REPAIR",
    targetType: "REPAIR_JOB",
    targetId: jobRef.id,
    summary: `Created ${jobCode} for ${customerName} (${jobPayload.customerAccountNumber})`.slice(0, 500),
    createdAt: serverTimestamp()
  });

  await batch.commit();
  return { id: jobRef.id, jobCode };
}

export async function loadPublicStorefrontData() {
  const [prodResult, bannerResult, cfgResult, branchResult] = await Promise.allSettled([
    getDocs(query(collection(db, "products"), where("active", "==", true))),
    getDocs(query(collection(db, "marketplace_banners"), where("active", "==", true))),
    getDoc(doc(db, "platform_settings", "config")),
    getDocs(collection(db, "branches"))
  ]);
  const products =
    prodResult.status === "fulfilled" ? mapSnapshotList(prodResult.value) : [];
  const banners =
    bannerResult.status === "fulfilled"
      ? mapSnapshotList(bannerResult.value).sort(
          (a, b) => Number(a.sortOrder ?? 0) - Number(b.sortOrder ?? 0)
        )
      : [];
  const platformSettings =
    cfgResult.status === "fulfilled" && cfgResult.value.exists()
      ? normalizePlatformSettingsDoc(cfgResult.value.data())
      : null;
  const branches =
    branchResult.status === "fulfilled" ? mapSnapshotList(branchResult.value) : [];
  return { products, banners, platformSettings, branches };
}

// --- BATCH B: MANAGER TECH ONBOARDING, BRANCHES, STAGE SURVEYS, RECURRING REPAIRS & PISOWIFI PARTNERS ---

export async function managerCreateTechnicianAccount(
  {
    uidInput,
    email = "",
    displayName,
    phone,
    serviceArea,
    address = "",
    specialties = ["Pisowifi Repair"],
    commissionRatePercent = 20,
    departmentIds = []
  },
  actorName = "Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const targetUid = String(uidInput || "").trim();
  if (!targetUid || targetUid.length < 6) {
    throw new Error("Select an existing user account or enter a valid user UID.");
  }
  const cleanName = String(displayName || "").trim().slice(0, 80);
  if (cleanName.length < 2) throw new Error("Technician display name must be at least 2 characters.");
  const cleanPhone = String(phone || "").trim().slice(0, 30);
  if (cleanPhone.length < 7) throw new Error("Technician mobile number must be at least 7 characters.");
  const cleanArea = String(serviceArea || "").trim().slice(0, 120);
  if (cleanArea.length < 2) throw new Error("Service area is required.");

  const safeActorRole = actorRole === "ADMIN" ? "ADMIN" : "MANAGER";
  const rate = Math.min(50, Math.max(5, Math.trunc(Number(commissionRatePercent) || 20)));
  const cleanDepts = Array.isArray(departmentIds) ? departmentIds.filter(Boolean).slice(0, 15) : [];

  const batch = writeBatch(db);
  batch.set(
    doc(db, "technicians", targetUid),
    {
      techId: targetUid,
      displayName: cleanName,
      email: String(email || "").trim().slice(0, 120),
      serviceArea: cleanArea,
      specialties: Array.isArray(specialties) && specialties.length ? specialties : ["Pisowifi Repair"],
      bio: `Onboarded by ${actorName}.`,
      approvalStatus: "APPROVED",
      approvalReason: `Created & approved by ${safeActorRole} (${actorName})`,
      isOnline: false,
      ratingAvg: 0,
      ratingCount: 0,
      commissionRatePercent: rate,
      departmentIds: cleanDepts,
      createdByManagerId: uid,
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
  batch.set(
    doc(db, "technicians", targetUid, "private", "verification"),
    {
      techId: targetUid,
      phone: cleanPhone,
      address: String(address || cleanArea).trim().slice(0, 250),
      governmentIdNote: `Verified by ${safeActorRole} ${actorName}`,
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
  batch.set(doc(collection(db, "notifications")), {
    recipientId: targetUid,
    title: "Technician Account Activated",
    body: `${actorName} (${safeActorRole}) registered and approved your Technician workspace.`,
    type: "TECH_APPROVAL",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeActorRole).slice(0, 80),
    actorRole: safeActorRole,
    action: "MANAGER_CREATED_TECHNICIAN",
    targetType: "TECHNICIAN",
    targetId: targetUid,
    summary: `Onboarded technician ${cleanName} (${cleanArea})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function saveBranch(
  branchId,
  { name, cityArea, coverageAreas = null, partnerManagerEmails = [], address = "", contactPhone = "", latitude = 14.5995, longitude = 120.9842, active = true },
  actorName = "Admin",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  assertAdminActor(actorRole, "create or update branches and area coverage");
  const cleanName = String(name || "").trim().slice(0, 100);
  const cleanArea = String(cityArea || "").trim().slice(0, 100);
  if (cleanName.length < 2 || cleanArea.length < 2) {
    throw new Error("Branch name and covered city/area are required (at least 2 characters each).");
  }
  const parsedAreas = Array.isArray(coverageAreas)
    ? coverageAreas.map((a) => String(a || "").trim()).filter(Boolean)
    : cleanArea
        .split(",")
        .map((a) => a.trim())
        .filter(Boolean);
  if (parsedAreas.length === 0) parsedAreas.push(cleanArea);
  const cleanPartnerMgrs = [
    ...new Set((Array.isArray(partnerManagerEmails) ? partnerManagerEmails : []).map((e) => String(e || "").trim().toLowerCase()).filter((e) => e.includes("@")))
  ].slice(0, 20);

  const ref = branchId ? doc(db, "branches", branchId) : doc(collection(db, "branches"));
  const safeRole = "ADMIN";
  const existingSnap = branchId ? await getDoc(ref).catch(() => null) : null;
  const isNew = !branchId || !existingSnap?.exists();

  const branchPayload = {
    name: cleanName,
    cityArea: parsedAreas[0] || cleanArea,
    coverageAreas: parsedAreas.slice(0, 20),
    partnerManagerEmails: cleanPartnerMgrs,
    address: String(address || "").trim().slice(0, 240),
    contactPhone: String(contactPhone || "").trim().slice(0, 30),
    latitude: Number.isFinite(Number(latitude)) ? Number(latitude) : 14.5995,
    longitude: Number.isFinite(Number(longitude)) ? Number(longitude) : 120.9842,
    active: Boolean(active),
    updatedBy: uid,
    updatedAt: serverTimestamp()
  };
  if (isNew) {
    branchPayload.createdAt = serverTimestamp();
    branchPayload.createdBy = uid;
  } else if (existingSnap?.data()?.createdAt) {
    branchPayload.createdAt = existingSnap.data().createdAt;
  }

  try {
    const batch = writeBatch(db);
    batch.set(ref, branchPayload, { merge: true });
    batch.set(doc(collection(db, "audit_logs")), {
      actorId: uid,
      actorName: String(actorName || safeRole).slice(0, 80),
      actorRole: safeRole,
      action: isNew ? "BRANCH_CREATED" : "BRANCH_SAVED",
      targetType: "BRANCH",
      targetId: ref.id,
      summary: `${isNew ? "Created" : "Updated"} branch ${cleanName} (${parsedAreas.join(", ")})`.slice(0, 500),
      createdAt: serverTimestamp()
    });
    await batch.commit();
    return ref.id;
  } catch (err) {
    await emitActionableErrorNotification("Branch Save Failed", err);
    throw err;
  }
}

export async function deleteBranch(branch, actorName = "Admin", actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  assertAdminActor(actorRole, "delete branches or area coverage");
  const safeRole = "ADMIN";
  const batch = writeBatch(db);
  batch.delete(doc(db, "branches", branch.id));
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "BRANCH_DELETED",
    targetType: "BRANCH",
    targetId: branch.id,
    summary: `Deleted branch ${branch.name || branch.id}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function submitStageSurvey({ jobId, jobCode = "", stageName, rating, feedback = "" }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!["Quality Check", "Pickup"].includes(stageName)) {
    throw new Error("Stage survey is for Quality Check or Pickup.");
  }
  const intRating = Math.min(5, Math.max(1, Math.trunc(Number(rating) || 5)));
  const slug = stageName === "Quality Check" ? "quality_check" : "pickup";
  const ruleStage = stageName === "Quality Check" ? "QUALITY_CHECK" : "PICKUP";
  await setDoc(doc(db, "stage_surveys", `${jobId}_${slug}_${uid}`), {
    jobId: String(jobId),
    jobCode: String(jobCode).slice(0, 40),
    customerId: uid,
    stage: ruleStage,
    stageName,
    rating: intRating,
    feedback: String(feedback || "").trim().slice(0, 600),
    createdAt: serverTimestamp()
  });
}

export async function saveRecurringRepair(
  recId,
  { machineCode = "", deviceModel, category = "Pisowifi Repair", cityArea, fullAddress, contactPhone, frequency = "MONTHLY", nextDueDateMillis, active = true }
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanModel = String(deviceModel || "").trim().slice(0, 120);
  if (cleanModel.length < 2) throw new Error("Machine/device model is required.");
  const ref = recId ? doc(db, "recurring_repairs", recId) : doc(collection(db, "recurring_repairs"));
  const existingSnap = recId ? await getDoc(ref).catch(() => null) : null;
  const isNew = !recId || !existingSnap?.exists();
  const safeFreq = frequency === "QUARTERLY" ? "QUARTERLY" : "MONTHLY";
  const payload = {
    customerUid: uid,
    customerId: uid,
    machineCode: String(machineCode || "").trim().slice(0, 64),
    deviceModel: cleanModel,
    maintenanceType: String(category || "Pisowifi Repair").slice(0, 80),
    category: String(category || "Pisowifi Repair").slice(0, 80),
    cityArea: String(cityArea || "").trim().slice(0, 100),
    fullAddress: String(fullAddress || "").trim().slice(0, 240),
    contactPhone: String(contactPhone || "").trim().slice(0, 30),
    frequency: safeFreq,
    nextDueDateMillis: Number(nextDueDateMillis) > 0 ? Math.trunc(Number(nextDueDateMillis)) : Date.now() + 30 * 86400000,
    active: Boolean(active),
    updatedAt: serverTimestamp()
  };
  if (isNew) {
    payload.createdAt = serverTimestamp();
  } else if (existingSnap?.data()?.createdAt) {
    payload.createdAt = existingSnap.data().createdAt;
  }
  await setDoc(ref, payload, { merge: true });
  return ref.id;
}

export async function deleteRecurringRepair(recId) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  await deleteDoc(doc(db, "recurring_repairs", recId));
}

export async function savePartnerDepartment(
  deptId,
  { name, description = "", managerEmails = [], coverageAreas = [], branchId = "", branchName = "", active = true },
  actorName = "Admin",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  assertAdminActor(actorRole, "create or update partner departments and area coverage");
  const cleanName = String(name || "").trim().slice(0, 80);
  if (cleanName.length < 2) throw new Error("Partner department name must be at least 2 characters.");
  const ref = deptId ? doc(db, "partner_departments", deptId) : doc(collection(db, "partner_departments"));
  const existingSnap = deptId ? await getDoc(ref).catch(() => null) : null;
  const isNew = !deptId || !existingSnap?.exists();
  const safeRole = "ADMIN";
  const emails = Array.isArray(managerEmails)
    ? [...new Set(managerEmails.map((e) => String(e).trim().toLowerCase()).filter((e) => e.includes("@")))]
    : [];
  const areas = Array.isArray(coverageAreas)
    ? [...new Set(coverageAreas.map((a) => String(a || "").trim().slice(0, 60)).filter(Boolean))].slice(0, 30)
    : [];
  const payload = {
    name: cleanName,
    description: String(description || "").trim().slice(0, 240),
    managerEmails: emails,
    coverageAreas: areas,
    branchId: String(branchId || "").trim().slice(0, 80),
    branchName: String(branchName || "").trim().slice(0, 100),
    active: Boolean(active),
    updatedBy: uid,
    updatedAt: serverTimestamp()
  };
  if (isNew) {
    payload.createdAt = serverTimestamp();
  } else if (existingSnap?.data()?.createdAt) {
    payload.createdAt = existingSnap.data().createdAt;
  }
  const batch = writeBatch(db);
  batch.set(ref, payload, { merge: true });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "PARTNER_DEPARTMENT_SAVED",
    targetType: "PARTNER_DEPARTMENT",
    targetId: ref.id,
    summary: `Saved partner department ${cleanName}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function applyForPisoWifiPartner({
  userProfile,
  cityArea = "",
  notes = "",
  partnerDepartments = [],
  branches = [],
  partnerManagers = []
}) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Sign in with Google first.");
  const cleanArea = String(cityArea || userProfile?.city || "Metro Manila").trim().slice(0, 100);
  if (cleanArea.length < 2) throw new Error("Enter your City / Area to join the PisoWiFi Partner network.");

  const partnerRef = doc(db, "pisowifi_partners", uid);
  const existing = await getDoc(partnerRef).catch(() => null);
  if (existing?.exists()) {
    return existing.data()?.partnerCode || generatePartnerCodeForUid(uid);
  }
  const code = generatePartnerCodeForUid(uid);
  const customerName = String(userProfile?.displayName || auth.currentUser?.displayName || "WiFast Partner").trim().slice(0, 80);
  const areaAssignment = resolvePartnerAssignmentForArea({
    cityArea: cleanArea,
    partnerDepartments,
    branches,
    partnerManagers
  });
  await setDoc(partnerRef, {
    partnerId: uid,
    customerUid: uid,
    customerName,
    customerEmail: String(userProfile?.email || auth.currentUser?.email || "").trim().slice(0, 120),
    ownerUid: uid,
    ownerName: customerName,
    partnerCode: code,
    cityArea: cleanArea,
    departmentId: areaAssignment.departmentId || "",
    branchId: areaAssignment.branchId || "",
    branchName: areaAssignment.branchName || "",
    assignedManagerEmail: areaAssignment.assignedManagerEmail || "",
    assignedManagerName: areaAssignment.assignedManagerName || "",
    sharePercent: 60,
    baseServiceFeeCentavos: 50000,
    paymentCycle: "MONTHLY",
    totalSalesCentavos: 0,
    totalShareCentavos: 0,
    totalEarnedShareCentavos: 0,
    totalPaidOutCentavos: 0,
    liabilityBalanceCentavos: 0,
    highRiskThresholdCentavos: 500000,
    autoPayoutEnabled: true,
    autoPayoutMilestoneCentavos: 100000,
    autoPayoutMinRating: 4.0,
    serviceRatingAvg: 5.0,
    tier: "BRONZE",
    agreementAccepted: false,
    notes: String(notes || "Customer self-joined PisoWiFi Partner Hub").trim().slice(0, 400),
    status: "PENDING",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  return code;
}

export async function grantOrCreatePisoWifiPartner(
  {
    ownerUid,
    ownerEmail = "",
    ownerName = "Partner",
    partnerCode = "",
    cityArea = "Metro Manila",
    departmentId = "",
    branchId = "",
    branchName = "",
    assignedManagerEmail = "",
    assignedManagerName = "",
    partnerDepartments = [],
    branches = [],
    partnerManagers = [],
    sharePercent = 60,
    baseServiceFeeCentavos = 50000,
    paymentCycle = "MONTHLY",
    highRiskThresholdCentavos = 1000000,
    payoutMilestoneCentavos = 500000,
    minRatingForAutoPayout = 4.2,
    latitude = 14.5995,
    longitude = 120.9842,
    notes = ""
  },
  actorName = "Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const targetUid = String(ownerUid || "").trim();
  if (!targetUid) throw new Error("Select a user account for this PisoWiFi Partner.");

  const code = String(partnerCode || generatePartnerCodeForUid(targetUid)).trim().toUpperCase().slice(0, 24);
  const cleanName = String(ownerName || "Partner").trim().slice(0, 80);
  const partnerRef = doc(db, "pisowifi_partners", targetUid);
  const existing = await getDoc(partnerRef);
  const safeRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";
  const clampedShare = Math.min(95, Math.max(5, Number(sharePercent) || 60));
  const areaAssignment = resolvePartnerAssignmentForArea({
    cityArea,
    partnerDepartments,
    branches,
    partnerManagers
  });
  const callerEmail = String(auth.currentUser?.email || "").trim().toLowerCase();
  const effectiveDeptId = String(departmentId || areaAssignment.departmentId || "").trim().slice(0, 80);
  const effectiveBranchId = String(branchId || areaAssignment.branchId || "").trim().slice(0, 80);
  const effectiveBranchName = String(branchName || areaAssignment.branchName || "").trim().slice(0, 100);
  const effectiveMgrEmail = String(
    assignedManagerEmail || areaAssignment.assignedManagerEmail || (safeRole !== "ADMIN" ? callerEmail : "")
  )
    .trim()
    .toLowerCase()
    .slice(0, 120);
  const effectiveMgrName = String(
    assignedManagerName || areaAssignment.assignedManagerName || (safeRole !== "ADMIN" && effectiveMgrEmail === callerEmail ? actorName : "")
  )
    .trim()
    .slice(0, 80);

  const payload = {
    partnerId: targetUid,
    customerUid: targetUid,
    customerName: cleanName,
    customerEmail: String(ownerEmail || "").trim().slice(0, 120),
    ownerUid: targetUid,
    ownerEmail: String(ownerEmail || "").trim().slice(0, 120),
    ownerName: cleanName,
    partnerCode: code,
    cityArea: String(cityArea || "Metro Manila").trim().slice(0, 100),
    departmentId: effectiveDeptId,
    branchId: effectiveBranchId,
    branchName: effectiveBranchName,
    assignedManagerEmail: effectiveMgrEmail,
    assignedManagerName: effectiveMgrName,
    sharePercent: clampedShare,
    baseServiceFeeCentavos: Math.max(0, Math.trunc(Number(baseServiceFeeCentavos) || 0)),
    paymentCycle: paymentCycle === "WEEKLY" || paymentCycle === "BIWEEKLY" ? paymentCycle : "MONTHLY",
    highRiskThresholdCentavos: Math.max(10000, Math.trunc(Number(highRiskThresholdCentavos) || 1000000)),
    autoPayoutEnabled: true,
    autoPayoutMilestoneCentavos: Math.max(10000, Math.trunc(Number(payoutMilestoneCentavos) || 500000)),
    payoutMilestoneCentavos: Math.max(10000, Math.trunc(Number(payoutMilestoneCentavos) || 500000)),
    autoPayoutMinRating: Math.min(5, Math.max(1, Number(minRatingForAutoPayout) || 4.2)),
    minRatingForAutoPayout: Math.min(5, Math.max(1, Number(minRatingForAutoPayout) || 4.2)),
    latitude: Number.isFinite(Number(latitude)) ? Number(latitude) : 14.5995,
    longitude: Number.isFinite(Number(longitude)) ? Number(longitude) : 120.9842,
    notes: String(notes || "").trim().slice(0, 400),
    status: "ACTIVE",
    updatedAt: serverTimestamp()
  };

  if (!existing.exists()) {
    payload.totalSalesCentavos = 0;
    payload.totalShareCentavos = 0;
    payload.totalEarnedShareCentavos = 0;
    payload.totalPaidOutCentavos = 0;
    payload.liabilityBalanceCentavos = 0;
    payload.tier = "BRONZE";
    payload.serviceRatingAvg = 4.8;
    payload.ratingAvg = 4.8;
    payload.uptimePercent = 99.2;
    payload.monthlyActiveUsers = 120;
    payload.agreementAccepted = false;
    payload.createdAt = serverTimestamp();
  } else if (existing.data()?.createdAt) {
    payload.createdAt = existing.data().createdAt;
  }

  const batch = writeBatch(db);
  batch.set(partnerRef, payload, { merge: true });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: targetUid,
    title: `PisoWiFi Partner Activated (${code})`,
    body: `${actorName} configured your PisoWiFi Partner account (${code}) with ${clampedShare}% revenue share.`,
    type: "PARTNER_ACTIVATED",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "PARTNER_CREATED_OR_UPDATED",
    targetType: "PISOWIFI_PARTNER",
    targetId: targetUid,
    summary: `Configured partner ${cleanName} (${code})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
  return code;
}

export async function recordPartnerSaleAndCheckRisk(
  partner,
  {
    amountCentavos,
    billsCentavos = 0,
    sharePercent = null,
    description = "PisoWiFi Coin/Voucher Sales",
    logDateMillis = Date.now()
  },
  actorName = "Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const amount = Math.trunc(Number(amountCentavos) || 0);
  if (amount <= 0) throw new Error("Sales amount must be greater than ₱0.00.");
  const safeBills = Math.max(0, Math.trunc(Number(billsCentavos) || 0));

  const targetCustomerUid = partner.customerUid || partner.ownerUid || partner.id;
  const targetName = partner.customerName || partner.ownerName || partner.partnerCode || "Partner";
  const sharePct = Math.min(95, Math.max(5, Number(sharePercent ?? partner.sharePercent ?? 60)));
  const breakdown = computeCollectionBreakdown({
    grossSalesCentavos: amount,
    billsCentavos: safeBills,
    sharePercent: sharePct
  });
  const earnedDelta = breakdown.customerShareCentavos;
  const cleanDateMillis = Math.trunc(Number(logDateMillis) || Date.now());
  const newSales = (Number(partner.totalSalesCentavos) || 0) + amount;
  const prevShare = Number(partner.totalShareCentavos ?? partner.totalEarnedShareCentavos) || 0;
  const newEarned = prevShare + earnedDelta;
  const newLiability = (Number(partner.liabilityBalanceCentavos) || 0) + earnedDelta;
  const nextTier = computePartnerTier(newSales);
  const updatedPartnerPreview = {
    ...partner,
    totalSalesCentavos: newSales,
    totalShareCentavos: newEarned,
    totalEarnedShareCentavos: newEarned,
    liabilityBalanceCentavos: newLiability,
    tier: nextTier
  };
  const highRisk = isPartnerHighRisk(updatedPartnerPreview);
  const autoPayoutEval = shouldTriggerAutoPayout(updatedPartnerPreview);
  const autoPayoutEligible = Boolean(autoPayoutEval?.trigger);
  const safeRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";

  const logRef = doc(collection(db, "partner_sales_logs"));
  const batch = writeBatch(db);
  batch.set(logRef, {
    partnerId: partner.id,
    customerUid: targetCustomerUid,
    partnerOwnerUid: targetCustomerUid,
    partnerCode: partner.partnerCode,
    departmentId: partner.departmentId || "",
    grossSalesCentavos: amount,
    billsCentavos: safeBills,
    sharePercent: sharePct,
    shareEarnedCentavos: earnedDelta,
    amountCentavos: amount,
    earnedShareCentavos: earnedDelta,
    sourceType: "MANAGER",
    description: String(description || "Sales Log").trim().slice(0, 240),
    logDateMillis: cleanDateMillis,
    recordedByUid: uid,
    recordedByName: String(actorName || safeRole).slice(0, 80),
    createdAt: serverTimestamp()
  });
  batch.update(doc(db, "pisowifi_partners", partner.id), {
    totalSalesCentavos: newSales,
    totalShareCentavos: newEarned,
    totalEarnedShareCentavos: newEarned,
    liabilityBalanceCentavos: newLiability,
    tier: nextTier,
    highRiskStatus: highRisk,
    lastShareAmountCentavos: earnedDelta,
    lastSharePercent: sharePct,
    lastShareDateMillis: cleanDateMillis,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: targetCustomerUid,
    title: `Partner Share Recorded (${partner.partnerCode})`,
    body: `${actorName} logged ₱${(earnedDelta / 100).toFixed(2)} (${sharePct}% share from ₱${(amount / 100).toFixed(2)}) on ${formatShortDate(cleanDateMillis)}.`,
    type: "PARTNER_SHARE_LOGGED",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });

  if (highRisk) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: uid,
      title: `High-Risk Liability Alert: ${partner.partnerCode}`,
      body: `Liability balance for ${targetName} (${partner.partnerCode}) reached ₱${(newLiability / 100).toFixed(2)}, exceeding threshold.`,
      type: "PARTNER_HIGH_RISK",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  }
  if (autoPayoutEligible) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: targetCustomerUid,
      title: `Auto-Payout Milestone Ready (${partner.partnerCode})`,
      body: `Your liability balance ₱${(newLiability / 100).toFixed(2)} qualifies for automated payout.`,
      type: "PARTNER_PAYOUT_READY",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
  return { highRisk, autoPayoutEligible, earnedDelta };
}

export async function updatePartnerFinancialConfig(
  partner,
  {
    sharePercent,
    baseServiceFeeCentavos,
    paymentCycle,
    highRiskThresholdCentavos,
    payoutMilestoneCentavos,
    minRatingForAutoPayout,
    status,
    departmentId,
    effectiveDateMillis = Date.now()
  },
  actorName = "Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const safeRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";
  const nextSharePct = Math.min(95, Math.max(5, Number(sharePercent ?? partner.sharePercent ?? 60)));
  const cleanDateMillis = Math.trunc(Number(effectiveDateMillis) || Date.now());
  const nextThreshold = Math.max(10000, Math.trunc(Number(highRiskThresholdCentavos ?? partner.highRiskThresholdCentavos ?? 1000000)));
  const nextMilestone = Math.max(10000, Math.trunc(Number(payoutMilestoneCentavos ?? partner.autoPayoutMilestoneCentavos ?? partner.payoutMilestoneCentavos ?? 500000)));
  const nextMinRating = Math.min(5, Math.max(1, Number(minRatingForAutoPayout ?? partner.autoPayoutMinRating ?? partner.minRatingForAutoPayout ?? 4.2)));
  const payload = {
    sharePercent: nextSharePct,
    baseServiceFeeCentavos: Math.max(0, Math.trunc(Number(baseServiceFeeCentavos ?? partner.baseServiceFeeCentavos ?? 0))),
    paymentCycle: ["WEEKLY", "BIWEEKLY", "MONTHLY"].includes(paymentCycle) ? paymentCycle : partner.paymentCycle || "MONTHLY",
    highRiskThresholdCentavos: nextThreshold,
    autoPayoutMilestoneCentavos: nextMilestone,
    payoutMilestoneCentavos: nextMilestone,
    autoPayoutMinRating: nextMinRating,
    minRatingForAutoPayout: nextMinRating,
    status: status === "SUSPENDED" ? "SUSPENDED" : "ACTIVE",
    departmentId:
      safeRole === "ADMIN" && departmentId !== undefined
        ? String(departmentId).slice(0, 80)
        : partner.departmentId || "",
    lastSharePercent: nextSharePct,
    lastShareDateMillis: cleanDateMillis,
    updatedAt: serverTimestamp()
  };
  payload.highRiskStatus = isPartnerHighRisk({ ...partner, highRiskThresholdCentavos: nextThreshold });

  const targetCustomerUid = partner.customerUid || partner.ownerUid || partner.id;
  const batch = writeBatch(db);
  batch.update(doc(db, "pisowifi_partners", partner.id), payload);
  batch.set(doc(collection(db, "partner_sales_logs")), {
    partnerId: partner.id,
    customerUid: targetCustomerUid,
    partnerOwnerUid: targetCustomerUid,
    partnerCode: partner.partnerCode,
    departmentId: payload.departmentId,
    grossSalesCentavos: 0,
    billsCentavos: 0,
    sharePercent: nextSharePct,
    shareEarnedCentavos: 0,
    sourceType: "RATE_UPDATE",
    description: `Partner share rate set to ${nextSharePct}% (${formatShortDate(cleanDateMillis)})`,
    logDateMillis: cleanDateMillis,
    recordedByUid: uid,
    recordedByName: String(actorName || safeRole).slice(0, 80),
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: targetCustomerUid,
    title: `Partner Share Rate Updated (${partner.partnerCode})`,
    body: `Your partner percentage share is now ${nextSharePct}% effective ${formatShortDate(cleanDateMillis)}.`,
    type: "PARTNER_RATE_UPDATED",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "PARTNER_CONFIG_UPDATED",
    targetType: "PISOWIFI_PARTNER",
    targetId: partner.id,
    summary: `Updated financial config for ${partner.partnerCode} (${nextSharePct}% on ${formatShortDate(cleanDateMillis)})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function processPartnerPayout(
  partner,
  {
    amountCentavos,
    grossSalesCentavos = 0,
    method = "GCash / Bank Transfer",
    referenceNumber = "",
    notes = "",
    triggerType = "MANUAL",
    paidDateMillis = Date.now()
  },
  actorName = "Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const payoutAmt = Math.trunc(Number(amountCentavos) || 0);
  if (payoutAmt <= 0) throw new Error("Payout amount must be greater than ₱0.00.");

  const targetCustomerUid = partner.customerUid || partner.ownerUid || partner.id;
  const targetName = partner.customerName || partner.ownerName || partner.partnerCode || "Partner";
  const curLiability = Math.max(0, Number(partner.liabilityBalanceCentavos) || 0);
  const applied = Math.min(curLiability > 0 ? curLiability : payoutAmt, payoutAmt);
  const newLiability = Math.max(0, curLiability - applied);
  const newPaidOut = (Number(partner.totalPaidOutCentavos) || 0) + applied;
  const safeRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";
  const cleanPaidMillis = Math.trunc(Number(paidDateMillis) || Date.now());
  const sharePct = Math.min(95, Math.max(5, Number(partner.sharePercent ?? 60)));
  const resolvedGross = resolvePayoutGrossCentavos(
    { grossSalesCentavos, amountCentavos: applied, sharePercent: sharePct },
    sharePct
  );

  const payoutRef = doc(collection(db, "partner_payouts"));
  const batch = writeBatch(db);
  batch.set(payoutRef, {
    partnerId: partner.id,
    customerUid: targetCustomerUid,
    partnerOwnerUid: targetCustomerUid,
    partnerCode: partner.partnerCode,
    partnerName: targetName,
    departmentId: partner.departmentId || "",
    grossSalesCentavos: resolvedGross,
    amountCentavos: applied,
    sharePercent: sharePct,
    method: String(method || "GCash").trim().slice(0, 60),
    referenceNumber: String(referenceNumber || `WFP-PAY-${Date.now().toString().slice(-6)}`).trim().slice(0, 80),
    notes: String(notes || "").trim().slice(0, 300),
    triggerType: triggerType === "AUTO_MILESTONE" ? "AUTO_MILESTONE" : "MANUAL",
    status: "PAID",
    processedByUid: uid,
    processedByName: String(actorName || safeRole).slice(0, 80),
    paidAtMillis: cleanPaidMillis,
    paidDateMillis: cleanPaidMillis,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  batch.update(doc(db, "pisowifi_partners", partner.id), {
    liabilityBalanceCentavos: newLiability,
    totalPaidOutCentavos: newPaidOut,
    lastShareAmountCentavos: applied,
    lastSharePercent: sharePct,
    lastShareDateMillis: cleanPaidMillis,
    highRiskStatus: isPartnerHighRisk({
      liabilityBalanceCentavos: newLiability,
      highRiskThresholdCentavos: partner.highRiskThresholdCentavos
    }),
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "notifications")), {
    recipientId: targetCustomerUid,
    title: `Partner Payout Sent (${partner.partnerCode})`,
    body: `Gross ₱${(resolvedGross / 100).toFixed(2)} • Shared ₱${(applied / 100).toFixed(2)} (${sharePct}%) via ${method} sent on ${formatShortDate(cleanPaidMillis)} by ${actorName}.`,
    type: "PARTNER_PAYOUT_PAID",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "PARTNER_PAYOUT_PROCESSED",
    targetType: "PARTNER_PAYOUT",
    targetId: payoutRef.id,
    summary: `Paid ₱${(applied / 100).toFixed(2)} (Gross ₱${(resolvedGross / 100).toFixed(2)}) to ${partner.partnerCode} on ${formatShortDate(cleanPaidMillis)}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
  return payoutRef.id;
}

export async function savePartnerCollector(
  {
    collectorEmail,
    displayName,
    phone = "",
    slotNumber = 1,
    departmentId = "",
    status = "ACTIVE",
    notes = ""
  },
  managerEmail = "",
  actorName = "Partner Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanColEmail = String(collectorEmail || "").trim().toLowerCase();
  if (!cleanColEmail.includes("@")) throw new Error("Enter a valid Google email for the collector.");
  const cleanMgrEmail = String(managerEmail || auth.currentUser?.email || "").trim().toLowerCase();
  if (!cleanMgrEmail.includes("@")) throw new Error("Partner Manager email is required.");
  const cleanName = String(displayName || "").trim().slice(0, 80);
  if (cleanName.length < 2) throw new Error("Collector full name is required.");

  const safeSlot = Number(slotNumber) === 2 ? 2 : 1;
  const colId = normalizeEmailId(cleanColEmail);
  const mgrKey = normalizeEmailId(cleanMgrEmail);
  const slotId = `${mgrKey}_slot_${safeSlot}`;

  const existingSnap = await getDocs(
    query(collection(db, "partner_collectors"), where("managerEmail", "==", cleanMgrEmail))
  );
  const existingDocs = mapSnapshotList(existingSnap);
  const existingCollector = existingDocs.find((c) => c.id === colId);
  if (!existingCollector && existingDocs.length >= MAX_COLLECTORS_PER_PARTNER_MANAGER) {
    throw new Error(`Maximum of ${MAX_COLLECTORS_PER_PARTNER_MANAGER} dedicated collectors per Partner Manager reached. Remove one first.`);
  }
  const slotOccupant = existingDocs.find((c) => Number(c.slotNumber) === safeSlot && c.id !== colId);
  if (slotOccupant) {
    throw new Error(`Staff Slot ${safeSlot} is already assigned to ${slotOccupant.displayName}. Choose the other slot or remove ${slotOccupant.displayName} first.`);
  }

  const safeRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";
  const colRef = doc(db, "partner_collectors", colId);
  const slotRef = doc(db, "partner_collector_slots", slotId);
  const prevSnap = await getDoc(colRef);
  const existingStatus = prevSnap.exists() ? String(prevSnap.data()?.status || "") : String(existingCollector?.status || "");
  const safeStatus = resolveCollectorSaveStatus({
    requestedStatus: status,
    actorRole: safeRole,
    existingStatus
  });

  const batch = writeBatch(db);
  batch.set(slotRef, {
    managerEmail: cleanMgrEmail,
    slotNumber: existingCollector ? Number(existingCollector.slotNumber) || safeSlot : safeSlot,
    collectorEmail: cleanColEmail,
    collectorId: colId,
    updatedAt: serverTimestamp()
  });
  const colPayload = {
    collectorEmail: cleanColEmail,
    displayName: cleanName,
    phone: String(phone || "").trim().slice(0, 30),
    managerEmail: cleanMgrEmail,
    managerUid: existingCollector?.managerUid || uid,
    managerName: String(actorName || "Partner Manager").slice(0, 80),
    slotNumber: existingCollector ? Number(existingCollector.slotNumber) || safeSlot : safeSlot,
    departmentId: String(departmentId || "").trim().slice(0, 128),
    status: safeStatus,
    notes: String(notes || "").trim().slice(0, 300),
    createdBy: existingCollector?.createdBy || uid,
    updatedAt: serverTimestamp()
  };
  if (prevSnap.exists() && prevSnap.data()?.createdAt) {
    colPayload.createdAt = prevSnap.data().createdAt;
    if (prevSnap.data()?.uid) colPayload.uid = prevSnap.data().uid;
  } else {
    colPayload.createdAt = serverTimestamp();
    colPayload.uid = "";
  }
  batch.set(colRef, colPayload, { merge: false });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "PARTNER_COLLECTOR_SAVED",
    targetType: "PARTNER_COLLECTOR",
    targetId: colId,
    summary: `Saved collector ${cleanName} (${cleanColEmail}) on Slot ${colPayload.slotNumber} (${safeStatus}) for ${cleanMgrEmail}`.slice(0, 500),
    createdAt: serverTimestamp()
  });

  if (safeRole !== "ADMIN" && safeStatus === "PENDING") {
    try {
      const adminSnap = await getDocs(
        query(collection(db, "users"), where("role", "in", ["ADMIN", "CO_ADMIN"]))
      );
      adminSnap.docs.slice(0, 10).forEach((admDoc) => {
        batch.set(doc(collection(db, "notifications")), {
          recipientId: admDoc.id,
          title: `Collector Hire Pending Approval: ${cleanName}`.slice(0, 120),
          body: `${actorName} hired ${cleanName} (${cleanColEmail}) for Slot ${colPayload.slotNumber}. Review and approve in Managers & Collectors.`.slice(0, 400),
          type: "PARTNER_COLLECTOR_PENDING",
          relatedJobId: "",
          read: false,
          createdAt: serverTimestamp()
        });
      });
    } catch {
      // Non-fatal if Admin list query is skipped
    }
  }

  await batch.commit();
  return colId;
}

export async function adminApprovePartnerCollector(
  collector,
  newStatus = "ACTIVE",
  actorName = "Admin",
  actorRole = "ADMIN"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!collector?.id) throw new Error("Collector record missing.");
  const targetStatus = ["PENDING", "ACTIVE", "SUSPENDED", "REJECTED"].includes(String(newStatus || "").toUpperCase())
    ? String(newStatus).toUpperCase()
    : "ACTIVE";
  const safeRole = actorRole === "CO_ADMIN" ? "CO_ADMIN" : "ADMIN";
  const colName = String(collector.displayName || collector.collectorEmail || "Collector").slice(0, 80);

  const batch = writeBatch(db);
  batch.update(doc(db, "partner_collectors", collector.id), {
    status: targetStatus,
    updatedAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Admin").slice(0, 80),
    actorRole: safeRole,
    action: targetStatus === "ACTIVE" ? "PARTNER_COLLECTOR_APPROVED" : `PARTNER_COLLECTOR_${targetStatus}`,
    targetType: "PARTNER_COLLECTOR",
    targetId: collector.id,
    summary: `Admin set collector ${colName} (${collector.collectorEmail || collector.id}) to ${targetStatus}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  if (collector.managerUid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: collector.managerUid,
      title: `Collector ${targetStatus === "ACTIVE" ? "Approved" : targetStatus}: ${colName}`.slice(0, 120),
      body: `${actorName} set your Slot ${collector.slotNumber || 1} collector ${colName} to ${targetStatus}.`.slice(0, 400),
      type: targetStatus === "ACTIVE" ? "PARTNER_COLLECTOR_APPROVED" : "PARTNER_COLLECTOR_REJECTED",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  }
  if (collector.uid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: collector.uid,
      title: `Collector Account ${targetStatus === "ACTIVE" ? "Approved" : targetStatus}`.slice(0, 120),
      body:
        targetStatus === "ACTIVE"
          ? "Your PisoWiFi Partner Collector Staff workspace is now active!"
          : `Your Partner Collector status was updated to ${targetStatus} by Admin.`,
      type: targetStatus === "ACTIVE" ? "PARTNER_COLLECTOR_APPROVED" : "PARTNER_COLLECTOR_REJECTED",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
  return targetStatus;
}

export async function deletePartnerCollector(collector, actorName = "Partner Manager", actorRole = "MANAGER") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!collector?.id) throw new Error("Collector record missing.");
  const mgrKey = normalizeEmailId(collector.managerEmail || auth.currentUser?.email || "");
  const slotId = `${mgrKey}_slot_${Number(collector.slotNumber) || 1}`;
  const safeRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";

  const batch = writeBatch(db);
  batch.delete(doc(db, "partner_collectors", collector.id));
  batch.delete(doc(db, "partner_collector_slots", slotId));
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "PARTNER_COLLECTOR_REMOVED",
    targetType: "PARTNER_COLLECTOR",
    targetId: collector.id,
    summary: `Removed collector ${collector.displayName || collector.collectorEmail}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function schedulePartnerCollection(
  { partner, collector, scheduledDateMillis, notes = "" },
  managerEmail = "",
  actorName = "Partner Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!partner?.id) throw new Error("Select a PisoWiFi partner.");
  if (!collector?.collectorEmail) throw new Error("Select one of your assigned collectors.");
  const schedMs = Math.trunc(Number(scheduledDateMillis) || Date.now());
  if (schedMs <= 0) throw new Error("Choose a valid scheduled collection date.");

  const cleanMgrEmail = String(managerEmail || collector.managerEmail || auth.currentUser?.email || "").trim().toLowerCase();
  const sharePct = Math.min(95, Math.max(5, Number(partner.sharePercent ?? 60)));
  const colRef = doc(collection(db, "partner_collections"));
  const safeRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";
  const targetCustomerUid = partner.customerUid || partner.ownerUid || partner.id;

  const batch = writeBatch(db);
  batch.set(colRef, {
    partnerId: partner.id,
    customerUid: targetCustomerUid,
    partnerCode: partner.partnerCode || "",
    partnerName: partner.customerName || partner.ownerName || partner.partnerCode || "Partner",
    cityArea: partner.cityArea || "",
    departmentId: partner.departmentId || "",
    managerEmail: cleanMgrEmail,
    managerUid: uid,
    managerName: String(actorName || "Partner Manager").slice(0, 80),
    collectorUid: collector.uid || "",
    collectorEmail: collector.collectorEmail.toLowerCase(),
    collectorName: collector.displayName || collector.collectorEmail,
    scheduledDateMillis: schedMs,
    collectedDateMillis: 0,
    grossSalesCentavos: 0,
    billsCentavos: 0,
    netCollectibleCentavos: 0,
    sharePercent: sharePct,
    customerShareCentavos: 0,
    status: "SCHEDULED",
    notes: String(notes || `Scheduled coin collection for ${partner.partnerCode}`).trim().slice(0, 500),
    createdByUid: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  if (collector.uid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: collector.uid,
      title: `New Coin Collection Schedule (${partner.partnerCode})`,
      body: `Collect coins from ${partner.customerName || partner.partnerCode} (${partner.cityArea || "Partner Site"}) on ${formatShortDate(schedMs)}.`,
      type: "COLLECTION_SCHEDULED",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  }
  batch.set(doc(collection(db, "notifications")), {
    recipientId: targetCustomerUid,
    title: `Coin Collection Scheduled (${partner.partnerCode})`,
    body: `Collector ${collector.displayName || collector.collectorEmail} is scheduled to collect on ${formatShortDate(schedMs)}.`,
    type: "COLLECTION_SCHEDULED",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "PARTNER_COLLECTION_SCHEDULED",
    targetType: "PARTNER_COLLECTION",
    targetId: colRef.id,
    summary: `Scheduled ${collector.displayName} to collect ${partner.partnerCode} on ${formatShortDate(schedMs)}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
  return colRef.id;
}

export async function submitCollectorCollectionReport(
  {
    partner,
    collectionDoc = null,
    scheduledDateMillis,
    collectedDateMillis = Date.now(),
    grossSalesCentavos,
    billsCentavos = 0,
    sharePercent = null,
    notes = ""
  },
  collectorRecord = null,
  collectorName = "Collector",
  collectorEmail = ""
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!partner?.id) throw new Error("Select a PisoWiFi partner.");
  const gross = Math.trunc(Number(grossSalesCentavos) || 0);
  if (gross <= 0) throw new Error("Gross sales / coins collected must be greater than ₱0.00.");
  const bills = Math.max(0, Math.trunc(Number(billsCentavos) || 0));
  const sharePct = Math.min(95, Math.max(5, Number(sharePercent ?? partner.sharePercent ?? 60)));
  const breakdown = computeCollectionBreakdown({
    grossSalesCentavos: gross,
    billsCentavos: bills,
    sharePercent: sharePct
  });
  const cleanCollectedMs = Math.trunc(Number(collectedDateMillis) || Date.now());
  const cleanSchedMs = Math.trunc(Number(scheduledDateMillis || collectionDoc?.scheduledDateMillis || cleanCollectedMs));
  const cleanColEmail = String(collectorEmail || collectorRecord?.collectorEmail || auth.currentUser?.email || "").trim().toLowerCase();
  const cleanMgrEmail = String(collectionDoc?.managerEmail || collectorRecord?.managerEmail || "").trim().toLowerCase();
  const mgrUid = collectionDoc?.managerUid || collectorRecord?.managerUid || "";
  const targetCustomerUid = partner.customerUid || partner.ownerUid || partner.id;
  const colRef = collectionDoc?.id ? doc(db, "partner_collections", collectionDoc.id) : doc(collection(db, "partner_collections"));
  const logRef = doc(collection(db, "partner_sales_logs"));

  const prevSales = Number(partner.totalSalesCentavos) || 0;
  const prevShare = Number(partner.totalShareCentavos ?? partner.totalEarnedShareCentavos) || 0;
  const newSales = prevSales + gross;
  const newShare = prevShare + breakdown.customerShareCentavos;
  const newLiability = (Number(partner.liabilityBalanceCentavos) || 0) + breakdown.customerShareCentavos;
  const nextTier = computePartnerTier(newSales);
  const highRisk = isPartnerHighRisk({
    ...partner,
    totalSalesCentavos: newSales,
    liabilityBalanceCentavos: newLiability
  });

  const batch = writeBatch(db);
  const colData = {
    partnerId: partner.id,
    customerUid: targetCustomerUid,
    partnerCode: partner.partnerCode || "",
    partnerName: partner.customerName || partner.ownerName || partner.partnerCode || "Partner",
    cityArea: partner.cityArea || "",
    departmentId: partner.departmentId || "",
    managerEmail: cleanMgrEmail,
    managerUid: mgrUid,
    collectorUid: uid,
    collectorEmail: cleanColEmail,
    collectorName: String(collectorName || collectorRecord?.displayName || cleanColEmail).slice(0, 80),
    scheduledDateMillis: cleanSchedMs,
    collectedDateMillis: cleanCollectedMs,
    grossSalesCentavos: gross,
    billsCentavos: bills,
    netCollectibleCentavos: breakdown.netCollectibleCentavos,
    sharePercent: sharePct,
    customerShareCentavos: breakdown.customerShareCentavos,
    status: "COLLECTED",
    notes: String(notes || "").trim().slice(0, 500),
    updatedAt: serverTimestamp()
  };
  if (collectionDoc?.id) {
    batch.update(colRef, colData);
  } else {
    batch.set(colRef, {
      ...colData,
      createdByUid: uid,
      createdAt: serverTimestamp()
    });
  }

  batch.set(logRef, {
    partnerId: partner.id,
    customerUid: targetCustomerUid,
    partnerOwnerUid: targetCustomerUid,
    partnerCode: partner.partnerCode || "",
    departmentId: partner.departmentId || "",
    collectionId: colRef.id,
    grossSalesCentavos: gross,
    billsCentavos: bills,
    sharePercent: sharePct,
    shareEarnedCentavos: breakdown.customerShareCentavos,
    amountCentavos: gross,
    earnedShareCentavos: breakdown.customerShareCentavos,
    sourceType: "COLLECTOR",
    collectorEmail: cleanColEmail,
    collectorName: colData.collectorName,
    scheduledDateMillis: cleanSchedMs,
    collectedDateMillis: cleanCollectedMs,
    logDateMillis: cleanCollectedMs,
    description: `Collector Report (${colData.collectorName}): Gross ₱${(gross / 100).toFixed(2)}, Bills ₱${(bills / 100).toFixed(2)}, Partner Share ${sharePct}% = ₱${(breakdown.customerShareCentavos / 100).toFixed(2)}${notes ? ` • ${notes}` : ""}`.slice(0, 240),
    recordedByUid: uid,
    recordedByName: colData.collectorName,
    createdAt: serverTimestamp()
  });

  batch.update(doc(db, "pisowifi_partners", partner.id), {
    totalSalesCentavos: newSales,
    totalShareCentavos: newShare,
    totalEarnedShareCentavos: newShare,
    liabilityBalanceCentavos: newLiability,
    tier: nextTier,
    highRiskStatus: highRisk,
    lastShareAmountCentavos: breakdown.customerShareCentavos,
    lastSharePercent: sharePct,
    lastShareDateMillis: cleanCollectedMs,
    lastCollectionAtMillis: cleanCollectedMs,
    updatedAt: serverTimestamp()
  });

  batch.set(doc(collection(db, "notifications")), {
    recipientId: targetCustomerUid,
    title: `Coin Collection Reported (${partner.partnerCode})`,
    body: `${colData.collectorName} collected ₱${(gross / 100).toFixed(2)} (Bills ₱${(bills / 100).toFixed(2)}). Your ${sharePct}% share: ₱${(breakdown.customerShareCentavos / 100).toFixed(2)} on ${formatShortDate(cleanCollectedMs)}.`,
    type: "COLLECTION_REPORTED",
    relatedJobId: "",
    read: false,
    createdAt: serverTimestamp()
  });

  if (mgrUid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: mgrUid,
      title: `Collector Report Submitted (${partner.partnerCode})`,
      body: `${colData.collectorName} reported Gross ₱${(gross / 100).toFixed(2)}, Bills ₱${(bills / 100).toFixed(2)}, Share ₱${(breakdown.customerShareCentavos / 100).toFixed(2)} (${sharePct}%) for ${formatShortDate(cleanCollectedMs)}.`,
      type: "COLLECTION_REPORTED",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  }
  await batch.commit();
  return { collectionId: colRef.id, breakdown };
}

export async function resetCustomerPartnerHistory(partner) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  if (!partner?.id) throw new Error("Partner profile not found.");
  await updateDoc(doc(db, "pisowifi_partners", partner.id), {
    customerHistoryResetAtMillis: Date.now(),
    updatedAt: serverTimestamp()
  });
}

export async function resetManagerPartnerHistory(
  {
    partner = null,
    scopedPartners = [],
    salesLogs = [],
    payouts = [],
    collections = [],
    resetCounters = false
  },
  actorName = "Partner Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const targetPartners = partner ? [partner] : (Array.isArray(scopedPartners) ? scopedPartners : []);
  if (targetPartners.length === 0) throw new Error("No partner records selected to reset.");
  const targetIds = new Set(targetPartners.map((p) => p.id));
  const nowMs = Date.now();
  const safeRole = actorRole === "ADMIN" || actorRole === "CO_ADMIN" ? "ADMIN" : "MANAGER";

  const batch = writeBatch(db);
  for (const p of targetPartners) {
    const updatePayload = {
      managerHistoryResetAtMillis: nowMs,
      customerHistoryResetAtMillis: nowMs,
      updatedAt: serverTimestamp()
    };
    if (resetCounters) {
      updatePayload.totalSalesCentavos = 0;
      updatePayload.totalShareCentavos = 0;
      updatePayload.totalEarnedShareCentavos = 0;
      updatePayload.totalPaidOutCentavos = 0;
      updatePayload.liabilityBalanceCentavos = 0;
      updatePayload.lastShareAmountCentavos = 0;
      updatePayload.lastShareDateMillis = 0;
      updatePayload.highRiskStatus = false;
      updatePayload.tier = "BRONZE";
    }
    batch.update(doc(db, "pisowifi_partners", p.id), updatePayload);
  }
  for (const log of Array.isArray(salesLogs) ? salesLogs : []) {
    if (targetIds.has(log.partnerId)) {
      batch.delete(doc(db, "partner_sales_logs", log.id));
    }
  }
  for (const pay of Array.isArray(payouts) ? payouts : []) {
    if (targetIds.has(pay.partnerId)) {
      batch.delete(doc(db, "partner_payouts", pay.id));
    }
  }
  for (const col of Array.isArray(collections) ? collections : []) {
    if (targetIds.has(col.partnerId)) {
      batch.delete(doc(db, "partner_collections", col.id));
    }
  }
  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || safeRole).slice(0, 80),
    actorRole: safeRole,
    action: "PARTNER_HISTORY_RESET",
    targetType: "PISOWIFI_PARTNER",
    targetId: partner ? partner.id : "ALL_SCOPED",
    summary: `Reset partner history (${targetPartners.length} partner${targetPartners.length === 1 ? "" : "s"}, resetCounters=${resetCounters})`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

export async function uploadPartnerDocument(
  partner,
  { title, docType = "AGREEMENT", fileName = "", fileBase64 = "", fileUrl = "" },
  actorName = "Manager",
  actorRole = "MANAGER"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  const cleanTitle = String(title || "").trim().slice(0, 120);
  if (cleanTitle.length < 2) throw new Error("Document title is required.");
  const targetCustomerUid = partner?.customerUid || partner?.ownerUid || uid;
  const safeFileName = String(fileName || `${cleanTitle.toLowerCase().replace(/[^a-z0-9]+/g, "-")}.pdf`).slice(0, 120);
  const ref = doc(collection(db, "partner_documents"));
  await setDoc(ref, {
    partnerId: partner?.id || uid,
    customerUid: targetCustomerUid,
    partnerOwnerUid: targetCustomerUid,
    partnerCode: partner?.partnerCode || "",
    departmentId: partner?.departmentId || "",
    title: cleanTitle,
    docType: String(docType || "AGREEMENT").slice(0, 40),
    fileName: safeFileName,
    fileBase64: String(fileBase64 || "").slice(0, 350000),
    fileUrl: normalizeBrowserUrl(fileUrl),
    uploadedBy: uid,
    uploadedByUid: uid,
    uploadedByName: String(actorName || actorRole).slice(0, 80),
    createdAt: serverTimestamp()
  });
  return ref.id;
}

export async function acceptPartnerAgreement(partner) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  await updateDoc(doc(db, "pisowifi_partners", partner.id), {
    agreementAccepted: true,
    agreementAcceptedAtMillis: Date.now(),
    agreementVersion: "2026-v1",
    updatedAt: serverTimestamp()
  });
}

export async function submitProductReview({ productId, orderId, customerName, rating, comment = "" }) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Sign in with Google first.");
  if (!productId || !orderId) throw new Error("A verified product purchase order is required to review.");
  const cleanRating = Math.min(5, Math.max(1, Math.trunc(Number(rating) || 5)));
  const cleanComment = String(comment || "").trim().slice(0, 1000);
  if (!cleanComment) throw new Error("Please enter your product review comment.");
  const reviewRef = doc(db, "product_reviews", `${orderId}_${uid}`);
  await setDoc(reviewRef, {
    productId: String(productId),
    orderId: String(orderId),
    customerId: uid,
    customerName: String(customerName || auth.currentUser?.displayName || "Verified Customer").trim().slice(0, 80),
    rating: cleanRating,
    comment: cleanComment,
    createdAt: serverTimestamp()
  });
  return reviewRef.id;
}

export async function emitActionableErrorNotification(title, errOrMessage) {
  const uid = auth.currentUser?.uid;
  if (!uid) return;
  try {
    const msg = formatActionableErrorWithNextStep(errOrMessage);
    await setDoc(doc(collection(db, "notifications")), {
      recipientId: uid,
      title: String(title || "Action Required").slice(0, 100),
      body: msg.slice(0, 400),
      type: "ACTIONABLE_ERROR",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  } catch {
    // Ignore notification write errors during offline/auth errors
  }
}

export async function adminSegregatePisoWifiPartner(
  partner,
  {
    assignedManagerEmail = "",
    assignedManagerName = "",
    assignedManagerUid = "",
    branchId = "",
    branchName = "",
    departmentId = "",
    cityArea = ""
  },
  actorName = "Admin",
  actorRole = "ADMIN"
) {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  assertAdminActor(actorRole, "segregate PisoWiFi partners to Partner Managers and branches");
  if (!partner?.id) throw new Error("Select a valid PisoWiFi partner record.");

  const cleanMgrEmail = String(assignedManagerEmail || "").trim().toLowerCase().slice(0, 120);
  const cleanMgrName = String(assignedManagerName || "").trim().slice(0, 80);
  const cleanBranchId = String(branchId || "").trim().slice(0, 80);
  const cleanBranchName = String(branchName || "").trim().slice(0, 100);
  const cleanDeptId = String(departmentId || "").trim().slice(0, 80);
  const cleanArea = String(cityArea || partner.cityArea || "").trim().slice(0, 100);

  const batch = writeBatch(db);
  batch.update(doc(db, "pisowifi_partners", partner.id), {
    assignedManagerEmail: cleanMgrEmail,
    assignedManagerName: cleanMgrName,
    branchId: cleanBranchId,
    branchName: cleanBranchName,
    departmentId: cleanDeptId,
    cityArea: cleanArea,
    updatedAt: serverTimestamp()
  });

  if (assignedManagerUid) {
    batch.set(doc(collection(db, "notifications")), {
      recipientId: String(assignedManagerUid),
      title: `Partner Assigned (${partner.partnerCode || partner.id})`,
      body: `${actorName} assigned PisoWiFi partner ${partner.customerName || partner.ownerName || partner.partnerCode} (${cleanArea || "No area"}${cleanBranchName ? ` • ${cleanBranchName}` : ""}) to your management.`,
      type: "PARTNER_SEGREGATED",
      relatedJobId: "",
      read: false,
      createdAt: serverTimestamp()
    });
  }

  batch.set(doc(collection(db, "audit_logs")), {
    actorId: uid,
    actorName: String(actorName || "Admin").slice(0, 80),
    actorRole: "ADMIN",
    action: "PARTNER_SEGREGATED",
    targetType: "PISOWIFI_PARTNER",
    targetId: partner.id,
    summary: `Assigned partner ${partner.partnerCode || partner.id} -> Mgr: ${cleanMgrEmail || "Unassigned"}, Branch: ${cleanBranchName || cleanBranchId || "None"}`.slice(0, 500),
    createdAt: serverTimestamp()
  });
  await batch.commit();
}

const createdWebVisitorSessionIds = new Set();

export async function upsertVisitorSession({
  sessionId,
  visitorName = "Guest Visitor",
  visitorRole = "GUEST",
  surface = "STOREFRONT",
  activeTab = "",
  cityArea = "",
  language = "en",
  status = "ONLINE",
  deviceSummary = "Web Browser",
  startedAtMillis = Date.now()
} = {}) {
  const cleanId = String(sessionId || "").trim().replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 128);
  if (cleanId.length < 8) return;
  const uid = auth.currentUser?.uid || "";
  const nowMs = Date.now();
  const safeStarted = Math.min(nowMs, Math.max(1, Number(startedAtMillis || nowMs)));
  const allowedRoles = new Set(["GUEST", "CUSTOMER", "TECHNICIAN", "MANAGER", "PARTNER_COLLECTOR", "CO_ADMIN", "ADMIN"]);
  const rawRole = String(visitorRole || "CUSTOMER").trim().toUpperCase();
  const safeRole = !uid ? "GUEST" : allowedRoles.has(rawRole) ? rawRole : "CUSTOMER";
  const safeName = !uid ? "Guest Visitor" : String(visitorName || "WiFast User").trim().slice(0, 80) || "WiFast User";
  const rawStatus = String(status || "ONLINE").trim().toUpperCase();
  const safeStatus = ["ONLINE", "IDLE", "OFFLINE"].includes(rawStatus) ? rawStatus : "ONLINE";
  const docRef = doc(db, "visitor_sessions", cleanId);

  const updatePayload = {
    visitorUid: uid,
    visitorName: safeName,
    visitorRole: safeRole,
    surface: String(surface || "STOREFRONT").trim().slice(0, 60) || "STOREFRONT",
    activeTab: String(activeTab || "").trim().slice(0, 80),
    cityArea: String(cityArea || "").trim().slice(0, 80),
    language: String(language || "en").trim().slice(0, 16) || "en",
    status: safeStatus,
    deviceSummary: String(deviceSummary || "Web Browser").trim().slice(0, 160),
    lastSeenAtMillis: nowMs,
    updatedAt: serverTimestamp()
  };

  const createPayload = {
    ...updatePayload,
    sessionId: cleanId,
    platform: "WEB",
    startedAtMillis: safeStarted,
    createdAt: serverTimestamp()
  };

  if (createdWebVisitorSessionIds.has(cleanId)) {
    try {
      await updateDoc(docRef, updatePayload);
      return;
    } catch (err) {
      if (err?.code === "not-found") {
        await setDoc(docRef, createPayload);
        createdWebVisitorSessionIds.add(cleanId);
        return;
      }
      throw err;
    }
  }

  try {
    await setDoc(docRef, createPayload);
    createdWebVisitorSessionIds.add(cleanId);
  } catch (err) {
    if (err?.code === "permission-denied") {
      await updateDoc(docRef, updatePayload);
      createdWebVisitorSessionIds.add(cleanId);
    } else {
      throw err;
    }
  }
}

export async function adminClearOfflineVisitors(sessions = [], actorRole = "ADMIN") {
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not signed in.");
  assertAdminActor(actorRole, "clear disconnected visitor logs");
  const nowMs = Date.now();
  const list = (Array.isArray(sessions) ? sessions : []).filter(
    (s) => s?.id && getEffectiveVisitorState(s, nowMs) === "OFFLINE"
  );
  for (let i = 0; i < list.length; i += 400) {
    const batch = writeBatch(db);
    list.slice(i, i + 400).forEach((s) => batch.delete(doc(db, "visitor_sessions", s.id)));
    await batch.commit();
  }
  return list.length;
}



