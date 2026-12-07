import { escapeHtml, renderFallbackAreaChartSvg } from "./ui-helpers.mjs";

const SERIES_COLORS = ["#3B82F6", "#10B981", "#F59E0B", "#8B5CF6", "#EC4899"];

let rechartsBundlePromise = null;
const mountedRoots = new WeakMap();

async function loadRechartsBundle() {
  if (!rechartsBundlePromise) {
    rechartsBundlePromise = Promise.all([
      import("https://esm.sh/react@18.3.1"),
      import("https://esm.sh/react-dom@18.3.1/client"),
      import("https://esm.sh/recharts@2.15.0?deps=react@18.3.1,react-dom@18.3.1")
    ])
      .then(([reactMod, reactDomClientMod, rechartsMod]) => ({
        React: reactMod.default || reactMod,
        createRoot: reactDomClientMod.createRoot || reactDomClientMod.default?.createRoot,
        Recharts: rechartsMod
      }))
      .catch((err) => {
        rechartsBundlePromise = null;
        throw err;
      });
  }
  return rechartsBundlePromise;
}

function getOrCreateRoot(container, createRootFn) {
  let root = mountedRoots.get(container);
  if (!root) {
    container.innerHTML = "";
    root = createRootFn(container);
    mountedRoots.set(container, root);
  }
  return root;
}

export async function mountCategoryCostAreaChart(container, chartData) {
  if (!container) return;
  const safeData = chartData || { categories: ["Pisowifi Repair"], series: [] };
  const cats = safeData.categories?.length ? safeData.categories : ["Pisowifi Repair"];
  const rows = safeData.series?.length ? safeData.series : [{ month: "Now", "Pisowifi Repair": 0 }];

  // Paint instant SVG fallback first so layout never flashes empty
  container.innerHTML = renderFallbackAreaChartSvg({ categories: cats, series: rows });

  try {
    const { React, createRoot, Recharts } = await loadRechartsBundle();
    if (!container.isConnected || !createRoot || !Recharts?.AreaChart) return;
    const h = React.createElement;
    const { ResponsiveContainer, AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, Legend } = Recharts;

    const chartEl = h(
      "div",
      { style: { width: "100%", height: "230px" } },
      h(
        ResponsiveContainer,
        { width: "100%", height: "100%" },
        h(
          AreaChart,
          { data: rows, margin: { top: 8, right: 14, left: 0, bottom: 4 } },
          h(CartesianGrid, { strokeDasharray: "3 3", stroke: "rgba(148,163,184,0.18)" }),
          h(XAxis, { dataKey: "month", stroke: "#94A3B8", fontSize: 11 }),
          h(YAxis, { stroke: "#94A3B8", fontSize: 11, tickFormatter: (v) => `₱${v}` }),
          h(Tooltip, {
            contentStyle: { backgroundColor: "#0F172A", borderColor: "#334155", color: "#F8FAFC", borderRadius: 10 },
            formatter: (value) => [`₱${Number(value || 0).toFixed(2)}`, "Avg Cost"]
          }),
          h(Legend, { wrapperStyle: { fontSize: "11px" } }),
          ...cats.map((cat, idx) => {
            const color = SERIES_COLORS[idx % SERIES_COLORS.length];
            return h(Area, {
              key: cat,
              type: "monotone",
              dataKey: cat,
              stroke: color,
              fill: color,
              fillOpacity: 0.22,
              strokeWidth: 2
            });
          })
        )
      )
    );

    const root = getOrCreateRoot(container, createRoot);
    root.render(chartEl);
  } catch {
    // Offline/blocked CDN keeps the accurate renderFallbackAreaChartSvg already mounted above
  }
}

export function normalizePartnerChartData(analytics = {}) {
  const rawMonthly = Array.isArray(analytics?.monthlySeries) ? analytics.monthlySeries : [];
  const monthly = rawMonthly.map((m) => ({
    month: m?.month || "",
    salesPesos: Number(m?.grossSalesPesos ?? m?.salesPesos ?? 0) || 0,
    payoutsPesos: Number(m?.sharePayoutsPesos ?? m?.payoutsPesos ?? 0) || 0,
    mau: Number(m?.mau ?? 0) || 0
  }));

  const rawForecast = Array.isArray(analytics?.predictiveTrendSeries)
    ? analytics.predictiveTrendSeries
    : Array.isArray(analytics?.forecastSeries)
    ? analytics.forecastSeries
    : [];
  const forecast = rawForecast.map((f) => ({
    month: f?.month || "",
    forecastPesos: Number(f?.projectedSalesPesos ?? f?.forecastPesos ?? 0) || 0
  }));

  const rawScatter = Array.isArray(analytics?.scatterEfficiencySeries)
    ? analytics.scatterEfficiencySeries
    : Array.isArray(analytics?.efficiencyScatter)
    ? analytics.efficiencyScatter
    : [];
  const scatter = rawScatter.map((s) => ({
    name: s?.name || "Partner",
    salesPesos: Number(s?.salesPesos ?? 0) || 0,
    payoutPercent: Number(s?.payoutPercent ?? 0) || 0
  }));

  const rawGrowth = Array.isArray(analytics?.growthUptimeSeries)
    ? analytics.growthUptimeSeries
    : Array.isArray(analytics?.growthSeries)
    ? analytics.growthSeries
    : [];
  const growth = rawGrowth.map((g) => ({
    month: g?.month || "",
    mau: Number(g?.mau ?? 0) || 0,
    uptimePercent: Number(g?.uptimePct ?? g?.uptimePercent ?? 99) || 99
  }));

  return { monthly, forecast, scatter, growth };
}

