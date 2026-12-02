import {
  REPAIR_PIPELINE_STEPS,
  badgeLabel,
  computePartnerTier,
  computeWarrantyStatus,
  formatCentavos,
  JOB_STATUS_LABELS,
  resolveRepair5StepIndex,
  resolveRepairStage,
  tierForPoints
} from "./shared-logic.mjs";

export const HISTORY_JOB_STATUSES = new Set([
  "COMPLETED",
  "CUSTOMER_CONFIRMED",
  "CLOSED",
  "CANCELLED"
]);

export function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function formatDateTime(ts) {
  if (!ts) return "Just now";
  let date = null;
  if (typeof ts.toDate === "function") {
    date = ts.toDate();
  } else if (typeof ts.seconds === "number") {
    date = new Date(ts.seconds * 1000);
  } else if (typeof ts === "number") {
    date = new Date(ts);
  }
  if (!date || Number.isNaN(date.getTime())) return "Just now";
  return date.toLocaleString("en-PH", {
    month: "short",
    day: "numeric",
    year: "numeric",
    hour: "numeric",
    minute: "2-digit"
  });
}

export function toSortMillis(ts) {
  if (!ts) return 0;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts.seconds === "number") return ts.seconds * 1000;
  if (typeof ts === "number") return ts;
  return 0;
}

export function statusPillClass(status) {
  if (
    ["COMPLETED", "CUSTOMER_CONFIRMED", "APPROVED", "DELIVERED", "PAID", "ACTIVE", "VERIFIED", "RESOLVED", "CLOSED"].includes(
      status
    )
  ) {
    return "pill-success";
  }
  if (["CANCELLED", "DISPUTED", "REJECTED", "SUSPENDED"].includes(status)) {
    return "pill-danger";
  }
  if (["PENDING", "PENDING_VERIFICATION", "AWAITING_APPROVAL", "QUOTATION_SUBMITTED", "AWAITING_PARTS", "PARTIAL"].includes(status)) {
    return "pill-warning";
  }
  return "pill-info";
}

export function renderRepairProgressBadgeSystem(job = {}) {
  const stage = resolveRepairStage(job);
  const steps = [
    { key: "PENDING", label: "Pending", stageClass: "stage-pending" },
    { key: "ONGOING", label: "Ongoing", stageClass: "stage-ongoing" },
    { key: "COMPLETED", label: "Completed", stageClass: "stage-completed" }
  ];
  const rawLabel = JOB_STATUS_LABELS[job?.status] || job?.status || "Pending";

  return `
    <div class="repair-badge-system" data-repair-stage="${escapeHtml(stage.stageKey)}">
      <div class="repair-badge-head">
        <span class="repair-stage-badge ${escapeHtml(stage.badgeClass)}">${escapeHtml(stage.label)}</span>
        <span class="muted small">${escapeHtml(rawLabel)}</span>
      </div>
      ${
        stage.stageKey === "CANCELLED"
          ? ""
          : `<div class="repair-pipeline">
              ${steps
                .map((s, idx) => {
                  let cls = "";
                  if (stage.stageKey === "COMPLETED") {
                    cls = idx === 2 ? `current ${s.stageClass}` : "done";
                  } else if (idx < stage.stepIndex) {
                    cls = "done";
                  } else if (idx === stage.stepIndex) {
                    cls = `current ${s.stageClass}`;
                  }
                  return `<span class="pipeline-pill ${cls}">${idx < stage.stepIndex || stage.stageKey === "COMPLETED" ? "✓ " : ""}${escapeHtml(s.label)}</span>`;
                })
                .join("")}
            </div>`
      }
    </div>
  `;
}

