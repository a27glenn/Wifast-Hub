import {
  APP_INVITE_BASE_URL,
  BEEP_PRESETS,
  JOB_STATUS_LABELS,
  MANAGER_TYPE_LABELS,
  ORDER_STATUS_LABELS,
  PRODUCT_SHARE_BASE_URL,
  REPAIR_CATEGORIES,
  filterVisitorSessions,
  formatCentavos,
  formatRelativeLastSeen,
  formatVisitorSurfaceLabel,
  getEffectiveVisitorState,
  normalizeAdSenseConfig,
  normalizeBeepConfig,
  parsePesosToCentavos,
  resolveManagerType,
  summarizeVisitorSessions
} from "./shared-logic.mjs";

import {
  adminApprovePartnerCollector,
  adminClearOfflineVisitors,
  adminDeleteAnnouncement,
  adminDeleteCoAdmin,
  adminDeleteManager,
  adminDeleteRepairCategory,
  adminOverrideJobStatus,
  adminProcessTechPayout,
  adminResetEarnings,
  adminResetHistory,
  adminResolveDispute,
  adminSaveAdSenseConfig,
  adminSaveCoAdmin,
  adminSaveManager,
  adminSavePlatformSettings,
  adminSaveRepairCategory,
  adminSegregatePisoWifiPartner,
  adminSendAnnouncement,
  adminVerifyPayment,
  deletePartnerCollector,
  processAffiliatePayout,
  savePartnerDepartment
} from "./firebase-service.mjs";

import {
  HISTORY_JOB_STATUSES,
  computeRevenueBuckets,
  escapeHtml,
  formatDateTime,
  renderRevenueSvgChart,
  statusPillClass,
  toSortMillis,
  triggerCsvDownload
} from "./ui-helpers.mjs";

import {
  renderBranchesTab,
  renderDepartmentsTab,
  renderRepairDispatchTab,
  renderShopManagementTab,
  renderStaffAlertsTab,
  renderTechManagementTab
} from "./manager-workspace.mjs";

export const ADMIN_TABS = [
  { id: "adm-overview", icon: "🛡️", title: "Administrator Dashboard", subtitle: "Full platform oversight across repairs, marketplace, and finances." },
  { id: "adm-techs", icon: "👷", title: "Technicians & Verification", subtitle: "Approve, suspend, reject, or delete technician accounts." },
  { id: "adm-repairs", icon: "🔧", title: "All Repair Orders", subtitle: "Dispatch technicians, approve claims, override statuses, or edit/delete jobs." },
  { id: "adm-finance", icon: "💳", title: "Finance, Payouts & Settings", subtitle: "Verify payments, process payouts, configure fees, and reset earnings." },
  { id: "adm-reports", icon: "📑", title: "Reports & CSV Exports", subtitle: "Period summaries and downloadable CSV financial reports." },
  { id: "adm-disputes", icon: "⚖️", title: "Disputes & Audit Logs", subtitle: "Resolve flagged jobs and inspect platform security audit trails." },
  { id: "adm-managers", icon: "🧑‍💼", title: "Managers, Collectors & Co-Admins", subtitle: "Approve manager & partner collector hires, suspend accounts, and manage co-admins." },
  { id: "adm-categories", icon: "🏷️", title: "Service Categories", subtitle: "Manage repair and technical service categories across Android & Web." },
  { id: "adm-depts", icon: "🏢", title: "Departments", subtitle: "Admin & Co-Admin only: create departments, area routing, managers, and technicians." },
  { id: "adm-branches", icon: "📍", title: "Branches & Area Coverage", subtitle: "Admin & Co-Admin only: configure branches, covered cities/areas, and Partner Managers." },
  { id: "adm-partners", icon: "📡", title: "PisoWiFi Partner Segregation", subtitle: "Create partner departments and segregate PisoWiFi partners to Partner Managers & Branches." },
  { id: "adm-shop", icon: "🛒", title: "Marketplace & Deliveries", subtitle: "Manage shop inventory, promo banners, and assign delivery technicians." },
  { id: "adm-history", icon: "🗂️", title: "Completed History & Reset", subtitle: "Review completed repairs & delivered orders or reset archive history." },
  { id: "adm-alerts", icon: "🔔", title: "Alerts & Web App", subtitle: "Real-time notifications, browser alert permission, and web app installation." }
];

const admUiState = {
  overviewPeriod: "WEEKLY",
  reportPeriod: "30D",
  editingCatId: null,
  overrideJobId: null,
  managerTypeFilter: "ALL",
  formManagerType: "OPERATIONS",
  segFilterManager: "ALL",
  segEditingDeptId: null,
  segDeptMgrs: new Set(),
  segSelectedPartnerId: null,
  visitorFilter: "ALL_LIVE",
  visitorIncludeOffline: false,
  annTitle: "",
  annMessage: "",
  annTargetCust: true,
  annTargetTech: true,
  annTargetMgr: true
};

export function renderRealtimeVisitorsMonitorHtml(
  sessions = [],
  { filter = "ALL_LIVE", includeOffline = false, nowMs = Date.now() } = {}
) {
  const summary = summarizeVisitorSessions(sessions, nowMs);
  const filtered = filterVisitorSessions(sessions, {
    filter,
    includeOffline,
    nowMillis: nowMs
  });

  const filterChips = [
    ["ALL_LIVE", `All (${summary.liveTotal})`],
    ["WEB", `Web (${summary.webCount})`],
    ["ANDROID", `Android (${summary.androidCount})`],
    ["GUESTS", `Guests (${summary.guestCount})`]
  ];

  return `
    <div class="card mt-12" data-realtime-visitors-card>
      <div class="row-between">
        <div>
          <h3>🟢 Realtime Visitors Monitor</h3>
          <div class="small muted mt-8">
            <strong>${escapeHtml(summary.liveTotal)}</strong> live now
            (${escapeHtml(summary.onlineCount)} active, ${escapeHtml(summary.idleCount)} idle)
            • Web ${escapeHtml(summary.webCount)}
            • Android ${escapeHtml(summary.androidCount)}
          </div>
        </div>
        ${
          summary.offlineCount > 0
            ? `<button class="btn btn-outline btn-sm" id="admClearOfflineVisitorsBtn" data-adm-clear-visitors type="button">🧹 Clear Offline (${escapeHtml(summary.offlineCount)})</button>`
            : ""
        }
      </div>

      <div class="grid-3 mt-12">
        <div class="card-inset">
          <div class="small muted">Active Now</div>
          <div style="font-size:1.35rem;font-weight:700;color:#6EE7B7;">${escapeHtml(summary.onlineCount)}</div>
        </div>
        <div class="card-inset">
          <div class="small muted">Idle / Background</div>
          <div style="font-size:1.35rem;font-weight:700;color:#FCD34D;">${escapeHtml(summary.idleCount)}</div>
        </div>
        <div class="card-inset">
          <div class="small muted">Guests • Offline</div>
          <div style="font-size:1.35rem;font-weight:700;color:#93C5FD;">${escapeHtml(summary.guestCount)} <span class="small muted">/ ${escapeHtml(summary.offlineCount)} off</span></div>
        </div>
      </div>

      ${
        summary.topSurfaces.length > 0
          ? `<div class="chip-row mt-12">
              ${summary.topSurfaces
                .map((item) => `<span class="pill pill-info">${escapeHtml(item.surface)}: ${escapeHtml(item.count)}</span>`)
                .join("")}
            </div>`
          : ""
      }

      <div class="chip-row mt-12">
        ${filterChips
          .map(
            ([key, label]) =>
              `<button type="button" class="chip ${filter === key ? "active" : ""}" data-vis-filter="${escapeHtml(key)}">${escapeHtml(label)}</button>`
          )
          .join("")}
        <button type="button" class="chip ${includeOffline ? "active" : ""}" data-vis-offline>
          ${includeOffline ? "✓ Showing Offline" : "Show Offline"}
        </button>
      </div>

      <div class="mt-12" style="max-height:360px;overflow-y:auto;">
        ${
          filtered.length === 0
            ? `<p class="muted small">No visitor sessions match this filter yet. Live storefront guests, Android users, and Web clients appear here automatically.</p>`
            : filtered
                .slice(0, 40)
                .map((session) => {
                  const eff = getEffectiveVisitorState(session, nowMs);
                  const statePill =
                    eff === "ONLINE" ? "pill-success" : eff === "IDLE" ? "pill-warning" : "pill-neutral";
                  const platUpper = String(session.platform || "WEB").toUpperCase();
                  const platIcon = platUpper === "ANDROID" ? "📱" : "🌐";
                  const surfaceText = formatVisitorSurfaceLabel(session.surface, session.activeTab);
                  const lastSeenText = formatRelativeLastSeen(session.lastSeenAtMillis, nowMs);
                  return `
                  <div class="card-inset" data-visitor-row="${escapeHtml(session.id || session.sessionId || "")}">
                    <div class="row-between">
                      <div>
                        <strong>${platIcon} ${escapeHtml(session.visitorName || "Guest Visitor")}</strong>
                        <span class="pill pill-info" style="margin-left:6px;">${escapeHtml(session.visitorRole || "GUEST")}</span>
                        <span class="pill pill-neutral" style="margin-left:4px;">${escapeHtml(platUpper)}</span>
                      </div>
                      <span class="pill ${statePill}">${escapeHtml(eff)}</span>
                    </div>
                    <div class="small muted mt-8">
                      Viewing: <strong>${escapeHtml(surfaceText)}</strong>
                      ${session.cityArea ? ` • ${escapeHtml(session.cityArea)}` : ""}
                      ${session.language ? ` • ${escapeHtml(String(session.language).toUpperCase())}` : ""}
                      • ${escapeHtml(lastSeenText)}
                    </div>
                    ${session.deviceSummary ? `<div class="small muted">${escapeHtml(session.deviceSummary)}</div>` : ""}
                  </div>`;
                })
                .join("")
        }
      </div>
    </div>
  `;
}

