export const FIREBASE_CONFIG = {
  apiKey: "AIzaSyDOZubRBTV3hoGy1cVGMJqhAp3YndotFBw",
  authDomain: "gen-lang-client-0101998663.firebaseapp.com",
  projectId: "gen-lang-client-0101998663",
  storageBucket: "gen-lang-client-0101998663.firebasestorage.app",
  messagingSenderId: "410117741998",
  appId: "1:410117741998:web:d4585abe893b7e53eefc3f"
};

export const FIRESTORE_DATABASE_ID = "ai-studio-android-wifastre-e80bcfbd-4fdf-4d3d-a776-5c66dd291b89";
export const PRIMARY_ADMIN_EMAIL = "a27glenn@gmail.com";
export const APP_INVITE_BASE_URL = "https://wifast-hub.web.app";
export const PRODUCT_SHARE_BASE_URL = "https://wifast-hub.web.app/product";

export {
  SUPPORTED_LANGUAGES,
  STORAGE_LANG_PREF_KEY,
  TRANSLATIONS,
  normalizeLanguageCode,
  translateUi
} from "./i18n.mjs";
import { encodeQrMatrix } from "./qr-encoder.mjs";

export const REPAIR_CATEGORIES = [
  "New Installation",
  "Pisowifi Repair",
  "Tubig Machine Repair",
  "Cellphone Repair",
  "Aircon Repair",
  "Electronics Repair",
  "Computer Repair",
  "Other"
];

export const PRODUCT_CATEGORIES = [
  "PisoWiFi Kits",
  "Coinslots & Timers",
  "Routers & Networking",
  "Tubig Machine Parts",
  "Spare Parts",
  "Tools & Cables",
  "Accessories"
];

export const JOB_STATUS_LABELS = {
  PENDING: "Pending Review",
  OPEN: "Open for Technician",
  ACCEPTED: "Accepted",
  INSPECTION: "Inspection",
  QUOTATION_SUBMITTED: "Quotation Submitted",
  AWAITING_APPROVAL: "Awaiting Approval",
  APPROVED: "Approved",
  IN_PROGRESS: "In Progress",
  AWAITING_PARTS: "Awaiting Parts",
  COMPLETED: "Completed",
  CUSTOMER_CONFIRMED: "Customer Confirmed",
  CLOSED: "Closed",
  CANCELLED: "Cancelled",
  DISPUTED: "Disputed"
};

export const FIELD_TRACKING_LABELS = {
  NONE: "Scheduled",
  ON_THE_WAY: "On the way",
  NEAR_LOCATION: "Near location",
  ARRIVED: "Arrived"
};

export const ORDER_STATUS_LABELS = {
  PENDING: "Pending",
  CONFIRMED: "Confirmed",
  SHIPPED: "On the Way",
  NEAR_LOCATION: "Near Location",
  ARRIVED: "Arrived",
  DELIVERED: "Delivered",
  CANCELLED: "Cancelled"
};

export const CITY_GPS_PRESETS = [
  { label: "Metro Manila", city: "Metro Manila", lat: 14.5995, lng: 120.9842 },
  { label: "Quezon City", city: "Quezon City", lat: 14.676, lng: 121.0437 },
  { label: "Pasig / Ortigas", city: "Pasig / Ortigas", lat: 14.5764, lng: 121.0851 },
  { label: "Cebu City", city: "Cebu City", lat: 10.3157, lng: 123.8854 },
  { label: "Davao City", city: "Davao City", lat: 7.1907, lng: 125.4553 }
];

export const DEVICE_ESTIMATE_CATALOG = [
  {
    deviceType: "New Installation Setup",
    repairCategory: "New Installation",
    issues: [
      {
        issueTitle: "New PisoWiFi / Hotspot Full Setup",
        descriptionHint: "Unboxing, ISP modem bridge, portal setup & coin calibration",
        laborMinCentavos: 90000,
        laborMaxCentavos: 150000,
        partsMinCentavos: 25000,
        partsMaxCentavos: 70000,
        standardTravelCentavos: 20000,
        turnaround: "Half day (2–4 hrs)",
        notes: "Includes outdoor AP mounting, Cat6 run & voucher/coin rate setup."
      },
      {
        issueTitle: "Home / Shop WiFi & LAN Cabling Setup",
        descriptionHint: "Multi-room Cat6 runs, mesh router or CCTV NVR installation",
        laborMinCentavos: 100000,
        laborMaxCentavos: 200000,
        partsMinCentavos: 60000,
        partsMaxCentavos: 160000,
        standardTravelCentavos: 20000,
        turnaround: "Half day (3–5 hrs)",
        notes: "Covers RJ45 termination, PVC molding & speed/coverage verification."
      }
    ]
  },
  {
    deviceType: "PisoWiFi Machine",
    repairCategory: "Pisowifi Repair",
    issues: [
      {
        issueTitle: "No Power / Burnt Power Supply",
        descriptionHint: "Machine won't boot or 12V/5V adapter blew out",
        laborMinCentavos: 50000,
        laborMaxCentavos: 80000,
        partsMinCentavos: 35000,
        partsMaxCentavos: 75000,
        standardTravelCentavos: 15000,
        turnaround: "Same day (1–3 hrs)",
        notes: "Includes 12V/5V buck converter and PSU load check."
      },
      {
        issueTitle: "SD Card Corrupted / Portal Re-flash",
        descriptionHint: "Stuck on boot, captive portal not loading, Ado/LPB image error",
        laborMinCentavos: 45000,
        laborMaxCentavos: 70000,
        partsMinCentavos: 25000,
        partsMaxCentavos: 50000,
        standardTravelCentavos: 15000,
        turnaround: "1–2 hours",
        notes: "Covers Class-10 industrial SD card image flash and license restore."
      },
      {
        issueTitle: "Coinslot Jam / VLAN & Mikrotik Config",
        descriptionHint: "Rejecting new coins, phantom pulse, or connected with no WAN",
        laborMinCentavos: 40000,
        laborMaxCentavos: 85000,
        partsMinCentavos: 15000,
        partsMaxCentavos: 65000,
        standardTravelCentavos: 15000,
        turnaround: "1–3 hours",
        notes: "Includes coinslot calibration/swap, USB-to-LAN test & portal routing."
      }
    ]
  },
  {
    deviceType: "Tubig Machine / Water Vendo",
    repairCategory: "Tubig Machine Repair",
    issues: [
      {
        issueTitle: "Not Dispensing / Pump or Solenoid Fault",
        descriptionHint: "Accepts coins but no water flows or pump hums weakly",
        laborMinCentavos: 45000,
        laborMaxCentavos: 75000,
        partsMinCentavos: 30000,
        partsMaxCentavos: 85000,
        standardTravelCentavos: 15000,
        turnaround: "1–3 hours",
        notes: "Checks 12V diaphragm pump, solenoid valve, and relay timer board."
      },
      {
        issueTitle: "Coinslot Error / Timer Board Reset",
        descriptionHint: "Wrong dispense volume, phantom coins, or dead LED timer",
        laborMinCentavos: 35000,
        laborMaxCentavos: 65000,
        partsMinCentavos: 25000,
        partsMaxCentavos: 70000,
        standardTravelCentavos: 15000,
        turnaround: "1–2 hours",
        notes: "Includes sensor calibration, timer relay tuning & wiring inspection."
      }
    ]
  },
  {
    deviceType: "Cellphone / Smartphone",
    repairCategory: "Cellphone Repair",
    issues: [
      {
        issueTitle: "Cracked LCD / OLED Display Replacement",
        descriptionHint: "Broken touch screen, black display, or ghost touch",
        laborMinCentavos: 50000,
        laborMaxCentavos: 90000,
        partsMinCentavos: 120000,
        partsMaxCentavos: 420000,
        standardTravelCentavos: 15000,
        turnaround: "Same day (1–3 hrs)",
        notes: "Final screen part cost depends on exact phone brand and model."
      },
      {
        issueTitle: "Battery / Charging Port Replacement",
        descriptionHint: "Bloated battery, fast drain, or loose USB-C/Lightning port",
        laborMinCentavos: 40000,
        laborMaxCentavos: 70000,
        partsMinCentavos: 45000,
        partsMaxCentavos: 140000,
        standardTravelCentavos: 15000,
        turnaround: "1–2 hours",
        notes: "Includes sub-board flex check and fast-charging wattage test."
      }
    ]
  },
  {
    deviceType: "Aircon Unit (Split / Window)",
    repairCategory: "Aircon Repair",
    issues: [
      {
        issueTitle: "General Cleaning & Drain Flush",
        descriptionHint: "Weak airflow, water dripping indoors, or musty odor",
        laborMinCentavos: 65000,
        laborMaxCentavos: 120000,
        partsMinCentavos: 0,
        partsMaxCentavos: 20000,
        standardTravelCentavos: 20000,
        turnaround: "1.5–3 hours",
        notes: "Covers pressure-wash coil cleaning, blower disinfection & drain clear."
      },
      {
        issueTitle: "Not Cooling / Capacitor, PCB or Freon Check",
        descriptionHint: "Fan runs warm, outdoor unit trips, or error code blinking",
        laborMinCentavos: 80000,
        laborMaxCentavos: 150000,
        partsMinCentavos: 45000,
        partsMaxCentavos: 240000,
        standardTravelCentavos: 20000,
        turnaround: "2–4 hours",
        notes: "Includes amp draw test, capacitor/thermistor check & refrigerant gauge check."
      }
    ]
  },
  {
    deviceType: "Electronics / CCTV / Printer",
    repairCategory: "Electronics Repair",
    issues: [
      {
        issueTitle: "CCTV No Video / DVR & Printer Service",
        descriptionHint: "Camera offline, ink pad reset, or power board failure",
        laborMinCentavos: 45000,
        laborMaxCentavos: 90000,
        partsMinCentavos: 15000,
        partsMaxCentavos: 85000,
        standardTravelCentavos: 15000,
        turnaround: "1.5–3 hours",
        notes: "Covers BNC/balun replacement, 12V PSU swap, or printhead flush."
      },
      {
        issueTitle: "TV / Inverter / Amplifier Board Repair",
        descriptionHint: "No power, standby blink, or burnt MOSFET/capacitor",
        laborMinCentavos: 60000,
        laborMaxCentavos: 110000,
        partsMinCentavos: 25000,
        partsMaxCentavos: 150000,
        standardTravelCentavos: 15000,
        turnaround: "1–2 days",
        notes: "Component-level soldering and load stress testing."
      }
    ]
  },
  {
    deviceType: "Desktop / Laptop PC",
    repairCategory: "Computer Repair",
    issues: [
      {
        issueTitle: "OS Reformat, Drivers & Tune-Up",
        descriptionHint: "Slow boot, malware, BSOD, or corrupted Windows/Linux",
        laborMinCentavos: 50000,
        laborMaxCentavos: 85000,
        partsMinCentavos: 0,
        partsMaxCentavos: 0,
        standardTravelCentavos: 15000,
        turnaround: "2–3 hours",
        notes: "Includes clean OS install, essential drivers, and thermal check."
      },
      {
        issueTitle: "No Display / RAM, SSD or PSU Swap",
        descriptionHint: "PC powers on with no display or failing storage drive",
        laborMinCentavos: 55000,
        laborMaxCentavos: 95000,
        partsMinCentavos: 90000,
        partsMaxCentavos: 280000,
        standardTravelCentavos: 15000,
        turnaround: "Same day (2–4 hrs)",
        notes: "Hardware diagnostics plus SSD/RAM/PSU component installation."
      }
    ]
  },
  {
    deviceType: "Other Technical Device",
    repairCategory: "Other",
    issues: [
      {
        issueTitle: "On-Site Inspection & Diagnostics",
        descriptionHint: "General electronic, POS, or smart device troubleshooting",
        laborMinCentavos: 45000,
        laborMaxCentavos: 85000,
        partsMinCentavos: 0,
        partsMaxCentavos: 50000,
        standardTravelCentavos: 15000,
        turnaround: "1–2 hours",
        notes: "Final parts quote submitted before chargeable repair begins."
      },
      {
        issueTitle: "Preventive Maintenance & Calibration",
        descriptionHint: "Cleaning, firmware backup & surge protection check",
        laborMinCentavos: 50000,
        laborMaxCentavos: 90000,
        partsMinCentavos: 10000,
        partsMaxCentavos: 35000,
        standardTravelCentavos: 15000,
        turnaround: "1.5–2.5 hours",
        notes: "Includes full diagnostic checklist and post-service testing."
      }
    ]
  }
];

export const FAQ_ITEMS = [
  {
    id: "cross_platform_sync",
    topic: "Accounts & Safety",
    question: "Can I sign in with the same account on Android and Web?",
    answer:
      "Yes! Sign in with Google using the exact same Google account on Android and Web. All repair bookings, quotations, invoices, marketplace orders, alerts, and affiliate commissions sync in real time."
  },
  {
    id: "booking_cost_estimator",
    topic: "Booking & Quotes",
    question: "How do I book a repair and check estimated service costs?",
    answer:
      "Open Cost Estimator or New Repair Request to choose your device type and issue. You will see standard PH labor, parts, and travel ranges upfront before submitting your booking."
  },
  {
    id: "invoice_extra_parts",
    topic: "Invoices & Payment",
    question: "How does the Customer Invoice work if extra replacement parts are needed?",
    answer:
      "Once an approved quotation is active, your Customer Invoice (#INV-...) appears inside the Job Order screen. If extra replacement parts or custom discounts apply, the invoice updates transparently with itemized totals."
  },
  {
    id: "payment_verification",
    topic: "Invoices & Payment",
    question: "What payment methods are accepted and how are receipts verified?",
    answer:
      "WiFast Repair Hub supports Cash, GCash, and Bank Transfer. Open any repair job with an invoice, click Record Payment, enter the reference number and upload an optional receipt photo for admin verification."
  },
  {
    id: "pisowifi_troubleshooting",
    topic: "Troubleshooting",
    question: "PisoWiFi: Captive portal not loading, stuck on boot, or rejecting coins?",
    answer:
      "Check that the 12V/5V power supply indicator is steady and the LAN cable to your ISP modem is seated. Avoid unplugging Orange Pi while active to protect the SD card; book a Pisowifi Repair if issues persist.",
    relatedCategory: "Pisowifi Repair"
  },
  {
    id: "tubig_machine_troubleshooting",
    topic: "Troubleshooting",
    question: "Tubig Machine: Accepts coins but does not dispense water?",
    answer:
      "Confirm the main water valve is open and the coinslot power switch is enabled. A humming pump with no flow typically indicates a clogged check valve, solenoid, or diaphragm pump fault.",
    relatedCategory: "Tubig Machine Repair"
  },
  {
    id: "aircon_troubleshooting",
    topic: "Troubleshooting",
    question: "Aircon: Unit blows warm air or drips water indoors?",
    answer:
      "Clean removable dust filters and confirm Cool mode (18–23°C). Indoor dripping usually means a clogged drain line, while warm air points to capacitor, thermistor, or refrigerant service.",
    relatedCategory: "Aircon Repair"
  },
  {
    id: "computer_electronics_troubleshooting",
    topic: "Troubleshooting",
    question: "Computer & Electronics: PC powers on with no display, or CCTV offline?",
    answer:
      "Disconnect external USB hubs and verify display cables or 12V CCTV adapters. Avoid opening high-voltage power supplies yourself and book a Computer or Electronics Repair.",
    relatedCategory: "Computer Repair"
  }
];

