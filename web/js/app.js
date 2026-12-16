// GymPlayer Companion Web App — Main Application Controller
import {
  auth,
  db,
  storage,
  firebaseConfig,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signOut,
  collection,
  doc,
  getDoc,
  setDoc,
  deleteDoc,
  onSnapshot,
  serverTimestamp,
  storageRef,
  uploadBytesResumable,
  resolveMachineImageUrl,
  invalidateImageCache,
} from "./firebase-config.js";

import {
  LANGUAGES,
  BODY_PART_PRESETS,
  ICON_PRESETS,
  t,
  fromLb,
  fromLbInt,
  toLbInt,
  formatWeight,
  getLocalizedMachineName,
  getLocalizedBodyPart,
  getLocalizedDescription,
  getMachineCategory,
  normalizeBodyPartGroup,
  getBodyPartGroupLabel,
  sortMachinesByNumber,
} from "./i18n.js";

import { renderBodyHeatmap } from "./body-map.js";
import {
  renderVolumeChart,
  renderBodyChart,
  renderBalanceChart,
  renderVitalsChart,
} from "./charts.js";
import { createDemoMachines, createDemoSessions, createHomeMachinePresets } from "./demo-data.js";

// ==================== HELPERS ====================

function todayIso() {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

function escapeHtml(str) {
  return String(str ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

function parseMinutes(startedAt, endedAt) {
  if (!startedAt || !endedAt) return null;
  const a = new Date(startedAt);
  const b = new Date(endedAt);
  if (Number.isNaN(a.getTime()) || Number.isNaN(b.getTime())) return null;
  const diff = Math.round((b - a) / 60000);
  return diff >= 0 && diff < 600 ? diff : null;
}

function showToast(message, type = "success") {
  const container = document.getElementById("toast-container");
  if (!container) return;
  const colors = {
    success: "bg-emerald-950 text-emerald-50 border-emerald-700",
    error: "bg-rose-950 text-rose-50 border-rose-700",
    info: "bg-stone-900 text-stone-50 border-stone-700",
  };
  const el = document.createElement("div");
  el.className = `pointer-events-auto rounded-2xl border px-4 py-3 text-xs font-bold shadow-xl animate-enter flex items-center gap-2 ${colors[type] || colors.info}`;
  el.innerHTML = `<span>${type === "error" ? "⚠️" : type === "info" ? "ℹ️" : "✅"}</span><span>${escapeHtml(message)}</span>`;
  container.appendChild(el);
  setTimeout(() => {
    el.style.opacity = "0";
    el.style.transform = "translateY(-6px)";
    el.style.transition = "all 220ms ease";
    setTimeout(() => el.remove(), 240);
  }, 3200);
}

async function compressImageIfNeeded(file, maxDim = 1280) {
  if (!file || !file.type.startsWith("image/")) return file;
  try {
    const bitmap = await createImageBitmap(file);
    if (bitmap.width <= maxDim && bitmap.height <= maxDim && file.size < 900 * 1024) {
      bitmap.close();
      return file;
    }
    const scale = Math.min(1, maxDim / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement("canvas");
    canvas.width = Math.round(bitmap.width * scale);
    canvas.height = Math.round(bitmap.height * scale);
    const ctx = canvas.getContext("2d");
    ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    bitmap.close();
    const mime = file.type === "image/png" ? "image/png" : "image/webp";
    const blob = await new Promise((resolve) => canvas.toBlob(resolve, mime, 0.86));
    if (!blob) return file;
    const ext = mime === "image/png" ? "png" : "webp";
    return new File([blob], `upload.${ext}`, { type: mime });
  } catch (_) {
    return file;
  }
}

// ==================== APPLICATION STATE ====================

const nowDate = new Date();
const state = {
  user: null,
  demoMode: false,
  activeView: "calendar", // "calendar" | "reports" | "machines"
  lang: localStorage.getItem("gp_lang") || "zh-CN",
  weightUnit: localStorage.getItem("gp_unit") || "lb", // "lb" | "kg"
  weeklyGoalDays: Number(localStorage.getItem("gp_weekly_goal")) || 4,
  calYear: nowDate.getFullYear(),
  calMonth: nowDate.getMonth() + 1, // 1..12
  selectedDate: todayIso(),
  reportRange: "month", // "week" | "month" | "30d" | "all"
  bodyMetric: "weightKg",
  machineCategoryTab: "gym", // "gym" | "home"
  machineSearch: "",
  machineBodyPartFilter: "all",
  machineMissingOnly: false,
  machines: [],
  sessions: [],
  // Modal editor state
  editingMachineId: null, // null = creating new
  modalLangTab: "ja",
  modalTranslations: {
    ja: { name: "", bodyPart: "", description: "" },
    "zh-CN": { name: "", bodyPart: "", description: "" },
    en: { name: "", bodyPart: "", description: "" },
    ko: { name: "", bodyPart: "", description: "" },
  },
  pendingPhotoFile: null,
  // Firestore listeners
  unsubMachines: null,
  unsubSessions: null,
};

// ==================== AUTH & FIRESTORE SUBSCRIPTIONS ====================

function cleanupSubscriptions() {
  if (state.unsubMachines) {
    state.unsubMachines();
    state.unsubMachines = null;
  }
  if (state.unsubSessions) {
    state.unsubSessions();
    state.unsubSessions = null;
  }
}

async function loadUserSettings(uid) {
  try {
    const snap = await getDoc(doc(db, "users", uid, "settings", "app"));
    if (snap.exists()) {
      const data = snap.data();
      if (data.languageCode && LANGUAGES.some((l) => l.code === data.languageCode)) {
        state.lang = data.languageCode;
        localStorage.setItem("gp_lang", state.lang);
      }
      if (data.weightUnit) {
        state.weightUnit = String(data.weightUnit).toLowerCase() === "kg" ? "kg" : "lb";
        localStorage.setItem("gp_unit", state.weightUnit);
      }
      if (Number(data.weeklyGoalDays) >= 1 && Number(data.weeklyGoalDays) <= 7) {
        state.weeklyGoalDays = Number(data.weeklyGoalDays);
      }
    }
  } catch (err) {
    console.warn("Could not load user settings:", err);
  }
}

async function saveUserSettings() {
  if (!state.user || state.demoMode) return;
  try {
    await setDoc(
      doc(db, "users", state.user.uid, "settings", "app"),
      {
        languageCode: state.lang,
        weightUnit: state.weightUnit.toUpperCase(),
        weeklyGoalDays: state.weeklyGoalDays,
        updatedAt: serverTimestamp(),
      },
      { merge: true }
    );
  } catch (err) {
    console.warn("Could not sync settings:", err);
  }
}

function subscribeFirestoreData(uid) {
  cleanupSubscriptions();

  // 1. Machines Master Catalog
  state.unsubMachines = onSnapshot(
    collection(db, "machines"),
    (snapshot) => {
      const list = snapshot.docs.map((d) => ({ id: d.id, ...d.data() }));
      state.machines = sortMachinesByNumber(list);
      renderCurrentView();
    },
    (err) => {
      console.error("Machines snapshot error:", err);
      showToast(err.message, "error");
    }
  );

  // 2. Private User Workout Sessions
  state.unsubSessions = onSnapshot(
    collection(db, "users", uid, "workoutSessions"),
    (snapshot) => {
      const list = snapshot.docs.map((d) => ({ id: d.id, ...d.data() }));
      list.sort((a, b) => (b.date || "").localeCompare(a.date || ""));
      state.sessions = list;

      // If current month has no workouts yet but user has historical workouts, keep current month on initial load unless user switches
      renderCurrentView();
    },
    (err) => {
      console.error("Sessions snapshot error:", err);
      showToast(err.message, "error");
    }
  );
}

function enterDemoMode() {
  cleanupSubscriptions();
  state.demoMode = true;
  state.machines = sortMachinesByNumber(createDemoMachines());
  state.sessions = createDemoSessions(new Date());
  showAppShell();
  renderAllStaticI18n();
  renderCurrentView();
}

function showAuthGate() {
  document.getElementById("auth-gate").classList.remove("hidden");
  document.getElementById("app-shell").classList.add("hidden");
  renderAuthGateI18n();
}

function showAppShell() {
  document.getElementById("auth-gate").classList.add("hidden");
  document.getElementById("app-shell").classList.remove("hidden");

  const demoBanner = document.getElementById("demo-banner");
  const badge = document.getElementById("connection-badge");
  const badgeText = document.getElementById("connection-badge-text");
  const emailPill = document.getElementById("user-email-pill");
  const signoutBtn = document.getElementById("signout-btn");

  if (state.demoMode) {
    demoBanner.classList.remove("hidden");
    badge.className = "hidden sm:inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-amber-50 text-amber-800 border border-amber-200";
    badgeText.textContent = t(state.lang, "demoBadge");
    emailPill.textContent = "Demo";
    signoutBtn.textContent = t(state.lang, "signIn");
  } else {
    demoBanner.classList.add("hidden");
    badge.className = "hidden sm:inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold bg-emerald-50 text-emerald-700 border border-emerald-200";
    badgeText.textContent = t(state.lang, "liveBadge");
    emailPill.textContent = state.user?.email || "";
    signoutBtn.textContent = t(state.lang, "signOut");
  }
}

// ==================== I18N & NAVIGATION ====================

function renderAuthGateI18n() {
  document.documentElement.lang = state.lang;
  document.getElementById("auth-app-subtitle").textContent = t(state.lang, "appSubtitle");
  document.getElementById("auth-desc").textContent = t(state.lang, "authSubtitle");
  document.getElementById("auth-form-title").textContent = t(state.lang, "signIn");
  document.getElementById("lbl-auth-email").textContent = t(state.lang, "email");
  document.getElementById("lbl-auth-password").textContent = t(state.lang, "password");
  document.getElementById("auth-submit-btn").textContent = t(state.lang, "signIn");
  document.getElementById("auth-hint-text").textContent = t(state.lang, "authHint");
  document.getElementById("btn-demo-text").textContent = t(state.lang, "tryDemoMode");

  const bar = document.getElementById("auth-lang-bar");
  bar.innerHTML = LANGUAGES.map(
    (l) => `
      <button type="button" data-auth-lang="${l.code}" class="px-2 py-1 rounded-lg text-[11px] font-extrabold cursor-pointer transition-all ${
        state.lang === l.code ? "bg-white text-ink shadow-sm" : "text-warm-500 hover:text-ink"
      }">${l.short}</button>
    `
  ).join("");

  bar.querySelectorAll("[data-auth-lang]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.lang = btn.dataset.authLang;
      localStorage.setItem("gp_lang", state.lang);
      renderAuthGateI18n();
    });
  });
}

function renderAllStaticI18n() {
  document.documentElement.lang = state.lang;
  document.getElementById("header-subtitle").textContent = t(state.lang, "appSubtitle");
  document.getElementById("lang-select").value = state.lang;
  document.getElementById("unit-toggle-btn").textContent = state.weightUnit.toUpperCase();
  document.getElementById("cal-today-btn").textContent = t(state.lang, "today");
  document.getElementById("cal-open-report-btn").textContent = t(state.lang, "viewInReport");
  document.getElementById("machine-search-input").placeholder = t(state.lang, "searchMachinesPlaceholder");
  document.getElementById("demo-login-btn").textContent = `${t(state.lang, "exitDemoToLogin")} →`;

  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const key = el.dataset.i18n;
    const translated = t(state.lang, key);
    if (typeof translated === "string") {
      el.textContent = translated;
    }
  });

  // Update report range labels
  const rangeMap = { week: "rangeWeek", month: "rangeMonth", "30d": "range30d", all: "rangeAll" };
  document.querySelectorAll(".range-btn").forEach((btn) => {
    btn.textContent = t(state.lang, rangeMap[btn.dataset.range]);
  });

  showAppShell();
  updateNavStyles();
}

