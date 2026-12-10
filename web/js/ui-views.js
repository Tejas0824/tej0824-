import {
  ITEM_CATEGORIES,
  CAMPUS_ZONES,
  SAFE_HANDOFF_SPOTS,
  HANDOFF_TIME_SLOTS
} from "./firebase-service.js";
import { isWebAppIdConfigured } from "./firebase-config.js";

// ============================================================================
// Security & Formatting Helpers
// ============================================================================

export function escapeHtml(value) {
  if (value === null || value === undefined) return "";
  return String(value)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function sanitizeBase64(b64) {
  if (!b64 || typeof b64 !== "string") return "";
  return b64.replace(/[^A-Za-z0-9+/=]/g, "");
}

export function categoryLabel(categoryId) {
  const found = ITEM_CATEGORIES.find((c) => c.id === categoryId);
  return found ? found.label : "Other";
}

export function formatTimestamp(ts) {
  if (!ts) return "Just now";
  let date = null;
  if (typeof ts.toDate === "function") {
    date = ts.toDate();
  } else if (typeof ts.seconds === "number") {
    date = new Date(ts.seconds * 1000);
  } else if (ts instanceof Date) {
    date = ts;
  } else if (typeof ts === "number") {
    date = new Date(ts);
  }
  if (!date || Number.isNaN(date.getTime())) return "Just now";
  return date.toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit"
  });
}

function statusBadgeClass(status) {
  switch (status) {
    case "LOST":
      return "badge-lost";
    case "FOUND":
    case "RECOVERED":
    case "VERIFIED":
    case "VERIFIED_OWNERSHIP":
    case "HANDOFF_SCHEDULED":
      return "badge-found";
    case "MATCHED":
    case "POTENTIAL_MATCH":
    case "VERIFICATION_PENDING":
    case "NEEDS_REVIEW":
      return "badge-pending";
    case "REJECTED":
    case "DISMISSED":
      return "badge-lost";
    default:
      return "badge-open";
  }
}

function statusLabel(status) {
  switch (status) {
    case "POTENTIAL_MATCH":
      return "Potential Match";
    case "VERIFICATION_PENDING":
      return "Needs Review";
    case "VERIFIED_OWNERSHIP":
      return "Verified Owner";
    case "HANDOFF_SCHEDULED":
      return "Handoff Scheduled";
    case "RECOVERED":
      return "Recovered";
    case "DISMISSED":
      return "Dismissed";
    case "OPEN":
      return "Open";
    case "MATCHED":
      return "Matched";
    default:
      return status || "Open";
  }
}

function userInitials(name, email) {
  const src = (name || email || "S").trim();
  const parts = src.split(/\s+/).filter(Boolean);
  if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
  return src.slice(0, 2).toUpperCase();
}

// ============================================================================
// Crisp Inline SVG Icons
// ============================================================================

const ICONS = {
  logo: `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/><circle cx="11" cy="11" r="2" fill="currentColor"/></svg>`,
  radar: `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><path d="M12 12 18.5 5.5"/></svg>`,
  matches: `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3 9.5 9.5 3 12l6.5 2.5L12 21l2.5-6.5L21 12l-6.5-2.5Z"/></svg>`,
  alerts: `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/></svg>`,
  profile: `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="8" r="4"/><path d="M4 20a8 8 0 0 1 16 0"/></svg>`,
  sun: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/></svg>`,
  moon: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>`,
  shield: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>`,
  grid: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="14" y="14" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/></svg>`,
  table: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 6h18M3 12h18M3 18h18"/></svg>`,
  plus: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>`,
  back: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m15 18-6-6 6-6"/></svg>`,
  print: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="6 9 6 2 18 2 18 9"/><path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"/><rect x="6" y="14" width="12" height="8"/></svg>`,
  copy: `<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="9" y="9" width="13" height="13" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/></svg>`,
  upload: `<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="17 8 12 3 7 8"/><line x1="12" y1="3" x2="12" y2="15"/></svg>`,
  close: `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M18 6 6 18M6 6l12 12"/></svg>`,
  google: `<svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M21.35 11.1H12v2.98h5.35c-.23 1.48-1.72 4.34-5.35 4.34-3.22 0-5.85-2.67-5.85-5.95s2.63-5.95 5.85-5.95c1.83 0 3.06.78 3.76 1.45l2.56-2.47C16.69 3.98 14.56 3 12 3 7.03 3 3 7.03 3 12s4.03 9 9 9c5.2 0 8.65-3.65 8.65-8.8 0-.59-.06-1.05-.15-1.1z"/></svg>`,
  item: `<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="4" width="18" height="16" rx="3"/><circle cx="12" cy="12" r="3"/></svg>`
};

export function renderConfidenceRing(score) {
  const safe = Math.max(0, Math.min(100, Math.round(Number(score) || 0)));
  const color = safe >= 80 ? "var(--found)" : safe >= 65 ? "var(--accent)" : "var(--pending)";
  const deg = Math.round((safe / 100) * 360);
  return `
    <div class="confidence-ring" style="background: conic-gradient(${color} ${deg}deg, var(--border-strong) ${deg}deg);" aria-label="Match confidence ${safe} percent">
      <div class="confidence-ring-inner" style="color: ${color};">${safe}%</div>
    </div>
  `;
}

function renderThumbnail(report) {
  const safe = sanitizeBase64(report?.thumbnailBase64);
  if (safe) {
    return `<div class="thumb-box"><img src="data:image/jpeg;base64,${safe}" alt="${escapeHtml(report.title || "Item photo")}" loading="lazy" /></div>`;
  }
  return `<div class="thumb-box">${ICONS.item}</div>`;
}

// ============================================================================
// 1. Executive Split-Screen Google Sign-In Gate
// ============================================================================

export function renderAuthGate(state) {
  const configured = isWebAppIdConfigured(state.firebaseConfig);
  const themeLabel = state.theme === "dark" ? "Light Mode" : "Dark Mode";
  const themeIcon = state.theme === "dark" ? ICONS.sun : ICONS.moon;

  return `
    <div class="auth-shell">
      <section class="auth-brand-pane">
        <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;">
          <div class="brand-lockup">
            <div class="brand-mark">${ICONS.logo}</div>
            <div>
              <div class="brand-title">Lost &amp; Found Detective</div>
              <div class="mono-label">CAMPUS AI RECOVERY CONSOLE</div>
            </div>
          </div>
          <button type="button" class="btn btn-ghost btn-sm" data-action="toggle-theme" aria-label="Toggle color theme">
            ${themeIcon}<span>${themeLabel}</span>
          </button>
        </div>

        <div class="auth-hero-copy">
          <span class="badge badge-accent">SHARED CLOUD BACKEND &bull; REAL-TIME SYNC</span>
          <h1>Autonomous campus recovery with zero-trust verification.</h1>
          <p>
            Submit lost or found belongings with Vision AI intake, let Gemini autonomously discover cross-campus matches, verify ownership through forensic Q&amp;A, and coordinate safe desk handoffs.
          </p>

          <div class="auth-pillars">
            <div class="pillar-row">
              <div class="pillar-num">01</div>
              <div>
                <h3>Multimodal Vision &amp; Forensic Intake</h3>
                <p>Upload a photo to extract category, colors, distinctive marks, and searchable forensic summaries automatically.</p>
              </div>
            </div>
            <div class="pillar-row">
              <div class="pillar-num">02</div>
              <div>
                <h3>Autonomous Cross-Campus Matchmaker</h3>
                <p>Ranks opposite-type submissions by visual, chromatic, spatial, and temporal alignment with custom verification questions.</p>
              </div>
            </div>
            <div class="pillar-row">
              <div class="pillar-num">03</div>
              <div>
                <h3>AI Judge, Recovery PIN &amp; Audit Trail</h3>
                <p>Generates verified <span class="mono">LFD-XXXXXX</span> handoff PINs, safe campus desk schedules, and printable chain-of-custody certificates.</p>
              </div>
            </div>
          </div>
        </div>

        <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:12px;">
          <span class="mono-label">PROJECT: ${escapeHtml(state.firebaseConfig.projectId)}</span>
          <button type="button" class="btn btn-ghost btn-sm" data-action="open-inspector">
            ${ICONS.shield}<span>Deployment Readiness</span>
          </button>
        </div>
      </section>

      <section class="auth-form-pane">
        <div class="auth-card">
          <div>
            <span class="mono-label">AUTHENTICATED ACCESS ONLY</span>
            <h2 style="margin-top:6px;">Sign in to Campus Console</h2>
            <p class="auth-card-sub">
              Google Sign-In is required for everyone to report belongings, run AI matching, and protect ownership verification records.
            </p>
          </div>

          ${
            !configured
              ? `
            <div class="banner banner-warn">
              <div>
                <strong>Web App ID Not Set Yet</strong>
                <div style="font-size:12px;color:var(--muted);margin-top:3px;">
                  Register a Web App in Firebase Console and enter the <span class="mono">appId</span> in Deployment Readiness before live hosting.
                </div>
              </div>
              <button type="button" class="btn btn-secondary btn-sm" data-action="open-inspector">Configure</button>
            </div>
          `
              : ""
          }

          ${
            state.authError
              ? `
            <div class="banner banner-error" role="alert">
              <span>${escapeHtml(state.authError)}</span>
            </div>
          `
              : ""
          }

          <button
            type="button"
            class="btn btn-primary btn-lg btn-full"
            data-action="sign-in-google"
            ${state.authBusy ? "disabled" : ""}
          >
            ${
              state.authBusy
                ? `<span class="spinner spinner-sm" aria-hidden="true"></span><span>Connecting to Google...</span>`
                : `${ICONS.google}<span>Continue with Google</span>`
            }
          </button>

          <div class="auth-security-list">
            <div>&bull; Syncs live with the Android Lost &amp; Found Detective app.</div>
            <div>&bull; Protected by zero-trust Firestore participant isolation rules.</div>
            <div>&bull; Powered by Firebase Authentication &amp; Firebase AI Logic.</div>
          </div>
        </div>
      </section>
    </div>
  `;
}