export function formatCentavos(centavos) {
  const safe = Number.isFinite(Number(centavos)) ? Number(centavos) : 0;
  const pesos = safe / 100;
  return `₱${pesos.toLocaleString("en-PH", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })}`;
}

export function parsePesosToCentavos(input) {
  const cleaned = String(input ?? "").trim().replace(/,/g, "").replace(/₱/g, "");
  if (!cleaned) return 0;
  const val = Number(cleaned);
  if (!Number.isFinite(val) || val < 0) return -1;
  return Math.round(val * 100);
}

export function calculateCommissionBreakdown({
  laborCentavos = 0,
  partsCentavos = 0,
  travelCentavos = 0,
  otherCentavos = 0,
  commissionRatePercent = 20,
  discountCentavos = 0
}) {
  const safeLabor = Math.max(0, Math.trunc(laborCentavos));
  const safeParts = Math.max(0, Math.trunc(partsCentavos));
  const safeTravel = Math.max(0, Math.trunc(travelCentavos));
  const safeOther = Math.max(0, Math.trunc(otherCentavos));
  const safeRate = Math.min(50, Math.max(0, Math.trunc(commissionRatePercent)));

  const gross = safeLabor + safeParts + safeTravel + safeOther;
  const appliedDiscount = Math.min(gross, Math.max(0, Math.trunc(discountCentavos)));
  const totalCustomerChargeCentavos = Math.max(0, gross - appliedDiscount);
  const commissionCentavos = Math.floor((safeLabor * safeRate) / 100);
  const technicianLaborEarningsCentavos = safeLabor - commissionCentavos;
  const technicianTotalPayableCentavos = Math.max(0, totalCustomerChargeCentavos - commissionCentavos);

  return {
    laborCentavos: safeLabor,
    partsCentavos: safeParts,
    travelCentavos: safeTravel,
    otherCentavos: safeOther,
    discountCentavos: appliedDiscount,
    totalCustomerChargeCentavos,
    commissionRatePercent: safeRate,
    commissionCentavos,
    technicianLaborEarningsCentavos,
    technicianTotalPayableCentavos
  };
}

export function calculateDeliveryFeeCentavos(distanceKm, baseFeeCentavos, perKmFeeCentavos) {
  const safeKm = Math.max(0, Math.trunc(Number(distanceKm) || 0));
  const safeBase = Math.max(0, Math.trunc(Number(baseFeeCentavos) || 0));
  const safePerKm = Math.max(0, Math.trunc(Number(perKmFeeCentavos) || 0));
  if (safeKm === 0 && safeBase === 0) return 0;
  return safeBase + safeKm * safePerKm;
}

export function calculateOrderTotalCentavos(unitPriceCentavos, quantity, deliveryFeeCentavos, discountCentavos = 0) {
  const safePrice = Math.max(0, Math.trunc(Number(unitPriceCentavos) || 0));
  const safeQty = Math.max(1, Math.trunc(Number(quantity) || 1));
  const safeFee = Math.max(0, Math.trunc(Number(deliveryFeeCentavos) || 0));
  const gross = safePrice * safeQty + safeFee;
  const safeDiscount = Math.min(gross, Math.max(0, Math.trunc(Number(discountCentavos) || 0)));
  return Math.max(0, gross - safeDiscount);
}

export function normalizeEmailId(email) {
  return String(email || "")
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9_-]/g, "_");
}

const LEGACY_HOSTING_ORIGIN_RE =
  /^https?:\/\/gen-lang-client-0101998663\.(web\.app|firebaseapp\.com)(?=\/|$|\?|#)/i;

export function normalizeBrowserUrl(rawUrl, fallback = APP_INVITE_BASE_URL) {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed) return fallback;
  const withScheme = /^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;
  return withScheme.replace(LEGACY_HOSTING_ORIGIN_RE, APP_INVITE_BASE_URL);
}

export function generateAffiliateCodeForUid(uid) {
  const cleaned = String(uid || "").replace(/[^a-zA-Z0-9]/g, "").toUpperCase();
  const body = (cleaned.slice(0, 8) || "WIFAST").padEnd(6, "0");
  return `WF${body}`;
}

export function extractReferralCodeFromInput(rawInput) {
  const trimmed = String(rawInput || "").trim();
  if (!trimmed) return "";
  let segment = trimmed;
  const idx = trimmed.toLowerCase().indexOf("ref=");
  if (idx >= 0) {
    segment = trimmed.slice(idx + 4).split("&")[0].split("#")[0].trim();
  }
  return segment.replace(/[^a-zA-Z0-9]/g, "").toUpperCase().slice(0, 20);
}

export function buildAffiliateInviteLink({
  code,
  targetType = "APP_DOWNLOAD",
  customAppBaseUrl = APP_INVITE_BASE_URL,
  customProductBaseUrl = PRODUCT_SHARE_BASE_URL,
  productId = ""
}) {
  const appBase = normalizeBrowserUrl(customAppBaseUrl, APP_INVITE_BASE_URL).replace(/\/+$/, "");
  const prodBase = normalizeBrowserUrl(customProductBaseUrl, PRODUCT_SHARE_BASE_URL).replace(/\/+$/, "");
  const normalized = extractReferralCodeFromInput(code);
  if (!normalized) {
    return targetType === "PRODUCT_ORDER" ? prodBase : appBase;
  }
  const sepApp = appBase.includes("?") ? "&" : "?";
  const sepProd = prodBase.includes("?") ? "&" : "?";
  if (targetType === "PRODUCT_ORDER") {
    return productId.trim()
      ? `${prodBase}${sepProd}id=${encodeURIComponent(productId.trim())}&ref=${normalized}&type=product`
      : `${prodBase}${sepProd}ref=${normalized}&type=product`;
  }
  if (targetType === "REPAIR_JOB") {
    return `${appBase}${sepApp}ref=${normalized}&type=repair`;
  }
  return `${appBase}${sepApp}ref=${normalized}`;
}

export function estimateServiceCost(deviceType, issueTitle) {
  const cat = DEVICE_ESTIMATE_CATALOG.find((c) => c.deviceType === deviceType) || DEVICE_ESTIMATE_CATALOG[0];
  const issue = cat.issues.find((i) => i.issueTitle === issueTitle) || cat.issues[0];
  const totalMinCentavos = issue.laborMinCentavos + issue.partsMinCentavos + issue.standardTravelCentavos;
  const totalMaxCentavos = issue.laborMaxCentavos + issue.partsMaxCentavos + issue.standardTravelCentavos;
  return {
    deviceType: cat.deviceType,
    repairCategory: cat.repairCategory,
    issueTitle: issue.issueTitle,
    descriptionHint: issue.descriptionHint,
    laborMinCentavos: issue.laborMinCentavos,
    laborMaxCentavos: issue.laborMaxCentavos,
    partsMinCentavos: issue.partsMinCentavos,
    partsMaxCentavos: issue.partsMaxCentavos,
    standardTravelCentavos: issue.standardTravelCentavos,
    totalMinCentavos,
    totalMaxCentavos,
    turnaround: issue.turnaround,
    notes: issue.notes
  };
}

export function validateRepairRequestInput({
  deviceModel,
  problemDescription,
  cityArea,
  fullAddress,
  contactPhone
}) {
  if (!String(deviceModel || "").trim()) return "Device or equipment info is required.";
  if (String(problemDescription || "").trim().length < 5) {
    return "Please describe the problem (at least 5 characters).";
  }
  if (String(cityArea || "").trim().length < 2) return "City / Barangay area is required.";
  if (String(fullAddress || "").trim().length < 3) return "Complete address is required.";
  if (String(contactPhone || "").trim().length < 5) return "Valid contact phone number is required.";
  return null;
}

export function validateProductOrderInput({
  product,
  quantity,
  contactPhone,
  deliveryAddress,
  cityArea
}) {
  if (!product || !product.active) return "This product is currently unavailable.";
  const qty = Number(quantity) || 0;
  if (qty < 1 || qty > 1000) return "Order quantity must be between 1 and 1000.";
  if (qty > (Number(product.stockCount) || 0)) {
    return `Only ${product.stockCount || 0} ${product.unitLabel || "piece"}(s) left in stock.`;
  }
  if (String(contactPhone || "").trim().length < 5) return "Valid contact phone number is required.";
  if (String(deliveryAddress || "").trim().length < 3) return "Delivery address is required.";
  if (String(cityArea || "").trim().length < 2) return "City / Area is required.";
  return null;
}

export function computeNewRatingAverage(prevAvg, prevCount, newRating) {
  const safeCount = Math.max(0, Number(prevCount) || 0);
  const safeAvg = Number(prevAvg) || 0;
  const nextCount = safeCount + 1;
  const nextAvg = (safeAvg * safeCount + Number(newRating)) / nextCount;
  return { ratingAvg: Number(nextAvg.toFixed(4)), ratingCount: nextCount };
}

export const BEEP_PRESETS = {
  CLASSIC_BEEP: { label: "Classic Beep (880 Hz • Once)", freqHz: 880, durationMs: 280, repeat: 1 },
  DOUBLE_ALERT: { label: "Dispatch Ping (1040 Hz • Once)", freqHz: 1040, durationMs: 220, repeat: 1 },
  CHIME: { label: "Soft Chime (660 Hz • Once)", freqHz: 660, durationMs: 320, repeat: 1 },
  URGENT_BUZZ: { label: "Urgent Alert (1320 Hz • Once)", freqHz: 1320, durationMs: 260, repeat: 1 },
  SOFT_PING: { label: "Gentle Ping (520 Hz • Once)", freqHz: 520, durationMs: 220, repeat: 1 },
  CUSTOM: { label: "Custom Single Alert (Once)", freqHz: 880, durationMs: 280, repeat: 1 }
};

export const DEFAULT_BEEP_CONFIG = {
  enabled: true,
  preset: "CLASSIC_BEEP",
  freqHz: 880,
  durationMs: 280,
  repeat: 1,
  volume: 80
};

export function normalizeBeepConfig(settings = null) {
  const presetRaw = String(settings?.notificationBeepPreset || DEFAULT_BEEP_CONFIG.preset).toUpperCase();
  const preset = BEEP_PRESETS[presetRaw] ? presetRaw : DEFAULT_BEEP_CONFIG.preset;
  const base = BEEP_PRESETS[preset] || BEEP_PRESETS.CLASSIC_BEEP;
  const enabled = settings?.notificationBeepEnabled !== false;
  const rawFreq = Number(settings?.notificationBeepFreqHz);
  const rawDur = Number(settings?.notificationBeepDurationMs);
  const rawVol = Number(settings?.notificationBeepVolume);

  const freqHz = Number.isFinite(rawFreq) && rawFreq > 0
    ? Math.min(2400, Math.max(220, Math.trunc(rawFreq)))
    : base.freqHz;
  const durationMs = Number.isFinite(rawDur) && rawDur > 0
    ? Math.min(1500, Math.max(80, Math.trunc(rawDur)))
    : base.durationMs;
  // Strict 1-time-only sound alert: never repeat automatically.
  const repeat = 1;
  const volume = Number.isFinite(rawVol) && rawVol >= 10
    ? Math.min(100, Math.max(10, Math.trunc(rawVol)))
    : DEFAULT_BEEP_CONFIG.volume;

  return {
    enabled,
    preset,
    freqHz: preset === "CUSTOM" ? freqHz : (Number.isFinite(rawFreq) && rawFreq > 0 ? freqHz : base.freqHz),
    durationMs: preset === "CUSTOM" ? durationMs : (Number.isFinite(rawDur) && rawDur > 0 ? durationMs : base.durationMs),
    repeat,
    volume
  };
}