function updateNavStyles() {
  document.querySelectorAll(".desktop-nav-btn").forEach((btn) => {
    const active = btn.dataset.nav === state.activeView;
    btn.className = `desktop-nav-btn px-4 py-2 rounded-xl text-xs font-bold transition-all cursor-pointer flex items-center gap-1.5 ${
      active
        ? "bg-white text-ink shadow-sm border border-warm-200"
        : "text-warm-500 hover:text-ink"
    }`;
  });

  document.querySelectorAll(".mobile-nav-btn").forEach((btn) => {
    const active = btn.dataset.nav === state.activeView;
    btn.className = `mobile-nav-btn flex-1 py-2 rounded-2xl flex flex-col items-center gap-0.5 text-[11px] font-extrabold transition-all cursor-pointer ${
      active
        ? "bg-gradient-to-b from-orange-500 to-orange-600 text-white shadow-md shadow-orange-500/25"
        : "text-warm-500 hover:text-ink"
    }`;
  });

  ["calendar", "reports", "machines"].forEach((view) => {
    document.getElementById(`view-${view}`).classList.toggle("hidden", state.activeView !== view);
  });
}

function switchView(view) {
  state.activeView = view;
  updateNavStyles();
  renderCurrentView();
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function renderCurrentView() {
  if (state.activeView === "calendar") {
    renderCalendarView();
  } else if (state.activeView === "reports") {
    renderReportsView();
  } else if (state.activeView === "machines") {
    renderMachinesView();
  }
}

// ==================== VIEW 1: HOME CALENDAR ====================

function getSessionsByDateMap() {
  const map = new Map();
  for (const s of state.sessions) {
    if (!s.date) continue;
    const arr = map.get(s.date) || [];
    arr.push(s);
    map.set(s.date, arr);
  }
  return map;
}

function computeSessionVolume(session) {
  return (session.sets || []).reduce((acc, set) => {
    const w = fromLb(set.weightLb ?? set.weightKg ?? 0, state.weightUnit);
    return acc + w * (Number(set.reps) || 0);
  }, 0);
}

function renderCalendarView() {
  const sessionsByDate = getSessionsByDateMap();
  const today = todayIso();
  const monthPrefix = `${state.calYear}-${String(state.calMonth).padStart(2, "0")}`;

  // Monthly stats
  const monthSessions = state.sessions.filter((s) => (s.date || "").startsWith(monthPrefix));
  const monthDaysChecked = new Set(monthSessions.map((s) => s.date)).size;
  const monthTotalSets = monthSessions.reduce((acc, s) => acc + (s.sets?.length || 0), 0);
  const monthTotalVol = Math.round(monthSessions.reduce((acc, s) => acc + computeSessionVolume(s), 0));
  const latestSessionDate = state.sessions[0]?.date || "";
  const jumpLatestBtn = document.getElementById("cal-jump-latest-btn");
  if (jumpLatestBtn) {
    if (monthDaysChecked === 0 && latestSessionDate && !latestSessionDate.startsWith(monthPrefix)) {
      jumpLatestBtn.classList.remove("hidden");
      jumpLatestBtn.textContent = `↪ ${latestSessionDate.slice(0, 7)}`;
      jumpLatestBtn.dataset.jumpDate = latestSessionDate;
    } else {
      jumpLatestBtn.classList.add("hidden");
    }
  }

  // Weekly rhythm (Mon..Sun of current week)
  const nowD = new Date();
  const mondayOffset = (nowD.getDay() + 6) % 7;
  const weekStart = new Date(nowD);
  weekStart.setDate(nowD.getDate() - mondayOffset);
  const weekStartIso = `${weekStart.getFullYear()}-${String(weekStart.getMonth() + 1).padStart(2, "0")}-${String(weekStart.getDate()).padStart(2, "0")}`;
  const thisWeekDays = new Set(
    state.sessions.filter((s) => s.date >= weekStartIso && s.date <= today).map((s) => s.date)
  ).size;
  const weekPct = Math.min(100, Math.round((thisWeekDays / state.weeklyGoalDays) * 100));

  // Latest body composition
  const latestBody = state.sessions.find((s) => s.weightKg != null || s.bodyFatPercent != null);

  // KPI Grid
  document.getElementById("calendar-kpi-grid").innerHTML = `
    <div class="editorial-card rounded-3xl p-4 sm:p-5">
      <div class="flex items-center justify-between">
        <span class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "kpiMonthlyDays"))}</span>
        <span class="w-8 h-8 rounded-xl bg-emerald-50 border border-emerald-200 flex items-center justify-center text-sm">✅</span>
      </div>
      <div class="mt-2.5 flex items-baseline gap-1.5">
        <span class="text-2xl sm:text-3xl font-extrabold text-ink tabular-nums">${monthDaysChecked}</span>
        <span class="text-xs font-bold text-warm-500">${escapeHtml(t(state.lang, "daysUnit"))}</span>
      </div>
      <div class="mt-2 text-[11px] font-semibold text-emerald-700">${escapeHtml(t(state.lang, "monthFormat", state.calYear, state.calMonth))}</div>
    </div>

    <div class="editorial-card rounded-3xl p-4 sm:p-5">
      <div class="flex items-center justify-between">
        <span class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "kpiWeeklyGoal"))}</span>
        <span class="w-8 h-8 rounded-xl bg-orange-50 border border-orange-200 flex items-center justify-center text-sm">🔥</span>
      </div>
      <div class="mt-2.5 flex items-baseline gap-1.5">
        <span class="text-2xl sm:text-3xl font-extrabold text-ink tabular-nums">${thisWeekDays} / ${state.weeklyGoalDays}</span>
        <span class="text-xs font-bold text-warm-500">${escapeHtml(t(state.lang, "daysUnit"))}</span>
      </div>
      <div class="mt-2.5 h-2 rounded-full tactile-well overflow-hidden">
        <div class="h-full rounded-full bg-gradient-to-r from-orange-500 to-emerald-500 transition-all duration-300" style="width:${weekPct}%"></div>
      </div>
    </div>

    <div class="editorial-card rounded-3xl p-4 sm:p-5">
      <div class="flex items-center justify-between">
        <span class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "kpiMonthlySets"))}</span>
        <span class="w-8 h-8 rounded-xl bg-amber-50 border border-amber-200 flex items-center justify-center text-sm">⚡</span>
      </div>
      <div class="mt-2.5 flex items-baseline gap-1.5">
        <span class="text-2xl sm:text-3xl font-extrabold text-ink tabular-nums">${monthTotalSets}</span>
        <span class="text-xs font-bold text-warm-500">${escapeHtml(t(state.lang, "setsUnit"))}</span>
      </div>
      <div class="mt-2 text-[11px] font-semibold text-warm-500 tabular-nums">${escapeHtml(t(state.lang, "totalVolume"))}: ${monthTotalVol.toLocaleString()} ${state.weightUnit}</div>
    </div>

    <div class="editorial-card rounded-3xl p-4 sm:p-5">
      <div class="flex items-center justify-between">
        <span class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "kpiLatestBody"))}</span>
        <span class="w-8 h-8 rounded-xl bg-sky-50 border border-sky-200 flex items-center justify-center text-sm">⚖️</span>
      </div>
      <div class="mt-2.5 flex items-baseline gap-1.5">
        <span class="text-2xl sm:text-3xl font-extrabold text-ink tabular-nums">${latestBody?.weightKg != null ? Number(latestBody.weightKg).toFixed(1) : "—"}</span>
        <span class="text-xs font-bold text-warm-500">kg</span>
      </div>
      <div class="mt-2 text-[11px] font-semibold text-warm-500 tabular-nums">
        ${latestBody?.bodyFatPercent != null ? `${escapeHtml(t(state.lang, "bodyFatLabel"))} ${Number(latestBody.bodyFatPercent).toFixed(1)}%` : "—"}
        ${latestBody?.muscleMassKg != null ? ` · ${escapeHtml(t(state.lang, "muscleLabel"))} ${Number(latestBody.muscleMassKg).toFixed(1)}kg` : ""}
      </div>
    </div>
  `;

  // Calendar Month Title & Weekdays
  document.getElementById("cal-month-label").textContent = t(state.lang, "monthFormat", state.calYear, state.calMonth);
  const weekdays = t(state.lang, "weekdays");
  document.getElementById("cal-weekdays").innerHTML = weekdays
    .map((w, i) => `<div class="${i >= 5 ? "text-orange-600" : ""}">${escapeHtml(w)}</div>`)
    .join("");

  // Build Month Grid (Monday first)
  const firstDay = new Date(state.calYear, state.calMonth - 1, 1);
  const daysInMonth = new Date(state.calYear, state.calMonth, 0).getDate();
  const leadingBlanks = (firstDay.getDay() + 6) % 7;

  let gridHtml = "";
  for (let i = 0; i < leadingBlanks; i++) {
    gridHtml += `<div class="aspect-square rounded-2xl bg-warm-100/40"></div>`;
  }

  for (let d = 1; d <= daysInMonth; d++) {
    const dateStr = `${state.calYear}-${String(state.calMonth).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
    const daySessions = sessionsByDate.get(dateStr) || [];
    const checked = daySessions.length > 0;
    const isToday = dateStr === today;
    const isPast = dateStr < today;
    const isSelected = dateStr === state.selectedDate;
    const totalSets = daySessions.reduce((acc, s) => acc + (s.sets?.length || 0), 0);

    let tileClass = "cal-day-future";
    if (checked) tileClass = "cal-day-checked";
    else if (isPast) tileClass = "cal-day-missed";

    gridHtml += `
      <button
        type="button"
        data-cal-date="${dateStr}"
        class="cal-day ${tileClass} ${isToday ? "cal-day-today" : ""} ${isSelected ? "cal-day-selected" : ""} aspect-square p-1.5 sm:p-2 flex flex-col justify-between text-left cursor-pointer"
      >
        <div class="flex items-center justify-between w-full gap-0.5">
          <span class="text-[11px] sm:text-sm font-extrabold tabular-nums leading-none ${
            checked ? "text-emerald-950" : isToday ? "text-orange-700" : isPast ? "text-warm-500" : "text-ink"
          }">${d}</span>
          ${
            checked
              ? `<span class="w-3.5 h-3.5 sm:w-5 sm:h-5 shrink-0 rounded-full bg-emerald-500 text-white text-[8px] sm:text-[10px] font-black flex items-center justify-center shadow-sm">✓</span>`
              : isPast
                ? `<span class="w-1.5 h-1.5 shrink-0 rounded-full bg-rose-300" title="${escapeHtml(t(state.lang, "missedDay"))}"></span>`
                : isToday
                  ? `<span class="w-2 h-2 shrink-0 rounded-full bg-orange-500 animate-pulse"></span>`
                  : ""
          }
        </div>
        <div class="w-full">
          ${
            checked
              ? `<div class="text-[9px] sm:text-[10px] font-extrabold text-emerald-800 bg-white/85 rounded-md px-0.5 sm:px-1 py-0.5 whitespace-nowrap overflow-hidden tabular-nums text-center">${totalSets}<span class="hidden sm:inline"> </span>${escapeHtml(state.lang === "en" ? "s" : state.lang === "ja" ? "S" : state.lang === "ko" ? "S" : "组")}<span class="hidden sm:inline">${state.lang === "en" ? "ets" : state.lang === "ja" ? "et" : ""}</span></div>`
              : isToday
                ? `<div class="text-[9px] font-extrabold text-orange-700 truncate">${escapeHtml(t(state.lang, "todayTag"))}</div>`
                : isPast
                  ? `<div class="hidden sm:block text-[9px] font-semibold text-warm-500/75 truncate">${escapeHtml(t(state.lang, "missedDay"))}</div>`
                  : ""
          }
        </div>
      </button>
    `;
  }

  const calGrid = document.getElementById("cal-grid");
  calGrid.innerHTML = gridHtml;
  calGrid.querySelectorAll("[data-cal-date]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.selectedDate = btn.dataset.calDate;
      renderCalendarView();
    });
  });

  // Render Daily Inspector
  renderDailyInspector(sessionsByDate.get(state.selectedDate) || []);
}

function renderDailyInspector(daySessions) {
  const container = document.getElementById("daily-inspector");
  const today = todayIso();
  const isFuture = state.selectedDate > today;
  const machineMap = new Map(state.machines.map((m) => [m.id, m]));

  if (!daySessions.length) {
    container.innerHTML = `
      <div class="flex items-center justify-between gap-2 pb-4 border-b border-warm-200">
        <div>
          <span class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "dailyDetailTitle"))}</span>
          <h3 class="text-lg font-extrabold text-ink tabular-nums mt-0.5">${escapeHtml(state.selectedDate)}</h3>
        </div>
        <span class="px-3 py-1 rounded-full text-xs font-extrabold ${
          isFuture
            ? "bg-orange-50 text-orange-700 border border-orange-200"
            : "bg-rose-50 text-rose-700 border border-rose-200"
        }">
          ${escapeHtml(t(state.lang, isFuture ? "futureDay" : "missedDay"))}
        </span>
      </div>

      <div class="py-8 text-center space-y-3">
        <div class="w-16 h-16 mx-auto rounded-3xl tactile-well flex items-center justify-center text-3xl">
          ${isFuture ? "🗓️" : "🌿"}
        </div>
        <h4 class="text-base font-extrabold text-ink">${escapeHtml(t(state.lang, isFuture ? "noWorkoutFuture" : "noWorkoutDay"))}</h4>
        <p class="text-xs leading-relaxed text-warm-500 max-w-xs mx-auto">
          ${escapeHtml(t(state.lang, isFuture ? "noWorkoutFutureDesc" : "noWorkoutDesc"))}
        </p>
      </div>
    `;
    return;
  }

  // Render all sessions on the selected date
  const sessionsHtml = daySessions
    .map((session) => {
      const sets = Array.isArray(session.sets) ? session.sets : [];
      const duration = parseMinutes(session.startedAt, session.endedAt);
      const volume = Math.round(computeSessionVolume(session));
      const startTime = (session.startedAt || "").slice(11, 16);
      const endTime = (session.endedAt || "").slice(11, 16);

      // Group sets by machineId
      const grouped = new Map();
      for (const s of sets) {
        const key = s.machineId || s.machineNumber || s.machineName;
        const arr = grouped.get(key) || [];
        arr.push(s);
        grouped.set(key, arr);
      }

      const bodyItems = [
        { k: "weightKg", label: t(state.lang, "weightLabel"), unit: "kg" },
        { k: "bodyFatPercent", label: t(state.lang, "bodyFatLabel"), unit: "%" },
        { k: "muscleMassKg", label: t(state.lang, "muscleLabel"), unit: "kg" },
        { k: "bodyWaterPercent", label: t(state.lang, "waterLabel"), unit: "%" },
        { k: "bmi", label: t(state.lang, "bmiLabel"), unit: "" },
        { k: "basalMetabolism", label: t(state.lang, "bmrLabel"), unit: "kcal" },
        { k: "visceralFat", label: t(state.lang, "visceralLabel"), unit: "" },
      ].filter((item) => session[item.k] !== null && session[item.k] !== undefined);

      const setsHtml = Array.from(grouped.entries())
        .map(([key, mSets]) => {
          const machine = machineMap.get(key);
          const mNum = machine?.number || mSets[0]?.machineNumber || "-";
          const mName = machine ? getLocalizedMachineName(machine, state.lang) : mSets[0]?.machineName || key;
          const mIcon = machine?.icon || "🏋️";
          const chips = mSets
            .sort((a, b) => (a.setIndex || 0) - (b.setIndex || 0))
            .map((set) => {
              const wStr = formatWeight(set.weightLb ?? set.weightKg ?? 0, state.weightUnit);
              return `<span class="inline-flex items-center gap-1 px-2.5 py-1 rounded-xl bg-white border border-warm-200 text-[11px] font-bold text-ink tabular-nums shadow-xs">
                <span class="text-warm-500">#${set.setIndex || 1}</span>
                <span>${escapeHtml(wStr)} × ${set.reps || 0}</span>
              </span>`;
            })
            .join("");

          return `
            <div class="rounded-2xl tactile-well p-3 space-y-2">
              <div class="flex items-center justify-between gap-2">
                <div class="flex items-center gap-2 min-w-0">
                  <span class="px-2 py-0.5 rounded-lg bg-ink text-white text-[11px] font-extrabold tabular-nums">#${escapeHtml(mNum)}</span>
                  <span class="text-sm font-extrabold text-ink truncate">${escapeHtml(mIcon)} ${escapeHtml(mName)}</span>
                </div>
                <span class="text-[11px] font-bold text-emerald-700 shrink-0">${mSets.length} ${escapeHtml(t(state.lang, "setsUnit"))}</span>
              </div>
              <div class="flex flex-wrap gap-1.5">${chips}</div>
            </div>
          `;
        })
        .join("");

      return `
        <div class="space-y-4">
          <!-- Session Summary Bar -->
          <div class="grid grid-cols-3 gap-2">
            <div class="tactile-well rounded-2xl p-2.5 text-center">
              <div class="text-[10px] font-bold text-warm-500">${escapeHtml(t(state.lang, "durationLabel"))}</div>
              <div class="text-sm font-extrabold text-ink tabular-nums mt-0.5">${duration != null ? `${duration} ${escapeHtml(t(state.lang, "minutesUnit"))}` : `${startTime || "—"}`}</div>
              ${startTime && endTime ? `<div class="text-[10px] text-warm-500 tabular-nums">${startTime}-${endTime}</div>` : ""}
            </div>
            <div class="tactile-well rounded-2xl p-2.5 text-center">
              <div class="text-[10px] font-bold text-warm-500">${escapeHtml(t(state.lang, "setsUnit"))}</div>
              <div class="text-sm font-extrabold text-emerald-700 tabular-nums mt-0.5">${sets.length}</div>
              <div class="text-[10px] text-warm-500">${grouped.size} ${escapeHtml(t(state.lang, "machinesUnit"))}</div>
            </div>
            <div class="tactile-well rounded-2xl p-2.5 text-center">
              <div class="text-[10px] font-bold text-warm-500">${escapeHtml(t(state.lang, "totalVolume"))}</div>
              <div class="text-sm font-extrabold text-orange-700 tabular-nums mt-0.5">${volume.toLocaleString()}</div>
              <div class="text-[10px] text-warm-500">${state.weightUnit}</div>
            </div>
          </div>

          <!-- Pre-workout Vitals -->
          ${
            session.systolic || session.pulse
              ? `
                <div class="rounded-2xl bg-rose-50/60 border border-rose-200/70 p-3 flex items-center justify-between gap-2">
                  <div class="text-xs font-extrabold text-rose-900 flex items-center gap-1.5">
                    <span>🫀</span> ${escapeHtml(t(state.lang, "preWorkoutVitals"))}
                  </div>
                  <div class="flex items-center gap-3 text-xs font-extrabold tabular-nums text-ink">
                    <span>${escapeHtml(t(state.lang, "bpLabel"))} ${session.systolic ?? "-"}/${session.diastolic ?? "-"}</span>
                    <span class="text-emerald-700">${session.pulse ?? "-"} bpm</span>
                  </div>
                </div>
              `
              : ""
          }

          <!-- Post-workout Body Metrics -->
          ${
            bodyItems.length
              ? `
                <div>
                  <div class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500 mb-2">${escapeHtml(t(state.lang, "postWorkoutBody"))}</div>
                  <div class="grid grid-cols-3 sm:grid-cols-4 gap-2">
                    ${bodyItems
                      .map(
                        (item) => `
                          <div class="rounded-xl bg-white border border-warm-200 p-2 text-center shadow-xs">
                            <div class="text-[10px] font-semibold text-warm-500 truncate">${escapeHtml(item.label)}</div>
                            <div class="text-xs font-extrabold text-ink tabular-nums mt-0.5">${Number(session[item.k]).toFixed(item.k === "basalMetabolism" ? 0 : 1)}${item.unit}</div>
                          </div>
                        `
                      )
                      .join("")}
                  </div>
                </div>
              `
              : ""
          }

          <!-- Sets List -->
          <div>
            <div class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500 mb-2">${escapeHtml(t(state.lang, "setRecordsTitle"))}</div>
            <div class="space-y-2.5 max-h-[340px] overflow-y-auto pr-1">${setsHtml}</div>
          </div>
        </div>
      `;
    })
    .join(`<hr class="my-5 border-warm-200" />`);

  container.innerHTML = `
    <div class="flex items-center justify-between gap-2 pb-4 mb-4 border-b border-warm-200">
      <div>
        <span class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "dailyDetailTitle"))}</span>
        <h3 class="text-lg font-extrabold text-ink tabular-nums mt-0.5">${escapeHtml(state.selectedDate)}</h3>
      </div>
      <span class="px-3 py-1 rounded-full text-xs font-extrabold bg-emerald-50 text-emerald-700 border border-emerald-200 flex items-center gap-1">
        <span>✓</span> ${escapeHtml(t(state.lang, "checkedIn"))}
      </span>
    </div>
    ${sessionsHtml}
  `;
}

// ==================== VIEW 2: FITNESS REPORTS ====================

function getCurrentWeekBounds() {
  const nowD = new Date();
  const mondayOffset = (nowD.getDay() + 6) % 7;
  const start = new Date(nowD);
  start.setDate(nowD.getDate() - mondayOffset);
  const end = new Date(start);
  end.setDate(start.getDate() + 6);
  const fmt = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  return { startStr: fmt(start), endStr: fmt(end) };
}

function getFilteredReportSessions() {
  const today = todayIso();
  if (state.reportRange === "week") {
    const { startStr, endStr } = getCurrentWeekBounds();
    return state.sessions.filter((s) => s.date >= startStr && s.date <= endStr);
  }
  if (state.reportRange === "month") {
    const prefix = `${state.calYear}-${String(state.calMonth).padStart(2, "0")}`;
    return state.sessions.filter((s) => (s.date || "").startsWith(prefix));
  }
  if (state.reportRange === "30d") {
    const cutoff = new Date();
    cutoff.setDate(cutoff.getDate() - 30);
    const cutoffStr = `${cutoff.getFullYear()}-${String(cutoff.getMonth() + 1).padStart(2, "0")}-${String(cutoff.getDate()).padStart(2, "0")}`;
    return state.sessions.filter((s) => s.date >= cutoffStr && s.date <= today);
  }
  return [...state.sessions];
}

function renderPeriodTrainingLog(sessions) {
  const container = document.getElementById("report-period-log");
  if (!container) return;

  if (!sessions.length) {
    container.innerHTML = `<div class="py-8 text-center text-xs font-semibold text-warm-500">${escapeHtml(t(state.lang, "noReportData"))}</div>`;
    return;
  }

  const machineMap = new Map(state.machines.map((m) => [m.id, m]));
  const sorted = [...sessions].sort((a, b) => (b.date || "").localeCompare(a.date || ""));

  container.innerHTML = sorted
    .map((s) => {
      const sets = Array.isArray(s.sets) ? s.sets : [];
      const dur = parseMinutes(s.startedAt, s.endedAt);
      const vol = Math.round(computeSessionVolume(s));
      const grouped = new Map();
      const parts = new Set();

      for (const set of sets) {
        const key = set.machineId || set.machineNumber || set.machineName;
        const m = machineMap.get(key);
        const pGroup = normalizeBodyPartGroup(m?.bodyPart || m?.translations?.ja?.bodyPart || "");
        if (pGroup !== "other") parts.add(getBodyPartGroupLabel(pGroup, state.lang));
        const cur = grouped.get(key) || {
          name: m ? getLocalizedMachineName(m, state.lang) : set.machineName || key,
          number: m?.number || set.machineNumber || "-",
          cat: m ? getMachineCategory(m) : "gym",
          count: 0,
          maxLb: 0,
        };
        cur.count += 1;
        cur.maxLb = Math.max(cur.maxLb, Number(set.weightLb ?? set.weightKg ?? 0));
        grouped.set(key, cur);
      }

      const partBadges = Array.from(parts)
        .map((p) => `<span class="px-2 py-0.5 rounded-lg bg-orange-50 text-orange-800 border border-orange-200 text-[10px] font-extrabold">${escapeHtml(p)}</span>`)
        .join("");

      const machineChips = Array.from(grouped.values())
        .map(
          (item) => `
            <span class="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-xl bg-white border border-warm-200 text-[11px] font-bold text-ink shadow-xs">
              <span class="px-1.5 py-0.5 rounded bg-ink text-white text-[9px] font-extrabold tabular-nums">#${escapeHtml(item.number)}</span>
              <span>${escapeHtml(item.name)}</span>
              <span class="text-emerald-700 tabular-nums">${item.count}${escapeHtml(t(state.lang, "setsUnit"))}</span>
              ${item.maxLb > 0 ? `<span class="text-warm-500 tabular-nums">· ${escapeHtml(formatWeight(item.maxLb, state.weightUnit))}</span>` : ""}
            </span>
          `
        )
        .join("");

      return `
        <div
          data-jump-cal-date="${escapeHtml(s.date)}"
          class="rounded-2xl tactile-well p-3.5 sm:p-4 hover:border-orange-300 transition-all cursor-pointer space-y-2.5"
        >
          <div class="flex flex-wrap items-center justify-between gap-2">
            <div class="flex flex-wrap items-center gap-2">
              <span class="px-2.5 py-1 rounded-xl bg-ink text-white text-xs font-extrabold tabular-nums">${escapeHtml(s.date)}</span>
              ${partBadges}
            </div>
            <div class="flex items-center gap-3 text-xs font-extrabold tabular-nums text-warm-700">
              <span>${sets.length} ${escapeHtml(t(state.lang, "setsUnit"))}</span>
              <span class="text-orange-700">${vol.toLocaleString()} ${state.weightUnit}</span>
              ${dur != null ? `<span class="text-warm-500">${dur} ${escapeHtml(t(state.lang, "minutesUnit"))}</span>` : ""}
            </div>
          </div>
          <div class="flex flex-wrap gap-1.5">${machineChips}</div>
        </div>
      `;
    })
    .join("");

  container.querySelectorAll("[data-jump-cal-date]").forEach((row) => {
    row.addEventListener("click", () => {
      const dateStr = row.dataset.jumpCalDate;
      if (!dateStr) return;
      const [y, m] = dateStr.split("-").map(Number);
      state.calYear = y;
      state.calMonth = m;
      state.selectedDate = dateStr;
      switchView("calendar");
    });
  });
}

function renderReportsView() {
  // Highlight active range button
  document.querySelectorAll(".range-btn").forEach((btn) => {
    const active = btn.dataset.range === state.reportRange;
    btn.className = `range-btn px-3 py-1.5 rounded-xl text-xs font-bold cursor-pointer transition-all ${
      active ? "bg-white text-ink shadow-sm" : "text-warm-500 hover:text-ink"
    }`;
  });

  const filtered = getFilteredReportSessions();
  const rangeLabel =
    state.reportRange === "month"
      ? t(state.lang, "monthFormat", state.calYear, state.calMonth)
      : state.reportRange === "week"
        ? (() => {
            const { startStr, endStr } = getCurrentWeekBounds();
            return `${t(state.lang, "rangeWeek")} (${startStr.slice(5)} ~ ${endStr.slice(5)})`;
          })()
        : t(state.lang, { "30d": "range30d", all: "rangeAll" }[state.reportRange]);
  document.getElementById("report-subtitle-line").textContent = `${rangeLabel} · ${t(state.lang, "reportSubtitle")}`;

  // KPI strip
  const workoutDays = new Set(filtered.map((s) => s.date)).size;
  const totalSets = filtered.reduce((acc, s) => acc + (s.sets?.length || 0), 0);
  const totalVol = Math.round(filtered.reduce((acc, s) => acc + computeSessionVolume(s), 0));
  const avgDurationList = filtered.map((s) => parseMinutes(s.startedAt, s.endedAt)).filter((v) => v != null);
  const avgMin = avgDurationList.length ? Math.round(avgDurationList.reduce((a, b) => a + b, 0) / avgDurationList.length) : 0;

  document.getElementById("report-kpi-grid").innerHTML = `
    <div class="editorial-card rounded-3xl p-4 sm:p-5">
      <div class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "checkedIn"))}</div>
      <div class="mt-2 flex items-baseline gap-1.5">
        <span class="text-2xl sm:text-3xl font-extrabold text-emerald-700 tabular-nums">${workoutDays}</span>
        <span class="text-xs font-bold text-warm-500">${escapeHtml(t(state.lang, "daysUnit"))}</span>
      </div>
    </div>
    <div class="editorial-card rounded-3xl p-4 sm:p-5">
      <div class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "setsUnit"))}</div>
      <div class="mt-2 flex items-baseline gap-1.5">
        <span class="text-2xl sm:text-3xl font-extrabold text-ink tabular-nums">${totalSets}</span>
        <span class="text-xs font-bold text-warm-500">${escapeHtml(t(state.lang, "setsUnit"))}</span>
      </div>
    </div>
    <div class="editorial-card rounded-3xl p-4 sm:p-5">
      <div class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "totalVolume"))}</div>
      <div class="mt-2 flex items-baseline gap-1.5">
        <span class="text-2xl sm:text-3xl font-extrabold text-orange-600 tabular-nums">${totalVol.toLocaleString()}</span>
        <span class="text-xs font-bold text-warm-500">${state.weightUnit}</span>
      </div>
    </div>
    <div class="editorial-card rounded-3xl p-4 sm:p-5">
      <div class="text-[11px] font-extrabold uppercase tracking-wider text-warm-500">${escapeHtml(t(state.lang, "durationLabel"))}</div>
      <div class="mt-2 flex items-baseline gap-1.5">
        <span class="text-2xl sm:text-3xl font-extrabold text-ink tabular-nums">${avgMin || "—"}</span>
        <span class="text-xs font-bold text-warm-500">${avgMin ? escapeHtml(t(state.lang, "minutesUnit")) : ""}</span>
      </div>
    </div>
  `;

  // Render Interactive Anatomical Body Heatmap + Period Training Log
  renderBodyHeatmap({
    containerId: "report-body-heatmap",
    sessions: filtered,
    machines: state.machines,
    lang: state.lang,
    weightUnit: state.weightUnit,
    periodLabel: rangeLabel,
  });
  renderPeriodTrainingLog(filtered);

  // Body metric toggle pills
  const metrics = [
    { k: "weightKg", label: t(state.lang, "weightLabel") },
    { k: "bodyFatPercent", label: t(state.lang, "bodyFatLabel") },
    { k: "muscleMassKg", label: t(state.lang, "muscleLabel") },
    { k: "bodyWaterPercent", label: t(state.lang, "waterLabel") },
    { k: "bmi", label: t(state.lang, "bmiLabel") },
    { k: "basalMetabolism", label: t(state.lang, "bmrLabel") },
    { k: "visceralFat", label: t(state.lang, "visceralLabel") },
  ];
  const pillsEl = document.getElementById("body-metric-pills");
  pillsEl.innerHTML = metrics
    .map(
      (m) => `
        <button type="button" data-body-metric="${m.k}" class="px-2.5 py-1 rounded-xl text-[11px] font-bold cursor-pointer transition-all ${
          state.bodyMetric === m.k
            ? "bg-orange-600 text-white shadow-sm"
            : "tactile-well text-warm-700 hover:text-ink"
        }">${escapeHtml(m.label)}</button>
      `
    )
    .join("");
  pillsEl.querySelectorAll("[data-body-metric]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.bodyMetric = btn.dataset.bodyMetric;
      renderReportsView();
    });
  });

  const emptyMsg = t(state.lang, "noReportData");
  const toggleEmpty = (id, isEmpty) => {
    const el = document.getElementById(id);
    if (!el) return;
    el.textContent = emptyMsg;
    el.classList.toggle("hidden", !isEmpty);
  };

  // Render Charts
  const hasSets = filtered.some((s) => (s.sets || []).length > 0);
  toggleEmpty("chart-volume-empty", !hasSets);
  toggleEmpty("chart-balance-empty", !hasSets);
  if (hasSets) {
    renderVolumeChart({
      canvasId: "chart-volume",
      sessions: filtered,
      weightUnit: state.weightUnit,
      lang: state.lang,
      onSelectDate: (dateStr) => {
        const [y, m] = dateStr.split("-").map(Number);
        state.calYear = y;
        state.calMonth = m;
        state.selectedDate = dateStr;
        switchView("calendar");
      },
    });
    renderBalanceChart({
      canvasId: "chart-balance",
      sessions: filtered,
      machines: state.machines,
      lang: state.lang,
    });
  } else {
    renderVolumeChart({ canvasId: "chart-volume", sessions: [], weightUnit: state.weightUnit, lang: state.lang });
    renderBalanceChart({ canvasId: "chart-balance", sessions: [], machines: [], lang: state.lang });
  }

  const hasBodyMetric = filtered.some((s) => s[state.bodyMetric] != null);
  toggleEmpty("chart-body-empty", !hasBodyMetric);
  renderBodyChart({
    canvasId: "chart-body",
    sessions: hasBodyMetric ? filtered : [],
    metricKey: state.bodyMetric,
    lang: state.lang,
  });

  const hasVitals = filtered.some((s) => Number(s.systolic) > 0 || Number(s.pulse) > 0);
  toggleEmpty("chart-vitals-empty", !hasVitals);
  renderVitalsChart({
    canvasId: "chart-vitals",
    sessions: hasVitals ? filtered : [],
    lang: state.lang,
  });

  // Render Personal Records Leaderboard
  renderPrLeaderboard(filtered);
}

function renderPrLeaderboard(sessions) {
  const container = document.getElementById("pr-leaderboard");
  const machineMap = new Map(state.machines.map((m) => [m.id, m]));
  const stats = new Map();

  for (const s of sessions) {
    for (const set of s.sets || []) {
      const id = set.machineId || set.machineNumber || set.machineName;
      const wLb = Number(set.weightLb ?? set.weightKg ?? 0);
      const reps = Number(set.reps) || 0;
      const vol = fromLb(wLb, state.weightUnit) * reps;
      const cur = stats.get(id) || {
        id,
        number: set.machineNumber || "",
        fallbackName: set.machineName || id,
        maxLb: 0,
        sets: 0,
        volume: 0,
        lastDate: "",
      };
      cur.maxLb = Math.max(cur.maxLb, wLb);
      cur.sets += 1;
      cur.volume += vol;
      if (s.date > cur.lastDate) cur.lastDate = s.date;
      stats.set(id, cur);
    }
  }

  const rows = Array.from(stats.values()).sort((a, b) => b.volume - a.volume);
  if (!rows.length) {
    container.innerHTML = `<div class="py-8 text-center text-xs font-semibold text-warm-500">${escapeHtml(t(state.lang, "noReportData"))}</div>`;
    return;
  }

  container.innerHTML = `
    <table class="w-full text-left border-collapse min-w-[540px]">
      <thead>
        <tr class="border-b border-warm-200 text-[11px] font-extrabold uppercase tracking-wider text-warm-500">
          <th class="py-2.5 pr-3">Machine</th>
          <th class="py-2.5 px-3 text-right">${escapeHtml(t(state.lang, "maxWeightCol"))}</th>
          <th class="py-2.5 px-3 text-right">${escapeHtml(t(state.lang, "totalSetsCol"))}</th>
          <th class="py-2.5 px-3 text-right">${escapeHtml(t(state.lang, "totalVolCol"))}</th>
          <th class="py-2.5 pl-3 text-right">${escapeHtml(t(state.lang, "lastTrainedCol"))}</th>
        </tr>
      </thead>
      <tbody class="divide-y divide-warm-100 text-xs sm:text-sm">
        ${rows
          .map((r, idx) => {
            const m = machineMap.get(r.id);
            const mName = m ? getLocalizedMachineName(m, state.lang) : r.fallbackName;
            const mPart = m ? getLocalizedBodyPart(m, state.lang) : "";
            const mNum = m?.number || r.number || "-";
            return `
              <tr class="hover:bg-warm-50 transition-colors">
                <td class="py-3 pr-3">
                  <div class="flex items-center gap-2.5">
                    <span class="w-6 h-6 rounded-lg ${idx < 3 ? "bg-orange-100 text-orange-700" : "bg-warm-100 text-warm-500"} text-[11px] font-extrabold flex items-center justify-center tabular-nums">${idx + 1}</span>
                    <span class="px-2 py-0.5 rounded-md bg-ink text-white text-[10px] font-extrabold tabular-nums">#${escapeHtml(mNum)}</span>
                    <div>
                      <div class="font-extrabold text-ink">${escapeHtml(mName)}</div>
                      ${mPart ? `<div class="text-[10px] font-semibold text-warm-500">${escapeHtml(mPart)}</div>` : ""}
                    </div>
                  </div>
                </td>
                <td class="py-3 px-3 text-right font-extrabold text-orange-700 tabular-nums">${escapeHtml(formatWeight(r.maxLb, state.weightUnit))}</td>
                <td class="py-3 px-3 text-right font-bold text-ink tabular-nums">${r.sets}</td>
                <td class="py-3 px-3 text-right font-bold text-emerald-700 tabular-nums">${Math.round(r.volume).toLocaleString()} ${state.weightUnit}</td>
                <td class="py-3 pl-3 text-right text-xs font-semibold text-warm-500 tabular-nums">${escapeHtml(r.lastDate)}</td>
              </tr>
            `;
          })
          .join("")}
      </tbody>
    </table>
  `;
}

// ==================== VIEW 3: MACHINE MANAGER ====================

function getMachineI18nStatus(m) {
  const tr = m.translations || {};
  const langsPresent = LANGUAGES.filter((l) => {
    if (l.code === "ja") return Boolean((tr.ja?.name || m.name || "").trim());
    return Boolean((tr[l.code]?.name || "").trim());
  }).length;
  const hasDesc = Boolean(
    (m.description || "").trim() ||
      LANGUAGES.some((l) => Boolean((tr[l.code]?.description || "").trim()))
  );
  return { langsPresent, hasDesc, complete: langsPresent === 4 && hasDesc };
}

function renderMachinesView() {
  const gymMachines = state.machines.filter((m) => getMachineCategory(m) === "gym");
  const homeMachines = state.machines.filter((m) => getMachineCategory(m) === "home");
  const activePool = state.machineCategoryTab === "home" ? homeMachines : gymMachines;

  // Render Gym vs Home Dual Category Cards
  const catTabsEl = document.getElementById("machine-category-tabs");
  if (catTabsEl) {
    const isGym = state.machineCategoryTab === "gym";
    catTabsEl.innerHTML = `
      <button type="button" data-cat-tab="gym" class="rounded-3xl p-4 sm:p-5 text-left transition-all cursor-pointer ${
        isGym ? "category-tab-active-gym" : "editorial-card editorial-card-hover text-ink"
      }">
        <div class="flex items-center justify-between gap-2">
          <span class="text-xl sm:text-2xl">🏋️</span>
          <span class="px-2.5 py-0.5 rounded-full text-xs font-extrabold tabular-nums ${
            isGym ? "bg-orange-500 text-white" : "tactile-well text-warm-700"
          }">${gymMachines.length}</span>
        </div>
        <div class="mt-2.5 text-sm sm:text-base font-extrabold">${escapeHtml(t(state.lang, "categoryGym"))}</div>
        <div class="text-[11px] mt-0.5 ${isGym ? "text-stone-300" : "text-warm-500"}">${escapeHtml(t(state.lang, "categoryGymSub"))}</div>
      </button>

      <button type="button" data-cat-tab="home" class="rounded-3xl p-4 sm:p-5 text-left transition-all cursor-pointer ${
        !isGym ? "category-tab-active-home" : "editorial-card editorial-card-hover text-ink"
      }">
        <div class="flex items-center justify-between gap-2">
          <span class="text-xl sm:text-2xl">🏠</span>
          <span class="px-2.5 py-0.5 rounded-full text-xs font-extrabold tabular-nums ${
            !isGym ? "bg-white text-emerald-800" : "tactile-well text-warm-700"
          }">${homeMachines.length}</span>
        </div>
        <div class="mt-2.5 text-sm sm:text-base font-extrabold">${escapeHtml(t(state.lang, "categoryHome"))}</div>
        <div class="text-[11px] mt-0.5 ${!isGym ? "text-emerald-100" : "text-warm-500"}">${escapeHtml(t(state.lang, "categoryHomeSub"))}</div>
      </button>
    `;

    catTabsEl.querySelectorAll("[data-cat-tab]").forEach((btn) => {
      btn.addEventListener("click", () => {
        state.machineCategoryTab = btn.dataset.catTab;
        state.machineBodyPartFilter = "all";
        renderMachinesView();
      });
    });
  }

  // Show/Hide Home Workout Guide Banner
  const homeGuideBanner = document.getElementById("home-guide-banner");
  if (homeGuideBanner) {
    homeGuideBanner.classList.toggle("hidden", state.machineCategoryTab !== "home");
    const tipsEl = document.getElementById("home-guide-tips");
    const tips = t(state.lang, "homeGuideTips");
    if (tipsEl && Array.isArray(tips)) {
      tipsEl.innerHTML = tips
        .map(
          (tip) => `<div class="rounded-xl bg-white/85 border border-emerald-200/70 px-3 py-2 text-[11px] font-semibold text-warm-700 shadow-xs">${escapeHtml(tip)}</div>`
        )
        .join("");
    }
  }

  // Build Body Part Filter Pills for active category
  const groupsPresent = new Set(
    activePool.map((m) => normalizeBodyPartGroup(m.bodyPart || m.translations?.ja?.bodyPart))
  );
  const filtersEl = document.getElementById("machine-bodypart-filters");
  const filterOptions = [
    { key: "all", label: t(state.lang, "allBodyParts") },
    ...Array.from(groupsPresent).map((g) => ({ key: g, label: getBodyPartGroupLabel(g, state.lang) })),
  ];

  filtersEl.innerHTML = filterOptions
    .map(
      (opt) => `
        <button type="button" data-bp-filter="${opt.key}" class="px-3 py-1.5 rounded-xl text-xs font-bold cursor-pointer transition-all ${
          state.machineBodyPartFilter === opt.key
            ? "bg-ink text-white shadow-sm"
            : "tactile-well text-warm-700 hover:text-ink"
        }">${escapeHtml(opt.label)}</button>
      `
    )
    .join("");

  filtersEl.querySelectorAll("[data-bp-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.machineBodyPartFilter = btn.dataset.bpFilter;
      renderMachinesView();
    });
  });

  // Apply Filters within active category
  const q = state.machineSearch.trim().toLowerCase();
  const filtered = activePool.filter((m) => {
    if (state.machineBodyPartFilter !== "all") {
      const g = normalizeBodyPartGroup(m.bodyPart || m.translations?.ja?.bodyPart);
      if (g !== state.machineBodyPartFilter) return false;
    }
    if (state.machineMissingOnly && getMachineI18nStatus(m).complete) {
      return false;
    }
    if (q) {
      const haystack = [
        m.id,
        m.number,
        m.name,
        m.bodyPart,
        m.description,
        ...LANGUAGES.flatMap((l) => [
          m.translations?.[l.code]?.name,
          m.translations?.[l.code]?.bodyPart,
          m.translations?.[l.code]?.description,
        ]),
      ]
        .filter(Boolean)
        .join(" ")
        .toLowerCase();
      if (!haystack.includes(q)) return false;
    }
    return true;
  });

  document.getElementById("machine-count-badge").textContent = t(state.lang, "machineCountLabel", filtered.length);

  const grid = document.getElementById("machines-grid");
  if (!filtered.length) {
    if (state.machineCategoryTab === "home" && homeMachines.length === 0) {
      grid.innerHTML = `
        <div class="col-span-full editorial-card rounded-3xl py-12 px-6 text-center space-y-3">
          <div class="w-16 h-16 mx-auto rounded-3xl tactile-well flex items-center justify-center text-3xl">🏠</div>
          <h4 class="text-base font-extrabold text-ink">${escapeHtml(t(state.lang, "homeEmptyTitle"))}</h4>
          <p class="text-xs text-warm-500 max-w-md mx-auto leading-relaxed">${escapeHtml(t(state.lang, "homeEmptyDesc"))}</p>
        </div>
      `;
    } else {
      grid.innerHTML = `
        <div class="col-span-full editorial-card rounded-3xl py-14 text-center space-y-2">
          <div class="text-3xl">${state.machineCategoryTab === "home" ? "🏠" : "🏋️"}</div>
          <div class="text-sm font-extrabold text-ink">No machines matched</div>
        </div>
      `;
    }
    return;
  }

  grid.innerHTML = filtered
    .map((m) => {
      const name = getLocalizedMachineName(m, state.lang);
      const part = getLocalizedBodyPart(m, state.lang);
      const desc = getLocalizedDescription(m, state.lang);
      const status = getMachineI18nStatus(m);

      const langBadges = LANGUAGES.map((l) => {
        const hasName = l.code === "ja" ? Boolean((m.translations?.ja?.name || m.name || "").trim()) : Boolean((m.translations?.[l.code]?.name || "").trim());
        const hasD = Boolean((m.translations?.[l.code]?.description || (l.code === "ja" ? m.description : "") || "").trim());
        return `<span title="${l.label}${hasD ? " + desc" : ""}" class="px-1.5 py-0.5 rounded-md text-[10px] font-extrabold border ${
          hasName && hasD
            ? "bg-emerald-50 text-emerald-700 border-emerald-200"
            : hasName
              ? "bg-amber-50 text-amber-800 border-amber-200"
              : "bg-warm-100 text-warm-500 border-warm-200 opacity-60"
        }">${l.short}</span>`;
      }).join("");

      return `
        <article class="editorial-card editorial-card-hover rounded-3xl overflow-hidden flex flex-col">
          <!-- Photo Banner -->
          <div class="relative h-44 bg-gradient-to-br from-[#EFEAE0] to-[#F7F4EE] border-b border-warm-200 flex items-center justify-center p-3 overflow-hidden">
            <div data-machine-img="${escapeHtml(m.id)}" class="w-full h-full flex items-center justify-center">
              <div class="flex flex-col items-center justify-center text-warm-500/70">
                <span class="text-4xl">${escapeHtml(m.icon || "🏋️")}</span>
              </div>
            </div>

            <!-- Number Ribbon -->
            <div class="absolute top-3 left-3 flex items-center gap-1.5">
              <span class="px-2.5 py-1 rounded-xl bg-ink text-white text-xs font-extrabold tabular-nums shadow-md">#${escapeHtml(m.number)}</span>
              <span class="px-2.5 py-1 rounded-xl bg-white/95 backdrop-blur border border-warm-200 text-[11px] font-extrabold text-emerald-800 shadow-xs">${escapeHtml(part)}</span>
            </div>

            <!-- i18n status badge -->
            <div class="absolute top-3 right-3">
              <span class="px-2 py-0.5 rounded-lg text-[10px] font-extrabold ${
                status.complete
                  ? "bg-emerald-600 text-white"
                  : "bg-amber-100 text-amber-900 border border-amber-300"
              }">${escapeHtml(t(state.lang, status.complete ? "i18nComplete" : "i18nPartial"))}</span>
            </div>
          </div>

          <!-- Card Body -->
          <div class="p-4 sm:p-5 flex-1 flex flex-col justify-between space-y-3.5">
            <div>
              <div class="flex items-start justify-between gap-2">
                <h3 class="text-base sm:text-lg font-extrabold text-ink leading-snug">
                  <span class="mr-1">${escapeHtml(m.icon || "🏋️")}</span>${escapeHtml(name)}
                </h3>
              </div>

              <!-- Secondary localized names preview -->
              <div class="mt-1.5 flex flex-wrap gap-x-2.5 gap-y-0.5 text-[11px] text-warm-500">
                ${LANGUAGES.filter((l) => l.code !== state.lang)
                  .map((l) => {
                    const n = m.translations?.[l.code]?.name || (l.code === "ja" ? m.name : "");
                    return n ? `<span><strong class="text-warm-700">${l.short}:</strong> ${escapeHtml(n)}</span>` : "";
                  })
                  .filter(Boolean)
                  .join("")}
              </div>

              <!-- Description -->
              <p class="mt-3 text-xs leading-relaxed ${desc ? "text-warm-700" : "text-warm-500 italic"} line-clamp-3">
                ${escapeHtml(desc || t(state.lang, "noDescriptionYet"))}
              </p>
            </div>

            <!-- Bottom Specs & Actions -->
            <div class="pt-3 border-t border-warm-200 space-y-3">
              <div class="flex items-center justify-between gap-2">
                <div class="flex items-center gap-2 text-xs font-extrabold tabular-nums">
                  <span class="px-2.5 py-1 rounded-xl tactile-well text-ink">${m.targetSets || 3} ${escapeHtml(t(state.lang, "setsUnit"))}</span>
                  <span class="px-2.5 py-1 rounded-xl tactile-well text-orange-700">${escapeHtml(formatWeight(m.defaultWeight || 40, state.weightUnit))}</span>
                </div>
                <div class="flex items-center gap-1">${langBadges}</div>
              </div>

              <div class="flex items-center gap-2">
                <button
                  type="button"
                  data-edit-machine="${escapeHtml(m.id)}"
                  class="flex-1 tactile-pill py-2 rounded-xl text-xs font-extrabold text-ink cursor-pointer"
                >
                  ✏️ ${escapeHtml(t(state.lang, "editMachine"))}
                </button>
              </div>
            </div>
          </div>
        </article>
      `;
    })
    .join("");

  // Bind Edit buttons
  grid.querySelectorAll("[data-edit-machine]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const m = state.machines.find((x) => x.id === btn.dataset.editMachine);
      if (m) openMachineModal(m);
    });
  });

  // Resolve Firebase Storage photos asynchronously
  filtered.forEach(async (m) => {
    if (!m.imageStorageUrl) return;
    const url = await resolveMachineImageUrl(m.imageStorageUrl);
    if (!url) return;
    const slot = grid.querySelector(`[data-machine-img="${CSS.escape(m.id)}"]`);
    if (slot) {
      slot.innerHTML = `<img src="${escapeHtml(url)}" alt="${escapeHtml(getLocalizedMachineName(m, state.lang))}" class="max-h-full max-w-full object-contain rounded-xl bg-white p-1.5 shadow-sm" loading="lazy" />`;
    }
  });
}

