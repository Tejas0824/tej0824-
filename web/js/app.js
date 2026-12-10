import {
  loadEffectiveFirebaseConfig,
  saveLocalFirebaseOverride,
  clearLocalFirebaseOverride
} from "./firebase-config.js";
import {
  initFirebaseClient,
  getFirebaseClients,
  subscribeAuth,
  signInWithGoogle,
  signOutGoogle,
  ensureUserProfile,
  observeUserProfile,
  observeCampusReports,
  observeMatchCases,
  observeNotifications,
  observeRecoveryMessages,
  createCampusReport,
  updateReportStatus,
  deleteCampusReport,
  createMatchCase,
  submitVerificationOutcome,
  scheduleHandoff,
  completeOrDismissCase,
  sendRecoveryMessage,
  createUserNotification,
  markNotificationSeen,
  CAMPUS_ZONES,
  SAFE_HANDOFF_SPOTS,
  HANDOFF_TIME_SLOTS
} from "./firebase-service.js";
import {
  analyzeItemPhoto,
  discoverMatches,
  judgeOwnership,
  streamRecoveryPlan,
  compressPhotoForWeb
} from "./ai-agents.js";
import {
  renderAuthGate,
  renderWorkspace,
  renderRadarResults,
  renderReportComposerDrawer,
  renderDeploymentInspectorDrawer,
  renderPrintCertificate
} from "./ui-views.js";

// ============================================================================
// Centralized Reactive Application State
// ============================================================================

const THEME_STORAGE_KEY = "lfd_web_theme_v1";

function createDefaultComposerDraft(reportType = "LOST") {
  return {
    reportType,
    title: "",
    category: "ELECTRONICS",
    description: "",
    primaryColor: "",
    secondaryColors: "",
    distinctiveMarks: "",
    buildingZone: CAMPUS_ZONES[0],
    campusLocation: "",
    eventTimeLabel: "Today",
    aiVisualSummary: "",
    aiTags: [],
    previewDataUrl: "",
    aiBase64: "",
    thumbnailBase64: null,
    mimeType: "image/jpeg"
  };
}

const state = {
  authReady: false,
  authBusy: false,
  authError: "",
  user: null,
  profile: null,
  firebaseConfig: loadEffectiveFirebaseConfig(),

  theme: localStorage.getItem(THEME_STORAGE_KEY) || "dark",
  activeTab: "radar",
  selectedCaseId: null,
  modal: null, // null | "composer" | "inspector"

  radarFilter: "ALL",
  categoryFilter: "ALL",
  zoneFilter: "ALL",
  searchQuery: "",
  viewMode: "grid",

  reports: [],
  matchCases: [],
  notifications: [],
  messages: [],
  dataError: "",

  composerDraft: createDefaultComposerDraft("LOST"),
  composerBusy: false,
  composerError: "",
  visionState: { status: "idle", message: "" },
  scanState: { status: "idle", message: "", reportId: null, createdCount: 0 },

  verificationDraft: {},
  verifyState: { status: "idle", message: "" },
  handoffDraft: { location: SAFE_HANDOFF_SPOTS[0], timeSlot: HANDOFF_TIME_SLOTS[0] },
  coordinatorState: { status: "idle", message: "" },
  coordinatorAdvice: "",
  chatDraft: "",
  chatBusy: false,
  caseActionBusy: false
};

const appRoot = document.getElementById("app-root");
const modalRoot = document.getElementById("modal-root");
const printRoot = document.getElementById("print-certificate");
const toastRoot = document.getElementById("toast-root");

let unsubProfile = null;
let unsubReports = null;
let unsubMatches = null;
let unsubNotifications = null;
let unsubMessages = null;

// ============================================================================
// Theme, Toasts & Render Orchestration
// ============================================================================

function applyTheme(theme) {
  state.theme = theme === "light" ? "light" : "dark";
  document.documentElement.setAttribute("data-theme", state.theme);
  try {
    localStorage.setItem(THEME_STORAGE_KEY, state.theme);
  } catch {
    // Ignore storage quota issues
  }
}

