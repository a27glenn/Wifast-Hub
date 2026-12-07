import {
  APP_INVITE_BASE_URL,
  BEEP_PRESETS,
  JOB_STATUS_LABELS,
  ORDER_STATUS_LABELS,
  PRODUCT_CATEGORIES,
  PRODUCT_SHARE_BASE_URL,
  REPAIR_CATEGORIES,
  TIME_SLOTS,
  doesManagerControlJobDepartment,
  formatCentavos,
  generateAccountNumberForUid,
  getDepartmentScopedTechnicians,
  normalizeBeepConfig,
  parsePesosToCentavos,
  sortTechniciansOnlineFirst,
  tierForPoints,
  computePartnerTier,
  isPartnerHighRisk,
  computeRoiBreakEven,
  shouldTriggerAutoPayout,
  buildPartnerRevenueAnalytics,
  exportPartnersCsv,
  formatActionableErrorWithNextStep,
  filterPartnersForPartnerManager,
  PISOWIFI_PARTNER_AGREEMENT_TEXT
} from "/shared-logic.mjs";

import {
  adminVerifyPayment,
  assignTechnicianToJob,
  assignTechnicianToProductOrder,
  clearAllNotifications,
  deleteBranch,
  deleteDepartment,
  deleteMarketplaceBanner,
  deleteNotification,
  deleteProduct,
  deleteRepairJob,
  deleteTechnicianAccount,
  emitActionableErrorNotification,
  grantOrCreatePisoWifiPartner,
  managerCreateCustomerRepairJob,
  managerCreateTechnicianAccount,
  managerMarkJobCompleted,
  markAllNotificationsRead,
  markNotificationRead,
  processAffiliatePayout,
  processPartnerPayout,
  publishJobToOpen,
  recordPartnerSaleAndCheckRisk,
  reviewTechnicianClaim,
  saveBranch,
  saveDepartment,
  saveManagerOperationalSettings,
  saveMarketplaceBanner,
  savePartnerDepartment,
  saveProduct,
  setTechnicianApprovalStatus,
  updateAffiliateReferralStatus,
  updateJobInfoAndRemarks,
  updateManagerProfileSelf,
  updatePartnerFinancialConfig,
  updateProductOrderStatus,
  uploadPartnerDocument
} from "/firebase-service.mjs";

import {
  HISTORY_JOB_STATUSES,
  computeRevenueBuckets,
  escapeHtml,
  formatDateTime,
  renderAvatarBadge,
  renderPartnerMapClusterSvg,
  renderRevenueSvgChart,
  statusPillClass,
  toSortMillis,
  triggerCsvDownload
} from "/ui-helpers.mjs";

import { mountPartnerDashboardCharts } from "/chart-renderer.mjs";

export const MANAGER_TABS = [
  { id: "mgr-overview", icon: "📊", title: "Manager Operations Overview", subtitle: "Monitor repair claims, revenue, and team dispatch." },
  { id: "mgr-customers", icon: "👥", title: "Registered Customers", subtitle: "View customer profiles, phone numbers, and job volume." },
  { id: "mgr-techs", icon: "👷", title: "Technicians Directory", subtitle: "Create, approve, suspend, or remove technician accounts." },
  { id: "mgr-repairs", icon: "🔧", title: "Repair Dispatch & Job Orders", subtitle: "Review new requests, approve claims, assign techs, or mark jobs completed." },
  { id: "mgr-partners", icon: "📡", title: "PisoWiFi Partners", subtitle: "Partner revenue share, high-risk thresholds, payouts, analytics, ROI & documents." },
  { id: "mgr-shop", icon: "🛒", title: "Marketplace, Banners & Deliveries", subtitle: "Manage products, clickable promo banners, and online/offline delivery couriers." },
  { id: "mgr-analytics", icon: "📈", title: "Revenue Charts, Links & Beep Sound", subtitle: "Daily/weekly/monthly revenue, editable URLs, notification beep & affiliate payouts." },
  { id: "mgr-alerts", icon: "🔔", title: "Alerts & Desktop Shortcut", subtitle: "Live notifications and desktop quick-launch settings." }
];

const mgrUiState = {
  customerSearch: "",
  techSearch: "",
  techFilter: "ALL",
  repairFilter: "ALL",
  analyticsPeriod: "WEEKLY",
  editingDeptId: null,
  deptCategories: new Set(),
  deptManagers: new Set(),
  deptTechs: new Set(),
  editingProductId: null,
  pendingProductImage: "",
  editingBannerId: null,
  pendingBannerImage: "",
  editingJobId: null,
  pendingMgrPhoto: "",
  repairSearch: "",
  createJobForCustomerId: null,
  editingBranchId: null,
  branchPartnerMgrs: new Set(),
  selectedPartnerId: null,
  partnerFilterDeptId: "ALL",
  roiHardwarePesos: 18500,
  roiMonthlyRevPesos: 4800,
  roiSharePct: 60
};