// ==================== MACHINE MODAL (ADD / EDIT + MULTILINGUAL + PHOTO) ====================

function updateModalCategoryToggle(category) {
  const val = category === "home" ? "home" : "gym";
  document.getElementById("m-category").value = val;
  document.querySelectorAll(".mcat-btn").forEach((btn) => {
    const active = btn.dataset.mcat === val;
    btn.className = `mcat-btn py-2 px-3 rounded-xl text-xs font-extrabold cursor-pointer transition-all flex items-center justify-center gap-1.5 ${
      active
        ? val === "home"
          ? "bg-emerald-600 text-white shadow-sm"
          : "bg-ink text-white shadow-sm"
        : "text-warm-600 hover:text-ink"
    }`;
  });
}

async function handleSeedHomePresets() {
  const presets = createHomeMachinePresets();
  if (state.demoMode) {
    const existingIds = new Set(state.machines.map((m) => m.id));
    const additions = presets.filter((p) => !existingIds.has(p.id));
    if (additions.length) {
      state.machines = sortMachinesByNumber([...state.machines, ...additions]);
      renderMachinesView();
    }
    showToast(t(state.lang, "toastHomeSeeded"), "success");
    return;
  }
  const btn = document.getElementById("btn-seed-home-presets");
  if (btn) btn.disabled = true;
  try {
    await Promise.all(
      presets.map((p) => {
        const { id, ...data } = p;
        return setDoc(doc(db, "machines", id), { ...data, updatedAt: Date.now() }, { merge: true });
      })
    );
    showToast(t(state.lang, "toastHomeSeeded"), "success");
  } catch (err) {
    console.error("Seed home presets failed:", err);
    showToast(err.message || "Import failed", "error");
  } finally {
    if (btn) btn.disabled = false;
  }
}

