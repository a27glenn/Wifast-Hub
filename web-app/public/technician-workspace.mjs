import {
  APP_INVITE_BASE_URL,
  CITY_GPS_PRESETS,
  FIELD_TRACKING_LABELS,
  JOB_STATUS_LABELS,
  ORDER_STATUS_LABELS,
  PRODUCT_SHARE_BASE_URL,
  REPAIR_CATEGORIES,
  buildAffiliateInviteLink,
  canTechnicianMarkCompleted,
  filterOpenJobsForTechnician,
  formatCentavos,
  hasCustomerRecordedPayment,
  TECHNICIAN_WORKFLOW_FAQS
} from "./shared-logic.mjs";

import {
  acceptOpenJob,
  clearAllNotifications,
  deleteNotification,
  markAllNotificationsRead,
  markNotificationRead,
  registerOrUpdateTechnician,
  requestAffiliatePayout,
  requestTechnicianPayout,
  technicianUpdateDeliveryStatus,
  updateJobStatusAsTechnician,
  updateRepairFieldTracking,
  updateTechnicianLocation,
  updateTechnicianOnlineStatus,
  updateTechnicianPhoto
} from "./firebase-service.mjs";

import {
  HISTORY_JOB_STATUSES,
  escapeHtml,
  formatDateTime,
  renderTechnicianRewardsCard,
  statusPillClass,
  toSortMillis
} from "./ui-helpers.mjs";

export const TECHNICIAN_TABS = [
  { id: "tech-open", icon: "📋", title: "Open Jobs Board", subtitle: "Claim available repair requests for Manager approval." },
  { id: "tech-jobs", icon: "🔧", title: "My Assigned Jobs", subtitle: "Track arrival, submit quotes, edit invoices, and complete repairs." },
  { id: "tech-deliveries", icon: "📦", title: "Product Deliveries", subtitle: "Update order delivery milestones from confirmed to delivered." },
  { id: "tech-earnings", icon: "💰", title: "Earnings & Payouts", subtitle: "View commission ledger, customer reviews, and request payouts." },
  { id: "tech-affiliate", icon: "🎁", title: "Affiliate Partner", subtitle: "Refer customers & partners to earn commissions." },
  { id: "tech-alerts", icon: "🔔", title: "Alerts & Notifications", subtitle: "Real-time job assignments, approvals, and browser alerts." },
  { id: "tech-profile", icon: "🪪", title: "Technician Verification & GPS", subtitle: "Manage verification, profile photo, specialties, GPS pin & web alerts." }
];

const techUiState = {
  selectedSpecialties: new Set(["Pisowifi Repair"]),
  specialtiesSyncedForUid: "",
  showEditVerification: false,
  pendingIdDocBase64: "",
  pendingPhotoBase64: "",
  techLatInput: "",
  techLngInput: ""
};

function renderTechStatusHeader(ctx) {
  const tech = ctx.state.myTechProfile;
  const ver = ctx.state.myTechVerification;
  if (!tech) {
    return `
      <div class="banner" style="margin-bottom:14px;">
        <strong>Technician Onboarding Required</strong> — Complete your verification profile below (phone, service area, specialties, and Government ID) so Managers can approve your account.
      </div>
    `;
  }

  const approval = tech.approvalStatus || "PENDING";
  const online = Boolean(tech.isOnline);
  const approvalBadge =
    approval === "APPROVED"
      ? `<span class="pill pill-success">✓ Approved Technician</span>`
      : approval === "SUSPENDED"
      ? `<span class="pill pill-danger">⚠ Account Suspended</span>`
      : approval === "REJECTED"
      ? `<span class="pill pill-danger">✕ Application Rejected</span>`
      : `<span class="pill pill-warning">⏳ Pending Verification</span>`;

  return `
    <div class="card" style="margin-bottom:14px;">
      <div class="row-between">
        <div class="row-gap">
          ${
            tech.photoBase64
              ? `<img src="${escapeHtml(tech.photoBase64)}" alt="${escapeHtml(tech.displayName)}" class="product-img" style="width:52px;height:52px;border-radius:50%;" />`
              : `<div class="product-img" style="width:52px;height:52px;border-radius:50%;display:grid;place-items:center;">👷</div>`
          }
          <div>
            <div class="row-gap">
              <strong>${escapeHtml(tech.displayName || "WiFast Technician")}</strong>
              ${approvalBadge}
              <span class="pill ${online ? "pill-success" : "pill-warning"}">${online ? "● Active / Online" : "○ Offline"}</span>
            </div>
            <div class="small muted mt-8">
              📍 ${escapeHtml(tech.serviceArea || "Philippines")} • 📞 ${escapeHtml(tech.phone || "No phone")} • ⭐ ${escapeHtml(Number(tech.ratingAvg || 0).toFixed(1))} (${escapeHtml(tech.ratingCount || 0)} reviews)
            </div>
          </div>
        </div>
        <div class="row-gap">
          <button id="techToggleOnlineBtn" class="btn ${online ? "btn-outline" : "btn-emerald"} btn-sm" type="button">
            ${online ? "Go Offline" : "Go Online / Active"}
          </button>
        </div>
      </div>
      ${
        approval === "REJECTED" && ver?.rejectionReason
          ? `<div class="banner error mt-8">Rejection note: ${escapeHtml(ver.rejectionReason)}</div>`
          : ""
      }
      ${renderTechnicianRewardsCard(tech)}
    </div>
  `;
}