function showToast(message) {
  if (!toastRoot) return;
  const el = document.createElement("div");
  el.className = "toast";
  el.textContent = message;
  toastRoot.appendChild(el);
  setTimeout(() => {
    el.remove();
  }, 3800);
}

function captureFocus() {
  const active = document.activeElement;
  if (!active || !active.id) return null;
  if (!["INPUT", "TEXTAREA", "SELECT"].includes(active.tagName)) return null;
  return {
    id: active.id,
    start: typeof active.selectionStart === "number" ? active.selectionStart : null,
    end: typeof active.selectionEnd === "number" ? active.selectionEnd : null
  };
}

function restoreFocus(snapshot) {
  if (!snapshot) return;
  const el = document.getElementById(snapshot.id);
  if (!el) return;
  el.focus({ preventScroll: true });
  if (snapshot.start !== null && typeof el.setSelectionRange === "function") {
    try {
      el.setSelectionRange(snapshot.start, snapshot.end ?? snapshot.start);
    } catch {
      // Some input types (e.g., search in some browsers) may ignore selection range
    }
  }
}

function renderApp() {
  if (!state.authReady) return;
  const focusSnap = captureFocus();
  appRoot.innerHTML = state.user ? renderWorkspace(state) : renderAuthGate(state);
  restoreFocus(focusSnap);
}

function renderModal() {
  if (!state.modal) {
    modalRoot.classList.add("hidden");
    modalRoot.innerHTML = "";
    return;
  }
  const focusSnap = captureFocus();
  modalRoot.classList.remove("hidden");
  modalRoot.innerHTML =
    state.modal === "composer"
      ? renderReportComposerDrawer(state)
      : renderDeploymentInspectorDrawer(state);
  restoreFocus(focusSnap);
}

function renderAll() {
  renderApp();
  renderModal();
}

// ============================================================================
// Real-Time Firestore Subscription Lifecycle
// ============================================================================

function detachDataListeners() {
  if (unsubProfile) { unsubProfile(); unsubProfile = null; }
  if (unsubReports) { unsubReports(); unsubReports = null; }
  if (unsubMatches) { unsubMatches(); unsubMatches = null; }
  if (unsubNotifications) { unsubNotifications(); unsubNotifications = null; }
  detachMessagesListener();
}

function detachMessagesListener() {
  if (unsubMessages) {
    unsubMessages();
    unsubMessages = null;
  }
}

function attachUserListeners(user) {
  detachDataListeners();
  state.dataError = "";

  const handleListenerError = (label) => (err) => {
    console.error(`Firestore ${label} listener error:`, err);
    state.dataError = `Cloud sync issue (${label}): ${err?.message || "Permission or network error."}`;
    renderApp();
  };

  unsubProfile = observeUserProfile(
    user.uid,
    (profile) => {
      state.profile = profile;
      if (state.activeTab === "profile") renderApp();
    },
    handleListenerError("profile")
  );

  unsubReports = observeCampusReports(
    (reports) => {
      state.reports = reports;
      renderApp();
    },
    handleListenerError("campus reports")
  );

  unsubMatches = observeMatchCases(
    user.uid,
    (cases) => {
      state.matchCases = cases;
      renderApp();
    },
    handleListenerError("match cases")
  );

  unsubNotifications = observeNotifications(
    user.uid,
    (alerts) => {
      state.notifications = alerts;
      renderApp();
    },
    handleListenerError("notifications")
  );
}

function openCase(caseId) {
  detachMessagesListener();
  state.selectedCaseId = caseId;
  state.activeTab = "matches";
  state.messages = [];
  state.verificationDraft = {};
  state.verifyState = { status: "idle", message: "" };
  state.coordinatorState = { status: "idle", message: "" };
  state.coordinatorAdvice = "";
  state.chatDraft = "";

  const mc = state.matchCases.find((c) => c.id === caseId);
  state.handoffDraft = {
    location: mc?.handoffLocation || SAFE_HANDOFF_SPOTS[0],
    timeSlot: mc?.handoffTimeSlot || HANDOFF_TIME_SLOTS[0]
  };

  if (state.user && caseId) {
    unsubMessages = observeRecoveryMessages(
      caseId,
      state.user.uid,
      (msgs) => {
        state.messages = msgs;
        renderApp();
        const feed = document.getElementById("case-chat-feed");
        if (feed) feed.scrollTop = feed.scrollHeight;
      },
      (err) => {
        console.error("Messages listener error:", err);
      }
    );
  }
  renderApp();
}

