import { initializeApp, getApps } from "https://www.gstatic.com/firebasejs/12.1.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signOut
} from "https://www.gstatic.com/firebasejs/12.1.0/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  query,
  where,
  onSnapshot,
  serverTimestamp,
  increment
} from "https://www.gstatic.com/firebasejs/12.1.0/firebase-firestore.js";
import {
  initializeAppCheck,
  ReCaptchaEnterpriseProvider
} from "https://www.gstatic.com/firebasejs/12.1.0/firebase-app-check.js";
import { getAI, GoogleAIBackend } from "https://www.gstatic.com/firebasejs/12.1.0/firebase-ai.js";
import { loadEffectiveFirebaseConfig } from "./firebase-config.js";

export const ITEM_CATEGORIES = [
  { id: "ID_CARD", label: "ID Card" },
  { id: "ELECTRONICS", label: "Electronics" },
  { id: "WALLET", label: "Wallet" },
  { id: "BOOKS", label: "Books" },
  { id: "ACCESSORIES", label: "Accessories" },
  { id: "KEYS", label: "Keys" },
  { id: "BAG", label: "Bag" },
  { id: "OTHER", label: "Other" }
];

export const CAMPUS_ZONES = [
  "Main Library",
  "Student Union",
  "Engineering Hall",
  "Science Center",
  "North Quad",
  "Dining Commons",
  "Sports Complex",
  "Residence Halls"
];

export const SAFE_HANDOFF_SPOTS = [
  "Campus Security Front Desk",
  "Main Library Info Counter",
  "Student Union Welcome Desk",
  "Engineering Hall Atrium"
];

export const HANDOFF_TIME_SLOTS = [
  "Today, Next 30 mins",
  "Today, 4:00 PM - 5:00 PM",
  "Tomorrow, 10:00 AM",
  "Tomorrow, 1:30 PM"
];

let appInstance = null;
let authInstance = null;
let dbInstance = null;
let aiInstance = null;
let activeConfig = null;

function stripNullFields(obj) {
  const clean = {};
  for (const [key, value] of Object.entries(obj)) {
    if (value !== null && value !== undefined) {
      clean[key] = value;
    }
  }
  return clean;
}

function tsMillis(ts) {
  if (!ts) return 0;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts.seconds === "number") return ts.seconds * 1000;
  return 0;
}

export function initFirebaseClient() {
  if (appInstance) {
    return { app: appInstance, auth: authInstance, db: dbInstance, ai: aiInstance, config: activeConfig };
  }
  activeConfig = loadEffectiveFirebaseConfig();
  const sdkConfig = {
    apiKey: activeConfig.apiKey,
    authDomain: activeConfig.authDomain,
    projectId: activeConfig.projectId,
    storageBucket: activeConfig.storageBucket,
    messagingSenderId: activeConfig.messagingSenderId,
    ...(activeConfig.appId ? { appId: activeConfig.appId } : {})
  };

  appInstance = getApps().length ? getApps()[0] : initializeApp(sdkConfig);

  if (activeConfig.recaptchaSiteKey) {
    try {
      initializeAppCheck(appInstance, {
        provider: new ReCaptchaEnterpriseProvider(activeConfig.recaptchaSiteKey),
        isTokenAutoRefreshEnabled: true
      });
    } catch (err) {
      console.warn("Web App Check initialization warning:", err);
    }
  }

  authInstance = getAuth(appInstance);
  // Always connect to the provisioned named Enterprise Firestore database (never `(default)`).
  dbInstance = getFirestore(appInstance, activeConfig.databaseId);
  aiInstance = getAI(appInstance, { backend: new GoogleAIBackend() });

  return { app: appInstance, auth: authInstance, db: dbInstance, ai: aiInstance, config: activeConfig };
}

export function getFirebaseClients() {
  return initFirebaseClient();
}

export function subscribeAuth(onUserChanged) {
  const { auth } = initFirebaseClient();
  return onAuthStateChanged(auth, onUserChanged);
}

export async function signInWithGoogle() {
  const { auth } = initFirebaseClient();
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });
  return signInWithPopup(auth, provider);
}

export async function signOutGoogle() {
  const { auth } = initFirebaseClient();
  return signOut(auth);
}

export async function ensureUserProfile(uid, displayName, email) {
  const { db } = initFirebaseClient();
  const ref = doc(db, "users", uid);
  const snap = await getDoc(ref);
  if (!snap.exists()) {
    const safeName = (displayName || "Campus Student").trim().slice(0, 80) || "Campus Student";
    const safeEmail = email && email.trim().length >= 3 ? email.trim().slice(0, 160) : null;
    await setDoc(
      ref,
      stripNullFields({
        userId: uid,
        displayName: safeName,
        email: safeEmail,
        campusAffiliation: "Main Campus",
        reportsCount: 0,
        recoveriesCount: 0,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      })
    );
  }
}

// --- Real-Time Firestore Listeners (1:1 Aligned with Zero-Trust Security Rules) ---