function wireTechHeaderActions(panel, ctx) {
  const tech = ctx.state.myTechProfile;
  panel.querySelector("#techToggleOnlineBtn")?.addEventListener("click", async () => {
    const btn = panel.querySelector("#techToggleOnlineBtn");
    btn.disabled = true;
    try {
      await updateTechnicianOnlineStatus(!tech?.isOnline);
      ctx.showToast(!tech?.isOnline ? "You are now Active / Online!" : "Status set to Offline.");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function renderTechRegistrationForm(ctx, isUpdateMode = false) {
  const tech = ctx.state.myTechProfile;
  const ver = ctx.state.myTechVerification;
  const user = ctx.state.userProfile || {};
  const uid = ctx.state.currentUser?.uid || "";

  if (techUiState.specialtiesSyncedForUid !== uid) {
    techUiState.specialtiesSyncedForUid = uid;
    if (Array.isArray(tech?.specialties) && tech.specialties.length > 0) {
      techUiState.selectedSpecialties = new Set(tech.specialties);
    } else {
      techUiState.selectedSpecialties = new Set([REPAIR_CATEGORIES[1]]);
    }
  }

  const categories = ctx.getAvailableCategories();

  return `
    <form id="techVerificationForm" class="card">
      <h3>${isUpdateMode ? "Update Technician Verification & Specialties" : "Apply as WiFast Technician"}</h3>
      <p class="muted small">Provide your contact details, service area, repair specialties, and Government ID for Manager approval.</p>

      <div class="form-grid mt-12">
        <label>
          Full Name *
          <input id="tvName" type="text" value="${escapeHtml(tech?.displayName || user.displayName || "")}" required />
        </label>
        <label>
          Contact Phone Number *
          <input id="tvPhone" type="tel" value="${escapeHtml(tech?.phone || ver?.phone || user.phone || "")}" placeholder="0917 123 4567" required />
        </label>
        <label>
          City / Service Area *
          <input id="tvServiceArea" type="text" value="${escapeHtml(tech?.serviceArea || user.city || "")}" placeholder="e.g., Cebu City, Metro Manila" required />
        </label>
        <label>
          Complete Street Address *
          <input id="tvAddress" type="text" value="${escapeHtml(ver?.address || user.address || "")}" placeholder="House #, Street, Barangay" required />
        </label>
        <label>
          Government ID Type *
          <input id="tvGovIdType" type="text" value="${escapeHtml(ver?.govIdType || "Philippine National ID / Driver's License")}" required />
        </label>
        <label>
          Government ID Number *
          <input id="tvGovIdNum" type="text" value="${escapeHtml(ver?.govIdNumber || "")}" placeholder="Enter ID number" required />
        </label>
      </div>

      <div class="mt-12">
        <div class="small" style="font-weight:600;margin-bottom:8px;">Repair Specialties (select 1 or more) *</div>
        <div class="chip-row" id="tvSpecChips">
          ${categories
            .map(
              (cat) => `
            <button type="button" class="chip ${techUiState.selectedSpecialties.has(cat) ? "active" : ""}" data-tv-spec="${escapeHtml(cat)}">
              ${escapeHtml(cat)}
            </button>`
            )
            .join("")}
        </div>
      </div>

      <label class="mt-12">
        Short Bio &amp; Experience
        <textarea id="tvBio" rows="2" placeholder="Years of experience with PisoWiFi, Aircon, Tubig Machine, PC, or Electronics...">${escapeHtml(tech?.bio || "")}</textarea>
      </label>

      <div class="form-grid mt-12">
        <label>
          Government ID Photo (Optional/Recommended)
          <input id="tvGovDocFile" type="file" accept="image/*" />
        </label>
        <label>
          Technician Profile Photo (Optional)
          <input id="tvPhotoFile" type="file" accept="image/*" />
        </label>
      </div>

      <div class="row-gap mt-16">
        <button id="tvSubmitBtn" class="btn btn-primary" type="submit">
          ${isUpdateMode ? "Save & Update Verification" : "Submit Technician Application"}
        </button>
        ${
          isUpdateMode
            ? `<button id="tvCancelBtn" class="btn btn-outline" type="button">Cancel</button>`
            : ""
        }
      </div>
    </form>
  `;
}

function wireTechRegistrationForm(panel, ctx) {
  panel.querySelectorAll("[data-tv-spec]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const cat = btn.dataset.tvSpec;
      if (techUiState.selectedSpecialties.has(cat)) {
        if (techUiState.selectedSpecialties.size > 1) {
          techUiState.selectedSpecialties.delete(cat);
        }
      } else {
        techUiState.selectedSpecialties.add(cat);
      }
      btn.classList.toggle("active", techUiState.selectedSpecialties.has(cat));
    });
  });

  panel.querySelector("#tvGovDocFile")?.addEventListener("change", async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    try {
      techUiState.pendingIdDocBase64 = await ctx.compressImageFileToBase64(file);
      ctx.showToast("Government ID photo ready.");
    } catch (err) {
      ctx.showToast(err.message, true);
    }
  });

  panel.querySelector("#tvPhotoFile")?.addEventListener("change", async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    try {
      techUiState.pendingPhotoBase64 = await ctx.compressImageFileToBase64(file);
      ctx.showToast("Profile photo ready.");
    } catch (err) {
      ctx.showToast(err.message, true);
    }
  });

  panel.querySelector("#tvCancelBtn")?.addEventListener("click", () => {
    techUiState.showEditVerification = false;
    ctx.renderActiveTab();
  });

  panel.querySelector("#techVerificationForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#tvSubmitBtn");
    btn.disabled = true;
    try {
      await registerOrUpdateTechnician({
        displayName: panel.querySelector("#tvName").value,
        phone: panel.querySelector("#tvPhone").value,
        serviceArea: panel.querySelector("#tvServiceArea").value,
        address: panel.querySelector("#tvAddress").value,
        govIdType: panel.querySelector("#tvGovIdType").value,
        govIdNumber: panel.querySelector("#tvGovIdNum").value,
        specialties: Array.from(techUiState.selectedSpecialties),
        bio: panel.querySelector("#tvBio").value,
        verificationDocBase64: techUiState.pendingIdDocBase64,
        photoBase64: techUiState.pendingPhotoBase64
      });
      techUiState.pendingIdDocBase64 = "";
      techUiState.pendingPhotoBase64 = "";
      techUiState.showEditVerification = false;
      ctx.showToast("Technician profile saved!");
      ctx.renderActiveTab();
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function renderOpenJobsTab(panel, ctx) {
  const tech = ctx.state.myTechProfile;
  if (!tech || tech.approvalStatus !== "APPROVED") {
    panel.innerHTML = renderTechStatusHeader(ctx) + renderTechRegistrationForm(ctx, Boolean(tech));
    wireTechHeaderActions(panel, ctx);
    wireTechRegistrationForm(panel, ctx);
    return;
  }

  const uid = ctx.state.currentUser?.uid;
  const openJobs = filterOpenJobsForTechnician(
    ctx.state.openJobs,
    uid,
    ctx.state.departments || []
  ).sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));

  panel.innerHTML = `
    ${renderTechStatusHeader(ctx)}
    <div class="row-between mb-12">
      <h3>Available Open Job Requests (${openJobs.length})</h3>
      <span class="muted small">Requests stay OPEN until a Manager approves your claim.</span>
    </div>
    ${
      openJobs.length === 0
        ? `<div class="card"><p class="muted">No open jobs available right now. Check back shortly or wait for Manager dispatch.</p></div>`
        : openJobs
            .map((job) => {
              const hasPin = Number.isFinite(Number(job.customerLatitude)) && Number.isFinite(Number(job.customerLongitude)) && (Number(job.customerLatitude) !== 0 || Number(job.customerLongitude) !== 0);
              const myPending = job.requestedTechnicianId === uid && job.managerApprovalStatus === "PENDING";
              const otherPending = job.requestedTechnicianId && job.requestedTechnicianId !== uid && job.managerApprovalStatus === "PENDING";
              return `
              <div class="card">
                <div class="card-header">
                  <div>
                    <div class="row-gap">
                      <strong class="mono">${escapeHtml(job.jobCode)}</strong>
                      <span class="pill pill-info">${escapeHtml(job.category)}</span>
                      ${myPending ? `<span class="pill pill-warning">Your Claim Pending Manager Approval</span>` : ""}
                      ${otherPending ? `<span class="pill pill-warning">Claimed by ${escapeHtml(job.requestedTechnicianName || "another tech")}</span>` : ""}
                    </div>
                    <div class="mt-8"><strong>${escapeHtml(job.deviceModel)}</strong></div>
                  </div>
                  <div class="row-gap">
                    ${hasPin ? `<button class="btn btn-outline btn-sm" data-open-pin="${escapeHtml(job.customerLatitude)},${escapeHtml(job.customerLongitude)}" type="button">📍 Map Pin</button>` : ""}
                    <button class="btn btn-primary btn-sm" data-claim-job="${escapeHtml(job.id)}" ${myPending || otherPending ? "disabled" : ""} type="button">
                      ${myPending ? "Awaiting Approval..." : "Request / Accept Job"}
                    </button>
                  </div>
                </div>
                <p class="small muted">${escapeHtml(job.problemDescription)}</p>
                <div class="small muted mt-8">
                  👤 ${escapeHtml(job.customerName || "Customer")} • 📍 ${escapeHtml(job.cityArea)} • 🗓️ ${escapeHtml(job.preferredSchedule || "Flexible")}
                </div>
              </div>`;
            })
            .join("")
    }
    <div class="card mt-12" id="techOpenFaqCard">
      <h3>❓ Technician Workflow Guide &amp; FAQ</h3>
      <div class="mt-8">
        ${TECHNICIAN_WORKFLOW_FAQS.map(
          (item) => `
          <details class="faq-details">
            <summary>${escapeHtml(item.q)}</summary>
            <p class="small muted mt-8">${escapeHtml(item.a)}</p>
          </details>`
        ).join("")}
      </div>
    </div>
  `;

  wireTechHeaderActions(panel, ctx);
  panel.querySelectorAll("[data-open-pin]").forEach((btn) => {
    btn.addEventListener("click", () => ctx.openExternalUrl(`https://maps.google.com/?q=${encodeURIComponent(btn.dataset.openPin)}`));
  });
  panel.querySelectorAll("[data-claim-job]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const job = openJobs.find((j) => j.id === btn.dataset.claimJob);
      if (!job) return;
      btn.disabled = true;
      try {
        await acceptOpenJob(
          job,
          tech.displayName || ctx.state.userProfile?.displayName || "Technician",
          ctx.state.departments || []
        );
        ctx.showToast(`Claim sent to Manager for ${job.jobCode}!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });
}

function renderMyTechJobsTab(panel, ctx) {
  const jobs = [...ctx.state.techAssignedJobs].sort((a, b) => toSortMillis(b.updatedAt || b.createdAt) - toSortMillis(a.updatedAt || a.createdAt));
  const activeJobs = jobs.filter((j) => !HISTORY_JOB_STATUSES.has(j.status));
  const completedCount = jobs.length - activeJobs.length;

  panel.innerHTML = `
    ${renderTechStatusHeader(ctx)}
    <div class="row-between mb-12">
      <h3>Active Assigned Jobs (${activeJobs.length})</h3>
      <span class="muted small">${completedCount} completed job(s) transferred to History</span>
    </div>

    ${
      activeJobs.length === 0
        ? `<div class="card"><p class="muted">No active repair jobs assigned to you right now.</p></div>`
        : activeJobs
            .map((job) => {
              const hasPin = Number.isFinite(Number(job.customerLatitude)) && Number.isFinite(Number(job.customerLongitude)) && (Number(job.customerLatitude) !== 0 || Number(job.customerLongitude) !== 0);
              const track = job.fieldTrackingStatus || "NONE";
              const paymentRecorded = hasCustomerRecordedPayment(job);
              return `
              <div class="card">
                <div class="card-header">
                  <div>
                    <div class="row-gap">
                      <strong class="mono">${escapeHtml(job.jobCode)}</strong>
                      <span class="pill ${statusPillClass(job.status)}">${escapeHtml(JOB_STATUS_LABELS[job.status] || job.status)}</span>
                      <span class="pill pill-info">📍 ${escapeHtml(FIELD_TRACKING_LABELS[track] || track)}</span>
                      ${paymentRecorded ? `<span class="pill pill-emerald">💳 ${escapeHtml(job.paymentStatus)}</span>` : ""}
                    </div>
                    <div class="mt-8"><strong>${escapeHtml(job.category)}</strong> — ${escapeHtml(job.deviceModel)}</div>
                  </div>
                  <div class="row-gap">
                    ${hasPin ? `<button class="btn btn-outline btn-sm" data-tech-job-pin="${escapeHtml(job.customerLatitude)},${escapeHtml(job.customerLongitude)}" type="button">📍 Map</button>` : ""}
                    <button class="btn btn-primary btn-sm" data-open-job="${escapeHtml(job.id)}" type="button">Quote, Invoice &amp; Details</button>
                  </div>
                </div>

                <p class="small muted">${escapeHtml(job.problemDescription)}</p>
                <div class="small muted mt-8">
                  👤 ${escapeHtml(job.customerName || "Customer")} • 📍 ${escapeHtml(job.cityArea)}
                  ${Number(job.quotedTotalCentavos) > 0 ? ` • 🧾 Invoice: <strong>${escapeHtml(formatCentavos(job.quotedTotalCentavos))}</strong>` : ""}
                  ${paymentRecorded ? ` • 💳 Paid: <strong>${escapeHtml(formatCentavos(job.paidAmountCentavos || 0))}</strong> (${escapeHtml(job.paymentStatus)})` : ""}
                </div>

                <div class="row-gap mt-12">
                  <button class="btn btn-outline btn-sm" data-track-job="${escapeHtml(job.id)}" data-track-val="ON_THE_WAY" type="button">🚚 On the Way</button>
                  <button class="btn btn-outline btn-sm" data-track-job="${escapeHtml(job.id)}" data-track-val="NEAR_LOCATION" type="button">📍 Near Location</button>
                  <button class="btn btn-outline btn-sm" data-track-job="${escapeHtml(job.id)}" data-track-val="ARRIVED" type="button">🏁 Arrived</button>
                  ${
                    ["ACCEPTED"].includes(job.status)
                      ? `<button class="btn btn-emerald btn-sm" data-status-job="${escapeHtml(job.id)}" data-status-val="INSPECTION" type="button">Start Inspection</button>`
                      : ""
                  }
                  ${
                    ["APPROVED", "QUOTATION_SUBMITTED", "AWAITING_PARTS", "INSPECTION"].includes(job.status)
                      ? `<button class="btn btn-emerald btn-sm" data-status-job="${escapeHtml(job.id)}" data-status-val="IN_PROGRESS" type="button">Start Repair</button>`
                      : ""
                  }
                  ${
                    canTechnicianMarkCompleted(job)
                      ? `<button class="btn btn-primary btn-sm" data-status-job="${escapeHtml(job.id)}" data-status-val="COMPLETED" type="button">✓ Mark Completed</button>`
                      : ""
                  }
                </div>
              </div>`;
            })
            .join("")
    }
    <div class="card mt-12" id="techJobsFaqCard">
      <h3>❓ Technician Repair &amp; Completion FAQ</h3>
      <div class="mt-8">
        ${TECHNICIAN_WORKFLOW_FAQS.map(
          (item) => `
          <details class="faq-details">
            <summary>${escapeHtml(item.q)}</summary>
            <p class="small muted mt-8">${escapeHtml(item.a)}</p>
          </details>`
        ).join("")}
      </div>
    </div>
  `;

  wireTechHeaderActions(panel, ctx);
  panel.querySelectorAll("[data-tech-job-pin]").forEach((btn) => {
    btn.addEventListener("click", () => ctx.openExternalUrl(`https://maps.google.com/?q=${encodeURIComponent(btn.dataset.techJobPin)}`));
  });
  panel.querySelectorAll("[data-open-job]").forEach((btn) => {
    btn.addEventListener("click", () => ctx.openJobModal(btn.dataset.openJob));
  });
  panel.querySelectorAll("[data-track-job]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const job = activeJobs.find((j) => j.id === btn.dataset.trackJob);
      if (!job) return;
      btn.disabled = true;
      try {
        await updateRepairFieldTracking(job, btn.dataset.trackVal);
        ctx.showToast(`Customer notified: ${FIELD_TRACKING_LABELS[btn.dataset.trackVal] || btn.dataset.trackVal}`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });
  panel.querySelectorAll("[data-status-job]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const job = activeJobs.find((j) => j.id === btn.dataset.statusJob);
      if (!job) return;
      btn.disabled = true;
      try {
        await updateJobStatusAsTechnician(job, btn.dataset.statusVal);
        ctx.showToast(
          btn.dataset.statusVal === "COMPLETED"
            ? `${job.jobCode} completed & moved to Admin History!`
            : `${job.jobCode} updated to ${JOB_STATUS_LABELS[btn.dataset.statusVal] || btn.dataset.statusVal}.`
        );
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });
}

function renderTechDeliveriesTab(panel, ctx) {
  const orders = [...ctx.state.techDeliveries].sort((a, b) => toSortMillis(b.updatedAt || b.createdAt) - toSortMillis(a.updatedAt || a.createdAt));
  const active = orders.filter((o) => !["DELIVERED", "CANCELLED"].includes(o.status));
  const done = orders.filter((o) => o.status === "DELIVERED");

  panel.innerHTML = `
    ${renderTechStatusHeader(ctx)}
    <div class="row-between mb-12">
      <h3>Assigned Product Deliveries (${active.length})</h3>
      <span class="muted small">${done.length} completed delivery/deliveries</span>
    </div>

    ${
      active.length === 0
        ? `<div class="card"><p class="muted">No active product deliveries assigned to you right now.</p></div>`
        : active
            .map(
              (o) => `
          <div class="card">
            <div class="card-header">
              <div>
                <div class="row-gap">
                  <strong class="mono">${escapeHtml(o.orderCode)}</strong>
                  <span class="pill ${statusPillClass(o.status)}">${escapeHtml(ORDER_STATUS_LABELS[o.status] || o.status)}</span>
                </div>
                <div class="mt-8"><strong>${escapeHtml(o.productName)}</strong> × ${escapeHtml(o.quantity)} • ${escapeHtml(formatCentavos(o.totalCentavos))}</div>
              </div>
              <div class="row-gap">
                ${
                  o.contactPhone
                    ? `<a class="btn btn-outline btn-sm" href="tel:${escapeHtml(o.contactPhone)}">📞 Call</a>
                       <a class="btn btn-outline btn-sm" href="sms:${escapeHtml(o.contactPhone)}">💬 Text</a>`
                    : ""
                }
              </div>
            </div>
            <div class="small muted">
              👤 ${escapeHtml(o.customerName)} • 📍 ${escapeHtml(o.deliveryAddress)}, ${escapeHtml(o.cityArea)}
            </div>
            <div class="row-gap mt-12">
              <button class="btn btn-outline btn-sm" data-deliv-id="${escapeHtml(o.id)}" data-deliv-status="SHIPPED" type="button">🚚 On the Way</button>
              <button class="btn btn-outline btn-sm" data-deliv-id="${escapeHtml(o.id)}" data-deliv-status="NEAR_LOCATION" type="button">📍 Near Location</button>
              <button class="btn btn-outline btn-sm" data-deliv-id="${escapeHtml(o.id)}" data-deliv-status="ARRIVED" type="button">🏁 Arrived</button>
              <button class="btn btn-emerald btn-sm" data-deliv-id="${escapeHtml(o.id)}" data-deliv-status="DELIVERED" type="button">✓ Mark Delivered</button>
            </div>
          </div>`
            )
            .join("")
    }
  `;

  wireTechHeaderActions(panel, ctx);
  panel.querySelectorAll("[data-deliv-id]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const order = active.find((o) => o.id === btn.dataset.delivId);
      if (!order) return;
      btn.disabled = true;
      try {
        await technicianUpdateDeliveryStatus(order, btn.dataset.delivStatus);
        ctx.showToast(
          btn.dataset.delivStatus === "DELIVERED"
            ? `${order.orderCode} delivered & archived!`
            : `Updated ${order.orderCode} to ${ORDER_STATUS_LABELS[btn.dataset.delivStatus]}`
        );
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    });
  });
}