function closeCase() {
  detachMessagesListener();
  state.selectedCaseId = null;
  state.messages = [];
  renderApp();
}

// ============================================================================
// AI Workflows & Business Actions
// ============================================================================

function generateRecoveryPin() {
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let code = "";
  const rand = new Uint32Array(6);
  crypto.getRandomValues(rand);
  for (let i = 0; i < 6; i++) {
    code += chars[rand[i] % chars.length];
  }
  return `LFD-${code}`;
}

async function handleSignIn() {
  state.authBusy = true;
  state.authError = "";
  renderApp();
  try {
    await signInWithGoogle();
  } catch (err) {
    console.error("Google Sign-In failed:", err);
    state.authError =
      err?.code === "auth/unauthorized-domain"
        ? "This domain is not yet authorized in Firebase Console -> Authentication -> Authorized domains."
        : err?.message || "Google Sign-In failed. Check your Firebase Web configuration.";
  } finally {
    state.authBusy = false;
    renderApp();
  }
}

async function handleSignOut() {
  detachDataListeners();
  state.selectedCaseId = null;
  state.modal = null;
  state.reports = [];
  state.matchCases = [];
  state.notifications = [];
  state.messages = [];
  await signOutGoogle();
  showToast("Signed out safely.");
}

async function handlePhotoSelected(file) {
  if (!file || !file.type.startsWith("image/")) {
    showToast("Please select a valid image file.");
    return;
  }
  try {
    const processed = await compressPhotoForWeb(file);
    state.composerDraft.previewDataUrl = processed.previewDataUrl;
    state.composerDraft.aiBase64 = processed.aiBase64;
    state.composerDraft.thumbnailBase64 = processed.thumbnailBase64;
    state.composerDraft.mimeType = processed.mimeType;
    state.visionState = { status: "idle", message: "" };
    renderModal();
    showToast("Photo optimized for Vision AI & cloud sync.");
  } catch (err) {
    state.visionState = { status: "error", message: err?.message || "Image processing failed." };
    renderModal();
  }
}

async function handleVisionAnalyze() {
  const { ai } = getFirebaseClients();
  state.visionState = { status: "loading", message: "Inspecting photo and student notes..." };
  renderModal();
  try {
    const result = await analyzeItemPhoto(ai, {
      base64Image: state.composerDraft.aiBase64 || null,
      mimeType: state.composerDraft.mimeType,
      userNotes: state.composerDraft.description,
      reportType: state.composerDraft.reportType
    });

    if (result.suggestedTitle) state.composerDraft.title = result.suggestedTitle;
    if (result.category) state.composerDraft.category = result.category;
    if (result.primaryColor) state.composerDraft.primaryColor = result.primaryColor;
    if (result.secondaryColors) state.composerDraft.secondaryColors = result.secondaryColors;
    if (result.distinctiveMarks) state.composerDraft.distinctiveMarks = result.distinctiveMarks;
    if (result.visualSummary) {
      state.composerDraft.aiVisualSummary = result.visualSummary;
      if (!state.composerDraft.description.trim()) {
        state.composerDraft.description = result.visualSummary;
      }
    }
    state.composerDraft.aiTags = result.tags || [];
    state.visionState = {
      status: "success",
      message: "Vision AI populated forensic attributes. Review and publish."
    };
  } catch (err) {
    console.error("Vision AI error:", err);
    state.visionState = {
      status: "error",
      message: err?.message || "Vision AI could not analyze the image right now."
    };
  }
  renderModal();
}