export function resolveRepairStage(job = {}) {
  const status = String(job?.status || "PENDING").toUpperCase();
  const track = String(job?.fieldTrackingStatus || "").toUpperCase();

  if (status === "CANCELLED") {
    return {
      stageKey: "CANCELLED",
      label: "Cancelled",
      badgeClass: "repair-stage-badge--cancelled",
      stageClass: "stage-cancelled",
      stepIndex: -1
    };
  }
  if (status === "DISPUTED") {
    return {
      stageKey: "DISPUTED",
      label: "Disputed",
      badgeClass: "repair-stage-badge--disputed",
      stageClass: "stage-disputed",
      stepIndex: 1
    };
  }
  if (["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(status)) {
    return {
      stageKey: "COMPLETED",
      label: "Completed",
      badgeClass: "repair-stage-badge--completed",
      stageClass: "stage-completed",
      stepIndex: 2
    };
  }
  if (
    [
      "ACCEPTED",
      "INSPECTION",
      "QUOTATION_SUBMITTED",
      "AWAITING_APPROVAL",
      "APPROVED",
      "IN_PROGRESS",
      "AWAITING_PARTS",
      "ON_THE_WAY"
    ].includes(status) ||
    ["ON_THE_WAY", "NEAR_LOCATION", "ARRIVED"].includes(track)
  ) {
    let subLabel = "Ongoing";
    if (track === "ARRIVED") subLabel = "Ongoing • Tech Arrived";
    else if (track === "NEAR_LOCATION") subLabel = "Ongoing • Near You";
    else if (track === "ON_THE_WAY" || status === "ON_THE_WAY") subLabel = "Ongoing • Tech En Route";
    else if (status === "QUOTATION_SUBMITTED" || status === "AWAITING_APPROVAL") subLabel = "Ongoing • Quote Ready";
    else if (status === "AWAITING_PARTS") subLabel = "Ongoing • Awaiting Parts";
    else if (status === "APPROVED") subLabel = "Ongoing • Approved";

    return {
      stageKey: "ONGOING",
      label: subLabel,
      badgeClass: "repair-stage-badge--ongoing",
      stageClass: "stage-ongoing",
      stepIndex: 1
    };
  }
  return {
    stageKey: "PENDING",
    label: status === "TECH_ACCEPTED_PENDING_MANAGER"
      ? "Pending Manager Approval"
      : status === "OPEN"
      ? "Pending Technician"
      : "Pending",
    badgeClass: "repair-stage-badge--pending",
    stageClass: "stage-pending",
    stepIndex: 0
  };
}

export function sortTechniciansOnlineFirst(technicians = []) {
  return [...(Array.isArray(technicians) ? technicians : [])].sort((a, b) => {
    const aOnline = a?.isOnline ? 1 : 0;
    const bOnline = b?.isOnline ? 1 : 0;
    if (aOnline !== bOnline) return bOnline - aOnline;
    const ratingDiff = (Number(b?.ratingAvg) || 0) - (Number(a?.ratingAvg) || 0);
    if (Math.abs(ratingDiff) > 0.01) return ratingDiff;
    return String(a?.displayName || "").localeCompare(String(b?.displayName || ""));
  });
}

export function normalizeBannerLinkUrl(raw) {
  const cleaned = String(raw || "").trim();
  if (!cleaned) return "";
  if (/^https?:\/\//i.test(cleaned)) return cleaned.slice(0, 400);
  if (/^[a-z0-9.-]+\.[a-z]{2,}(\/.*)?$/i.test(cleaned)) {
    return `https://${cleaned}`.slice(0, 400);
  }
  return "";
}

export const TIME_SLOTS = [
  "Morning (8:00 AM - 12:00 PM)",
  "Afternoon (1:00 PM - 5:00 PM)",
  "Evening (5:00 PM - 8:00 PM)",
  "Flexible (Morning / Afternoon)"
];

const ACCOUNT_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

export function generateAccountNumberForUid(uid) {
  const cleanUid = String(uid || "WIFAST").trim() || "WIFAST";
  let h1 = 2166136261;
  let h2 = 0x811c9dc5;
  for (let i = 0; i < cleanUid.length; i++) {
    const code = cleanUid.charCodeAt(i);
    h1 ^= code;
    h1 = Math.imul(h1, 16777619) >>> 0;
    h2 = (Math.imul(h2, 31) + code + i) >>> 0;
  }
  let suffix = "";
  let mixed = (BigInt(h1) << 32n) | BigInt(h2);
  for (let i = 0; i < 6; i++) {
    const idx = Number(mixed % BigInt(ACCOUNT_ALPHABET.length));
    suffix += ACCOUNT_ALPHABET[idx];
    mixed = mixed / BigInt(ACCOUNT_ALPHABET.length) + BigInt((h1 >> (i * 4)) & 0xf);
  }
  return `WFA-${suffix}`;
}

export function normalizePhoneToE164(raw) {
  const trimmed = String(raw || "").trim();
  if (!trimmed) return "";
  const digits = trimmed.replace(/[^0-9+]/g, "");
  if (!digits) return "";
  if (digits.startsWith("+")) {
    return digits.length >= 8 && digits.length <= 16 ? digits : "";
  }
  if (digits.startsWith("09") && digits.length === 11) {
    return `+63${digits.slice(1)}`;
  }
  if (digits.startsWith("9") && digits.length === 10) {
    return `+63${digits}`;
  }
  if (digits.startsWith("63") && digits.length >= 11 && digits.length <= 13) {
    return `+${digits}`;
  }
  if (digits.startsWith("0") && digits.length >= 10) {
    return `+63${digits.slice(1)}`;
  }
  return digits.length >= 7 ? `+${digits}` : "";
}

export const TECH_REWARD_POINTS = {
  REPAIR_COMPLETED: 50,
  DELIVERY_COMPLETED: 30,
  FIVE_STAR_REVIEW: 25,
  FOUR_STAR_REVIEW: 10
};

export function tierForPoints(points) {
  const safe = Math.max(0, Math.trunc(Number(points) || 0));
  if (safe >= 500) return "PLATINUM";
  if (safe >= 250) return "GOLD";
  if (safe >= 100) return "SILVER";
  return "BRONZE";
}

export function badgeLabel(code) {
  const map = {
    FIRST_COMPLETION: "First Repair Completed",
    FIRST_REPAIR: "First Repair Completed",
    RISING_STAR_100: "Rising Star (100+ pts)",
    TOP_PRO_250: "Top Pro (250+ pts)",
    ELITE_LEGEND_500: "Elite Legend (500+ pts)",
    FIVE_REPAIRS: "5+ Completed Jobs",
    TEN_REPAIRS: "10+ Completed Jobs",
    TWENTY_FIVE_REPAIRS: "25+ Master Tech",
    FIVE_STAR_PRO: "5-Star Customer Choice",
    FAST_COURIER: "Marketplace Delivery Ace"
  };
  return map[String(code || "").toUpperCase()] || String(code || "Reward Badge");
}

export function computeTechRewardUpdate({
  currentPoints = 0,
  existingBadges = [],
  deltaPoints = 0,
  isJobCompletion = false,
  isDeliveryCompletion = false,
  isFiveStarReview = false,
  completedCount = 0
} = {}) {
  const safeCurrent = Math.max(0, Math.trunc(Number(currentPoints) || 0));
  const safeDelta = Math.max(0, Math.trunc(Number(deltaPoints) || 0));
  const rewardPoints = safeCurrent + safeDelta;
  const rewardTier = tierForPoints(rewardPoints);
  const badgeSet = new Set(Array.isArray(existingBadges) ? existingBadges.filter(Boolean) : []);
  if (isJobCompletion) {
    badgeSet.add("FIRST_COMPLETION");
    if (completedCount >= 5) badgeSet.add("FIVE_REPAIRS");
    if (completedCount >= 10) badgeSet.add("TEN_REPAIRS");
    if (completedCount >= 25) badgeSet.add("TWENTY_FIVE_REPAIRS");
  }
  if (isDeliveryCompletion) {
    badgeSet.add("FAST_COURIER");
  }
  if (isFiveStarReview) {
    badgeSet.add("FIVE_STAR_PRO");
  }
  if (rewardPoints >= 100) badgeSet.add("RISING_STAR_100");
  if (rewardPoints >= 250) badgeSet.add("TOP_PRO_250");
  if (rewardPoints >= 500) badgeSet.add("ELITE_LEGEND_500");
  return {
    rewardPoints,
    rewardTier,
    rewardBadges: Array.from(badgeSet)
  };
}

export const MANAGER_TYPE_LABELS = {
  OPERATIONS: "Operations Manager",
  PISOWIFI_PARTNER: "PisoWiFi Partner Manager"
};

export function resolveManagerType(record = {}) {
  const raw = String(record?.managerType || "").trim().toUpperCase();
  return raw === "PISOWIFI_PARTNER" ? "PISOWIFI_PARTNER" : "OPERATIONS";
}

function getDeptCategories(dept = {}) {
  if (Array.isArray(dept.serviceCategories) && dept.serviceCategories.length > 0) {
    return dept.serviceCategories;
  }
  if (Array.isArray(dept.categories) && dept.categories.length > 0) {
    return dept.categories;
  }
  return [];
}

export function doesManagerControlJobDepartment(managerEmail, isAdmin, job, departments = []) {
  if (isAdmin) return true;
  const list = (Array.isArray(departments) ? departments : []).filter((d) => d && d.active !== false);
  if (list.length === 0) return true;
  const cleanEmail = String(managerEmail || "").trim().toLowerCase();
  if (!cleanEmail) return false;

  const jobDeptId = String(job?.departmentId || "").trim();
  const jobCat = String(job?.category || "").trim().toLowerCase();

  const matchingDepts = list.filter((dept) => {
    if (jobDeptId && dept.id === jobDeptId) return true;
    if (jobDeptId && dept.id !== jobDeptId) return false;
    const cats = getDeptCategories(dept);
    return cats.some((c) => {
      const lc = String(c || "").trim().toLowerCase();
      return lc === "all" || (jobCat && lc === jobCat);
    });
  });

  if (matchingDepts.length > 0) {
    return matchingDepts.some(
      (dept) =>
        Array.isArray(dept.managerEmails) &&
        dept.managerEmails.some((e) => String(e || "").trim().toLowerCase() === cleanEmail)
    );
  }

  // Fallback: if jobDeptId was set to an ID not found in active depts, still allow category match
  if (jobDeptId) {
    const catMatches = list.filter((dept) => {
      const cats = getDeptCategories(dept);
      return cats.some((c) => {
        const lc = String(c || "").trim().toLowerCase();
        return lc === "all" || (jobCat && lc === jobCat);
      });
    });
    if (catMatches.length > 0) {
      return catMatches.some(
        (dept) =>
          Array.isArray(dept.managerEmails) &&
          dept.managerEmails.some((e) => String(e || "").trim().toLowerCase() === cleanEmail)
      );
    }
  }

  const anyDeptHasManagers = list.some((d) => Array.isArray(d.managerEmails) && d.managerEmails.length > 0);
  if (!anyDeptHasManagers) return true;
  return false;
}

export function getDepartmentScopedTechnicians(
  allTechs = [],
  job = {},
  managerEmail = "",
  isAdmin = false,
  departments = []
) {
  const list = Array.isArray(allTechs) ? allTechs : [];
  if (isAdmin) return sortTechniciansOnlineFirst(list);
  if (!doesManagerControlJobDepartment(managerEmail, false, job, departments)) {
    return [];
  }

  const depts = (Array.isArray(departments) ? departments : []).filter((d) => d && d.active !== false);
  const cleanEmail = String(managerEmail || "").trim().toLowerCase();
  const jobDeptId = String(job?.departmentId || "").trim();
  const jobCat = String(job?.category || "").trim().toLowerCase();

  let controlledMatchingDepts = depts.filter((dept) => {
    const isMine =
      Array.isArray(dept.managerEmails) &&
      dept.managerEmails.some((e) => String(e || "").trim().toLowerCase() === cleanEmail);
    if (!isMine) return false;
    if (jobDeptId && dept.id === jobDeptId) return true;
    if (jobDeptId) return false;
    const cats = getDeptCategories(dept);
    return cats.some((c) => {
      const lc = String(c || "").trim().toLowerCase();
      return lc === "all" || (jobCat && lc === jobCat);
    });
  });

  if (controlledMatchingDepts.length === 0 && jobDeptId) {
    controlledMatchingDepts = depts.filter((dept) => {
      const isMine =
        Array.isArray(dept.managerEmails) &&
        dept.managerEmails.some((e) => String(e || "").trim().toLowerCase() === cleanEmail);
      if (!isMine) return false;
      const cats = getDeptCategories(dept);
      return cats.some((c) => {
        const lc = String(c || "").trim().toLowerCase();
        return lc === "all" || (jobCat && lc === jobCat);
      });
    });
  }

  // If any controlled matching dept has empty technicianIds, all techs are allowed for that open dept
  if (controlledMatchingDepts.some((d) => !Array.isArray(d.technicianIds) || d.technicianIds.length === 0)) {
    return sortTechniciansOnlineFirst(list);
  }

  const allowedIds = new Set();
  for (const d of controlledMatchingDepts) {
    for (const tid of d.technicianIds || []) {
      if (tid) allowedIds.add(String(tid));
    }
  }

  const filtered =
    allowedIds.size > 0
      ? list.filter((t) => allowedIds.has(String(t.uid || t.techId || t.id || "")))
      : list;

  return sortTechniciansOnlineFirst(filtered);
}

export function filterOpenJobsForTechnician(openJobs = [], techUid = "", departments = []) {
  const jobs = Array.isArray(openJobs) ? openJobs : [];
  const uid = String(techUid || "").trim();
  const activeDepts = (Array.isArray(departments) ? departments : []).filter((d) => d && d.active !== false);
  if (activeDepts.length === 0) return jobs;

  return jobs.filter((job) => {
    const jobDeptId = String(job?.departmentId || "").trim();
    const jobCat = String(job?.category || "").trim().toLowerCase();
    const matchingDepts = jobDeptId
      ? activeDepts.filter((d) => d.id === jobDeptId)
      : activeDepts.filter((d) =>
          getDeptCategories(d).some((c) => {
            const lc = String(c || "").trim().toLowerCase();
            return lc === "all" || (jobCat && lc === jobCat);
          })
        );
    if (matchingDepts.length === 0) return true;
    if (uid && String(job?.requestedTechnicianId || "").trim() === uid) return true;
    return matchingDepts.some((d) => {
      const tids = Array.isArray(d.technicianIds) ? d.technicianIds.filter(Boolean).map(String) : [];
      return tids.length === 0 || (uid && tids.includes(uid));
    });
  });
}

export const AI_UNKNOWN_FALLBACK = "Sorry, it's not in my system.";

export const MANAGER_WORKFLOW_FAQS = [
  {
    q: "1. How do customer repair requests reach my Department?",
    a: "When a customer enters a city or branch name (e.g., Lapu-Lapu City), the system automatically matches active Departments covering that area/category and routes NEW_JOB_PENDING alerts only to that Department's Operations Managers."
  },
  {
    q: "2. How does the Open for Techs -> Tech Claim -> Approve Claim flow work?",
    a: "Click 'Open for Techs' on a Pending Review job so approved Technicians in your Department can request a claim. Once a technician requests a claim, click 'Approve Claim' (or 'Decline Claim') to assign the job and unlock customer contact details."
  },
  {
    q: "3. How do I edit a job order, schedule status, or remarks?",
    a: "Click 'Edit' on any job card in Repair Dispatch to open the Job Info & Remarks pop-up. Update Device Model, City/Area, Department, Schedule Status, Delay Remarks, or Latest Notes, then save."
  },
  {
    q: "4. When can a job be marked Completed?",
    a: "Both Operations Managers/Admins and the assigned Technician can mark a job Completed—even if a quotation is awaiting customer approval—once the work is finished."
  }
];

export const PARTNER_MANAGER_WORKFLOW_FAQS = [
  {
    q: "1. What can a PisoWiFi Partner Manager manage?",
    a: "PisoWiFi Partner Managers exclusively oversee PisoWiFi Business Partners, Partner Departments, Machine Maintenance QR codes, Sales Logs, Liability High-Risk alerts, Revenue Performance charts, and Partner Payouts."
  },
  {
    q: "2. How do Revenue Share, Liability & Auto-Payouts work?",
    a: "Logging gross sales adds the partner's configured share percentage to Earned Share and Liability Balance. Exceeding the High-Risk threshold flags the partner so you can process manual or milestone payouts."
  },
  {
    q: "3. How are QR Machine codes used for maintenance?",
    a: "Open a Partner and generate or download their unique PNG Machine QR code (WFP-XXXXXX). Technicians and customers can scan that QR code when booking preventive maintenance or repair requests."
  }
];

export const TECHNICIAN_WORKFLOW_FAQS = [
  {
    q: "1. How do I claim a job from the Open Jobs Board?",
    a: "Open 'Open Jobs Board', review available jobs routed to your department/area, and click 'Accept / Request Claim'. Your claim becomes PENDING Manager/Admin approval; once approved, it appears under 'My Assigned Jobs'."
  },
  {
    q: "2. How do quotations, invoice updates, and Mark Completed work?",
    a: "Send live GPS arrival updates (On the Way, Near Location, Arrived), move to Inspection, and submit a Quotation. You can mark a job Completed at any time once repair work is finished—even while customer quotation approval is pending."
  },
  {
    q: "3. How are my commissions and payouts calculated?",
    a: "Platform commission applies strictly to Labor charges; Parts, Travel, and Other fees go 100% to the technician. Completed jobs create commission ledger entries eligible for Payout requests."
  }
];

function normalizeGeoToken(s = "") {
  return String(s || "")
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function areaTextMatchesTarget(haystackRaw = "", needleRaw = "") {
  const hay = normalizeGeoToken(haystackRaw);
  const needle = normalizeGeoToken(needleRaw);
  if (!hay || !needle) return false;
  if (hay.includes(needle) || needle.includes(hay)) return true;
  const hayWords = hay.split(" ").filter((w) => w.length >= 3 && !["city", "branch", "department", "dept", "hub", "area", "metro"].includes(w));
  const needleWords = needle.split(" ").filter((w) => w.length >= 3 && !["city", "branch", "department", "dept", "hub", "area", "metro"].includes(w));
  return needleWords.some((nw) => hayWords.includes(nw));
}

export function resolveDepartmentAndBranchForRepair({
  category = "",
  cityArea = "",
  fullAddress = "",
  departments = [],
  branches = []
} = {}) {
  const activeDepts = (Array.isArray(departments) ? departments : []).filter((d) => d && d.active !== false);
  const branchInfo = findNearestBranchForArea(branches, cityArea || fullAddress);
  const matchedBranch = branchInfo?.covered ? branchInfo.branch : null;
  const searchTerms = [cityArea, fullAddress, matchedBranch?.name, matchedBranch?.cityArea].filter(Boolean);
  const jobCat = String(category || "").trim().toLowerCase();

  // 1. Prioritize Departments explicitly covering the mentioned City or Branch name
  const cityMatchedDepts = activeDepts.filter((dept) => {
    const areaFields = [
      ...(Array.isArray(dept.serviceAreas) ? dept.serviceAreas : []),
      dept.name,
      dept.description
    ].filter(Boolean);
    return searchTerms.some((term) => areaFields.some((af) => areaTextMatchesTarget(term, af)));
  });

  if (cityMatchedDepts.length > 0) {
    const catRefined =
      cityMatchedDepts.find((d) =>
        getDeptCategories(d).some((c) => {
          const lc = String(c || "").trim().toLowerCase();
          return lc === "all" || (jobCat && lc === jobCat);
        })
      ) || cityMatchedDepts[0];
    return {
      departmentId: catRefined.id || "",
      department: catRefined,
      branchId: matchedBranch?.id || "",
      branch: matchedBranch,
      matchedBy: "CITY_OR_BRANCH"
    };
  }

  // 2. Fallback to active Department matching category
  const catMatchedDept =
    activeDepts.find((d) =>
      getDeptCategories(d).some((c) => {
        const lc = String(c || "").trim().toLowerCase();
        return lc === "all" || (jobCat && lc === jobCat);
      })
    ) || null;

  return {
    departmentId: catMatchedDept?.id || "",
    department: catMatchedDept,
    branchId: matchedBranch?.id || "",
    branch: matchedBranch,
    matchedBy: catMatchedDept ? "CATEGORY" : "NONE"
  };
}

export function resolveManagerRecipientUidsForRepair({
  jobDepartmentId = "",
  department = null,
  departments = [],
  managers = [],
  excludeUid = ""
} = {}) {
  const activeOpsMgrs = (Array.isArray(managers) ? managers : []).filter(
    (m) =>
      m &&
      String(m.status || "").toUpperCase() === "ACTIVE" &&
      resolveManagerType(m) !== "PISOWIFI_PARTNER" &&
      m.uid &&
      m.uid !== excludeUid
  );
  if (activeOpsMgrs.length === 0) return [];

  const targetDept =
    department ||
    (jobDepartmentId ? (Array.isArray(departments) ? departments : []).find((d) => d && d.id === jobDepartmentId) : null);

  if (targetDept && Array.isArray(targetDept.managerEmails) && targetDept.managerEmails.length > 0) {
    const allowedEmails = new Set(targetDept.managerEmails.map((e) => String(e || "").trim().toLowerCase()).filter(Boolean));
    const deptUids = [
      ...new Set(
        activeOpsMgrs
          .filter((m) => allowedEmails.has(String(m.email || "").trim().toLowerCase()))
          .map((m) => m.uid)
      )
    ];
    if (deptUids.length > 0) return deptUids.slice(0, 20);
  }

  return [...new Set(activeOpsMgrs.map((m) => m.uid))].slice(0, 20);
}

const STAFF_ONLY_NOTIFICATION_TYPES = new Set([
  "NEW_JOB_PENDING",
  "TECH_CLAIM_APPROVAL",
  "AFFILIATE_PAYOUT_REQUEST",
  "PARTNER_HIGH_RISK",
  "TECH_ASSIGNED",
  "JOB_CLAIM_DECLINED",
  "PRODUCT_DELIVERY_ASSIGNED",
  "PARTNER_COLLECTOR_PENDING",
  "PARTNER_COLLECTOR_APPROVED",
  "PARTNER_COLLECTOR_REJECTED"
]);

const PARTNER_MANAGER_NOTIFICATION_TYPES = new Set([
  "PARTNER_HIGH_RISK",
  "PARTNER_SALES_LOG",
  "PARTNER_PAYOUT_PROCESSED",
  "PARTNER_PAYOUT_PAID",
  "COLLECTION_SCHEDULED",
  "COLLECTION_REPORTED",
  "PARTNER_COLLECTION_SCHEDULED",
  "PARTNER_COLLECTION_REPORTED",
  "PARTNER_RATE_UPDATED",
  "PARTNER_COLLECTOR_PENDING",
  "PARTNER_COLLECTOR_APPROVED",
  "PARTNER_COLLECTOR_REJECTED"
]);

const PARTNER_COLLECTOR_NOTIFICATION_TYPES = new Set([
  "COLLECTION_SCHEDULED",
  "COLLECTION_REPORTED",
  "PARTNER_COLLECTION_SCHEDULED",
  "PARTNER_COLLECTION_REPORTED",
  "PARTNER_COLLECTOR_APPROVED",
  "PARTNER_COLLECTOR_REJECTED"
]);

export function filterNotificationsForWorkspace(
  notifications = [],
  { workspaceMode = "CUSTOMER", uid = "", customerJobs = [], allJobs = [], customerOrders = [], allOrders = [] } = {}
) {
  const list = Array.isArray(notifications) ? notifications : [];
  if (workspaceMode === "ADMIN") return list;

  const myJobIds = new Set((Array.isArray(customerJobs) ? customerJobs : []).filter((j) => !uid || j.customerId === uid).map((j) => j.id));
  const otherJobIds = new Set(
    (Array.isArray(allJobs) ? allJobs : []).filter((j) => uid && j.customerId && j.customerId !== uid).map((j) => j.id)
  );
  const otherOrderIds = new Set(
    (Array.isArray(allOrders) ? allOrders : []).filter((o) => uid && o.customerId && o.customerId !== uid).map((o) => o.id)
  );
  const myOrderIds = new Set(
    (Array.isArray(customerOrders) ? customerOrders : []).filter((o) => !uid || o.customerId === uid).map((o) => o.id)
  );

  if (workspaceMode === "CUSTOMER") {
    return list.filter((n) => {
      const type = String(n?.type || "").trim().toUpperCase();
      if (STAFF_ONLY_NOTIFICATION_TYPES.has(type)) return false;
      const relId = String(n?.relatedJobId || "").trim();
      if (relId) {
        if (myJobIds.has(relId) || myOrderIds.has(relId)) return true;
        if (otherJobIds.has(relId) || otherOrderIds.has(relId)) return false;
      }
      return true;
    });
  }

  if (workspaceMode === "PARTNER_MANAGER") {
    return list.filter((n) => {
      const type = String(n?.type || "").trim().toUpperCase();
      if (["NEW_JOB_PENDING", "TECH_CLAIM_APPROVAL", "TECH_ASSIGNED", "JOB_CLAIM_DECLINED", "PRODUCT_DELIVERY_ASSIGNED"].includes(type)) {
        return false;
      }
      if (PARTNER_MANAGER_NOTIFICATION_TYPES.has(type)) return true;
      return !STAFF_ONLY_NOTIFICATION_TYPES.has(type) || type === "PARTNER_HIGH_RISK";
    });
  }

  if (workspaceMode === "PARTNER_COLLECTOR") {
    return list.filter((n) => {
      const type = String(n?.type || "").trim().toUpperCase();
      return PARTNER_COLLECTOR_NOTIFICATION_TYPES.has(type);
    });
  }

  return list;
}

export function answerRepairAiAssistantQuery({
  prompt = "",
  products = [],
  categories = [],
  platformSettings = null
} = {}) {
  const q = String(prompt || "").trim().toLowerCase();
  if (!q) {
    return {
      replyText:
        "Hi! I am the WiFast Repair Assistant. Ask me about PisoWiFi, Tubig Machine, Aircon, Cellphone, Computer repairs, pricing estimates, spare parts, or booking schedules.",
      suggestedCategory: "",
      suggestedProductIds: [],
      suggestedAction: "NONE"
    };
  }

  const catMatches = [
    { keys: ["pisowifi", "piso wifi", "orange pi", "lpbo", "lpb", "ado", "pisofi", "portal", "coinslot", "mikrotik", "voucher", "hotspot", "sub-vendo", "sub vendo"], cat: "Pisowifi Repair" },
    { keys: ["tubig", "water vendo", "water", "dispense", "pump", "solenoid", "atm tubig"], cat: "Tubig Machine Repair" },
    { keys: ["aircon", "air con", "cool", "freon", "split", "window type", "compressor", "capacitor"], cat: "Aircon Repair" },
    { keys: ["cellphone", "smartphone", "iphone", "android", "lcd", "oled", "charging port"], cat: "Cellphone Repair" },
    { keys: ["laptop", "desktop", "computer", "windows", "reformat", "ram", "ssd", "bsod"], cat: "Computer Repair" },
    { keys: ["cctv", "printer", "amplifier", "inverter", "circuit board"], cat: "Electronics Repair" },
    { keys: ["install", "installation", "cabling", "new setup", "mesh"], cat: "New Installation" }
  ];

  let matchedCat = "";
  for (const m of catMatches) {
    if (m.keys.some((k) => q.includes(k))) {
      matchedCat = m.cat;
      break;
    }
  }

  const matchedEstimate =
    (matchedCat && DEVICE_ESTIMATE_CATALOG.find((d) => d.repairCategory === matchedCat)) ||
    DEVICE_ESTIMATE_CATALOG.find((d) =>
      d.deviceType.toLowerCase().includes(q) ||
      d.issues.some((iss) => iss.issueTitle.toLowerCase().includes(q))
    ) ||
    null;

  const queryTokens = q
    .replace(/[^a-z0-9\s-]/g, " ")
    .split(/\s+/)
    .filter((tok) => tok.length >= 3 && !["the", "for", "and", "how", "what", "why", "who", "when", "where", "can", "you", "does", "with", "that", "this", "are", "was", "have"].includes(tok));

  const matchedProducts = (Array.isArray(products) ? products : [])
    .filter((p) => p?.active && Number(p?.stockCount || 0) > 0)
    .filter((p) => {
      const hay = `${p.name || ""} ${p.category || ""} ${p.description || ""}`.toLowerCase();
      return queryTokens.some((tok) => hay.includes(tok));
    })
    .slice(0, 3);

  const matchedFaq = FAQ_ITEMS.find((f) => {
    const hay = `${f.question} ${f.answer} ${f.topic}`.toLowerCase();
    return queryTokens.some((tok) => tok.length >= 4 && hay.includes(tok));
  });

  const parts = [];
  let suggestedAction = "BOOK_REPAIR";

  if (matchedEstimate) {
    const firstIssue = matchedEstimate.issues[0];
    const est = estimateServiceCost(matchedEstimate.deviceType, firstIssue.issueTitle);
    parts.push(`Category: ${matchedEstimate.repairCategory} (${matchedEstimate.deviceType}).`);
    parts.push(
      `Typical ${firstIssue.issueTitle} estimate: ${formatCentavos(est.totalMinCentavos)} – ${formatCentavos(est.totalMaxCentavos)} (${est.turnaround}). ${est.notes}`
    );
    matchedCat = matchedEstimate.repairCategory;
  }

  if (q.includes("warranty") || q.includes("guarantee")) {
    parts.push("Standard WiFast service warranty is 30 days on completed workmanship and documented spare parts.");
  }

  if (q.includes("branch") || q.includes("department") || q.includes("city") || q.includes("area") || q.includes("lapu")) {
    parts.push("WiFast automatically routes repair orders to the active Branch and Department assigned to your city/area (for example, Lapu-Lapu City requests go straight to the Lapu-Lapu City Department Manager).");
  }

  if (q.includes("commission") || q.includes("payout") || q.includes("technician") || q.includes("claim")) {
    const rate = Number(platformSettings?.commissionRatePercent ?? 20);
    parts.push(`WiFast applies the ${rate}% platform fee strictly to Labor charges (Parts & Travel go 100% to the technician). Open jobs claimed by a technician require Manager/Admin approval before customer contact unlocks.`);
  }

  if (q.includes("partner") || q.includes("qr") || q.includes("maintenance schedule")) {
    parts.push("PisoWiFi Partners receive revenue share logs, liability tracking, and unique machine QR codes (WFP-XXXXXX) that technicians and customers scan to book maintenance quickly.");
  }

  if (q.includes("gcash") || q.includes("payment") || q.includes("pay") || q.includes("cash") || q.includes("invoice")) {
    const methods = (platformSettings?.paymentMethods || ["Cash", "GCash", "Bank Transfer"]).join(", ");
    parts.push(`Accepted payment methods: ${methods}. After your technician sends an itemized quotation and invoice, upload your reference and receipt photo inside My Repairs.`);
    suggestedAction = "OPEN_ESTIMATOR";
  }

  if (q.includes("buy") || q.includes("shop") || q.includes("part") || q.includes("order") || matchedProducts.length > 0) {
    if (matchedProducts.length > 0) {
      const prodList = matchedProducts
        .map((p) => `${p.name} (${formatCentavos(p.priceCentavos)})`)
        .join(", ");
      parts.push(`Available in Parts & Tech Shop: ${prodList}.`);
      suggestedAction = "OPEN_SHOP";
    } else if (q.includes("shop") || q.includes("part") || q.includes("order")) {
      suggestedAction = "OPEN_SHOP";
      parts.push("You can browse PisoWiFi kits, coinslots, routers, and spare parts directly in the Parts & Tech Shop.");
    }
  }

  if (q.includes("estimate") || q.includes("repair rate") || q.includes("service fee") || q.includes("installation") || q.includes("how much") || q.includes("magkano")) {
    const laborPhp = formatCentavos(platformSettings?.defaultLaborCentavos || 70000);
    const installPhp = formatCentavos(platformSettings?.defaultInstallationCentavos || 150000);
    parts.push(
      `WiFast base repair service starts at ${laborPhp} and new installation starts at ${installPhp} (plus parts & travel as quoted). Check the Service Cost Estimator for an itemized breakdown.`
    );
    suggestedAction = "OPEN_ESTIMATOR";
  }

  if (matchedFaq && parts.length === 0) {
    parts.push(`Tip (${matchedFaq.topic}): ${matchedFaq.answer}`);
  } else if (matchedFaq && parts.length > 0) {
    parts.push(`FAQ (${matchedFaq.topic}): ${matchedFaq.answer}`);
  }

  if (q.includes("wifast") || q.includes("repair") || q.includes("book")) {
    if (parts.length === 0) {
      const catList = (Array.isArray(categories) && categories.length > 0
        ? categories.map((c) => c.name || c)
        : REPAIR_CATEGORIES
      ).slice(0, 8).join(", ");
      parts.push(`WiFast supports service bookings and parts orders across: ${catList}.`);
    }
  }

  if (parts.length === 0) {
    return {
      replyText: AI_UNKNOWN_FALLBACK,
      suggestedCategory: "",
      suggestedProductIds: [],
      suggestedAction: "NONE"
    };
  }

  return {
    replyText: parts.join("\n\n"),
    suggestedCategory: matchedCat || "",
    suggestedProductIds: matchedProducts.map((p) => p.id),
    suggestedAction
  };
}

// --- BATCH B: 5-STEP TIMELINE, WARRANTY, 6-MONTH CATEGORY CHART, DIAGNOSTIC QUIZ, AUTO-SCHEDULE, BRANCHES, KB, QR & PISOWIFI PARTNERS ---

export const REPAIR_PIPELINE_STEPS = [
  "Request Received",
  "Technician Assigned",
  "Work in Progress",
  "Quality Check",
  "Ready for Pickup"
];

export function resolveRepair5StepIndex(job = {}, stageSurveys = []) {
  const status = String(job?.status || "PENDING").toUpperCase();
  if (status === "CANCELLED") return -1;
  if (["CUSTOMER_CONFIRMED", "CLOSED"].includes(status)) return 4;
  if (status === "COMPLETED") {
    const payStatus = String(job?.paymentStatus || "UNPAID").toUpperCase();
    const hasPickupSurvey = Array.isArray(stageSurveys)
      ? stageSurveys.some((s) => s.jobId === job.id && String(s.stageName || s.stage || "").toUpperCase() === "PICKUP")
      : false;
    return payStatus === "VERIFIED" || hasPickupSurvey ? 4 : 3;
  }
  if (["IN_PROGRESS", "AWAITING_PARTS", "DISPUTED"].includes(status)) return 2;
  if (
    [
      "ACCEPTED",
      "INSPECTION",
      "QUOTATION_SUBMITTED",
      "AWAITING_APPROVAL",
      "APPROVED",
      "ON_THE_WAY"
    ].includes(status)
  ) {
    return 1;
  }
  return 0;
}

export function computeWarrantyStatus(job = {}, nowMs = Date.now()) {
  const warrantyDays = Math.max(0, Math.trunc(Number(job?.warrantyDays) || 30));
  const status = String(job?.status || "PENDING").toUpperCase();
  const isCompleted = ["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(status);
  const rawCompleted =
    Number(job?.completedAtMillis) ||
    (job?.updatedAt?.seconds ? job.updatedAt.seconds * 1000 : Number(job?.updatedAt) || 0);

  if (!isCompleted || !rawCompleted) {
    return {
      applicable: warrantyDays > 0,
      warrantyDays,
      completedAtMillis: 0,
      expiresAtMillis: 0,
      remainingDays: warrantyDays,
      isExpired: false,
      label: `Starts upon completion (${warrantyDays}-day standard warranty)`
    };
  }
  const dayMs = 86_400_000;
  const expiresAtMillis = rawCompleted + warrantyDays * dayMs;
  const remainingDays = Math.ceil((expiresAtMillis - nowMs) / dayMs);
  const isExpired = remainingDays <= 0;
  return {
    applicable: warrantyDays > 0,
    warrantyDays,
    completedAtMillis: rawCompleted,
    expiresAtMillis,
    remainingDays: Math.max(0, remainingDays),
    isExpired,
    label: isExpired
      ? `Warranty expired (${Math.abs(remainingDays)}d ago • ${warrantyDays}-day term)`
      : `${remainingDays} day${remainingDays === 1 ? "" : "s"} remaining (${warrantyDays}-day warranty)`
  };
}

export function computeLast6MonthsCategoryAvgCosts(jobs = [], nowMs = Date.now()) {
  const monthNames = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  const ref = new Date(nowMs);
  const buckets = [];
  for (let i = 5; i >= 0; i--) {
    const d = new Date(Date.UTC(ref.getUTCFullYear(), ref.getUTCMonth() - i, 1));
    const key = `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`;
    buckets.push({
      key,
      label: `${monthNames[d.getUTCMonth()]} '${String(d.getUTCFullYear()).slice(-2)}`,
      sums: {},
      counts: {}
    });
  }
  const bucketByKey = new Map(buckets.map((b) => [b.key, b]));
  const seenCategories = new Set();

  for (const job of Array.isArray(jobs) ? jobs : []) {
    const costCentavos = Number(job?.quotedTotalCentavos) || Number(job?.paidAmountCentavos) || 0;
    if (costCentavos <= 0) continue;
    const cat = String(job?.category || "Other").trim() || "Other";
    const tsMs =
      Number(job?.completedAtMillis) ||
      (job?.updatedAt?.seconds ? job.updatedAt.seconds * 1000 : Number(job?.updatedAt) || 0) ||
      (job?.createdAt?.seconds ? job.createdAt.seconds * 1000 : Number(job?.createdAt) || 0);
    if (!tsMs) continue;
    const d = new Date(tsMs);
    const key = `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`;
    const b = bucketByKey.get(key);
    if (!b) continue;
    seenCategories.add(cat);
    b.sums[cat] = (b.sums[cat] || 0) + costCentavos / 100;
    b.counts[cat] = (b.counts[cat] || 0) + 1;
  }

  const categories = Array.from(seenCategories).slice(0, 4);
  if (categories.length === 0) {
    return { categories: ["Pisowifi Repair"], series: buckets.map((b) => ({ month: b.label, "Pisowifi Repair": 0 })) };
  }

  const series = buckets.map((b) => {
    const row = { month: b.label };
    for (const cat of categories) {
      const cnt = b.counts[cat] || 0;
      row[cat] = cnt > 0 ? Number((b.sums[cat] / cnt).toFixed(2)) : 0;
    }
    return row;
  });

  return { categories, series };
}

export const DIAGNOSTIC_QUIZ_QUESTIONS = [
  {
    id: "device",
    question: "1. Which device or machine needs service?",
    options: [
      { value: "pisowifi", label: "PisoWiFi Machine / Vendo Router" },
      { value: "tubig", label: "Tubig / Water Vendo Machine" },
      { value: "aircon", label: "Air Conditioner (Split / Window)" },
      { value: "computer", label: "Desktop PC / Laptop" },
      { value: "cellphone", label: "Smartphone / Tablet" }
    ]
  },
  {
    id: "symptom",
    question: "2. What is the main symptom you noticed?",
    options: [
      { value: "no_power", label: "No power / won't turn on / tripping breaker" },
      { value: "coinslot_portal", label: "Coinslot not crediting or captive portal missing" },
      { value: "cooling_pump", label: "Not cooling / weak water flow / leaking" },
      { value: "screen_os", label: "Broken display / OS boot loop / corrupted SD/SSD" }
    ]
  },
  {
    id: "when",
    question: "3. When did the issue start?",
    options: [
      { value: "today", label: "Sudden failure today (Urgent)" },
      { value: "recent", label: "Intermittent over the last few days" },
      { value: "preventive", label: "Routine preventive checkup / upgrade" }
    ]
  },
  {
    id: "env",
    question: "4. Any power surge, water splash, or error sound?",
    options: [
      { value: "surge", label: "After brownout / power surge" },
      { value: "moisture", label: "Moisture, rain, or dust buildup" },
      { value: "none", label: "No external damage noticed" }
    ]
  }
];

export function evaluateDiagnosticQuiz(answers = {}) {
  const devMap = {
    pisowifi: { category: "Pisowifi Repair", deviceType: "PisoWiFi Machine", defaultModel: "PisoWiFi Orange Pi / MikroTik Vendo" },
    tubig: { category: "Tubig Machine Repair", deviceType: "Tubig Machine / Water Vendo", defaultModel: "Tubig Water Vendo 1-5 Peso" },
    aircon: { category: "Aircon Repair", deviceType: "Aircon Unit (Window / Split)", defaultModel: "Split/Window Inverter Aircon" },
    computer: { category: "Computer Repair", deviceType: "Desktop / Laptop PC", defaultModel: "Windows Desktop / Laptop" },
    cellphone: { category: "Cellphone Repair", deviceType: "Smartphone / Tablet", defaultModel: "Android / iOS Smartphone" }
  };
  const chosenDev = devMap[answers.device] || devMap.pisowifi;
  const urgency = answers.when === "today" ? "HIGH" : answers.when === "recent" ? "MEDIUM" : "LOW";
  const symptomLabels = {
    no_power: "Power rail / PSU failure or blown fuse",
    coinslot_portal: "Coinslot pulse sensor or captive portal SD corruption",
    cooling_pump: "Thermal/pump/compressor cycle fault or blockage",
    screen_os: "Display panel or storage/firmware corruption"
  };
  const envNote =
    answers.env === "surge"
      ? "Triggered after electrical surge/brownout."
      : answers.env === "moisture"
      ? "Possible moisture/dust corrosion on connectors."
      : "No visible physical impact reported.";
  const est = estimateServiceCost(chosenDev.deviceType, DEVICE_ESTIMATE_CATALOG.find((c) => c.deviceType === chosenDev.deviceType)?.issues[0]?.issueTitle);
  const problemDescription = `[AI Diagnostic] Suspected: ${symptomLabels[answers.symptom] || "Hardware fault"}. ${envNote} Urgency: ${urgency}.`;
  return {
    category: chosenDev.category,
    deviceModel: chosenDev.defaultModel,
    urgency,
    estimatedCostCentavos: est.totalMinCentavos,
    estimateLabel: `${formatCentavos(est.totalMinCentavos)} - ${formatCentavos(est.totalMaxCentavos)}`,
    problemDescription
  };
}

export function recommendAutoSchedule({
  jobs = [],
  technicians = [],
  branches = [],
  category = "",
  cityArea = "",
  urgency = "MEDIUM",
  nowMs = Date.now()
} = {}) {
  const approvedTechs = (Array.isArray(technicians) ? technicians : []).filter(
    (t) => String(t?.approvalStatus || "APPROVED").toUpperCase() === "APPROVED"
  );
  const cityLower = String(cityArea || "").trim().toLowerCase();
  const catLower = String(category || "").trim().toLowerCase();

  const activeCountByTech = new Map();
  for (const j of Array.isArray(jobs) ? jobs : []) {
    if (j?.technicianId && !["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED", "CANCELLED"].includes(String(j.status || "").toUpperCase())) {
      activeCountByTech.set(j.technicianId, (activeCountByTech.get(j.technicianId) || 0) + 1);
    }
  }

  let bestTech = null;
  let bestScore = -1e9;
  for (const t of approvedTechs) {
    const areaMatch = cityLower && String(t.serviceArea || "").toLowerCase().includes(cityLower) ? 45 : 0;
    const specMatch = (t.specialties || []).some((s) => String(s || "").toLowerCase().includes(catLower)) ? 25 : 0;
    const onlineBonus = t.isOnline ? 20 : 0;
    const workload = activeCountByTech.get(t.techId || t.id) || 0;
    const score = areaMatch + specMatch + onlineBonus + (Number(t.ratingAvg) || 0) * 4 - workload * 12;
    if (score > bestScore) {
      bestScore = score;
      bestTech = t;
    }
  }

  const branchInfo = findNearestBranchForArea(branches, cityArea);
  const daysOffset = urgency === "HIGH" ? 0 : urgency === "MEDIUM" ? 1 : 2;
  const target = new Date(nowMs + daysOffset * 86_400_000);
  const dateIso = target.toISOString().slice(0, 10);
  const slot = urgency === "HIGH" ? TIME_SLOTS[0] : urgency === "MEDIUM" ? TIME_SLOTS[1] : TIME_SLOTS[3];
  const workloadCount = bestTech ? activeCountByTech.get(bestTech.techId || bestTech.id) || 0 : 0;

  return {
    dateIso,
    slot,
    preferredSchedule: `${dateIso} • ${slot}`,
    technicianId: bestTech?.techId || bestTech?.id || "",
    technicianName: bestTech?.displayName || "Next Available Specialist",
    branchName: branchInfo.branch?.name || "Regional Dispatch Hub",
    coveredByBranch: branchInfo.covered,
    reasoning:
      `AI Auto-Schedule (${urgency} urgency): Selected ${dateIso} (${slot})` +
      (bestTech
        ? ` matched with ${bestTech.displayName} (${bestTech.serviceArea || "Area tech"}, ${workloadCount} active job${workloadCount === 1 ? "" : "s"}).`
        : " based on current regional dispatch availability.")
  };
}

export function isBranchCoveringArea(branches = [], cityArea = "") {
  const query = String(cityArea || "").trim().toLowerCase();
  if (!query) return false;
  const activeBranches = (Array.isArray(branches) ? branches : []).filter((b) => b && b.active !== false);
  return activeBranches.some((b) => {
    const areas = [
      b.cityArea,
      b.name,
      ...(Array.isArray(b.coverageAreas) ? b.coverageAreas : [])
    ]
      .map((x) => String(x || "").trim().toLowerCase())
      .filter(Boolean);
    return areas.some((a) => query.includes(a) || a.includes(query));
  });
}

export function findNearestBranchForArea(branches = [], cityArea = "") {
  const query = String(cityArea || "").trim().toLowerCase();
  const activeBranches = (Array.isArray(branches) ? branches : []).filter((b) => b && b.active !== false);
  const matched = query
    ? activeBranches.find((b) => {
        const areas = [b.cityArea, b.name, ...(Array.isArray(b.coverageAreas) ? b.coverageAreas : [])]
          .map((x) => String(x || "").trim().toLowerCase())
          .filter(Boolean);
        return areas.some((a) => query.includes(a) || a.includes(query));
      })
    : null;
  if (matched) {
    return { covered: true, branch: matched, message: `Serviced by ${matched.name} (${matched.cityArea}).` };
  }
  const cleanArea = String(cityArea || "your area").trim() || "your area";
  return {
    covered: false,
    branch: null,
    message: `Coming Soon for ${cleanArea}: No WiFast branch is active in this area yet. Your request will be queued and our team will notify you as soon as a branch opens.`
  };
}

export const TECH_KNOWLEDGE_BASE_ARTICLES = [
  {
    id: "kb_pisowifi_sd",
    topic: "Pisowifi Repair",
    title: "PisoWiFi Captive Portal Not Loading / SD Card Corruption",
    summary: "Fix blank captive portal pages on Orange Pi / Raspberry Pi LPB, Ado, and PisoFi setups.",
    steps: [
      "Check if Orange Pi LEDs show solid red + blinking green (no green blink means SD image corruption).",
      "Inspect USB-to-LAN adapter & VLAN switch port link lights.",
      "Re-flash a Class-10 A1 industrial microSD card and restore your machine license key."
    ]
  },
  {
    id: "kb_coinslot",
    topic: "Coinslot Troubleshooting",
    title: "Allan Universal Coinslot Double-Counting or Rejecting New Coins",
    summary: "Calibrate pulse timing and clean optical sensors for accurate peso coin insertion.",
    steps: [
      "Open coin acceptor side latch and wipe infrared optical sensors with isopropyl alcohol.",
      "Verify coin slot selector switch is on Fast/Medium (20ms/50ms pulse) matching board firmware.",
      "Check 12V DC PSU stability (under 11.4V causes false pulses or missed credits)."
    ]
  },
  {
    id: "kb_tubig",
    topic: "Tubig Machine Repair",
    title: "Tubig Water Vendo Not Dispensing or Continuous Overflow",
    summary: "Diagnose 12V solenoid valve sticking, submersible pump relay, and timer boards.",
    steps: [
      "Listen for relay click when inserting ₱1/₱5 coin; if no click, check timer board fuse.",
      "Flush sediment from the brass/plastic 12V normally-closed solenoid valve.",
      "Verify water level float switch inside tank is not stuck open."
    ]
  },
  {
    id: "kb_aircon",
    topic: "Aircon Repair",
    title: "Split/Window Aircon Blowing Warm Air or Dripping Water",
    summary: "Routine drain line clearing, filter wash, and capacitor health checks.",
    steps: [
      "Clean indoor evaporator filters and flush condensate drain hose to stop indoor dripping.",
      "Check outdoor fan rotation—slow or humming fan often indicates a weak run capacitor.",
      "Schedule pressure gauge & leak inspection before topping up refrigerant."
    ]
  },
  {
    id: "kb_network",
    topic: "MikroTik & Mesh Setup",
    title: "Extending PisoWiFi Range with Sub-Vendo / Outdoor AP Mesh",
    summary: "Bridge APs cleanly over CAT6 or fiber to eliminate packet loss in barangays.",
    steps: [
      "Use outdoor CPE/AP on 5GHz backhaul or shielded CAT6 cable under 90 meters.",
      "Disable DHCP server on secondary APs so main PisoWiFi router manages captive IPs cleanly.",
      "Separate 2.4GHz channels (1, 6, 11) to minimize neighborhood interference."
    ]
  }
];

export function classifyFaqCategory(item = {}) {
  const hay = `${item.topic || ""} ${item.title || item.question || ""} ${item.summary || item.answer || ""}`.toLowerCase();
  if (/(pay|gcash|price|cost|quote|quotation|billing|invoice|commission|payout|fee|refund)/.test(hay)) return "Billing";
  if (/(pisowifi|vendo|coinslot|portal|mikrotik|voucher|sub-vendo|orange pi)/.test(hay)) return "PisoWiFi";
  return "Hardware";
}

export function searchKnowledgeBase(query = "", faqCategory = "ALL") {
  const clean = String(query || "").trim().toLowerCase();
  const catFilter = String(faqCategory || "ALL").trim().toLowerCase();
  const combined = [
    ...TECH_KNOWLEDGE_BASE_ARTICLES,
    ...FAQ_ITEMS.map((f, idx) => ({
      id: `faq_${idx}`,
      topic: f.topic,
      title: f.question,
      summary: f.answer,
      steps: [f.answer]
    }))
  ].map((item) => ({ ...item, faqCategory: classifyFaqCategory(item) }));

  const byCategory =
    !catFilter || catFilter === "all"
      ? combined
      : combined.filter((item) => item.faqCategory.toLowerCase() === catFilter);

  if (!clean) return byCategory;
  const tokens = clean.split(/\s+/).filter(Boolean);
  return byCategory.filter((item) => {
    const hay = `${item.topic} ${item.faqCategory} ${item.title} ${item.summary} ${(item.steps || []).join(" ")}`.toLowerCase();
    return tokens.every((t) => hay.includes(t)) || hay.includes(clean);
  });
}

export function addRecentKbSearch(existingList = [], query = "", maxItems = 5) {
  const clean = String(query || "").trim();
  if (!clean) return Array.isArray(existingList) ? existingList.slice(0, maxItems) : [];
  const lower = clean.toLowerCase();
  const filtered = (Array.isArray(existingList) ? existingList : []).filter(
    (q) => String(q || "").trim().toLowerCase() !== lower
  );
  return [clean, ...filtered].slice(0, maxItems);
}

export function formatActionableErrorWithNextStep(err, context = "Operation") {
  const msg = String(err?.message || err || "Unknown error").trim();
  const lower = msg.toLowerCase();
  let nextStep = "Verify your fields and internet connection, then try again.";
  if (lower.includes("permission-denied") || lower.includes("missing or insufficient permissions")) {
    nextStep =
      "Check that your signed-in account has the required role (Customer, Technician, Manager, or Partner Department access) and reload.";
  } else if (lower.includes("unauthenticated") || lower.includes("sign in")) {
    nextStep = "Sign out and sign back in with your Google account to refresh your session token.";
  } else if (lower.includes("operation-not-allowed") || lower.includes("17006")) {
    nextStep = "Use Google Sign-In instead; phone SMS verification is disabled on this project.";
  } else if (lower.includes("network") || lower.includes("offline") || lower.includes("unavailable")) {
    nextStep = "Reconnect to Wi-Fi or mobile data and tap retry.";
  }
  return `${context} failed: ${msg}. Next step: ${nextStep}`;
}

export function generatePartnerCodeForUid(uid = "") {
  const acc = generateAccountNumberForUid(uid || "PARTNER");
  return `WFP-${acc.slice(4)}`;
}

export function computePartnerTier(totalSalesCentavos = 0) {
  const sales = Number(totalSalesCentavos) || 0;
  if (sales >= 10_000_000) return "PLATINUM";
  if (sales >= 3_000_000) return "GOLD";
  if (sales >= 1_000_000) return "SILVER";
  return "BRONZE";
}

export function isPartnerHighRisk(partner = {}) {
  const liability = Number(partner?.liabilityBalanceCentavos) || 0;
  const threshold = Number(partner?.highRiskThresholdCentavos) || 500_000;
  return liability >= threshold && threshold > 0;
}

export function computeRoiBreakEven({
  machineCostPesos = 18000,
  monthlyGrossSalesPesos = 9000,
  sharePercent = 60,
  monthlyMaintenancePesos = 800
} = {}) {
  const cost = Math.max(0, Number(machineCostPesos) || 0);
  const gross = Math.max(0, Number(monthlyGrossSalesPesos) || 0);
  const pct = Math.min(100, Math.max(0, Number(sharePercent) || 0));
  const maint = Math.max(0, Number(monthlyMaintenancePesos) || 0);
  const monthlyNetSharePesos = Number(((gross * pct) / 100 - maint).toFixed(2));
  const paybackMonths = monthlyNetSharePesos > 0 ? Number((cost / monthlyNetSharePesos).toFixed(1)) : 0;
  const yearOneNetProfitPesos = Number((monthlyNetSharePesos * 12 - cost).toFixed(2));
  const annualRoiPercent = cost > 0 ? Number((((monthlyNetSharePesos * 12) / cost) * 100).toFixed(1)) : 0;
  return {
    monthlyNetSharePesos,
    paybackMonths,
    yearOneNetProfitPesos,
    annualRoiPercent
  };
}

export function shouldTriggerAutoPayout(partner = {}) {
  if (!partner?.autoPayoutEnabled) return { trigger: false, reason: "Auto-payout disabled" };
  const milestone = Number(partner?.autoPayoutMilestoneCentavos || partner?.payoutMilestoneCentavos) || 100_000;
  const minRating = Number(partner?.autoPayoutMinRating || partner?.minRatingForAutoPayout) || 4.0;
  const totalShare = Number(partner?.totalShareCentavos ?? partner?.totalEarnedShareCentavos) || 0;
  const unpaidShare = Math.max(0, totalShare - (Number(partner?.totalPaidOutCentavos) || 0));
  const rating = Number(partner?.serviceRatingAvg || partner?.ratingAvg || 5.0);
  if (unpaidShare >= milestone && rating >= minRating) {
    return { trigger: true, amountCentavos: unpaidShare, reason: `Sales share milestone (${formatCentavos(milestone)}) & rating >= ${minRating}★ reached` };
  }
  return { trigger: false, amountCentavos: unpaidShare, reason: `Awaiting ${formatCentavos(Math.max(0, milestone - unpaidShare))} more share` };
}

export function buildPartnerRevenueAnalytics(partners = [], salesLogs = [], payouts = [], nowMs = Date.now()) {
  const monthNames = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  const ref = new Date(nowMs);
  const monthlySeries = [];
  const keyMap = new Map();
  for (let i = 5; i >= 0; i--) {
    const d = new Date(Date.UTC(ref.getUTCFullYear(), ref.getUTCMonth() - i, 1));
    const key = `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`;
    const row = { key, month: monthNames[d.getUTCMonth()], grossSalesPesos: 0, sharePayoutsPesos: 0, mau: 0, uptimePct: 99.2 };
    monthlySeries.push(row);
    keyMap.set(key, row);
  }
  for (const log of Array.isArray(salesLogs) ? salesLogs : []) {
    const ms = log?.createdAt?.seconds ? log.createdAt.seconds * 1000 : Number(log?.createdAt) || nowMs;
    const d = new Date(ms);
    const key = `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`;
    const row = keyMap.get(key);
    if (row) {
      row.grossSalesPesos += (Number(log.grossSalesCentavos) || 0) / 100;
      row.sharePayoutsPesos += (Number(log.shareEarnedCentavos) || 0) / 100;
      row.mau += Number(log.activeUsersCount) || 28;
    }
  }
  for (const p of Array.isArray(payouts) ? payouts : []) {
    const ms = p?.createdAt?.seconds ? p.createdAt.seconds * 1000 : Number(p?.createdAt) || nowMs;
    const d = new Date(ms);
    const key = `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`;
    const row = keyMap.get(key);
    if (row && String(p.status || "").toUpperCase() === "PAID") {
      row.sharePayoutsPesos = Math.max(row.sharePayoutsPesos, (Number(p.amountCentavos) || 0) / 100);
    }
  }
  if ((salesLogs || []).length === 0 && (partners || []).length > 0) {
    const totalSalesPesos = partners.reduce((acc, p) => acc + (Number(p.totalSalesCentavos) || 0) / 100, 0);
    const totalSharePesos = partners.reduce((acc, p) => acc + (Number(p.totalShareCentavos) || 0) / 100, 0);
    monthlySeries[monthlySeries.length - 1].grossSalesPesos = Number(totalSalesPesos.toFixed(2));
    monthlySeries[monthlySeries.length - 1].sharePayoutsPesos = Number(totalSharePesos.toFixed(2));
    monthlySeries[monthlySeries.length - 1].mau = partners.length * 42;
  }

  const recentAvg =
    monthlySeries.slice(-3).reduce((s, r) => s + r.grossSalesPesos, 0) / 3 || 0;
  const predictiveTrendSeries = [];
  for (let i = 1; i <= 3; i++) {
    const d = new Date(Date.UTC(ref.getUTCFullYear(), ref.getUTCMonth() + i, 1));
    predictiveTrendSeries.push({
      month: `${monthNames[d.getUTCMonth()]} (Proj)`,
      projectedSalesPesos: Number((recentAvg * (1 + i * 0.08)).toFixed(2))
    });
  }

  const scatterEfficiencySeries = (Array.isArray(partners) ? partners : []).map((p) => ({
    name: p.customerName || p.partnerCode,
    salesPesos: Number(((Number(p.totalSalesCentavos) || 0) / 100).toFixed(2)),
    payoutPercent: Number(p.sharePercent) || 0,
    tier: p.tier || computePartnerTier(p.totalSalesCentavos)
  }));

  const growthUptimeSeries = monthlySeries.map((r, idx) => ({
    month: r.month,
    mau: r.mau || (idx + 1) * 15,
    uptimePct: Number((98.5 + (idx % 3) * 0.4).toFixed(1))
  }));

  return {
    monthlySeries,
    predictiveTrendSeries,
    scatterEfficiencySeries,
    growthUptimeSeries
  };
}

export function exportPartnersCsv(partners = []) {
  const esc = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
  const header = [
    "PartnerCode",
    "PartnerName",
    "Area",
    "DepartmentId",
    "Tier",
    "SharePercent",
    "TotalSalesPHP",
    "EarnedSharePHP",
    "LiabilityBalancePHP",
    "HighRiskThresholdPHP",
    "RiskStatus",
    "Status"
  ].join(",");
  const rows = (Array.isArray(partners) ? partners : []).map((p) => {
    const risk = isPartnerHighRisk(p) ? "HIGH_RISK" : "NORMAL";
    return [
      esc(p.partnerCode),
      esc(p.customerName),
      esc(p.cityArea || ""),
      esc(p.departmentId || ""),
      esc(p.tier || computePartnerTier(p.totalSalesCentavos)),
      Number(p.sharePercent) || 0,
      ((Number(p.totalSalesCentavos) || 0) / 100).toFixed(2),
      ((Number(p.totalShareCentavos) || 0) / 100).toFixed(2),
      ((Number(p.liabilityBalanceCentavos) || 0) / 100).toFixed(2),
      ((Number(p.highRiskThresholdCentavos || 500000) / 100).toFixed(2)),
      esc(risk),
      esc(p.status || "ACTIVE")
    ].join(",");
  });
  return [header, ...rows].join("\n");
}

export function generateDeterministicQrMatrix(payload = "") {
  return encodeQrMatrix(payload);
}

export function renderQrSvg(payload = "", sizePx = 180, { ariaLabel = "" } = {}) {
  const matrix = generateDeterministicQrMatrix(payload);
  const n = matrix.length;
  const cells = [];
  for (let r = 0; r < n; r++) {
    for (let c = 0; c < n; c++) {
      if (matrix[r][c]) {
        cells.push(`<rect x="${c}" y="${r}" width="1" height="1" fill="#0f172a"/>`);
      }
    }
  }
  const safeAria = ariaLabel ? escapeQrAttr(ariaLabel) : `QR Code for ${escapeQrAttr(payload)}`;
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="-4 -4 ${n + 8} ${n + 8}" width="${sizePx}" height="${sizePx}" shape-rendering="crispEdges" role="img" aria-label="${safeAria}"><rect x="-4" y="-4" width="${n + 8}" height="${n + 8}" fill="#ffffff" rx="2"/>${cells.join("")}</svg>`;
}

function escapeQrAttr(s) {
  return String(s || "").replace(/[&<>"']/g, "");
}

export const PISOWIFI_PARTNER_AGREEMENT_TEXT = `WIFAST PISOWIFI PARTNERS AGREEMENT (v1.0)
1. Revenue Share & Liability: Partners receive the configured net percentage share of gross PisoWiFi machine sales logged per payment cycle, less applicable base service maintenance fees.
2. Equipment & QR Labeling: Every deployed PisoWiFi machine must display its unique Partner Machine QR Code (WFP-XXXXXX) for rapid technician diagnostics and customer service requests.
3. Maintenance & Compliance: Partners agree to uphold barangay/city permits, electrical safety, and scheduled preventive servicing via WiFast certified technicians.`;

export function buildRepairSummaryPrintHtml(job = {}, ledger = null, surveys = []) {
  const warranty = computeWarrantyStatus(job);
  const totalPhp = formatCentavos(job?.quotedTotalCentavos || ledger?.totalCustomerChargeCentavos || 0);
  const paidPhp = formatCentavos(job?.paidAmountCentavos || 0);
  const jobSurveys = (Array.isArray(surveys) ? surveys : []).filter((s) => s.jobId === job.id);
  const surveyLines = jobSurveys.map((s) => `<li>${s.stageName || s.stage || "Stage"}: ${s.rating}★ — ${s.feedback || "No comment"}</li>`).join("");
  return `<!DOCTYPE html><html><head><meta charset="utf-8"/><title>WiFast Report ${job.jobCode || ""}</title>
<style>body{font-family:system-ui,sans-serif;padding:28px;color:#0f172a;max-width:720px;margin:auto}h1{color:#085ef1}table{width:100%;border-collapse:collapse;margin:16px 0}td,th{border:1px solid #cbd5e1;padding:8px;text-align:left}</style></head>
<body><h1>WiFast Repair Summary Report</h1>
<p><strong>Job Code:</strong> ${job.jobCode || job.id} | <strong>Status:</strong> ${job.status || "PENDING"}</p>
<p><strong>Customer:</strong> ${job.customerName || ""} (${job.customerAccountNumber || "N/A"}) | <strong>Area:</strong> ${job.cityArea || ""}</p>
<p><strong>Device:</strong> ${job.deviceModel || ""} (${job.category || ""}) ${job.qrMachineCode ? `| <strong>QR Machine:</strong> ${job.qrMachineCode}` : ""}</p>
<p><strong>Technician:</strong> ${job.technicianName || "Unassigned"}</p>
<table><tr><th>Total Charge</th><th>Amount Paid</th><th>Payment Status</th><th>Warranty Terms</th></tr>
<tr><td>${totalPhp}</td><td>${paidPhp}</td><td>${job.paymentStatus || "UNPAID"}</td><td>${warranty.label}</td></tr></table>
<p><strong>Issue Description:</strong> ${job.problemDescription || ""}</p>
<p><strong>Latest Notes:</strong> ${job.latestNotes || "None"}</p>
${surveyLines ? `<h3>Stage Satisfaction Surveys</h3><ul>${surveyLines}</ul>` : ""}
</body></html>`;
}

export function canAdminApproveJob(job = {}) {
  const status = String(job?.status || "").toUpperCase();
  if (!status || ["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED", "CANCELLED"].includes(status)) {
    return false;
  }
  return status !== "APPROVED" || String(job?.managerApprovalStatus || "").toUpperCase() === "PENDING";
}

export function hasCustomerRecordedPayment(job = {}) {
  return ["PARTIAL", "PAID", "VERIFIED"].includes(String(job?.paymentStatus || "").toUpperCase());
}

export function canTechnicianMarkCompleted(job = {}) {
  const status = String(job?.status || "").toUpperCase();
  if ([
    "INSPECTION",
    "QUOTATION_SUBMITTED",
    "AWAITING_APPROVAL",
    "APPROVED",
    "AWAITING_PARTS",
    "IN_PROGRESS"
  ].includes(status)) {
    return true;
  }
  return hasCustomerRecordedPayment(job) && ["ACCEPTED", "DISPUTED"].includes(status);
}

export const MAX_COLLECTORS_PER_PARTNER_MANAGER = 2;

export function resolveCollectorSaveStatus({
  requestedStatus = "ACTIVE",
  actorRole = "MANAGER",
  existingStatus = ""
} = {}) {
  const validStatuses = ["PENDING", "ACTIVE", "SUSPENDED", "REJECTED"];
  const reqUpper = String(requestedStatus || "").trim().toUpperCase();
  const prevUpper = String(existingStatus || "").trim().toUpperCase();
  const roleUpper = String(actorRole || "MANAGER").trim().toUpperCase();
  if (roleUpper === "ADMIN" || roleUpper === "CO_ADMIN") {
    return validStatuses.includes(reqUpper) ? reqUpper : "ACTIVE";
  }
  if (!prevUpper) {
    return "PENDING";
  }
  if (prevUpper === "ACTIVE" && reqUpper === "SUSPENDED") {
    return "SUSPENDED";
  }
  if (["PENDING", "SUSPENDED", "REJECTED"].includes(prevUpper) && reqUpper === "PENDING") {
    return "PENDING";
  }
  return validStatuses.includes(prevUpper) ? prevUpper : "PENDING";
}

export function formatShortDate(millisOrTimestamp) {
  if (!millisOrTimestamp) return "Not dated";
  const ms =
    typeof millisOrTimestamp === "number"
      ? millisOrTimestamp
      : millisOrTimestamp?.seconds
      ? millisOrTimestamp.seconds * 1000
      : Number(millisOrTimestamp) || 0;
  if (!ms || ms <= 0) return "Not dated";
  try {
    return new Date(ms).toLocaleDateString("en-PH", {
      year: "numeric",
      month: "short",
      day: "numeric"
    });
  } catch {
    return new Date(ms).toISOString().slice(0, 10);
  }
}

export function parseDateInputToMillis(dateStr, fallbackMs = Date.now()) {
  const clean = String(dateStr || "").trim();
  if (!clean) return fallbackMs;
  const parsed = Date.parse(`${clean}T12:00:00`);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallbackMs;
}

export function computeCollectionBreakdown({
  grossSalesCentavos = 0,
  billsCentavos = 0,
  sharePercent = 60
} = {}) {
  const safeGross = Math.max(0, Math.trunc(Number(grossSalesCentavos) || 0));
  const safeBills = Math.max(0, Math.trunc(Number(billsCentavos) || 0));
  const netCollectibleCentavos = Math.max(0, safeGross - safeBills);
  const clampedPct = Math.min(95, Math.max(0, Number(sharePercent) || 0));
  const customerShareCentavos = Math.round((netCollectibleCentavos * clampedPct) / 100);
  const companyShareCentavos = Math.max(0, netCollectibleCentavos - customerShareCentavos);
  return {
    grossSalesCentavos: safeGross,
    billsCentavos: safeBills,
    netCollectibleCentavos,
    sharePercent: clampedPct,
    customerShareCentavos,
    companyShareCentavos
  };
}

export function resolveRecordTimestampMillis(rec = {}) {
  if (!rec) return 0;
  const candidates = [
    rec.collectedDateMillis,
    rec.logDateMillis,
    rec.paidAtMillis,
    rec.paidDateMillis,
    rec.scheduledDateMillis,
    rec.shareUpdatedAtMillis
  ];
  for (const val of candidates) {
    const n = Number(val) || 0;
    if (n > 0) return n;
  }
  if (rec.createdAt?.seconds) return rec.createdAt.seconds * 1000;
  if (Number(rec.createdAt) > 0) return Number(rec.createdAt);
  if (rec.updatedAt?.seconds) return rec.updatedAt.seconds * 1000;
  return 0;
}

export function filterPartnerHistoryAfterReset(items = [], resetAtMillis = 0) {
  const cutoff = Math.max(0, Number(resetAtMillis) || 0);
  const list = Array.isArray(items) ? items : [];
  if (cutoff <= 0) return list;
  return list.filter((item) => {
    const createdMs = item?.createdAt?.seconds
      ? item.createdAt.seconds * 1000
      : Number(item?.createdAt) || 0;
    const effectiveMs = Math.max(resolveRecordTimestampMillis(item), createdMs);
    return effectiveMs > cutoff;
  });
}

export function resolvePayoutGrossCentavos(payout = {}, fallbackSharePercent = 60) {
  if (!payout) return 0;
  const explicit = Math.trunc(Number(payout.grossSalesCentavos ?? payout.grossCentavos ?? 0) || 0);
  if (explicit > 0) return explicit;
  const amt = Math.trunc(Number(payout.amountCentavos ?? payout.shareAmountCentavos ?? payout.shareEarnedCentavos ?? 0) || 0);
  const pct = Number(payout.sharePercent ?? fallbackSharePercent ?? 60);
  if (amt > 0 && Number.isFinite(pct) && pct > 0) {
    return Math.round((amt * 100) / pct);
  }
  return 0;
}

export function summarizePartnerHistory(entries = []) {
  const list = Array.isArray(entries) ? entries : [];
  let totalGrossCentavos = 0;
  let totalSharedCentavos = 0;
  let totalBillsCentavos = 0;
  for (const e of list) {
    totalGrossCentavos += Math.max(0, Math.trunc(Number(e?.grossCentavos ?? e?.grossSalesCentavos ?? 0) || 0));
    totalSharedCentavos += Math.max(0, Math.trunc(Number(e?.shareAmountCentavos ?? e?.shareEarnedCentavos ?? 0) || 0));
    totalBillsCentavos += Math.max(0, Math.trunc(Number(e?.billsCentavos ?? 0) || 0));
  }
  return { totalGrossCentavos, totalSharedCentavos, totalBillsCentavos };
}

export function buildUnifiedPartnerHistory({
  salesLogs = [],
  payouts = [],
  collections = [],
  resetAtMillis = 0
} = {}) {
  const filteredLogs = filterPartnerHistoryAfterReset(salesLogs, resetAtMillis);
  const filteredPayouts = filterPartnerHistoryAfterReset(payouts, resetAtMillis);
  const filteredCollections = filterPartnerHistoryAfterReset(collections, resetAtMillis);

  const collectionIds = new Set(filteredCollections.map((c) => c.id).filter(Boolean));
  const entries = [];
  for (const col of filteredCollections) {
    const typeLabel = col.status === "SCHEDULED" ? "Scheduled Coin Collection" : "Collector Coin Report";
    const gross = Number(col.grossSalesCentavos) || 0;
    const bills = Number(col.billsCentavos) || 0;
    const shared = Number(col.customerShareCentavos) || 0;
    entries.push({
      id: `col_${col.id}`,
      rawId: col.id,
      type: "COLLECTION",
      kind: "COLLECTION",
      typeLabel,
      label: typeLabel,
      dateMillis: resolveRecordTimestampMillis(col),
      scheduledDateMillis: Number(col.scheduledDateMillis) || 0,
      grossCentavos: gross,
      grossSalesCentavos: gross,
      billsCentavos: bills,
      shareAmountCentavos: shared,
      shareEarnedCentavos: shared,
      sharePercent: Number(col.sharePercent) || 0,
      actorName: col.collectorName || col.collectorEmail || "Collector",
      notes: col.notes || "",
      status: col.status || "COLLECTED",
      partnerCode: col.partnerCode || ""
    });
  }
  for (const log of filteredLogs) {
    if (log.collectionId && collectionIds.has(log.collectionId)) continue;
    const isRate = log.sourceType === "RATE_UPDATE";
    const type = isRate ? "SHARE_RATE" : "SALE_SHARE";
    const kind = isRate ? "RATE_UPDATE" : "SALES_LOG";
    const typeLabel = isRate
      ? "Share Rate Updated"
      : log.sourceType === "COLLECTOR"
      ? "Collector Sales Share"
      : "Sales & Share Logged";
    const gross = Number(log.grossSalesCentavos) || 0;
    const bills = Number(log.billsCentavos) || 0;
    const shared = Number(log.shareEarnedCentavos) || 0;
    entries.push({
      id: `log_${log.id}`,
      rawId: log.id,
      type,
      kind,
      typeLabel,
      label: typeLabel,
      dateMillis: resolveRecordTimestampMillis(log),
      scheduledDateMillis: Number(log.scheduledDateMillis) || 0,
      grossCentavos: gross,
      grossSalesCentavos: gross,
      billsCentavos: bills,
      shareAmountCentavos: shared,
      shareEarnedCentavos: shared,
      sharePercent: Number(log.sharePercent) || 0,
      actorName: log.collectorName || log.recordedByName || "Partner Manager",
      notes: log.description || "",
      status: "RECORDED",
      partnerCode: log.partnerCode || ""
    });
  }
  for (const pay of filteredPayouts) {
    const shared = Number(pay.amountCentavos) || 0;
    const gross = resolvePayoutGrossCentavos(pay, pay.sharePercent);
    const typeLabel = "Share Payout Sent";
    entries.push({
      id: `pay_${pay.id}`,
      rawId: pay.id,
      type: "PAYOUT",
      kind: "PAYOUT",
      typeLabel,
      label: typeLabel,
      dateMillis: resolveRecordTimestampMillis(pay),
      scheduledDateMillis: 0,
      grossCentavos: gross,
      grossSalesCentavos: gross,
      billsCentavos: 0,
      shareAmountCentavos: shared,
      shareEarnedCentavos: shared,
      sharePercent: Number(pay.sharePercent) || 0,
      actorName: pay.processedByName || "Partner Manager",
      notes: `${pay.method || "Payout"} ${pay.referenceNumber ? `Ref: ${pay.referenceNumber}` : ""} ${pay.notes || ""}`.trim(),
      status: pay.status || "PAID",
      partnerCode: pay.partnerCode || ""
    });
  }
  return entries.sort((a, b) => (b.dateMillis || 0) - (a.dateMillis || 0));
}

export function shouldReturnJobToOpenOnScheduleChange(
  actorRole = "TECHNICIAN",
  scheduleStatus = "ON_SCHEDULE",
  rescheduledByCustomer = false
) {
  const roleUpper = String(actorRole || "").trim().toUpperCase();
  const statusUpper = String(scheduleStatus || "").trim().toUpperCase();
  return (
    roleUpper === "TECHNICIAN" &&
    (["RESCHEDULED", "DELAYED"].includes(statusUpper) || Boolean(rescheduledByCustomer))
  );
}

export function areaTokenMatches(candidate = "", targetArea = "") {
  const cand = String(candidate || "").trim().toLowerCase();
  const targ = String(targetArea || "").trim().toLowerCase();
  if (!cand || !targ) return false;
  if (cand === targ || cand.includes(targ) || targ.includes(cand)) return true;
  const norm = (s) => s.replace(/\bcity\b/gi, "").replace(/[^a-z0-9]+/gi, " ").trim();
  const cNorm = norm(cand);
  const tNorm = norm(targ);
  return Boolean(cNorm && tNorm && (cNorm === tNorm || cNorm.includes(tNorm) || tNorm.includes(cNorm)));
}

export function resolvePartnerAssignmentForArea({
  cityArea = "",
  partnerDepartments = [],
  branches = [],
  partnerManagers = []
} = {}) {
  const area = String(cityArea || "").trim();
  const depts = Array.isArray(partnerDepartments) ? partnerDepartments.filter((d) => d && d.active !== false) : [];
  const activeBranches = Array.isArray(branches) ? branches.filter((b) => b && b.active !== false) : [];
  const mgrList = Array.isArray(partnerManagers) ? partnerManagers : [];

  const matchedDept = area
    ? depts.find(
        (d) =>
          (Array.isArray(d.coverageAreas) && d.coverageAreas.some((a) => areaTokenMatches(a, area))) ||
          areaTokenMatches(d.branchName, area) ||
          areaTokenMatches(d.name, area)
      ) || null
    : null;

  const matchedBranch = area
    ? activeBranches.find(
        (b) =>
          areaTokenMatches(b.cityArea, area) ||
          (Array.isArray(b.coverageAreas) && b.coverageAreas.some((a) => areaTokenMatches(a, area))) ||
          areaTokenMatches(b.name, area)
      ) ||
      (matchedDept?.branchId ? activeBranches.find((b) => b.id === matchedDept.branchId) || null : null)
    : null;

  const deptViaBranch =
    !matchedDept && matchedBranch
      ? depts.find(
          (d) =>
            d.branchId === matchedBranch.id ||
            (Array.isArray(d.coverageAreas) && d.coverageAreas.some((a) => areaTokenMatches(a, matchedBranch.cityArea)))
        ) || null
      : matchedDept;

  const resolvedMgrEmail =
    (deptViaBranch?.managerEmails || []).find((e) => String(e || "").trim())?.trim().toLowerCase() ||
    (matchedBranch?.partnerManagerEmails || []).find((e) => String(e || "").trim())?.trim().toLowerCase() ||
    "";
  const resolvedMgr = resolvedMgrEmail
    ? mgrList.find((m) => String(m?.email || "").trim().toLowerCase() === resolvedMgrEmail)
    : null;
  const resolvedMgrName = resolvedMgrEmail
    ? String(resolvedMgr?.displayName || "").trim() || resolvedMgrEmail.split("@")[0]
    : "";

  return {
    departmentId: deptViaBranch?.id || "",
    branchId: matchedBranch?.id || deptViaBranch?.branchId || "",
    branchName: matchedBranch?.name || deptViaBranch?.branchName || "",
    assignedManagerEmail: resolvedMgrEmail,
    assignedManagerName: resolvedMgrName
  };
}

export function doesPartnerManagerOwnPartner({
  managerEmail = "",
  isAdmin = false,
  partner = {},
  partnerDepartments = [],
  branches = []
} = {}) {
  if (isAdmin) return true;
  const normEmail = String(managerEmail || "").trim().toLowerCase();
  if (!normEmail) return false;

  const assignedEmail = String(partner?.assignedManagerEmail || "").trim().toLowerCase();
  if (assignedEmail) {
    return assignedEmail === normEmail;
  }

  const depts = Array.isArray(partnerDepartments) ? partnerDepartments : [];
  const brs = Array.isArray(branches) ? branches : [];

  if (partner?.departmentId) {
    const dept = depts.find((d) => d.id === partner.departmentId);
    if (dept) {
      return (dept.managerEmails || []).some((e) => String(e || "").trim().toLowerCase() === normEmail);
    }
  }

  if (partner?.branchId) {
    const branch = brs.find((b) => b.id === partner.branchId);
    if (branch && (branch.partnerManagerEmails || []).some((e) => String(e || "").trim().toLowerCase() === normEmail)) {
      return true;
    }
    const linkedDept = depts.find((d) => d.branchId === partner.branchId);
    if (linkedDept && (linkedDept.managerEmails || []).some((e) => String(e || "").trim().toLowerCase() === normEmail)) {
      return true;
    }
  }

  if (partner?.cityArea) {
    const matchingDepts = depts.filter(
      (d) =>
        d &&
        d.active !== false &&
        ((Array.isArray(d.coverageAreas) && d.coverageAreas.some((a) => areaTokenMatches(a, partner.cityArea))) ||
          areaTokenMatches(d.branchName, partner.cityArea))
    );
    if (matchingDepts.length > 0) {
      return matchingDepts.some((d) => (d.managerEmails || []).some((e) => String(e || "").trim().toLowerCase() === normEmail));
    }
    const matchingBranches = brs.filter(
      (b) =>
        b &&
        b.active !== false &&
        (areaTokenMatches(b.cityArea, partner.cityArea) ||
          (Array.isArray(b.coverageAreas) && b.coverageAreas.some((a) => areaTokenMatches(a, partner.cityArea))))
    );
    if (matchingBranches.length > 0) {
      return matchingBranches.some((b) =>
        (b.partnerManagerEmails || []).some((e) => String(e || "").trim().toLowerCase() === normEmail)
      );
    }
  }
  return false;
}

export function filterPartnersForPartnerManager({
  managerEmail = "",
  isAdmin = false,
  partners = [],
  partnerDepartments = [],
  branches = []
} = {}) {
  const list = Array.isArray(partners) ? partners : [];
  if (isAdmin) return list;
  return list.filter((partner) =>
    doesPartnerManagerOwnPartner({
      managerEmail,
      isAdmin: false,
      partner,
      partnerDepartments,
      branches
    })
  );
}

export const VISITOR_ONLINE_WINDOW_MILLIS = 90_000;
export const VISITOR_IDLE_WINDOW_MILLIS = 5 * 60_000;

export function getEffectiveVisitorState(session = {}, nowMillis = Date.now()) {
  const rawStatus = String(session?.status || "").trim().toUpperCase();
  if (rawStatus === "OFFLINE") return "OFFLINE";
  const lastSeen = Number(session?.lastSeenAtMillis || 0);
  if (lastSeen <= 0) return rawStatus === "IDLE" ? "IDLE" : "ONLINE";
  const age = Math.max(0, Number(nowMillis) - lastSeen);
  if (age > VISITOR_IDLE_WINDOW_MILLIS) return "OFFLINE";
  if (rawStatus === "IDLE" || age > VISITOR_ONLINE_WINDOW_MILLIS) return "IDLE";
  return "ONLINE";
}

export function formatVisitorSurfaceLabel(surface = "", activeTab = "") {
  const cleanSurface = String(surface || "APP").trim().toUpperCase();
  const cleanTab = String(activeTab || "").trim();
  const baseMap = {
    STOREFRONT: "Public Storefront",
    AUTH: "Sign-In",
    CUSTOMER_WORKSPACE: "Customer Hub",
    TECHNICIAN_WORKSPACE: "Technician Hub",
    MANAGER_WORKSPACE: "Operations Mgr",
    PARTNER_MANAGER_WORKSPACE: "Partner Mgr",
    PARTNER_COLLECTOR_WORKSPACE: "Collector",
    ADMIN_DASHBOARD: "Admin Hub",
    JOB_DETAIL: "Job Detail"
  };
  const base = baseMap[cleanSurface] || cleanSurface.replace(/_/g, " ");
  return cleanTab ? `${base} • ${cleanTab}` : base;
}

export function formatRelativeLastSeen(lastSeenAtMillis = 0, nowMillis = Date.now()) {
  const ts = Number(lastSeenAtMillis || 0);
  if (ts <= 0) return "Unknown";
  const diffSec = Math.max(0, Math.floor((Number(nowMillis) - ts) / 1000));
  if (diffSec < 15) return "Just now";
  if (diffSec < 60) return `${diffSec}s ago`;
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
  return `${Math.floor(diffSec / 3600)}h ago`;
}

export function summarizeVisitorSessions(sessions = [], nowMillis = Date.now()) {
  const list = Array.isArray(sessions) ? sessions : [];
  let onlineCount = 0;
  let idleCount = 0;
  let offlineCount = 0;
  let webCount = 0;
  let androidCount = 0;
  let guestCount = 0;
  let customerCount = 0;
  let techCount = 0;
  let managerCount = 0;
  let adminCount = 0;
  const surfaceCounts = new Map();

  for (const s of list) {
    if (!s) continue;
    const state = getEffectiveVisitorState(s, nowMillis);
    if (state === "OFFLINE") {
      offlineCount += 1;
      continue;
    }
    if (state === "IDLE") idleCount += 1;
    else onlineCount += 1;

    const plat = String(s.platform || "").trim().toUpperCase();
    if (plat === "WEB") webCount += 1;
    else if (plat === "ANDROID") androidCount += 1;

    const role = String(s.visitorRole || "").trim().toUpperCase();
    if (role === "GUEST") guestCount += 1;
    else if (role === "CUSTOMER") customerCount += 1;
    else if (role === "TECHNICIAN") techCount += 1;
    else if (role === "MANAGER" || role === "PARTNER_COLLECTOR") managerCount += 1;
    else if (role === "ADMIN" || role === "CO_ADMIN") adminCount += 1;

    const surfLabel = formatVisitorSurfaceLabel(s.surface, s.activeTab);
    surfaceCounts.set(surfLabel, (surfaceCounts.get(surfLabel) || 0) + 1);
  }

  const topSurfaces = [...surfaceCounts.entries()]
    .sort((a, b) => b[1] - a[1])
    .slice(0, 5)
    .map(([surface, count]) => ({ surface, count }));

  return {
    liveTotal: onlineCount + idleCount,
    onlineCount,
    idleCount,
    offlineCount,
    webCount,
    androidCount,
    guestCount,
    customerCount,
    techCount,
    managerCount,
    adminCount,
    topSurfaces
  };
}

export function filterVisitorSessions(
  sessions = [],
  { filter = "ALL_LIVE", includeOffline = false, nowMillis = Date.now() } = {}
) {
  const list = Array.isArray(sessions) ? sessions : [];
  const normFilter = String(filter || "ALL_LIVE").trim().toUpperCase();
  const rank = { ONLINE: 0, IDLE: 1, OFFLINE: 2 };
  return list
    .filter((s) => {
      if (!s) return false;
      const state = getEffectiveVisitorState(s, nowMillis);
      if (!includeOffline && state === "OFFLINE") return false;
      const plat = String(s.platform || "").trim().toUpperCase();
      const role = String(s.visitorRole || "").trim().toUpperCase();
      if (normFilter === "WEB" || normFilter === "ANDROID") {
        return plat === normFilter;
      }
      if (normFilter === "GUESTS") return role === "GUEST";
      if (normFilter === "SIGNED_IN") return role !== "GUEST";
      return true;
    })
    .sort((a, b) => {
      const sa = rank[getEffectiveVisitorState(a, nowMillis)] ?? 2;
      const sb = rank[getEffectiveVisitorState(b, nowMillis)] ?? 2;
      if (sa !== sb) return sa - sb;
      return Number(b.lastSeenAtMillis || 0) - Number(a.lastSeenAtMillis || 0);
    });
}

export const ANNOUNCEMENT_POPUP_DURATION_MS = 5000;

export function isInAppMessengerBrowser(userAgent = "") {
  const ua = String(userAgent || "");
  return /FBAN|FBAV|FB_IAB|FBIOS|FB4A|Messenger|Instagram|WhatsApp|Telegram|Viber|Line\/|MicroMessenger|BytedanceWebview/i.test(ua);
}

export function buildExternalBrowserLaunchUrl(rawUrl = "", userAgent = "") {
  const cleanUrl = normalizeBrowserUrl(rawUrl, APP_INVITE_BASE_URL);
  const ua = String(userAgent || "");
  const isAndroid = /Android/i.test(ua);
  if (isAndroid && isInAppMessengerBrowser(ua)) {
    try {
      const parsed = new URL(cleanUrl);
      const scheme = parsed.protocol.replace(":", "") || "https";
      return `intent://${parsed.host}${parsed.pathname}${parsed.search}${parsed.hash}#Intent;scheme=${scheme};package=com.android.chrome;S.browser_fallback_url=${encodeURIComponent(cleanUrl)};end`;
    } catch {
      return cleanUrl;
    }
  }
  return cleanUrl;
}

export function normalizeAdSenseClientId(raw = "") {
  const clean = String(raw || "").trim();
  if (/^ca-pub-\d{10,20}$/.test(clean)) return clean;
  if (/^pub-\d{10,20}$/.test(clean)) return `ca-${clean}`;
  return "";
}

export function normalizeAdSenseSlotId(raw = "") {
  const clean = String(raw || "").trim();
  return /^\d{6,20}$/.test(clean) ? clean : "";
}

export function normalizeAdSenseConfig(settings = null) {
  const enabled = Boolean(settings?.adsenseEnabled);
  const clientId = normalizeAdSenseClientId(settings?.adsenseClientId || "");
  const slotId = normalizeAdSenseSlotId(settings?.adsenseSlotId || "");
  return {
    enabled,
    clientId,
    slotId,
    isConfigured: Boolean(clientId),
    shouldRenderAds: enabled && Boolean(clientId)
  };
}

export function doesAnnouncementTargetWorkspace(announcement = {}, workspaceMode = "CUSTOMER") {
  if (!announcement || announcement.active === false) return false;
  const targets = Array.isArray(announcement.targetRoles)
    ? announcement.targetRoles.map((r) => String(r || "").trim().toUpperCase()).filter(Boolean)
    : ["CUSTOMER", "TECHNICIAN", "MANAGER"];
  if (targets.length === 0) return false;
  if (targets.includes("ALL")) return true;

  const mode = String(workspaceMode || "CUSTOMER").trim().toUpperCase();
  if (mode === "CUSTOMER" && targets.includes("CUSTOMER")) return true;
  if (mode === "TECHNICIAN" && targets.includes("TECHNICIAN")) return true;
  if (["MANAGER", "PARTNER_MANAGER", "PARTNER_COLLECTOR"].includes(mode) && targets.includes("MANAGER")) return true;
  if (mode === "ADMIN" && (targets.includes("ADMIN") || Boolean(announcement.includeAdminPreview))) return true;
  return false;
}

export function shouldShowAnnouncementPopup(
  announcement = {},
  {
    workspaceMode = "CUSTOMER",
    seenIds = null,
    sessionStartedAtMillis = Date.now(),
    nowMillis = Date.now(),
    isLiveArrival = false
  } = {}
) {
  if (!announcement?.id) return false;
  if (seenIds && typeof seenIds.has === "function" && seenIds.has(announcement.id)) return false;
  if (!doesAnnouncementTargetWorkspace(announcement, workspaceMode)) return false;
  if (isLiveArrival) return true;
  const serverSec = Number(announcement.createdAt?.seconds || 0);
  const createdMs = Math.max(Number(announcement.createdAtMillis || 0), serverSec > 0 ? serverSec * 1000 : 0);
  if (createdMs <= 0) return false;
  // Allow 120s clock-skew tolerance on initial workspace entry
  const cutoff = Math.min(Number(sessionStartedAtMillis || nowMillis), nowMillis) - 120_000;
  return createdMs >= cutoff;
}