export function observeUserProfile(uid, onData, onError) {
  const { db } = initFirebaseClient();
  return onSnapshot(
    doc(db, "users", uid),
    (snap) => {
      onData(snap.exists() ? { id: snap.id, ...snap.data({ serverTimestamps: "estimate" }) } : null);
    },
    (err) => onError?.(err)
  );
}

export function observeCampusReports(onData, onError) {
  const { db } = initFirebaseClient();
  const q = query(collection(db, "campus_reports"), where("visibility", "==", "CAMPUS"));
  return onSnapshot(
    q,
    (snapshot) => {
      const items = snapshot.docs
        .map((d) => ({ id: d.id, ...d.data({ serverTimestamps: "estimate" }) }))
        .sort((a, b) => tsMillis(b.createdAt) - tsMillis(a.createdAt));
      onData(items);
    },
    (err) => onError?.(err)
  );
}

export function observeMatchCases(uid, onData, onError) {
  const { db } = initFirebaseClient();
  const q = query(collection(db, "match_cases"), where("participantUids", "array-contains", uid));
  return onSnapshot(
    q,
    (snapshot) => {
      const items = snapshot.docs
        .map((d) => ({ id: d.id, ...d.data({ serverTimestamps: "estimate" }) }))
        .sort((a, b) => tsMillis(b.updatedAt || b.createdAt) - tsMillis(a.updatedAt || a.createdAt));
      onData(items);
    },
    (err) => onError?.(err)
  );
}

export function observeNotifications(uid, onData, onError) {
  const { db } = initFirebaseClient();
  return onSnapshot(
    collection(db, "users", uid, "notifications"),
    (snapshot) => {
      const items = snapshot.docs
        .map((d) => ({ id: d.id, ...d.data({ serverTimestamps: "estimate" }) }))
        .sort((a, b) => tsMillis(b.createdAt) - tsMillis(a.createdAt));
      onData(items);
    },
    (err) => onError?.(err)
  );
}

export function observeRecoveryMessages(caseId, uid, onData, onError) {
  const { db } = initFirebaseClient();
  const q = query(
    collection(db, "match_cases", caseId, "messages"),
    where("participantUids", "array-contains", uid)
  );
  return onSnapshot(
    q,
    (snapshot) => {
      const items = snapshot.docs
        .map((d) => ({ id: d.id, ...d.data({ serverTimestamps: "estimate" }) }))
        .sort((a, b) => tsMillis(a.createdAt) - tsMillis(b.createdAt));
      onData(items);
    },
    (err) => onError?.(err)
  );
}

// --- Validated Write Mutations (Exact Parity with firestore.rules) ---

export async function createCampusReport(uid, reporterAlias, form) {
  const { db } = initFirebaseClient();
  const title = (form.title || "").trim().slice(0, 120);
  const description = (form.description || "").trim().slice(0, 1500);
  const campusLocation = (form.campusLocation || "").trim().slice(0, 140);

  if (title.length < 2) throw new Error("Item title must be at least 2 characters.");
  if (description.length < 4) throw new Error("Description must be at least 4 characters.");
  if (campusLocation.length < 2) throw new Error("Campus location must be at least 2 characters.");

  const docRef = doc(collection(db, "campus_reports"));
  const safeTags = (form.aiTags || [])
    .map((t) => String(t).trim().slice(0, 40))
    .filter(Boolean)
    .slice(0, 10);

  const payload = stripNullFields({
    reporterUid: uid,
    reporterAlias: (reporterAlias || "Student").trim().slice(0, 60) || "Student",
    reportType: form.reportType === "FOUND" ? "FOUND" : "LOST",
    title,
    description,
    category: ITEM_CATEGORIES.some((c) => c.id === form.category) ? form.category : "OTHER",
    primaryColor: (form.primaryColor || "Unspecified").trim().slice(0, 50) || "Unspecified",
    secondaryColors: (form.secondaryColors || "").trim().slice(0, 80) || null,
    distinctiveMarks: (form.distinctiveMarks || "").trim().slice(0, 500) || null,
    campusLocation,
    buildingZone: (form.buildingZone || "Main Library").trim().slice(0, 80) || "Main Library",
    eventTimeLabel: (form.eventTimeLabel || "Just now").trim().slice(0, 80) || "Just now",
    aiVisualSummary: (form.aiVisualSummary || "").trim().slice(0, 1000) || null,
    aiTags: safeTags,
    thumbnailBase64:
      form.thumbnailBase64 && form.thumbnailBase64.length <= 180000 ? form.thumbnailBase64 : null,
    status: "OPEN",
    visibility: "CAMPUS",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });

  await setDoc(docRef, payload);

  try {
    await updateDoc(doc(db, "users", uid), {
      reportsCount: increment(1),
      updatedAt: serverTimestamp()
    });
  } catch {
    // Non-fatal counter increment
  }

  return { id: docRef.id, ...payload };
}

export async function updateReportStatus(reportId, status) {
  const { db } = initFirebaseClient();
  await updateDoc(doc(db, "campus_reports", reportId), {
    status,
    updatedAt: serverTimestamp()
  });
}