async function runAiMatchScan(sourceReport) {
  if (!state.user || !sourceReport) return;
  const { ai } = getFirebaseClients();

  const oppositeType = sourceReport.reportType === "LOST" ? "FOUND" : "LOST";
  const candidates = state.reports.filter(
    (r) => r.id !== sourceReport.id && r.reportType === oppositeType && r.status !== "RECOVERED"
  );

  if (!candidates.length) {
    state.scanState = {
      status: "success",
      reportId: sourceReport.id,
      createdCount: 0,
      message: `No open ${oppositeType} reports are on campus yet to compare against "${sourceReport.title}".`
    };
    renderApp();
    return;
  }

  state.scanState = {
    status: "loading",
    reportId: sourceReport.id,
    createdCount: 0,
    message: `Comparing "${sourceReport.title}" against ${candidates.length} opposite-type campus reports...`
  };
  renderApp();

  try {
    const discovered = await discoverMatches(ai, sourceReport, candidates);
    const existingPairs = new Set(
      state.matchCases.map((mc) => `${mc.lostReportId}__${mc.foundReportId}`)
    );

    let createdCount = 0;
    for (const match of discovered) {
      const candidate = candidates.find((c) => c.id === match.candidateReportId);
      if (!candidate) continue;

      const lostReport = sourceReport.reportType === "LOST" ? sourceReport : candidate;
      const foundReport = sourceReport.reportType === "FOUND" ? sourceReport : candidate;
      const pairKey = `${lostReport.id}__${foundReport.id}`;
      if (existingPairs.has(pairKey)) continue;

      const caseId = await createMatchCase(state.user.uid, lostReport, foundReport, match);
      existingPairs.add(pairKey);
      createdCount++;

      await createUserNotification(
        state.user.uid,
        `Potential AI Match (${match.confidenceScore}%)`,
        `"${lostReport.title}" matched with "${foundReport.title}". Open to complete ownership verification.`,
        "MATCH_FOUND",
        caseId
      );

      if (sourceReport.reporterUid === state.user.uid && sourceReport.status === "OPEN") {
        try {
          await updateReportStatus(sourceReport.id, "MATCHED");
        } catch {
          // Non-fatal status transition
        }
      }
    }

    state.scanState = {
      status: "success",
      reportId: sourceReport.id,
      createdCount,
      message:
        createdCount > 0
          ? `Discovered ${createdCount} new high-confidence match${createdCount > 1 ? "es" : ""} for "${sourceReport.title}".`
          : `Scan complete for "${sourceReport.title}". No new matches above 55% confidence.`
    };
    showToast(state.scanState.message);
  } catch (err) {
    console.error("AI Matchmaker failed:", err);
    state.scanState = {
      status: "error",
      reportId: sourceReport.id,
      createdCount: 0,
      message: err?.message || "AI match scan failed."
    };
  }
  renderApp();
}

async function handleSubmitComposer() {
  if (!state.user) return;
  state.composerBusy = true;
  state.composerError = "";
  renderModal();

  try {
    const created = await createCampusReport(
      state.user.uid,
      state.user.displayName || state.user.email || "Student",
      state.composerDraft
    );
    state.modal = null;
    state.composerDraft = createDefaultComposerDraft("LOST");
    state.visionState = { status: "idle", message: "" };
    state.activeTab = "radar";
    state.selectedCaseId = null;
    renderAll();
    showToast(`Published ${created.reportType} report "${created.title}". Starting AI scan...`);
    await runAiMatchScan(created);
  } catch (err) {
    console.error("Publish report failed:", err);
    state.composerError = err?.message || "Could not publish report.";
    renderModal();
  } finally {
    state.composerBusy = false;
    renderModal();
  }
}