function renderAdminOverviewTab(panel, ctx) {
  const jobs = ctx.state.allJobs;
  const ledger = ctx.state.allLedger;
  const techs = ctx.state.allTechnicians;
  const orders = ctx.state.allOrders;
  const disputes = ctx.state.allDisputes;
  const payouts = ctx.state.allPayouts;
  const affPayouts = ctx.state.allAffiliatePayouts;
  const payments = ctx.state.allPayments;
  const visitorSessions = ctx.state.visitorSessions || [];

  const nowMs = Date.now();
  const visitorSummary = summarizeVisitorSessions(visitorSessions, nowMs);

  const grossRepairRev = ledger.reduce((s, e) => s + Number(e.totalCustomerChargeCentavos || 0), 0);
  const commissionEarned = ledger.reduce((s, e) => s + Number(e.commissionCentavos || 0), 0);
  const marketRev = orders.filter((o) => o.status === "DELIVERED").reduce((s, o) => s + Number(o.totalCentavos || 0), 0);
  const approvedTechs = techs.filter((t) => t.approvalStatus === "APPROVED").length;
  const pendingTechs = techs.filter((t) => t.approvalStatus === "PENDING").length;
  const openDisputes = disputes.filter((d) => !["RESOLVED", "CLOSED"].includes(d.status)).length;
  const pendingPayments = payments.filter((p) => p.verificationStatus === "PENDING_VERIFICATION").length;
  const pendingPayouts = payouts.filter((p) => p.status === "PENDING").length + affPayouts.filter((p) => p.status === "PENDING").length;

  const buckets = computeRevenueBuckets(jobs, orders, admUiState.overviewPeriod);
  const adsense = normalizeAdSenseConfig(ctx.state.platformSettings);
  const announcements = [...(ctx.state.announcements || [])].sort(
    (a, b) => Number(b.createdAtMillis || toSortMillis(b.createdAt) || 0) - Number(a.createdAtMillis || toSortMillis(a.createdAt) || 0)
  );

  panel.innerHTML = `
    <div class="grid-3">
      <div class="stat-card">
        <div class="stat-label">Live Visitors Now</div>
        <div class="stat-value" style="color:#6EE7B7;">${escapeHtml(visitorSummary.liveTotal)} Live</div>
        <div class="small muted mt-8">${escapeHtml(visitorSummary.onlineCount)} active • ${escapeHtml(visitorSummary.idleCount)} idle • ${escapeHtml(visitorSummary.guestCount)} guests</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Repair Ledger Revenue</div>
        <div class="stat-value" style="color:#6EE7B7;">${escapeHtml(formatCentavos(grossRepairRev))}</div>
        <div class="small muted mt-8">Commission: ${escapeHtml(formatCentavos(commissionEarned))}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Delivered Shop Revenue</div>
        <div class="stat-value">${escapeHtml(formatCentavos(marketRev))}</div>
        <div class="small muted mt-8">${escapeHtml(orders.length)} total orders • ${escapeHtml(jobs.filter((j) => !HISTORY_JOB_STATUSES.has(j.status)).length)} Active Jobs • ${escapeHtml(approvedTechs)}/${escapeHtml(pendingTechs)} Techs</div>
      </div>
    </div>

    ${renderRealtimeVisitorsMonitorHtml(visitorSessions, {
      filter: admUiState.visitorFilter,
      includeOffline: admUiState.visitorIncludeOffline,
      nowMs
    })}

    <div class="grid-2 mt-12">
      <div class="card">
        <div class="row-between">
          <div>
            <h3>📢 Broadcast Announcement Pop-Up</h3>
            <p class="small muted">Pops up on all Customers, Technicians &amp; Managers screens within 5s and disappears after 5s.</p>
          </div>
          <span class="pill pill-info">Auto-hide: 5s</span>
        </div>
        <form id="admBroadcastAnnouncementForm" class="mt-12">
          <label>
            Announcement Title *
            <input id="annTitleInput" type="text" maxlength="120" value="${escapeHtml(admUiState.annTitle)}" placeholder="e.g., System Advisory or Promo Update" required />
          </label>
          <label class="mt-8">
            Pop-Up Message *
            <textarea id="annMsgInput" rows="2" maxlength="600" placeholder="Write the live pop-up message for Customers, Technicians, and Managers..." required>${escapeHtml(admUiState.annMessage)}</textarea>
          </label>
          <div class="small muted mt-8">Select Workspaces to Receive Pop-Up:</div>
          <div class="chip-row mt-8" id="annTargetCheckboxGroup">
            <label class="chip ${admUiState.annTargetCust ? "active" : ""}" style="display:inline-flex;align-items:center;gap:8px;cursor:pointer;">
              <input type="checkbox" id="annTargetCust" ${admUiState.annTargetCust ? "checked" : ""} style="width:16px;height:16px;accent-color:#3B82F6;" /> Customers Workspace
            </label>
            <label class="chip ${admUiState.annTargetTech ? "active" : ""}" style="display:inline-flex;align-items:center;gap:8px;cursor:pointer;">
              <input type="checkbox" id="annTargetTech" ${admUiState.annTargetTech ? "checked" : ""} style="width:16px;height:16px;accent-color:#3B82F6;" /> Technicians Workspace
            </label>
            <label class="chip ${admUiState.annTargetMgr ? "active" : ""}" style="display:inline-flex;align-items:center;gap:8px;cursor:pointer;">
              <input type="checkbox" id="annTargetMgr" ${admUiState.annTargetMgr ? "checked" : ""} style="width:16px;height:16px;accent-color:#3B82F6;" /> Managers Workspace
            </label>
          </div>
          <div id="annCheckboxHint" class="small ${!admUiState.annTargetCust && !admUiState.annTargetTech && !admUiState.annTargetMgr ? "" : "hidden"}" style="color:#FCA5A5;margin-top:6px;">
            Check at least one workspace checkbox above (Customers, Technicians, or Managers).
          </div>
          <div class="row-gap mt-12">
            <button id="annSendBtn" class="btn btn-primary btn-sm" type="submit" ${!admUiState.annTargetCust && !admUiState.annTargetTech && !admUiState.annTargetMgr ? "disabled" : ""}>📢 Send Pop-Up Announcement</button>
          </div>
        </form>
        ${
          announcements.length === 0
            ? `<p class="small muted mt-12">No announcements sent yet.</p>`
            : `<div class="mt-12" style="max-height:170px;overflow-y:auto;">
                ${announcements
                  .slice(0, 6)
                  .map(
                    (a) => `
                  <div class="card-inset mt-8 row-between">
                    <div class="small" style="flex:1;min-width:0;">
                      <strong>${escapeHtml(a.title)}</strong>
                      <div class="muted">${escapeHtml(a.message)}</div>
                      <div class="muted">Targets: ${escapeHtml((a.targetRoles || []).join(", "))} • ${escapeHtml(formatDateTime(a.createdAtMillis || a.createdAt))}</div>
                    </div>
                    <button class="btn btn-danger btn-sm" data-adm-del-ann="${escapeHtml(a.id)}" type="button">Delete</button>
                  </div>`
                  )
                  .join("")}
              </div>`
        }
      </div>

      <div class="card" id="admAdsenseCard">
        <div class="row-between">
          <div>
            <h3>💰 Google AdSense Control</h3>
            <p class="small muted">Remove or return Google AdSense ads across the Web Hub anytime.</p>
          </div>
          <span class="pill ${adsense.enabled ? "pill-success" : "pill-danger"}">
            ${adsense.enabled ? "ACTIVE / SHOWN" : "REMOVED"}
          </span>
        </div>
        <div class="form-grid mt-12">
          <label>
            AdSense Publisher Client ID
            <input id="admAdClientInput" type="text" placeholder="ca-pub-1234567890123456" value="${escapeHtml(ctx.state.platformSettings?.adsenseClientId || "")}" />
          </label>
          <label>
            Ad Slot ID (Optional)
            <input id="admAdSlotInput" type="text" placeholder="9876543210" value="${escapeHtml(ctx.state.platformSettings?.adsenseSlotId || "")}" />
          </label>
        </div>
        <div class="small muted mt-8">
          ${
            adsense.enabled
              ? adsense.isConfigured
                ? `Serving Google AdSense for ${escapeHtml(adsense.clientId)}. Click Remove to hide immediately.`
                : "AdSense is enabled. Enter your ca-pub Publisher ID above and Save/Return to render live ads."
              : "Google AdSense is currently REMOVED from all web pages. Click Return Google AdSense to restore it."
          }
        </div>
        <div class="row-gap mt-12">
          <button id="admAdRemoveBtn" class="btn btn-danger btn-sm" type="button" ${!adsense.enabled ? "disabled" : ""}>🗑️ Remove Google AdSense</button>
          <button id="admAdReturnBtn" class="btn btn-emerald btn-sm" type="button">♻️ Return / Enable AdSense</button>
        </div>
      </div>
    </div>

    <div class="card mt-12">
      <div class="row-between">
        <h3>📈 Revenue Visualization (${escapeHtml(admUiState.overviewPeriod)})</h3>
        <div class="chip-row">
          ${["DAILY", "WEEKLY", "MONTHLY"]
            .map((p) => `<button type="button" class="chip ${admUiState.overviewPeriod === p ? "active" : ""}" data-adm-rev="${p}">${p}</button>`)
            .join("")}
        </div>
      </div>
      <div class="mt-12">${renderRevenueSvgChart(buckets)}</div>
    </div>

    <div class="grid-2 mt-12">
      <div class="card">
        <h3>Admin Action Required</h3>
        <div class="small mt-12">
          <div>• Pending Payment Verifications: <strong>${escapeHtml(pendingPayments)}</strong></div>
          <div class="mt-8">• Pending Payout Requests (Tech + Affiliate): <strong>${escapeHtml(pendingPayouts)}</strong></div>
          <div class="mt-8">• Pending Manager Applicants: <strong>${escapeHtml(ctx.state.allManagers.filter((m) => m.status === "PENDING").length)}</strong></div>
          <div class="mt-8">• Pending Collector Hires: <strong>${escapeHtml((ctx.state.partnerCollectors || []).filter((c) => c.status === "PENDING").length)}</strong></div>
          <div class="mt-8">• Open Job Disputes: <strong>${escapeHtml(openDisputes)}</strong></div>
        </div>
        <div class="row-gap mt-16">
          <button class="btn btn-primary btn-sm" data-adm-jump="adm-finance" type="button">Open Finance &amp; Payouts</button>
          <button class="btn btn-outline btn-sm" data-adm-jump="adm-managers" type="button">Manage Staff</button>
        </div>
      </div>

      <div class="card">
        <h3>Recent Audit Activity (${ctx.state.auditLogs.length})</h3>
        ${
          ctx.state.auditLogs.length === 0
            ? `<p class="muted small">No audit entries logged yet.</p>`
            : [...ctx.state.auditLogs]
                .sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt))
                .slice(0, 6)
                .map(
                  (log) => `
              <div class="small mt-8" style="border-bottom:1px solid var(--border);padding-bottom:6px;">
                <strong>${escapeHtml(log.action)}</strong> — ${escapeHtml(log.summary)}
                <div class="muted">${escapeHtml(log.actorName)} (${escapeHtml(log.actorRole)}) • ${escapeHtml(formatDateTime(log.createdAt))}</div>
              </div>`
                )
                .join("")
        }
      </div>
    </div>
  `;

  panel.querySelectorAll("[data-adm-rev]").forEach((btn) =>
    btn.addEventListener("click", () => {
      admUiState.overviewPeriod = btn.dataset.admRev;
      renderAdminOverviewTab(panel, ctx);
    })
  );
  panel.querySelectorAll("[data-adm-jump]").forEach((btn) =>
    btn.addEventListener("click", () => ctx.switchTab(btn.dataset.admJump))
  );
  panel.querySelectorAll("[data-vis-filter]").forEach((btn) =>
    btn.addEventListener("click", () => {
      admUiState.visitorFilter = btn.dataset.visFilter || "ALL_LIVE";
      renderAdminOverviewTab(panel, ctx);
    })
  );
  panel.querySelector("[data-vis-offline]")?.addEventListener("click", () => {
    admUiState.visitorIncludeOffline = !admUiState.visitorIncludeOffline;
    renderAdminOverviewTab(panel, ctx);
  });
  panel.querySelector("[data-adm-clear-visitors]")?.addEventListener("click", async (ev) => {
    const btn = ev.currentTarget;
    btn.disabled = true;
    try {
      const cleared = await adminClearOfflineVisitors(ctx.state.visitorSessions || [], ctx.getActorRole());
      ctx.showToast(cleared > 0 ? `Cleared ${cleared} offline visitor session(s).` : "No offline visitor sessions to clear.");
    } catch (err) {
      ctx.showToast(err?.message || "Could not clear offline visitor logs.", true);
      btn.disabled = false;
    }
  });
  panel.querySelector("#annTitleInput")?.addEventListener("input", (ev) => {
    admUiState.annTitle = ev.target.value;
  });
  panel.querySelector("#annMsgInput")?.addEventListener("input", (ev) => {
    admUiState.annMessage = ev.target.value;
  });
  const syncAnnouncementTargetUi = () => {
    const custEl = panel.querySelector("#annTargetCust");
    const techEl = panel.querySelector("#annTargetTech");
    const mgrEl = panel.querySelector("#annTargetMgr");
    admUiState.annTargetCust = Boolean(custEl?.checked);
    admUiState.annTargetTech = Boolean(techEl?.checked);
    admUiState.annTargetMgr = Boolean(mgrEl?.checked);
    [custEl, techEl, mgrEl].forEach((cb) => {
      cb?.closest("label")?.classList.toggle("active", Boolean(cb.checked));
    });
    const anyChecked = admUiState.annTargetCust || admUiState.annTargetTech || admUiState.annTargetMgr;
    const sendBtn = panel.querySelector("#annSendBtn");
    if (sendBtn) sendBtn.disabled = !anyChecked;
    panel.querySelector("#annCheckboxHint")?.classList.toggle("hidden", anyChecked);
  };
  ["#annTargetCust", "#annTargetTech", "#annTargetMgr"].forEach((sel) => {
    panel.querySelector(sel)?.addEventListener("change", syncAnnouncementTargetUi);
  });

  panel.querySelector("#admBroadcastAnnouncementForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#annSendBtn");
    const targets = [];
    if (panel.querySelector("#annTargetCust")?.checked) targets.push("CUSTOMER");
    if (panel.querySelector("#annTargetTech")?.checked) targets.push("TECHNICIAN");
    if (panel.querySelector("#annTargetMgr")?.checked) targets.push("MANAGER");
    if (targets.length === 0) {
      ctx.showToast("Check at least one workspace checkbox (Customers, Technicians, or Managers).", true);
      return;
    }
    btn.disabled = true;
    try {
      await adminSendAnnouncement(
        {
          title: panel.querySelector("#annTitleInput").value,
          message: panel.querySelector("#annMsgInput").value,
          targetRoles: targets
        },
        ctx.getActorName()
      );
      admUiState.annTitle = "";
      admUiState.annMessage = "";
      panel.querySelector("#annTitleInput").value = "";
      panel.querySelector("#annMsgInput").value = "";
      ctx.showToast(`Announcement pop-up sent to: ${targets.join(", ")}!`);
    } catch (err) {
      ctx.showToast(err?.message || "Could not send announcement.", true);
    } finally {
      syncAnnouncementTargetUi();
    }
  });
  panel.querySelectorAll("[data-adm-del-ann]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      btn.disabled = true;
      try {
        await adminDeleteAnnouncement(btn.dataset.admDelAnn);
        ctx.showToast("Announcement deleted.");
      } catch (err) {
        ctx.showToast(err?.message || "Could not delete announcement.", true);
        btn.disabled = false;
      }
    })
  );
  const saveAdSenseFromOverview = async (enableFlag) => {
    const rmBtn = panel.querySelector("#admAdRemoveBtn");
    const retBtn = panel.querySelector("#admAdReturnBtn");
    if (rmBtn) rmBtn.disabled = true;
    if (retBtn) retBtn.disabled = true;
    try {
      await adminSaveAdSenseConfig(
        {
          adsenseEnabled: enableFlag,
          adsenseClientId: panel.querySelector("#admAdClientInput")?.value || "",
          adsenseSlotId: panel.querySelector("#admAdSlotInput")?.value || ""
        },
        ctx.getActorName()
      );
      ctx.showToast(enableFlag ? "Google AdSense returned/enabled!" : "Google AdSense removed!");
    } catch (err) {
      ctx.showToast(err?.message || "Could not update AdSense setting.", true);
      if (rmBtn) rmBtn.disabled = !adsense.enabled;
      if (retBtn) retBtn.disabled = false;
    }
  };
  panel.querySelector("#admAdRemoveBtn")?.addEventListener("click", () => saveAdSenseFromOverview(false));
  panel.querySelector("#admAdReturnBtn")?.addEventListener("click", () => saveAdSenseFromOverview(true));
}