export function renderManagerOverviewTab(panel, ctx) {
  const jobs = ctx.state.allJobs;
  const techs = ctx.state.allTechnicians;
  const orders = ctx.state.allOrders;
  const payments = ctx.state.allPayments || [];
  const affPayouts = ctx.state.allAffiliatePayouts;

  const pendingJobs = jobs.filter((j) => j.status === "PENDING");
  const pendingClaims = jobs.filter((j) => j.requestedTechnicianId && j.managerApprovalStatus === "PENDING");
  const pendingTechs = techs.filter((t) => t.approvalStatus === "PENDING");
  const pendingPayments = payments.filter((p) => p.verificationStatus === "PENDING");
  const pendingAff = affPayouts.filter((p) => p.status === "PENDING");
  const completedRepairsRev = jobs
    .filter((j) => ["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(j.status))
    .reduce((s, j) => s + Number(j.quotedTotalCentavos || 0), 0);
  const deliveredOrdersRev = orders
    .filter((o) => o.status === "DELIVERED")
    .reduce((s, o) => s + Number(o.totalCentavos || 0), 0);

  const mgrRec = ctx.state.roleAuth.myManagerRecord;
  const userEmail = ctx.state.currentUser?.email || "";

  panel.innerHTML = `
    <div class="grid-3">
      <div class="stat-card">
        <div class="stat-label">Pending Job Review</div>
        <div class="stat-value">${escapeHtml(pendingJobs.length)}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Pending Tech Claims</div>
        <div class="stat-value">${escapeHtml(pendingClaims.length)}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Combined Revenue</div>
        <div class="stat-value" style="color:#6EE7B7;">${escapeHtml(formatCentavos(completedRepairsRev + deliveredOrdersRev))}</div>
      </div>
    </div>

    ${
      pendingClaims.length > 0
        ? `
      <div class="card mt-12">
        <h3>⏳ Pending Technician Job Claims (${pendingClaims.length})</h3>
        ${pendingClaims
          .map(
            (job) => `
          <div class="card-inset">
            <div class="row-between">
              <div>
                <strong class="mono">${escapeHtml(job.jobCode)}</strong> — ${escapeHtml(job.category)} (${escapeHtml(job.deviceModel)})
                <div class="small muted mt-8">Technician <strong>${escapeHtml(job.requestedTechnicianName || "Technician")}</strong> requested this job • 📍 ${escapeHtml(job.cityArea)}</div>
              </div>
              <div class="row-gap">
                <button class="btn btn-emerald btn-sm" data-mgr-approve-claim="${escapeHtml(job.id)}" type="button">Approve Claim</button>
                <button class="btn btn-danger btn-sm" data-mgr-decline-claim="${escapeHtml(job.id)}" type="button">Decline</button>
              </div>
            </div>
          </div>`
          )
          .join("")}
      </div>`
        : ""
    }

    ${
      pendingJobs.length > 0
        ? `
      <div class="card mt-12">
        <h3>📥 New Customer Requests Awaiting Dispatch (${pendingJobs.length})</h3>
        ${pendingJobs
          .slice(0, 8)
          .map(
            (job) => `
          <div class="card-inset">
            <div class="row-between">
              <div>
                <strong class="mono">${escapeHtml(job.jobCode)}</strong> • ${escapeHtml(job.category)} — ${escapeHtml(job.deviceModel)}
                <div class="small muted mt-8">👤 ${escapeHtml(job.customerName)} • 📍 ${escapeHtml(job.cityArea)}</div>
              </div>
              <div class="row-gap">
                <button class="btn btn-primary btn-sm" data-mgr-publish="${escapeHtml(job.id)}" type="button">Open for Techs</button>
                <button class="btn btn-outline btn-sm" data-mgr-open-job="${escapeHtml(job.id)}" type="button">Assign / Details</button>
              </div>
            </div>
          </div>`
          )
          .join("")}
      </div>`
        : ""
    }

    ${
      pendingPayments.length > 0
        ? `
      <div class="card mt-12">
        <h3>💳 Pending Customer Payment Verifications (${pendingPayments.length})</h3>
        ${pendingPayments
          .slice(0, 10)
          .map(
            (pay) => `
          <div class="card-inset">
            <div class="row-between">
              <div>
                <strong class="mono">${escapeHtml(pay.jobCode)}</strong> — ${escapeHtml(formatCentavos(pay.amountCentavos))} via ${escapeHtml(pay.method)}
                <div class="small muted mt-8">Ref: <span class="mono">${escapeHtml(pay.referenceNumber || "N/A")}</span> • Customer: ${escapeHtml(pay.customerName || "Customer")}</div>
              </div>
              <div class="row-gap">
                <button class="btn btn-emerald btn-sm" data-mgr-pay-ok="${escapeHtml(pay.id)}" type="button">Verify Payment</button>
                <button class="btn btn-danger btn-sm" data-mgr-pay-no="${escapeHtml(pay.id)}" type="button">Reject</button>
              </div>
            </div>
          </div>`
          )
          .join("")}
      </div>`
        : ""
    }

    <div class="grid-2 mt-12">
      <div class="card">
        <h3>Operational Action Queue</h3>
        <div class="small mt-12">
          <div>• Pending Payment Verifications: <strong>${escapeHtml(pendingPayments.length)}</strong></div>
          <div class="mt-8">• Pending Technician Verifications: <strong>${escapeHtml(pendingTechs.length)}</strong></div>
          <div class="mt-8">• Pending Affiliate Payout Requests: <strong>${escapeHtml(pendingAff.length)}</strong></div>
          <div class="mt-8">• Active Product Orders: <strong>${escapeHtml(orders.filter((o) => !["DELIVERED", "CANCELLED"].includes(o.status)).length)}</strong></div>
          <div class="mt-8">• Departments Configured: <strong>${escapeHtml(ctx.state.departments.length)}</strong></div>
        </div>
        <div class="row-gap mt-16">
          <button class="btn btn-outline btn-sm" data-mgr-jump="mgr-repairs" type="button">Go to Dispatch</button>
          <button class="btn btn-outline btn-sm" data-mgr-jump="mgr-customers" type="button">Customer Directory</button>
          <button class="btn btn-outline btn-sm" data-mgr-jump="mgr-analytics" type="button">Revenue &amp; Links</button>
        </div>
      </div>

      ${
        mgrRec
          ? `
        <form id="mgrSelfProfileForm" class="card">
          <h3>My Manager Contact &amp; Photo</h3>
          <div class="small muted">${escapeHtml(mgrRec.displayName || "Manager")} • ${escapeHtml(userEmail)}</div>
          <label class="mt-12">
            Contact Phone Number
            <input id="mgrSelfPhone" type="tel" value="${escapeHtml(mgrRec.phone || "")}" placeholder="0917 123 4567" />
          </label>
          <label class="mt-8">
            Update Manager Photo
            <input id="mgrSelfPhotoFile" type="file" accept="image/*" />
          </label>
          <button id="mgrSelfSaveBtn" class="btn btn-primary btn-sm mt-12" type="submit">Save Contact Info</button>
        </form>`
          : `<div class="card"><h3>Admin Oversight Active</h3><p class="small muted">You are viewing the Manager Operations Dashboard with elevated permissions.</p></div>`
      }
    </div>
  `;

  panel.querySelectorAll("[data-mgr-approve-claim]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const job = jobs.find((j) => j.id === btn.dataset.mgrApproveClaim);
      if (!job) return;
      btn.disabled = true;
      try {
        await reviewTechnicianClaim(job, true, ctx.getActorName(), ctx.getActorRole(), ctx.state.departments);
        ctx.showToast(`Approved ${job.requestedTechnicianName} for ${job.jobCode}`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

  panel.querySelectorAll("[data-mgr-decline-claim]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const job = jobs.find((j) => j.id === btn.dataset.mgrDeclineClaim);
      if (!job) return;
      btn.disabled = true;
      try {
        await reviewTechnicianClaim(job, false, ctx.getActorName(), ctx.getActorRole(), ctx.state.departments);
        ctx.showToast(`Declined claim on ${job.jobCode}`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

  panel.querySelectorAll("[data-mgr-pay-ok]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const pay = payments.find((p) => p.id === btn.dataset.mgrPayOk);
      if (!pay) return;
      btn.disabled = true;
      try {
        await adminVerifyPayment(pay, true, "", ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Verified payment for ${pay.jobCode}!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

  panel.querySelectorAll("[data-mgr-pay-no]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const pay = payments.find((p) => p.id === btn.dataset.mgrPayNo);
      if (!pay) return;
      const reason = window.prompt(`Reason for rejecting ${pay.jobCode} payment:`, "Reference not found");
      if (reason === null) return;
      btn.disabled = true;
      try {
        await adminVerifyPayment(pay, false, reason, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Rejected payment for ${pay.jobCode}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

  panel.querySelectorAll("[data-mgr-publish]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const job = jobs.find((j) => j.id === btn.dataset.mgrPublish);
      if (!job) return;
      btn.disabled = true;
      try {
        await publishJobToOpen(job, ctx.getActorName(), job.departmentId || "", ctx.getActorRole());
        ctx.showToast(`${job.jobCode} opened for Technicians!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

  panel.querySelectorAll("[data-mgr-open-job]").forEach((btn) =>
    btn.addEventListener("click", () => ctx.openJobModal(btn.dataset.mgrOpenJob))
  );
  panel.querySelectorAll("[data-mgr-jump]").forEach((btn) =>
    btn.addEventListener("click", () => ctx.switchTab(btn.dataset.mgrJump))
  );

  panel.querySelector("#mgrSelfPhotoFile")?.addEventListener("change", async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    try {
      mgrUiState.pendingMgrPhoto = await ctx.compressImageFileToBase64(file);
      ctx.showToast("Manager photo ready to save.");
    } catch (err) {
      ctx.showToast(err.message, true);
    }
  });

  panel.querySelector("#mgrSelfProfileForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#mgrSelfSaveBtn");
    btn.disabled = true;
    try {
      await updateManagerProfileSelf(userEmail, {
        phone: panel.querySelector("#mgrSelfPhone").value,
        photoBase64: mgrUiState.pendingMgrPhoto
      });
      mgrUiState.pendingMgrPhoto = "";
      ctx.showToast("Manager profile updated!");
    } catch (err) {
      ctx.showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  });
}

export function renderCustomersDirectoryTab(panel, ctx) {
  const q = mgrUiState.customerSearch.trim().toLowerCase();
  const customers = ctx.state.allUsers.filter((u) => {
    const acct = u.accountNumber || generateAccountNumberForUid(u.uid || u.id);
    if (!q) return true;
    const hay = `${acct} ${u.displayName || ""} ${u.email || ""} ${u.phone || ""} ${u.city || ""}`.toLowerCase();
    return hay.includes(q);
  });

  const targetCustomer = mgrUiState.createJobForCustomerId
    ? ctx.state.allUsers.find((u) => (u.uid || u.id) === mgrUiState.createJobForCustomerId)
    : null;
  const activeCategories =
    ctx.state.categories?.length > 0
      ? ctx.state.categories.filter((c) => c.active !== false).map((c) => c.name)
      : REPAIR_CATEGORIES;
  const todayIso = new Date().toISOString().slice(0, 10);

  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div>
          <h3>Registered Customers &amp; Account Numbers (${customers.length})</h3>
          <div class="small muted">Search by customer Account #, name, email, or phone — or create a repair request directly when they text/call.</div>
        </div>
        <input id="mgrCustSearch" type="search" style="max-width:380px;" value="${escapeHtml(mgrUiState.customerSearch)}" placeholder="Search account # (WFA-...), name, phone..." />
      </div>
    </div>

    ${
      targetCustomer
        ? `
      <form id="mgrCreateCustomerJobForm" class="card mt-12">
        <div class="row-between">
          <div>
            <h3>➕ Create Repair Request for ${escapeHtml(targetCustomer.displayName || "Customer")}</h3>
            <div class="small muted">Account #: <strong class="mono">${escapeHtml(targetCustomer.accountNumber || generateAccountNumberForUid(targetCustomer.uid || targetCustomer.id))}</strong> • 📞 ${escapeHtml(targetCustomer.phone || "No phone on file")}</div>
          </div>
          <button id="mgrCancelCreateCustJob" class="btn btn-outline btn-sm" type="button">Cancel</button>
        </div>
        <div class="form-grid mt-12">
          <label>
            Service Category
            <select id="mcjCat">
              ${activeCategories.map((c) => `<option value="${escapeHtml(c)}">${escapeHtml(c)}</option>`).join("")}
            </select>
          </label>
          <label>Device / Unit Model * <input id="mcjDevice" type="text" placeholder="e.g., LPB PisoWiFi Vendo" required /></label>
          <label>Contact Phone * <input id="mcjPhone" type="tel" value="${escapeHtml(targetCustomer.phone || "")}" placeholder="0917 123 4567" required /></label>
          <label>City / Area * <input id="mcjCity" type="text" value="${escapeHtml(targetCustomer.city || "")}" placeholder="e.g., Quezon City" required /></label>
          <label>Visit Date <input id="mcjDate" type="date" min="${escapeHtml(todayIso)}" value="${escapeHtml(todayIso)}" /></label>
          <label>
            Time Slot
            <select id="mcjSlot">
              ${TIME_SLOTS.map((s) => `<option value="${escapeHtml(s)}">${escapeHtml(s)}</option>`).join("")}
            </select>
          </label>
        </div>
        <label class="mt-8">Full Site Address * <input id="mcjAddr" type="text" value="${escapeHtml(targetCustomer.address || "")}" placeholder="House/Unit #, Street, Barangay" required /></label>
        <label class="mt-8">Problem Description * <textarea id="mcjDesc" rows="2" placeholder="Describe the issue reported via SMS/Messenger..." required></textarea></label>
        <div class="row-gap mt-12">
          <button id="mcjSubmitBtn" class="btn btn-emerald" type="submit">Create Repair Job for Customer</button>
        </div>
      </form>`
        : ""
    }

    <div class="grid-2 mt-12">
      ${
        customers.length === 0
          ? `<div class="card"><p class="muted">No matching users found.</p></div>`
          : customers
              .slice(0, 60)
              .map((u) => {
                const uidKey = u.uid || u.id;
                const acctNum = u.accountNumber || generateAccountNumberForUid(uidKey);
                const jobCount = ctx.state.allJobs.filter((j) => j.customerId === uidKey).length;
                return `
                <div class="card">
                  <div class="card-header">
                    <div class="row-gap">
                      ${renderAvatarBadge(u, 42)}
                      <div>
                        <div class="row-gap">
                          <strong>${escapeHtml(u.displayName || "WiFast User")}</strong>
                          <span class="pill pill-info mono">${escapeHtml(acctNum)}</span>
                        </div>
                        <div class="small muted">${escapeHtml(u.email || "Phone Sign-In")}</div>
                      </div>
                    </div>
                    <span class="pill pill-info">${escapeHtml(u.role || "CUSTOMER")}</span>
                  </div>
                  <div class="row-between mt-8">
                    <div class="small muted">
                      📞 ${escapeHtml(u.phone || "No phone")} • 📍 ${escapeHtml(u.city || "Philippines")} • 🔧 ${escapeHtml(jobCount)} jobs
                    </div>
                    <button class="btn btn-primary btn-sm" data-cust-new-job="${escapeHtml(uidKey)}" type="button">➕ Create Repair</button>
                  </div>
                </div>`;
              })
              .join("")
      }
    </div>
  `;

  panel.querySelector("#mgrCustSearch")?.addEventListener("input", (ev) => {
    mgrUiState.customerSearch = ev.target.value;
    renderCustomersDirectoryTab(panel, ctx);
    const inp = panel.querySelector("#mgrCustSearch");
    if (inp) {
      inp.focus();
      inp.setSelectionRange(inp.value.length, inp.value.length);
    }
  });
  panel.querySelectorAll("[data-cust-new-job]").forEach((btn) => {
    btn.addEventListener("click", () => {
      mgrUiState.createJobForCustomerId = btn.dataset.custNewJob;
      renderCustomersDirectoryTab(panel, ctx);
    });
  });
  panel.querySelector("#mgrCancelCreateCustJob")?.addEventListener("click", () => {
    mgrUiState.createJobForCustomerId = null;
    renderCustomersDirectoryTab(panel, ctx);
  });
  panel.querySelector("#mgrCreateCustomerJobForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!targetCustomer) return;
    const btn = panel.querySelector("#mcjSubmitBtn");
    btn.disabled = true;
    try {
      const dateVal = panel.querySelector("#mcjDate").value;
      const slotVal = panel.querySelector("#mcjSlot").value;
      const prefMillis = dateVal ? new Date(`${dateVal}T09:00:00`).getTime() : 0;
      const prefSched = dateVal ? `${dateVal} • ${slotVal}` : slotVal;
      const res = await managerCreateCustomerRepairJob({
        customer: targetCustomer,
        category: panel.querySelector("#mcjCat").value,
        deviceModel: panel.querySelector("#mcjDevice").value,
        problemDescription: panel.querySelector("#mcjDesc").value,
        cityArea: panel.querySelector("#mcjCity").value,
        fullAddress: panel.querySelector("#mcjAddr").value,
        contactPhone: panel.querySelector("#mcjPhone").value,
        preferredSchedule: prefSched,
        preferredDateMillis: Number.isFinite(prefMillis) ? prefMillis : 0,
        platformSettings: ctx.state.platformSettings,
        actorName: ctx.getActorName(),
        actorRole: ctx.getActorRole()
      });
      mgrUiState.createJobForCustomerId = null;
      ctx.showToast(`Created ${res.jobCode} for ${targetCustomer.displayName || "customer"}!`);
      ctx.switchTab("mgr-repairs");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

export function renderTechManagementTab(panel, ctx) {
  const q = mgrUiState.techSearch.trim().toLowerCase();
  const techs = ctx.state.allTechnicians.filter((t) => {
    if (mgrUiState.techFilter !== "ALL" && t.approvalStatus !== mgrUiState.techFilter) return false;
    if (q) {
      const hay = `${t.displayName || ""} ${t.phone || ""} ${t.serviceArea || ""} ${(t.specialties || []).join(" ")}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  const users = ctx.state.allUsers || [];
  const depts = ctx.state.departments || [];

  panel.innerHTML = `
    <form id="mgrCreateTechForm" class="card mb-12">
      <h3>➕ Create / Onboard Technician Account</h3>
      <p class="small muted">Activate an existing Google-registered user as an approved WiFast Technician (with verification profile).</p>
      <div class="form-grid mt-12">
        <label>
          Select Registered User
          <select id="mtUserSelect">
            <option value="">— Pick user or enter UID manually below —</option>
            ${users
              .slice(0, 80)
              .map((u) => `<option value="${escapeHtml(u.uid || u.id)}">${escapeHtml(u.displayName || u.email || u.id)} (${escapeHtml(u.email || "")})</option>`)
              .join("")}
          </select>
        </label>
        <label>User UID * <input id="mtUid" type="text" placeholder="Firebase User UID" required /></label>
        <label>Display Name * <input id="mtName" type="text" placeholder="Juan Dela Cruz" required /></label>
        <label>Email <input id="mtEmail" type="email" placeholder="tech@example.com" /></label>
        <label>Mobile Phone * <input id="mtPhone" type="tel" placeholder="09171234567" required /></label>
        <label>Service Area * <input id="mtArea" type="text" placeholder="Quezon City / Metro Manila" required /></label>
        <label>Commission Rate (%) <input id="mtComm" type="number" min="5" max="50" value="20" /></label>
        <label>
          Primary Specialty
          <select id="mtSpec">
            ${REPAIR_CATEGORIES.map((c) => `<option value="${escapeHtml(c)}">${escapeHtml(c)}</option>`).join("")}
          </select>
        </label>
      </div>
      ${
        depts.length > 0
          ? `<div class="chip-row mt-8"><span class="small muted">Assign Departments:</span>${depts
              .map((d) => `<label class="small"><input type="checkbox" class="mt-dept-cb" value="${escapeHtml(d.id)}" /> ${escapeHtml(d.name)}</label>`)
              .join(" ")}</div>`
          : ""
      }
      <button id="mtCreateBtn" class="btn btn-emerald btn-sm mt-12" type="submit">Create &amp; Approve Technician</button>
    </form>

    <div class="card">
      <div class="row-between">
        <div class="chip-row">
          ${["ALL", "PENDING", "APPROVED", "SUSPENDED", "REJECTED"]
            .map(
              (f) => `<button type="button" class="chip ${mgrUiState.techFilter === f ? "active" : ""}" data-tech-filter="${f}">${f}</button>`
            )
            .join("")}
        </div>
        <input id="mgrTechSearch" type="search" style="max-width:300px;" value="${escapeHtml(mgrUiState.techSearch)}" placeholder="Search technician..." />
      </div>
    </div>

    <div class="grid-2 mt-12">
      ${
        techs.length === 0
          ? `<div class="card"><p class="muted">No technicians in this filter.</p></div>`
          : techs
              .map((t) => {
                const tid = t.techId || t.id;
                const pts = Math.max(0, Math.trunc(Number(t.rewardPoints || 0)));
                const tier = String(t.rewardTier || tierForPoints(pts)).toUpperCase();
                return `
                <div class="card">
                  <div class="card-header">
                    <div class="row-gap">
                      ${renderAvatarBadge(t, 42)}
                      <div>
                        <div class="row-gap">
                          <strong>${escapeHtml(t.displayName || "Technician")}</strong>
                          <span class="pill ${statusPillClass(t.approvalStatus)}">${escapeHtml(t.approvalStatus || "PENDING")}</span>
                          <span class="pill ${t.isOnline ? "pill-success" : "pill-warning"}">${t.isOnline ? "Online" : "Offline"}</span>
                          <span class="reward-tier-pill reward-tier-pill--${escapeHtml(tier.toLowerCase())}">🏆 ${escapeHtml(tier)} (${pts} pts)</span>
                        </div>
                        <div class="small muted mt-8">📞 ${escapeHtml(t.phone || "No phone")} • 📍 ${escapeHtml(t.serviceArea || "Philippines")} • ⭐ ${escapeHtml(Number(t.ratingAvg || 0).toFixed(1))}</div>
                      </div>
                    </div>
                  </div>
                  <div class="small muted">Specialties: ${escapeHtml((t.specialties || []).join(", ") || "General")}</div>
                  <div class="row-gap mt-12">
                    ${
                      t.approvalStatus !== "APPROVED"
                        ? `<button class="btn btn-emerald btn-sm" data-tech-act="APPROVED" data-tech-id="${escapeHtml(tid)}" type="button">Approve</button>`
                        : ""
                    }
                    ${
                      t.approvalStatus !== "SUSPENDED"
                        ? `<button class="btn btn-outline btn-sm" data-tech-act="SUSPENDED" data-tech-id="${escapeHtml(tid)}" type="button">Suspend</button>`
                        : ""
                    }
                    ${
                      t.approvalStatus === "PENDING"
                        ? `<button class="btn btn-danger btn-sm" data-tech-act="REJECTED" data-tech-id="${escapeHtml(tid)}" type="button">Reject</button>`
                        : ""
                    }
                    ${
                      ["SUSPENDED", "REJECTED", "PENDING"].includes(t.approvalStatus)
                        ? `<button class="btn btn-danger btn-sm" data-tech-del="${escapeHtml(tid)}" type="button">Delete Account</button>`
                        : ""
                    }
                  </div>
                </div>`;
              })
              .join("")
      }
    </div>
  `;

  panel.querySelectorAll("[data-tech-filter]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.techFilter = btn.dataset.techFilter;
      renderTechManagementTab(panel, ctx);
    })
  );
  panel.querySelector("#mgrTechSearch")?.addEventListener("input", (ev) => {
    mgrUiState.techSearch = ev.target.value;
    renderTechManagementTab(panel, ctx);
    const inp = panel.querySelector("#mgrTechSearch");
    if (inp) {
      inp.focus();
      inp.setSelectionRange(inp.value.length, inp.value.length);
    }
  });
  panel.querySelectorAll("[data-tech-act]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const tech = ctx.state.allTechnicians.find((t) => (t.techId || t.id) === btn.dataset.techId);
      if (!tech) return;
      btn.disabled = true;
      try {
        await setTechnicianApprovalStatus(tech, btn.dataset.techAct, "", ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`${tech.displayName} set to ${btn.dataset.techAct}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelector("#mtUserSelect")?.addEventListener("change", (ev) => {
    const selected = users.find((u) => (u.uid || u.id) === ev.target.value);
    if (!selected) return;
    panel.querySelector("#mtUid").value = selected.uid || selected.id || "";
    panel.querySelector("#mtName").value = selected.displayName || "";
    panel.querySelector("#mtEmail").value = selected.email || "";
    panel.querySelector("#mtPhone").value = selected.phone || "";
    panel.querySelector("#mtArea").value = selected.cityArea || "";
  });

  panel.querySelector("#mgrCreateTechForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#mtCreateBtn");
    btn.disabled = true;
    try {
      const deptIds = [...panel.querySelectorAll(".mt-dept-cb:checked")].map((cb) => cb.value);
      await managerCreateTechnicianAccount(
        {
          uidInput: panel.querySelector("#mtUid").value,
          email: panel.querySelector("#mtEmail").value,
          displayName: panel.querySelector("#mtName").value,
          phone: panel.querySelector("#mtPhone").value,
          serviceArea: panel.querySelector("#mtArea").value,
          specialties: [panel.querySelector("#mtSpec").value || "Pisowifi Repair"],
          commissionRatePercent: Number(panel.querySelector("#mtComm").value || 20),
          departmentIds: deptIds
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast("Technician account created and approved!");
      ev.target.reset();
    } catch (err) {
      const friendly = formatActionableErrorWithNextStep(err);
      ctx.showToast(friendly, true);
      emitActionableErrorNotification("Technician Onboarding Failed", err);
    } finally {
      btn.disabled = false;
    }
  });

  panel.querySelectorAll("[data-tech-del]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const tech = ctx.state.allTechnicians.find((t) => (t.techId || t.id) === btn.dataset.techDel);
      if (!tech) return;
      if (!window.confirm(`Permanently delete technician ${tech.displayName}?`)) return;
      btn.disabled = true;
      try {
        await deleteTechnicianAccount(tech, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Deleted technician ${tech.displayName}.`);
      } catch (err) {
        ctx.showToast(formatActionableErrorWithNextStep(err), true);
        btn.disabled = false;
      }
    })
  );
}

export function renderRepairDispatchTab(panel, ctx) {
  const approvedTechs = ctx.state.allTechnicians.filter((t) => t.approvalStatus === "APPROVED");
  const sorted = [...ctx.state.allJobs].sort((a, b) => toSortMillis(b.updatedAt || b.createdAt) - toSortMillis(a.updatedAt || a.createdAt));
  const q = mgrUiState.repairSearch.trim().toLowerCase();
  const isAdminUser = ctx.getActorRole() === "ADMIN" || Boolean(ctx.state.roleAuth?.isAdmin);
  const userEmail = ctx.state.currentUser?.email || "";

  const filtered = sorted.filter((j) => {
    if (q) {
      const acct = j.customerAccountNumber || generateAccountNumberForUid(j.customerId || "");
      const hay = `${j.jobCode || ""} ${acct} ${j.customerName || ""} ${j.deviceModel || ""} ${j.category || ""} ${j.cityArea || ""}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    switch (mgrUiState.repairFilter) {
      case "PENDING":
        return j.status === "PENDING";
      case "CLAIMS":
        return Boolean(j.requestedTechnicianId) && j.managerApprovalStatus === "PENDING";
      case "OPEN":
        return j.status === "OPEN";
      case "ACTIVE":
        return !HISTORY_JOB_STATUSES.has(j.status) && !["PENDING", "OPEN"].includes(j.status);
      case "HISTORY":
        return HISTORY_JOB_STATUSES.has(j.status);
      default:
        return true;
    }
  });

  const editingJob = mgrUiState.editingJobId ? sorted.find((j) => j.id === mgrUiState.editingJobId) : null;

  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div class="chip-row">
          ${[
            { k: "ALL", lbl: `All (${sorted.length})` },
            { k: "PENDING", lbl: `Pending Review (${sorted.filter((j) => j.status === "PENDING").length})` },
            { k: "CLAIMS", lbl: `Tech Claims (${sorted.filter((j) => j.requestedTechnicianId && j.managerApprovalStatus === "PENDING").length})` },
            { k: "OPEN", lbl: `Open (${sorted.filter((j) => j.status === "OPEN").length})` },
            { k: "ACTIVE", lbl: "Ongoing" },
            { k: "HISTORY", lbl: "Completed / History" }
          ]
            .map(
              (f) => `<button type="button" class="chip ${mgrUiState.repairFilter === f.k ? "active" : ""}" data-rep-filter="${f.k}">${escapeHtml(f.lbl)}</button>`
            )
            .join("")}
        </div>
        <input id="mgrRepairSearch" type="search" style="max-width:340px;" value="${escapeHtml(mgrUiState.repairSearch)}" placeholder="Search job # (WF-...), account # (WFA-...), or customer..." />
      </div>
    </div>

    ${
      editingJob
        ? `
      <form id="mgrEditJobForm" class="card mt-12">
        <div class="row-between">
          <h3>Edit Job Info &amp; Remarks (${escapeHtml(editingJob.jobCode)})</h3>
          <button id="mgrCancelEditJob" class="btn btn-outline btn-sm" type="button">Cancel</button>
        </div>
        <div class="form-grid mt-12">
          <label>Device Model * <input id="ejModel" type="text" value="${escapeHtml(editingJob.deviceModel)}" required /></label>
          <label>City / Area * <input id="ejCity" type="text" value="${escapeHtml(editingJob.cityArea)}" required /></label>
          <label>Preferred Schedule <input id="ejSched" type="text" value="${escapeHtml(editingJob.preferredSchedule || "Flexible")}" /></label>
          <label>
            Department
            <select id="ejDept">
              <option value="">None</option>
              ${ctx.state.departments
                .map(
                  (d) => `<option value="${escapeHtml(d.id)}" ${editingJob.departmentId === d.id ? "selected" : ""}>${escapeHtml(d.name)}</option>`
                )
                .join("")}
            </select>
          </label>
        </div>
        <label class="mt-8">Problem Description * <textarea id="ejDesc" rows="2" required>${escapeHtml(editingJob.problemDescription)}</textarea></label>
        <div class="form-grid mt-8">
          <label>Schedule Remarks <input id="ejRemarks" type="text" value="${escapeHtml(editingJob.scheduleRemarks || "")}" placeholder="Dispatch remarks for team/customer" /></label>
          <label>Latest Notes <input id="ejNotes" type="text" value="${escapeHtml(editingJob.latestNotes || "")}" /></label>
        </div>
        <button id="ejSaveBtn" class="btn btn-primary btn-sm mt-12" type="submit">Save Job Updates</button>
      </form>`
        : ""
    }

    <div class="mt-12">
      ${
        filtered.length === 0
          ? `<div class="card"><p class="muted">No job orders in this filter.</p></div>`
          : filtered
              .slice(0, 60)
              .map((job) => {
                const canManageDept = doesManagerControlJobDepartment(userEmail, isAdminUser, job, ctx.state.departments);
                const scopedTechs = getDepartmentScopedTechnicians(
                  approvedTechs,
                  job,
                  userEmail,
                  isAdminUser,
                  ctx.state.departments
                );
                const custAcct = job.customerAccountNumber || (job.customerId ? generateAccountNumberForUid(job.customerId) : "");
                return `
            <div class="card">
              <div class="card-header">
                <div>
                  <div class="row-gap">
                    <strong class="mono">${escapeHtml(job.jobCode)}</strong>
                    ${custAcct ? `<span class="pill pill-info mono">${escapeHtml(custAcct)}</span>` : ""}
                    <span class="pill ${statusPillClass(job.status)}">${escapeHtml(JOB_STATUS_LABELS[job.status] || job.status)}</span>
                    ${job.requestedTechnicianId && job.managerApprovalStatus === "PENDING" ? `<span class="pill pill-warning">Claim: ${escapeHtml(job.requestedTechnicianName)}</span>` : ""}
                    ${!canManageDept ? `<span class="pill pill-danger">🔒 Other Department</span>` : ""}
                  </div>
                  <div class="mt-8"><strong>${escapeHtml(job.category)}</strong> — ${escapeHtml(job.deviceModel)}</div>
                </div>
                <div class="row-gap">
                  <button class="btn btn-outline btn-sm" data-edit-job="${escapeHtml(job.id)}" type="button">Edit</button>
                  <button class="btn btn-primary btn-sm" data-open-job="${escapeHtml(job.id)}" type="button">Open Details</button>
                  <button class="btn btn-danger btn-sm" data-del-job="${escapeHtml(job.id)}" type="button">Delete</button>
                </div>
              </div>
              <p class="small muted">${escapeHtml(job.problemDescription)}</p>
              <div class="small muted">👤 ${escapeHtml(job.customerName)} • 📍 ${escapeHtml(job.cityArea)} • 👷 ${escapeHtml(job.technicianName || "Unassigned")} ${job.preferredSchedule ? `• 📅 ${escapeHtml(job.preferredSchedule)}` : ""} ${Number(job.quotedTotalCentavos) > 0 ? `• 🧾 ${escapeHtml(formatCentavos(job.quotedTotalCentavos))}` : ""}</div>

              <div class="row-gap mt-12">
                ${job.status === "PENDING" ? `<button class="btn btn-emerald btn-sm" data-pub-job="${escapeHtml(job.id)}" type="button">Open for Techs</button>` : ""}
                ${
                  job.requestedTechnicianId && job.managerApprovalStatus === "PENDING"
                    ? `<button class="btn btn-emerald btn-sm" data-app-claim="${escapeHtml(job.id)}" type="button" ${!canManageDept ? "disabled" : ""}>Approve Claim (${escapeHtml(job.requestedTechnicianName)})</button>
                       <button class="btn btn-danger btn-sm" data-dec-claim="${escapeHtml(job.id)}" type="button">Decline Claim</button>`
                    : ""
                }
                <select style="max-width:220px;" data-assign-sel="${escapeHtml(job.id)}" ${!canManageDept ? "disabled" : ""}>
                  <option value="">${canManageDept ? "Assign Dept Technician..." : "Department Restricted"}</option>
                  ${sortTechniciansOnlineFirst(scopedTechs)
                    .map(
                      (t) => `<option value="${escapeHtml(t.techId || t.id)}" ${job.technicianId === (t.techId || t.id) ? "selected" : ""}>${t.isOnline ? "🟢 Online" : "⚪ Offline"} — ${escapeHtml(t.displayName)}</option>`
                    )
                    .join("")}
                </select>
                <button class="btn btn-outline btn-sm" data-assign-btn="${escapeHtml(job.id)}" type="button" ${!canManageDept ? "disabled" : ""}>Assign</button>
                ${
                  !HISTORY_JOB_STATUSES.has(job.status)
                    ? `<button class="btn btn-emerald btn-sm" data-mgr-complete-job="${escapeHtml(job.id)}" type="button">✓ Mark Completed</button>`
                    : ""
                }
              </div>
            </div>`;
              })
              .join("")
      }
    </div>
  `;

  panel.querySelector("#mgrRepairSearch")?.addEventListener("input", (ev) => {
    mgrUiState.repairSearch = ev.target.value;
    renderRepairDispatchTab(panel, ctx);
    const inp = panel.querySelector("#mgrRepairSearch");
    if (inp) {
      inp.focus();
      inp.setSelectionRange(inp.value.length, inp.value.length);
    }
  });
  panel.querySelectorAll("[data-rep-filter]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.repairFilter = btn.dataset.repFilter;
      renderRepairDispatchTab(panel, ctx);
    })
  );
  panel.querySelectorAll("[data-open-job]").forEach((btn) =>
    btn.addEventListener("click", () => ctx.openJobModal(btn.dataset.openJob))
  );
  panel.querySelectorAll("[data-edit-job]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.editingJobId = btn.dataset.editJob;
      renderRepairDispatchTab(panel, ctx);
    })
  );
  panel.querySelector("#mgrCancelEditJob")?.addEventListener("click", () => {
    mgrUiState.editingJobId = null;
    renderRepairDispatchTab(panel, ctx);
  });
  panel.querySelector("#mgrEditJobForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!editingJob) return;
    const btn = panel.querySelector("#ejSaveBtn");
    btn.disabled = true;
    try {
      await updateJobInfoAndRemarks(
        editingJob,
        {
          deviceModel: panel.querySelector("#ejModel").value,
          cityArea: panel.querySelector("#ejCity").value,
          preferredSchedule: panel.querySelector("#ejSched").value,
          departmentId: panel.querySelector("#ejDept").value,
          problemDescription: panel.querySelector("#ejDesc").value,
          scheduleRemarks: panel.querySelector("#ejRemarks").value,
          latestNotes: panel.querySelector("#ejNotes").value
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      mgrUiState.editingJobId = null;
      ctx.showToast(`Updated ${editingJob.jobCode}!`);
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
  panel.querySelectorAll("[data-pub-job]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const job = sorted.find((j) => j.id === btn.dataset.pubJob);
      if (!job) return;
      btn.disabled = true;
      try {
        await publishJobToOpen(job, ctx.getActorName(), job.departmentId || "", ctx.getActorRole());
        ctx.showToast(`${job.jobCode} published to Open Jobs!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-app-claim]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const job = sorted.find((j) => j.id === btn.dataset.appClaim);
      if (!job) return;
      btn.disabled = true;
      try {
        await reviewTechnicianClaim(job, true, ctx.getActorName(), ctx.getActorRole(), ctx.state.departments);
        ctx.showToast(`Approved claim on ${job.jobCode}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-dec-claim]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const job = sorted.find((j) => j.id === btn.dataset.decClaim);
      if (!job) return;
      btn.disabled = true;
      try {
        await reviewTechnicianClaim(job, false, ctx.getActorName(), ctx.getActorRole(), ctx.state.departments);
        ctx.showToast(`Declined claim on ${job.jobCode}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-assign-btn]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const job = sorted.find((j) => j.id === btn.dataset.assignBtn);
      const sel = panel.querySelector(`[data-assign-sel="${btn.dataset.assignBtn}"]`);
      const tech = approvedTechs.find((t) => (t.techId || t.id) === sel?.value);
      if (!job || !tech) return ctx.showToast("Select a technician first.", true);
      btn.disabled = true;
      try {
        await assignTechnicianToJob(job, tech, ctx.getActorName(), ctx.getActorRole(), ctx.state.departments);
        ctx.showToast(`Assigned ${tech.displayName} to ${job.jobCode}!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-del-job]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const job = sorted.find((j) => j.id === btn.dataset.delJob);
      if (!job) return;
      if (!window.confirm(`Delete job order ${job.jobCode} permanently?`)) return;
      btn.disabled = true;
      try {
        await deleteRepairJob(job, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Deleted job order ${job.jobCode}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-mgr-complete-job]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const job = sorted.find((j) => j.id === btn.dataset.mgrCompleteJob);
      if (!job) return;
      if (!window.confirm(`Mark repair job ${job.jobCode} as COMPLETED?`)) return;
      btn.disabled = true;
      try {
        await managerMarkJobCompleted(job, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Job ${job.jobCode} marked COMPLETED!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
}

export function renderDepartmentsTab(panel, ctx) {
  const depts = ctx.state.departments;
  const activeMgrs = ctx.state.allManagers.filter((m) => m.status === "ACTIVE");
  const approvedTechs = ctx.state.allTechnicians.filter((t) => t.approvalStatus === "APPROVED");
  const categories = ctx.getAvailableCategories();
  const editing = mgrUiState.editingDeptId ? depts.find((d) => d.id === mgrUiState.editingDeptId) : null;

  panel.innerHTML = `
    <div class="grid-2">
      <form id="deptForm" class="card">
        <div class="row-between">
          <h3>${editing ? `Edit Department: ${escapeHtml(editing.name)}` : "Create New Department"}</h3>
          ${editing ? `<button id="deptCancelEdit" class="btn btn-outline btn-sm" type="button">New Dept</button>` : ""}
        </div>
        <div class="form-grid mt-12">
          <label>Department Name * <input id="deptName" type="text" value="${escapeHtml(editing?.name || "")}" placeholder="e.g., Visayas PisoWiFi Ops" required /></label>
          <label>Max Managers (min 2) <input id="deptMaxMgr" type="number" min="2" max="20" value="${escapeHtml(editing?.maxManagers || 2)}" /></label>
        </div>
        <label class="mt-8">Description <input id="deptDesc" type="text" value="${escapeHtml(editing?.description || "")}" placeholder="Responsibilities & coverage area" /></label>

        <div class="mt-12">
          <div class="small" style="font-weight:600;margin-bottom:6px;">Service Categories</div>
          <div class="chip-row">
            ${categories
              .map(
                (c) => `<button type="button" class="chip ${mgrUiState.deptCategories.has(c) ? "active" : ""}" data-dept-cat="${escapeHtml(c)}">${escapeHtml(c)}</button>`
              )
              .join("")}
          </div>
        </div>

        <div class="mt-12">
          <div class="small" style="font-weight:600;margin-bottom:6px;">Assign Managers (${mgrUiState.deptManagers.size})</div>
          <div class="chip-row">
            ${
              activeMgrs.length === 0
                ? `<span class="small muted">No active managers yet.</span>`
                : activeMgrs
                    .map((m) => {
                      const em = String(m.email || "").toLowerCase();
                      return `<button type="button" class="chip ${mgrUiState.deptManagers.has(em) ? "active" : ""}" data-dept-mgr="${escapeHtml(em)}">${escapeHtml(m.displayName || em)}</button>`;
                    })
                    .join("")
            }
          </div>
        </div>

        <div class="mt-12">
          <div class="small" style="font-weight:600;margin-bottom:6px;">Assign Technicians (${mgrUiState.deptTechs.size})</div>
          <div class="chip-row">
            ${
              approvedTechs.length === 0
                ? `<span class="small muted">No approved technicians yet.</span>`
                : approvedTechs
                    .map((t) => {
                      const tid = t.techId || t.id;
                      return `<button type="button" class="chip ${mgrUiState.deptTechs.has(tid) ? "active" : ""}" data-dept-tech="${escapeHtml(tid)}">${escapeHtml(t.displayName)}</button>`;
                    })
                    .join("")
            }
          </div>
        </div>

        <button id="deptSaveBtn" class="btn btn-primary mt-16" type="submit">${editing ? "Update Department" : "Create Department"}</button>
      </form>

      <div>
        ${
          depts.length === 0
            ? `<div class="card"><p class="muted">No departments configured yet. Create a department with 2 Managers and assigned Technicians.</p></div>`
            : depts
                .map(
                  (d) => `
              <div class="card">
                <div class="card-header">
                  <div>
                    <strong>${escapeHtml(d.name)}</strong>
                    <div class="small muted">${escapeHtml(d.description || "")}</div>
                  </div>
                  <div class="row-gap">
                    <button class="btn btn-outline btn-sm" data-edit-dept="${escapeHtml(d.id)}" type="button">Edit</button>
                    <button class="btn btn-danger btn-sm" data-del-dept="${escapeHtml(d.id)}" type="button">Delete</button>
                  </div>
                </div>
                <div class="small muted">
                  Managers (${(d.managerEmails || []).length}/${d.maxManagers || 2}): ${escapeHtml((d.managerEmails || []).join(", ") || "None")}
                </div>
                <div class="small muted mt-8">
                  Technicians (${(d.technicianIds || []).length}): ${escapeHtml((d.technicianIds || []).map((id) => d.technicianNames?.[id] || id).join(", ") || "None")}
                </div>
                <div class="small muted mt-8">Categories: ${escapeHtml((d.serviceCategories || []).join(", ") || "All")}</div>
              </div>`
                )
                .join("")
        }
      </div>
    </div>
  `;

  panel.querySelectorAll("[data-dept-cat]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const v = btn.dataset.deptCat;
      if (mgrUiState.deptCategories.has(v)) mgrUiState.deptCategories.delete(v);
      else mgrUiState.deptCategories.add(v);
      btn.classList.toggle("active", mgrUiState.deptCategories.has(v));
    })
  );
  panel.querySelectorAll("[data-dept-mgr]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const v = btn.dataset.deptMgr;
      if (mgrUiState.deptManagers.has(v)) mgrUiState.deptManagers.delete(v);
      else mgrUiState.deptManagers.add(v);
      btn.classList.toggle("active", mgrUiState.deptManagers.has(v));
    })
  );
  panel.querySelectorAll("[data-dept-tech]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const v = btn.dataset.deptTech;
      if (mgrUiState.deptTechs.has(v)) mgrUiState.deptTechs.delete(v);
      else mgrUiState.deptTechs.add(v);
      btn.classList.toggle("active", mgrUiState.deptTechs.has(v));
    })
  );
  panel.querySelector("#deptCancelEdit")?.addEventListener("click", () => {
    mgrUiState.editingDeptId = null;
    mgrUiState.deptCategories = new Set();
    mgrUiState.deptManagers = new Set();
    mgrUiState.deptTechs = new Set();
    renderDepartmentsTab(panel, ctx);
  });
  panel.querySelectorAll("[data-edit-dept]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const d = depts.find((item) => item.id === btn.dataset.editDept);
      if (!d) return;
      mgrUiState.editingDeptId = d.id;
      mgrUiState.deptCategories = new Set(d.serviceCategories || []);
      mgrUiState.deptManagers = new Set((d.managerEmails || []).map((e) => e.toLowerCase()));
      mgrUiState.deptTechs = new Set(d.technicianIds || []);
      renderDepartmentsTab(panel, ctx);
    })
  );
  panel.querySelectorAll("[data-del-dept]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const d = depts.find((item) => item.id === btn.dataset.delDept);
      if (!d || !window.confirm(`Delete department '${d.name}'?`)) return;
      try {
        await deleteDepartment(d, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Deleted department '${d.name}'.`);
      } catch (err) {
        ctx.showToast(err.message, true);
      }
    })
  );
  panel.querySelector("#deptForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#deptSaveBtn");
    btn.disabled = true;
    try {
      const mgrNames = {};
      mgrUiState.deptManagers.forEach((em) => {
        const m = activeMgrs.find((x) => String(x.email || "").toLowerCase() === em);
        mgrNames[em] = m?.displayName || em;
      });
      const techNames = {};
      mgrUiState.deptTechs.forEach((tid) => {
        const t = approvedTechs.find((x) => (x.techId || x.id) === tid);
        techNames[tid] = t?.displayName || tid;
      });
      await saveDepartment(
        mgrUiState.editingDeptId,
        {
          name: panel.querySelector("#deptName").value,
          description: panel.querySelector("#deptDesc").value,
          maxManagers: Number(panel.querySelector("#deptMaxMgr").value || 2),
          serviceCategories: Array.from(mgrUiState.deptCategories),
          managerEmails: Array.from(mgrUiState.deptManagers),
          managerNames: mgrNames,
          technicianIds: Array.from(mgrUiState.deptTechs),
          technicianNames: techNames
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      mgrUiState.editingDeptId = null;
      mgrUiState.deptCategories = new Set();
      mgrUiState.deptManagers = new Set();
      mgrUiState.deptTechs = new Set();
      ctx.showToast("Department saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

export function renderShopManagementTab(panel, ctx) {
  const products = ctx.state.products;
  const banners = [...(ctx.state.banners || [])].sort(
    (a, b) => (Number(a.sortOrder) || 0) - (Number(b.sortOrder) || 0)
  );
  const orders = [...ctx.state.allOrders].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const approvedTechs = sortTechniciansOnlineFirst(
    ctx.state.allTechnicians.filter((t) => t.approvalStatus === "APPROVED" && !t.suspended)
  );
  const onlineCount = approvedTechs.filter((t) => t.isOnline).length;
  const offlineCount = approvedTechs.length - onlineCount;
  const editing = mgrUiState.editingProductId ? products.find((p) => p.id === mgrUiState.editingProductId) : null;
  const editingBanner = mgrUiState.editingBannerId ? banners.find((b) => b.id === mgrUiState.editingBannerId) : null;

  panel.innerHTML = `
    <div class="grid-2">
      <form id="mgrProdForm" class="card">
        <div class="row-between">
          <h3>${editing ? `Edit Product: ${escapeHtml(editing.name)}` : "Add Marketplace Product"}</h3>
          ${editing ? `<button id="prodCancelEdit" class="btn btn-outline btn-sm" type="button">Add New</button>` : ""}
        </div>
        <div class="form-grid mt-12">
          <label>Product Name * <input id="pName" type="text" value="${escapeHtml(editing?.name || "")}" required /></label>
          <label>
            Category
            <select id="pCat">
              ${PRODUCT_CATEGORIES.map((c) => `<option value="${escapeHtml(c)}" ${editing?.category === c ? "selected" : ""}>${escapeHtml(c)}</option>`).join("")}
            </select>
          </label>
          <label>Price (₱) * <input id="pPrice" type="number" step="0.01" min="1" value="${editing ? (Number(editing.priceCentavos || 0) / 100).toFixed(2) : ""}" required /></label>
          <label>Stock Qty * <input id="pStock" type="number" min="0" value="${escapeHtml(editing?.stockCount ?? 10)}" required /></label>
          <label>Unit Label <input id="pUnit" type="text" value="${escapeHtml(editing?.unitLabel || "piece")}" /></label>
          <label>Brand / Model <input id="pBrand" type="text" value="${escapeHtml(editing?.brandModel || "")}" /></label>
        </div>
        <label class="mt-8">Description <textarea id="pDesc" rows="2">${escapeHtml(editing?.description || "")}</textarea></label>
        <label class="mt-8">Product Image (Optional) <input id="pImgFile" type="file" accept="image/*" /></label>
        <button id="pSaveBtn" class="btn btn-primary mt-12" type="submit">${editing ? "Update Product" : "Save Product"}</button>
      </form>

      <div class="card">
        <h3>Marketplace Inventory (${products.length})</h3>
        <div style="max-height:420px;overflow-y:auto;">
          ${
            products.length === 0
              ? `<p class="muted small">No products added yet.</p>`
              : products
                  .map(
                    (p) => `
                <div class="card-inset">
                  <div class="row-between">
                    <div>
                      <strong>${escapeHtml(p.name)}</strong> (${escapeHtml(p.stockCount)} ${escapeHtml(p.unitLabel || "pc")})
                      <div class="small muted">${escapeHtml(p.category)} • ${escapeHtml(formatCentavos(p.priceCentavos))}</div>
                    </div>
                    <div class="row-gap">
                      <button class="btn btn-outline btn-sm" data-edit-prod="${escapeHtml(p.id)}" type="button">Edit</button>
                      <button class="btn btn-danger btn-sm" data-del-prod="${escapeHtml(p.id)}" type="button">Delete</button>
                    </div>
                  </div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>
    </div>

    <div class="grid-2 mt-12">
      <form id="mgrBannerForm" class="card">
        <div class="row-between">
          <h3>${editingBanner ? `Edit Banner: ${escapeHtml(editingBanner.title)}` : "🎨 Add Marketplace Promo Banner"}</h3>
          ${editingBanner ? `<button id="bannerCancelEdit" class="btn btn-outline btn-sm" type="button">New Banner</button>` : ""}
        </div>
        <div class="form-grid mt-12">
          <label>Banner Title * <input id="bTitle" type="text" value="${escapeHtml(editingBanner?.title || "")}" placeholder="e.g., 20% Off Coinslots & Kits" required /></label>
          <label>Badge Tag <input id="bBadge" type="text" value="${escapeHtml(editingBanner?.badgeText ?? "PROMO")}" placeholder="PROMO / HOT / NEW" /></label>
          <label>Clickable Link URL <input id="bLink" type="url" value="${escapeHtml(editingBanner?.linkUrl || "")}" placeholder="https://..." /></label>
          <label>Sort Order <input id="bSort" type="number" min="0" max="1000" value="${escapeHtml(editingBanner?.sortOrder ?? 10)}" /></label>
        </div>
        <label class="mt-8">Subtitle / Promo Details <textarea id="bSub" rows="2" placeholder="Highlight promo details or announcement...">${escapeHtml(editingBanner?.subtitle || "")}</textarea></label>
        <label class="mt-8">Banner Image (Optional) <input id="bImgFile" type="file" accept="image/*" /></label>
        <label class="mt-8" style="flex-direction:row;align-items:center;gap:8px;">
          <input id="bActive" type="checkbox" style="width:auto;" ${editingBanner?.active !== false ? "checked" : ""} />
          Visible in Customer Marketplace
        </label>
        <button id="bSaveBtn" class="btn btn-primary btn-sm mt-12" type="submit">${editingBanner ? "Update Banner" : "Publish Banner"}</button>
      </form>

      <div class="card">
        <h3>Active &amp; Scheduled Banners (${banners.length})</h3>
        <div style="max-height:400px;overflow-y:auto;">
          ${
            banners.length === 0
              ? `<p class="muted small">No banners published yet. Add clickable promo banners here.</p>`
              : banners
                  .map(
                    (b) => `
                <div class="card-inset">
                  <div class="row-between">
                    <div>
                      <div class="row-gap">
                        <strong>${escapeHtml(b.title)}</strong>
                        ${b.badgeText ? `<span class="pill pill-info">${escapeHtml(b.badgeText)}</span>` : ""}
                        <span class="pill ${b.active !== false ? "pill-success" : "pill-warning"}">${b.active !== false ? "Active" : "Paused"}</span>
                      </div>
                      ${b.subtitle ? `<div class="small muted mt-8">${escapeHtml(b.subtitle)}</div>` : ""}
                      ${b.linkUrl ? `<div class="small mt-8"><a href="#" data-open-banner-url="${escapeHtml(b.linkUrl)}" style="color:#93C5FD;">🔗 ${escapeHtml(b.linkUrl)}</a></div>` : ""}
                    </div>
                    <div class="row-gap">
                      <button class="btn btn-outline btn-sm" data-toggle-banner="${escapeHtml(b.id)}" type="button">${b.active !== false ? "Pause" : "Activate"}</button>
                      <button class="btn btn-outline btn-sm" data-edit-banner="${escapeHtml(b.id)}" type="button">Edit</button>
                      <button class="btn btn-danger btn-sm" data-del-banner="${escapeHtml(b.id)}" type="button">Delete</button>
                    </div>
                  </div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>
    </div>

    <div class="card mt-12">
      <div class="row-between">
        <h3>Product Orders &amp; Courier Dispatch (${orders.length})</h3>
        <div class="row-gap">
          <span class="courier-badge-online">🟢 ${escapeHtml(onlineCount)} Online</span>
          <span class="courier-badge-offline">⚪ ${escapeHtml(offlineCount)} Offline</span>
        </div>
      </div>
      ${
        orders.length === 0
          ? `<p class="muted small mt-8">No product orders yet.</p>`
          : orders
              .slice(0, 40)
              .map((o) => {
                const assignedTech = approvedTechs.find((t) => (t.techId || t.id) === o.assignedTechnicianId);
                return `
            <div class="card-inset">
              <div class="row-between">
                <div>
                  <strong class="mono">${escapeHtml(o.orderCode)}</strong> — ${escapeHtml(o.productName)} × ${escapeHtml(o.quantity)} (${escapeHtml(formatCentavos(o.totalCentavos))})
                  <div class="small muted mt-8">👤 ${escapeHtml(o.customerName)} (${escapeHtml(o.contactPhone)}) • 📍 ${escapeHtml(o.deliveryAddress)}, ${escapeHtml(o.cityArea)}</div>
                  <div class="small muted mt-8 row-gap">
                    <span>Courier: <strong>${escapeHtml(o.assignedTechnicianName || "Unassigned")}</strong></span>
                    ${
                      assignedTech
                        ? `<span class="${assignedTech.isOnline ? "courier-badge-online" : "courier-badge-offline"}">${assignedTech.isOnline ? "🟢 Online" : "⚪ Offline"}</span>`
                        : ""
                    }
                  </div>
                </div>
                <span class="pill ${statusPillClass(o.status)}">${escapeHtml(ORDER_STATUS_LABELS[o.status] || o.status)}</span>
              </div>
              <div class="row-gap mt-8">
                <select style="max-width:260px;" data-ord-tech="${escapeHtml(o.id)}">
                  <option value="">Assign Courier Tech...</option>
                  ${approvedTechs
                    .map(
                      (t) => `<option value="${escapeHtml(t.techId || t.id)}" ${o.assignedTechnicianId === (t.techId || t.id) ? "selected" : ""}>${t.isOnline ? "🟢 Online" : "⚪ Offline"} — ${escapeHtml(t.displayName)} (${escapeHtml(t.serviceArea || "Area N/A")})</option>`
                    )
                    .join("")}
                </select>
                <button class="btn btn-outline btn-sm" data-ord-assign="${escapeHtml(o.id)}" type="button">Assign Courier</button>
                <select style="max-width:170px;" data-ord-status="${escapeHtml(o.id)}">
                  ${Object.keys(ORDER_STATUS_LABELS)
                    .map((st) => `<option value="${st}" ${o.status === st ? "selected" : ""}>${escapeHtml(ORDER_STATUS_LABELS[st])}</option>`)
                    .join("")}
                </select>
                <button class="btn btn-primary btn-sm" data-ord-upd="${escapeHtml(o.id)}" type="button">Update Status</button>
              </div>
            </div>`;
              })
              .join("")
      }
    </div>
  `;

  panel.querySelector("#pImgFile")?.addEventListener("change", async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    try {
      mgrUiState.pendingProductImage = await ctx.compressImageFileToBase64(file);
      ctx.showToast("Product image compressed & ready.");
    } catch (err) {
      ctx.showToast(err.message, true);
    }
  });
  panel.querySelector("#prodCancelEdit")?.addEventListener("click", () => {
    mgrUiState.editingProductId = null;
    mgrUiState.pendingProductImage = "";
    renderShopManagementTab(panel, ctx);
  });
  panel.querySelectorAll("[data-edit-prod]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.editingProductId = btn.dataset.editProd;
      mgrUiState.pendingProductImage = "";
      renderShopManagementTab(panel, ctx);
    })
  );
  panel.querySelectorAll("[data-del-prod]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const prod = products.find((p) => p.id === btn.dataset.delProd);
      if (!prod || !window.confirm(`Delete '${prod.name}'?`)) return;
      try {
        await deleteProduct(prod);
        ctx.showToast(`Deleted '${prod.name}'.`);
      } catch (err) {
        ctx.showToast(err.message, true);
      }
    })
  );
  panel.querySelector("#mgrProdForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#pSaveBtn");
    btn.disabled = true;
    try {
      await saveProduct(
        mgrUiState.editingProductId,
        {
          name: panel.querySelector("#pName").value,
          category: panel.querySelector("#pCat").value,
          priceCentavos: parsePesosToCentavos(panel.querySelector("#pPrice").value),
          stockCount: Number(panel.querySelector("#pStock").value || 0),
          unitLabel: panel.querySelector("#pUnit").value,
          brandModel: panel.querySelector("#pBrand").value,
          description: panel.querySelector("#pDesc").value,
          imageBase64: mgrUiState.pendingProductImage || editing?.imageBase64 || ""
        },
        ctx.getActorName()
      );
      mgrUiState.editingProductId = null;
      mgrUiState.pendingProductImage = "";
      ctx.showToast("Marketplace product saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });

  panel.querySelector("#bImgFile")?.addEventListener("change", async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    try {
      mgrUiState.pendingBannerImage = await ctx.compressImageFileToBase64(file);
      ctx.showToast("Banner image compressed & ready.");
    } catch (err) {
      ctx.showToast(err.message, true);
    }
  });
  panel.querySelector("#bannerCancelEdit")?.addEventListener("click", () => {
    mgrUiState.editingBannerId = null;
    mgrUiState.pendingBannerImage = "";
    renderShopManagementTab(panel, ctx);
  });
  panel.querySelectorAll("[data-edit-banner]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.editingBannerId = btn.dataset.editBanner;
      mgrUiState.pendingBannerImage = "";
      renderShopManagementTab(panel, ctx);
    })
  );
  panel.querySelectorAll("[data-toggle-banner]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const b = banners.find((item) => item.id === btn.dataset.toggleBanner);
      if (!b) return;
      btn.disabled = true;
      try {
        await saveMarketplaceBanner(
          b.id,
          { ...b, active: b.active === false },
          ctx.getActorName(),
          ctx.getActorRole()
        );
        ctx.showToast(`Banner '${b.title}' ${b.active === false ? "activated" : "paused"}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-del-banner]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const b = banners.find((item) => item.id === btn.dataset.delBanner);
      if (!b || !window.confirm(`Delete banner '${b.title}'?`)) return;
      try {
        await deleteMarketplaceBanner(b, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Deleted banner '${b.title}'.`);
      } catch (err) {
        ctx.showToast(err.message, true);
      }
    })
  );
  panel.querySelectorAll("[data-open-banner-url]").forEach((a) =>
    a.addEventListener("click", (ev) => {
      ev.preventDefault();
      ctx.openExternalUrl(a.dataset.openBannerUrl);
    })
  );
  panel.querySelector("#mgrBannerForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#bSaveBtn");
    btn.disabled = true;
    try {
      await saveMarketplaceBanner(
        mgrUiState.editingBannerId,
        {
          title: panel.querySelector("#bTitle").value,
          badgeText: panel.querySelector("#bBadge").value,
          linkUrl: panel.querySelector("#bLink").value,
          sortOrder: Number(panel.querySelector("#bSort").value || 0),
          subtitle: panel.querySelector("#bSub").value,
          imageBase64: mgrUiState.pendingBannerImage || editingBanner?.imageBase64 || "",
          active: panel.querySelector("#bActive").checked
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      mgrUiState.editingBannerId = null;
      mgrUiState.pendingBannerImage = "";
      ctx.showToast("Marketplace banner saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });

  panel.querySelectorAll("[data-ord-assign]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const order = orders.find((o) => o.id === btn.dataset.ordAssign);
      const sel = panel.querySelector(`[data-ord-tech="${btn.dataset.ordAssign}"]`);
      const tech = approvedTechs.find((t) => (t.techId || t.id) === sel?.value);
      if (!order || !tech) return ctx.showToast("Select an approved technician first.", true);
      btn.disabled = true;
      try {
        await assignTechnicianToProductOrder(order, tech, ctx.getActorName(), ctx.getActorRole(), ctx.state.departments);
        ctx.showToast(`Assigned ${tech.displayName} (${tech.isOnline ? "Online" : "Offline"}) to ${order.orderCode}!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-ord-upd]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const order = orders.find((o) => o.id === btn.dataset.ordUpd);
      const sel = panel.querySelector(`[data-ord-status="${btn.dataset.ordUpd}"]`);
      if (!order || !sel) return;
      btn.disabled = true;
      try {
        await updateProductOrderStatus(order, sel.value);
        ctx.showToast(`${order.orderCode} updated to ${sel.value}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
}

export function renderManagerAnalyticsTab(panel, ctx) {
  const cfg = ctx.state.platformSettings || {};
  const beep = normalizeBeepConfig(cfg);
  const buckets = computeRevenueBuckets(ctx.state.allJobs, ctx.state.allOrders, mgrUiState.analyticsPeriod);
  const payouts = [...ctx.state.allAffiliatePayouts].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const referrals = [...ctx.state.allAffiliateReferrals].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));

  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <h3>📈 Revenue Chart (${escapeHtml(mgrUiState.analyticsPeriod)})</h3>
        <div class="chip-row">
          ${["DAILY", "WEEKLY", "MONTHLY"]
            .map(
              (p) => `<button type="button" class="chip ${mgrUiState.analyticsPeriod === p ? "active" : ""}" data-rev-period="${p}">${p}</button>`
            )
            .join("")}
        </div>
      </div>
      <div class="mt-12">${renderRevenueSvgChart(buckets)}</div>
    </div>

    <form id="mgrOpsSettingsForm" class="card mt-12">
      <h3>Editable Links, Delivery Fee &amp; Commission Defaults</h3>
      <div class="form-grid mt-12">
        <label>Facebook Page / Messenger Link <input id="msFb" type="url" value="${escapeHtml(cfg.facebookPageUrl || "https://www.facebook.com/WiFastRepairHub")}" /></label>
        <label>App Invite Base Link <input id="msApp" type="url" value="${escapeHtml(cfg.appInviteBaseUrl || APP_INVITE_BASE_URL)}" /></label>
        <label>Product Share Base Link <input id="msProd" type="url" value="${escapeHtml(cfg.productShareBaseUrl || PRODUCT_SHARE_BASE_URL)}" /></label>
        <label>Base Delivery Fee (₱) <input id="msBaseDeliv" type="number" step="0.01" min="0" value="${(Number(cfg.deliveryBaseFeeCentavos ?? 0) / 100).toFixed(2)}" /></label>
        <label>Delivery Fee Per Km (₱) <input id="msKmDeliv" type="number" step="0.01" min="0" value="${(Number(cfg.deliveryPerKmFeeCentavos ?? 1500) / 100).toFixed(2)}" /></label>
        <label>Default Labor Rate (₱) <input id="msLabor" type="number" step="0.01" min="0" value="${(Number(cfg.defaultLaborCentavos ?? 70000) / 100).toFixed(2)}" /></label>
        <label>Affiliate Flat Bonus (₱) <input id="msAffFlat" type="number" step="0.01" min="0" value="${(Number(cfg.affiliateFlatCommissionCentavos ?? 5000) / 100).toFixed(2)}" /></label>
      </div>

      <h3 class="mt-16">🔊 Notification Beep Sound Settings (Windows &amp; Android)</h3>
      <label class="mt-8" style="flex-direction:row;align-items:center;gap:8px;">
        <input id="msBeepEnabled" type="checkbox" style="width:auto;" ${beep.enabled ? "checked" : ""} />
        Play real-time audio beep on incoming alerts &amp; dispatch notifications
      </label>
      <div class="form-grid mt-8">
        <label>
          Beep Sound Preset
          <select id="msBeepPreset">
            ${Object.entries(BEEP_PRESETS)
              .map(([k, v]) => `<option value="${k}" ${beep.preset === k ? "selected" : ""}>${escapeHtml(v.label)}</option>`)
              .join("")}
          </select>
        </label>
        <label>Tone Frequency (220–2400 Hz) <input id="msBeepFreq" type="number" min="220" max="2400" value="${escapeHtml(beep.freqHz)}" /></label>
        <label>Beep Duration (80–1500 ms) <input id="msBeepDur" type="number" min="80" max="1500" value="${escapeHtml(beep.durationMs)}" /></label>
        <label>Repeat Count (1–5) <input id="msBeepRepeat" type="number" min="1" max="5" value="${escapeHtml(beep.repeat)}" /></label>
        <label>Volume (10–100%) <input id="msBeepVol" type="number" min="10" max="100" value="${escapeHtml(beep.volume)}" /></label>
      </div>

      <div class="row-gap mt-12">
        <button id="msSaveBtn" class="btn btn-primary btn-sm" type="submit">Save Operational &amp; Beep Settings</button>
        <button id="msTestBeepBtn" class="btn btn-outline btn-sm" type="button">🔊 Test Beep Sound</button>
      </div>
    </form>

    <div class="grid-2 mt-12">
      <div class="card">
        <h3>Affiliate Payout Requests (${payouts.length})</h3>
        ${
          payouts.length === 0
            ? `<p class="muted small">No affiliate payout requests.</p>`
            : payouts
                .slice(0, 20)
                .map(
                  (p) => `
              <div class="card-inset">
                <div class="row-between">
                  <div>
                    <strong>${escapeHtml(p.affiliateName)}</strong> (<span class="mono">${escapeHtml(p.affiliateCode)}</span>)
                    <div class="small muted">${escapeHtml(p.method)} • ${escapeHtml(p.accountDetails)}</div>
                  </div>
                  <div style="text-align:right;">
                    <div class="mono"><strong>${escapeHtml(formatCentavos(p.amountCentavos))}</strong></div>
                    <span class="pill ${statusPillClass(p.status)}">${escapeHtml(p.status)}</span>
                  </div>
                </div>
                ${
                  p.status === "PENDING" || p.status === "APPROVED"
                    ? `
                  <div class="row-gap mt-8">
                    <input id="affPayRef-${escapeHtml(p.id)}" type="text" style="max-width:160px;" placeholder="Ref #" />
                    ${p.status === "PENDING" ? `<button class="btn btn-outline btn-sm" data-aff-act="APPROVED" data-aff-id="${escapeHtml(p.id)}" type="button">Approve</button>` : ""}
                    <button class="btn btn-emerald btn-sm" data-aff-act="PAID" data-aff-id="${escapeHtml(p.id)}" type="button">Mark Paid</button>
                    <button class="btn btn-danger btn-sm" data-aff-act="REJECTED" data-aff-id="${escapeHtml(p.id)}" type="button">Reject</button>
                  </div>`
                    : ""
                }
              </div>`
                )
                .join("")
        }
      </div>

      <div class="card">
        <h3>Affiliate Referrals (${referrals.length})</h3>
        ${
          referrals.length === 0
            ? `<p class="muted small">No affiliate referrals yet.</p>`
            : referrals
                .slice(0, 20)
                .map(
                  (r) => `
              <div class="card-inset">
                <div class="row-between">
                  <div class="small">
                    <strong>${escapeHtml(r.referrerName)}</strong> (${escapeHtml(r.referrerCode)}) → ${escapeHtml(r.referredName)}
                    <div class="muted">${escapeHtml(r.referralType)} • ${escapeHtml(r.relatedCode)}</div>
                  </div>
                  <div style="text-align:right;">
                    <div class="mono">${escapeHtml(formatCentavos(r.commissionCentavos))}</div>
                    <span class="pill ${statusPillClass(r.status)}">${escapeHtml(r.status)}</span>
                  </div>
                </div>
                ${
                  r.status === "PENDING"
                    ? `
                  <div class="row-gap mt-8">
                    <button class="btn btn-emerald btn-sm" data-ref-act="APPROVED" data-ref-id="${escapeHtml(r.id)}" type="button">Approve</button>
                    <button class="btn btn-danger btn-sm" data-ref-act="REJECTED" data-ref-id="${escapeHtml(r.id)}" type="button">Reject</button>
                  </div>`
                    : ""
                }
              </div>`
                )
                .join("")
        }
      </div>
    </div>
  `;

  panel.querySelectorAll("[data-rev-period]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.analyticsPeriod = btn.dataset.revPeriod;
      renderManagerAnalyticsTab(panel, ctx);
    })
  );
  panel.querySelector("#msBeepPreset")?.addEventListener("change", (ev) => {
    const presetCfg = BEEP_PRESETS[ev.target.value];
    if (presetCfg && ev.target.value !== "CUSTOM") {
      panel.querySelector("#msBeepFreq").value = String(presetCfg.freqHz);
      panel.querySelector("#msBeepDur").value = String(presetCfg.durationMs);
      panel.querySelector("#msBeepRepeat").value = String(presetCfg.repeat);
    }
  });
  panel.querySelector("#msTestBeepBtn")?.addEventListener("click", () => {
    ctx.testNotificationBeep?.({
      notificationBeepEnabled: panel.querySelector("#msBeepEnabled").checked,
      notificationBeepPreset: panel.querySelector("#msBeepPreset").value,
      notificationBeepFreqHz: Number(panel.querySelector("#msBeepFreq").value),
      notificationBeepDurationMs: Number(panel.querySelector("#msBeepDur").value),
      notificationBeepRepeat: Number(panel.querySelector("#msBeepRepeat").value),
      notificationBeepVolume: Number(panel.querySelector("#msBeepVol").value)
    });
  });
  panel.querySelector("#mgrOpsSettingsForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#msSaveBtn");
    btn.disabled = true;
    try {
      await saveManagerOperationalSettings(
        {
          facebookPageUrl: panel.querySelector("#msFb").value,
          appInviteBaseUrl: panel.querySelector("#msApp").value,
          productShareBaseUrl: panel.querySelector("#msProd").value,
          deliveryBaseFeeCentavos: parsePesosToCentavos(panel.querySelector("#msBaseDeliv").value),
          deliveryPerKmFeeCentavos: parsePesosToCentavos(panel.querySelector("#msKmDeliv").value),
          defaultLaborCentavos: parsePesosToCentavos(panel.querySelector("#msLabor").value),
          affiliateFlatCommissionCentavos: parsePesosToCentavos(panel.querySelector("#msAffFlat").value),
          notificationBeepEnabled: panel.querySelector("#msBeepEnabled").checked,
          notificationBeepPreset: panel.querySelector("#msBeepPreset").value,
          notificationBeepFreqHz: Number(panel.querySelector("#msBeepFreq").value || 880),
          notificationBeepDurationMs: Number(panel.querySelector("#msBeepDur").value || 280),
          notificationBeepRepeat: Number(panel.querySelector("#msBeepRepeat").value || 2),
          notificationBeepVolume: Number(panel.querySelector("#msBeepVol").value || 80)
        },
        ctx.getActorName()
      );
      ctx.showToast("Operational & beep sound settings saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  });
  panel.querySelectorAll("[data-aff-act]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const req = payouts.find((p) => p.id === btn.dataset.affId);
      if (!req) return;
      const ref = panel.querySelector(`#affPayRef-${req.id}`)?.value || "";
      btn.disabled = true;
      try {
        await processAffiliatePayout(req, btn.dataset.affAct, { reference: ref }, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Affiliate payout updated to ${btn.dataset.affAct}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-ref-act]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const r = referrals.find((item) => item.id === btn.dataset.refId);
      if (!r) return;
      btn.disabled = true;
      try {
        await updateAffiliateReferralStatus(r, btn.dataset.refAct, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Referral ${r.relatedCode} -> ${btn.dataset.refAct}`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
}

export function renderStaffAlertsTab(panel, ctx) {
  const alerts = [...ctx.state.notifications].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div>
          <h3>Desktop Shortcut &amp; Notifications (${alerts.length})</h3>
          <div class="small muted">Signed in as ${escapeHtml(ctx.state.currentUser?.email || "")} (${escapeHtml(ctx.state.workspaceMode)})</div>
        </div>
        <div class="row-gap">
          ${
            window.wifastDesktop?.isDesktop
              ? `<button id="staffShortcutBtn" class="btn btn-outline btn-sm" type="button">🖥️ Refresh Desktop Shortcut</button>`
              : ""
          }
          <button id="staffMarkAllReadBtn" class="btn btn-primary btn-sm" type="button">Mark All Read</button>
          <button id="staffClearAlertsBtn" class="btn btn-danger btn-sm" type="button" ${alerts.length === 0 ? "disabled" : ""}>Clear All Alerts</button>
        </div>
      </div>
    </div>

    <div class="card mt-12">
      ${
        alerts.length === 0
          ? `<p class="muted small">No alerts right now.</p>`
          : alerts
              .slice(0, 35)
              .map(
                (n) => `
            <div class="card-inset" style="border-left:3px solid ${n.read ? "var(--border)" : "var(--primary)"};">
              <div class="row-between">
                <strong>${escapeHtml(n.title)}</strong>
                <div class="row-gap">
                  ${!n.read ? `<button class="btn btn-outline btn-sm" data-s-read="${escapeHtml(n.id)}" type="button">Mark Read</button>` : `<span class="small muted">Read</span>`}
                  <button class="btn btn-ghost btn-sm" data-s-del="${escapeHtml(n.id)}" type="button" aria-label="Delete alert">✕</button>
                </div>
              </div>
              <p class="small muted mt-8">${escapeHtml(n.body)}</p>
              <div class="row-between small muted">
                <span>${escapeHtml(formatDateTime(n.createdAt))}</span>
                ${n.relatedJobId ? `<button class="btn btn-ghost btn-sm" data-s-job="${escapeHtml(n.relatedJobId)}" type="button">Open Job →</button>` : ""}
              </div>
            </div>`
              )
              .join("")
      }
    </div>
  `;

  panel.querySelector("#staffShortcutBtn")?.addEventListener("click", async () => {
    const res = await window.wifastDesktop?.createDesktopShortcut?.();
    ctx.showToast(res?.ok ? "Desktop shortcut created!" : res?.error || "Failed", !res?.ok);
  });
  panel.querySelector("#staffMarkAllReadBtn")?.addEventListener("click", async () => {
    await markAllNotificationsRead(alerts);
    ctx.showToast("All notifications marked read.");
  });
  panel.querySelector("#staffClearAlertsBtn")?.addEventListener("click", async () => {
    if (!alerts.length) return;
    await clearAllNotifications(alerts);
    ctx.showToast("All notifications cleared.");
  });
  panel.querySelectorAll("[data-s-read]").forEach((btn) =>
    btn.addEventListener("click", () => markNotificationRead(btn.dataset.sRead))
  );
  panel.querySelectorAll("[data-s-del]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      await deleteNotification(btn.dataset.sDel);
      ctx.showToast("Notification deleted.");
    })
  );
  panel.querySelectorAll("[data-s-job]").forEach((btn) =>
    btn.addEventListener("click", () => ctx.openJobModal(btn.dataset.sJob))
  );
}

export function renderBranchesTab(panel, ctx) {
  const isAdmin = ["ADMIN", "CO_ADMIN"].includes(String(ctx.getActorRole() || "").toUpperCase()) || Boolean(ctx.state.roleAuth?.isAdmin);
  const branches = ctx.state.branches || [];
  const editing = mgrUiState.editingBranchId ? branches.find((b) => b.id === mgrUiState.editingBranchId) : null;
  const activePartnerMgrs = (ctx.state.allManagers || []).filter(
    (m) => m.status === "ACTIVE" && String(m.managerType || "OPERATIONS").toUpperCase() === "PISOWIFI_PARTNER"
  );

  panel.innerHTML = `
    <form id="mgrBranchForm" class="card">
      <div class="row-between">
        <h3>${editing ? `Edit Branch (${escapeHtml(editing.name)})` : "➕ Add Active Service Branch & Area Coverage"}</h3>
        ${editing ? `<button id="brCancelEditBtn" type="button" class="btn btn-outline btn-sm">Cancel Edit</button>` : ""}
      </div>
      <p class="small muted">Admin &amp; Co-Admin only: configure active branches, covered cities/areas, and assigned PisoWiFi Partner Managers.</p>
      <div class="form-grid mt-12">
        <label>Branch Name * <input id="brName" type="text" value="${escapeHtml(editing?.name || "")}" placeholder="WiFast Lapu-Lapu Hub" required /></label>
        <label>City / Coverage Areas (comma-separated) * <input id="brCity" type="text" value="${escapeHtml(Array.isArray(editing?.coverageAreas) && editing.coverageAreas.length ? editing.coverageAreas.join(", ") : editing?.cityArea || "")}" placeholder="Lapu-Lapu City, Mactan, Cordova" required /></label>
        <label>Address <input id="brAddr" type="text" value="${escapeHtml(editing?.address || "")}" placeholder="Commonwealth Ave, QC" /></label>
        <label>Contact Phone <input id="brPhone" type="tel" value="${escapeHtml(editing?.contactPhone || "")}" placeholder="09171234567" /></label>
        <label>Latitude <input id="brLat" type="number" step="0.0001" value="${escapeHtml(editing?.latitude ?? 14.676)}" /></label>
        <label>Longitude <input id="brLng" type="number" step="0.0001" value="${escapeHtml(editing?.longitude ?? 121.0437)}" /></label>
        <label class="row-gap mt-8"><input id="brActive" type="checkbox" ${editing ? (editing.active !== false ? "checked" : "") : "checked"} /> Branch Active for Service</label>
      </div>
      <div class="mt-12">
        <div class="small" style="font-weight:600;margin-bottom:6px;">Assigned PisoWiFi Partner Managers (${mgrUiState.branchPartnerMgrs.size})</div>
        <div class="chip-row">
          ${
            activePartnerMgrs.length === 0
              ? `<span class="small muted">No active PisoWiFi Partner Managers yet.</span>`
              : activePartnerMgrs
                  .map((m) => {
                    const em = String(m.email || "").toLowerCase();
                    return `<button type="button" class="chip ${mgrUiState.branchPartnerMgrs.has(em) ? "active" : ""}" data-br-pmgr="${escapeHtml(em)}">${escapeHtml(m.displayName || em)}</button>`;
                  })
                  .join("")
          }
        </div>
      </div>
      <button id="brSaveBtn" class="btn btn-primary btn-sm mt-12" type="submit" ${isAdmin ? "" : "disabled"}>${editing ? "Update Branch" : "Save Branch"}</button>
    </form>

    <div class="grid-2 mt-12">
      ${
        branches.length === 0
          ? `<div class="card"><p class="muted">No service branches configured yet. Add your first branch above to enable local coverage detection.</p></div>`
          : branches
              .map(
                (b) => `
            <div class="card">
              <div class="row-between">
                <strong>📍 ${escapeHtml(b.name)}</strong>
                <span class="pill ${b.active !== false ? "pill-success" : "pill-warning"}">${b.active !== false ? "ACTIVE" : "PAUSED"}</span>
              </div>
              <div class="small mt-8">Area: <strong>${escapeHtml(b.cityArea)}</strong></div>
              ${
                Array.isArray(b.coverageAreas) && b.coverageAreas.length > 0
                  ? `<div class="row-gap mt-4">${b.coverageAreas.slice(0, 6).map((area) => `<span class="pill">${escapeHtml(area)}</span>`).join("")}</div>`
                  : ""
              }
              <div class="small muted">${escapeHtml(b.address || "")} • ${escapeHtml(b.contactPhone || "No phone")}</div>
              <div class="small muted mt-4">Partner Managers: <strong>${escapeHtml((b.partnerManagerEmails || []).join(", ") || "None")}</strong></div>
              ${
                isAdmin
                  ? `<div class="row-gap mt-12">
                      <button class="btn btn-outline btn-sm" data-br-edit="${escapeHtml(b.id)}" type="button">Edit</button>
                      <button class="btn btn-danger btn-sm" data-br-del="${escapeHtml(b.id)}" type="button">Delete</button>
                    </div>`
                  : ""
              }
            </div>`
              )
              .join("")
      }
    </div>
  `;

  panel.querySelectorAll("[data-br-pmgr]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const em = String(btn.dataset.brPmgr || "").toLowerCase();
      if (!em) return;
      if (mgrUiState.branchPartnerMgrs.has(em)) mgrUiState.branchPartnerMgrs.delete(em);
      else mgrUiState.branchPartnerMgrs.add(em);
      btn.classList.toggle("active", mgrUiState.branchPartnerMgrs.has(em));
    })
  );
  panel.querySelector("#brCancelEditBtn")?.addEventListener("click", () => {
    mgrUiState.editingBranchId = null;
    mgrUiState.branchPartnerMgrs = new Set();
    renderBranchesTab(panel, ctx);
  });
  panel.querySelector("#mgrBranchForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#brSaveBtn");
    btn.disabled = true;
    try {
      const rawAreas = String(panel.querySelector("#brCity").value || "")
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean);
      await saveBranch(
        mgrUiState.editingBranchId,
        {
          name: panel.querySelector("#brName").value,
          cityArea: rawAreas[0] || panel.querySelector("#brCity").value,
          coverageAreas: rawAreas,
          partnerManagerEmails: Array.from(mgrUiState.branchPartnerMgrs),
          address: panel.querySelector("#brAddr").value,
          contactPhone: panel.querySelector("#brPhone").value,
          latitude: Number(panel.querySelector("#brLat").value || 14.5995),
          longitude: Number(panel.querySelector("#brLng").value || 120.9842),
          active: panel.querySelector("#brActive").checked
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      mgrUiState.editingBranchId = null;
      mgrUiState.branchPartnerMgrs = new Set();
      ctx.showToast("Branch & area coverage saved!");
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    } finally {
      btn.disabled = false;
    }
  });
  panel.querySelectorAll("[data-br-edit]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const target = branches.find((b) => b.id === btn.dataset.brEdit);
      mgrUiState.editingBranchId = btn.dataset.brEdit;
      mgrUiState.branchPartnerMgrs = new Set((target?.partnerManagerEmails || []).map((e) => String(e).toLowerCase()));
      renderBranchesTab(panel, ctx);
    })
  );
  panel.querySelectorAll("[data-br-del]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const b = branches.find((x) => x.id === btn.dataset.brDel);
      if (!b || !window.confirm(`Delete branch ${b.name}?`)) return;
      try {
        await deleteBranch(b, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast("Branch deleted.");
      } catch (err) {
        ctx.showToast(formatActionableErrorWithNextStep(err), true);
      }
    })
  );
}

export function renderPisoWifiPartnersTab(panel, ctx) {
  const actorRoleUpper = String(ctx.getActorRole() || "").toUpperCase();
  const isAdmin = actorRoleUpper === "ADMIN" || actorRoleUpper === "CO_ADMIN" || Boolean(ctx.state.roleAuth?.isAdmin);
  const myEmail = String(ctx.state.currentUser?.email || "").trim().toLowerCase();
  const partnerDepts = ctx.state.partnerDepartments || [];
  const branches = ctx.state.branches || [];
  const partnerManagers = (ctx.state.allManagers || []).filter(
    (m) => m.status === "ACTIVE" && String(m.managerType || "OPERATIONS").toUpperCase() === "PISOWIFI_PARTNER"
  );
  const allPartners = ctx.state.pisoWifiPartners || [];
  const salesLogs = ctx.state.partnerSalesLogs || [];
  const payouts = ctx.state.partnerPayouts || [];
  const docs = ctx.state.partnerDocuments || [];
  const users = ctx.state.allUsers || [];

  const myManagedDepts = partnerDepts.filter((d) =>
    Array.isArray(d.managerEmails) && d.managerEmails.some((e) => String(e).trim().toLowerCase() === myEmail)
  );
  const myAssignedBranches = branches.filter(
    (b) =>
      Array.isArray(b.partnerManagerEmails) &&
      b.partnerManagerEmails.some((e) => String(e).trim().toLowerCase() === myEmail)
  );
  const ownerScopedPartners = filterPartnersForPartnerManager({
    managerEmail: myEmail,
    isAdmin,
    partners: allPartners,
    partnerDepartments: partnerDepts,
    branches
  });
  const scopedPartners = ownerScopedPartners.filter((p) => {
    if (mgrUiState.partnerFilterDeptId !== "ALL" && (p.departmentId || "") !== mgrUiState.partnerFilterDeptId) {
      return false;
    }
    return true;
  });
  const scopedPartnerIds = new Set(scopedPartners.map((p) => p.id));

  const selectedPartner =
    scopedPartners.find((p) => p.id === mgrUiState.selectedPartnerId) || scopedPartners[0] || null;
  const scopedSalesLogsAll = salesLogs.filter((l) => scopedPartnerIds.has(l.partnerId));
  const scopedPayoutsAll = payouts.filter((p) => scopedPartnerIds.has(p.partnerId));
  const analytics = buildPartnerRevenueAnalytics(scopedPartners, scopedSalesLogsAll, scopedPayoutsAll);
  const roi = computeRoiBreakEven({
    hardwareCostPesos: mgrUiState.roiHardwarePesos,
    monthlyGrossRevPesos: mgrUiState.roiMonthlyRevPesos,
    sharePercent: mgrUiState.roiSharePct
  });
  const totalLiability = scopedPartners.reduce((s, p) => s + Number(p.liabilityBalanceCentavos || 0), 0);
  const highRiskCount = scopedPartners.filter((p) => isPartnerHighRisk(p, p.highRiskThresholdCentavos)).length;

  panel.innerHTML = `
    <div class="grid-3">
      <div class="stat-card">
        <div class="stat-label">Active Partners (Scoped)</div>
        <div class="stat-value">${escapeHtml(scopedPartners.length)}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Outstanding Partner Liability</div>
        <div class="stat-value" style="color:#93C5FD;">${escapeHtml(formatCentavos(totalLiability))}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">High-Risk Liability Alerts</div>
        <div class="stat-value" style="color:${highRiskCount > 0 ? "#FCA5A5" : "#6EE7B7"};">${escapeHtml(highRiskCount)}</div>
      </div>
    </div>

    <div class="card mt-12">
      <div class="row-between">
        <h3>📊 Revenue Performance Dashboard</h3>
        <div class="row-gap">
          <select id="ptDeptFilter" style="max-width:220px;">
            <option value="ALL">All Partner Departments</option>
            ${partnerDepts.map((d) => `<option value="${escapeHtml(d.id)}" ${mgrUiState.partnerFilterDeptId === d.id ? "selected" : ""}>${escapeHtml(d.name)}</option>`).join("")}
          </select>
          <button id="ptExportCsvBtn" type="button" class="btn btn-outline btn-sm">⬇ Export Partners CSV</button>
        </div>
      </div>
      <div id="mgrPartnerChartsHost" class="mt-12"></div>
    </div>

    <div class="card mt-12">
      <h3>📋 PisoWiFi Partners Ledger &amp; High-Risk Threshold Status</h3>
      <div style="overflow-x:auto;" class="mt-8">
        <table style="width:100%;border-collapse:collapse;font-size:0.84rem;">
          <thead>
            <tr style="border-bottom:1px solid var(--border);text-align:left;color:#94A3B8;">
              <th style="padding:8px;">Partner ID</th>
              <th style="padding:8px;">Partner / Area</th>
              <th style="padding:8px;">Total Sales</th>
              <th style="padding:8px;">Share %</th>
              <th style="padding:8px;">Earned Share</th>
              <th style="padding:8px;">Liability Balance</th>
              <th style="padding:8px;">Status</th>
              <th style="padding:8px;">Actions</th>
            </tr>
          </thead>
          <tbody>
            ${
              scopedPartners.length === 0
                ? `<tr><td colspan="8" class="muted" style="padding:12px;">No partners match your scope yet. Create one below.</td></tr>`
                : scopedPartners
                    .map((p) => {
                      const highRisk = isPartnerHighRisk(p, p.highRiskThresholdCentavos);
                      const autoReady = shouldTriggerAutoPayout(p);
                      const tier = p.tier || computePartnerTier(p.totalSalesCentavos || 0);
                      return `
                    <tr style="border-bottom:1px solid rgba(148,163,184,0.12);">
                      <td style="padding:8px;" class="mono"><strong>${escapeHtml(p.partnerCode)}</strong><div class="small muted">${escapeHtml(tier)}</div></td>
                      <td style="padding:8px;"><strong>${escapeHtml(p.ownerName)}</strong><div class="small muted">${escapeHtml(p.cityArea || "")}${p.branchName ? ` • 📍 ${escapeHtml(p.branchName)}` : ""}${p.assignedManagerEmail ? ` • Mgr: ${escapeHtml(p.assignedManagerName || p.assignedManagerEmail)}` : ""}</div></td>
                      <td style="padding:8px;">${escapeHtml(formatCentavos(p.totalSalesCentavos || 0))}</td>
                      <td style="padding:8px;">${escapeHtml(Number(p.sharePercent || 60))}%</td>
                      <td style="padding:8px;">${escapeHtml(formatCentavos(p.totalEarnedShareCentavos || 0))}</td>
                      <td style="padding:8px;"><strong>${escapeHtml(formatCentavos(p.liabilityBalanceCentavos || 0))}</strong></td>
                      <td style="padding:8px;">
                        <span class="${highRisk ? "risk-badge-high" : "risk-badge-ok"}">${highRisk ? "⚠ HIGH RISK" : "✓ NORMAL"}</span>
                        ${autoReady ? `<div class="small" style="color:#6EE7B7;">Auto-Payout Ready</div>` : ""}
                      </td>
                      <td style="padding:8px;">
                        <button class="btn btn-outline btn-sm" type="button" data-pt-select="${escapeHtml(p.id)}">Manage</button>
                      </td>
                    </tr>`;
                    })
                    .join("")
            }
          </tbody>
        </table>
      </div>
    </div>

    ${
      selectedPartner
        ? `
      <div class="grid-2 mt-12">
        <form id="ptLogSaleForm" class="card">
          <h3>💰 Log Sales &amp; Check Risk (${escapeHtml(selectedPartner.partnerCode)})</h3>
          <div class="form-grid mt-8">
            <label>Gross Sales (₱) * <input id="ptSalePesos" type="number" step="0.01" min="1" placeholder="2500.00" required /></label>
            <label>Notes <input id="ptSaleDesc" type="text" value="Weekly PisoWiFi Voucher & Coin Sales" /></label>
          </div>
          <button id="ptLogSaleBtn" class="btn btn-emerald btn-sm mt-12" type="submit">Record Sales</button>
        </form>

        <form id="ptPayoutForm" class="card">
          <h3>💸 Financial Config &amp; Automated Payout (${escapeHtml(selectedPartner.partnerCode)})</h3>
          <div class="form-grid mt-8">
            <label>Share % <input id="ptCfgShare" type="number" min="5" max="95" value="${escapeHtml(selectedPartner.sharePercent ?? 60)}" /></label>
            <label>Payment Cycle
              <select id="ptCfgCycle">
                ${["WEEKLY", "BIWEEKLY", "MONTHLY"].map((c) => `<option value="${c}" ${selectedPartner.paymentCycle === c ? "selected" : ""}>${c}</option>`).join("")}
              </select>
            </label>
            <label>High-Risk Threshold (₱) <input id="ptCfgRisk" type="number" min="100" value="${escapeHtml(Math.round((selectedPartner.highRiskThresholdCentavos || 1000000) / 100))}" /></label>
            <label>Payout Milestone (₱) <input id="ptCfgMilestone" type="number" min="100" value="${escapeHtml(Math.round((selectedPartner.payoutMilestoneCentavos || 500000) / 100))}" /></label>
            <label>Min Rating Auto-Payout <input id="ptCfgMinRating" type="number" step="0.1" min="1" max="5" value="${escapeHtml(selectedPartner.minRatingForAutoPayout ?? 4.2)}" /></label>
            <label>Base Service Fee (₱) <input id="ptCfgBaseFee" type="number" min="0" value="${escapeHtml(Math.round((selectedPartner.baseServiceFeeCentavos || 0) / 100))}" /></label>
          </div>
          <div class="row-gap mt-12">
            <button id="ptSaveCfgBtn" class="btn btn-primary btn-sm" type="button">Save Financial Config</button>
            <button id="ptPayNowBtn" class="btn btn-emerald btn-sm" type="submit">Process Payout (${escapeHtml(formatCentavos(selectedPartner.liabilityBalanceCentavos || 0))})</button>
          </div>
        </form>
      </div>`
        : ""
    }

    <div class="grid-2 mt-12">
      <form id="ptCreatePartnerForm" class="card">
        <h3>➕ Grant / Configure PisoWiFi Partner</h3>
        <div class="form-grid mt-8">
          <label>
            Select User *
            <select id="ptOwnerSelect" required>
              <option value="">— Select Registered User —</option>
              ${users.slice(0, 80).map((u) => `<option value="${escapeHtml(u.uid || u.id)}">${escapeHtml(u.displayName || u.email || u.id)}</option>`).join("")}
            </select>
          </label>
          <label>City / Area * <input id="ptCity" type="text" placeholder="Quezon City" required /></label>
          ${
            isAdmin
              ? `<label>Department
                  <select id="ptNewDept">
                    <option value="">Auto-Match by Area</option>
                    ${partnerDepts.map((d) => `<option value="${escapeHtml(d.id)}">${escapeHtml(d.name)}</option>`).join("")}
                  </select>
                </label>`
              : ""
          }
          <label>Share % <input id="ptShare" type="number" min="5" max="95" value="60" /></label>
        </div>
        <button id="ptCreateBtn" class="btn btn-primary btn-sm mt-12" type="submit">Activate PisoWiFi Partner</button>
      </form>

      ${
        isAdmin
          ? `<form id="ptDeptForm" class="card">
              <h3>🏢 Partner Departments &amp; Area Coverage (Admin Only)</h3>
              <div class="form-grid mt-8">
                <label>Department Name * <input id="ptDeptName" type="text" placeholder="NCR North Partners" required /></label>
                <label>Manager Emails (comma-separated) <input id="ptDeptMgrs" type="text" placeholder="mgr1@wifast.ph, mgr2@wifast.ph" /></label>
              </div>
              <button id="ptSaveDeptBtn" class="btn btn-outline btn-sm mt-12" type="submit">Save Partner Department</button>
            </form>`
          : `<div class="card">
              <h3>📍 Assigned Area Coverage &amp; Branches</h3>
              <p class="small muted mt-4">Departments and area coverage are managed by Admin / Co-Admin. Partners in these areas belong to you.</p>
              <div class="mt-8 small">
                ${
                  myAssignedBranches.length === 0 && myManagedDepts.length === 0
                    ? `<div class="muted">No branches or partner departments assigned to ${escapeHtml(myEmail)} yet.</div>`
                    : `${myAssignedBranches.map((b) => `<div class="card-inset mt-4"><strong>📍 ${escapeHtml(b.name)}</strong><div class="muted">${escapeHtml((b.coverageAreas || [b.cityArea]).filter(Boolean).join(", "))}</div></div>`).join("")}${myManagedDepts.map((d) => `<div class="card-inset mt-4"><strong>🏢 ${escapeHtml(d.name)}</strong></div>`).join("")}`
                }
              </div>
            </div>`
      }
    </div>

    <div class="grid-2 mt-12">
      <div class="card">
        <h3>🗺 Clustered Partner Location Map</h3>
        <div class="partner-map-wrap mt-8">${renderPartnerMapClusterSvg(scopedPartners)}</div>
        <h3 class="mt-12">🧮 Partner ROI Calculator</h3>
        <div class="form-grid mt-8">
          <label>Hardware Cost (₱) <input id="roiHw" type="number" value="${escapeHtml(mgrUiState.roiHardwarePesos)}" /></label>
          <label>Est Monthly Gross (₱) <input id="roiRev" type="number" value="${escapeHtml(mgrUiState.roiMonthlyRevPesos)}" /></label>
          <label>Partner Share (%) <input id="roiPct" type="number" value="${escapeHtml(mgrUiState.roiSharePct)}" /></label>
        </div>
        <div id="roiOutputBox" class="card-inset mt-8 small">
          Net Monthly Share: <strong>₱${escapeHtml(roi.monthlyNetPesos.toFixed(2))}</strong> • Break-Even: <strong>${escapeHtml(roi.breakEvenMonths ?? "N/A")} mo</strong> • Annual ROI: <strong>${escapeHtml(roi.annualRoiPercent)}%</strong>
        </div>
      </div>

      <div class="card">
        <h3>📁 Partner Document Repository &amp; Agreement</h3>
        <pre class="small muted" style="white-space:pre-wrap;background:rgba(15,23,42,0.55);padding:10px;border-radius:10px;max-height:110px;overflow:auto;">${escapeHtml(PISOWIFI_PARTNER_AGREEMENT_TEXT)}</pre>
        <form id="ptDocForm" class="form-grid mt-8">
          <label>Document Title * <input id="ptDocTitle" type="text" placeholder="Signed Partner MOA 2026" required /></label>
          <label>Type <select id="ptDocType"><option value="AGREEMENT">AGREEMENT</option><option value="PERMIT">PERMIT</option><option value="INVOICE">INVOICE</option></select></label>
          <label>File URL <input id="ptDocUrl" type="url" placeholder="https://..." /></label>
          <button id="ptDocSaveBtn" class="btn btn-outline btn-sm" type="submit">Upload Document Record</button>
        </form>
        <div class="mt-8 small">
          ${docs.slice(0, 5).map((d) => `<div class="row-between mt-4"><span>📄 ${escapeHtml(d.title)} (${escapeHtml(d.partnerCode || "General")})</span><span class="muted">${escapeHtml(d.docType)}</span></div>`).join("") || `<div class="muted">No partner documents logged yet.</div>`}
        </div>
        <h3 class="mt-12">📜 Payout History (${payouts.length})</h3>
        <div class="small mt-4">
          ${payouts.slice(0, 6).map((po) => `<div class="row-between mt-4"><span class="mono">${escapeHtml(po.partnerCode)} · ${escapeHtml(po.referenceNumber)}</span><strong>${escapeHtml(formatCentavos(po.amountCentavos))}</strong></div>`).join("") || `<div class="muted">No partner payouts recorded yet.</div>`}
        </div>
      </div>
    </div>
  `;

  mountPartnerDashboardCharts(panel.querySelector("#mgrPartnerChartsHost"), analytics);

  panel.querySelector("#ptDeptFilter")?.addEventListener("change", (ev) => {
    mgrUiState.partnerFilterDeptId = ev.target.value;
    renderPisoWifiPartnersTab(panel, ctx);
  });
  panel.querySelector("#ptExportCsvBtn")?.addEventListener("click", () => {
    const csvRows = exportPartnersCsv(scopedPartners);
    if (csvRows.length > 0) {
      triggerCsvDownload("wifast-pisowifi-partners.csv", Object.keys(csvRows[0]), csvRows.map((r) => Object.values(r)));
      ctx.showToast("Exported Partners CSV!");
    }
  });
  panel.querySelectorAll("[data-pt-select]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.selectedPartnerId = btn.dataset.ptSelect;
      renderPisoWifiPartnersTab(panel, ctx);
    })
  );
  panel.querySelector("#ptCreatePartnerForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const selUid = panel.querySelector("#ptOwnerSelect").value;
    const owner = users.find((u) => (u.uid || u.id) === selUid);
    if (!owner) return;
    try {
      const code = await grantOrCreatePisoWifiPartner(
        {
          ownerUid: owner.uid || owner.id,
          ownerEmail: owner.email || "",
          ownerName: owner.displayName || owner.email || "Partner",
          cityArea: panel.querySelector("#ptCity").value,
          departmentId: isAdmin ? panel.querySelector("#ptNewDept")?.value || "" : "",
          assignedManagerEmail: !isAdmin ? myEmail : "",
          assignedManagerName: !isAdmin ? ctx.getActorName() : "",
          partnerDepartments: partnerDepts,
          branches,
          partnerManagers,
          sharePercent: Number(panel.querySelector("#ptShare").value || 60)
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(`Partner ${code} activated!`);
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#ptDeptForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    try {
      const rawEmails = panel.querySelector("#ptDeptMgrs").value.split(",").map((s) => s.trim()).filter(Boolean);
      await savePartnerDepartment(
        null,
        { name: panel.querySelector("#ptDeptName").value, managerEmails: rawEmails },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast("Partner department saved.");
      ev.target.reset();
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#ptLogSaleForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!selectedPartner) return;
    try {
      const cents = parsePesosToCentavos(panel.querySelector("#ptSalePesos").value);
      const res = await recordPartnerSaleAndCheckRisk(
        selectedPartner,
        { amountCentavos: cents, description: panel.querySelector("#ptSaleDesc").value },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(
        res.highRisk ? "Sales logged — ⚠ High-Risk Threshold Exceeded!" : "Partner sales logged & share updated!",
        res.highRisk
      );
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#ptSaveCfgBtn")?.addEventListener("click", async () => {
    if (!selectedPartner) return;
    try {
      await updatePartnerFinancialConfig(
        selectedPartner,
        {
          sharePercent: Number(panel.querySelector("#ptCfgShare").value || 60),
          paymentCycle: panel.querySelector("#ptCfgCycle").value,
          highRiskThresholdCentavos: Math.round(Number(panel.querySelector("#ptCfgRisk").value || 10000) * 100),
          payoutMilestoneCentavos: Math.round(Number(panel.querySelector("#ptCfgMilestone").value || 5000) * 100),
          minRatingForAutoPayout: Number(panel.querySelector("#ptCfgMinRating").value || 4.2),
          baseServiceFeeCentavos: Math.round(Number(panel.querySelector("#ptCfgBaseFee").value || 0) * 100)
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast("Partner financial configuration saved.");
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#ptPayoutForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!selectedPartner) return;
    const amt = Number(selectedPartner.liabilityBalanceCentavos || 0);
    if (amt <= 0) {
      ctx.showToast("No liability balance to pay out yet.", true);
      return;
    }
    try {
      await processPartnerPayout(
        selectedPartner,
        { amountCentavos: amt, triggerType: shouldTriggerAutoPayout(selectedPartner) ? "AUTO_MILESTONE" : "MANUAL" },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(`Processed payout for ${selectedPartner.partnerCode}!`);
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#ptDocForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    try {
      await uploadPartnerDocument(
        selectedPartner,
        {
          title: panel.querySelector("#ptDocTitle").value,
          docType: panel.querySelector("#ptDocType").value,
          fileUrl: panel.querySelector("#ptDocUrl").value
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast("Partner document saved!");
      ev.target.reset();
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  ["#roiHw", "#roiRev", "#roiPct"].forEach((sel) =>
    panel.querySelector(sel)?.addEventListener("input", () => {
      mgrUiState.roiHardwarePesos = Number(panel.querySelector("#roiHw").value || 0);
      mgrUiState.roiMonthlyRevPesos = Number(panel.querySelector("#roiRev").value || 0);
      mgrUiState.roiSharePct = Number(panel.querySelector("#roiPct").value || 60);
      const calc = computeRoiBreakEven({
        hardwareCostPesos: mgrUiState.roiHardwarePesos,
        monthlyGrossRevPesos: mgrUiState.roiMonthlyRevPesos,
        sharePercent: mgrUiState.roiSharePct
      });
      const out = panel.querySelector("#roiOutputBox");
      if (out) {
        out.innerHTML = `Net Monthly Share: <strong>₱${calc.monthlyNetPesos.toFixed(2)}</strong> • Break-Even: <strong>${calc.breakEvenMonths ?? "N/A"} mo</strong> • Annual ROI: <strong>${calc.annualRoiPercent}%</strong>`;
      }
    })
  );
}

export function renderManagerTab(panel, tabId, ctx) {
  switch (tabId) {
    case "mgr-overview":
      renderManagerOverviewTab(panel, ctx);
      break;
    case "mgr-customers":
      renderCustomersDirectoryTab(panel, ctx);
      break;
    case "mgr-techs":
      renderTechManagementTab(panel, ctx);
      break;
    case "mgr-repairs":
      renderRepairDispatchTab(panel, ctx);
      break;
    case "mgr-partners":
      renderPisoWifiPartnersTab(panel, ctx);
      break;
    case "mgr-shop":
      renderShopManagementTab(panel, ctx);
      break;
    case "mgr-analytics":
      renderManagerAnalyticsTab(panel, ctx);
      break;
    case "mgr-alerts":
      renderStaffAlertsTab(panel, ctx);
      break;
    default:
      renderManagerOverviewTab(panel, ctx);
  }
}