function openMachineModal(machine = null) {
  state.editingMachineId = machine ? machine.id : null;
  state.pendingPhotoFile = null;
  state.modalLangTab = "ja";

  document.getElementById("modal-title").textContent = t(
    state.lang,
    machine ? "modalEditTitle" : "modalAddTitle"
  );
  document.getElementById("lbl-m-default-weight").textContent = `${t(state.lang, "defaultWeightLabel")} (${state.weightUnit})`;

  const idInput = document.getElementById("m-id");
  const numInput = document.getElementById("m-number");
  const setsInput = document.getElementById("m-target-sets");
  const weightInput = document.getElementById("m-default-weight");
  const iconInput = document.getElementById("m-icon");
  const imgUrlInput = document.getElementById("m-image-url");
  const delBtn = document.getElementById("modal-delete-btn");

  if (machine) {
    updateModalCategoryToggle(getMachineCategory(machine));
    idInput.value = machine.id;
    idInput.readOnly = true;
    idInput.classList.add("opacity-60");
    numInput.value = machine.number || "";
    setsInput.value = machine.targetSets ?? 3;
    weightInput.value = fromLbInt(machine.defaultWeight ?? 40, state.weightUnit);
    iconInput.value = machine.icon || "🏋️";
    imgUrlInput.value = machine.imageStorageUrl || "";
    delBtn.classList.remove("hidden");

    state.modalTranslations = {
      ja: {
        name: machine.translations?.ja?.name || machine.name || "",
        bodyPart: machine.translations?.ja?.bodyPart || machine.bodyPart || "",
        description: machine.translations?.ja?.description || machine.description || "",
      },
      "zh-CN": {
        name: machine.translations?.["zh-CN"]?.name || "",
        bodyPart: machine.translations?.["zh-CN"]?.bodyPart || "",
        description: machine.translations?.["zh-CN"]?.description || "",
      },
      en: {
        name: machine.translations?.en?.name || "",
        bodyPart: machine.translations?.en?.bodyPart || "",
        description: machine.translations?.en?.description || "",
      },
      ko: {
        name: machine.translations?.ko?.name || "",
        bodyPart: machine.translations?.ko?.bodyPart || "",
        description: machine.translations?.ko?.description || "",
      },
    };
  } else {
    updateModalCategoryToggle(state.machineCategoryTab);
    idInput.value = "";
    idInput.readOnly = false;
    idInput.classList.remove("opacity-60");
    numInput.value = "";
    setsInput.value = 3;
    weightInput.value = fromLbInt(40, state.weightUnit);
    iconInput.value = "🏋️";
    imgUrlInput.value = "";
    delBtn.classList.add("hidden");

    state.modalTranslations = {
      ja: { name: "", bodyPart: "", description: "" },
      "zh-CN": { name: "", bodyPart: "", description: "" },
      en: { name: "", bodyPart: "", description: "" },
      ko: { name: "", bodyPart: "", description: "" },
    };
  }

  document.getElementById("modal-docid-preview").textContent = machine
    ? `Firestore: machines/${machine.id}`
    : "Firestore: machines/{id}";

  // Reset photo preview
  document.getElementById("photo-upload-progress-wrap").classList.add("hidden");
  updateModalPhotoPreview(imgUrlInput.value);

  // Render Icon Presets & 4-Lang BodyPart Quick Fill
  renderModalQuickTools();
  renderModalMultilingualFields();

  document.getElementById("machine-modal").classList.remove("hidden");
}