async function handleSubmitVerification() {
  const mc = state.matchCases.find((c) => c.id === state.selectedCaseId);
  if (!mc || !state.user) return;

  const questions = mc.verificationQuestions || [];
  const answers = questions.map((_, idx) => (state.verificationDraft[idx] || "").trim());
  if (answers.some((a) => !a)) {
    state.verifyState = { status: "error", message: "Please answer all verification questions." };
    renderApp();
    return;
  }

  state.verifyState = { status: "loading", message: "" };
  renderApp();

  try {
    const { ai } = getFirebaseClients();
    const lostReport = state.reports.find((r) => r.id === mc.lostReportId) || null;
    const foundReport = state.reports.find((r) => r.id === mc.foundReportId) || null;

    const judgment = await judgeOwnership(ai, lostReport, foundReport, mc, answers);
    const pin = judgment.verdict === "VERIFIED" ? mc.handoffCode || generateRecoveryPin() : "";

    await submitVerificationOutcome(mc.id, answers, judgment, pin);
    await createUserNotification(
      state.user.uid,
      judgment.verdict === "VERIFIED"
        ? `Ownership Verified — PIN ${pin}`
        : `Verification Verdict: ${judgment.verdict}`,
      judgment.feedback,
      "VERIFICATION_UPDATE",
      mc.id
    );

    state.verifyState = { status: "success", message: judgment.feedback };
    showToast(
      judgment.verdict === "VERIFIED"
        ? `Ownership verified! Recovery PIN ${pin} unlocked.`
        : `Verdict: ${judgment.verdict} (${judgment.score}%).`
    );
  } catch (err) {
    console.error("Ownership verification failed:", err);
    state.verifyState = { status: "error", message: err?.message || "AI ownership evaluation failed." };
  }
  renderApp();
}

async function handleRequestCoordinator() {
  const mc = state.matchCases.find((c) => c.id === state.selectedCaseId);
  if (!mc) return;

  state.coordinatorState = { status: "loading", message: "" };
  state.coordinatorAdvice = "";
  renderApp();

  try {
    const { ai } = getFirebaseClients();
    await streamRecoveryPlan(ai, mc, (partialText) => {
      state.coordinatorAdvice = partialText;
      const liveNode = document.getElementById("coordinator-stream-text");
      if (liveNode) {
        liveNode.textContent = partialText;
      } else {
        renderApp();
      }
    });
    state.coordinatorState = { status: "success", message: "" };
  } catch (err) {
    console.error("Recovery coordinator stream failed:", err);
    state.coordinatorState = {
      status: "error",
      message: err?.message || "Could not stream recovery plan."
    };
  }
  renderApp();
}

async function handlePostCoordinatorBrief() {
  const mc = state.matchCases.find((c) => c.id === state.selectedCaseId);
  if (!mc || !state.user || !state.coordinatorAdvice.trim()) return;
  try {
    await sendRecoveryMessage(
      mc.id,
      state.user.uid,
      "AI Recovery Coordinator",
      "AI_AGENT",
      mc.participantUids || [state.user.uid],
      state.coordinatorAdvice
    );
    showToast("AI handoff plan posted to the recovery thread.");
  } catch (err) {
    showToast(err?.message || "Failed to post AI brief.");
  }
}

async function handleScheduleHandoff() {
  const mc = state.matchCases.find((c) => c.id === state.selectedCaseId);
  if (!mc || !state.user) return;
  state.caseActionBusy = true;
  renderApp();
  try {
    await scheduleHandoff(mc.id, state.handoffDraft.location, state.handoffDraft.timeSlot);
    await sendRecoveryMessage(
      mc.id,
      state.user.uid,
      "AI Recovery Coordinator",
      "AI_AGENT",
      mc.participantUids || [state.user.uid],
      `Safe handoff scheduled at ${state.handoffDraft.location} (${state.handoffDraft.timeSlot}).${mc.handoffCode ? ` Verify PIN ${mc.handoffCode} on arrival.` : ""}`
    );
    showToast("Safe campus handoff scheduled.");
  } catch (err) {
    showToast(err?.message || "Could not schedule handoff.");
  } finally {
    state.caseActionBusy = false;
    renderApp();
  }
}