export function computeRevenueBuckets(jobs = [], orders = [], period = "WEEKLY") {
  const now = new Date();
  const buckets = [];
  const dayMs = 24 * 60 * 60 * 1000;

  if (period === "DAILY") {
    for (let h = 0; h < 24; h += 4) {
      const start = new Date(now.getFullYear(), now.getMonth(), now.getDate(), h, 0, 0).getTime();
      const end = start + 4 * 60 * 60 * 1000;
      buckets.push({
        label: `${String(h).padStart(2, "0")}:00`,
        start,
        end,
        repairCentavos: 0,
        orderCentavos: 0
      });
    }
  } else if (period === "MONTHLY") {
    for (let w = 3; w >= 0; w--) {
      const end = now.getTime() - w * 7 * dayMs;
      const start = end - 7 * dayMs;
      buckets.push({
        label: w === 0 ? "This Wk" : `${w}w ago`,
        start,
        end,
        repairCentavos: 0,
        orderCentavos: 0
      });
    }
  } else {
    // WEEKLY: last 7 days
    for (let d = 6; d >= 0; d--) {
      const dt = new Date(now.getFullYear(), now.getMonth(), now.getDate() - d);
      const start = dt.getTime();
      const end = start + dayMs;
      buckets.push({
        label: dt.toLocaleDateString("en-PH", { weekday: "short" }),
        start,
        end,
        repairCentavos: 0,
        orderCentavos: 0
      });
    }
  }

  for (const job of jobs) {
    if (!["COMPLETED", "CUSTOMER_CONFIRMED", "CLOSED"].includes(job.status)) continue;
    const ms = toSortMillis(job.updatedAt || job.createdAt);
    const amt = Math.max(0, Number(job.quotedTotalCentavos || 0));
    const bucket = buckets.find((b) => ms >= b.start && ms < b.end);
    if (bucket) bucket.repairCentavos += amt;
  }

  for (const order of orders) {
    if (order.status !== "DELIVERED") continue;
    const ms = toSortMillis(order.deliveredAt || order.updatedAt || order.createdAt);
    const amt = Math.max(0, Number(order.totalCentavos || 0));
    const bucket = buckets.find((b) => ms >= b.start && ms < b.end);
    if (bucket) bucket.orderCentavos += amt;
  }

  return buckets;
}

export function renderRevenueSvgChart(buckets) {
  const maxVal = Math.max(
    10000,
    ...buckets.map((b) => b.repairCentavos + b.orderCentavos)
  );
  const w = 680;
  const h = 210;
  const padL = 62;
  const padR = 16;
  const padT = 18;
  const padB = 34;
  const plotW = w - padL - padR;
  const plotH = h - padT - padB;
  const colW = plotW / Math.max(1, buckets.length);
  const barW = Math.min(34, colW * 0.42);

  const gridLines = [0, 0.25, 0.5, 0.75, 1].map((frac) => {
    const y = padT + plotH * (1 - frac);
    const val = Math.round(maxVal * frac);
    return `
      <line x1="${padL}" y1="${y.toFixed(1)}" x2="${w - padR}" y2="${y.toFixed(1)}" stroke="rgba(148,163,184,0.18)" stroke-dasharray="3 3" />
      <text x="${padL - 8}" y="${(y + 4).toFixed(1)}" text-anchor="end" fill="#94A3B8" font-size="10">₱${Math.round(val / 100).toLocaleString("en-PH")}</text>
    `;
  });

  const bars = buckets.map((b, idx) => {
    const cx = padL + idx * colW + colW / 2;
    const repH = (b.repairCentavos / maxVal) * plotH;
    const ordH = (b.orderCentavos / maxVal) * plotH;
    const repY = padT + plotH - repH;
    const ordY = padT + plotH - ordH;
    const totalTxt = formatCentavos(b.repairCentavos + b.orderCentavos);
    return `
      <g>
        <title>${escapeHtml(b.label)}: Repairs ${escapeHtml(formatCentavos(b.repairCentavos))} + Deliveries ${escapeHtml(formatCentavos(b.orderCentavos))} = ${escapeHtml(totalTxt)}</title>
        <rect x="${(cx - barW - 2).toFixed(1)}" y="${repY.toFixed(1)}" width="${barW.toFixed(1)}" height="${Math.max(2, repH).toFixed(1)}" rx="4" fill="#3B82F6" />
        <rect x="${(cx + 2).toFixed(1)}" y="${ordY.toFixed(1)}" width="${barW.toFixed(1)}" height="${Math.max(2, ordH).toFixed(1)}" rx="4" fill="#10B981" />
        <text x="${cx.toFixed(1)}" y="${h - 10}" text-anchor="middle" fill="#CBD5E1" font-size="11">${escapeHtml(b.label)}</text>
      </g>
    `;
  });

  return `
    <div style="overflow-x:auto;">
      <svg viewBox="0 0 ${w} ${h}" style="width:100%;max-height:240px;display:block;">
        ${gridLines.join("")}
        ${bars.join("")}
      </svg>
      <div class="row-gap small muted mt-8">
        <span style="display:inline-flex;align-items:center;gap:6px;"><span style="width:10px;height:10px;background:#3B82F6;border-radius:3px;display:inline-block;"></span>Repairs Revenue</span>
        <span style="display:inline-flex;align-items:center;gap:6px;"><span style="width:10px;height:10px;background:#10B981;border-radius:3px;display:inline-block;"></span>Product Deliveries Revenue</span>
      </div>
    </div>
  `;
}

