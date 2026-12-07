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
  canAdminApproveJob,
  exportPartnersCsv,
  formatActionableErrorWithNextStep,
  filterNotificationsForWorkspace,
  MANAGER_WORKFLOW_FAQS,
  PARTNER_MANAGER_WORKFLOW_FAQS,
  MAX_COLLECTORS_PER_PARTNER_MANAGER,
  buildUnifiedPartnerHistory,
  computeCollectionBreakdown,
  formatShortDate,
  parseDateInputToMillis,
  resolvePayoutGrossCentavos,
  summarizePartnerHistory,
  translateUi,
  filterPartnersForPartnerManager,
  resolvePartnerAssignmentForArea,
  resolveManagerType,
  PISOWIFI_PARTNER_AGREEMENT_TEXT
} from "./shared-logic.mjs";

import {
  adminApproveJobRequest,
  adminApprovePartnerCollector,
  adminVerifyPayment,
  assignTechnicianToJob,
  assignTechnicianToProductOrder,
  clearAllNotifications,
  deleteBranch,
  deleteDepartment,
  deleteMarketplaceBanner,
  deleteNotification,
  deletePartnerCollector,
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
  resetManagerPartnerHistory,
  reviewTechnicianClaim,
  saveBranch,
  saveDepartment,
  saveManagerOperationalSettings,
  saveMarketplaceBanner,
  savePartnerCollector,
  savePartnerDepartment,
  saveProduct,
  schedulePartnerCollection,
  setTechnicianApprovalStatus,
  submitCollectorCollectionReport,
  updateAffiliateReferralStatus,
  updateJobInfoAndRemarks,
  updateManagerProfileSelf,
  updatePartnerFinancialConfig,
  updateProductOrderStatus,
  uploadPartnerDocument
} from "./firebase-service.mjs";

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
} from "./ui-helpers.mjs";

import { mountPartnerDashboardCharts } from "./chart-renderer.mjs";

export const MANAGER_TABS = [
  { id: "mgr-overview", icon: "📊", title: "Manager Operations Overview", subtitle: "Monitor repair claims, revenue, and team dispatch." },
  { id: "mgr-customers", icon: "👥", title: "Registered Customers", subtitle: "View customer profiles, phone numbers, and job volume." },
  { id: "mgr-techs", icon: "👷", title: "Technicians Directory", subtitle: "Create, approve, suspend, or remove technician accounts." },
  { id: "mgr-repairs", icon: "🔧", title: "Repair Dispatch & Job Orders", subtitle: "Review new requests, approve claims, assign techs, or mark jobs completed." },
  { id: "mgr-shop", icon: "🛒", title: "Marketplace, Banners & Deliveries", subtitle: "Manage products, clickable promo banners, and online/offline delivery couriers." },
  { id: "mgr-analytics", icon: "📈", title: "Revenue Charts, Rates & Beep Sound", subtitle: "Daily/weekly/monthly revenue, editable rates & links, notification beep & affiliate payouts." },
  { id: "mgr-alerts", icon: "🔔", title: "Alerts & Web App", subtitle: "Live notifications, browser push alerts, and installable web app." }
];

export const PARTNER_MANAGER_TABS = [
  { id: "pm-partners", icon: "📡", title: "PisoWiFi Business Partners", subtitle: "Dedicated workspace for PisoWiFi partners, 2 dedicated collectors, collection schedules, dated shares & history." },
  { id: "pm-alerts", icon: "🔔", title: "Alerts & Web App", subtitle: "Live notifications, browser push alerts, and installable web app." }
];