async function handleCompleteOrDismiss(terminalStatus) {
  const mc = state.matchCases.find((c) => c.id === state.selectedCaseId);
  if (!mc || !state.user) return;

  const confirmText =
    terminalStatus === "RECOVERED"
      ? "Confirm this item has been safely recovered? This permanently closes the chain-of-custody case."
      : "Dismiss this match case? This action cannot be undone.";
  if (!window.confirm(confirmText)) return;

  state.caseActionBusy = true;
  renderApp();
  try {
    await completeOrDismissCase(state.user.uid, mc.id, terminalStatus);
    if (terminalStatus === "RECOVERED") {
      // Mark user's own report as RECOVERED if owned by current user
      for (const reportId of [mc.lostReportId, mc.foundReportId]) {
        const rep = state.reports.find((r) => r.id === reportId);
        if (rep && rep.reporterUid === state.user.uid && rep.status !== "RECOVERED") {
          try {
            await updateReportStatus(rep.id, "RECOVERED");
          } catch {
            // Ignore non-owned report
          }
        }
      }
      await createUserNotification(
        state.user.uid,
        "Item Recovery Confirmed",
        `Chain-of-custody closed for "${mc.lostItemTitle}".`,
        "RECOVERY_COMPLETE",
        mc.id
      );
      showToast("Recovery confirmed! Chain-of-custody closed.");
    } else {
      showToast("Match case dismissed.");
    }
  } catch (err) {
    showToast(err?.message || "Could not update case status.");
  } finally {
    state.caseActionBusy = false;
    renderApp();
  }
}

async function handleSendChat() {
  const mc = state.matchCases.find((c) => c.id === state.selectedCaseId);
  const text = state.chatDraft.trim();
  if (!mc || !state.user || !text) return;

  state.chatBusy = true;
  renderApp();
  try {
    await sendRecoveryMessage(
      mc.id,
      state.user.uid,
      state.user.displayName || state.user.email || "Student",
      "STUDENT",
      mc.participantUids || [state.user.uid],
      text
    );
    state.chatDraft = "";
  } catch (err) {
    showToast(err?.message || "Failed to send message.");
  } finally {
    state.chatBusy = false;
    renderApp();
  }
}

function handlePrintCertificate() {
  const mc = state.matchCases.find((c) => c.id === state.selectedCaseId);
  if (!mc || !printRoot) return;
  const lostReport = state.reports.find((r) => r.id === mc.lostReportId) || null;
  const foundReport = state.reports.find((r) => r.id === mc.foundReportId) || null;
  printRoot.innerHTML = renderPrintCertificate(mc, lostReport, foundReport, state.user);
  window.print();
}

// ============================================================================
// Delegated Event Listeners (Click, Input, Change, Submit, Drag & Drop, Keys)
// ============================================================================