function renderPartnerMonthlyBarsSvg(monthly = []) {
  const rows = monthly.length ? monthly : [{ month: "Now", salesPesos: 0, payoutsPesos: 0 }];
  const w = 360;
  const h = 140;
  const padB = 22;
  const padT = 12;
  const maxVal = Math.max(100, ...rows.flatMap((r) => [r.salesPesos, r.payoutsPesos]));
  const slotW = (w - 20) / rows.length;
  const bars = rows
    .map((r, i) => {
      const x0 = 10 + i * slotW;
      const bw = Math.max(8, slotW * 0.34);
      const salesH = Math.max(2, ((r.salesPesos || 0) / maxVal) * (h - padB - padT));
      const payH = Math.max(2, ((r.payoutsPesos || 0) / maxVal) * (h - padB - padT));
      return `
        <rect x="${(x0 + 2).toFixed(1)}" y="${(h - padB - salesH).toFixed(1)}" width="${bw.toFixed(1)}" height="${salesH.toFixed(1)}" rx="3" fill="#3B82F6"/>
        <rect x="${(x0 + 4 + bw).toFixed(1)}" y="${(h - padB - payH).toFixed(1)}" width="${bw.toFixed(1)}" height="${payH.toFixed(1)}" rx="3" fill="#10B981"/>
        <text x="${(x0 + slotW * 0.45).toFixed(1)}" y="${h - 6}" text-anchor="middle" fill="#94A3B8" font-size="9">${escapeHtml(r.month)}</text>`;
    })
    .join("");
  return `<svg viewBox="0 0 ${w} ${h}" width="100%" height="140" role="img" aria-label="Monthly sales vs share payouts bar chart">${bars}</svg>`;
}

function renderSimplePartnerFallbackHtml(analytics) {
  const { monthly, forecast, scatter } = normalizePartnerChartData(analytics);
  const totalSales = monthly.reduce((acc, m) => acc + (Number(m.salesPesos) || 0), 0);
  const totalPayouts = monthly.reduce((acc, m) => acc + (Number(m.payoutsPesos) || 0), 0);
  return `
    <div class="grid-2">
      <div class="card-inset">
        <div class="row-between small muted">
          <span>Monthly Sales vs Earned Share Payouts (PHP)</span>
          <strong>₱${totalSales.toFixed(0)} / ₱${totalPayouts.toFixed(0)}</strong>
        </div>
        <div class="mt-8">${renderPartnerMonthlyBarsSvg(monthly)}</div>
        ${monthly
          .slice(-3)
          .map(
            (m) => `
          <div class="row-between small mt-4">
            <span>${escapeHtml(m.month)}</span>
            <strong>Sales ₱${Number(m.salesPesos || 0).toFixed(0)} · Payout ₱${Number(m.payoutsPesos || 0).toFixed(0)}</strong>
          </div>`
          )
          .join("")}
      </div>
      <div class="card-inset">
        <div class="small muted">3-Month Revenue Forecast &amp; Efficiency</div>
        ${forecast
          .map(
            (f) => `
          <div class="row-between small mt-8">
            <span>${escapeHtml(f.month)}</span>
            <strong>₱${Number(f.forecastPesos || 0).toFixed(2)}</strong>
          </div>`
          )
          .join("")}
        <div class="small muted mt-12">Active Partners Plotted: <strong>${scatter.length}</strong></div>
        ${scatter
          .slice(0, 4)
          .map(
            (s) => `
          <div class="row-between small mt-4">
            <span>${escapeHtml(s.name)}</span>
            <span>₱${Number(s.salesPesos || 0).toFixed(0)} (${escapeHtml(s.payoutPercent)}% share)</span>
          </div>`
          )
          .join("")}
      </div>
    </div>
  `;
}