function closeMachineModal() {
  document.getElementById("machine-modal").classList.add("hidden");
  state.pendingPhotoFile = null;
}

async function updateModalPhotoPreview(urlOrGs, localObjectUrl = null) {
  const img = document.getElementById("photo-preview-img");
  const placeholder = document.getElementById("photo-placeholder");

  if (localObjectUrl) {
    img.src = localObjectUrl;
    img.classList.remove("hidden");
    placeholder.classList.add("hidden");
    return;
  }

  if (!urlOrGs || !urlOrGs.trim()) {
    img.src = "";
    img.classList.add("hidden");
    placeholder.classList.remove("hidden");
    return;
  }

  const resolved = await resolveMachineImageUrl(urlOrGs);
  if (resolved) {
    img.src = resolved;
    img.classList.remove("hidden");
    placeholder.classList.add("hidden");
  } else {
    img.src = "";
    img.classList.add("hidden");
    placeholder.classList.remove("hidden");
  }
}

function renderModalQuickTools() {
  const iconBar = document.getElementById("icon-preset-bar");
  iconBar.innerHTML = ICON_PRESETS.map(
    (ic) => `<button type="button" data-pick-icon="${ic}" class="w-8 h-8 rounded-lg tactile-pill flex items-center justify-center text-sm cursor-pointer">${ic}</button>`
  ).join("");
  iconBar.querySelectorAll("[data-pick-icon]").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.getElementById("m-icon").value = btn.dataset.pickIcon;
    });
  });

  const bpBar = document.getElementById("bodypart-quickfill-bar");
  bpBar.innerHTML = BODY_PART_PRESETS.map(
    (bp) => `<button type="button" data-quick-bp="${bp.key}" class="px-2.5 py-1 rounded-xl tactile-pill text-[11px] font-bold text-ink cursor-pointer">${bp.icon} ${escapeHtml(bp[state.lang] || bp.ja)}</button>`
  ).join("");

  bpBar.querySelectorAll("[data-quick-bp]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const preset = BODY_PART_PRESETS.find((b) => b.key === btn.dataset.quickBp);
      if (!preset) return;
      syncInputsIntoModalState();
      LANGUAGES.forEach((l) => {
        state.modalTranslations[l.code].bodyPart = preset[l.code];
      });
      if (!document.getElementById("m-icon").value.trim() || document.getElementById("m-icon").value === "🏋️") {
        document.getElementById("m-icon").value = preset.icon;
      }
      renderModalMultilingualFields();
    });
  });
}