document.addEventListener("click", async (e) => {
  // Backdrop click closes slide-over drawer
  if (e.target === modalRoot && state.modal) {
    state.modal = null;
    renderModal();
    return;
  }

  const target = e.target.closest("[data-action]");
  if (!target) return;
  const action = target.dataset.action;

  switch (action) {
    case "toggle-theme":
      applyTheme(state.theme === "dark" ? "light" : "dark");
      renderAll();
      break;

    case "sign-in-google":
      await handleSignIn();
      break;

    case "sign-out":
      await handleSignOut();
      break;

    case "switch-tab":
      detachMessagesListener();
      state.selectedCaseId = null;
      state.activeTab = target.dataset.tab || "radar";
      renderApp();
      break;

    case "open-composer": {
      const reportType = target.dataset.reportType === "FOUND" ? "FOUND" : "LOST";
      state.composerDraft = createDefaultComposerDraft(reportType);
      state.composerError = "";
      state.visionState = { status: "idle", message: "" };
      state.modal = "composer";
      renderModal();
      break;
    }

    case "open-inspector":
      state.modal = "inspector";
      renderModal();
      break;

    case "close-modal":
      state.modal = null;
      renderModal();
      break;

    case "set-radar-filter":
      state.radarFilter = target.dataset.value || "ALL";
      renderApp();
      break;

    case "set-view-mode":
      state.viewMode = target.dataset.value === "table" ? "table" : "grid";
      renderApp();
      break;

    case "dismiss-scan-banner":
      state.scanState = { status: "idle", message: "", reportId: null, createdCount: 0 };
      renderApp();
      break;

    case "scan-report": {
      const report = state.reports.find((r) => r.id === target.dataset.reportId);
      if (report) await runAiMatchScan(report);
      break;
    }

    case "delete-report": {
      const reportId = target.dataset.reportId;
      if (!reportId || !window.confirm("Delete this campus report permanently?")) return;
      try {
        await deleteCampusReport(reportId);
        showToast("Report deleted.");
      } catch (err) {
        showToast(err?.message || "Could not delete report.");
      }
      break;
    }

    case "open-case":
      if (target.dataset.caseId) openCase(target.dataset.caseId);
      break;

    case "close-case":
      closeCase();
      break;

    case "copy-pin": {
      const pin = target.dataset.pin;
      if (pin && navigator.clipboard) {
        await navigator.clipboard.writeText(pin);
        showToast(`Copied Recovery PIN ${pin}`);
      }
      break;
    }

    case "request-coordinator":
      await handleRequestCoordinator();
      break;

    case "post-coordinator-brief":
      await handlePostCoordinatorBrief();
      break;

    case "confirm-recovered":
      await handleCompleteOrDismiss("RECOVERED");
      break;

    case "dismiss-case":
      await handleCompleteOrDismiss("DISMISSED");
      break;

    case "print-certificate":
      handlePrintCertificate();
      break;

    case "open-alert": {
      const alertId = target.dataset.alertId;
      const caseId = target.dataset.caseId;
      if (state.user && alertId) {
        markNotificationSeen(state.user.uid, alertId).catch(() => {});
      }
      if (caseId) {
        openCase(caseId);
      }
      break;
    }

    case "mark-all-alerts-read": {
      if (!state.user) break;
      const unread = state.notifications.filter((n) => !n.seen);
      await Promise.allSettled(unread.map((n) => markNotificationSeen(state.user.uid, n.id)));
      showToast("All notifications marked as read.");
      break;
    }

    case "composer-type":
      state.composerDraft.reportType = target.dataset.value === "FOUND" ? "FOUND" : "LOST";
      renderModal();
      break;

    case "trigger-photo-input": {
      const fileInput = document.getElementById("photo-file-input");
      if (fileInput) fileInput.click();
      break;
    }

    case "clear-composer-photo":
      state.composerDraft.previewDataUrl = "";
      state.composerDraft.aiBase64 = "";
      state.composerDraft.thumbnailBase64 = null;
      state.visionState = { status: "idle", message: "" };
      renderModal();
      break;

    case "run-vision-ai":
      await handleVisionAnalyze();
      break;

    case "clear-config-override":
      clearLocalFirebaseOverride();
      window.location.reload();
      break;
  }
});

document.addEventListener("input", (e) => {
  const el = e.target;
  if (el.dataset.input === "radar-search") {
    state.searchQuery = el.value;
    const container = document.getElementById("radar-results-container");
    if (container) container.innerHTML = renderRadarResults(state);
    return;
  }

  if (el.dataset.input === "chat-draft") {
    state.chatDraft = el.value;
    return;
  }

  if (el.dataset.verifyIdx !== undefined) {
    state.verificationDraft[Number(el.dataset.verifyIdx)] = el.value;
    return;
  }

  if (el.dataset.composer) {
    state.composerDraft[el.dataset.composer] = el.value;
    // Enable Vision AI button dynamically if notes are entered without a photo
    if (el.dataset.composer === "description") {
      const btn = modalRoot.querySelector('[data-action="run-vision-ai"]');
      if (btn && state.visionState.status !== "loading") {
        btn.disabled = !state.composerDraft.aiBase64 && !el.value.trim();
      }
    }
  }
});