export async function deleteCampusReport(reportId) {
  const { db } = initFirebaseClient();
  await deleteDoc(doc(db, "campus_reports", reportId));
}

export async function createMatchCase(uid, lostReport, foundReport, candidate) {
  const { db } = initFirebaseClient();
  const participants = Array.from(
    new Set([uid, lostReport.reporterUid, foundReport.reporterUid].filter(Boolean))
  ).slice(0, 2);

  const docRef = doc(collection(db, "match_cases"));
  const validCategory = ITEM_CATEGORIES.some((c) => c.id === lostReport.category)
    ? lostReport.category
    : "OTHER";

  const payload = {
    createdByUid: uid,
    participantUids: participants,
    lostReportId: lostReport.id,
    foundReportId: foundReport.id,
    lostItemTitle: (lostReport.title || "Lost Item").slice(0, 120),
    foundItemTitle: (foundReport.title || "Found Item").slice(0, 120),
    lostLocation: (lostReport.campusLocation || "Campus").slice(0, 140),
    foundLocation: (foundReport.campusLocation || "Campus").slice(0, 140),
    category: validCategory,
    confidenceScore: Math.max(0, Math.min(100, Math.round(candidate.confidenceScore || 0))),
    aiMatchReasoning: (candidate.reasoning || "AI detected cross-campus match.").slice(0, 1200),
    matchedAttributes: (candidate.matchedAttributes || []).slice(0, 10),
    verificationQuestions: (candidate.verificationQuestions || []).slice(0, 5),
    verificationAnswers: [],
    verificationVerdict: "PENDING",
    verificationAiScore: 0,
    verificationAiFeedback: "",
    status: "POTENTIAL_MATCH",
    handoffLocation: "",
    handoffTimeSlot: "",
    handoffCode: "",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };

  await setDoc(docRef, payload);
  return docRef.id;
}

export async function submitVerificationOutcome(caseId, answers, judgment, handoffCode) {
  const { db } = initFirebaseClient();
  const nextStatus = judgment.verdict === "VERIFIED" ? "VERIFIED_OWNERSHIP" : "VERIFICATION_PENDING";
  await updateDoc(doc(db, "match_cases", caseId), {
    verificationAnswers: answers.slice(0, 5).map((a) => String(a || "").trim().slice(0, 240)),
    verificationVerdict: judgment.verdict,
    verificationAiScore: Math.max(0, Math.min(100, Math.round(judgment.score || 0))),
    verificationAiFeedback: (judgment.feedback || "").slice(0, 1200),
    status: nextStatus,
    handoffCode: (handoffCode || "").slice(0, 32),
    updatedAt: serverTimestamp()
  });
}

export async function scheduleHandoff(caseId, location, timeSlot) {
  const { db } = initFirebaseClient();
  await updateDoc(doc(db, "match_cases", caseId), {
    handoffLocation: location.trim().slice(0, 200),
    handoffTimeSlot: timeSlot.trim().slice(0, 100),
    status: "HANDOFF_SCHEDULED",
    updatedAt: serverTimestamp()
  });
}

export async function completeOrDismissCase(uid, caseId, terminalStatus) {
  const { db } = initFirebaseClient();
  await updateDoc(doc(db, "match_cases", caseId), {
    status: terminalStatus,
    updatedAt: serverTimestamp()
  });
  if (terminalStatus === "RECOVERED") {
    try {
      await updateDoc(doc(db, "users", uid), {
        recoveriesCount: increment(1),
        updatedAt: serverTimestamp()
      });
    } catch {
      // Non-fatal counter update
    }
  }
}

export async function sendRecoveryMessage(caseId, uid, alias, role, participantUids, text) {
  const { db } = initFirebaseClient();
  const safeText = (text || "").trim().slice(0, 1200);
  if (!safeText) throw new Error("Message cannot be empty.");
  const msgRef = doc(collection(db, "match_cases", caseId, "messages"));
  await setDoc(msgRef, {
    senderUid: uid,
    senderAlias: (alias || "Student").trim().slice(0, 60),
    senderRole: role === "AI_AGENT" ? "AI_AGENT" : "STUDENT",
    participantUids: Array.from(new Set(participantUids)).slice(0, 2),
    text: safeText,
    createdAt: serverTimestamp()
  });
}

export async function createUserNotification(uid, title, body, alertType, relatedCaseId = null) {
  const { db } = initFirebaseClient();
  const ref = doc(collection(db, "users", uid, "notifications"));
  await setDoc(
    ref,
    stripNullFields({
      userId: uid,
      title: (title || "Alert").trim().slice(0, 120),
      body: (body || "New update.").trim().slice(0, 500),
      alertType,
      relatedCaseId: relatedCaseId ? String(relatedCaseId).slice(0, 128) : null,
      seen: false,
      createdAt: serverTimestamp()
    })
  );
}

export async function markNotificationSeen(uid, notificationId) {
  const { db } = initFirebaseClient();
  await updateDoc(doc(db, "users", uid, "notifications", notificationId), {
    seen: true
  });
}