function renderTechEarningsTab(panel, ctx) {
  const ledger = [...ctx.state.techLedger].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const payouts = [...ctx.state.techPayouts].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const reviews = [...ctx.state.techReviews].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));

  const readyEntries = ledger.filter((e) => e.settlementStatus !== "PAID_OUT" && !e.payoutRequestId);
  const readyCentavos = readyEntries.reduce((s, e) => s + Number(e.technicianTotalPayableCentavos || 0), 0);
  const totalEarned = ledger.reduce((s, e) => s + Number(e.technicianTotalPayableCentavos || 0), 0);

  panel.innerHTML = `
    ${renderTechStatusHeader(ctx)}
    <div class="grid-3">
      <div class="stat-card">
        <div class="stat-label">Ready for Payout</div>
        <div class="stat-value" style="color:#6EE7B7;">${escapeHtml(formatCentavos(readyCentavos))}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Total Ledger Earnings</div>
        <div class="stat-value">${escapeHtml(formatCentavos(totalEarned))}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Customer Reviews</div>
        <div class="stat-value">${escapeHtml(reviews.length)}</div>
      </div>
    </div>

    ${renderTechnicianRewardsCard(ctx.state.myTechProfile || {})}

    <form id="techPayoutForm" class="card mt-12">
      <h3>Request Technician Payout (${escapeHtml(formatCentavos(readyCentavos))} eligible)</h3>
      <div class="form-grid mt-8">
        <label>
          Payout Method
          <select id="tpMethod">
            <option value="GCash">GCash</option>
            <option value="Bank Transfer">Bank Transfer</option>
          </select>
        </label>
        <label>
          Account Number &amp; Name *
          <input id="tpAccount" type="text" placeholder="0917 123 4567 — Name" required />
        </label>
        <div style="display:flex;align-items:flex-end;">
          <button id="tpSubmitBtn" class="btn btn-emerald" type="submit" ${readyCentavos <= 0 ? "disabled" : ""}>Request Payout</button>
        </div>
      </div>
    </form>

    <div class="grid-2 mt-12">
      <div class="card">
        <h3>Commission Ledger (${ledger.length})</h3>
        ${
          ledger.length === 0
            ? `<p class="muted small">Completed jobs with approved invoices appear here.</p>`
            : ledger
                .slice(0, 20)
                .map(
                  (e) => `
              <div class="row-between mt-8" style="border-bottom:1px solid var(--border);padding-bottom:6px;">
                <div class="small">
                  <strong class="mono">${escapeHtml(e.jobCode)}</strong> • ${escapeHtml(e.category)}
                  <div class="muted">Customer paid ${escapeHtml(formatCentavos(e.totalCustomerChargeCentavos))} (Platform fee ${escapeHtml(formatCentavos(e.commissionCentavos))})</div>
                </div>
                <div style="text-align:right;">
                  <div class="mono"><strong>${escapeHtml(formatCentavos(e.technicianTotalPayableCentavos))}</strong></div>
                  <span class="pill ${statusPillClass(e.settlementStatus)}">${escapeHtml(e.settlementStatus)}</span>
                </div>
              </div>`
                )
                .join("")
        }
      </div>

      <div class="card">
        <h3>Payouts (${payouts.length}) &amp; Reviews (${reviews.length})</h3>
        ${
          payouts.length === 0
            ? `<p class="muted small">No payout requests yet.</p>`
            : payouts
                .slice(0, 10)
                .map(
                  (p) => `
              <div class="row-between mt-8" style="border-bottom:1px solid var(--border);padding-bottom:6px;">
                <div class="small"><strong>${escapeHtml(p.method)}</strong> • ${escapeHtml(p.accountDetails)}</div>
                <div class="row-gap">
                  <span class="mono">${escapeHtml(formatCentavos(p.amountCentavos))}</span>
                  <span class="pill ${statusPillClass(p.status)}">${escapeHtml(p.status)}</span>
                </div>
              </div>`
                )
                .join("")
        }
        ${
          reviews.length > 0
            ? `<h4 class="mt-16">Recent Customer Feedback</h4>` +
              reviews
                .slice(0, 8)
                .map(
                  (r) => `
                <div class="card-inset">
                  <div class="row-between small">
                    <strong>${escapeHtml(r.customerName)} (${escapeHtml(r.jobCode)})</strong>
                    <span>⭐ ${escapeHtml(r.rating)}/5</span>
                  </div>
                  ${r.comment ? `<div class="small muted mt-8">${escapeHtml(r.comment)}</div>` : ""}
                </div>`
                )
                .join("")
            : ""
        }
      </div>
    </div>
  `;

  wireTechHeaderActions(panel, ctx);
  panel.querySelector("#techPayoutForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#tpSubmitBtn");
    btn.disabled = true;
    try {
      await requestTechnicianPayout(
        ctx.state.myTechProfile?.displayName || ctx.state.userProfile?.displayName || "Technician",
        readyEntries,
        {
          method: panel.querySelector("#tpMethod").value,
          accountDetails: panel.querySelector("#tpAccount").value
        }
      );
      ctx.showToast("Payout request submitted for Admin processing!");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function renderTechAffiliateTab(panel, ctx) {
  const code = ctx.getEffectiveAffiliateCode();
  const profile = ctx.state.affiliateProfiles[0] || { clickCount: 0, signInCount: 0 };
  const referrals = [...ctx.state.affiliateReferrals].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const customApp = ctx.state.platformSettings?.appInviteBaseUrl || APP_INVITE_BASE_URL;
  const customProd = ctx.state.platformSettings?.productShareBaseUrl || PRODUCT_SHARE_BASE_URL;
  const appLink = buildAffiliateInviteLink({ code, targetType: "APP_DOWNLOAD", customAppBaseUrl: customApp, customProductBaseUrl: customProd });
  const repairLink = buildAffiliateInviteLink({ code, targetType: "REPAIR_JOB", customAppBaseUrl: customApp, customProductBaseUrl: customProd });
  const readyCentavos = referrals.filter((r) => r.status === "APPROVED").reduce((s, r) => s + Number(r.commissionCentavos || 0), 0);

  panel.innerHTML = `
    ${renderTechStatusHeader(ctx)}
    <div class="card">
      <div class="row-between">
        <div>
          <span class="muted small">Technician Affiliate ID</span>
          <div class="mono" style="font-size:1.5rem;font-weight:800;color:#6EE7B7;">${escapeHtml(code)}</div>
        </div>
        <button id="tAffCopyBtn" class="btn btn-primary btn-sm" type="button">Copy ID</button>
      </div>
      <div class="grid-3 mt-12">
        <div class="stat-card"><div class="stat-label">Clicks / Sign-Ins</div><div class="stat-value">${escapeHtml(profile.clickCount || 0)} / ${escapeHtml(profile.signInCount || 0)}</div></div>
        <div class="stat-card"><div class="stat-label">Qualified Referrals</div><div class="stat-value">${escapeHtml(referrals.length)}</div></div>
        <div class="stat-card"><div class="stat-label">Ready Commission</div><div class="stat-value">${escapeHtml(formatCentavos(readyCentavos))}</div></div>
      </div>
      <div class="card-inset mt-12">
        <div class="row-between"><span class="small mono" style="word-break:break-all;">App Invite: ${escapeHtml(appLink)}</span><button class="btn btn-outline btn-sm" data-t-copy="${escapeHtml(appLink)}" type="button">Copy</button></div>
        <div class="row-between mt-8"><span class="small mono" style="word-break:break-all;">Repair Link: ${escapeHtml(repairLink)}</span><button class="btn btn-outline btn-sm" data-t-copy="${escapeHtml(repairLink)}" type="button">Copy</button></div>
      </div>
    </div>
    <form id="tAffPayoutForm" class="card mt-12">
      <strong>Request Affiliate Payout (${escapeHtml(formatCentavos(readyCentavos))})</strong>
      <div class="form-grid mt-8">
        <select id="tAffMethod"><option value="GCash">GCash</option><option value="Bank Transfer">Bank Transfer</option></select>
        <input id="tAffAcc" type="text" placeholder="GCash / Bank Account Details" required />
        <button id="tAffBtn" class="btn btn-emerald" type="submit" ${readyCentavos <= 0 ? "disabled" : ""}>Request Payout</button>
      </div>
    </form>
  `;

  wireTechHeaderActions(panel, ctx);
  panel.querySelector("#tAffCopyBtn")?.addEventListener("click", () => ctx.copyText(code, `Copied ${code}`));
  panel.querySelectorAll("[data-t-copy]").forEach((b) => b.addEventListener("click", () => ctx.copyText(b.dataset.tCopy, "Copied invite link!")));
  panel.querySelector("#tAffPayoutForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#tAffBtn");
    btn.disabled = true;
    try {
      await requestAffiliatePayout({
        affiliateCode: code,
        userProfile: ctx.state.userProfile,
        referrals: ctx.state.affiliateReferrals,
        method: panel.querySelector("#tAffMethod").value,
        accountDetails: panel.querySelector("#tAffAcc").value
      });
      ctx.showToast("Affiliate payout requested!");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function renderTechAlertsTab(panel, ctx) {
  const alerts = [...ctx.state.notifications].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const notifPerm = ctx.getNotificationPermission?.() || "unsupported";
  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <h3>🔔 Technician Notifications (${alerts.length})</h3>
        <div class="row-gap">
          ${
            notifPerm !== "granted" && notifPerm !== "unsupported"
              ? `<button id="techAlertsPermBtn" class="btn btn-outline btn-sm" type="button">🔔 Enable Browser Alerts</button>`
              : notifPerm === "granted"
              ? `<span class="pill pill-success">🔔 Browser Alerts On</span>`
              : ""
          }
          <button id="techMarkAllReadBtn" class="btn btn-outline btn-sm" type="button">Mark All Read</button>
          <button id="techClearAlertsBtn" class="btn btn-danger btn-sm" type="button" ${alerts.length === 0 ? "disabled" : ""}>Clear All Alerts</button>
        </div>
      </div>
      ${
        alerts.length === 0
          ? `<p class="muted small mt-12">No notifications yet.</p>`
          : alerts
              .slice(0, 30)
              .map(
                (n) => `
            <div class="card-inset" style="border-left:3px solid ${n.read ? "var(--border)" : "var(--primary)"};">
              <div class="row-between">
                <strong>${escapeHtml(n.title)}</strong>
                <div class="row-gap">
                  ${!n.read ? `<button class="btn btn-outline btn-sm" data-t-read="${escapeHtml(n.id)}" type="button">Mark Read</button>` : `<span class="small muted">Read</span>`}
                  <button class="btn btn-ghost btn-sm" data-t-del="${escapeHtml(n.id)}" type="button" aria-label="Delete alert">✕</button>
                </div>
              </div>
              <p class="small muted mt-8">${escapeHtml(n.body)}</p>
              <div class="row-between small muted">
                <span>${escapeHtml(formatDateTime(n.createdAt))}</span>
                ${n.relatedJobId ? `<button class="btn btn-ghost btn-sm" data-t-open="${escapeHtml(n.relatedJobId)}" type="button">Open Job →</button>` : ""}
              </div>
            </div>`
              )
              .join("")
      }
    </div>
  `;

  panel.querySelector("#techAlertsPermBtn")?.addEventListener("click", async () => {
    await ctx.requestBrowserNotificationPermission?.();
    renderTechAlertsTab(panel, ctx);
  });
  panel.querySelector("#techMarkAllReadBtn")?.addEventListener("click", async () => {
    await markAllNotificationsRead(alerts);
    ctx.showToast("All notifications marked read.");
  });
  panel.querySelector("#techClearAlertsBtn")?.addEventListener("click", async () => {
    if (!alerts.length) return;
    await clearAllNotifications(alerts);
    ctx.showToast("All technician notifications cleared.");
  });
  panel.querySelectorAll("[data-t-read]").forEach((btn) =>
    btn.addEventListener("click", () => markNotificationRead(btn.dataset.tRead))
  );
  panel.querySelectorAll("[data-t-del]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      await deleteNotification(btn.dataset.tDel);
      ctx.showToast("Notification deleted.");
    })
  );
  panel.querySelectorAll("[data-t-open]").forEach((btn) =>
    btn.addEventListener("click", () => ctx.openJobModal(btn.dataset.tOpen))
  );
}

function renderTechProfileTab(panel, ctx) {
  const tech = ctx.state.myTechProfile;
  if (!tech || techUiState.showEditVerification) {
    panel.innerHTML = renderTechStatusHeader(ctx) + renderTechRegistrationForm(ctx, Boolean(tech));
    wireTechHeaderActions(panel, ctx);
    wireTechRegistrationForm(panel, ctx);
    return;
  }

  const latVal = techUiState.techLatInput || (tech.latitude ?? "");
  const lngVal = techUiState.techLngInput || (tech.longitude ?? "");
  const notifPerm = ctx.getNotificationPermission?.() || "unsupported";

  panel.innerHTML = `
    ${renderTechStatusHeader(ctx)}
    <div class="grid-2">
      <div class="card">
        <h3>Technician Details &amp; Photo</h3>
        <div class="small mt-12">
          <div><strong>Phone:</strong> ${escapeHtml(tech.phone || "")}</div>
          <div class="mt-8"><strong>Service Area:</strong> ${escapeHtml(tech.serviceArea || "")}</div>
          <div class="mt-8"><strong>Specialties:</strong> ${escapeHtml((tech.specialties || []).join(", "))}</div>
          <div class="mt-8"><strong>Bio:</strong> ${escapeHtml(tech.bio || "—")}</div>
        </div>
        <div class="row-gap mt-16">
          <button id="techEditVerBtn" class="btn btn-primary btn-sm" type="button">Edit Profile &amp; Specialties</button>
          <label class="btn btn-outline btn-sm" style="cursor:pointer;">
            Update Photo
            <input id="techQuickPhotoInput" type="file" accept="image/*" class="hidden" />
          </label>
          ${
            notifPerm !== "granted" && notifPerm !== "unsupported"
              ? `<button id="techNotifPermBtn" class="btn btn-outline btn-sm" type="button">🔔 Enable Browser Alerts</button>`
              : ""
          }
          ${
            ctx.canInstallPwa?.()
              ? `<button id="techInstallPwaBtn" class="btn btn-outline btn-sm" type="button">📲 Install Web App</button>`
              : ""
          }
        </div>
      </div>

      <form id="techGpsForm" class="card">
        <h3>📍 Technician GPS Pin</h3>
        <p class="small muted">Pin your base location so customers &amp; managers can dispatch nearby repairs.</p>
        <div class="chip-row mt-8">
          ${CITY_GPS_PRESETS.map(
            (p) => `<button type="button" class="chip" data-t-preset-lat="${p.lat}" data-t-preset-lng="${p.lng}" data-t-preset-lbl="${escapeHtml(p.label)}">${escapeHtml(p.label)}</button>`
          ).join("")}
        </div>
        <div class="form-grid mt-12">
          <label>Latitude <input id="techLatIn" type="number" step="any" value="${escapeHtml(latVal)}" required /></label>
          <label>Longitude <input id="techLngIn" type="number" step="any" value="${escapeHtml(lngVal)}" required /></label>
        </div>
        <div class="row-gap mt-12">
          <button id="techGeoDetectBtn" class="btn btn-outline btn-sm" type="button">Auto-Detect GPS</button>
          <button id="techSaveGpsBtn" class="btn btn-emerald btn-sm" type="submit">Save GPS Pin</button>
        </div>
      </form>
    </div>
  `;

  wireTechHeaderActions(panel, ctx);
  panel.querySelector("#techEditVerBtn")?.addEventListener("click", () => {
    techUiState.showEditVerification = true;
    ctx.renderActiveTab();
  });

  panel.querySelector("#techQuickPhotoInput")?.addEventListener("change", async (ev) => {
    const file = ev.target.files?.[0];
    if (!file) return;
    try {
      const encoded = await ctx.compressImageFileToBase64(file);
      await updateTechnicianPhoto(encoded);
      ctx.showToast("Technician photo updated!");
    } catch (err) {
      ctx.showToast(err.message, true);
    }
  });

  panel.querySelector("#techNotifPermBtn")?.addEventListener("click", async () => {
    await ctx.requestBrowserNotificationPermission?.();
    ctx.renderActiveTab();
  });

  panel.querySelector("#techInstallPwaBtn")?.addEventListener("click", async () => {
    await ctx.triggerPwaInstall?.();
    ctx.renderActiveTab();
  });

  panel.querySelectorAll("[data-t-preset-lat]").forEach((btn) => {
    btn.addEventListener("click", () => {
      techUiState.techLatInput = btn.dataset.tPresetLat;
      techUiState.techLngInput = btn.dataset.tPresetLng;
      panel.querySelector("#techLatIn").value = btn.dataset.tPresetLat;
      panel.querySelector("#techLngIn").value = btn.dataset.tPresetLng;
    });
  });

  panel.querySelector("#techGeoDetectBtn")?.addEventListener("click", () => {
    if (!navigator.geolocation) return ctx.showToast("Geolocation unavailable.", true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        techUiState.techLatInput = pos.coords.latitude.toFixed(6);
        techUiState.techLngInput = pos.coords.longitude.toFixed(6);
        panel.querySelector("#techLatIn").value = techUiState.techLatInput;
        panel.querySelector("#techLngIn").value = techUiState.techLngInput;
      },
      (err) => ctx.showToast(err.message, true)
    );
  });

  panel.querySelector("#techGpsForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#techSaveGpsBtn");
    btn.disabled = true;
    try {
      await updateTechnicianLocation(
        panel.querySelector("#techLatIn").value,
        panel.querySelector("#techLngIn").value
      );
      ctx.showToast("Technician GPS pin saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  });
}

export function renderTechnicianTab(panel, tabId, ctx) {
  switch (tabId) {
    case "tech-open":
      renderOpenJobsTab(panel, ctx);
      break;
    case "tech-jobs":
      renderMyTechJobsTab(panel, ctx);
      break;
    case "tech-deliveries":
      renderTechDeliveriesTab(panel, ctx);
      break;
    case "tech-earnings":
      renderTechEarningsTab(panel, ctx);
      break;
    case "tech-affiliate":
      renderTechAffiliateTab(panel, ctx);
      break;
    case "tech-alerts":
      renderTechAlertsTab(panel, ctx);
      break;
    case "tech-profile":
      renderTechProfileTab(panel, ctx);
      break;
    default:
      renderOpenJobsTab(panel, ctx);
  }
}