// ============================================================================
// 2. Main Enterprise Workspace Shell
// ============================================================================

export function renderWorkspace(state) {
  const unreadCount = state.notifications.filter((n) => !n.seen).length;
  const activeMatchesCount = state.matchCases.filter(
    (c) => c.status !== "RECOVERED" && c.status !== "DISMISSED"
  ).length;
  const themeIcon = state.theme === "dark" ? ICONS.sun : ICONS.moon;
  const themeLabel = state.theme === "dark" ? "Light" : "Dark";

  const activeTitle = (() => {
    if (state.selectedCaseId) return "Case Investigation";
    switch (state.activeTab) {
      case "matches":
        return "AI Matches Hub";
      case "alerts":
        return "Alerts Inbox";
      case "profile":
        return "Detective Dossier";
      default:
        return "Campus Radar";
    }
  })();

  const mainContent = state.selectedCaseId
    ? renderCaseDetailView(state)
    : state.activeTab === "matches"
      ? renderMatchesView(state)
      : state.activeTab === "alerts"
        ? renderAlertsView(state)
        : state.activeTab === "profile"
          ? renderProfileView(state)
          : renderRadarView(state);

  const navItems = [
    { id: "radar", label: "Campus Radar", icon: ICONS.radar, badge: state.reports.length || "" },
    { id: "matches", label: "AI Matches", icon: ICONS.matches, badge: activeMatchesCount || "" },
    { id: "alerts", label: "Alerts", icon: ICONS.alerts, badge: unreadCount || "" },
    { id: "profile", label: "Profile", icon: ICONS.profile, badge: "" }
  ];

  return `
    <div class="workspace-shell">
      <aside class="sidebar" aria-label="Primary Navigation">
        <div class="sidebar-top">
          <div class="brand-lockup">
            <div class="brand-mark">${ICONS.logo}</div>
            <div>
              <div class="brand-title">Lost &amp; Found</div>
              <div class="mono-label">DETECTIVE CONSOLE</div>
            </div>
          </div>

          <nav class="sidebar-nav">
            ${navItems
              .map(
                (item) => `
              <button
                type="button"
                class="nav-item ${!state.selectedCaseId && state.activeTab === item.id ? "active" : ""}"
                data-action="switch-tab"
                data-tab="${item.id}"
              >
                <span class="nav-item-left">${item.icon}<span>${item.label}</span></span>
                ${item.badge ? `<span class="nav-badge">${item.badge}</span>` : ""}
              </button>
            `
              )
              .join("")}
          </nav>

          <div class="shortcut-box" aria-label="Keyboard Shortcuts">
            <span class="mono-label">SHORTCUTS</span>
            <div class="shortcut-row"><span>Focus Search</span><kbd>/</kbd></div>
            <div class="shortcut-row"><span>New Report</span><kbd>N</kbd></div>
            <div class="shortcut-row"><span>Close Drawer</span><kbd>Esc</kbd></div>
          </div>
        </div>

        <div class="sidebar-footer">
          <div style="display:flex;gap:8px;">
            <button type="button" class="btn btn-ghost btn-sm" style="flex:1;" data-action="toggle-theme">
              ${themeIcon}<span>${themeLabel}</span>
            </button>
            <button type="button" class="btn btn-ghost btn-sm" style="flex:1;" data-action="open-inspector" title="Deployment Readiness Inspector">
              ${ICONS.shield}<span>Status</span>
            </button>
          </div>

          <div class="user-pill">
            <div class="avatar-circle">${escapeHtml(userInitials(state.user?.displayName, state.user?.email))}</div>
            <div class="user-pill-meta">
              <div class="user-pill-name">${escapeHtml(state.user?.displayName || "Campus Student")}</div>
              <div class="user-pill-email">${escapeHtml(state.user?.email || "")}</div>
            </div>
          </div>

          <button type="button" class="btn btn-ghost btn-sm btn-full" data-action="sign-out">
            Sign Out
          </button>
        </div>
      </aside>

      <div class="main-column">
        <header class="topbar">
          <div class="topbar-left">
            <h1 style="font-size:20px;">${activeTitle}</h1>
            <span class="badge badge-accent">LIVE SYNC</span>
          </div>
          <div class="topbar-actions">
            <button type="button" class="btn btn-secondary btn-sm" data-action="open-composer" data-report-type="FOUND">
              ${ICONS.plus}<span>Report Found</span>
            </button>
            <button type="button" class="btn btn-primary btn-sm" data-action="open-composer" data-report-type="LOST">
              ${ICONS.plus}<span>Report Lost</span>
            </button>
          </div>
        </header>

        <main class="workspace-content" id="workspace-main">
          ${
            state.dataError
              ? `
            <div class="banner banner-error" role="alert">
              <span>${escapeHtml(state.dataError)}</span>
              <button type="button" class="btn btn-ghost btn-sm" data-action="open-inspector">Inspect Config</button>
            </div>
          `
              : ""
          }
          ${mainContent}
        </main>
      </div>

      <nav class="mobile-nav" aria-label="Mobile Navigation">
        ${navItems
          .map(
            (item) => `
          <button
            type="button"
            class="mobile-nav-btn ${!state.selectedCaseId && state.activeTab === item.id ? "active" : ""}"
            data-action="switch-tab"
            data-tab="${item.id}"
          >
            ${item.icon}
            <span>${item.label}${item.badge ? ` (${item.badge})` : ""}</span>
          </button>
        `
          )
          .join("")}
      </nav>
    </div>
  `;
}

// ============================================================================
// 3. Campus Radar View (KPIs + Search/Filters + Grid & Audit Table)
// ============================================================================