function syncInputsIntoModalState() {
  const container = document.getElementById("multilingual-fields-container");
  container.querySelectorAll("[data-tr-lang]").forEach((el) => {
    const lang = el.dataset.trLang;
    const field = el.dataset.trField;
    if (state.modalTranslations[lang]) {
      state.modalTranslations[lang][field] = el.value;
    }
  });
}

function renderModalMultilingualFields() {
  // Update tab styles
  document.querySelectorAll(".mlang-tab").forEach((btn) => {
    const active = btn.dataset.mlang === state.modalLangTab;
    btn.className = `mlang-tab px-2.5 py-1 rounded-lg text-xs font-bold cursor-pointer transition-all ${
      active ? "bg-white text-ink shadow-sm" : "text-warm-500 hover:text-ink"
    }`;
  });
  const allBtn = document.querySelector('.mlang-tab[data-mlang="all"]');
  if (allBtn) allBtn.textContent = t(state.lang, "allLangsView");

  const langsToRender =
    state.modalLangTab === "all"
      ? LANGUAGES
      : LANGUAGES.filter((l) => l.code === state.modalLangTab);

  const container = document.getElementById("multilingual-fields-container");
  container.innerHTML = langsToRender
    .map((l) => {
      const vals = state.modalTranslations[l.code] || { name: "", bodyPart: "", description: "" };
      const isPrimary = l.code === "ja";
      return `
        <div class="rounded-2xl bg-warm-50 border border-warm-200 p-4 space-y-3">
          <div class="flex items-center justify-between">
            <span class="text-xs font-extrabold text-ink flex items-center gap-1.5">
              <span class="px-2 py-0.5 rounded-md bg-ink text-white text-[10px]">${l.short}</span>
              ${l.label}
              ${isPrimary ? `<span class="text-[10px] font-bold text-orange-700 bg-orange-50 px-1.5 py-0.5 rounded">Android Base *</span>` : ""}
            </span>
          </div>
          <div class="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label class="block text-[11px] font-bold text-warm-700 mb-1">${escapeHtml(t(state.lang, "fieldName"))}</label>
              <input
                type="text"
                data-tr-lang="${l.code}"
                data-tr-field="name"
                value="${escapeHtml(vals.name)}"
                placeholder="${l.code === "ja" ? "チェストプレス" : l.code === "zh-CN" ? "坐姿推胸" : l.code === "en" ? "Chest Press" : "체스트 프레스"}"
                class="editorial-input w-full rounded-xl px-3 py-2 text-sm font-semibold text-ink"
              />
            </div>
            <div>
              <label class="block text-[11px] font-bold text-warm-700 mb-1">${escapeHtml(t(state.lang, "fieldBodyPart"))}</label>
              <input
                type="text"
                data-tr-lang="${l.code}"
                data-tr-field="bodyPart"
                value="${escapeHtml(vals.bodyPart)}"
                placeholder="${l.code === "ja" ? "胸" : l.code === "zh-CN" ? "胸部" : l.code === "en" ? "Chest" : "가슴"}"
                class="editorial-input w-full rounded-xl px-3 py-2 text-sm font-semibold text-ink"
              />
            </div>
          </div>
          <div>
            <label class="block text-[11px] font-bold text-warm-700 mb-1">${escapeHtml(t(state.lang, "fieldDescription"))}</label>
            <textarea
              rows="2"
              data-tr-lang="${l.code}"
              data-tr-field="description"
              placeholder="${escapeHtml(t(state.lang, "fieldDescPlaceholder"))}"
              class="editorial-input w-full rounded-xl px-3 py-2 text-xs sm:text-sm leading-relaxed text-ink resize-y"
            >${escapeHtml(vals.description)}</textarea>
          </div>
        </div>
      `;
    })
    .join("");
}