function renderAdminFinanceTab(panel, ctx) {
  const payments = [...ctx.state.allPayments].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const techPayouts = [...ctx.state.allPayouts].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const affPayouts = [...ctx.state.allAffiliatePayouts].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const cfg = ctx.state.platformSettings || {};

  panel.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <h3>Customer Payment Verifications (${payments.filter((p) => p.verificationStatus === "PENDING_VERIFICATION").length} pending)</h3>
        <div style="max-height:360px;overflow-y:auto;">
          ${
            payments.length === 0
              ? `<p class="muted small">No payment records yet.</p>`
              : payments
                  .slice(0, 25)
                  .map(
                    (p) => `
                <div class="card-inset">
                  <div class="row-between">
                    <div>
                      <strong class="mono">${escapeHtml(p.jobCode)}</strong> — ${escapeHtml(formatCentavos(p.amountCentavos))} (${escapeHtml(p.method)})
                      <div class="small muted">${escapeHtml(p.customerName)} • Ref: ${escapeHtml(p.referenceNumber || "N/A")}</div>
                    </div>
                    <span class="pill ${statusPillClass(p.verificationStatus)}">${escapeHtml(p.verificationStatus)}</span>
                  </div>
                  ${
                    p.verificationStatus === "PENDING_VERIFICATION"
                      ? `
                    <div class="row-gap mt-8">
                      <button class="btn btn-emerald btn-sm" data-ver-pay="${escapeHtml(p.id)}" data-ver-ok="1" type="button">Verify</button>
                      <button class="btn btn-danger btn-sm" data-ver-pay="${escapeHtml(p.id)}" data-ver-ok="0" type="button">Reject</button>
                    </div>`
                      : ""
                  }
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>

      <div class="card">
        <h3>Technician Payout Requests (${techPayouts.filter((p) => p.status === "PENDING").length} pending)</h3>
        <div style="max-height:360px;overflow-y:auto;">
          ${
            techPayouts.length === 0
              ? `<p class="muted small">No technician payout requests.</p>`
              : techPayouts
                  .slice(0, 25)
                  .map(
                    (p) => `
                <div class="card-inset">
                  <div class="row-between">
                    <div>
                      <strong>${escapeHtml(p.technicianName)}</strong> — ${escapeHtml(formatCentavos(p.amountCentavos))}
                      <div class="small muted">${escapeHtml(p.method)} • ${escapeHtml(p.accountDetails)}</div>
                    </div>
                    <span class="pill ${statusPillClass(p.status)}">${escapeHtml(p.status)}</span>
                  </div>
                  ${
                    p.status === "PENDING" || p.status === "APPROVED"
                      ? `
                    <div class="row-gap mt-8">
                      <input id="tpRef-${escapeHtml(p.id)}" type="text" style="max-width:150px;" placeholder="Ref #" />
                      ${p.status === "PENDING" ? `<button class="btn btn-outline btn-sm" data-tp-act="APPROVED" data-tp-id="${escapeHtml(p.id)}" type="button">Approve</button>` : ""}
                      <button class="btn btn-emerald btn-sm" data-tp-act="PAID" data-tp-id="${escapeHtml(p.id)}" type="button">Mark Paid</button>
                      <button class="btn btn-danger btn-sm" data-tp-act="REJECTED" data-tp-id="${escapeHtml(p.id)}" type="button">Reject</button>
                    </div>`
                      : ""
                  }
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>
    </div>

    <div class="card mt-12">
      <h3>Affiliate Payout Requests (${affPayouts.filter((p) => p.status === "PENDING").length} pending)</h3>
      ${
        affPayouts.length === 0
          ? `<p class="muted small">No affiliate payout requests.</p>`
          : affPayouts
              .slice(0, 20)
              .map(
                (p) => `
            <div class="card-inset">
              <div class="row-between">
                <div>
                  <strong>${escapeHtml(p.affiliateName)}</strong> (<span class="mono">${escapeHtml(p.affiliateCode)}</span>) — ${escapeHtml(formatCentavos(p.amountCentavos))}
                  <div class="small muted">${escapeHtml(p.method)} • ${escapeHtml(p.accountDetails)}</div>
                </div>
                <span class="pill ${statusPillClass(p.status)}">${escapeHtml(p.status)}</span>
              </div>
              ${
                p.status === "PENDING" || p.status === "APPROVED"
                  ? `
                <div class="row-gap mt-8">
                  <input id="apRef-${escapeHtml(p.id)}" type="text" style="max-width:160px;" placeholder="Ref #" />
                  ${p.status === "PENDING" ? `<button class="btn btn-outline btn-sm" data-ap-act="APPROVED" data-ap-id="${escapeHtml(p.id)}" type="button">Approve</button>` : ""}
                  <button class="btn btn-emerald btn-sm" data-ap-act="PAID" data-ap-id="${escapeHtml(p.id)}" type="button">Mark Paid</button>
                  <button class="btn btn-danger btn-sm" data-ap-act="REJECTED" data-ap-id="${escapeHtml(p.id)}" type="button">Reject</button>
                </div>`
                  : ""
              }
            </div>`
              )
              .join("")
      }
    </div>

    <form id="admSettingsForm" class="card mt-12">
      <h3>Platform Settings &amp; Commission Configuration</h3>
      <div class="form-grid mt-12">
        <label>Platform Commission Rate (%) <input id="asRate" type="number" min="0" max="50" value="${escapeHtml(cfg.commissionRatePercent ?? 20)}" /></label>
        <label>Payment Methods (comma-separated) <input id="asMethods" type="text" value="${escapeHtml((cfg.paymentMethods || ["Cash", "GCash", "Bank Transfer"]).join(", "))}" /></label>
        <label>GCash Merchant Name <input id="asGcashName" type="text" value="${escapeHtml(cfg.gcashMerchantName || "WiFast Network Philippines")}" /></label>
        <label>GCash Merchant Number <input id="asGcashNum" type="text" value="${escapeHtml(cfg.gcashMerchantNumber || "")}" /></label>
        <label>Facebook Page / Messenger Link <input id="asFb" type="url" value="${escapeHtml(cfg.facebookPageUrl || "https://www.facebook.com/WiFastRepairHub")}" /></label>
        <label>App Invite Base URL <input id="asAppUrl" type="url" value="${escapeHtml(cfg.appInviteBaseUrl || APP_INVITE_BASE_URL)}" /></label>
        <label>Product Share Base URL <input id="asProdUrl" type="url" value="${escapeHtml(cfg.productShareBaseUrl || PRODUCT_SHARE_BASE_URL)}" /></label>
        <label>Delivery Base Fee (₱) <input id="asBaseDeliv" type="number" step="0.01" min="0" value="${(Number(cfg.deliveryBaseFeeCentavos ?? 0) / 100).toFixed(2)}" /></label>
        <label>Delivery Per Km Fee (₱) <input id="asKmDeliv" type="number" step="0.01" min="0" value="${(Number(cfg.deliveryPerKmFeeCentavos ?? 1500) / 100).toFixed(2)}" /></label>
        <label>Repair Service Amount (₱) <input id="asLabor" type="number" step="0.01" min="0" value="${(Number(cfg.defaultLaborCentavos ?? 70000) / 100).toFixed(2)}" /></label>
        <label>Installation Service (₱) <input id="asInstallation" type="number" step="0.01" min="0" value="${(Number(cfg.defaultInstallationCentavos ?? 150000) / 100).toFixed(2)}" /></label>
        <label>Affiliate Flat Bonus (₱) <input id="asAffFlat" type="number" step="0.01" min="0" value="${(Number(cfg.affiliateFlatCommissionCentavos ?? 5000) / 100).toFixed(2)}" /></label>
      </div>
      <label class="mt-12" style="flex-direction:row;align-items:center;gap:8px;">
        <input id="asReqQuote" type="checkbox" style="width:auto;" ${cfg.requireCustomerQuotationApproval !== false ? "checked" : ""} />
        Require customer quotation approval before repair begins
      </label>

      ${(() => {
        const beep = normalizeBeepConfig(cfg);
        return `
      <h3 class="mt-16">🔊 Notification Beep Sound Settings (Once Only • No Repeat)</h3>
      <label class="mt-8" style="flex-direction:row;align-items:center;gap:8px;">
        <input id="asBeepEnabled" type="checkbox" style="width:auto;" ${beep.enabled ? "checked" : ""} />
        Enable single audio beep on real-time notifications (plays 1 time only)
      </label>
      <div class="form-grid mt-8">
        <label>
          Beep Sound Preset
          <select id="asBeepPreset">
            ${Object.entries(BEEP_PRESETS)
              .map(([k, v]) => `<option value="${k}" ${beep.preset === k ? "selected" : ""}>${escapeHtml(v.label)}</option>`)
              .join("")}
          </select>
        </label>
        <label>Tone Frequency (220–2400 Hz) <input id="asBeepFreq" type="number" min="220" max="2400" value="${escapeHtml(beep.freqHz)}" /></label>
        <label>Beep Duration (80–1500 ms) <input id="asBeepDur" type="number" min="80" max="1500" value="${escapeHtml(beep.durationMs)}" /></label>
        <label>Sound Repeat <input id="asBeepRepeat" type="number" min="1" max="1" value="1" readonly title="Alerts always sound once only" /></label>
        <label>Volume (10–100%) <input id="asBeepVol" type="number" min="10" max="100" value="${escapeHtml(beep.volume)}" /></label>
      </div>`;
      })()}

      <div class="row-between mt-16">
        <div class="row-gap">
          <button id="asSaveBtn" class="btn btn-primary" type="submit">Save Platform Settings</button>
          <button id="asTestBeepBtn" class="btn btn-outline btn-sm" type="button">🔊 Test Beep Sound</button>
        </div>
        <button id="asResetEarnBtn" class="btn btn-danger" type="button">⚠️ Reset All Earnings &amp; Ledger</button>
      </div>
    </form>
  `;

  panel.querySelectorAll("[data-ver-pay]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const pay = payments.find((p) => p.id === btn.dataset.verPay);
      if (!pay) return;
      btn.disabled = true;
      try {
        await adminVerifyPayment(pay, btn.dataset.verOk === "1", "", ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(btn.dataset.verOk === "1" ? `Verified payment on ${pay.jobCode}!` : `Rejected payment on ${pay.jobCode}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );

  panel.querySelectorAll("[data-tp-act]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const p = techPayouts.find((x) => x.id === btn.dataset.tpId);
      if (!p) return;
      const ref = panel.querySelector(`#tpRef-${p.id}`)?.value || "";
      btn.disabled = true;
      try {
        await adminProcessTechPayout(p, btn.dataset.tpAct, { reference: ref }, ctx.getActorName());
        ctx.showToast(`Tech payout -> ${btn.dataset.tpAct}`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );

  panel.querySelectorAll("[data-ap-act]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const p = affPayouts.find((x) => x.id === btn.dataset.apId);
      if (!p) return;
      const ref = panel.querySelector(`#apRef-${p.id}`)?.value || "";
      btn.disabled = true;
      try {
        await processAffiliatePayout(p, btn.dataset.apAct, { reference: ref }, ctx.getActorName(), "ADMIN");
        ctx.showToast(`Affiliate payout -> ${btn.dataset.apAct}`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );

  panel.querySelector("#asBeepPreset")?.addEventListener("change", (ev) => {
    const presetCfg = BEEP_PRESETS[ev.target.value];
    if (presetCfg && ev.target.value !== "CUSTOM") {
      panel.querySelector("#asBeepFreq").value = String(presetCfg.freqHz);
      panel.querySelector("#asBeepDur").value = String(presetCfg.durationMs);
      panel.querySelector("#asBeepRepeat").value = "1";
    }
  });

  panel.querySelector("#asTestBeepBtn")?.addEventListener("click", () => {
    ctx.testNotificationBeep?.({
      notificationBeepEnabled: panel.querySelector("#asBeepEnabled").checked,
      notificationBeepPreset: panel.querySelector("#asBeepPreset").value,
      notificationBeepFreqHz: Number(panel.querySelector("#asBeepFreq").value),
      notificationBeepDurationMs: Number(panel.querySelector("#asBeepDur").value),
      notificationBeepRepeat: 1,
      notificationBeepVolume: Number(panel.querySelector("#asBeepVol").value)
    });
  });

  panel.querySelector("#admSettingsForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#asSaveBtn");
    btn.disabled = true;
    try {
      await adminSavePlatformSettings(
        {
          commissionRatePercent: Number(panel.querySelector("#asRate").value || 20),
          paymentMethods: panel
            .querySelector("#asMethods")
            .value.split(",")
            .map((s) => s.trim())
            .filter(Boolean),
          requireCustomerQuotationApproval: panel.querySelector("#asReqQuote").checked,
          gcashMerchantName: panel.querySelector("#asGcashName").value,
          gcashMerchantNumber: panel.querySelector("#asGcashNum").value,
          facebookPageUrl: panel.querySelector("#asFb").value,
          appInviteBaseUrl: panel.querySelector("#asAppUrl").value,
          productShareBaseUrl: panel.querySelector("#asProdUrl").value,
          deliveryBaseFeeCentavos: parsePesosToCentavos(panel.querySelector("#asBaseDeliv").value),
          deliveryPerKmFeeCentavos: parsePesosToCentavos(panel.querySelector("#asKmDeliv").value),
          defaultLaborCentavos: parsePesosToCentavos(panel.querySelector("#asLabor").value),
          defaultInstallationCentavos: parsePesosToCentavos(panel.querySelector("#asInstallation").value),
          affiliateFlatCommissionCentavos: parsePesosToCentavos(panel.querySelector("#asAffFlat").value),
          notificationBeepEnabled: panel.querySelector("#asBeepEnabled").checked,
          notificationBeepPreset: panel.querySelector("#asBeepPreset").value,
          notificationBeepFreqHz: Number(panel.querySelector("#asBeepFreq").value || 880),
          notificationBeepDurationMs: Number(panel.querySelector("#asBeepDur").value || 280),
          notificationBeepRepeat: 1,
          notificationBeepVolume: Number(panel.querySelector("#asBeepVol").value || 80)
        },
        ctx.getActorName()
      );
      ctx.showToast("Platform & beep sound settings saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  });

  panel.querySelector("#asResetEarnBtn")?.addEventListener("click", async () => {
    if (!window.confirm("RESET ALL EARNINGS? This permanently deletes commission ledger, payouts, and payment records.")) return;
    const btn = panel.querySelector("#asResetEarnBtn");
    btn.disabled = true;
    try {
      await adminResetEarnings(ctx.getActorName());
      ctx.showToast("All earnings & payment ledger entries reset.");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function renderAdminReportsTab(panel, ctx) {
  const now = Date.now();
  const cutoffMap = {
    TODAY: new Date().setHours(0, 0, 0, 0),
    "7D": now - 7 * 86400000,
    "30D": now - 30 * 86400000,
    ALL: 0
  };
  const cutoff = cutoffMap[admUiState.reportPeriod] || 0;
  const jobs = ctx.state.allJobs.filter((j) => toSortMillis(j.createdAt) >= cutoff);
  const ledger = ctx.state.allLedger.filter((l) => toSortMillis(l.createdAt) >= cutoff);
  const completedCount = jobs.filter((j) => HISTORY_JOB_STATUSES.has(j.status) && j.status !== "CANCELLED").length;
  const gross = ledger.reduce((s, l) => s + Number(l.totalCustomerChargeCentavos || 0), 0);
  const commission = ledger.reduce((s, l) => s + Number(l.commissionCentavos || 0), 0);

  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <h3>Period Financial Summary</h3>
        <div class="chip-row">
          ${[
            { k: "TODAY", lbl: "Today" },
            { k: "7D", lbl: "Last 7 Days" },
            { k: "30D", lbl: "Last 30 Days" },
            { k: "ALL", lbl: "All Time" }
          ]
            .map((p) => `<button type="button" class="chip ${admUiState.reportPeriod === p.k ? "active" : ""}" data-rep-per="${p.k}">${p.lbl}</button>`)
            .join("")}
        </div>
      </div>

      <div class="grid-3 mt-16">
        <div class="stat-card"><div class="stat-label">Repair Jobs Created</div><div class="stat-value">${escapeHtml(jobs.length)}</div></div>
        <div class="stat-card"><div class="stat-label">Completed / Closed</div><div class="stat-value">${escapeHtml(completedCount)}</div></div>
        <div class="stat-card"><div class="stat-label">Gross / Commission</div><div class="stat-value">${escapeHtml(formatCentavos(gross))} / ${escapeHtml(formatCentavos(commission))}</div></div>
      </div>

      <div class="row-gap mt-16">
        <button id="expJobsCsvBtn" class="btn btn-primary btn-sm" type="button">⬇ Export Repair Jobs CSV</button>
        <button id="expLedgerCsvBtn" class="btn btn-emerald btn-sm" type="button">⬇ Export Commission Ledger CSV</button>
      </div>
    </div>
  `;

  panel.querySelectorAll("[data-rep-per]").forEach((btn) =>
    btn.addEventListener("click", () => {
      admUiState.reportPeriod = btn.dataset.repPer;
      renderAdminReportsTab(panel, ctx);
    })
  );

  panel.querySelector("#expJobsCsvBtn")?.addEventListener("click", () => {
    triggerCsvDownload(
      `wifast-jobs-${admUiState.reportPeriod}.csv`,
      ["JobCode", "Category", "DeviceModel", "Customer", "Technician", "CityArea", "Status", "QuotedTotalPesos", "PaymentStatus"],
      jobs.map((j) => [
        j.jobCode,
        j.category,
        j.deviceModel,
        j.customerName,
        j.technicianName || "Unassigned",
        j.cityArea,
        j.status,
        (Number(j.quotedTotalCentavos || 0) / 100).toFixed(2),
        j.paymentStatus || "UNPAID"
      ])
    );
    ctx.showToast("Exported Repair Jobs CSV!");
  });

  panel.querySelector("#expLedgerCsvBtn")?.addEventListener("click", () => {
    triggerCsvDownload(
      `wifast-ledger-${admUiState.reportPeriod}.csv`,
      ["JobCode", "Category", "Technician", "TotalChargePesos", "CommissionPesos", "TechPayablePesos", "SettlementStatus"],
      ledger.map((l) => [
        l.jobCode,
        l.category,
        l.technicianName,
        (Number(l.totalCustomerChargeCentavos || 0) / 100).toFixed(2),
        (Number(l.commissionCentavos || 0) / 100).toFixed(2),
        (Number(l.technicianTotalPayableCentavos || 0) / 100).toFixed(2),
        l.settlementStatus
      ])
    );
    ctx.showToast("Exported Commission Ledger CSV!");
  });
}

function renderAdminDisputesTab(panel, ctx) {
  const disputes = [...ctx.state.allDisputes].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));
  const logs = [...ctx.state.auditLogs].sort((a, b) => toSortMillis(b.createdAt) - toSortMillis(a.createdAt));

  panel.innerHTML = `
    <div class="grid-2">
      <div class="card">
        <h3>Disputes (${disputes.length})</h3>
        ${
          disputes.length === 0
            ? `<p class="muted small">No job disputes logged.</p>`
            : disputes
                .map(
                  (d) => `
              <div class="card-inset">
                <div class="row-between">
                  <strong class="mono">${escapeHtml(d.jobCode)}</strong>
                  <span class="pill ${statusPillClass(d.status)}">${escapeHtml(d.status)}</span>
                </div>
                <p class="small muted mt-8">${escapeHtml(d.reason || d.description || "Flagged by customer")}</p>
                ${
                  !["RESOLVED", "CLOSED"].includes(d.status)
                    ? `
                  <div class="row-gap mt-8">
                    <input id="dispNote-${escapeHtml(d.id)}" type="text" style="flex:1;" placeholder="Resolution summary..." />
                    <button class="btn btn-emerald btn-sm" data-disp-res="${escapeHtml(d.id)}" type="button">Resolve</button>
                  </div>`
                    : `<div class="small muted">Resolution: ${escapeHtml(d.resolutionNotes || "Closed")}</div>`
                }
              </div>`
                )
                .join("")
        }
      </div>

      <div class="card">
        <h3>Security Audit Logs (${logs.length})</h3>
        <div style="max-height:500px;overflow-y:auto;">
          ${
            logs.length === 0
              ? `<p class="muted small">No audit entries yet.</p>`
              : logs
                  .slice(0, 40)
                  .map(
                    (l) => `
                <div class="card-inset">
                  <div class="row-between small">
                    <strong>${escapeHtml(l.action)}</strong>
                    <span class="muted">${escapeHtml(formatDateTime(l.createdAt))}</span>
                  </div>
                  <div class="small muted mt-8">${escapeHtml(l.summary)}</div>
                  <div class="small muted">${escapeHtml(l.actorName)} (${escapeHtml(l.actorRole)})</div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>
    </div>
  `;

  panel.querySelectorAll("[data-disp-res]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const d = disputes.find((x) => x.id === btn.dataset.dispRes);
      if (!d) return;
      const note = panel.querySelector(`#dispNote-${d.id}`)?.value || "Resolved by Admin";
      btn.disabled = true;
      try {
        await adminResolveDispute(d, "RESOLVED", note, ctx.getActorName());
        ctx.showToast(`Dispute ${d.jobCode} resolved!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );
}

function renderAdminManagersTab(panel, ctx) {
  const managers = ctx.state.allManagers || [];
  const coAdmins = ctx.state.allCoAdmins || [];
  const isPrimary = ctx.state.roleAuth.isPrimaryAdmin;
  const opsCount = managers.filter((m) => resolveManagerType(m) === "OPERATIONS").length;
  const partnerMgrCount = managers.filter((m) => resolveManagerType(m) === "PISOWIFI_PARTNER").length;
  const filteredManagers = managers.filter((m) => {
    if (admUiState.managerTypeFilter === "ALL") return true;
    return resolveManagerType(m) === admUiState.managerTypeFilter;
  });

  panel.innerHTML = `
    <div class="grid-2">
      <div>
        <form id="admAddMgrForm" class="card">
          <div class="row-between">
            <h3>Add / Update Manager Account</h3>
            <div class="row-gap">
              <button id="amPresetOpsBtn" class="btn btn-outline btn-sm" type="button">+ Operations Mgr</button>
              <button id="amPresetPartnerBtn" class="btn btn-emerald btn-sm" type="button">+ PisoWiFi Partner Mgr</button>
            </div>
          </div>
          <p class="small muted mt-8">PisoWiFi Partner Managers have an isolated workspace limited exclusively to PisoWiFi Business Partners.</p>
          <div class="form-grid mt-12">
            <label>
              Manager Type *
              <select id="amType">
                <option value="OPERATIONS" ${admUiState.formManagerType === "OPERATIONS" ? "selected" : ""}>Operations Manager (Repairs, Techs &amp; Shop)</option>
                <option value="PISOWIFI_PARTNER" ${admUiState.formManagerType === "PISOWIFI_PARTNER" ? "selected" : ""}>PisoWiFi Partner Manager (Partners Only)</option>
              </select>
            </label>
            <label>Google Email * <input id="amEmail" type="email" placeholder="manager@gmail.com" required /></label>
            <label>Full Name * <input id="amName" type="text" required /></label>
            <label>Phone <input id="amPhone" type="tel" placeholder="0917 123 4567" /></label>
            <label>Status <select id="amStatus"><option value="ACTIVE">ACTIVE</option><option value="PENDING">PENDING</option><option value="SUSPENDED">SUSPENDED</option></select></label>
            <label>Notes / Branch <input id="amNotes" type="text" placeholder="Branch / Partner Territory" /></label>
          </div>
          <button id="amSaveBtn" class="btn btn-primary btn-sm mt-12" type="submit">Save Manager</button>
        </form>

        <div class="card mt-12">
          <div class="row-between">
            <h3>Managers Roster (${filteredManagers.length}/${managers.length})</h3>
            <div class="chip-row">
              <button type="button" class="chip ${admUiState.managerTypeFilter === "ALL" ? "active" : ""}" data-mgr-type-filter="ALL">All (${managers.length})</button>
              <button type="button" class="chip ${admUiState.managerTypeFilter === "OPERATIONS" ? "active" : ""}" data-mgr-type-filter="OPERATIONS">Operations (${opsCount})</button>
              <button type="button" class="chip ${admUiState.managerTypeFilter === "PISOWIFI_PARTNER" ? "active" : ""}" data-mgr-type-filter="PISOWIFI_PARTNER">PisoWiFi Partner (${partnerMgrCount})</button>
            </div>
          </div>
          ${
            filteredManagers.length === 0
              ? `<p class="muted small mt-8">No managers match this filter yet.</p>`
              : filteredManagers
                  .map((m) => {
                    const mType = resolveManagerType(m);
                    const mTypeLabel = MANAGER_TYPE_LABELS[mType] || "Operations Manager";
                    return `
                <div class="card-inset">
                  <div class="row-between">
                    <div>
                      <div class="row-gap">
                        <strong>${escapeHtml(m.displayName || m.email)}</strong>
                        <span class="pill ${mType === "PISOWIFI_PARTNER" ? "pill-emerald" : "pill-info"}">${escapeHtml(mTypeLabel)}</span>
                      </div>
                      <div class="small muted mt-8">${escapeHtml(m.email)} • 📞 ${escapeHtml(m.phone || "No phone")}${m.notes ? ` • ${escapeHtml(m.notes)}` : ""}</div>
                    </div>
                    <span class="pill ${statusPillClass(m.status)}">${escapeHtml(m.status)}</span>
                  </div>
                  <div class="row-gap mt-8">
                    ${m.status !== "ACTIVE" ? `<button class="btn btn-emerald btn-sm" data-mgr-st="ACTIVE" data-mgr-id="${escapeHtml(m.id)}" type="button">Activate / Approve</button>` : ""}
                    ${m.status !== "SUSPENDED" ? `<button class="btn btn-outline btn-sm" data-mgr-st="SUSPENDED" data-mgr-id="${escapeHtml(m.id)}" type="button">Suspend</button>` : ""}
                    <button class="btn btn-outline btn-sm" data-mgr-edit="${escapeHtml(m.id)}" type="button">Edit</button>
                    <button class="btn btn-danger btn-sm" data-mgr-del="${escapeHtml(m.id)}" type="button">Delete</button>
                  </div>
                </div>`;
                  })
                  .join("")
          }
        </div>

        <div class="card mt-12">
          <div class="row-between">
            <h3>🪙 Partner Collector Hiring Requests &amp; Roster (${(ctx.state.partnerCollectors || []).length})</h3>
            <span class="pill ${(ctx.state.partnerCollectors || []).some((c) => c.status === "PENDING") ? "pill-warn" : "pill-emerald"}">${(ctx.state.partnerCollectors || []).filter((c) => c.status === "PENDING").length} Pending Approval</span>
          </div>
          <p class="small muted mt-4">Partner Managers can hire up to 2 collectors (submitted as PENDING). Approve them below to activate their Collector Workspace.</p>
          ${
            (ctx.state.partnerCollectors || []).length === 0
              ? `<p class="muted small mt-8">No partner collectors hired yet.</p>`
              : [...(ctx.state.partnerCollectors || [])]
                  .sort((a, b) => (a.status === "PENDING" ? -1 : 1) - (b.status === "PENDING" ? -1 : 1))
                  .map(
                    (col) => `
                <div class="card-inset mt-8">
                  <div class="row-between">
                    <div>
                      <span class="pill pill-info">Slot ${escapeHtml(col.slotNumber || 1)}</span>
                      <strong>${escapeHtml(col.displayName || col.collectorEmail)}</strong>
                      <div class="small muted mt-4">${escapeHtml(col.collectorEmail)}${col.phone ? ` • 📞 ${escapeHtml(col.phone)}` : ""} • Mgr: ${escapeHtml(col.managerEmail || "—")}</div>
                    </div>
                    <span class="pill ${statusPillClass(col.status)}">${escapeHtml(col.status || "PENDING")}</span>
                  </div>
                  <div class="row-gap mt-8">
                    ${col.status !== "ACTIVE" ? `<button class="btn btn-emerald btn-sm" data-adm-col-st="ACTIVE" data-adm-col-id="${escapeHtml(col.id)}" type="button">Approve</button>` : ""}
                    ${col.status === "PENDING" ? `<button class="btn btn-outline btn-sm" data-adm-col-st="REJECTED" data-adm-col-id="${escapeHtml(col.id)}" type="button">Reject</button>` : ""}
                    ${col.status === "ACTIVE" ? `<button class="btn btn-outline btn-sm" data-adm-col-st="SUSPENDED" data-adm-col-id="${escapeHtml(col.id)}" type="button">Suspend</button>` : ""}
                    <button class="btn btn-danger btn-sm" data-adm-col-del="${escapeHtml(col.id)}" type="button">Delete</button>
                  </div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>

      ${
        isPrimary
          ? `
        <div>
          <form id="admAddCoForm" class="card">
            <h3>Add / Update Co-Admin (Primary Admin Only)</h3>
            <div class="form-grid mt-12">
              <label>Google Email * <input id="acEmail" type="email" placeholder="coadmin@gmail.com" required /></label>
              <label>Full Name * <input id="acName" type="text" required /></label>
            </div>
            <label class="mt-8">Notes <input id="acNotes" type="text" /></label>
            <button id="acSaveBtn" class="btn btn-primary btn-sm mt-12" type="submit">Save Co-Admin</button>
          </form>

          <div class="card mt-12">
            <h3>Co-Admins (${coAdmins.length})</h3>
            ${
              coAdmins.length === 0
                ? `<p class="muted small">No co-admins added yet.</p>`
                : coAdmins
                    .map(
                      (c) => `
                  <div class="card-inset">
                    <div class="row-between">
                      <div>
                        <strong>${escapeHtml(c.displayName || c.email)}</strong>
                        <div class="small muted">${escapeHtml(c.email)}</div>
                      </div>
                      <div class="row-gap">
                        <span class="pill ${statusPillClass(c.status)}">${escapeHtml(c.status)}</span>
                        <button class="btn btn-danger btn-sm" data-co-del="${escapeHtml(c.id)}" type="button">Delete</button>
                      </div>
                    </div>
                  </div>`
                    )
                    .join("")
            }
          </div>
        </div>`
          : `<div class="card"><h3>Co-Admin Management</h3><p class="small muted">Only the Primary Administrator (a27glenn@gmail.com) can add or remove Co-Admins.</p></div>`
      }
    </div>
  `;

  panel.querySelector("#amPresetOpsBtn")?.addEventListener("click", () => {
    admUiState.formManagerType = "OPERATIONS";
    const sel = panel.querySelector("#amType");
    if (sel) sel.value = "OPERATIONS";
    panel.querySelector("#amEmail")?.focus();
  });

  panel.querySelector("#amPresetPartnerBtn")?.addEventListener("click", () => {
    admUiState.formManagerType = "PISOWIFI_PARTNER";
    const sel = panel.querySelector("#amType");
    if (sel) sel.value = "PISOWIFI_PARTNER";
    panel.querySelector("#amEmail")?.focus();
  });

  panel.querySelector("#amType")?.addEventListener("change", (ev) => {
    admUiState.formManagerType = ev.target.value;
  });

  panel.querySelectorAll("[data-mgr-type-filter]").forEach((btn) =>
    btn.addEventListener("click", () => {
      admUiState.managerTypeFilter = btn.dataset.mgrTypeFilter;
      renderAdminManagersTab(panel, ctx);
    })
  );

  panel.querySelectorAll("[data-mgr-edit]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const m = managers.find((x) => x.id === btn.dataset.mgrEdit);
      if (!m) return;
      const mType = resolveManagerType(m);
      admUiState.formManagerType = mType;
      panel.querySelector("#amType").value = mType;
      panel.querySelector("#amEmail").value = m.email || "";
      panel.querySelector("#amName").value = m.displayName || "";
      panel.querySelector("#amPhone").value = m.phone || "";
      panel.querySelector("#amStatus").value = m.status || "ACTIVE";
      panel.querySelector("#amNotes").value = m.notes || "";
      panel.querySelector("#amName")?.focus();
    })
  );

  panel.querySelector("#admAddMgrForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#amSaveBtn");
    btn.disabled = true;
    try {
      const managerType = panel.querySelector("#amType").value || "OPERATIONS";
      await adminSaveManager(
        {
          email: panel.querySelector("#amEmail").value,
          displayName: panel.querySelector("#amName").value,
          phone: panel.querySelector("#amPhone").value,
          status: panel.querySelector("#amStatus").value,
          managerType,
          notes: panel.querySelector("#amNotes").value
        },
        ctx.getActorName()
      );
      ctx.showToast(
        managerType === "PISOWIFI_PARTNER"
          ? "PisoWiFi Partner Manager account saved!"
          : "Operations Manager account saved!"
      );
    } catch (err) {
      ctx.showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  });

  panel.querySelectorAll("[data-mgr-st]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const m = managers.find((x) => x.id === btn.dataset.mgrId);
      if (!m) return;
      btn.disabled = true;
      try {
        await adminSaveManager(
          {
            email: m.email,
            displayName: m.displayName,
            phone: m.phone || "",
            notes: m.notes || "",
            managerType: resolveManagerType(m),
            status: btn.dataset.mgrSt
          },
          ctx.getActorName()
        );
        ctx.showToast(`Manager ${m.displayName} set to ${btn.dataset.mgrSt}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );

  panel.querySelectorAll("[data-mgr-del]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const m = managers.find((x) => x.id === btn.dataset.mgrDel);
      if (!m || !window.confirm(`Remove manager ${m.email}?`)) return;
      try {
        await adminDeleteManager(m, ctx.getActorName());
        ctx.showToast(`Removed manager ${m.email}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
      }
    })
  );

  panel.querySelectorAll("[data-adm-col-st]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const col = (ctx.state.partnerCollectors || []).find((x) => x.id === btn.dataset.admColId);
      if (!col) return;
      btn.disabled = true;
      try {
        await adminApprovePartnerCollector(col, btn.dataset.admColSt, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Collector ${col.displayName || col.collectorEmail} set to ${btn.dataset.admColSt}!`);
      } catch (err) {
        ctx.showToast(err.message, true);
        btn.disabled = false;
      }
    })
  );

  panel.querySelectorAll("[data-adm-col-del]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const col = (ctx.state.partnerCollectors || []).find((x) => x.id === btn.dataset.admColDel);
      if (!col || !window.confirm(`Remove collector ${col.displayName || col.collectorEmail}?`)) return;
      try {
        await deletePartnerCollector(col, ctx.getActorName(), ctx.getActorRole());
        ctx.showToast(`Removed collector ${col.collectorEmail}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
      }
    })
  );

  panel.querySelector("#admAddCoForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#acSaveBtn");
    btn.disabled = true;
    try {
      await adminSaveCoAdmin(
        {
          email: panel.querySelector("#acEmail").value,
          displayName: panel.querySelector("#acName").value,
          notes: panel.querySelector("#acNotes").value
        },
        ctx.getActorName()
      );
      ctx.showToast("Co-Admin saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });

  panel.querySelectorAll("[data-co-del]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const c = coAdmins.find((x) => x.id === btn.dataset.coDel);
      if (!c || !window.confirm(`Remove co-admin ${c.email}?`)) return;
      try {
        await adminDeleteCoAdmin(c, ctx.getActorName());
        ctx.showToast(`Removed Co-Admin ${c.email}.`);
      } catch (err) {
        ctx.showToast(err.message, true);
      }
    })
  );
}

function renderAdminCategoriesTab(panel, ctx) {
  const cats = [...ctx.state.categories].sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));
  const editing = admUiState.editingCatId ? cats.find((c) => c.id === admUiState.editingCatId) : null;

  panel.innerHTML = `
    <div class="grid-2">
      <form id="admCatForm" class="card">
        <div class="row-between">
          <h3>${editing ? `Edit Category: ${escapeHtml(editing.name)}` : "Add Repair / Service Category"}</h3>
          ${editing ? `<button id="catCancelEdit" class="btn btn-outline btn-sm" type="button">Add New</button>` : ""}
        </div>
        <div class="form-grid mt-12">
          <label>Category Name * <input id="catName" type="text" value="${escapeHtml(editing?.name || "")}" required /></label>
          <label>Sort Order <input id="catOrder" type="number" value="${escapeHtml(editing?.sortOrder ?? 10)}" /></label>
        </div>
        <label class="mt-8">Description <input id="catDesc" type="text" value="${escapeHtml(editing?.description || "")}" /></label>
        <button id="catSaveBtn" class="btn btn-primary btn-sm mt-12" type="submit">${editing ? "Update Category" : "Save Category"}</button>
      </form>

      <div class="card">
        <h3>Configured Categories (${cats.length} custom / ${REPAIR_CATEGORIES.length} defaults)</h3>
        ${
          cats.length === 0
            ? `<p class="muted small">Default categories (${escapeHtml(REPAIR_CATEGORIES.join(", "))}) are active until custom categories are added.</p>`
            : cats
                .map(
                  (c) => `
              <div class="card-inset">
                <div class="row-between">
                  <div>
                    <strong>${escapeHtml(c.name)}</strong>
                    <div class="small muted">${escapeHtml(c.description || "")}</div>
                  </div>
                  <div class="row-gap">
                    <button class="btn btn-outline btn-sm" data-cat-edit="${escapeHtml(c.id)}" type="button">Edit</button>
                    <button class="btn btn-danger btn-sm" data-cat-del="${escapeHtml(c.id)}" type="button">Delete</button>
                  </div>
                </div>
              </div>`
                )
                .join("")
        }
      </div>
    </div>
  `;

  panel.querySelector("#catCancelEdit")?.addEventListener("click", () => {
    admUiState.editingCatId = null;
    renderAdminCategoriesTab(panel, ctx);
  });
  panel.querySelectorAll("[data-cat-edit]").forEach((btn) =>
    btn.addEventListener("click", () => {
      admUiState.editingCatId = btn.dataset.catEdit;
      renderAdminCategoriesTab(panel, ctx);
    })
  );
  panel.querySelectorAll("[data-cat-del]").forEach((btn) =>
    btn.addEventListener("click", async () => {
      const c = cats.find((x) => x.id === btn.dataset.catDel);
      if (!c || !window.confirm(`Delete category '${c.name}'?`)) return;
      try {
        await adminDeleteRepairCategory(c, ctx.getActorName());
        ctx.showToast(`Deleted '${c.name}'.`);
      } catch (err) {
        ctx.showToast(err.message, true);
      }
    })
  );
  panel.querySelector("#admCatForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#catSaveBtn");
    btn.disabled = true;
    try {
      await adminSaveRepairCategory(
        admUiState.editingCatId,
        {
          name: panel.querySelector("#catName").value,
          sortOrder: Number(panel.querySelector("#catOrder").value || 10),
          description: panel.querySelector("#catDesc").value
        },
        ctx.getActorName()
      );
      admUiState.editingCatId = null;
      ctx.showToast("Category saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function renderAdminHistoryTab(panel, ctx) {
  const histJobs = ctx.state.allJobs
    .filter((j) => HISTORY_JOB_STATUSES.has(j.status))
    .sort((a, b) => toSortMillis(b.updatedAt || b.createdAt) - toSortMillis(a.updatedAt || a.createdAt));
  const delivOrders = ctx.state.allOrders
    .filter((o) => ["DELIVERED", "CANCELLED"].includes(o.status))
    .sort((a, b) => toSortMillis(b.updatedAt || b.createdAt) - toSortMillis(a.updatedAt || a.createdAt));

  panel.innerHTML = `
    <div class="card">
      <div class="row-between">
        <div>
          <h3>Completed &amp; Archived History (${histJobs.length} repairs • ${delivOrders.length} orders)</h3>
          <div class="small muted">Completed repair jobs disappear from the Technician workspace and transfer here automatically.</div>
        </div>
        <button id="admResetHistBtn" class="btn btn-danger btn-sm" type="button">⚠️ Reset Completed Job History</button>
      </div>
    </div>

    <div class="grid-2 mt-12">
      <div class="card">
        <h3>Repair History (${histJobs.length})</h3>
        ${
          histJobs.length === 0
            ? `<p class="muted small">No historical repair jobs.</p>`
            : histJobs
                .slice(0, 40)
                .map(
                  (j) => `
              <div class="card-inset">
                <div class="row-between">
                  <strong class="mono">${escapeHtml(j.jobCode)}</strong>
                  <span class="pill ${statusPillClass(j.status)}">${escapeHtml(JOB_STATUS_LABELS[j.status] || j.status)}</span>
                </div>
                <div class="small mt-8">${escapeHtml(j.category)} — ${escapeHtml(j.deviceModel)}</div>
                <div class="small muted">👤 ${escapeHtml(j.customerName)} • 👷 ${escapeHtml(j.technicianName || "N/A")} • ${escapeHtml(formatCentavos(j.quotedTotalCentavos))}</div>
                <button class="btn btn-outline btn-sm mt-8" data-hist-open="${escapeHtml(j.id)}" type="button">Open Details</button>
              </div>`
                )
                .join("")
        }
      </div>

      <div class="card">
        <h3>Delivered / Closed Orders (${delivOrders.length})</h3>
        ${
          delivOrders.length === 0
            ? `<p class="muted small">No completed product deliveries yet.</p>`
            : delivOrders
                .slice(0, 40)
                .map(
                  (o) => `
              <div class="card-inset">
                <div class="row-between">
                  <strong class="mono">${escapeHtml(o.orderCode)}</strong>
                  <span class="pill ${statusPillClass(o.status)}">${escapeHtml(ORDER_STATUS_LABELS[o.status] || o.status)}</span>
                </div>
                <div class="small mt-8">${escapeHtml(o.productName)} × ${escapeHtml(o.quantity)} (${escapeHtml(formatCentavos(o.totalCentavos))})</div>
                <div class="small muted">👤 ${escapeHtml(o.customerName)} • Courier: ${escapeHtml(o.assignedTechnicianName || "N/A")}</div>
              </div>`
                )
                .join("")
        }
      </div>
    </div>
  `;

  panel.querySelectorAll("[data-hist-open]").forEach((btn) =>
    btn.addEventListener("click", () => ctx.openJobModal(btn.dataset.histOpen))
  );
  panel.querySelector("#admResetHistBtn")?.addEventListener("click", async () => {
    if (!window.confirm("Reset all COMPLETED / CLOSED / CANCELLED repair job history? Active jobs remain untouched.")) return;
    const btn = panel.querySelector("#admResetHistBtn");
    btn.disabled = true;
    try {
      await adminResetHistory(ctx.getActorName());
      ctx.showToast("Repair history cleared.");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

function renderAdminRepairsTab(panel, ctx) {
  renderRepairDispatchTab(panel, ctx);
  const sorted = [...ctx.state.allJobs].sort((a, b) => toSortMillis(b.updatedAt || b.createdAt) - toSortMillis(a.updatedAt || a.createdAt));
  const overrideBlock = document.createElement("form");
  overrideBlock.className = "card mt-12";
  overrideBlock.innerHTML = `
    <h3>Admin Status Override</h3>
    <div class="form-grid mt-8">
      <label>
        Job Order
        <select id="admOvJob">
          ${sorted.slice(0, 60).map((j) => `<option value="${escapeHtml(j.id)}">${escapeHtml(j.jobCode)} — ${escapeHtml(j.status)}</option>`).join("")}
        </select>
      </label>
      <label>
        New Status
        <select id="admOvStatus">
          ${Object.keys(JOB_STATUS_LABELS).map((st) => `<option value="${st}">${escapeHtml(JOB_STATUS_LABELS[st])}</option>`).join("")}
        </select>
      </label>
      <label>
        Override Reason / Notes
        <input id="admOvNote" type="text" placeholder="Admin override note..." />
      </label>
    </div>
    <button id="admOvBtn" class="btn btn-primary btn-sm mt-12" type="submit">Apply Status Override</button>
  `;
  overrideBlock.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const job = sorted.find((j) => j.id === overrideBlock.querySelector("#admOvJob").value);
    if (!job) return;
    const btn = overrideBlock.querySelector("#admOvBtn");
    btn.disabled = true;
    try {
      await adminOverrideJobStatus(
        job,
        overrideBlock.querySelector("#admOvStatus").value,
        overrideBlock.querySelector("#admOvNote").value,
        ctx.getActorName()
      );
      ctx.showToast(`Overrode ${job.jobCode} status.`);
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
  panel.appendChild(overrideBlock);
}

function renderAdminPartnerSegregationTab(panel, ctx) {
  const partners = ctx.state.pisoWifiPartners || [];
  const partnerDepts = ctx.state.partnerDepartments || [];
  const branches = ctx.state.branches || [];
  const partnerManagers = (ctx.state.allManagers || []).filter(
    (m) => m.status === "ACTIVE" && resolveManagerType(m) === "PISOWIFI_PARTNER"
  );
  const editingDept = admUiState.segEditingDeptId
    ? partnerDepts.find((d) => d.id === admUiState.segEditingDeptId)
    : null;

  const filteredPartners = partners.filter((p) => {
    const mgr = String(p.assignedManagerEmail || "").trim().toLowerCase();
    if (admUiState.segFilterManager === "UNASSIGNED") return !mgr;
    if (admUiState.segFilterManager !== "ALL") return mgr === admUiState.segFilterManager;
    return true;
  });
  const segTarget =
    partners.find((p) => p.id === admUiState.segSelectedPartnerId) ||
    filteredPartners[0] ||
    partners[0] ||
    null;

  panel.innerHTML = `
    <div class="grid-2">
      <form id="admPartnerDeptForm" class="card">
        <div class="row-between">
          <h3>🏢 ${editingDept ? `Edit Partner Dept (${escapeHtml(editingDept.name)})` : "Create Partner Dept & Area Coverage"}</h3>
          ${editingDept ? `<button id="admPtDeptCancel" type="button" class="btn btn-outline btn-sm">New</button>` : ""}
        </div>
        <p class="small muted mt-4">Only Admin / Co-Admin can create Partner Departments and link area coverage / branches. PisoWiFi Partners in these areas belong to the assigned Partner Manager.</p>
        <div class="form-grid mt-8">
          <label>Department Name * <input id="admPtDeptName" type="text" value="${escapeHtml(editingDept?.name || "")}" placeholder="Lapu-Lapu PisoWiFi Hub" required /></label>
          <label>Linked Branch
            <select id="admPtDeptBranch">
              <option value="">— No Branch Link —</option>
              ${branches.map((b) => `<option value="${escapeHtml(b.id)}" ${editingDept?.branchId === b.id ? "selected" : ""}>${escapeHtml(b.name)} (${escapeHtml(b.cityArea)})</option>`).join("")}
            </select>
          </label>
          <label>Coverage Areas (comma-separated) <input id="admPtDeptAreas" type="text" value="${escapeHtml((editingDept?.coverageAreas || []).join(", "))}" placeholder="Lapu-Lapu City, Mactan, Cordova" /></label>
          <label>Description <input id="admPtDeptDesc" type="text" value="${escapeHtml(editingDept?.description || "")}" placeholder="Assigned area partners & coin collection" /></label>
        </div>
        <div class="mt-8">
          <div class="small" style="font-weight:600;margin-bottom:6px;">Assigned Partner Managers (${admUiState.segDeptMgrs.size})</div>
          <div class="chip-row">
            ${
              partnerManagers.length === 0
                ? `<span class="small muted">No active PisoWiFi Partner Managers yet.</span>`
                : partnerManagers
                    .map((m) => {
                      const em = String(m.email || "").toLowerCase();
                      return `<button type="button" class="chip ${admUiState.segDeptMgrs.has(em) ? "active" : ""}" data-adm-pdept-mgr="${escapeHtml(em)}">${escapeHtml(m.displayName || em)}</button>`;
                    })
                    .join("")
            }
          </div>
        </div>
        <button id="admPtDeptSaveBtn" class="btn btn-primary btn-sm mt-12" type="submit">${editingDept ? "Update Partner Department" : "Save Partner Department"}</button>

        <div class="mt-12">
          ${
            partnerDepts.length === 0
              ? `<p class="small muted">No partner departments yet.</p>`
              : partnerDepts
                  .map(
                    (d) => `
                <div class="card-inset mt-8">
                  <div class="row-between">
                    <strong>${escapeHtml(d.name)}</strong>
                    <button type="button" class="btn btn-outline btn-sm" data-adm-pdept-edit="${escapeHtml(d.id)}">Edit</button>
                  </div>
                  <div class="small muted mt-4">Areas: ${escapeHtml((d.coverageAreas || []).join(", ") || "All")} ${d.branchName ? `• 📍 ${escapeHtml(d.branchName)}` : ""}</div>
                  <div class="small muted">Managers: ${escapeHtml((d.managerEmails || []).join(", ") || "None")}</div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </form>

      <div class="card">
        <div class="row-between">
          <h3>📡 Segregate PisoWiFi Partners (${partners.length})</h3>
          <select id="admSegFilterSelect" style="max-width:220px;">
            <option value="ALL" ${admUiState.segFilterManager === "ALL" ? "selected" : ""}>All Partners (${partners.length})</option>
            <option value="UNASSIGNED" ${admUiState.segFilterManager === "UNASSIGNED" ? "selected" : ""}>Unassigned (${partners.filter((p) => !p.assignedManagerEmail).length})</option>
            ${partnerManagers
              .map((m) => {
                const em = String(m.email || "").toLowerCase();
                return `<option value="${escapeHtml(em)}" ${admUiState.segFilterManager === em ? "selected" : ""}>${escapeHtml(m.displayName || em)}</option>`;
              })
              .join("")}
          </select>
        </div>

        ${
          segTarget
            ? `
          <form id="admSegPartnerForm" class="card-inset mt-12">
            <div class="row-between">
              <strong>Segregate Partner: <span class="mono">${escapeHtml(segTarget.partnerCode)}</span> (${escapeHtml(segTarget.customerName || segTarget.ownerName || "Partner")})</strong>
              <span class="pill pill-info">${escapeHtml(segTarget.status || "ACTIVE")}</span>
            </div>
            <div class="form-grid mt-8">
              <label>Partner Manager
                <select id="admSegMgrEmail">
                  <option value="">— Unassigned —</option>
                  ${partnerManagers
                    .map((m) => {
                      const em = String(m.email || "").toLowerCase();
                      const sel = String(segTarget.assignedManagerEmail || "").toLowerCase() === em ? "selected" : "";
                      return `<option value="${escapeHtml(em)}" ${sel}>${escapeHtml(m.displayName || em)} (${escapeHtml(em)})</option>`;
                    })
                    .join("")}
                </select>
              </label>
              <label>Branch / Area Coverage
                <select id="admSegBranchId">
                  <option value="">— None —</option>
                  ${branches
                    .map((b) => `<option value="${escapeHtml(b.id)}" ${segTarget.branchId === b.id ? "selected" : ""}>${escapeHtml(b.name)} (${escapeHtml(b.cityArea)})</option>`)
                    .join("")}
                </select>
              </label>
              <label>Partner Department
                <select id="admSegDeptId">
                  <option value="">— None —</option>
                  ${partnerDepts
                    .map((d) => `<option value="${escapeHtml(d.id)}" ${segTarget.departmentId === d.id ? "selected" : ""}>${escapeHtml(d.name)}</option>`)
                    .join("")}
                </select>
              </label>
              <label>City / Area <input id="admSegCityArea" type="text" value="${escapeHtml(segTarget.cityArea || "")}" /></label>
            </div>
            <button id="admSegSaveBtn" class="btn btn-emerald btn-sm mt-8" type="submit">Save Segregation Assignment</button>
          </form>`
            : ""
        }

        <div class="mt-12" style="max-height:420px;overflow-y:auto;">
          ${
            filteredPartners.length === 0
              ? `<p class="small muted">No PisoWiFi partners match this filter.</p>`
              : filteredPartners
                  .map(
                    (p) => `
                <div class="card-inset mt-8">
                  <div class="row-between">
                    <div>
                      <strong class="mono">${escapeHtml(p.partnerCode)}</strong> — <strong>${escapeHtml(p.customerName || p.ownerName || "Partner")}</strong>
                      <div class="small muted mt-4">Area: ${escapeHtml(p.cityArea || "Unspecified")}${p.branchName ? ` • 📍 ${escapeHtml(p.branchName)}` : ""}</div>
                      <div class="small ${p.assignedManagerEmail ? "" : "muted"}">Partner Manager: <strong>${escapeHtml(p.assignedManagerName || p.assignedManagerEmail || "Unassigned")}</strong></div>
                    </div>
                    <button type="button" class="btn btn-outline btn-sm" data-adm-seg-pick="${escapeHtml(p.id)}">Segregate</button>
                  </div>
                </div>`
                  )
                  .join("")
          }
        </div>
      </div>
    </div>
  `;

  panel.querySelectorAll("[data-adm-pdept-mgr]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const em = String(btn.dataset.admPdeptMgr || "").toLowerCase();
      if (!em) return;
      if (admUiState.segDeptMgrs.has(em)) admUiState.segDeptMgrs.delete(em);
      else admUiState.segDeptMgrs.add(em);
      btn.classList.toggle("active", admUiState.segDeptMgrs.has(em));
    })
  );
  panel.querySelector("#admPtDeptCancel")?.addEventListener("click", () => {
    admUiState.segEditingDeptId = null;
    admUiState.segDeptMgrs = new Set();
    renderAdminPartnerSegregationTab(panel, ctx);
  });
  panel.querySelectorAll("[data-adm-pdept-edit]").forEach((btn) =>
    btn.addEventListener("click", () => {
      const d = partnerDepts.find((x) => x.id === btn.dataset.admPdeptEdit);
      if (!d) return;
      admUiState.segEditingDeptId = d.id;
      admUiState.segDeptMgrs = new Set((d.managerEmails || []).map((e) => String(e).toLowerCase()));
      renderAdminPartnerSegregationTab(panel, ctx);
    })
  );
  panel.querySelector("#admPartnerDeptForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const btn = panel.querySelector("#admPtDeptSaveBtn");
    btn.disabled = true;
    try {
      const brId = panel.querySelector("#admPtDeptBranch")?.value || "";
      const br = branches.find((b) => b.id === brId);
      const areas = String(panel.querySelector("#admPtDeptAreas")?.value || "")
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean);
      await savePartnerDepartment(
        admUiState.segEditingDeptId,
        {
          name: panel.querySelector("#admPtDeptName").value,
          description: panel.querySelector("#admPtDeptDesc").value,
          managerEmails: Array.from(admUiState.segDeptMgrs),
          coverageAreas: areas,
          branchId: brId,
          branchName: br?.name || ""
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      admUiState.segEditingDeptId = null;
      admUiState.segDeptMgrs = new Set();
      ctx.showToast("Partner department & area coverage saved!");
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
  panel.querySelector("#admSegFilterSelect")?.addEventListener("change", (ev) => {
    admUiState.segFilterManager = ev.target.value;
    renderAdminPartnerSegregationTab(panel, ctx);
  });
  panel.querySelectorAll("[data-adm-seg-pick]").forEach((btn) =>
    btn.addEventListener("click", () => {
      admUiState.segSelectedPartnerId = btn.dataset.admSegPick;
      renderAdminPartnerSegregationTab(panel, ctx);
    })
  );
  panel.querySelector("#admSegPartnerForm")?.addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!segTarget) return;
    const btn = panel.querySelector("#admSegSaveBtn");
    btn.disabled = true;
    try {
      const mgrEmail = panel.querySelector("#admSegMgrEmail").value;
      const mgrObj = partnerManagers.find((m) => String(m.email || "").toLowerCase() === mgrEmail.toLowerCase());
      const brId = panel.querySelector("#admSegBranchId").value;
      const brObj = branches.find((b) => b.id === brId);
      await adminSegregatePisoWifiPartner(
        segTarget,
        {
          assignedManagerEmail: mgrEmail,
          assignedManagerName: mgrObj?.displayName || (mgrEmail ? mgrEmail.split("@")[0] : ""),
          assignedManagerUid: mgrObj?.uid || "",
          branchId: brId,
          branchName: brObj?.name || "",
          departmentId: panel.querySelector("#admSegDeptId").value,
          cityArea: panel.querySelector("#admSegCityArea").value
        },
        ctx.getActorName(),
        ctx.getActorRole()
      );
      ctx.showToast(`Segregated partner ${segTarget.partnerCode}!`);
    } catch (err) {
      ctx.showToast(err.message, true);
      btn.disabled = false;
    }
  });
}

export function renderAdminTab(panel, tabId, ctx) {
  switch (tabId) {
    case "adm-overview":
      renderAdminOverviewTab(panel, ctx);
      break;
    case "adm-techs":
      renderTechManagementTab(panel, ctx);
      break;
    case "adm-repairs":
      renderAdminRepairsTab(panel, ctx);
      break;
    case "adm-finance":
      renderAdminFinanceTab(panel, ctx);
      break;
    case "adm-reports":
      renderAdminReportsTab(panel, ctx);
      break;
    case "adm-disputes":
      renderAdminDisputesTab(panel, ctx);
      break;
    case "adm-managers":
      renderAdminManagersTab(panel, ctx);
      break;
    case "adm-categories":
      renderAdminCategoriesTab(panel, ctx);
      break;
    case "adm-depts":
      renderDepartmentsTab(panel, ctx);
      break;
    case "adm-branches":
      renderBranchesTab(panel, ctx);
      break;
    case "adm-partners":
      renderAdminPartnerSegregationTab(panel, ctx);
      break;
    case "adm-shop":
      renderShopManagementTab(panel, ctx);
      break;
    case "adm-history":
      renderAdminHistoryTab(panel, ctx);
      break;
    case "adm-alerts":
      renderStaffAlertsTab(panel, ctx);
      break;
    default:
      renderAdminOverviewTab(panel, ctx);
  }
}
