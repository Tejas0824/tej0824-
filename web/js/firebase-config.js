/**
 * Lost & Found Detective — Shared Firebase Web Configuration
 *
 * Pre-wired to the same Firebase project and named Firestore Enterprise database
 * as the Android app (`gen-lang-client-0177774157`).
 *
 * One-time deployment step:
 * 1. Open Firebase Console -> Project Settings -> Your apps -> Add Web app.
 * 2. Paste your Web `appId` below (or enter it in the in-app Deployment Readiness Inspector).
 * 3. Add your hosting domain under Authentication -> Settings -> Authorized domains.
 */

const OVERRIDE_STORAGE_KEY = "lfd_web_firebase_override_v1";

export const DEFAULT_FIREBASE_CONFIG = {
  apiKey: "AIzaSyA-KIC0e33yGFJXsvZmSR8f01GKyKzlcNU",
  authDomain: "gen-lang-client-0177774157.firebaseapp.com",
  projectId: "gen-lang-client-0177774157",
  storageBucket: "gen-lang-client-0177774157.firebasestorage.app",
  messagingSenderId: "447546033299",
  appId: "", // Register a Web app in Firebase Console and paste `1:447546033299:web:...` here
  databaseId: "ai-studio-android-lostfoun-3545ff83-4e22-4805-8cf9-39b60732291d",
  recaptchaSiteKey: ""
};

export function loadEffectiveFirebaseConfig() {
  try {
    const raw = localStorage.getItem(OVERRIDE_STORAGE_KEY);
    if (!raw) return { ...DEFAULT_FIREBASE_CONFIG };
    const parsed = JSON.parse(raw);
    return {
      ...DEFAULT_FIREBASE_CONFIG,
      ...(parsed.apiKey ? { apiKey: parsed.apiKey.trim() } : {}),
      ...(parsed.appId ? { appId: parsed.appId.trim() } : {}),
      ...(parsed.recaptchaSiteKey ? { recaptchaSiteKey: parsed.recaptchaSiteKey.trim() } : {})
    };
  } catch {
    return { ...DEFAULT_FIREBASE_CONFIG };
  }
}

export function saveLocalFirebaseOverride({ appId, apiKey, recaptchaSiteKey }) {
  const payload = {
    appId: (appId || "").trim(),
    apiKey: (apiKey || "").trim(),
    recaptchaSiteKey: (recaptchaSiteKey || "").trim()
  };
  localStorage.setItem(OVERRIDE_STORAGE_KEY, JSON.stringify(payload));
}

export function clearLocalFirebaseOverride() {
  localStorage.removeItem(OVERRIDE_STORAGE_KEY);
}

export function isWebAppIdConfigured(cfg = loadEffectiveFirebaseConfig()) {
  return Boolean(cfg.appId && cfg.appId.startsWith("1:") && cfg.appId.includes(":web:"));
}