export function triggerCsvDownload(filename, headers, rows) {
  const esc = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
  const lines = [headers.map(esc).join(","), ...rows.map((r) => r.map(esc).join(","))];
  const blob = new Blob([lines.join("\r\n")], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function renderTechnicianRewardsCard(tech = {}) {
  const pts = Math.max(0, Math.trunc(Number(tech?.rewardPoints) || 0));
  const tier = String(tech?.rewardTier || tierForPoints(pts)).toUpperCase();
  const tierSlug = tier.toLowerCase();
  const badges = Array.isArray(tech?.rewardBadges) ? tech.rewardBadges : [];
  const nextThreshold = pts < 100 ? 100 : pts < 250 ? 250 : pts < 500 ? 500 : null;
  const pct = nextThreshold ? Math.min(100, Math.round((pts / nextThreshold) * 100)) : 100;

  return `
    <div class="card-inset mt-8" data-tech-rewards="1">
      <div class="row-between">
        <div>
          <strong>🏆 Performance Rewards</strong>
          <div class="small muted">${pts} pts • ${nextThreshold ? `${nextThreshold - pts} pts to next tier` : "Top Platinum Tier!"}</div>
        </div>
        <span class="reward-tier-pill reward-tier-pill--${escapeHtml(tierSlug)}">${escapeHtml(tier)} TIER</span>
      </div>
      <div class="reward-progress-track mt-8">
        <div class="reward-progress-fill" style="width:${pct}%"></div>
      </div>
      ${
        badges.length > 0
          ? `<div class="chip-row mt-8">${badges
              .map((b) => `<span class="pill pill-info">${escapeHtml(badgeLabel(b))}</span>`)
              .join("")}</div>`
          : `<div class="small muted mt-8">Earn +50 pts per completed repair, +30 pts per delivery, +25 pts per 5★ review.</div>`
      }
    </div>
  `;
}

export function renderAvatarBadge(person = {}, sizePx = 40) {
  const src = String(person?.photoBase64 || person?.avatarUrl || person?.photoURL || "").trim();
  const name = String(person?.displayName || person?.customerName || person?.email || "WF").trim();
  const initials = name
    .split(/\s+/)
    .slice(0, 2)
    .map((w) => w[0] || "")
    .join("")
    .toUpperCase() || "WF";
  const dim = `${Math.max(24, Math.trunc(sizePx))}px`;
  if (src && (src.startsWith("data:image/") || src.startsWith("https://") || src.startsWith("http://"))) {
    return `<img src="${escapeHtml(src)}" alt="${escapeHtml(name)}" class="avatar-circle" style="width:${dim};height:${dim};" />`;
  }
  return `<span class="avatar-circle avatar-initials" style="width:${dim};height:${dim};">${escapeHtml(initials)}</span>`;
}

export function renderRepair5StepProgressBar(job = {}, stageSurveys = []) {
  const stepIdx = resolveRepair5StepIndex(job, stageSurveys);
  if (stepIdx < 0) {
    return `<div class="pipeline-5step pipeline-5step--cancelled"><span class="pill pill-red">Cancelled</span></div>`;
  }
  return `
    <div class="pipeline-5step" role="region" aria-label="5-step repair progress">
      ${REPAIR_PIPELINE_STEPS.map((label, i) => {
        const stateCls = i < stepIdx ? "done" : i === stepIdx ? "current" : "upcoming";
        return `
          <div class="pipeline-step pipeline-step--${stateCls}">
            <div class="pipeline-dot">${i < stepIdx ? "✓" : i + 1}</div>
            <div class="pipeline-label">${escapeHtml(label)}</div>
          </div>
        `;
      }).join("")}
    </div>
  `;
}

export function renderWarrantyTermsBadge(job = {}) {
  const w = computeWarrantyStatus(job);
  if (!w.applicable) return "";
  const cls = w.completedAtMillis === 0 ? "pill-neutral" : w.isExpired ? "pill-warn" : "pill-emerald";
  return `<span class="pill ${cls}" title="Warranty Terms">🛡️ ${escapeHtml(w.label)}</span>`;
}

const CHART_COLORS = ["#085ef1", "#10b981", "#f59e0b", "#8b5cf6"];

export function renderFallbackAreaChartSvg({ categories = [], series = [] } = {}) {
  const cats = categories.length ? categories : ["Pisowifi Repair"];
  const rows = series.length ? series : [{ month: "Now", "Pisowifi Repair": 0 }];
  const w = 520;
  const h = 150;
  const padL = 42;
  const padR = 14;
  const padT = 14;
  const padB = 26;
  const plotW = w - padL - padR;
  const plotH = h - padT - padB;
  let maxVal = 100;
  for (const r of rows) {
    for (const c of cats) maxVal = Math.max(maxVal, Number(r[c]) || 0);
  }
  const paths = cats
    .map((cat, ci) => {
      const color = CHART_COLORS[ci % CHART_COLORS.length];
      const pts = rows.map((r, ri) => {
        const x = padL + (rows.length <= 1 ? plotW / 2 : (ri / (rows.length - 1)) * plotW);
        const y = padT + plotH - ((Number(r[cat]) || 0) / maxVal) * plotH;
        return [x, y];
      });
      const lineD = pts.map(([x, y], i) => `${i === 0 ? "M" : "L"}${x.toFixed(1)},${y.toFixed(1)}`).join(" ");
      const areaD = `${lineD} L${pts[pts.length - 1][0].toFixed(1)},${(padT + plotH).toFixed(1)} L${pts[0][0].toFixed(1)},${(padT + plotH).toFixed(1)} Z`;
      return `<path d="${areaD}" fill="${color}" fill-opacity="0.16"/><path d="${lineD}" fill="none" stroke="${color}" stroke-width="2.2"/>`;
    })
    .join("");
  const xLabels = rows
    .map((r, ri) => {
      const x = padL + (rows.length <= 1 ? plotW / 2 : (ri / (rows.length - 1)) * plotW);
      return `<text x="${x.toFixed(1)}" y="${h - 6}" font-size="10" text-anchor="middle" fill="#64748b">${escapeHtml(r.month)}</text>`;
    })
    .join("");
  const legend = cats
    .map((c, ci) => `<span class="chart-legend-item"><i style="background:${CHART_COLORS[ci % CHART_COLORS.length]}"></i>${escapeHtml(c)}</span>`)
    .join("");
  return `
    <div class="svg-chart-fallback">
      <svg viewBox="0 0 ${w} ${h}" class="w-full" style="max-height:170px;" role="img" aria-label="Average repair cost per category over the last 6 months">
        <line x1="${padL}" y1="${padT}" x2="${padL}" y2="${padT + plotH}" stroke="#cbd5e1" stroke-width="1"/>
        <line x1="${padL}" y1="${padT + plotH}" x2="${w - padR}" y2="${padT + plotH}" stroke="#cbd5e1" stroke-width="1"/>
        <text x="4" y="${padT + 10}" font-size="9" fill="#64748b">₱${Math.round(maxVal)}</text>
        <text x="4" y="${padT + plotH}" font-size="9" fill="#64748b">₱0</text>
        ${paths}
        ${xLabels}
      </svg>
      <div class="chart-legend-row">${legend}</div>
    </div>
  `;
}

export function renderPartnerMapClusterSvg(partners = []) {
  const list = Array.isArray(partners) ? partners : [];
  if (list.length === 0) {
    return `<div class="muted small">No partner nodes pinned yet. Add a partner with city coordinates to plot clusters.</div>`;
  }
  const tierColors = { PLATINUM: "#7c3aed", GOLD: "#d97706", SILVER: "#0284c7", BRONZE: "#16a34a" };
  const groups = new Map();
  for (const p of list) {
    const area = String(p.cityArea || "Metro Manila").trim() || "Metro Manila";
    const key = area.toLowerCase();
    if (!groups.has(key)) groups.set(key, { area, items: [] });
    groups.get(key).items.push(p);
  }
  const clusters = Array.from(groups.values());
  const w = 520;
  const h = 190;
  const nodes = clusters
    .map((g, i) => {
      const x = 65 + ((i * 115) % (w - 130));
      const y = 48 + (Math.floor((i * 115) / (w - 130)) * 68) % (h - 70);
      const topTier = g.items[0]?.tier || computePartnerTier(g.items[0]?.totalSalesCentavos || 0);
      const color = tierColors[String(topTier).toUpperCase()] || "#085ef1";
      const r = Math.min(26, 13 + g.items.length * 3);
      return `
        <g>
          <circle cx="${x}" cy="${y}" r="${r}" fill="${color}" fill-opacity="0.22" stroke="${color}" stroke-width="2"/>
          <text x="${x}" y="${y + 4}" font-size="11" font-weight="bold" text-anchor="middle" fill="#0f172a">${g.items.length}</text>
          <text x="${x}" y="${y + r + 13}" font-size="10" text-anchor="middle" fill="#334155">${escapeHtml(g.area.slice(0, 18))}</text>
        </g>
      `;
    })
    .join("");
  return `
    <div class="partner-map-card">
      <svg viewBox="0 0 ${w} ${h}" class="w-full" style="background:linear-gradient(135deg,#f0f7ff,#ecfdf5);border-radius:12px;border:1px solid #cbd5e1;" role="img" aria-label="PisoWiFi Partner Tier Cluster Map">
        ${nodes}
      </svg>
      <div class="chip-row mt-8 small">
        <span class="pill" style="background:#ede9fe;color:#5b21b6;">● Platinum</span>
        <span class="pill" style="background:#fef3c7;color:#92400e;">● Gold</span>
        <span class="pill" style="background:#e0f2fe;color:#075985;">● Silver</span>
        <span class="pill" style="background:#dcfce7;color:#166534;">● Bronze</span>
      </div>
    </div>
  `;
}