async function uploadMachinePhoto(file, machineId) {
  const optimized = await compressImageIfNeeded(file);
  const ext = (optimized.name.split(".").pop() || "webp").toLowerCase().replace(/[^a-z0-9]/g, "") || "webp";
  const storagePath = `machines/${machineId}_${Date.now()}.${ext}`;
  const refObj = storageRef(storage, storagePath);

  const progressWrap = document.getElementById("photo-upload-progress-wrap");
  const bar = document.getElementById("photo-upload-bar");
  const statusEl = document.getElementById("photo-upload-status");
  progressWrap.classList.remove("hidden");

  return new Promise((resolve, reject) => {
    const task = uploadBytesResumable(refObj, optimized, { contentType: optimized.type || "image/webp" });
    task.on(
      "state_changed",
      (snap) => {
        const pct = Math.round((snap.bytesTransferred / Math.max(1, snap.totalBytes)) * 100);
        bar.style.width = `${pct}%`;
        statusEl.textContent = `${pct}%`;
      },
      (err) => reject(err),
      () => {
        const gsUrl = `gs://${firebaseConfig.storageBucket}/${storagePath}`;
        invalidateImageCache(gsUrl);
        resolve(gsUrl);
      }
    );
  });
}

async function handleSaveMachine(e) {
  e.preventDefault();
  syncInputsIntoModalState();

  const number = document.getElementById("m-number").value.trim();
  const docId = document.getElementById("m-id").value.trim().replace(/[\/\s]+/g, "-");
  const targetSets = parseInt(document.getElementById("m-target-sets").value, 10) || 3;
  const weightInputVal = parseInt(document.getElementById("m-default-weight").value, 10) || 0;
  const defaultWeightLb = toLbInt(weightInputVal, state.weightUnit);
  const icon = document.getElementById("m-icon").value.trim() || "🏋️";
  let imageStorageUrl = document.getElementById("m-image-url").value.trim();

  if (!/^[0-9]+[A-Za-z]*$/.test(number)) {
    showToast("器械编号需以数字开头（例如 8 或 11a）", "error");
    return;
  }
  if (!docId) {
    showToast("请填写文档 ID", "error");
    return;
  }

  // Determine Japanese canonical fallback (required by Android GymPlayer)
  const jaName =
    state.modalTranslations.ja.name.trim() ||
    state.modalTranslations["zh-CN"].name.trim() ||
    state.modalTranslations.en.name.trim() ||
    state.modalTranslations.ko.name.trim();
  const jaBodyPart =
    state.modalTranslations.ja.bodyPart.trim() ||
    state.modalTranslations["zh-CN"].bodyPart.trim() ||
    state.modalTranslations.en.bodyPart.trim() ||
    state.modalTranslations.ko.bodyPart.trim();

  if (!jaName) {
    showToast("请至少填写一种语言的器械名称", "error");
    return;
  }

  const saveBtn = document.getElementById("modal-save-btn");
  saveBtn.disabled = true;
  saveBtn.textContent = t(state.lang, "saving");

  try {
    if (state.demoMode) {
      showToast(t(state.lang, "toastDemoReadonly"), "info");
      return;
    }

    // Upload new photo if selected
    if (state.pendingPhotoFile) {
      imageStorageUrl = await uploadMachinePhoto(state.pendingPhotoFile, docId);
      document.getElementById("m-image-url").value = imageStorageUrl;
      showToast(t(state.lang, "toastPhotoUploaded"), "success");
    }

    const buildLocale = (code) => {
      const entry = state.modalTranslations[code] || {};
      return {
        name: entry.name.trim() || jaName,
        bodyPart: entry.bodyPart.trim() || jaBodyPart,
        description: entry.description.trim(),
      };
    };

    const category = document.getElementById("m-category").value === "home" ? "home" : "gym";
    const payload = {
      number,
      category,
      name: jaName,
      bodyPart: jaBodyPart,
      description: state.modalTranslations.ja.description.trim() || state.modalTranslations["zh-CN"].description.trim() || "",
      translations: {
        ja: buildLocale("ja"),
        "zh-CN": buildLocale("zh-CN"),
        en: buildLocale("en"),
        ko: buildLocale("ko"),
      },
      icon,
      targetSets: Math.min(20, Math.max(1, targetSets)),
      defaultWeight: Math.min(2000, Math.max(0, defaultWeightLb)),
      imageStorageUrl,
      updatedAt: Date.now(),
    };

    await setDoc(doc(db, "machines", docId), payload);
    showToast(t(state.lang, "toastSaved"), "success");
    closeMachineModal();
  } catch (err) {
    console.error("Save machine failed:", err);
    showToast(err.message || "Save failed", "error");
  } finally {
    saveBtn.disabled = false;
    saveBtn.textContent = t(state.lang, "saveMachine");
  }
}

async function handleDeleteMachine() {
  if (!state.editingMachineId) return;
  if (state.demoMode) {
    showToast(t(state.lang, "toastDemoReadonly"), "info");
    return;
  }
  const m = state.machines.find((x) => x.id === state.editingMachineId);
  const label = m ? getLocalizedMachineName(m, state.lang) : state.editingMachineId;
  if (!window.confirm(t(state.lang, "confirmDeleteMachine", label))) return;

  try {
    await deleteDoc(doc(db, "machines", state.editingMachineId));
    showToast(t(state.lang, "toastDeleted"), "success");
    closeMachineModal();
  } catch (err) {
    console.error("Delete machine failed:", err);
    showToast(err.message || "Delete failed", "error");
  }
}

// ==================== CSV EXPORTERS ====================

function downloadCsv(filename, headers, rows) {
  const esc = (v) => `"${String(v ?? "").replaceAll('"', '""')}"`;
  const lines = [headers.map(esc).join(","), ...rows.map((r) => r.map(esc).join(","))];
  const blob = new Blob(["\uFEFF" + lines.join("\n")], { type: "text/csv;charset=utf-8;" });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob);
  a.download = filename;
  a.click();
  URL.revokeObjectURL(a.href);
}

