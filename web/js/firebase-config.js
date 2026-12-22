// Firebase Web SDK via official gstatic CDN ESM modules
// No API keys or Firebase config are hardcoded in source control.
// Firebase Hosting automatically serves /__/firebase/init.json at runtime.
import { initializeApp } from "https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js";
import {
  getAuth,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signOut,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  getDocs,
  setDoc,
  deleteDoc,
  onSnapshot,
  serverTimestamp,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js";
import {
  getStorage,
  ref as storageRef,
  getDownloadURL,
  uploadBytesResumable,
  deleteObject,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-storage.js";

async function loadFirebaseConfig() {
  const response = await fetch("/__/firebase/init.json", { cache: "no-store" });
  if (!response.ok) {
    throw new Error(
      `Failed to load /__/firebase/init.json (HTTP ${response.status}). ` +
        "Serve this site via Firebase Hosting or `firebase emulators:start --only hosting`."
    );
  }
  return response.json();
}

export const firebaseConfig = await loadFirebaseConfig();
export const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);
export const db = getFirestore(app);
export const storage = getStorage(app);

// Cache resolved image URLs to avoid redundant getDownloadURL calls
const imageUrlCache = new Map();

/**
 * Resolves a machine's imageStorageUrl (gs:// or https://) to a displayable URL.
 * Mirrors the Android GymPlayer repository's NFC/NFD Unicode normalization fallback
 * so legacy Japanese filenames under gs://.../gym/ resolve reliably.
 */
export async function resolveMachineImageUrl(rawUrl) {
  if (!rawUrl || !rawUrl.trim()) return "";
  const trimmed = rawUrl.trim();
  if (trimmed.startsWith("https://") || trimmed.startsWith("http://") || trimmed.startsWith("data:")) {
    return trimmed;
  }
  if (imageUrlCache.has(trimmed)) {
    return imageUrlCache.get(trimmed);
  }

  const candidates = buildStorageCandidates(trimmed);
  for (const candidate of candidates) {
    try {
      const refObj = storageRef(storage, candidate);
      const url = await getDownloadURL(refObj);
      imageUrlCache.set(trimmed, url);
      return url;
    } catch (_) {
      // Try next Unicode normalization candidate
    }
  }
  imageUrlCache.set(trimmed, "");
  return "";
}

function buildStorageCandidates(gsUrl) {
  if (!gsUrl.startsWith("gs://")) return [gsUrl];
  const withoutScheme = gsUrl.slice(5);
  const slashIdx = withoutScheme.indexOf("/");
  if (slashIdx <= 0) return [gsUrl];
  const bucket = withoutScheme.slice(0, slashIdx);
  const rawPath = withoutScheme.slice(slashIdx + 1);
  let decodedPath = rawPath;
  try {
    decodedPath = decodeURIComponent(rawPath);
  } catch (_) {
    // Keep rawPath
  }
  const uniquePaths = Array.from(
    new Set([
      decodedPath,
      decodedPath.normalize("NFC"),
      decodedPath.normalize("NFD"),
    ])
  );
  return uniquePaths.map((p) => `gs://${bucket}/${p}`);
}

export function invalidateImageCache(gsUrl) {
  if (gsUrl) imageUrlCache.delete(gsUrl.trim());
}

export {
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signOut,
  collection,
  doc,
  getDoc,
  getDocs,
  setDoc,
  deleteDoc,
  onSnapshot,
  serverTimestamp,
  storageRef,
  getDownloadURL,
  uploadBytesResumable,
  deleteObject,
};