export function filterReports(state) {
  const q = (state.searchQuery || "").trim().toLowerCase();
  const uid = state.user?.uid;
  return state.reports.filter((r) => {
    if (state.radarFilter === "LOST" && r.reportType !== "LOST") return false;
    if (state.radarFilter === "FOUND" && r.reportType !== "FOUND") return false;
    if (state.radarFilter === "MINE" && r.reporterUid !== uid) return false;
    if (state.categoryFilter !== "ALL" && r.category !== state.categoryFilter) return false;
    if (state.zoneFilter !== "ALL" && r.buildingZone !== state.zoneFilter) return false;
    if (q) {
      const hay = [
        r.title,
        r.description,
        r.primaryColor,
        r.secondaryColors,
        r.distinctiveMarks,
        r.campusLocation,
        r.buildingZone,
        r.category,
        ...(r.aiTags || [])
      ]
        .filter(Boolean)
        .join(" ")
        .toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });
}

function renderRadarView(state) {
  const openLost = state.reports.filter((r) => r.reportType === "LOST" && r.status === "OPEN").length;
  const openFound = state.reports.filter((r) => r.reportType === "FOUND" && r.status === "OPEN").length;
  const activeCases = state.matchCases.filter(
    (c) => c.status !== "RECOVERED" && c.status !== "DISMISSED"
  ).length;
  const recoveredTotal = state.matchCases.filter((c) => c.status === "RECOVERED").length;
  const filtered = filterReports(state);

  return `
    <section class="kpi-grid" aria-label="Campus Telemetry">
      <div class="kpi-card">
        <span class="mono-label">OPEN LOST REPORTS</span>
        <div class="kpi-value" style="color:var(--lost);">${openLost}</div>
        <div class="kpi-sub">Active missing belongings</div>
      </div>
      <div class="kpi-card">
        <span class="mono-label">OPEN FOUND ITEMS</span>
        <div class="kpi-value" style="color:var(--found);">${openFound}</div>
        <div class="kpi-sub">Awaiting owner verification</div>
      </div>
      <div class="kpi-card">
        <span class="mono-label">ACTIVE AI MATCHES</span>
        <div class="kpi-value" style="color:var(--accent);">${activeCases}</div>
        <div class="kpi-sub">Private investigation threads</div>
      </div>
      <div class="kpi-card">
        <span class="mono-label">VERIFIED RECOVERIES</span>
        <div class="kpi-value">${recoveredTotal}</div>
        <div class="kpi-sub">Closed chain-of-custody cases</div>
      </div>
    </section>

    ${renderScanBanner(state.scanState)}

    <section class="toolbar" aria-label="Search and Filters">
      <div class="toolbar-left">
        <div class="search-wrap">
          <input
            id="radar-search"
            type="search"
            class="input"
            placeholder="Search items, colors, locations, AI tags... (Press /)"
            value="${escapeHtml(state.searchQuery)}"
            data-input="radar-search"
            aria-label="Search campus reports"
          />
        </div>

        <div class="segmented" role="group" aria-label="Report Type Filter">
          ${["ALL", "LOST", "FOUND", "MINE"]
            .map(
              (f) => `
            <button
              type="button"
              class="seg-btn ${state.radarFilter === f ? "active" : ""}"
              data-action="set-radar-filter"
              data-value="${f}"
            >
              ${f === "ALL" ? "All" : f === "MINE" ? "My Reports" : f}
            </button>
          `
            )
            .join("")}
        </div>

        <select class="select" style="width:auto;min-width:140px;" data-change="category-filter" aria-label="Filter by category">
          <option value="ALL">All Categories</option>
          ${ITEM_CATEGORIES.map(
            (c) =>
              `<option value="${c.id}" ${state.categoryFilter === c.id ? "selected" : ""}>${escapeHtml(c.label)}</option>`
          ).join("")}
        </select>

        <select class="select" style="width:auto;min-width:150px;" data-change="zone-filter" aria-label="Filter by campus zone">
          <option value="ALL">All Zones</option>
          ${CAMPUS_ZONES.map(
            (z) =>
              `<option value="${escapeHtml(z)}" ${state.zoneFilter === z ? "selected" : ""}>${escapeHtml(z)}</option>`
          ).join("")}
        </select>
      </div>

      <div class="segmented" role="group" aria-label="Display Layout">
        <button
          type="button"
          class="seg-btn ${state.viewMode === "grid" ? "active" : ""}"
          data-action="set-view-mode"
          data-value="grid"
          title="Card Grid View"
        >${ICONS.grid}</button>
        <button
          type="button"
          class="seg-btn ${state.viewMode === "table" ? "active" : ""}"
          data-action="set-view-mode"
          data-value="table"
          title="Audit Table View"
        >${ICONS.table}</button>
      </div>
    </section>

    <section id="radar-results-container">
      ${renderRadarResults(state, filtered)}
    </section>
  `;
}

function renderScanBanner(scanState) {
  if (!scanState || scanState.status === "idle") return "";
  if (scanState.status === "loading") {
    return `
      <div class="banner banner-info">
        <div style="display:flex;align-items:center;gap:10px;">
          <span class="spinner spinner-sm" aria-hidden="true"></span>
          <span><strong>AI Matchmaker Running:</strong> ${escapeHtml(scanState.message || "Scanning opposite-type campus reports...")}</span>
        </div>
      </div>
    `;
  }
  if (scanState.status === "error") {
    return `
      <div class="banner banner-error">
        <span><strong>AI Scan Error:</strong> ${escapeHtml(scanState.message)}</span>
        <button type="button" class="btn btn-ghost btn-sm" data-action="dismiss-scan-banner">Dismiss</button>
      </div>
    `;
  }
  return `
    <div class="banner banner-success">
      <span><strong>AI Scan Complete:</strong> ${escapeHtml(scanState.message)}</span>
      <div style="display:flex;gap:8px;">
        ${
          scanState.createdCount > 0
            ? `<button type="button" class="btn btn-primary btn-sm" data-action="switch-tab" data-tab="matches">Review Matches</button>`
            : ""
        }
        <button type="button" class="btn btn-ghost btn-sm" data-action="dismiss-scan-banner">Dismiss</button>
      </div>
    </div>
  `;
}

export function renderRadarResults(state, filtered = filterReports(state)) {
  if (!filtered.length) {
    return `
      <div class="empty-state">
        <h3>No matching campus reports</h3>
        <p>Submit a Lost or Found item report, or clear your current search filters to see all campus activity.</p>
        <div style="display:flex;gap:10px;margin-top:8px;">
          <button type="button" class="btn btn-primary btn-sm" data-action="open-composer" data-report-type="LOST">Report Lost Item</button>
          <button type="button" class="btn btn-secondary btn-sm" data-action="open-composer" data-report-type="FOUND">Report Found Item</button>
        </div>
      </div>
    `;
  }

  if (state.viewMode === "table") {
    return renderReportsAuditTable(state, filtered);
  }
  return renderReportsGrid(state, filtered);
}

function renderReportsGrid(state, reports) {
  const busyId = state.scanState?.status === "loading" ? state.scanState.reportId : null;
  return `
    <div class="reports-grid">
      ${reports
        .map((r) => {
          const isScanning = busyId === r.id;
          return `
          <article class="card card-interactive report-card">
            <div class="report-card-head">
              ${renderThumbnail(r)}
              <div style="flex:1;min-width:0;">
                <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;margin-bottom:6px;">
                  <span class="badge ${statusBadgeClass(r.reportType)}">${escapeHtml(r.reportType)}</span>
                  <span class="badge">${escapeHtml(categoryLabel(r.category))}</span>
                  <span class="badge ${statusBadgeClass(r.status)}">${escapeHtml(statusLabel(r.status))}</span>
                </div>
                <h3 style="font-size:16px;margin-bottom:4px;word-break:break-word;">${escapeHtml(r.title)}</h3>
                <div style="font-size:12px;color:var(--muted);">
                  By ${escapeHtml(r.reporterAlias || "Student")} &bull; ${escapeHtml(formatTimestamp(r.createdAt))}
                </div>
              </div>
            </div>

            <p style="color:var(--fg-secondary);font-size:13px;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden;">
              ${escapeHtml(r.description)}
            </p>

            <div class="report-meta-list">
              <span><strong>Zone:</strong> ${escapeHtml(r.buildingZone || "Campus")}</span>
              <span><strong>Spot:</strong> ${escapeHtml(r.campusLocation || "Unspecified")}</span>
              <span><strong>Color:</strong> ${escapeHtml(r.primaryColor || "Unspecified")}</span>
              <span><strong>Time:</strong> ${escapeHtml(r.eventTimeLabel || "Recent")}</span>
            </div>

            ${
              r.distinctiveMarks
                ? `<div style="font-size:12px;color:var(--muted);padding:8px 10px;border-radius:8px;background:var(--bg);border:1px solid var(--border);"><strong>Marks:</strong> ${escapeHtml(r.distinctiveMarks)}</div>`
                : ""
            }

            ${
              (r.aiTags || []).length
                ? `<div class="tag-row">${r.aiTags.slice(0, 6).map((t) => `<span class="tag-chip">#${escapeHtml(t)}</span>`).join("")}</div>`
                : ""
            }

            <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;margin-top:auto;padding-top:10px;border-top:1px solid var(--border);">
              <span class="mono-label">${escapeHtml(r.id.slice(0, 8))}</span>
              <button
                type="button"
                class="btn btn-accent btn-sm"
                data-action="scan-report"
                data-report-id="${escapeHtml(r.id)}"
                ${busyId ? "disabled" : ""}
              >
                ${
                  isScanning
                    ? `<span class="spinner spinner-sm" aria-hidden="true"></span><span>Scanning...</span>`
                    : `${ICONS.matches}<span>AI Match Scan</span>`
                }
              </button>
            </div>
          </article>
        `;
        })
        .join("")}
    </div>
  `;
}

function renderReportsAuditTable(state, reports) {
  const busyId = state.scanState?.status === "loading" ? state.scanState.reportId : null;
  return `
    <div class="table-wrap">
      <table class="audit-table">
        <thead>
          <tr>
            <th>Type</th>
            <th>Item &amp; Forensic Details</th>
            <th>Category</th>
            <th>Location / Zone</th>
            <th>Color</th>
            <th>Status</th>
            <th>Logged</th>
            <th>Action</th>
          </tr>
        </thead>
        <tbody>
          ${reports
            .map((r) => {
              const isScanning = busyId === r.id;
              return `
              <tr>
                <td><span class="badge ${statusBadgeClass(r.reportType)}">${escapeHtml(r.reportType)}</span></td>
                <td style="min-width:220px;">
                  <div style="font-weight:600;">${escapeHtml(r.title)}</div>
                  <div style="font-size:12px;color:var(--muted);max-width:340px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
                    ${escapeHtml(r.description)}
                  </div>
                </td>
                <td>${escapeHtml(categoryLabel(r.category))}</td>
                <td>
                  <div>${escapeHtml(r.buildingZone || "Campus")}</div>
                  <div style="font-size:12px;color:var(--muted);">${escapeHtml(r.campusLocation || "")}</div>
                </td>
                <td>${escapeHtml(r.primaryColor || "Unspecified")}</td>
                <td><span class="badge ${statusBadgeClass(r.status)}">${escapeHtml(statusLabel(r.status))}</span></td>
                <td class="mono" style="font-size:12px;white-space:nowrap;">${escapeHtml(formatTimestamp(r.createdAt))}</td>
                <td>
                  <button
                    type="button"
                    class="btn btn-accent btn-sm"
                    data-action="scan-report"
                    data-report-id="${escapeHtml(r.id)}"
                    ${busyId ? "disabled" : ""}
                  >
                    ${isScanning ? "Scanning..." : "AI Scan"}
                  </button>
                </td>
              </tr>
            `;
            })
            .join("")}
        </tbody>
      </table>
    </div>
  `;
}

// ============================================================================
// 4. Matches Hub
// ============================================================================

function renderMatchesView(state) {
  if (!state.matchCases.length) {
    return `
      <div class="empty-state">
        <h3>No AI match cases yet</h3>
        <p>Run <strong>AI Match Scan</strong> on any Lost or Found report from the Campus Radar to discover cross-campus matches automatically.</p>
        <button type="button" class="btn btn-primary btn-sm" data-action="switch-tab" data-tab="radar">Open Campus Radar</button>
      </div>
    `;
  }

  return `
    <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:12px;">
      <div>
        <h2 style="font-size:18px;">Participant Investigation Queue</h2>
        <p style="color:var(--muted);font-size:13px;margin-top:3px;">
          Only matched participants can view verification questions, Recovery PINs, and private handoff chat.
        </p>
      </div>
      <span class="mono-label">${state.matchCases.length} TOTAL CASES</span>
    </div>

    <div class="matches-list">
      ${state.matchCases
        .map(
          (mc) => `
        <article class="card card-interactive match-row-card" data-action="open-case" data-case-id="${escapeHtml(mc.id)}" tabindex="0" role="button">
          ${renderConfidenceRing(mc.confidenceScore)}
          <div style="min-width:0;display:flex;flex-direction:column;gap:6px;">
            <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <span class="badge ${statusBadgeClass(mc.status)}">${escapeHtml(statusLabel(mc.status))}</span>
              <span class="badge">${escapeHtml(categoryLabel(mc.category))}</span>
              ${
                mc.handoffCode
                  ? `<span class="badge badge-found mono">PIN: ${escapeHtml(mc.handoffCode)}</span>`
                  : ""
              }
            </div>
            <h3 style="font-size:16px;">
              ${escapeHtml(mc.lostItemTitle)} <span style="color:var(--muted);font-weight:400;">&harr;</span> ${escapeHtml(mc.foundItemTitle)}
            </h3>
            <p style="font-size:13px;color:var(--muted);">
              ${escapeHtml(mc.aiMatchReasoning)}
            </p>
            ${
              (mc.matchedAttributes || []).length
                ? `<div class="tag-row">${mc.matchedAttributes.map((a) => `<span class="tag-chip">${escapeHtml(a)}</span>`).join("")}</div>`
                : ""
            }
          </div>
          <div style="display:flex;flex-direction:column;align-items:flex-end;gap:8px;">
            <span class="mono" style="font-size:11px;color:var(--muted);">${escapeHtml(formatTimestamp(mc.updatedAt || mc.createdAt))}</span>
            <span class="btn btn-secondary btn-sm">Investigate &rarr;</span>
          </div>
        </article>
      `
        )
        .join("")}
    </div>
  `;
}

// ============================================================================
// 5. 3-Stage Case Investigation Workspace + Forensic Breakdown + Audit Timeline
// ============================================================================

function computeForensicDimensions(mc, lostReport, foundReport) {
  const base = Math.max(45, Math.min(99, Number(mc.confidenceScore) || 72));
  const attrs = (mc.matchedAttributes || []).join(" ").toLowerCase();

  const sameZone =
    lostReport && foundReport && lostReport.buildingZone && lostReport.buildingZone === foundReport.buildingZone;
  const sameColor =
    lostReport &&
    foundReport &&
    lostReport.primaryColor &&
    foundReport.primaryColor &&
    lostReport.primaryColor.toLowerCase() === foundReport.primaryColor.toLowerCase();

  const visual = Math.min(99, Math.max(40, base + (attrs.includes("visual") || attrs.includes("brand") || attrs.includes("model") ? 4 : -2)));
  const colorMarks = Math.min(99, Math.max(42, sameColor ? Math.max(base, 88) : base - 3));
  const spatial = Math.min(99, Math.max(40, sameZone ? Math.max(base, 90) : base - 6));
  const temporal = Math.min(99, Math.max(48, base - 1));

  return [
    { label: "Visual & Category Alignment", score: visual },
    { label: "Color & Physical Marks", score: colorMarks },
    { label: "Campus Spatial Proximity", score: spatial },
    { label: "Temporal Plausibility", score: temporal }
  ];
}

function renderCaseDetailView(state) {
  const mc = state.matchCases.find((c) => c.id === state.selectedCaseId);
  if (!mc) {
    return `
      <div class="empty-state">
        <h3>Case unavailable</h3>
        <p>This investigation case could not be found or you are no longer a participant.</p>
        <button type="button" class="btn btn-secondary btn-sm" data-action="close-case">Back to Matches</button>
      </div>
    `;
  }

  const lostReport = state.reports.find((r) => r.id === mc.lostReportId) || null;
  const foundReport = state.reports.find((r) => r.id === mc.foundReportId) || null;
  const isTerminal = mc.status === "RECOVERED" || mc.status === "DISMISSED";
  const isVerified =
    mc.verificationVerdict === "VERIFIED" ||
    mc.status === "VERIFIED_OWNERSHIP" ||
    mc.status === "HANDOFF_SCHEDULED" ||
    mc.status === "RECOVERED";
  const isScheduledOrDone = mc.status === "HANDOFF_SCHEDULED" || mc.status === "RECOVERED";
  const dimensions = computeForensicDimensions(mc, lostReport, foundReport);

  const selectedSpot = state.handoffDraft.location || mc.handoffLocation || SAFE_HANDOFF_SPOTS[0];
  const selectedSlot = state.handoffDraft.timeSlot || mc.handoffTimeSlot || HANDOFF_TIME_SLOTS[0];
  const questions = mc.verificationQuestions || [];

  const timelineSteps = [
    {
      title: "Reports Indexed",
      detail: `${mc.lostLocation} & ${mc.foundLocation}`,
      state: "done"
    },
    {
      title: "AI Cross-Campus Match",
      detail: `${mc.confidenceScore}% confidence score`,
      state: "done"
    },
    {
      title: "Zero-Trust Ownership Verified",
      detail: isVerified
        ? `Verdict: VERIFIED (${mc.verificationAiScore || 100}%)`
        : mc.verificationVerdict === "REJECTED"
          ? "Rejected — further proof needed"
          : "Awaiting claimant answers",
      state: isVerified ? "done" : isTerminal ? "" : "current"
    },
    {
      title: "Safe Campus Handoff Scheduled",
      detail: mc.handoffLocation
        ? `${mc.handoffLocation} (${mc.handoffTimeSlot})`
        : "Select a staffed campus desk",
      state: isScheduledOrDone ? "done" : isVerified && !isTerminal ? "current" : ""
    },
    {
      title: "Chain-of-Custody Closed",
      detail:
        mc.status === "RECOVERED"
          ? "Item confirmed recovered"
          : mc.status === "DISMISSED"
            ? "Case dismissed"
            : "Confirm recovery after PIN handoff",
      state: mc.status === "RECOVERED" ? "done" : isScheduledOrDone && !isTerminal ? "current" : ""
    }
  ];

  return `
    <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:12px;">
      <button type="button" class="btn btn-ghost btn-sm" data-action="close-case">
        ${ICONS.back}<span>Back to Matches</span>
      </button>
      <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
        ${
          isVerified
            ? `<button type="button" class="btn btn-secondary btn-sm" data-action="print-certificate">
                ${ICONS.print}<span>Print Recovery Certificate</span>
              </button>`
            : ""
        }
        ${
          !isTerminal
            ? `<button type="button" class="btn btn-danger btn-sm" data-action="dismiss-case" ${state.caseActionBusy ? "disabled" : ""}>
                Dismiss Match
              </button>`
            : ""
        }
      </div>
    </div>

    <div class="case-grid">
      <div class="case-stack">
        <!-- STAGE 1: FORENSIC MATCH COMPARISON -->
        <section class="card">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:14px;flex-wrap:wrap;margin-bottom:16px;">
            <div style="display:flex;align-items:center;gap:14px;">
              ${renderConfidenceRing(mc.confidenceScore)}
              <div>
                <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
                  <span class="mono-label">STAGE 01 &bull; FORENSIC MATCH</span>
                  <span class="badge ${statusBadgeClass(mc.status)}">${escapeHtml(statusLabel(mc.status))}</span>
                </div>
                <h2 style="font-size:20px;margin-top:4px;">${escapeHtml(mc.lostItemTitle)}</h2>
              </div>
            </div>
            <span class="badge">${escapeHtml(categoryLabel(mc.category))}</span>
          </div>

          <div class="compare-pair" style="margin-bottom:16px;">
            <div class="compare-box">
              <div style="display:flex;align-items:center;justify-content:space-between;">
                <span class="badge badge-lost">LOST REPORT</span>
                <span class="mono" style="font-size:11px;color:var(--muted);">${escapeHtml(mc.lostReportId.slice(0, 8))}</span>
              </div>
              <div style="display:flex;gap:10px;align-items:center;margin-top:6px;">
                ${lostReport ? renderThumbnail(lostReport) : ""}
                <div style="min-width:0;">
                  <div style="font-weight:600;">${escapeHtml(mc.lostItemTitle)}</div>
                  <div style="font-size:12px;color:var(--muted);">${escapeHtml(mc.lostLocation)}</div>
                  ${lostReport?.primaryColor ? `<div style="font-size:12px;color:var(--muted);">Color: ${escapeHtml(lostReport.primaryColor)}</div>` : ""}
                </div>
              </div>
            </div>

            <div class="compare-box">
              <div style="display:flex;align-items:center;justify-content:space-between;">
                <span class="badge badge-found">FOUND REPORT</span>
                <span class="mono" style="font-size:11px;color:var(--muted);">${escapeHtml(mc.foundReportId.slice(0, 8))}</span>
              </div>
              <div style="display:flex;gap:10px;align-items:center;margin-top:6px;">
                ${foundReport ? renderThumbnail(foundReport) : ""}
                <div style="min-width:0;">
                  <div style="font-weight:600;">${escapeHtml(mc.foundItemTitle)}</div>
                  <div style="font-size:12px;color:var(--muted);">${escapeHtml(mc.foundLocation)}</div>
                  ${foundReport?.primaryColor ? `<div style="font-size:12px;color:var(--muted);">Color: ${escapeHtml(foundReport.primaryColor)}</div>` : ""}
                </div>
              </div>
            </div>
          </div>

          <p style="font-size:13.5px;color:var(--fg-secondary);margin-bottom:14px;">
            <strong>AI Forensic Rationale:</strong> ${escapeHtml(mc.aiMatchReasoning)}
          </p>

          <div class="dimension-bars" style="margin-bottom:14px;">
            ${dimensions
              .map(
                (d) => `
              <div class="dim-item">
                <div class="dim-head">
                  <span style="color:var(--muted);">${escapeHtml(d.label)}</span>
                  <span class="mono" style="font-weight:600;">${d.score}%</span>
                </div>
                <div class="dim-track">
                  <div class="dim-fill" style="width:${d.score}%;"></div>
                </div>
              </div>
            `
              )
              .join("")}
          </div>

          ${
            (mc.matchedAttributes || []).length
              ? `<div class="tag-row">${mc.matchedAttributes.map((a) => `<span class="tag-chip">${escapeHtml(a)}</span>`).join("")}</div>`
              : ""
          }
        </section>

        <!-- STAGE 2: ZERO-TRUST OWNERSHIP VERIFICATION -->
        <section class="card">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-bottom:14px;">
            <div>
              <span class="mono-label">STAGE 02 &bull; ZERO-TRUST OWNERSHIP JUDGE</span>
              <h3 style="font-size:17px;margin-top:4px;">Verify Claimed Ownership</h3>
            </div>
            <span class="badge ${statusBadgeClass(mc.verificationVerdict)}">
              ${escapeHtml(mc.verificationVerdict || "PENDING")}${mc.verificationAiScore ? ` (${mc.verificationAiScore}%)` : ""}
            </span>
          </div>

          ${
            isVerified && mc.handoffCode
              ? `
            <div class="pin-box" style="margin-bottom:14px;">
              <div>
                <div class="mono-label" style="color:var(--found);">VERIFIED RECOVERY HANDOFF PIN</div>
                <div class="pin-code">${escapeHtml(mc.handoffCode)}</div>
                <div style="font-size:12px;color:var(--muted);margin-top:2px;">Present this PIN at the staffed campus handoff desk.</div>
              </div>
              <button type="button" class="btn btn-secondary btn-sm" data-action="copy-pin" data-pin="${escapeHtml(mc.handoffCode)}">
                ${ICONS.copy}<span>Copy PIN</span>
              </button>
            </div>
          `
              : ""
          }

          ${
            mc.verificationAiFeedback
              ? `
            <div class="banner ${isVerified ? "banner-success" : "banner-warn"}" style="margin-bottom:14px;">
              <span><strong>AI Judge Verdict:</strong> ${escapeHtml(mc.verificationAiFeedback)}</span>
            </div>
          `
              : ""
          }

          ${
            state.verifyState?.status === "error"
              ? `<div class="banner banner-error" style="margin-bottom:14px;"><span>${escapeHtml(state.verifyState.message)}</span></div>`
              : ""
          }

          <form data-submit="verification-form" style="display:flex;flex-direction:column;gap:12px;">
            ${questions
              .map((q, idx) => {
                const draftVal =
                  state.verificationDraft[idx] !== undefined
                    ? state.verificationDraft[idx]
                    : (mc.verificationAnswers && mc.verificationAnswers[idx]) || "";
                return `
                <div class="field">
                  <label for="verify-q-${idx}">Q${idx + 1}. ${escapeHtml(q)}</label>
                  <input
                    id="verify-q-${idx}"
                    type="text"
                    class="input"
                    placeholder="Provide specific proof only the owner would know..."
                    value="${escapeHtml(draftVal)}"
                    data-verify-idx="${idx}"
                    ${isVerified || isTerminal ? "disabled" : ""}
                    required
                  />
                </div>
              `;
              })
              .join("")}

            ${
              !isVerified && !isTerminal
                ? `
              <div style="display:flex;justify-content:flex-end;">
                <button type="submit" class="btn btn-primary" ${state.verifyState?.status === "loading" ? "disabled" : ""}>
                  ${
                    state.verifyState?.status === "loading"
                      ? `<span class="spinner spinner-sm" aria-hidden="true"></span><span>Evaluating Ownership...</span>`
                      : `${ICONS.shield}<span>Submit to AI Ownership Judge</span>`
                  }
                </button>
              </div>
            `
                : ""
            }
          </form>
        </section>

        <!-- STAGE 3: COORDINATED SAFE RECOVERY HUB -->
        <section class="card">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-bottom:14px;">
            <div>
              <span class="mono-label">STAGE 03 &bull; RECOVERY COORDINATION HUB</span>
              <h3 style="font-size:17px;margin-top:4px;">AI Coordinator, Safe Handoff &amp; Live Chat</h3>
            </div>
            <button
              type="button"
              class="btn btn-accent btn-sm"
              data-action="request-coordinator"
              ${state.coordinatorState?.status === "loading" || isTerminal ? "disabled" : ""}
            >
              ${
                state.coordinatorState?.status === "loading"
                  ? `<span class="spinner spinner-sm" aria-hidden="true"></span><span>Drafting Plan...</span>`
                  : `${ICONS.matches}<span>AI Handoff Plan</span>`
              }
            </button>
          </div>

          ${
            state.coordinatorState?.status === "error"
              ? `<div class="banner banner-error" style="margin-bottom:12px;"><span>${escapeHtml(state.coordinatorState.message)}</span></div>`
              : ""
          }

          ${
            state.coordinatorAdvice
              ? `
            <div style="padding:14px;border-radius:12px;background:var(--accent-soft);border:1px solid var(--accent-border);margin-bottom:16px;">
              <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:6px;">
                <span class="mono-label" style="color:var(--accent);">AI RECOVERY COORDINATOR BRIEF</span>
                ${
                  !isTerminal && state.coordinatorState?.status !== "loading"
                    ? `<button type="button" class="btn btn-secondary btn-sm" data-action="post-coordinator-brief">Post to Chat</button>`
                    : ""
                }
              </div>
              <p id="coordinator-stream-text" style="white-space:pre-wrap;font-size:13px;">${escapeHtml(state.coordinatorAdvice)}</p>
            </div>
          `
              : ""
          }

          <form data-submit="handoff-form" style="display:flex;flex-direction:column;gap:12px;padding-bottom:16px;margin-bottom:16px;border-bottom:1px solid var(--border);">
            <div class="form-grid-2">
              <div class="field">
                <label for="handoff-spot">Staffed Campus Desk</label>
                <select id="handoff-spot" class="select" data-change="handoff-location" ${isTerminal ? "disabled" : ""}>
                  ${SAFE_HANDOFF_SPOTS.map(
                    (spot) =>
                      `<option value="${escapeHtml(spot)}" ${selectedSpot === spot ? "selected" : ""}>${escapeHtml(spot)}</option>`
                  ).join("")}
                </select>
              </div>
              <div class="field">
                <label for="handoff-slot">Preferred Window</label>
                <select id="handoff-slot" class="select" data-change="handoff-slot" ${isTerminal ? "disabled" : ""}>
                  ${HANDOFF_TIME_SLOTS.map(
                    (slot) =>
                      `<option value="${escapeHtml(slot)}" ${selectedSlot === slot ? "selected" : ""}>${escapeHtml(slot)}</option>`
                  ).join("")}
                </select>
              </div>
            </div>
            ${
              !isTerminal
                ? `
              <div style="display:flex;justify-content:flex-end;gap:10px;flex-wrap:wrap;">
                <button type="submit" class="btn btn-secondary btn-sm" ${state.caseActionBusy ? "disabled" : ""}>
                  Schedule Safe Handoff
                </button>
                <button type="button" class="btn btn-success btn-sm" data-action="confirm-recovered" ${state.caseActionBusy ? "disabled" : ""}>
                  Confirm Item Recovered
                </button>
              </div>
            `
                : ""
            }
          </form>

          <div>
            <div class="mono-label" style="margin-bottom:10px;">PARTICIPANT RECOVERY THREAD (${state.messages.length})</div>
            <div class="chat-feed" id="case-chat-feed">
              ${
                state.messages.length
                  ? state.messages
                      .map((m) => {
                        const isAi = m.senderRole === "AI_AGENT";
                        const isMine = !isAi && m.senderUid === state.user?.uid;
                        const cls = isAi ? "ai" : isMine ? "mine" : "";
                        return `
                        <div class="chat-msg ${cls}">
                          <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:4px;">
                            <strong style="font-size:12px;">${escapeHtml(m.senderAlias || (isAi ? "AI Recovery Coordinator" : "Student"))}</strong>
                            <span class="mono" style="font-size:11px;color:var(--muted);">${escapeHtml(formatTimestamp(m.createdAt))}</span>
                          </div>
                          <p style="font-size:13px;white-space:pre-wrap;">${escapeHtml(m.text)}</p>
                        </div>
                      `;
                      })
                      .join("")
                  : `<div style="font-size:13px;color:var(--muted);padding:12px 0;">No messages yet. Coordinate arrival timing or post the AI handoff plan above.</div>`
              }
            </div>

            ${
              !isTerminal
                ? `
              <form class="chat-form" data-submit="chat-form" style="margin-top:12px;">
                <input
                  id="case-chat-input"
                  type="text"
                  class="input"
                  placeholder="Message the matched student about pickup..."
                  value="${escapeHtml(state.chatDraft)}"
                  data-input="chat-draft"
                  maxlength="1200"
                  required
                />
                <button type="submit" class="btn btn-primary" ${state.chatBusy ? "disabled" : ""}>Send</button>
              </form>
            `
                : ""
            }
          </div>
        </section>
      </div>

      <!-- RIGHT COLUMN: VERTICAL AUDIT TIMELINE & CASE METADATA -->
      <aside class="case-stack">
        <section class="card">
          <span class="mono-label">CHAIN-OF-CUSTODY AUDIT</span>
          <h3 style="font-size:16px;margin:4px 0 16px;">Case Lifecycle Timeline</h3>
          <div class="timeline">
            ${timelineSteps
              .map(
                (step) => `
              <div class="timeline-step ${step.state}">
                <span class="timeline-dot" aria-hidden="true"></span>
                <div style="font-weight:600;font-size:13px;">${escapeHtml(step.title)}</div>
                <div style="font-size:12px;color:var(--muted);">${escapeHtml(step.detail)}</div>
              </div>
            `
              )
              .join("")}
          </div>
        </section>

        <section class="card">
          <span class="mono-label">CASE TELEMETRY</span>
          <div style="display:flex;flex-direction:column;gap:10px;margin-top:12px;font-size:12.5px;">
            <div style="display:flex;justify-content:space-between;gap:8px;">
              <span style="color:var(--muted);">Case ID</span>
              <span class="mono">${escapeHtml(mc.id.slice(0, 12))}</span>
            </div>
            <div style="display:flex;justify-content:space-between;gap:8px;">
              <span style="color:var(--muted);">Participants</span>
              <span class="mono">${(mc.participantUids || []).length} Verified</span>
            </div>
            <div style="display:flex;justify-content:space-between;gap:8px;">
              <span style="color:var(--muted);">Opened</span>
              <span class="mono">${escapeHtml(formatTimestamp(mc.createdAt))}</span>
            </div>
            <div style="display:flex;justify-content:space-between;gap:8px;">
              <span style="color:var(--muted);">Last Update</span>
              <span class="mono">${escapeHtml(formatTimestamp(mc.updatedAt || mc.createdAt))}</span>
            </div>
          </div>
        </section>
      </aside>
    </div>
  `;
}

// ============================================================================
// 6. Alerts Inbox & Profile Dossier
// ============================================================================

function renderAlertsView(state) {
  const unread = state.notifications.filter((n) => !n.seen).length;

  return `
    <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:12px;">
      <div>
        <h2 style="font-size:18px;">Recovery Alerts Inbox</h2>
        <p style="font-size:13px;color:var(--muted);margin-top:3px;">
          Real-time notifications for AI matches, ownership verdicts, and confirmed recoveries.
        </p>
      </div>
      ${
        unread > 0
          ? `<button type="button" class="btn btn-secondary btn-sm" data-action="mark-all-alerts-read">Mark All Read (${unread})</button>`
          : `<span class="mono-label">ALL CAUGHT UP</span>`
      }
    </div>

    ${
      !state.notifications.length
        ? `
      <div class="empty-state">
        <h3>No alerts yet</h3>
        <p>When Gemini discovers a potential match or verifies ownership, notifications will appear here in real time.</p>
      </div>
    `
        : `
      <div style="display:flex;flex-direction:column;gap:12px;">
        ${state.notifications
          .map(
            (n) => `
          <article
            class="card card-interactive alert-card ${!n.seen ? "unread" : ""}"
            data-action="open-alert"
            data-alert-id="${escapeHtml(n.id)}"
            data-case-id="${escapeHtml(n.relatedCaseId || "")}"
            tabindex="0"
            role="button"
          >
            <div style="display:flex;gap:12px;align-items:flex-start;">
              ${!n.seen ? `<span class="unread-dot" aria-label="Unread"></span>` : `<span style="width:8px;"></span>`}
              <div>
                <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:4px;">
                  <strong style="font-size:14px;">${escapeHtml(n.title)}</strong>
                  <span class="badge">${escapeHtml(n.alertType || "UPDATE")}</span>
                </div>
                <p style="font-size:13px;color:var(--fg-secondary);">${escapeHtml(n.body)}</p>
              </div>
            </div>
            <span class="mono" style="font-size:11px;color:var(--muted);white-space:nowrap;">${escapeHtml(formatTimestamp(n.createdAt))}</span>
          </article>
        `
          )
          .join("")}
      </div>
    `
    }
  `;
}

function renderProfileView(state) {
  const uid = state.user?.uid;
  const myReports = state.reports.filter((r) => r.reporterUid === uid);
  const myRecoveries = state.matchCases.filter((c) => c.status === "RECOVERED").length;
  const themeLabel = state.theme === "dark" ? "Switch to Light Mode" : "Switch to Dark Mode";

  return `
    <section class="card" style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:18px;">
      <div style="display:flex;align-items:center;gap:16px;">
        <div class="avatar-circle" style="width:52px;height:52px;font-size:18px;">
          ${escapeHtml(userInitials(state.user?.displayName, state.user?.email))}
        </div>
        <div>
          <span class="mono-label">VERIFIED CAMPUS ACCOUNT</span>
          <h2 style="font-size:22px;margin-top:2px;">${escapeHtml(state.user?.displayName || "Campus Student")}</h2>
          <div style="color:var(--muted);font-size:13px;">${escapeHtml(state.user?.email || "")} &bull; ${escapeHtml(state.profile?.campusAffiliation || "Main Campus")}</div>
        </div>
      </div>

      <div style="display:flex;gap:10px;flex-wrap:wrap;">
        <button type="button" class="btn btn-secondary btn-sm" data-action="toggle-theme">${themeLabel}</button>
        <button type="button" class="btn btn-secondary btn-sm" data-action="open-inspector">${ICONS.shield}<span>Deployment Status</span></button>
        <button type="button" class="btn btn-danger btn-sm" data-action="sign-out">Sign Out</button>
      </div>
    </section>

    <section class="kpi-grid" style="grid-template-columns:repeat(3,minmax(0,1fr));">
      <div class="kpi-card">
        <span class="mono-label">MY SUBMISSIONS</span>
        <div class="kpi-value">${myReports.length}</div>
        <div class="kpi-sub">Active &amp; historical reports</div>
      </div>
      <div class="kpi-card">
        <span class="mono-label">MATCH INVESTIGATIONS</span>
        <div class="kpi-value" style="color:var(--accent);">${state.matchCases.length}</div>
        <div class="kpi-sub">Linked to your account</div>
      </div>
      <div class="kpi-card">
        <span class="mono-label">SUCCESSFUL RECOVERIES</span>
        <div class="kpi-value" style="color:var(--found);">${myRecoveries}</div>
        <div class="kpi-sub">Verified handoffs closed</div>
      </div>
    </section>

    <section class="card">
      <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:14px;">
        <h3 style="font-size:16px;">My Campus Reports (${myReports.length})</h3>
        <button type="button" class="btn btn-primary btn-sm" data-action="open-composer" data-report-type="LOST">
          ${ICONS.plus}<span>New Report</span>
        </button>
      </div>

      ${
        !myReports.length
          ? `<p style="color:var(--muted);font-size:13px;">You haven't filed any Lost or Found reports yet.</p>`
          : `
        <div class="table-wrap">
          <table class="audit-table">
            <thead>
              <tr>
                <th>Type</th>
                <th>Title</th>
                <th>Location</th>
                <th>Status</th>
                <th>Logged</th>
                <th>Manage</th>
              </tr>
            </thead>
            <tbody>
              ${myReports
                .map(
                  (r) => `
                <tr>
                  <td><span class="badge ${statusBadgeClass(r.reportType)}">${escapeHtml(r.reportType)}</span></td>
                  <td><strong>${escapeHtml(r.title)}</strong></td>
                  <td>${escapeHtml(r.campusLocation)} (${escapeHtml(r.buildingZone)})</td>
                  <td><span class="badge ${statusBadgeClass(r.status)}">${escapeHtml(statusLabel(r.status))}</span></td>
                  <td class="mono" style="font-size:12px;">${escapeHtml(formatTimestamp(r.createdAt))}</td>
                  <td style="display:flex;gap:8px;">
                    <button type="button" class="btn btn-accent btn-sm" data-action="scan-report" data-report-id="${escapeHtml(r.id)}">AI Scan</button>
                    <button type="button" class="btn btn-danger btn-sm" data-action="delete-report" data-report-id="${escapeHtml(r.id)}">Delete</button>
                  </td>
                </tr>
              `
                )
                .join("")}
            </tbody>
          </table>
        </div>
      `
      }
    </section>
  `;
}

// ============================================================================
// 7. Slide-Over Modals: Report Composer & Deployment Readiness Inspector
// ============================================================================

export function renderReportComposerDrawer(state) {
  const d = state.composerDraft;
  const vision = state.visionState;

  return `
    <div class="drawer" role="document">
      <div class="drawer-head">
        <div>
          <span class="mono-label">MULTIMODAL INTAKE &bull; VISION AI</span>
          <h2 style="font-size:19px;margin-top:3px;">File Campus Report</h2>
        </div>
        <button type="button" class="btn btn-ghost btn-sm" data-action="close-modal" aria-label="Close composer">${ICONS.close}</button>
      </div>

      <form id="composer-form" class="drawer-body" data-submit="composer-form">
        <div class="segmented" style="width:100%;">
          <button type="button" class="seg-btn ${d.reportType === "LOST" ? "active" : ""}" style="flex:1;" data-action="composer-type" data-value="LOST">Lost Item</button>
          <button type="button" class="seg-btn ${d.reportType === "FOUND" ? "active" : ""}" style="flex:1;" data-action="composer-type" data-value="FOUND">Found Item</button>
        </div>

        <div class="field">
          <label>Evidence Photograph (Optional — Enables Vision AI Autofill)</label>
          <div id="photo-dropzone" class="dropzone" data-action="trigger-photo-input" tabindex="0" role="button">
            ${
              d.previewDataUrl
                ? `<img src="${d.previewDataUrl}" alt="Selected item preview" />`
                : `${ICONS.upload}<div><strong>Click or drag &amp; drop a photo</strong></div><div style="font-size:12px;color:var(--muted);">JPEG / PNG &bull; Auto-compressed to &le;170KB for cross-device Firestore sync</div>`
            }
          </div>
          <input id="photo-file-input" type="file" accept="image/*" class="hidden" />

          <div style="display:flex;gap:8px;flex-wrap:wrap;margin-top:4px;">
            <button
              type="button"
              class="btn btn-accent btn-sm"
              data-action="run-vision-ai"
              ${vision.status === "loading" || (!d.aiBase64 && !d.description.trim()) ? "disabled" : ""}
            >
              ${
                vision.status === "loading"
                  ? `<span class="spinner spinner-sm" aria-hidden="true"></span><span>Analyzing with Vision AI...</span>`
                  : `${ICONS.matches}<span>Analyze Photo / Notes with Vision AI</span>`
              }
            </button>
            ${
              d.previewDataUrl
                ? `<button type="button" class="btn btn-ghost btn-sm" data-action="clear-composer-photo">Remove Photo</button>`
                : ""
            }
          </div>
        </div>

        ${
          vision.status === "error"
            ? `<div class="banner banner-error"><span>${escapeHtml(vision.message)}</span></div>`
            : vision.status === "success"
              ? `<div class="banner banner-success"><span>${escapeHtml(vision.message)}</span></div>`
              : ""
        }

        ${
          state.composerError
            ? `<div class="banner banner-error" role="alert"><span>${escapeHtml(state.composerError)}</span></div>`
            : ""
        }

        <div class="form-grid-2">
          <div class="field">
            <label for="cmp-title">Item Title *</label>
            <input id="cmp-title" class="input" data-composer="title" value="${escapeHtml(d.title)}" placeholder="e.g. Silver MacBook Air 13" minlength="2" maxlength="120" required />
          </div>
          <div class="field">
            <label for="cmp-category">Category *</label>
            <select id="cmp-category" class="select" data-composer="category">
              ${ITEM_CATEGORIES.map(
                (c) => `<option value="${c.id}" ${d.category === c.id ? "selected" : ""}>${escapeHtml(c.label)}</option>`
              ).join("")}
            </select>
          </div>
        </div>

        <div class="field">
          <label for="cmp-desc">Detailed Description *</label>
          <textarea id="cmp-desc" class="textarea" data-composer="description" placeholder="Include brand, case, contents, stickers, or condition..." minlength="4" maxlength="1500" required>${escapeHtml(d.description)}</textarea>
        </div>

        <div class="form-grid-2">
          <div class="field">
            <label for="cmp-color">Primary Color *</label>
            <input id="cmp-color" class="input" data-composer="primaryColor" value="${escapeHtml(d.primaryColor)}" placeholder="e.g. Midnight Blue" maxlength="50" required />
          </div>
          <div class="field">
            <label for="cmp-color2">Secondary Color / Finish</label>
            <input id="cmp-color2" class="input" data-composer="secondaryColors" value="${escapeHtml(d.secondaryColors)}" placeholder="e.g. Matte Aluminum" maxlength="80" />
          </div>
        </div>

        <div class="field">
          <label for="cmp-marks">Distinctive Marks / Hidden Traits</label>
          <input id="cmp-marks" class="input" data-composer="distinctiveMarks" value="${escapeHtml(d.distinctiveMarks)}" placeholder="Scratches, stickers, keychains (used by AI Ownership Judge)" maxlength="500" />
        </div>

        <div class="form-grid-2">
          <div class="field">
            <label for="cmp-zone">Campus Zone *</label>
            <select id="cmp-zone" class="select" data-composer="buildingZone">
              ${CAMPUS_ZONES.map(
                (z) => `<option value="${escapeHtml(z)}" ${d.buildingZone === z ? "selected" : ""}>${escapeHtml(z)}</option>`
              ).join("")}
            </select>
          </div>
          <div class="field">
            <label for="cmp-location">Exact Location *</label>
            <input id="cmp-location" class="input" data-composer="campusLocation" value="${escapeHtml(d.campusLocation)}" placeholder="e.g. 2nd Floor Study Table B4" minlength="2" maxlength="140" required />
          </div>
        </div>

        <div class="field">
          <label for="cmp-time">When Lost / Found</label>
          <input id="cmp-time" class="input" data-composer="eventTimeLabel" value="${escapeHtml(d.eventTimeLabel)}" placeholder="e.g. Today around 2:30 PM" maxlength="80" />
        </div>

        ${
          (d.aiTags || []).length
            ? `
          <div class="field">
            <label>AI Extracted Forensic Tags</label>
            <div class="tag-row">${d.aiTags.map((t) => `<span class="tag-chip">#${escapeHtml(t)}</span>`).join("")}</div>
          </div>
        `
            : ""
        }
      </form>

      <div class="drawer-foot">
        <button type="button" class="btn btn-ghost" data-action="close-modal">Cancel</button>
        <button type="submit" form="composer-form" class="btn btn-primary" ${state.composerBusy ? "disabled" : ""}>
          ${
            state.composerBusy
              ? `<span class="spinner spinner-sm" aria-hidden="true"></span><span>Publishing &amp; Scanning...</span>`
              : `Publish Report &amp; Auto-Scan`
          }
        </button>
      </div>
    </div>
  `;
}

export function renderDeploymentInspectorDrawer(state) {
  const cfg = state.firebaseConfig;
  const appIdReady = isWebAppIdConfigured(cfg);

  return `
    <div class="drawer" role="document">
      <div class="drawer-head">
        <div>
          <span class="mono-label">BACKEND &amp; HOSTING DIAGNOSTICS</span>
          <h2 style="font-size:19px;margin-top:3px;">Deployment Readiness Inspector</h2>
        </div>
        <button type="button" class="btn btn-ghost btn-sm" data-action="close-modal" aria-label="Close inspector">${ICONS.close}</button>
      </div>

      <div class="drawer-body">
        <div class="card" style="padding:14px;display:flex;flex-direction:column;gap:10px;background:var(--bg);">
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <span class="mono-label">FIREBASE PROJECT</span>
            <span class="mono" style="font-size:12px;">${escapeHtml(cfg.projectId)}</span>
          </div>
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <span class="mono-label">NAMED FIRESTORE DB</span>
            <span class="badge badge-found">CONNECTED</span>
          </div>
          <div style="font-size:11px;color:var(--muted);word-break:break-all;" class="mono">${escapeHtml(cfg.databaseId)}</div>
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <span class="mono-label">WEB APP ID</span>
            <span class="badge ${appIdReady ? "badge-found" : "badge-pending"}">${appIdReady ? "CONFIGURED" : "ACTION NEEDED"}</span>
          </div>
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <span class="mono-label">AUTH SESSION</span>
            <span class="badge ${state.user ? "badge-found" : "badge-open"}">${state.user ? "SIGNED IN" : "SIGNED OUT"}</span>
          </div>
        </div>

        <div class="banner banner-info">
          <div style="font-size:12.5px;line-height:1.5;">
            <strong>One-Time Hosting Checklist:</strong><br/>
            1. In Firebase Console (&rarr; Project Settings &rarr; Your apps), register a <strong>Web App</strong>.<br/>
            2. Add your hosting domain under <strong>Authentication &rarr; Settings &rarr; Authorized domains</strong>.<br/>
            3. Paste the Web <span class="mono">appId</span> into <span class="mono">web/js/firebase-config.js</span> (or test locally below) and run <span class="mono">firebase deploy --only hosting</span>.
          </div>
        </div>

        <form id="inspector-form" data-submit="inspector-form" style="display:flex;flex-direction:column;gap:12px;">
          <div class="field">
            <label for="cfg-appid">Web App ID Override (Local Browser Test)</label>
            <input id="cfg-appid" class="input mono" name="appId" value="${escapeHtml(cfg.appId || "")}" placeholder="1:447546033299:web:xxxxxxxxxxxx" />
          </div>
          <div class="field">
            <label for="cfg-apikey">Web API Key Override (Optional)</label>
            <input id="cfg-apikey" class="input mono" name="apiKey" value="${escapeHtml(cfg.apiKey || "")}" />
          </div>
          <div class="field">
            <label for="cfg-recaptcha">reCAPTCHA Enterprise Site Key (Optional App Check)</label>
            <input id="cfg-recaptcha" class="input mono" name="recaptchaSiteKey" value="${escapeHtml(cfg.recaptchaSiteKey || "")}" placeholder="6Lc..." />
          </div>
        </form>
      </div>

      <div class="drawer-foot">
        <button type="button" class="btn btn-ghost btn-sm" data-action="clear-config-override">Reset Defaults</button>
        <button type="submit" form="inspector-form" class="btn btn-primary btn-sm">Save &amp; Reload</button>
      </div>
    </div>
  `;
}

// ============================================================================
// 8. Printable Chain-of-Custody Recovery Certificate
// ============================================================================

export function renderPrintCertificate(mc, lostReport, foundReport, user) {
  if (!mc) return "";
  const issuedAt = new Date().toLocaleString();
  return `
    <div class="cert-frame">
      <div class="cert-header">
        <div>
          <div style="font-size:11px;letter-spacing:0.08em;text-transform:uppercase;color:#52525b;">LOST &amp; FOUND DETECTIVE &bull; CAMPUS RECOVERY RECORD</div>
          <h1 style="font-size:24px;margin-top:6px;">Chain-of-Custody Recovery Certificate</h1>
        </div>
        <div style="text-align:right;font-family:'JetBrains Mono',monospace;font-size:12px;">
          <div>CASE: ${escapeHtml(mc.id)}</div>
          <div>PIN: <strong>${escapeHtml(mc.handoffCode || "PENDING")}</strong></div>
          <div>ISSUED: ${escapeHtml(issuedAt)}</div>
        </div>
      </div>

      <div class="cert-grid">
        <div class="cert-field">
          <div style="font-size:11px;text-transform:uppercase;color:#52525b;">Lost Item Record</div>
          <div style="font-weight:700;font-size:15px;margin-top:4px;">${escapeHtml(mc.lostItemTitle)}</div>
          <div style="font-size:12px;margin-top:4px;">Location: ${escapeHtml(mc.lostLocation)}</div>
          ${lostReport?.primaryColor ? `<div style="font-size:12px;">Color: ${escapeHtml(lostReport.primaryColor)}</div>` : ""}
        </div>

        <div class="cert-field">
          <div style="font-size:11px;text-transform:uppercase;color:#52525b;">Found Item Record</div>
          <div style="font-weight:700;font-size:15px;margin-top:4px;">${escapeHtml(mc.foundItemTitle)}</div>
          <div style="font-size:12px;margin-top:4px;">Location: ${escapeHtml(mc.foundLocation)}</div>
          ${foundReport?.primaryColor ? `<div style="font-size:12px;">Color: ${escapeHtml(foundReport.primaryColor)}</div>` : ""}
        </div>

        <div class="cert-field">
          <div style="font-size:11px;text-transform:uppercase;color:#52525b;">AI Verification Audit</div>
          <div style="font-size:13px;margin-top:4px;">Match Confidence: <strong>${mc.confidenceScore}%</strong></div>
          <div style="font-size:13px;">Ownership Verdict: <strong>${escapeHtml(mc.verificationVerdict)} (${mc.verificationAiScore || 0}%)</strong></div>
          <div style="font-size:12px;margin-top:4px;">${escapeHtml(mc.verificationAiFeedback || "")}</div>
        </div>

        <div class="cert-field">
          <div style="font-size:11px;text-transform:uppercase;color:#52525b;">Handoff Logistics</div>
          <div style="font-size:13px;margin-top:4px;">Desk: <strong>${escapeHtml(mc.handoffLocation || "Campus Security Front Desk")}</strong></div>
          <div style="font-size:13px;">Window: ${escapeHtml(mc.handoffTimeSlot || "Scheduled in console")}</div>
          <div style="font-size:12px;margin-top:4px;">Printed By: ${escapeHtml(user?.displayName || user?.email || "Verified Student")}</div>
        </div>
      </div>

      <div class="cert-sigs">
        <div class="cert-sig-line">Claimant / Owner Signature &amp; Student ID</div>
        <div class="cert-sig-line">Finder / Campus Desk Attendant Signature</div>
      </div>
    </div>
  `;
}