function exportWorkoutsCsv() {
  const sessions = getFilteredReportSessions();
  const headers = [
    "date", "startedAt", "endedAt", "systolic", "diastolic", "pulse",
    "weightKg", "bodyFatPercent", "muscleMassKg", "bodyWaterPercent", "bmi",
    "basalMetabolism", "visceralFat", "totalSets", `totalVolume_${state.weightUnit}`,
  ];
  const rows = sessions.map((s) => [
    s.date, s.startedAt, s.endedAt, s.systolic, s.diastolic, s.pulse,
    s.weightKg, s.bodyFatPercent, s.muscleMassKg, s.bodyWaterPercent, s.bmi,
    s.basalMetabolism, s.visceralFat, (s.sets || []).length, Math.round(computeSessionVolume(s)),
  ]);
  downloadCsv(`gymplayer-report-${todayIso()}.csv`, headers, rows);
}

function exportMachinesCsv() {
  const headers = [
    "id", "number", "category", "name", "bodyPart", "icon", "targetSets", "defaultWeight", "imageStorageUrl", "updatedAt",
    "name_ja", "name_zh", "name_en", "name_ko",
    "bodyPart_ja", "bodyPart_zh", "bodyPart_en", "bodyPart_ko",
    "desc_ja", "desc_zh", "desc_en", "desc_ko",
  ];
  const rows = state.machines.map((m) => [
    m.id, m.number, getMachineCategory(m), m.name, m.bodyPart, m.icon, m.targetSets, m.defaultWeight, m.imageStorageUrl, m.updatedAt,
    m.translations?.ja?.name || m.name,
    m.translations?.["zh-CN"]?.name || "",
    m.translations?.en?.name || "",
    m.translations?.ko?.name || "",
    m.translations?.ja?.bodyPart || m.bodyPart,
    m.translations?.["zh-CN"]?.bodyPart || "",
    m.translations?.en?.bodyPart || "",
    m.translations?.ko?.bodyPart || "",
    m.translations?.ja?.description || m.description || "",
    m.translations?.["zh-CN"]?.description || "",
    m.translations?.en?.description || "",
    m.translations?.ko?.description || "",
  ]);
  downloadCsv(`gymplayer-machines-${todayIso()}.csv`, headers, rows);
}

// ==================== EVENT WIRING ====================

function bindEvents() {
  // Auth Form
  document.getElementById("auth-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const email = document.getElementById("auth-email").value.trim();
    const password = document.getElementById("auth-password").value;
    const errEl = document.getElementById("auth-error");
    const btn = document.getElementById("auth-submit-btn");

    errEl.classList.add("hidden");
    btn.disabled = true;
    btn.textContent = t(state.lang, "authLoading");

    try {
      await signInWithEmailAndPassword(auth, email, password);
      state.demoMode = false;
    } catch (err) {
      errEl.textContent = err.message || "Authentication failed";
      errEl.classList.remove("hidden");
    } finally {
      btn.disabled = false;
      btn.textContent = t(state.lang, "signIn");
    }
  });

  document.getElementById("btn-demo-mode").addEventListener("click", enterDemoMode);

  document.getElementById("demo-login-btn").addEventListener("click", () => {
    state.demoMode = false;
    showAuthGate();
  });

  // Navigation
  document.querySelectorAll("[data-nav]").forEach((btn) => {
    btn.addEventListener("click", () => switchView(btn.dataset.nav));
  });
  document.getElementById("brand-home-btn").addEventListener("click", () => switchView("calendar"));
  document.getElementById("cal-open-report-btn").addEventListener("click", () => {
    state.reportRange = "month";
    switchView("reports");
  });

  // Header Controls
  document.getElementById("unit-toggle-btn").addEventListener("click", () => {
    state.weightUnit = state.weightUnit === "lb" ? "kg" : "lb";
    localStorage.setItem("gp_unit", state.weightUnit);
    document.getElementById("unit-toggle-btn").textContent = state.weightUnit.toUpperCase();
    saveUserSettings();
    renderCurrentView();
  });

  document.getElementById("lang-select").addEventListener("change", (e) => {
    state.lang = e.target.value;
    localStorage.setItem("gp_lang", state.lang);
    saveUserSettings();
    renderAllStaticI18n();
    renderCurrentView();
  });

  document.getElementById("signout-btn").addEventListener("click", async () => {
    if (state.demoMode) {
      state.demoMode = false;
      showAuthGate();
      return;
    }
    cleanupSubscriptions();
    await signOut(auth);
  });

  // Calendar Navigation
  document.getElementById("cal-prev-btn").addEventListener("click", () => {
    state.calMonth -= 1;
    if (state.calMonth < 1) {
      state.calMonth = 12;
      state.calYear -= 1;
    }
    renderCalendarView();
  });

  document.getElementById("cal-next-btn").addEventListener("click", () => {
    state.calMonth += 1;
    if (state.calMonth > 12) {
      state.calMonth = 1;
      state.calYear += 1;
    }
    renderCalendarView();
  });

  document.getElementById("cal-today-btn").addEventListener("click", () => {
    const d = new Date();
    state.calYear = d.getFullYear();
    state.calMonth = d.getMonth() + 1;
    state.selectedDate = todayIso();
    renderCalendarView();
  });

  document.getElementById("cal-jump-latest-btn")?.addEventListener("click", (e) => {
    const target = e.currentTarget.dataset.jumpDate;
    if (!target) return;
    const [y, m] = target.split("-").map(Number);
    state.calYear = y;
    state.calMonth = m;
    state.selectedDate = target;
    renderCalendarView();
  });

  // Report Controls
  document.querySelectorAll(".range-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.reportRange = btn.dataset.range;
      renderReportsView();
    });
  });
  document.getElementById("btn-export-report-csv").addEventListener("click", exportWorkoutsCsv);
  document.getElementById("btn-print-report").addEventListener("click", () => window.print());

  // Machine View Controls
  document.getElementById("btn-add-machine").addEventListener("click", () => openMachineModal(null));
  document.getElementById("btn-seed-home-presets")?.addEventListener("click", handleSeedHomePresets);
  document.getElementById("btn-export-machines-csv").addEventListener("click", exportMachinesCsv);
  document.querySelectorAll(".mcat-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      updateModalCategoryToggle(btn.dataset.mcat);
      if (!state.editingMachineId) {
        const cleaned = document.getElementById("m-number").value.trim().toLowerCase().replace(/[^0-9a-z]/g, "");
        if (cleaned) {
          const prefix = btn.dataset.mcat === "home" ? "home" : "machine";
          document.getElementById("m-id").value = `${prefix}-${cleaned}`;
          document.getElementById("modal-docid-preview").textContent = `Firestore: machines/${prefix}-${cleaned}`;
        }
      }
    });
  });
  document.getElementById("machine-search-input").addEventListener("input", (e) => {
    state.machineSearch = e.target.value;
    renderMachinesView();
  });
  document.getElementById("machine-missing-filter").addEventListener("change", (e) => {
    state.machineMissingOnly = e.target.checked;
    renderMachinesView();
  });

  // Machine Modal Controls
  document.getElementById("modal-close-btn").addEventListener("click", closeMachineModal);
  document.getElementById("modal-cancel-btn").addEventListener("click", closeMachineModal);
  document.getElementById("machine-modal").addEventListener("click", (e) => {
    if (e.target.id === "machine-modal") closeMachineModal();
  });
  document.getElementById("machine-form").addEventListener("submit", handleSaveMachine);
  document.getElementById("modal-delete-btn").addEventListener("click", handleDeleteMachine);

  // Auto-generate Document ID from machine number when creating a new machine
  document.getElementById("m-number").addEventListener("input", (e) => {
    if (state.editingMachineId) return;
    const cleaned = e.target.value.trim().toLowerCase().replace(/[^0-9a-z]/g, "");
    const idField = document.getElementById("m-id");
    const prefix = document.getElementById("m-category").value === "home" ? "home" : "machine";
    if (cleaned) {
      idField.value = `${prefix}-${cleaned}`;
      document.getElementById("modal-docid-preview").textContent = `Firestore: machines/${prefix}-${cleaned}`;
    }
  });

  // Multilingual tabs in modal
  document.querySelectorAll(".mlang-tab").forEach((btn) => {
    btn.addEventListener("click", () => {
      syncInputsIntoModalState();
      state.modalLangTab = btn.dataset.mlang;
      renderModalMultilingualFields();
    });
  });

  // Photo Dropzone + File Input
  const dropzone = document.getElementById("photo-dropzone");
  const fileInput = document.getElementById("photo-file-input");

  const acceptFile = (file) => {
    if (!file || !file.type.startsWith("image/")) {
      showToast("请选择有效的图片文件", "error");
      return;
    }
    state.pendingPhotoFile = file;
    const objUrl = URL.createObjectURL(file);
    updateModalPhotoPreview("", objUrl);
  };

  dropzone.addEventListener("click", () => fileInput.click());
  fileInput.addEventListener("change", (e) => {
    if (e.target.files?.[0]) acceptFile(e.target.files[0]);
  });
  dropzone.addEventListener("dragover", (e) => {
    e.preventDefault();
    dropzone.classList.add("border-orange-500", "bg-orange-50/40");
  });
  dropzone.addEventListener("dragleave", () => {
    dropzone.classList.remove("border-orange-500", "bg-orange-50/40");
  });
  dropzone.addEventListener("drop", (e) => {
    e.preventDefault();
    dropzone.classList.remove("border-orange-500", "bg-orange-50/40");
    if (e.dataTransfer.files?.[0]) acceptFile(e.dataTransfer.files[0]);
  });

  document.getElementById("m-image-url").addEventListener("change", (e) => {
    state.pendingPhotoFile = null;
    updateModalPhotoPreview(e.target.value.trim());
  });
}

// ==================== BOOTSTRAP & APP BRIDGE ====================

function applyAppContext(ctx = {}) {
  if (ctx.lang && LANGUAGES.some((l) => l.code === ctx.lang) && ctx.lang !== state.lang) {
    state.lang = ctx.lang;
    localStorage.setItem("gp_lang", state.lang);
  }
  if (ctx.unit) {
    const u = String(ctx.unit).toLowerCase() === "kg" ? "kg" : "lb";
    if (u !== state.weightUnit) {
      state.weightUnit = u;
      localStorage.setItem("gp_unit", state.weightUnit);
    }
  }
  if (ctx.email) {
    const emailInput = document.getElementById("auth-email");
    if (emailInput && !emailInput.value.trim()) {
      emailInput.value = String(ctx.email).trim();
    }
  }
  renderAuthGateI18n();
  if (state.user || state.demoMode) {
    renderAllStaticI18n();
    renderCurrentView();
  }
}

window.applyAppContext = applyAppContext;

// Read optional embedded query hints from Android App (lang / unit only, no secrets)
const initParams = new URLSearchParams(window.location.search);
if (initParams.get("lang") || initParams.get("unit")) {
  applyAppContext({
    lang: initParams.get("lang") || undefined,
    unit: initParams.get("unit") || undefined,
  });
}

bindEvents();
renderAuthGateI18n();

onAuthStateChanged(auth, async (user) => {
  state.user = user;
  if (user) {
    state.demoMode = false;
    await loadUserSettings(user.uid);
    showAppShell();
    renderAllStaticI18n();
    subscribeFirestoreData(user.uid);
  } else {
    cleanupSubscriptions();
    if (!state.demoMode) {
      showAuthGate();
    }
  }
});