document.addEventListener("change", async (e) => {
  const el = e.target;
  if (el.id === "photo-file-input" && el.files?.[0]) {
    await handlePhotoSelected(el.files[0]);
    return;
  }

  if (el.dataset.change === "category-filter") {
    state.categoryFilter = el.value;
    renderApp();
    return;
  }

  if (el.dataset.change === "zone-filter") {
    state.zoneFilter = el.value;
    renderApp();
    return;
  }

  if (el.dataset.change === "handoff-location") {
    state.handoffDraft.location = el.value;
    return;
  }

  if (el.dataset.change === "handoff-slot") {
    state.handoffDraft.timeSlot = el.value;
    return;
  }

  if (el.dataset.composer) {
    state.composerDraft[el.dataset.composer] = el.value;
  }
});

document.addEventListener("submit", async (e) => {
  const form = e.target.closest("form[data-submit]");
  if (!form) return;
  e.preventDefault();

  switch (form.dataset.submit) {
    case "composer-form":
      await handleSubmitComposer();
      break;
    case "verification-form":
      await handleSubmitVerification();
      break;
    case "handoff-form":
      await handleScheduleHandoff();
      break;
    case "chat-form":
      await handleSendChat();
      break;
    case "inspector-form": {
      const fd = new FormData(form);
      saveLocalFirebaseOverride({
        appId: String(fd.get("appId") || ""),
        apiKey: String(fd.get("apiKey") || ""),
        recaptchaSiteKey: String(fd.get("recaptchaSiteKey") || "")
      });
      window.location.reload();
      break;
    }
  }
});

// Drag & Drop for Evidence Photo Dropzone
document.addEventListener("dragover", (e) => {
  const dz = e.target.closest("#photo-dropzone");
  if (!dz) return;
  e.preventDefault();
  dz.classList.add("dragover");
});

document.addEventListener("dragleave", (e) => {
  const dz = e.target.closest("#photo-dropzone");
  if (dz) dz.classList.remove("dragover");
});

document.addEventListener("drop", async (e) => {
  const dz = e.target.closest("#photo-dropzone");
  if (!dz) return;
  e.preventDefault();
  dz.classList.remove("dragover");
  const file = e.dataTransfer?.files?.[0];
  if (file) await handlePhotoSelected(file);
});

// Keyboard Shortcuts: / Focus Search, N New Report, Esc Close Drawer
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape" && state.modal) {
    state.modal = null;
    renderModal();
    return;
  }

  const tag = (document.activeElement?.tagName || "").toUpperCase();
  const typing = ["INPUT", "TEXTAREA", "SELECT"].includes(tag);
  if (typing || !state.user || state.modal) return;

  if (e.key === "/") {
    e.preventDefault();
    if (state.activeTab !== "radar" || state.selectedCaseId) {
      state.activeTab = "radar";
      state.selectedCaseId = null;
      renderApp();
    }
    const search = document.getElementById("radar-search");
    if (search) search.focus();
  } else if (e.key.toLowerCase() === "n" && !e.metaKey && !e.ctrlKey && !e.altKey) {
    e.preventDefault();
    state.composerDraft = createDefaultComposerDraft("LOST");
    state.composerError = "";
    state.visionState = { status: "idle", message: "" };
    state.modal = "composer";
    renderModal();
  }
});

// ============================================================================
// Bootstrap Application
// ============================================================================

applyTheme(state.theme);

try {
  initFirebaseClient();
  subscribeAuth(async (user) => {
    state.authReady = true;
    state.user = user || null;

    if (user) {
      renderAll();
      try {
        await ensureUserProfile(user.uid, user.displayName, user.email);
      } catch (err) {
        console.warn("ensureUserProfile warning:", err);
      }
      attachUserListeners(user);
    } else {
      detachDataListeners();
      state.profile = null;
      state.reports = [];
      state.matchCases = [];
      state.notifications = [];
      state.messages = [];
      state.selectedCaseId = null;
      renderAll();
    }
  });
} catch (err) {
  console.error("Firebase initialization failed:", err);
  state.authReady = true;
  state.authError = `Firebase initialization failed: ${err?.message || "Invalid configuration."}`;
  renderAll();
}