export async function mountPartnerDashboardCharts(container, analytics) {
  if (!container) return;
  const normalized = normalizePartnerChartData(analytics);
  container.innerHTML = renderSimplePartnerFallbackHtml(analytics);

  try {
    const { React, createRoot, Recharts } = await loadRechartsBundle();
    if (!container.isConnected || !createRoot || !Recharts?.BarChart) return;
    const h = React.createElement;
    const {
      ResponsiveContainer,
      BarChart,
      Bar,
      LineChart,
      Line,
      ScatterChart,
      Scatter,
      XAxis,
      YAxis,
      CartesianGrid,
      Tooltip,
      Legend
    } = Recharts;

    const { monthly, forecast, scatter, growth } = normalized;

    const cardStyle = {
      background: "rgba(15, 23, 42, 0.72)",
      border: "1px solid rgba(148, 163, 184, 0.22)",
      borderRadius: "12px",
      padding: "12px",
      height: "230px"
    };

    const gridEl = h(
      "div",
      { className: "grid-2" },
      h(
        "div",
        { style: cardStyle },
        h("div", { className: "small muted mb-6" }, "Monthly Sales vs Share Payouts (₱)"),
        h(
          "div",
          { style: { width: "100%", height: "185px" } },
          h(
            ResponsiveContainer,
            { width: "100%", height: "100%" },
            h(
              BarChart,
              { data: monthly },
              h(CartesianGrid, { strokeDasharray: "3 3", stroke: "rgba(148,163,184,0.16)" }),
              h(XAxis, { dataKey: "month", stroke: "#94A3B8", fontSize: 10 }),
              h(YAxis, { stroke: "#94A3B8", fontSize: 10 }),
              h(Tooltip, { contentStyle: { backgroundColor: "#0F172A", borderColor: "#334155", color: "#F8FAFC" } }),
              h(Legend, { wrapperStyle: { fontSize: "10px" } }),
              h(Bar, { dataKey: "salesPesos", name: "Sales (₱)", fill: "#3B82F6", radius: [4, 4, 0, 0] }),
              h(Bar, { dataKey: "payoutsPesos", name: "Payouts (₱)", fill: "#10B981", radius: [4, 4, 0, 0] })
            )
          )
        )
      ),
      h(
        "div",
        { style: cardStyle },
        h("div", { className: "small muted mb-6" }, "3-Month Predictive Revenue Trend (₱)"),
        h(
          "div",
          { style: { width: "100%", height: "185px" } },
          h(
            ResponsiveContainer,
            { width: "100%", height: "100%" },
            h(
              LineChart,
              { data: forecast },
              h(CartesianGrid, { strokeDasharray: "3 3", stroke: "rgba(148,163,184,0.16)" }),
              h(XAxis, { dataKey: "month", stroke: "#94A3B8", fontSize: 10 }),
              h(YAxis, { stroke: "#94A3B8", fontSize: 10 }),
              h(Tooltip, { contentStyle: { backgroundColor: "#0F172A", borderColor: "#334155", color: "#F8FAFC" } }),
              h(Line, { type: "monotone", dataKey: "forecastPesos", name: "Predicted Sales (₱)", stroke: "#F59E0B", strokeWidth: 2.5, dot: { r: 4 } })
            )
          )
        )
      ),
      h(
        "div",
        { style: cardStyle },
        h("div", { className: "small muted mb-6" }, "Sales Efficiency vs Payout % (Scatter)"),
        h(
          "div",
          { style: { width: "100%", height: "185px" } },
          h(
            ResponsiveContainer,
            { width: "100%", height: "100%" },
            h(
              ScatterChart,
              null,
              h(CartesianGrid, { strokeDasharray: "3 3", stroke: "rgba(148,163,184,0.16)" }),
              h(XAxis, { type: "number", dataKey: "salesPesos", name: "Sales (₱)", stroke: "#94A3B8", fontSize: 10 }),
              h(YAxis, { type: "number", dataKey: "payoutPercent", name: "Payout %", stroke: "#94A3B8", fontSize: 10 }),
              h(Tooltip, { cursor: { strokeDasharray: "3 3" }, contentStyle: { backgroundColor: "#0F172A", borderColor: "#334155", color: "#F8FAFC" } }),
              h(Scatter, { name: "Partners", data: scatter, fill: "#8B5CF6" })
            )
          )
        )
      ),
      h(
        "div",
        { style: cardStyle },
        h("div", { className: "small muted mb-6" }, "Partner Network MAU & Uptime %"),
        h(
          "div",
          { style: { width: "100%", height: "185px" } },
          h(
            ResponsiveContainer,
            { width: "100%", height: "100%" },
            h(
              LineChart,
              { data: growth },
              h(CartesianGrid, { strokeDasharray: "3 3", stroke: "rgba(148,163,184,0.16)" }),
              h(XAxis, { dataKey: "month", stroke: "#94A3B8", fontSize: 10 }),
              h(YAxis, { stroke: "#94A3B8", fontSize: 10 }),
              h(Tooltip, { contentStyle: { backgroundColor: "#0F172A", borderColor: "#334155", color: "#F8FAFC" } }),
              h(Legend, { wrapperStyle: { fontSize: "10px" } }),
              h(Line, { type: "monotone", dataKey: "mau", name: "MAU", stroke: "#38BDF8", strokeWidth: 2 }),
              h(Line, { type: "monotone", dataKey: "uptimePercent", name: "Uptime %", stroke: "#10B981", strokeWidth: 2 })
            )
          )
        )
      )
    );

    const root = getOrCreateRoot(container, createRoot);
    root.render(gridEl);
  } catch {
    // Fallback SVG + cards remain rendered cleanly
  }
}