export const PARTNER_COLLECTOR_TABS = [
  { id: "col-collections", icon: "🪙", title: "PisoWiFi Coin Collections", subtitle: "Collect coins/money by scheduled date and report gross sales, bills & customer partner shares." },
  { id: "col-alerts", icon: "🔔", title: "Alerts & Schedule Updates", subtitle: "Real-time notifications for assigned collection schedules." }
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
  roiSharePct: 60,
  selectedCollectionPartnerId: "",
  activeScheduleIdForReport: ""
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
  const isAdminUser = Boolean(ctx.state.roleAuth?.isAdmin);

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
                ${isAdminUser && canAdminApproveJob(job) ? `<button class="btn btn-primary btn-sm" data-mgr-admin-approve="${escapeHtml(job.id)}" type="button">✓ Admin Approve Request</button>` : ""}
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
                ${isAdminUser && canAdminApproveJob(job) ? `<button class="btn btn-emerald btn-sm" data-mgr-admin-approve="${escapeHtml(job.id)}" type="button">✓ Approve Request</button>` : ""}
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

    <div class="card mt-12" id="mgrWorkflowFaqCard">
      <h3>❓ Manager Workflow Guide &amp; FAQ</h3>
      <div class="mt-8">
        ${MANAGER_WORKFLOW_FAQS.map(
          (item) => `
          <details class="faq-details">
            <summary>${escapeHtml(item.q)}</summary>
            <p class="small muted mt-8">${escapeHtml(item.a)}</p>
          </details>`
        ).join("")}
      </div>
    </div>
  `;

  panel.querySelectorAll("[data-mgr-admin-approve]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const job = jobs.find((j) => j.id === btn.dataset.mgrAdminApprove);
      if (!job) return;
      btn.disabled = true;
      try {
        await adminApproveJobRequest(job, ctx.getActorName());
        ctx.showToast(`Approved request ${job.jobCode}!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });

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
        await publishJobToOpen(job, ctx.getActorName(), job.departmentId || "", ctx.getActorRole(), ctx.state.departments);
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
      <div id="mgrEditJobModalBackdrop" class="modal-backdrop">
        <div class="modal-card" style="max-width:640px;">
          <form id="mgrEditJobForm">
            <div class="row-between">
              <div>
                <h3>✏️ Edit Job Info &amp; Remarks (${escapeHtml(editingJob.jobCode)})</h3>
                <div class="small muted">${escapeHtml(editingJob.category)} • Customer: ${escapeHtml(editingJob.customerName || "Customer")}</div>
              </div>
              <button id="mgrCancelEditJob" class="btn btn-outline btn-sm" type="button">✕ Close</button>
            </div>
            <div id="ejErrorBanner" class="banner error mt-8 hidden"></div>
            <div class="form-grid mt-12">
              <label>Device Model * <input id="ejModel" type="text" value="${escapeHtml(editingJob.deviceModel)}" required /></label>
              <label>City / Area * <input id="ejCity" type="text" value="${escapeHtml(editingJob.cityArea)}" required /></label>
              <label>Preferred Schedule <input id="ejSched" type="text" value="${escapeHtml(editingJob.preferredSchedule || "Flexible")}" /></label>
              <label>
                Schedule Status
                <select id="ejSchedStatus">
                  <option value="ON_SCHEDULE" ${(editingJob.scheduleStatus || "ON_SCHEDULE") === "ON_SCHEDULE" ? "selected" : ""}>On Schedule</option>
                  <option value="RESCHEDULED" ${editingJob.scheduleStatus === "RESCHEDULED" ? "selected" : ""}>Rescheduled</option>
                  <option value="DELAYED" ${editingJob.scheduleStatus === "DELAYED" ? "selected" : ""}>Delayed</option>
                </select>
              </label>
              <label>
                Department
                <select id="ejDept">
                  <option value="">Auto-Match by City / Category</option>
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
            <div class="row-gap mt-12">
              <button id="ejSaveBtn" class="btn btn-primary btn-sm" type="submit">Save Job Updates</button>
              <button id="mgrCancelEditJobFooter" class="btn btn-outline btn-sm" type="button">Cancel</button>
            </div>
          </form>
        </div>
      </div>`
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
                ${isAdminUser && canAdminApproveJob(job) ? `<button class="btn btn-emerald btn-sm" data-adm-approve-job="${escapeHtml(job.id)}" type="button">✓ Approve Request</button>` : ""}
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
  const closeEditJobPopup = () => {
    mgrUiState.editingJobId = null;
    renderRepairDispatchTab(panel, ctx);
  };
  panel.querySelector("#mgrCancelEditJob")?.addEventListener("click", closeEditJobPopup);
  panel.querySelector("#mgrCancelEditJobFooter")?.addEventListener("click", closeEditJobPopup);
  panel.querySelector("#mgrEditJobModalBackdrop")?.addEventListener("click", (ev) => {
    if (ev.target.id === "mgrEditJobModalBackdrop") closeEditJobPopup();
  });
  panel.querySelector("#mgrEditJobForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!editingJob) return;
    const btn = panel.querySelector("#ejSaveBtn");
    const errBox = panel.querySelector("#ejErrorBanner");
    if (errBox) errBox.classList.add("hidden");
    btn.disabled = true;
    try {
      await updateJobInfoAndRemarks(
        editingJob,
        {
          deviceModel: panel.querySelector("#ejModel").value,
          cityArea: panel.querySelector("#ejCity").value,
          preferredSchedule: panel.querySelector("#ejSched").value,
          scheduleStatus: panel.querySelector("#ejSchedStatus")?.value || "ON_SCHEDULE",
          departmentId: panel.querySelector("#ejDept").value,
          problemDescription: panel.querySelector("#ejDesc").value,
          scheduleRemarks: panel.querySelector("#ejRemarks").value,
          latestNotes: panel.querySelector("#ejNotes").value
        },
        ctx.getActorName(),
        ctx.getActorRole(),
        ctx.state.departments || []
      );
      mgrUiState.editingJobId = null;
      ctx.showToast(`Updated ${editingJob.jobCode}!`);
      renderRepairDispatchTab(panel, ctx);
    } catch (err) {
      if (errBox) {
        errBox.textContent = err.message || "Unable to update job info.";
        errBox.classList.remove("hidden");
      }
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
  panel.querySelectorAll("[data-adm-approve-job]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const job = sorted.find((j) => j.id === btn.dataset.admApproveJob);
      if (!job) return;
      btn.disabled = true;
      try {
        await adminApproveJobRequest(job, ctx.getActorName());
        ctx.showToast(`Approved job request ${job.jobCode}!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
  panel.querySelectorAll("[data-pub-job]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const job = sorted.find((j) => j.id === btn.dataset.pubJob);
      if (!job) return;
      btn.disabled = true;
      try {
        await publishJobToOpen(job, ctx.getActorName(), job.departmentId || "", ctx.getActorRole(), ctx.state.departments);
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
        <label class="mt-8">Service Cities / Branches (comma-separated for auto-routing) <input id="deptAreas" type="text" value="${escapeHtml((editing?.serviceAreas || []).join(", "))}" placeholder="e.g., Lapu-Lapu City, Mactan, Cebu City" /></label>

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
                <div class="small muted mt-8">Service Cities / Branches: ${escapeHtml((d.serviceAreas || []).join(", ") || "All / By Category")}</div>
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
          serviceAreas: String(panel.querySelector("#deptAreas")?.value || "")
            .split(",")
            .map((s) => s.trim())
            .filter(Boolean),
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
        <label>Repair Service Amount (₱) <input id="msLabor" type="number" step="0.01" min="0" value="${(Number(cfg.defaultLaborCentavos ?? 70000) / 100).toFixed(2)}" /></label>
        <label>Installation Service (₱) <input id="msInstallation" type="number" step="0.01" min="0" value="${(Number(cfg.defaultInstallationCentavos ?? 150000) / 100).toFixed(2)}" /></label>
        <label>Affiliate Flat Bonus (₱) <input id="msAffFlat" type="number" step="0.01" min="0" value="${(Number(cfg.affiliateFlatCommissionCentavos ?? 5000) / 100).toFixed(2)}" /></label>
      </div>

      <h3 class="mt-16">🔊 Notification Beep Sound Settings (Web, Windows &amp; Android)</h3>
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
          defaultInstallationCentavos: parsePesosToCentavos(panel.querySelector("#msInstallation").value),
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
  const scopedAlerts = filterNotificationsForWorkspace(ctx.state.notifications, {
    workspaceMode: ctx.state.workspaceMode,
    uid: ctx.state.currentUser?.uid || "",
    customerJobs: ctx.state.jobs || [],
    allJobs: ctx.state.allJobs || [],
    customerOrders: ctx.state.orders || [],
    allOrders: ctx.state.allOrders || []
  });
  const alerts = [...scopedAlerts].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const notifPerm = ctx.getNotificationPermission?.() || "unsupported";
  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div>
          <h3>Notifications &amp; Web App Alerts (${alerts.length})</h3>
          <div class="small muted">Signed in as ${escapeHtml(ctx.state.currentUser?.email || "")} (${escapeHtml(ctx.state.workspaceMode)})</div>
        </div>
        <div class="row-gap">
          ${
            notifPerm !== "granted" && notifPerm !== "unsupported"
              ? `<button id="staffNotifPermBtn" class="btn btn-outline btn-sm" type="button">🔔 Enable Browser Alerts</button>`
              : notifPerm === "granted"
              ? `<span class="pill pill-success">🔔 Browser Alerts Active</span>`
              : ""
          }
          ${
            ctx.canInstallPwa?.()
              ? `<button id="staffInstallPwaBtn" class="btn btn-outline btn-sm" type="button">📲 Install Web App</button>`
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

  panel.querySelector("#staffNotifPermBtn")?.addEventListener("click", async () => {
    await ctx.requestBrowserNotificationPermission?.();
    renderStaffAlertsTab(panel, ctx);
  });
  panel.querySelector("#staffInstallPwaBtn")?.addEventListener("click", async () => {
    await ctx.triggerPwaInstall?.();
    renderStaffAlertsTab(panel, ctx);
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
    (m) => m.status === "ACTIVE" && resolveManagerType(m) === "PISOWIFI_PARTNER"
  );

  panel.innerHTML = `
    <form id="mgrBranchForm" class="card">
      <div class="row-between">
        <h3>${editing ? `Edit Branch (${escapeHtml(editing.name)})` : "➕ Add Active Service Branch & Area Coverage"}</h3>
        ${editing ? `<button id="brCancelEditBtn" type="button" class="btn btn-outline btn-sm">Cancel Edit</button>` : ""}
      </div>
      <p class="small muted">Admin &amp; Co-Admin only: configure active branches, comma-separated coverage areas, and assigned PisoWiFi Partner Managers for each area.</p>
      <div id="brErrorBanner"></div>
      <div class="form-grid mt-12">
        <label>Branch Name * <input id="brName" type="text" value="${escapeHtml(editing?.name || "")}" placeholder="WiFast Lapu-Lapu Hub" required /></label>
        <label>City / Coverage Areas (comma-separated) * <input id="brCity" type="text" value="${escapeHtml(Array.isArray(editing?.coverageAreas) && editing.coverageAreas.length ? editing.coverageAreas.join(", ") : editing?.cityArea || "")}" placeholder="Lapu-Lapu City, Mactan, Cordova" required /></label>
        <label>Address <input id="brAddr" type="text" value="${escapeHtml(editing?.address || "")}" placeholder="Basak, Lapu-Lapu City" /></label>
        <label>Contact Phone <input id="brPhone" type="tel" value="${escapeHtml(editing?.contactPhone || "")}" placeholder="09171234567" /></label>
        <label>Latitude <input id="brLat" type="number" step="0.0001" value="${escapeHtml(editing?.latitude ?? 14.676)}" /></label>
        <label>Longitude <input id="brLng" type="number" step="0.0001" value="${escapeHtml(editing?.longitude ?? 121.0437)}" /></label>
        <label class="row-gap mt-8"><input id="brActive" type="checkbox" ${editing ? (editing.active !== false ? "checked" : "") : "checked"} /> Branch Active for Service</label>
      </div>
      <div class="mt-12">
        <div class="small" style="font-weight:600;margin-bottom:6px;">Assigned PisoWiFi Partner Managers for this Branch/Area (${mgrUiState.branchPartnerMgrs.size})</div>
        <div class="chip-row">
          ${
            activePartnerMgrs.length === 0
              ? `<span class="small muted">No active PisoWiFi Partner Managers yet (assign in Managers tab).</span>`
              : activePartnerMgrs
                  .map((m) => {
                    const em = String(m.email || "").toLowerCase();
                    return `<button type="button" class="chip ${mgrUiState.branchPartnerMgrs.has(em) ? "active" : ""}" data-br-pmgr="${escapeHtml(em)}">${escapeHtml(m.displayName || em)} (${escapeHtml(em)})</button>`;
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
              <div class="small muted mt-4">${escapeHtml(b.address || "")} • ${escapeHtml(b.contactPhone || "No phone")}</div>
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
    const errHost = panel.querySelector("#brErrorBanner");
    if (errHost) errHost.innerHTML = "";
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
      const msg = formatActionableErrorWithNextStep(err);
      if (errHost) {
        errHost.innerHTML = `<div class="actionable-error-banner mt-8">${escapeHtml(msg)}</div>`;
      }
      ctx.showToast(msg, true);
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
    (m) => m.status === "ACTIVE" && resolveManagerType(m) === "PISOWIFI_PARTNER"
  );
  const allPartners = ctx.state.pisoWifiPartners || [];
  const salesLogs = ctx.state.partnerSalesLogs || [];
  const payouts = ctx.state.partnerPayouts || [];
  const docs = ctx.state.partnerDocuments || [];
  const collectors = ctx.state.partnerCollectors || [];
  const collections = ctx.state.partnerCollections || [];
  const users = ctx.state.allUsers || [];
  const todayIso = new Date().toISOString().slice(0, 10);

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
  const myCollectors = collectors
    .filter((c) => isAdmin || String(c.managerEmail || "").trim().toLowerCase() === myEmail)
    .sort((a, b) => (Number(a.slotNumber) || 1) - (Number(b.slotNumber) || 1));
  const ownCollectorsCount = collectors.filter(
    (c) => String(c.managerEmail || "").trim().toLowerCase() === myEmail
  ).length;
  const usedSlotsByMe = new Set(
    collectors
      .filter((c) => String(c.managerEmail || "").trim().toLowerCase() === myEmail)
      .map((c) => Number(c.slotNumber) || 1)
  );
  const nextFreeSlot = !usedSlotsByMe.has(1) ? 1 : !usedSlotsByMe.has(2) ? 2 : 1;

  const scopedSalesLogsAll = salesLogs.filter((l) => scopedPartnerIds.has(l.partnerId));
  const scopedPayoutsAll = payouts.filter((p) => scopedPartnerIds.has(p.partnerId));
  const scopedSalesLogs = selectedPartner ? scopedSalesLogsAll.filter((l) => l.partnerId === selectedPartner.id) : scopedSalesLogsAll;
  const scopedPayouts = selectedPartner ? scopedPayoutsAll.filter((p) => p.partnerId === selectedPartner.id) : scopedPayoutsAll;
  const scopedCollections = collections
    .filter((c) => scopedPartnerIds.has(c.partnerId))
    .sort((a, b) => (Number(b.collectedDateMillis || b.scheduledDateMillis || 0) - Number(a.collectedDateMillis || a.scheduledDateMillis || 0)));

  const tr = (key) => (ctx.t ? ctx.t(key) : translateUi(key, ctx.langPref || ctx.state?.langPref || "en"));
  const historyResetAt = selectedPartner ? Number(selectedPartner.managerHistoryResetAtMillis || 0) : 0;
  const unifiedHistory = buildUnifiedPartnerHistory({
    salesLogs: scopedSalesLogs,
    payouts: scopedPayouts,
    collections: selectedPartner
      ? scopedCollections.filter((c) => c.partnerId === selectedPartner.id)
      : scopedCollections,
    resetAtMillis: historyResetAt
  });
  const historySummary = summarizePartnerHistory(unifiedHistory);
  const defaultPayoutCents = Number(selectedPartner?.liabilityBalanceCentavos || 0);
  const defaultPayoutGrossCents = selectedPartner
    ? resolvePayoutGrossCentavos(
        { amountCentavos: defaultPayoutCents, sharePercent: selectedPartner.sharePercent ?? 60 },
        selectedPartner.sharePercent ?? 60
      )
    : 0;

  const analytics = buildPartnerRevenueAnalytics(scopedPartners, scopedSalesLogsAll, scopedPayoutsAll);
  const roi = computeRoiBreakEven({
    machineCostPesos: mgrUiState.roiHardwarePesos,
    monthlyGrossSalesPesos: mgrUiState.roiMonthlyRevPesos,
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
        <div class="stat-label">Assigned Collectors</div>
        <div class="stat-value" style="color:${ownCollectorsCount >= MAX_COLLECTORS_PER_PARTNER_MANAGER ? "#6EE7B7" : "#FCD34D"};">${escapeHtml(ownCollectorsCount)} / ${MAX_COLLECTORS_PER_PARTNER_MANAGER}</div>
        <div class="small muted">${highRiskCount > 0 ? `${highRiskCount} high-risk partner alert(s)` : "Dedicated coin collection staff"}</div>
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
              <th style="padding:8px;">Last Share &amp; Date</th>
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
                      const autoEval = shouldTriggerAutoPayout(p);
                      const autoReady = Boolean(autoEval?.trigger);
                      const tier = p.tier || computePartnerTier(p.totalSalesCentavos || 0);
                      const partnerDisplayName = p.customerName || p.ownerName || p.partnerCode || "Partner";
                      const earnedShare = Number(p.totalShareCentavos ?? p.totalEarnedShareCentavos ?? 0);
                      const acctStatus = String(p.status || "ACTIVE").toUpperCase();
                      const lastAmt = Number(p.lastShareAmountCentavos || 0);
                      const lastPct = Number(p.lastSharePercent ?? p.sharePercent ?? 60);
                      const lastDate = p.lastShareDateMillis ? formatShortDate(p.lastShareDateMillis) : "Not dated";
                      return `
                    <tr style="border-bottom:1px solid rgba(148,163,184,0.12);">
                      <td style="padding:8px;" class="mono"><strong>${escapeHtml(p.partnerCode)}</strong><div class="small muted">${escapeHtml(tier)} • ${escapeHtml(acctStatus)}</div></td>
                      <td style="padding:8px;"><strong>${escapeHtml(partnerDisplayName)}</strong><div class="small muted">${escapeHtml(p.cityArea || "")}${p.branchName ? ` • 📍 ${escapeHtml(p.branchName)}` : ""}${p.assignedManagerEmail ? ` • Mgr: ${escapeHtml(p.assignedManagerName || p.assignedManagerEmail)}` : ""}</div></td>
                      <td style="padding:8px;">${escapeHtml(formatCentavos(p.totalSalesCentavos || 0))}</td>
                      <td style="padding:8px;"><strong>${escapeHtml(formatCentavos(lastAmt))}</strong> (${escapeHtml(lastPct)}%)<div class="small muted">${escapeHtml(lastDate)}</div></td>
                      <td style="padding:8px;">${escapeHtml(formatCentavos(earnedShare))}</td>
                      <td style="padding:8px;"><strong>${escapeHtml(formatCentavos(p.liabilityBalanceCentavos || 0))}</strong></td>
                      <td style="padding:8px;">
                        <span class="${highRisk ? "risk-badge-high" : "risk-badge-ok"}">${highRisk ? "⚠ HIGH RISK" : "✓ NORMAL"}</span>
                        ${autoReady ? `<div class="small" style="color:#6EE7B7;">Auto-Payout Ready</div>` : ""}
                      </td>
                      <td style="padding:8px;">
                        <div class="row-gap">
                          ${acctStatus === "PENDING" ? `<button class="btn btn-emerald btn-sm" type="button" data-pt-approve="${escapeHtml(p.id)}">Approve</button>` : ""}
                          <button class="btn btn-outline btn-sm" type="button" data-pt-select="${escapeHtml(p.id)}">Manage</button>
                        </div>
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
          <h3>💰 Log Sales &amp; Send Partner Share (${escapeHtml(selectedPartner.partnerCode)})</h3>
          <div class="form-grid mt-8">
            <label>Gross Sales (₱) * <input id="ptSalePesos" type="number" step="0.01" min="1" placeholder="2500.00" required /></label>
            <label>Bills Deducted (₱) <input id="ptSaleBillsPesos" type="number" step="0.01" min="0" value="0" /></label>
            <label>Partner Share % <input id="ptSaleSharePct" type="number" min="5" max="95" value="${escapeHtml(selectedPartner.sharePercent ?? 60)}" /></label>
            <label>Share / Sale Date * <input id="ptSaleDate" type="date" value="${todayIso}" required /></label>
            <label>Notes <input id="ptSaleDesc" type="text" value="PisoWiFi Coin &amp; Voucher Sales Share" /></label>
          </div>
          <button id="ptLogSaleBtn" class="btn btn-emerald btn-sm mt-12" type="submit">Record Dated Share</button>
        </form>

        <form id="ptPayoutForm" class="card">
          <h3>💸 Share Config &amp; Dated Payout (${escapeHtml(selectedPartner.partnerCode)})</h3>
          <div class="form-grid mt-8">
            <label>Share % <input id="ptCfgShare" type="number" min="5" max="95" value="${escapeHtml(selectedPartner.sharePercent ?? 60)}" /></label>
            <label>Effective / Payout Date * <input id="ptPayoutDate" type="date" value="${todayIso}" required /></label>
            <label>Payment Cycle
              <select id="ptCfgCycle">
                ${["WEEKLY", "BIWEEKLY", "MONTHLY"].map((c) => `<option value="${c}" ${selectedPartner.paymentCycle === c ? "selected" : ""}>${c}</option>`).join("")}
              </select>
            </label>
            <label>High-Risk Threshold (₱) <input id="ptCfgRisk" type="number" min="100" value="${escapeHtml(Math.round((selectedPartner.highRiskThresholdCentavos || 1000000) / 100))}" /></label>
            <label>Payout Milestone (₱) <input id="ptCfgMilestone" type="number" min="100" value="${escapeHtml(Math.round((selectedPartner.autoPayoutMilestoneCentavos || selectedPartner.payoutMilestoneCentavos || 500000) / 100))}" /></label>
            <label>Min Rating Auto-Payout <input id="ptCfgMinRating" type="number" step="0.1" min="1" max="5" value="${escapeHtml(selectedPartner.autoPayoutMinRating ?? selectedPartner.minRatingForAutoPayout ?? 4.2)}" /></label>
            <label>Base Service Fee (₱) <input id="ptCfgBaseFee" type="number" min="0" value="${escapeHtml(Math.round((selectedPartner.baseServiceFeeCentavos || 0) / 100))}" /></label>
            <label>${escapeHtml(tr("payoutAmountSharedLabel"))} <input id="ptPayoutAmount" type="number" step="0.01" min="0" value="${escapeHtml((defaultPayoutCents / 100).toFixed(2))}" /></label>
            <label>${escapeHtml(tr("payoutGrossAmountLabel"))} <input id="ptPayoutGrossPesos" type="number" step="0.01" min="0" value="${escapeHtml((defaultPayoutGrossCents / 100).toFixed(2))}" /></label>
          </div>
          <div class="row-gap mt-12">
            <button id="ptSaveCfgBtn" class="btn btn-primary btn-sm" type="button">Save % &amp; Date Config</button>
            <button id="ptPayNowBtn" class="btn btn-emerald btn-sm" type="submit">${escapeHtml(tr("sendDatedPayoutBtn"))}</button>
          </div>
        </form>
      </div>`
        : ""
    }

    <div class="grid-2 mt-12">
      <div class="card">
        <div class="row-between">
          <h3>🪙 Dedicated Collectors (${escapeHtml(ownCollectorsCount)} / ${MAX_COLLECTORS_PER_PARTNER_MANAGER} Staff)</h3>
          <span class="pill ${ownCollectorsCount >= MAX_COLLECTORS_PER_PARTNER_MANAGER ? "pill-emerald" : "pill-info"}">Max ${MAX_COLLECTORS_PER_PARTNER_MANAGER} per Partner Manager</span>
        </div>
        <p class="small muted mt-4">${isAdmin ? "Hire or manage up to 2 dedicated collectors per Partner Manager." : "Hire up to 2 dedicated collectors. New hires start as PENDING and must be approved by an Admin before they can collect coins."}</p>
        <div class="mt-8">
          ${
            myCollectors.length === 0
              ? `<p class="small muted">No collectors hired yet. Add Staff Slot 1 and Slot 2 below.</p>`
              : myCollectors
                  .map(
                    (col) => {
                      const colSt = String(col.status || "PENDING").toUpperCase();
                      const colPill =
                        colSt === "ACTIVE"
                          ? "pill-emerald"
                          : colSt === "PENDING"
                          ? "pill-warn"
                          : "pill-danger";
                      return `
                <div class="card-inset mt-8">
                  <div class="row-between">
                    <div>
                      <span class="pill pill-info">Slot ${escapeHtml(col.slotNumber || 1)}</span>
                      <strong>${escapeHtml(col.displayName)}</strong>
                      <span class="pill ${colPill}">${escapeHtml(colSt)}</span>
                    </div>
                    <div class="row-gap">
                      ${isAdmin && colSt !== "ACTIVE" ? `<button class="btn btn-emerald btn-sm" type="button" data-col-approve="${escapeHtml(col.id)}">✓ Approve</button>` : ""}
                      ${isAdmin && colSt === "PENDING" ? `<button class="btn btn-outline btn-sm" type="button" data-col-reject="${escapeHtml(col.id)}">✕ Reject</button>` : ""}
                      ${
                        colSt === "ACTIVE"
                          ? `<button class="btn btn-outline btn-sm" type="button" data-col-toggle="${escapeHtml(col.id)}">Suspend</button>`
                          : colSt === "REJECTED" || colSt === "SUSPENDED"
                          ? `<button class="btn btn-outline btn-sm" type="button" data-col-resubmit="${escapeHtml(col.id)}">Resubmit</button>`
                          : ""
                      }
                      <button class="btn btn-danger btn-sm" type="button" data-col-remove="${escapeHtml(col.id)}">Remove</button>
                    </div>
                  </div>
                  <div class="small muted mt-4">${escapeHtml(col.collectorEmail)}${col.phone ? ` • 📞 ${escapeHtml(col.phone)}` : ""}${colSt === "PENDING" ? " • Awaiting Admin approval" : ""}${isAdmin && col.managerEmail ? ` • Mgr: ${escapeHtml(col.managerEmail)}` : ""}</div>
                </div>`;
                    }
                  )
                  .join("")
          }
        </div>
        <form id="ptCollectorForm" class="form-grid mt-12">
          <label>Collector Google Email * <input id="ptColEmail" type="email" placeholder="collector1@gmail.com" required /></label>
          <label>Full Name * <input id="ptColName" type="text" placeholder="Juan Collector" required /></label>
          <label>Phone <input id="ptColPhone" type="tel" placeholder="0917 000 0000" /></label>
          <label>Staff Slot (Max 2)
            <select id="ptColSlot">
              <option value="1" ${nextFreeSlot === 1 ? "selected" : ""}>Slot 1</option>
              <option value="2" ${nextFreeSlot === 2 ? "selected" : ""}>Slot 2</option>
            </select>
          </label>
          <button id="ptSaveColBtn" class="btn btn-primary btn-sm" type="submit" ${ownCollectorsCount >= MAX_COLLECTORS_PER_PARTNER_MANAGER && !isAdmin ? "disabled" : ""}>${ownCollectorsCount >= MAX_COLLECTORS_PER_PARTNER_MANAGER && !isAdmin ? "2 / 2 Staff Slots Filled" : isAdmin ? "+ Add & Activate Collector" : "+ Hire Collector (Pending Approval)"}</button>
        </form>
      </div>

      <div class="card">
        <h3>📅 Schedule Coin Collection &amp; Collector Reports</h3>
        <form id="ptScheduleCollectionForm" class="form-grid mt-8">
          <label>PisoWiFi Partner *
            <select id="ptSchedPartner" required>
              ${scopedPartners.length === 0 ? `<option value="">No partners available</option>` : scopedPartners.map((p) => `<option value="${escapeHtml(p.id)}" ${selectedPartner?.id === p.id ? "selected" : ""}>${escapeHtml(p.partnerCode)} — ${escapeHtml(p.customerName || p.ownerName || "Partner")}</option>`).join("")}
            </select>
          </label>
          <label>Assigned Collector *
            <select id="ptSchedCollector" required>
              ${myCollectors.filter((c) => c.status === "ACTIVE").length === 0 ? `<option value="">Add an active collector first</option>` : myCollectors.filter((c) => c.status === "ACTIVE").map((c) => `<option value="${escapeHtml(c.id)}">Slot ${escapeHtml(c.slotNumber || 1)} — ${escapeHtml(c.displayName)}</option>`).join("")}
            </select>
          </label>
          <label>Scheduled Date * <input id="ptSchedDate" type="date" value="${todayIso}" required /></label>
          <label>Schedule Notes <input id="ptSchedNotes" type="text" placeholder="Collect coin box &amp; inspect meter" /></label>
          <button id="ptSchedBtn" class="btn btn-emerald btn-sm" type="submit" ${scopedPartners.length === 0 || myCollectors.filter((c) => c.status === "ACTIVE").length === 0 ? "disabled" : ""}>Assign Collection Date</button>
        </form>
        <div class="mt-12" style="max-height:240px;overflow-y:auto;">
          ${
            scopedCollections.length === 0
              ? `<p class="small muted">No coin collection schedules or reports yet.</p>`
              : scopedCollections
                  .slice(0, 12)
                  .map(
                    (c) => `
                <div class="card-inset mt-8 small">
                  <div class="row-between">
                    <div>
                      <strong class="mono">${escapeHtml(c.partnerCode)}</strong> • ${escapeHtml(c.collectorName || c.collectorEmail)}
                    </div>
                    <span class="pill ${c.status === "COLLECTED" || c.status === "VERIFIED" ? "pill-emerald" : "pill-warn"}">${escapeHtml(c.status)}</span>
                  </div>
                  <div class="muted mt-4">Sched: ${escapeHtml(formatShortDate(c.scheduledDateMillis))}${c.collectedDateMillis ? ` • Collected: ${escapeHtml(formatShortDate(c.collectedDateMillis))}` : ""}</div>
                  ${
                    c.status === "COLLECTED" || c.status === "VERIFIED"
                      ? `<div class="mt-4">Gross: <strong>${escapeHtml(formatCentavos(c.grossSalesCentavos))}</strong> • Bills: ${escapeHtml(formatCentavos(c.billsCentavos))} • Customer Share (${escapeHtml(c.sharePercent)}%): <strong style="color:#6EE7B7;">${escapeHtml(formatCentavos(c.customerShareCentavos))}</strong></div>`
                      : ""
                  }
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>
    </div>

    <div class="card mt-12" id="mgrPartnerHistoryCard">
      <div class="row-between" style="flex-wrap:wrap;gap:8px;">
        <div>
          <h3>📜 ${escapeHtml(tr("partnerHistoryHeading"))} (${escapeHtml(unifiedHistory.length)})</h3>
          <div class="small muted">${selectedPartner ? `Filtered to ${escapeHtml(selectedPartner.partnerCode)}` : "All scoped partners"}${historyResetAt > 0 ? ` • Last reset: ${escapeHtml(formatShortDate(historyResetAt))}` : ""}</div>
        </div>
        <div class="row-gap">
          <button id="mgrResetPartnerHistoryBtn" class="btn btn-outline btn-sm" type="button">🧹 ${escapeHtml(tr("resetHistoryBtn"))}</button>
          <button id="mgrResetPartnerAllBtn" class="btn btn-danger btn-sm" type="button">⚠ ${escapeHtml(tr("resetHistoryTotalsBtn"))}</button>
        </div>
      </div>
      <div class="history-summary-strip">
        <div class="history-summary-box">
          <span class="small muted">${escapeHtml(tr("totalGrossAmount"))}</span>
          <strong>${escapeHtml(formatCentavos(historySummary.totalGrossCentavos))}</strong>
        </div>
        <div class="history-summary-box">
          <span class="small muted">${escapeHtml(tr("totalAmountShared"))}</span>
          <strong style="color:#6EE7B7;">${escapeHtml(formatCentavos(historySummary.totalSharedCentavos))}</strong>
        </div>
        <div class="history-summary-box">
          <span class="small muted">${escapeHtml(tr("totalBillsDeducted"))}</span>
          <strong>${escapeHtml(formatCentavos(historySummary.totalBillsCentavos))}</strong>
        </div>
      </div>
      <div style="overflow-x:auto;" class="mt-8">
        <table style="width:100%;border-collapse:collapse;font-size:0.83rem;">
          <thead>
            <tr style="border-bottom:1px solid var(--border);text-align:left;color:#94A3B8;">
              <th style="padding:8px;">${escapeHtml(tr("colDate"))}</th>
              <th style="padding:8px;">${escapeHtml(tr("colType"))}</th>
              <th style="padding:8px;">${escapeHtml(tr("colPartner"))}</th>
              <th style="padding:8px;">${escapeHtml(tr("colGrossAmount"))}</th>
              <th style="padding:8px;">${escapeHtml(tr("colBills"))}</th>
              <th style="padding:8px;">${escapeHtml(tr("colSharePct"))}</th>
              <th style="padding:8px;">${escapeHtml(tr("colAmountShared"))}</th>
              <th style="padding:8px;">${escapeHtml(tr("colByNotes"))}</th>
            </tr>
          </thead>
          <tbody>
            ${
              unifiedHistory.length === 0
                ? `<tr><td colspan="8" class="muted" style="padding:12px;">${escapeHtml(tr("noPartnerHistoryMsg"))}</td></tr>`
                : unifiedHistory
                    .slice(0, 30)
                    .map(
                      (h) => `
                  <tr style="border-bottom:1px solid rgba(148,163,184,0.12);">
                    <td style="padding:8px;">${escapeHtml(formatShortDate(h.dateMillis))}</td>
                    <td style="padding:8px;"><span class="pill ${h.type === "PAYOUT" ? "pill-emerald" : h.type === "COLLECTION" ? "pill-info" : "pill-neutral"}">${escapeHtml(h.typeLabel)}</span></td>
                    <td style="padding:8px;" class="mono">${escapeHtml(h.partnerCode || "—")}</td>
                    <td style="padding:8px;"><strong>${h.grossCentavos > 0 ? escapeHtml(formatCentavos(h.grossCentavos)) : "₱0.00"}</strong></td>
                    <td style="padding:8px;">${h.billsCentavos > 0 ? escapeHtml(formatCentavos(h.billsCentavos)) : "₱0.00"}</td>
                    <td style="padding:8px;">${h.sharePercent > 0 ? `${escapeHtml(h.sharePercent)}%` : "—"}</td>
                    <td style="padding:8px;"><strong style="color:#6EE7B7;">${h.shareAmountCentavos > 0 ? escapeHtml(formatCentavos(h.shareAmountCentavos)) : "₱0.00"}</strong></td>
                    <td style="padding:8px;" class="small muted">${escapeHtml(h.actorName)}${h.notes ? ` — ${escapeHtml(h.notes)}` : ""}</td>
                  </tr>`
                    )
                    .join("")
            }
          </tbody>
        </table>
      </div>
    </div>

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
              <p class="small muted mt-4">Departments and area coverage are configured by Primary Admin / Co-Admin. Partners in these branches/areas belong to your roster automatically.</p>
              <div class="mt-8 small">
                ${
                  myAssignedBranches.length === 0 && myManagedDepts.length === 0
                    ? `<div class="muted">No branches or partner departments linked to ${escapeHtml(myEmail)} yet. Contact Admin to assign area coverage or segregate partners.</div>`
                    : `
                      ${myAssignedBranches.map((b) => `<div class="card-inset mt-4"><strong>📍 ${escapeHtml(b.name)}</strong><div class="muted">${escapeHtml((b.coverageAreas || [b.cityArea]).filter(Boolean).join(", "))}</div></div>`).join("")}
                      ${myManagedDepts.map((d) => `<div class="card-inset mt-4"><strong>🏢 ${escapeHtml(d.name)}</strong><div class="muted">${escapeHtml((d.coverageAreas || []).join(", ") || d.branchName || "All assigned")}</div></div>`).join("")}
                    `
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
          Net Monthly Share: <strong>₱${escapeHtml(Number(roi.monthlyNetSharePesos || 0).toFixed(2))}</strong> • Break-Even: <strong>${escapeHtml(roi.paybackMonths > 0 ? `${roi.paybackMonths} mo` : "N/A")}</strong> • Annual ROI: <strong>${escapeHtml(roi.annualRoiPercent)}%</strong>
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
      </div>
    </div>

    <div class="card mt-12" id="partnerMgrFaqCard">
      <h3>❓ PisoWiFi Partner Manager Workflow Guide &amp; FAQ</h3>
      <div class="mt-8">
        ${PARTNER_MANAGER_WORKFLOW_FAQS.map(
          (item) => `
          <details class="faq-details">
            <summary>${escapeHtml(item.q)}</summary>
            <p class="small muted mt-8">${escapeHtml(item.a)}</p>
          </details>`
        ).join("")}
      </div>
    </div>
  `;

  mountPartnerDashboardCharts(panel.querySelector("#mgrPartnerChartsHost"), analytics);

  panel.querySelector("#ptDeptFilter")?.addEventListener("change", (ev) => {
    mgrUiState.partnerFilterDeptId = ev.target.value;
    renderPisoWifiPartnersTab(panel, ctx);
  });
  panel.querySelector("#ptExportCsvBtn")?.addEventListener("click", () => {
    const csvText = exportPartnersCsv(scopedPartners);
    if (csvText) {
      const blob = new Blob([csvText], { type: "text/csv;charset=utf-8;" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = "wifast-pisowifi-partners.csv";
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      ctx.showToast("Exported Partners CSV!");
    }
  });
  panel.querySelectorAll("[data-pt-select]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.selectedPartnerId = btn.dataset.ptSelect;
      renderPisoWifiPartnersTab(panel, ctx);
    })
  );
  panel.querySelectorAll("[data-pt-approve]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const p = scopedPartners.find((x) => x.id === btn.dataset.ptApprove);
      if (!p) return;
      try {
        const code = await grantOrCreatePisoWifiPartner(
          {
            ownerUid: p.customerUid || p.ownerUid || p.id,
            ownerEmail: p.customerEmail || p.ownerEmail || "",
            ownerName: p.customerName || p.ownerName || "Partner",
            partnerCode: p.partnerCode || "",
            cityArea: p.cityArea || "Metro Manila",
            departmentId: p.departmentId || "",
            branchId: p.branchId || "",
            branchName: p.branchName || "",
            assignedManagerEmail: p.assignedManagerEmail || (!isAdmin ? myEmail : ""),
            assignedManagerName: p.assignedManagerName || (!isAdmin ? ctx.getActorName() : ""),
            partnerDepartments: partnerDepts,
            branches,
            partnerManagers,
            sharePercent: Number(p.sharePercent || 60)
          },
          ctx.getActorName(),
          ctx.getActorRole()
        );
        ctx.showToast(`Approved Partner ${code}!`);
      } catch (err) {
        ctx.showToast(formatActionableErrorWithNextStep(err), true);
      }
    })
  );
  panel.querySelector("#ptCreatePartnerForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const selUid = panel.querySelector("#ptOwnerSelect").value;
    const owner = users.find((u) => (u.uid || u.id) === selUid);
    if (!owner) return;
    try {
      const cityVal = panel.querySelector("#ptCity").value;
      const code = await grantOrCreatePisoWifiPartner(
        {
          ownerUid: owner.uid || owner.id,
          ownerEmail: owner.email || "",
          ownerName: owner.displayName || owner.email || "Partner",
          cityArea: cityVal,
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
      const billsCents = parsePesosToCentavos(panel.querySelector("#ptSaleBillsPesos")?.value || "0");
      const sharePct = Number(panel.querySelector("#ptSaleSharePct")?.value || selectedPartner.sharePercent || 60);
      const logDateMs = parseDateInputToMillis(panel.querySelector("#ptSaleDate")?.value);
      const res = await recordPartnerSaleAndCheckRisk(
        selectedPartner,
        {
          amountCentavos: cents,
          billsCentavos: Math.max(0, billsCents),
          sharePercent: sharePct,
          description: panel.querySelector("#ptSaleDesc").value,
          logDateMillis: logDateMs
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(
        res.highRisk ? "Dated sales logged — ⚠ High-Risk Threshold Exceeded!" : "Dated sales & customer share recorded!",
        res.highRisk
      );
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#ptSaveCfgBtn")?.addEventListener("click", async () => {
    if (!selectedPartner) return;
    try {
      const effDateMs = parseDateInputToMillis(panel.querySelector("#ptPayoutDate")?.value);
      await updatePartnerFinancialConfig(
        selectedPartner,
        {
          sharePercent: Number(panel.querySelector("#ptCfgShare").value || 60),
          paymentCycle: panel.querySelector("#ptCfgCycle").value,
          highRiskThresholdCentavos: Math.round(Number(panel.querySelector("#ptCfgRisk").value || 10000) * 100),
          payoutMilestoneCentavos: Math.round(Number(panel.querySelector("#ptCfgMilestone").value || 5000) * 100),
          minRatingForAutoPayout: Number(panel.querySelector("#ptCfgMinRating").value || 4.2),
          baseServiceFeeCentavos: Math.round(Number(panel.querySelector("#ptCfgBaseFee").value || 0) * 100),
          effectiveDateMillis: effDateMs
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast("Partner percentage share & effective date saved.");
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  const payoutGrossEl = panel.querySelector("#ptPayoutGrossPesos");
  const payoutAmtEl = panel.querySelector("#ptPayoutAmount");
  const cfgShareEl = panel.querySelector("#ptCfgShare");
  if (payoutGrossEl) {
    payoutGrossEl.addEventListener("input", () => {
      payoutGrossEl.dataset.manual = "1";
    });
    const syncDerivedPayoutGross = () => {
      if (payoutGrossEl.dataset.manual === "1") return;
      const amtCents = parsePesosToCentavos(payoutAmtEl?.value || "0");
      const pct = Number(cfgShareEl?.value || selectedPartner?.sharePercent || 60);
      const derived = resolvePayoutGrossCentavos({ amountCentavos: amtCents, sharePercent: pct }, pct);
      payoutGrossEl.value = (derived / 100).toFixed(2);
    };
    payoutAmtEl?.addEventListener("input", syncDerivedPayoutGross);
    cfgShareEl?.addEventListener("input", syncDerivedPayoutGross);
  }
  panel.querySelector("#ptPayoutForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!selectedPartner) return;
    const overrideCents = parsePesosToCentavos(panel.querySelector("#ptPayoutAmount")?.value || "0");
    const amt = overrideCents > 0 ? overrideCents : Number(selectedPartner.liabilityBalanceCentavos || 0);
    if (amt <= 0) {
      ctx.showToast("Enter a positive payout amount or accrue liability balance first.", true);
      return;
    }
    try {
      const paidDateMs = parseDateInputToMillis(panel.querySelector("#ptPayoutDate")?.value);
      const sharePct = Number(panel.querySelector("#ptCfgShare")?.value || selectedPartner.sharePercent || 60);
      const explicitGrossCents = parsePesosToCentavos(panel.querySelector("#ptPayoutGrossPesos")?.value || "0");
      const grossSalesCentavos =
        explicitGrossCents > 0
          ? explicitGrossCents
          : resolvePayoutGrossCentavos({ amountCentavos: amt, sharePercent: sharePct }, sharePct);
      const autoEval = shouldTriggerAutoPayout(selectedPartner);
      await processPartnerPayout(
        selectedPartner,
        {
          amountCentavos: amt,
          grossSalesCentavos,
          triggerType: autoEval?.trigger ? "AUTO_MILESTONE" : "MANUAL",
          paidDateMillis: paidDateMs
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(`Processed dated payout for ${selectedPartner.partnerCode}!`);
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#ptCollectorForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    try {
      await savePartnerCollector(
        {
          collectorEmail: panel.querySelector("#ptColEmail").value,
          displayName: panel.querySelector("#ptColName").value,
          phone: panel.querySelector("#ptColPhone").value,
          slotNumber: Number(panel.querySelector("#ptColSlot").value || 1),
          status: isAdmin ? "ACTIVE" : "PENDING"
        },
        myEmail,
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(isAdmin ? "Dedicated collector created & activated!" : "Collector hire submitted for Admin approval!");
      ev.target.reset();
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelectorAll("[data-col-approve]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const col = myCollectors.find((c) => c.id === btn.dataset.colApprove);
      if (!col) return;
      try {
        await adminApprovePartnerCollector(col, "ACTIVE", ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Approved collector ${col.displayName}!`);
      } catch (err) {
        ctx.showToast(formatActionableErrorWithNextStep(err), true);
      }
    })
  );
  panel.querySelectorAll("[data-col-reject]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const col = myCollectors.find((c) => c.id === btn.dataset.colReject);
      if (!col) return;
      try {
        await adminApprovePartnerCollector(col, "REJECTED", ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Rejected collector ${col.displayName}.`);
      } catch (err) {
        ctx.showToast(formatActionableErrorWithNextStep(err), true);
      }
    })
  );
  panel.querySelectorAll("[data-col-toggle]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const col = myCollectors.find((c) => c.id === btn.dataset.colToggle);
      if (!col) return;
      try {
        await savePartnerCollector(
          {
            collectorEmail: col.collectorEmail,
            displayName: col.displayName,
            phone: col.phone || "",
            slotNumber: col.slotNumber || 1,
            status: col.status === "ACTIVE" ? "SUSPENDED" : "ACTIVE"
          },
          col.managerEmail || myEmail,
          ctx.getActorName(),
          ctx.getActorRole()
        );
        ctx.showToast(`Collector ${col.displayName} suspended.`);
      } catch (err) {
        ctx.showToast(formatActionableErrorWithNextStep(err), true);
      }
    })
  );
  panel.querySelectorAll("[data-col-resubmit]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const col = myCollectors.find((c) => c.id === btn.dataset.colResubmit);
      if (!col) return;
      try {
        await savePartnerCollector(
          {
            collectorEmail: col.collectorEmail,
            displayName: col.displayName,
            phone: col.phone || "",
            slotNumber: col.slotNumber || 1,
            status: "PENDING"
          },
          col.managerEmail || myEmail,
          ctx.getActorName(),
          ctx.getActorRole()
        );
        ctx.showToast(`Re-submitted ${col.displayName} for Admin approval!`);
      } catch (err) {
        ctx.showToast(formatActionableErrorWithNextStep(err), true);
      }
    })
  );
  panel.querySelectorAll("[data-col-remove]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const col = myCollectors.find((c) => c.id === btn.dataset.colRemove);
      if (!col) return;
      if (!window.confirm(`Remove dedicated collector ${col.displayName}?`)) return;
      try {
        await deletePartnerCollector(col, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast("Collector removed from slot.");
      } catch (err) {
        ctx.showToast(formatActionableErrorWithNextStep(err), true);
      }
    })
  );
  panel.querySelector("#ptScheduleCollectionForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const partnerObj = scopedPartners.find((p) => p.id === panel.querySelector("#ptSchedPartner").value);
    const collectorObj = myCollectors.find((c) => c.id === panel.querySelector("#ptSchedCollector").value);
    const schedMs = parseDateInputToMillis(panel.querySelector("#ptSchedDate").value);
    if (!partnerObj || !collectorObj) return;
    try {
      await schedulePartnerCollection(
        {
          partner: partnerObj,
          collector: collectorObj,
          scheduledDateMillis: schedMs,
          notes: panel.querySelector("#ptSchedNotes").value
        },
        myEmail,
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(`Collection scheduled for ${partnerObj.partnerCode} on ${formatShortDate(schedMs)}!`);
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#mgrResetPartnerHistoryBtn")?.addEventListener("click", async () => {
    const label = selectedPartner ? selectedPartner.partnerCode : `${scopedPartners.length} scoped partner(s)`;
    if (!window.confirm(`Reset partner history entries for ${label}? Counters will be preserved.`)) return;
    try {
      await resetManagerPartnerHistory(
        {
          partner: selectedPartner,
          scopedPartners,
          salesLogs,
          payouts,
          collections,
          resetCounters: false
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(`Partner history reset for ${label}.`);
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
    }
  });
  panel.querySelector("#mgrResetPartnerAllBtn")?.addEventListener("click", async () => {
    const label = selectedPartner ? selectedPartner.partnerCode : `${scopedPartners.length} scoped partner(s)`;
    if (!window.confirm(`Reset history AND zero out sales/share/liability totals for ${label}? This cannot be undone.`)) return;
    try {
      await resetManagerPartnerHistory(
        {
          partner: selectedPartner,
          scopedPartners,
          salesLogs,
          payouts,
          collections,
          resetCounters: true
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(`History & ledger totals reset for ${label}.`);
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
        machineCostPesos: mgrUiState.roiHardwarePesos,
        monthlyGrossSalesPesos: mgrUiState.roiMonthlyRevPesos,
        sharePercent: mgrUiState.roiSharePct
      });
      const out = panel.querySelector("#roiOutputBox");
      if (out) {
        out.innerHTML = `Net Monthly Share: <strong>₱${Number(calc.monthlyNetSharePesos || 0).toFixed(2)}</strong> • Break-Even: <strong>${calc.paybackMonths > 0 ? `${calc.paybackMonths} mo` : "N/A"}</strong> • Annual ROI: <strong>${calc.annualRoiPercent}%</strong>`;
      }
    })
  );
}

export function renderPartnerCollectorTab(panel, tabId, ctx) {
  if (tabId === "col-alerts") {
    renderStaffAlertsTab(panel, ctx);
    return;
  }
  const isAdmin = Boolean(ctx.state.roleAuth?.isAdmin);
  const myEmail = String(ctx.state.currentUser?.email || "").trim().toLowerCase();
  const myColRecord = ctx.state.roleAuth?.myCollectorRecord || null;
  const partners = ctx.state.pisoWifiPartners || [];
  const allCollections = ctx.state.partnerCollections || [];
  const myCollections = allCollections
    .filter((c) => isAdmin || String(c.collectorEmail || "").trim().toLowerCase() === myEmail || (myColRecord?.managerEmail && String(c.managerEmail || "").trim().toLowerCase() === String(myColRecord.managerEmail).trim().toLowerCase()))
    .sort((a, b) => (Number(a.scheduledDateMillis || 0) - Number(b.scheduledDateMillis || 0)));

  const scheduledQueue = myCollections.filter((c) => c.status === "SCHEDULED");
  const historyRows = [...myCollections.filter((c) => c.status !== "SCHEDULED")].sort(
    (a, b) => (Number(b.collectedDateMillis || b.scheduledDateMillis || 0) - Number(a.collectedDateMillis || a.scheduledDateMillis || 0))
  );

  const selectedSchedule =
    scheduledQueue.find((c) => c.id === mgrUiState.activeScheduleIdForReport) || null;
  const selectedPartner =
    (selectedSchedule ? partners.find((p) => p.id === selectedSchedule.partnerId) : null) ||
    partners.find((p) => p.id === mgrUiState.selectedCollectionPartnerId) ||
    partners[0] ||
    null;

  const todayIso = new Date().toISOString().slice(0, 10);
  const schedIso = selectedSchedule?.scheduledDateMillis
    ? new Date(Number(selectedSchedule.scheduledDateMillis)).toISOString().slice(0, 10)
    : todayIso;
  const previewSharePct = Number(selectedSchedule?.sharePercent ?? selectedPartner?.sharePercent ?? 60);

  const trCol = (key) => (ctx.t ? ctx.t(key) : translateUi(key, ctx.langPref || ctx.state?.langPref || "en"));
  const collectorHistorySummary = summarizePartnerHistory(
    historyRows.map((c) => ({
      grossCentavos: c.grossSalesCentavos,
      shareAmountCentavos: c.customerShareCentavos,
      billsCentavos: c.billsCentavos
    }))
  );

  panel.innerHTML = `
    <div class="grid-3">
      <div class="stat-card">
        <div class="stat-label">Scheduled Collections</div>
        <div class="stat-value">${escapeHtml(scheduledQueue.length)}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Completed Reports</div>
        <div class="stat-value" style="color:#6EE7B7;">${escapeHtml(historyRows.length)}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Assigned Partner Manager</div>
        <div class="small mt-8"><strong>${escapeHtml(myColRecord?.managerName || myColRecord?.managerEmail || "Partner Operations")}</strong></div>
      </div>
    </div>

    <div class="grid-2 mt-12">
      <div class="card">
        <h3>📅 Assigned Collection Schedule (${scheduledQueue.length})</h3>
        <div class="mt-8">
          ${
            scheduledQueue.length === 0
              ? `<p class="small muted">No pending scheduled collections. You can also log an ad-hoc coin collection in the report form.</p>`
              : scheduledQueue
                  .map(
                    (c) => `
                  <div class="card-inset mt-8">
                    <div class="row-between">
                      <div>
                        <strong class="mono">${escapeHtml(c.partnerCode)}</strong> — ${escapeHtml(c.partnerName)}
                        <div class="small muted">📍 ${escapeHtml(c.cityArea || "Site")} • Scheduled: <strong>${escapeHtml(formatShortDate(c.scheduledDateMillis))}</strong></div>
                      </div>
                      <button class="btn btn-emerald btn-sm" type="button" data-col-pick-sched="${escapeHtml(c.id)}">Collect &amp; Report</button>
                    </div>
                    ${c.notes ? `<div class="small muted mt-4">${escapeHtml(c.notes)}</div>` : ""}
                  </div>`
                  )
                  .join("")
          }
        </div>
      </div>

      <form id="collectorReportForm" class="card">
        <h3>🪙 Collect Coins &amp; Report to Manager</h3>
        <div class="form-grid mt-8">
          <label>PisoWiFi Partner *
            <select id="colPartnerSelect" required>
              ${partners.length === 0 ? `<option value="">No partners available</option>` : partners.map((p) => `<option value="${escapeHtml(p.id)}" ${selectedPartner?.id === p.id ? "selected" : ""}>${escapeHtml(p.partnerCode)} — ${escapeHtml(p.customerName || p.ownerName || "Partner")} (${escapeHtml(p.sharePercent || 60)}%)</option>`).join("")}
            </select>
          </label>
          <label>Scheduled Date * <input id="colSchedDate" type="date" value="${schedIso}" required /></label>
          <label>Date Collected * <input id="colCollectedDate" type="date" value="${todayIso}" required /></label>
          <label>Partner Share % <input id="colSharePct" type="number" min="5" max="95" value="${escapeHtml(previewSharePct)}" /></label>
          <label>Gross Sales / Coins Collected (₱) * <input id="colGrossPesos" type="number" step="0.01" min="1" placeholder="3200.00" required /></label>
          <label>Bills Deducted (₱) <input id="colBillsPesos" type="number" step="0.01" min="0" value="0" /></label>
        </div>
        <label class="mt-8">Notes / Machine Serial <input id="colNotes" type="text" placeholder="Collected from PisoWiFi coin box + verified bills" value="${escapeHtml(selectedSchedule?.notes || "")}" /></label>
        <div id="colLiveCalcBox" class="card-inset mt-8 small">
          Enter Gross Sales &amp; Bills to preview Net Revenue &amp; Customer Partner Share (${escapeHtml(previewSharePct)}%).
        </div>
        <button id="colSubmitReportBtn" class="btn btn-emerald mt-12" type="submit" ${partners.length === 0 ? "disabled" : ""}>Submit Collection Report to Manager</button>
      </form>
    </div>

    <div class="card mt-12" id="collectorHistoryCard">
      <h3>📜 ${escapeHtml(trCol("collectorHistoryHeading"))} (${historyRows.length})</h3>
      <div class="history-summary-strip">
        <div class="history-summary-box">
          <span class="small muted">${escapeHtml(trCol("totalGrossAmount"))}</span>
          <strong>${escapeHtml(formatCentavos(collectorHistorySummary.totalGrossCentavos))}</strong>
        </div>
        <div class="history-summary-box">
          <span class="small muted">${escapeHtml(trCol("totalAmountShared"))}</span>
          <strong style="color:#6EE7B7;">${escapeHtml(formatCentavos(collectorHistorySummary.totalSharedCentavos))}</strong>
        </div>
        <div class="history-summary-box">
          <span class="small muted">${escapeHtml(trCol("totalBillsDeducted"))}</span>
          <strong>${escapeHtml(formatCentavos(collectorHistorySummary.totalBillsCentavos))}</strong>
        </div>
      </div>
      <div style="overflow-x:auto;" class="mt-8">
        <table style="width:100%;border-collapse:collapse;font-size:0.84rem;">
          <thead>
            <tr style="border-bottom:1px solid var(--border);text-align:left;color:#94A3B8;">
              <th style="padding:8px;">${escapeHtml(trCol("colScheduledDate"))}</th>
              <th style="padding:8px;">${escapeHtml(trCol("colCollectedDate"))}</th>
              <th style="padding:8px;">${escapeHtml(trCol("colPartner"))}</th>
              <th style="padding:8px;">${escapeHtml(trCol("colGrossAmount"))}</th>
              <th style="padding:8px;">${escapeHtml(trCol("colBills"))}</th>
              <th style="padding:8px;">${escapeHtml(trCol("colSharePct"))}</th>
              <th style="padding:8px;">${escapeHtml(trCol("colAmountShared"))}</th>
              <th style="padding:8px;">Notes</th>
            </tr>
          </thead>
          <tbody>
            ${
              historyRows.length === 0
                ? `<tr><td colspan="8" class="muted" style="padding:12px;">No collection reports submitted yet.</td></tr>`
                : historyRows
                    .slice(0, 25)
                    .map(
                      (c) => `
                  <tr style="border-bottom:1px solid rgba(148,163,184,0.12);">
                    <td style="padding:8px;">${escapeHtml(formatShortDate(c.scheduledDateMillis))}</td>
                    <td style="padding:8px;">${escapeHtml(formatShortDate(c.collectedDateMillis))}</td>
                    <td style="padding:8px;" class="mono"><strong>${escapeHtml(c.partnerCode)}</strong></td>
                    <td style="padding:8px;"><strong>${escapeHtml(formatCentavos(c.grossSalesCentavos))}</strong></td>
                    <td style="padding:8px;">${escapeHtml(formatCentavos(c.billsCentavos))}</td>
                    <td style="padding:8px;">${escapeHtml(c.sharePercent)}%</td>
                    <td style="padding:8px;"><strong style="color:#6EE7B7;">${escapeHtml(formatCentavos(c.customerShareCentavos))}</strong></td>
                    <td style="padding:8px;" class="small muted">${escapeHtml(c.notes || "—")}</td>
                  </tr>`
                    )
                    .join("")
            }
          </tbody>
        </table>
      </div>
    </div>
  `;

  const updateCalcPreview = () => {
    const grossCents = Math.max(0, parsePesosToCentavos(panel.querySelector("#colGrossPesos")?.value || "0"));
    const billsCents = Math.max(0, parsePesosToCentavos(panel.querySelector("#colBillsPesos")?.value || "0"));
    const pct = Number(panel.querySelector("#colSharePct")?.value || previewSharePct);
    const calc = computeCollectionBreakdown({
      grossSalesCentavos: grossCents,
      billsCentavos: billsCents,
      sharePercent: pct
    });
    const box = panel.querySelector("#colLiveCalcBox");
    if (box) {
      box.innerHTML = `Net After Bills: <strong>${escapeHtml(formatCentavos(calc.netCollectibleCentavos))}</strong> • Customer Partner Share (${escapeHtml(calc.sharePercent)}%): <strong style="color:#6EE7B7;">${escapeHtml(formatCentavos(calc.customerShareCentavos))}</strong> • WiFast Share: <strong>${escapeHtml(formatCentavos(calc.companyShareCentavos))}</strong>`;
    }
  };
  ["#colGrossPesos", "#colBillsPesos", "#colSharePct"].forEach((sel) =>
    panel.querySelector(sel)?.addEventListener("input", updateCalcPreview)
  );
  panel.querySelector("#colPartnerSelect")?.addEventListener("change", (ev) => {
    mgrUiState.selectedCollectionPartnerId = ev.target.value;
    mgrUiState.activeScheduleIdForReport = "";
    renderPartnerCollectorTab(panel, tabId, ctx);
  });
  panel.querySelectorAll("[data-col-pick-sched]").forEach((btn) =>
    btn.addEventListener("click", () => {
      mgrUiState.activeScheduleIdForReport = btn.dataset.colPickSched;
      renderPartnerCollectorTab(panel, tabId, ctx);
    })
  );
  panel.querySelector("#collectorReportForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const pObj = partners.find((p) => p.id === panel.querySelector("#colPartnerSelect").value);
    if (!pObj) return;
    const btn = panel.querySelector("#colSubmitReportBtn");
    btn.disabled = true;
    try {
      const grossCents = parsePesosToCentavos(panel.querySelector("#colGrossPesos").value);
      const billsCents = Math.max(0, parsePesosToCentavos(panel.querySelector("#colBillsPesos").value || "0"));
      const sharePct = Number(panel.querySelector("#colSharePct").value || pObj.sharePercent || 60);
      const schedMs = parseDateInputToMillis(panel.querySelector("#colSchedDate").value);
      const collectedMs = parseDateInputToMillis(panel.querySelector("#colCollectedDate").value);
      await submitCollectorCollectionReport(
        {
          partner: pObj,
          collectionDoc: selectedSchedule,
          scheduledDateMillis: schedMs,
          collectedDateMillis: collectedMs,
          grossSalesCentavos: grossCents,
          billsCentavos: billsCents,
          sharePercent: sharePct,
          notes: panel.querySelector("#colNotes").value
        },
        myColRecord,
        ctx.getActorName(),
        myEmail
      );
      mgrUiState.activeScheduleIdForReport = "";
      ctx.showToast(`Collection report submitted & added to history for ${pObj.partnerCode}!`);
    } catch (err) {
      ctx.showToast(formatActionableErrorWithNextStep(err), true);
      btn.disabled = false;
    }
  });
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

export function renderPartnerManagerTab(panel, tabId, ctx) {
  switch (tabId) {
    case "pm-alerts":
      renderStaffAlertsTab(panel, ctx);
      break;
    case "pm-partners":
    default:
      renderPisoWifiPartnersTab(panel, ctx);
      break;
  }
}
