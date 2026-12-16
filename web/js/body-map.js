// Interactive Anatomical Front & Back Muscle Frequency Heatmap SVG
import {
  normalizeBodyPartGroup,
  getBodyPartGroupLabel,
  getLocalizedMachineName,
  fromLb,
} from "./i18n.js";

const MUSCLE_GROUPS = ["chest", "back", "legs", "shoulders", "arms", "abs"];

const TIER_STYLES = [
  {
    tier: 0,
    fill: "#2A2623",
    stroke: "#57534E",
    glow: "none",
    barBg: "bg-stone-700",
    pillBg: "bg-stone-800 text-stone-300 border-stone-600",
    labels: { "zh-CN": "未练", ja: "未実施", en: "Rested", ko: "미실시" },
  },
  {
    tier: 1,
    fill: "#10B981",
    stroke: "#6EE7B7",
    glow: "drop-shadow(0 0 6px rgba(16,185,129,0.45))",
    barBg: "bg-emerald-500",
    pillBg: "bg-emerald-500/20 text-emerald-300 border-emerald-500/40",
    labels: { "zh-CN": "低频", ja: "少なめ", en: "Light", ko: "저빈도" },
  },
  {
    tier: 2,
    fill: "#F59E0B",
    stroke: "#FDE68A",
    glow: "drop-shadow(0 0 8px rgba(245,158,11,0.50))",
    barBg: "bg-amber-400",
    pillBg: "bg-amber-500/20 text-amber-300 border-amber-500/40",
    labels: { "zh-CN": "中频", ja: "標準", en: "Moderate", ko: "중빈도" },
  },
  {
    tier: 3,
    fill: "#F97316",
    stroke: "#FED7AA",
    glow: "drop-shadow(0 0 11px rgba(249,115,22,0.65))",
    barBg: "bg-orange-500",
    pillBg: "bg-orange-500/25 text-orange-200 border-orange-400/50",
    labels: { "zh-CN": "高频", ja: "多め", en: "High", ko: "고빈도" },
  },
  {
    tier: 4,
    fill: "#EF4444",
    stroke: "#FECACA",
    glow: "drop-shadow(0 0 14px rgba(239,68,68,0.82))",
    barBg: "bg-gradient-to-r from-orange-500 to-red-500",
    pillBg: "bg-red-500/25 text-red-200 border-red-400/60",
    labels: { "zh-CN": "最勤", ja: "最多", en: "Peak", ko: "최고빈도" },
  },
];

function escapeHtml(s) {
  return String(s ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function getTierForSets(sets, maxSets) {
  if (!sets || sets <= 0 || maxSets <= 0) return TIER_STYLES[0];
  const ratio = sets / maxSets;
  if (ratio >= 0.8) return TIER_STYLES[4];
  if (ratio >= 0.5) return TIER_STYLES[3];
  if (ratio >= 0.25) return TIER_STYLES[2];
  return TIER_STYLES[1];
}

/**
 * Aggregates workout sets & days per anatomical muscle group
 */
export function computeMuscleStats({ sessions, machines, lang, weightUnit }) {
  const machineMap = new Map(machines.map((m) => [m.id, m]));
  const stats = {};
  for (const g of MUSCLE_GROUPS) {
    stats[g] = {
      group: g,
      label: getBodyPartGroupLabel(g, lang),
      sets: 0,
      volume: 0,
      days: new Set(),
      machineNames: new Set(),
    };
  }

  let totalSets = 0;

  for (const s of sessions) {
    for (const set of s.sets || []) {
      const m = machineMap.get(set.machineId);
      const rawPart = m?.bodyPart || m?.translations?.ja?.bodyPart || "";
      let g = normalizeBodyPartGroup(rawPart);
      if (g === "deltoids") g = "shoulders";
      if (!stats[g]) continue;

      const w = fromLb(set.weightLb ?? set.weightKg ?? 0, weightUnit);
      const reps = Number(set.reps) || 0;
      stats[g].sets += 1;
      stats[g].volume += w * reps;
      if (s.date) stats[g].days.add(s.date);
      const mName = m ? getLocalizedMachineName(m, lang) : set.machineName || "";
      if (mName) stats[g].machineNames.add(mName);
      totalSets += 1;
    }
  }

  const list = MUSCLE_GROUPS.map((g) => ({
    ...stats[g],
    daysCount: stats[g].days.size,
    machinesList: Array.from(stats[g].machineNames),
    pct: totalSets > 0 ? Math.round((stats[g].sets / totalSets) * 100) : 0,
  }));

  const maxSets = Math.max(0, ...list.map((x) => x.sets));
  for (const item of list) {
    item.tierStyle = getTierForSets(item.sets, maxSets);
  }

  const ranked = [...list].sort((a, b) => b.sets - a.sets);
  const topTrained = ranked.find((x) => x.sets > 0) || null;
  const leastTrained = [...ranked].reverse().find((x) => x.sets < maxSets) || ranked[ranked.length - 1] || null;

  return {
    byGroup: Object.fromEntries(list.map((x) => [x.group, x])),
    ranked,
    totalSets,
    maxSets,
    topTrained,
    leastTrained,
  };
}

function musclePath(group, d, statsByGroup, extraClass = "") {
  const st = statsByGroup[group];
  const ts = st.tierStyle;
  return `<path
    d="${d}"
    data-muscle="${group}"
    class="muscle-zone cursor-pointer transition-all duration-200 ${extraClass}"
    fill="${ts.fill}"
    stroke="${ts.stroke}"
    stroke-width="${ts.tier === 0 ? "1.1" : "1.4"}"
    ${ts.tier === 0 ? 'stroke-dasharray="3 2"' : ""}
    style="filter:${ts.glow}"
  />`;
}

function buildFrontSvg(statsByGroup, lang) {
  const title = { "zh-CN": "正面 · FRONT", ja: "前面 · FRONT", en: "FRONT VIEW", ko: "전면 · FRONT" }[lang] || "FRONT";
  return `
    <div class="flex flex-col items-center">
      <span class="text-[10px] font-extrabold tracking-[0.22em] text-stone-400 uppercase mb-2">${title}</span>
      <svg viewBox="0 0 220 430" class="w-full max-w-[205px] h-auto select-none" role="img" aria-label="Front Muscle Heatmap">
        <defs>
          <linearGradient id="bodyBaseFront" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stop-color="#272320"/>
            <stop offset="100%" stop-color="#1B1816"/>
          </linearGradient>
        </defs>

        <!-- Anatomical Base Silhouette (Head, Neck, Torso, Limbs) -->
        <g fill="url(#bodyBaseFront)" stroke="#3F3A36" stroke-width="1.4" stroke-linejoin="round">
          <!-- Head -->
          <ellipse cx="110" cy="34" rx="18" ry="22"/>
          <!-- Neck & Traps contour -->
          <path d="M98 54 L94 70 L72 78 L148 78 L126 70 L122 54 Z"/>
          <!-- Torso & Pelvis base -->
          <path d="M74 82 L146 82 L142 150 L134 205 L138 232 L110 242 L82 232 L86 205 L78 150 Z"/>
          <!-- Left & Right Arms base -->
          <path d="M72 82 L54 96 L46 154 L36 212 L46 226 L56 214 L64 162 L74 114 Z"/>
          <path d="M148 82 L166 96 L174 154 L184 212 L174 226 L164 214 L156 162 L146 114 Z"/>
          <!-- Left & Right Legs base -->
          <path d="M82 232 L108 242 L104 334 L98 402 L82 412 L74 404 L78 332 L76 268 Z"/>
          <path d="M138 232 L112 242 L116 334 L122 402 L138 412 L146 404 L142 332 L144 268 Z"/>
        </g>

        <!-- SHOULDERS (Anterior & Lateral Deltoids) -->
        ${musclePath("shoulders", "M73 79 C59 81 51 94 52 112 C59 116 68 113 75 104 C76 94 76 85 73 79 Z", statsByGroup)}
        ${musclePath("shoulders", "M147 79 C161 81 169 94 168 112 C161 116 152 113 145 104 C144 94 144 85 147 79 Z", statsByGroup)}

        <!-- CHEST (Left & Right Pectoralis Major) -->
        ${musclePath("chest", "M77 86 C88 83 102 85 108 92 L108 126 C97 132 82 130 76 121 C74 110 74 96 77 86 Z", statsByGroup)}
        ${musclePath("chest", "M143 86 C132 83 118 85 112 92 L112 126 C123 132 138 130 144 121 C146 110 146 96 143 86 Z", statsByGroup)}

        <!-- ARMS (Biceps + Forearms) -->
        ${musclePath("arms", "M52 115 C59 118 67 116 72 111 L65 154 C58 159 50 156 47 148 Z", statsByGroup)}
        ${musclePath("arms", "M168 115 C161 118 153 116 148 111 L155 154 C162 159 170 156 173 148 Z", statsByGroup)}
        ${musclePath("arms", "M47 158 C53 161 60 160 63 156 L53 206 C47 209 41 206 39 200 Z", statsByGroup)}
        ${musclePath("arms", "M173 158 C167 161 160 160 157 156 L167 206 C173 209 179 206 181 200 Z", statsByGroup)}

        <!-- ABS & OBLIQUES (6-pack + side core) -->
        ${musclePath("abs", "M94 134 L108 134 L108 152 L94 152 Z", statsByGroup)}
        ${musclePath("abs", "M112 134 L126 134 L126 152 L112 152 Z", statsByGroup)}
        ${musclePath("abs", "M94 156 L108 156 L108 175 L95 175 Z", statsByGroup)}
        ${musclePath("abs", "M112 156 L126 156 L125 175 L112 175 Z", statsByGroup)}
        ${musclePath("abs", "M96 179 L108 179 L108 206 L99 202 Z", statsByGroup)}
        ${musclePath("abs", "M112 179 L124 179 L121 202 L112 206 Z", statsByGroup)}
        ${musclePath("abs", "M80 132 L90 137 L91 188 L83 182 Z", statsByGroup)}
        ${musclePath("abs", "M140 132 L130 137 L129 188 L137 182 Z", statsByGroup)}

        <!-- LEGS (Quadriceps + Calves front) -->
        ${musclePath("legs", "M82 238 C93 243 102 246 106 254 L103 324 C95 328 84 326 78 318 C75 292 76 262 82 238 Z", statsByGroup)}
        ${musclePath("legs", "M138 238 C127 243 118 246 114 254 L117 324 C125 328 136 326 142 318 C145 292 144 262 138 238 Z", statsByGroup)}
        ${musclePath("legs", "M81 338 C89 334 97 336 101 342 L97 394 C91 398 83 396 79 390 Z", statsByGroup)}
        ${musclePath("legs", "M139 338 C131 334 123 336 119 342 L123 394 C129 398 137 396 141 390 Z", statsByGroup)}

        <!-- Subtle Center Anatomy Axis Line -->
        <line x1="110" y1="62" x2="110" y2="236" stroke="rgba(255,255,255,0.08)" stroke-width="1" stroke-dasharray="2 4" pointer-events="none"/>
      </svg>
    </div>
  `;
}

function buildBackSvg(statsByGroup, lang) {
  const title = { "zh-CN": "背面 · BACK", ja: "背面 · BACK", en: "BACK VIEW", ko: "후면 · BACK" }[lang] || "BACK";
  return `
    <div class="flex flex-col items-center">
      <span class="text-[10px] font-extrabold tracking-[0.22em] text-stone-400 uppercase mb-2">${title}</span>
      <svg viewBox="0 0 220 430" class="w-full max-w-[205px] h-auto select-none" role="img" aria-label="Back Muscle Heatmap">
        <defs>
          <linearGradient id="bodyBaseBack" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stop-color="#272320"/>
            <stop offset="100%" stop-color="#1B1816"/>
          </linearGradient>
        </defs>

        <!-- Anatomical Base Silhouette -->
        <g fill="url(#bodyBaseBack)" stroke="#3F3A36" stroke-width="1.4" stroke-linejoin="round">
          <ellipse cx="110" cy="34" rx="18" ry="22"/>
          <path d="M98 54 L94 70 L72 78 L148 78 L126 70 L122 54 Z"/>
          <path d="M74 82 L146 82 L142 152 L134 205 L139 234 L110 242 L81 234 L86 205 L78 152 Z"/>
          <path d="M72 82 L54 96 L46 154 L36 212 L46 226 L56 214 L64 162 L74 114 Z"/>
          <path d="M148 82 L166 96 L174 154 L184 212 L174 226 L164 214 L156 162 L146 114 Z"/>
          <path d="M81 234 L108 242 L104 334 L98 402 L82 412 L74 404 L78 332 L76 268 Z"/>
          <path d="M139 234 L112 242 L116 334 L122 402 L138 412 L146 404 L142 332 L144 268 Z"/>
        </g>

        <!-- SHOULDERS (Rear Delts) -->
        ${musclePath("shoulders", "M73 79 C59 82 51 95 53 111 C61 114 69 111 75 102 C77 92 76 84 73 79 Z", statsByGroup)}
        ${musclePath("shoulders", "M147 79 C161 82 169 95 167 111 C159 114 151 111 145 102 C143 92 144 84 147 79 Z", statsByGroup)}

        <!-- BACK (Traps + Upper Back + Lats + Erector Spinae) -->
        ${musclePath("back", "M95 66 L110 61 L125 66 L139 84 L110 124 L81 84 Z", statsByGroup)}
        ${musclePath("back", "M77 92 L107 128 L106 176 L86 168 C78 148 74 120 77 92 Z", statsByGroup)}
        ${musclePath("back", "M143 92 L113 128 L114 176 L134 168 C142 148 146 120 143 92 Z", statsByGroup)}
        ${musclePath("back", "M92 174 L108 178 L108 206 L94 202 Z", statsByGroup)}
        ${musclePath("back", "M128 174 L112 178 L112 206 L126 202 Z", statsByGroup)}

        <!-- ARMS (Triceps + Posterior Forearms) -->
        ${musclePath("arms", "M52 114 C60 117 68 115 72 110 L65 154 C57 158 50 156 47 148 Z", statsByGroup)}
        ${musclePath("arms", "M168 114 C160 117 152 115 148 110 L155 154 C163 158 170 156 173 148 Z", statsByGroup)}
        ${musclePath("arms", "M47 158 C53 161 60 160 63 156 L53 206 C47 209 41 206 39 200 Z", statsByGroup)}
        ${musclePath("arms", "M173 158 C167 161 160 160 157 156 L167 206 C173 209 179 206 181 200 Z", statsByGroup)}

        <!-- LEGS (Glutes + Hamstrings + Calves) -->
        ${musclePath("legs", "M84 208 C94 206 105 208 109 216 L109 246 C97 250 85 246 80 236 C78 224 80 214 84 208 Z", statsByGroup)}
        ${musclePath("legs", "M136 208 C126 206 115 208 111 216 L111 246 C123 250 135 246 140 236 C142 224 140 214 136 208 Z", statsByGroup)}
        ${musclePath("legs", "M81 252 C92 256 102 256 107 252 L104 322 C96 326 85 324 78 316 Z", statsByGroup)}
        ${musclePath("legs", "M139 252 C128 256 118 256 113 252 L116 322 C124 326 135 324 142 316 Z", statsByGroup)}
        ${musclePath("legs", "M80 334 C88 329 98 331 102 338 L97 394 C90 398 82 395 79 386 Z", statsByGroup)}
        ${musclePath("legs", "M140 334 C132 329 122 331 118 338 L123 394 C130 398 138 395 141 386 Z", statsByGroup)}

        <line x1="110" y1="62" x2="110" y2="236" stroke="rgba(255,255,255,0.08)" stroke-width="1" stroke-dasharray="2 4" pointer-events="none"/>
      </svg>
    </div>
  `;
}

/**
 * Renders the full dark-editorial Anatomy Heatmap studio block inside `containerId`
 */
export function renderBodyHeatmap({ containerId, sessions, machines, lang, weightUnit, periodLabel }) {
  const container = document.getElementById(containerId);
  if (!container) return;

  const data = computeMuscleStats({ sessions, machines, lang, weightUnit });

  const copy = {
    "zh-CN": {
      eyebrow: "ANATOMY FREQUENCY HEATMAP",
      title: "人体肌群训练热力图谱",
      sub: "悬停或点击人体任意肌群，直观查看本周期练得最多与最少的部位",
      most: "练得最多",
      least: "待加强 / 最少",
      sets: "组",
      days: "天",
      hoverHint: "点击或悬停人体肌群查看明细",
      machinesUsed: "涉及器械",
      noneYet: "本周期暂未训练该部位",
    },
    ja: {
      eyebrow: "ANATOMY FREQUENCY HEATMAP",
      title: "人体マッスル頻度ヒートマップ",
      sub: "部位にカーソルまたはタップすると、よく鍛えた部位・不足部位がひと目で分かります",
      most: "最多部位",
      least: "強化候補",
      sets: "セット",
      days: "日",
      hoverHint: "人体の各部位をタップまたはホバーして詳細表示",
      machinesUsed: "使用マシン",
      noneYet: "この期間はまだ実施がありません",
    },
    en: {
      eyebrow: "ANATOMY FREQUENCY HEATMAP",
      title: "Body Muscle Frequency Heatmap",
      sub: "Hover or tap any muscle zone to spot your most-trained and under-trained groups",
      most: "Most Trained",
      least: "Needs Focus",
      sets: "sets",
      days: "days",
      hoverHint: "Hover or tap a muscle region for breakdown",
      machinesUsed: "Machines",
      noneYet: "No sets logged for this muscle group in this period",
    },
    ko: {
      eyebrow: "ANATOMY FREQUENCY HEATMAP",
      title: "인체 근육 빈도 히트맵",
      sub: "인체의 근육 부위를 터치하거나 마우스를 올려 집중 부위와 부족 부위를 확인하세요",
      most: "최다 훈련",
      least: "보완 필요",
      sets: "세트",
      days: "일",
      hoverHint: "근육 부위를 선택하면 상세 내역이 표시됩니다",
      machinesUsed: "사용 머신",
      noneYet: "선택 기간에 해당 부위 기록이 없습니다",
    },
  }[lang] || {
    eyebrow: "ANATOMY FREQUENCY HEATMAP",
    title: "Body Muscle Frequency Heatmap",
    sub: "",
    most: "Most",
    least: "Least",
    sets: "sets",
    days: "days",
    hoverHint: "",
    machinesUsed: "Machines",
    noneYet: "",
  };

  const legendHtml = TIER_STYLES.map(
    (t) => `
      <span class="inline-flex items-center gap-1.5 text-[11px] font-bold text-stone-300">
        <span class="w-3 h-3 rounded-sm border" style="background:${t.fill}; border-color:${t.stroke}; ${t.tier >= 3 ? `box-shadow: 0 0 8px ${t.fill}` : ""}"></span>
        ${escapeHtml(t.labels[lang] || t.labels.en)}
      </span>
    `
  ).join("");

  const barsHtml = data.ranked
    .map((item) => {
      const widthPct = data.maxSets > 0 ? Math.max(item.sets > 0 ? 10 : 0, Math.round((item.sets / data.maxSets) * 100)) : 0;
      const tierLabel = item.tierStyle.labels[lang] || item.tierStyle.labels.en;
      return `
        <button
          type="button"
          data-muscle-row="${item.group}"
          class="w-full text-left rounded-2xl bg-white/[0.04] hover:bg-white/[0.08] border border-white/[0.08] p-3 transition-all cursor-pointer"
        >
          <div class="flex items-center justify-between gap-2 mb-1.5">
            <div class="flex items-center gap-2 min-w-0">
              <span class="w-2.5 h-2.5 rounded-full shrink-0" style="background:${item.tierStyle.fill}; ${item.tierStyle.tier >= 3 ? `box-shadow:0 0 8px ${item.tierStyle.fill}` : ""}"></span>
              <span class="text-xs sm:text-sm font-extrabold text-stone-100 truncate">${escapeHtml(item.label)}</span>
              <span class="px-1.5 py-0.5 rounded-md text-[10px] font-bold border ${item.tierStyle.pillBg}">${escapeHtml(tierLabel)}</span>
            </div>
            <div class="text-xs font-extrabold tabular-nums text-stone-200 shrink-0">
              ${item.sets} <span class="text-stone-400 font-semibold">${escapeHtml(copy.sets)}</span>
              <span class="text-[11px] text-stone-400 ml-1">(${item.pct}%)</span>
            </div>
          </div>
          <div class="h-2 rounded-full bg-stone-800/90 overflow-hidden">
            <div class="h-full rounded-full ${item.tierStyle.barBg} transition-all duration-500" style="width:${widthPct}%"></div>
          </div>
        </button>
      `;
    })
    .join("");

  container.innerHTML = `
    <div class="anatomy-studio rounded-3xl p-5 sm:p-7 text-stone-100 relative overflow-hidden">
      <div class="relative z-10 flex flex-col lg:flex-row lg:items-end justify-between gap-4 pb-5 border-b border-white/10">
        <div>
          <div class="inline-flex items-center gap-2 text-[10px] font-extrabold tracking-[0.22em] text-orange-400 uppercase mb-1.5">
            <span class="w-2 h-2 rounded-full bg-orange-500 animate-pulse"></span>
            ${copy.eyebrow} · ${escapeHtml(periodLabel)}
          </div>
          <h3 class="text-xl sm:text-2xl font-extrabold tracking-tight text-white">${escapeHtml(copy.title)}</h3>
          <p class="text-xs text-stone-400 mt-1">${escapeHtml(copy.sub)}</p>
        </div>

        <!-- Legend -->
        <div class="flex flex-wrap items-center gap-3 px-3.5 py-2 rounded-2xl bg-black/35 border border-white/10">
          ${legendHtml}
        </div>
      </div>

      <!-- Main Grid: Front & Back Figures (7) + Frequency Breakdown & Inspector (5) -->
      <div class="relative z-10 mt-6 grid grid-cols-1 lg:grid-cols-12 gap-6 items-center">
        <!-- Human Body Figures -->
        <div class="lg:col-span-7 flex flex-col items-center">
          <div class="w-full grid grid-cols-2 gap-3 sm:gap-6 items-center justify-items-center bg-black/25 border border-white/[0.08] rounded-3xl p-4 sm:p-6">
            ${buildFrontSvg(data.byGroup, lang)}
            ${buildBackSvg(data.byGroup, lang)}
          </div>

          <!-- Interactive Hover/Selection HUD -->
          <div id="muscle-hud" class="mt-3.5 w-full rounded-2xl bg-white/[0.06] border border-white/10 px-4 py-3 flex flex-wrap items-center justify-between gap-2 text-xs">
            <span class="text-stone-400 font-semibold">👆 ${escapeHtml(copy.hoverHint)}</span>
          </div>
        </div>

        <!-- Right Ranking & Highlights -->
        <div class="lg:col-span-5 space-y-3.5">
          <!-- Most vs Least Callout Pills -->
          <div class="grid grid-cols-2 gap-2.5">
            <div class="rounded-2xl bg-gradient-to-br from-orange-500/20 to-red-500/10 border border-orange-500/35 p-3.5">
              <div class="text-[10px] font-extrabold uppercase tracking-wider text-orange-300">🔥 ${escapeHtml(copy.most)}</div>
              <div class="text-base sm:text-lg font-extrabold text-white mt-1 truncate">
                ${data.topTrained ? escapeHtml(data.topTrained.label) : "—"}
              </div>
              <div class="text-[11px] font-bold text-orange-200/90 tabular-nums mt-0.5">
                ${data.topTrained ? `${data.topTrained.sets} ${escapeHtml(copy.sets)} · ${data.topTrained.daysCount} ${escapeHtml(copy.days)}` : "0"}
              </div>
            </div>

            <div class="rounded-2xl bg-gradient-to-br from-emerald-500/15 to-stone-800/40 border border-emerald-400/30 p-3.5">
              <div class="text-[10px] font-extrabold uppercase tracking-wider text-emerald-300">❄️ ${escapeHtml(copy.least)}</div>
              <div class="text-base sm:text-lg font-extrabold text-white mt-1 truncate">
                ${data.leastTrained ? escapeHtml(data.leastTrained.label) : "—"}
              </div>
              <div class="text-[11px] font-bold text-emerald-200/90 tabular-nums mt-0.5">
                ${data.leastTrained ? `${data.leastTrained.sets} ${escapeHtml(copy.sets)} · ${data.leastTrained.daysCount} ${escapeHtml(copy.days)}` : "0"}
              </div>
            </div>
          </div>

          <!-- Ranked Muscle Frequency Bars -->
          <div class="space-y-2">
            ${barsHtml}
          </div>
        </div>
      </div>
    </div>
  `;

  // Wire interactive hover & tap highlight across SVG zones + ranked rows
  const hud = container.querySelector("#muscle-hud");
  const allZones = container.querySelectorAll("[data-muscle]");
  const allRows = container.querySelectorAll("[data-muscle-row]");

  const highlightMuscle = (groupKey) => {
    const info = data.byGroup[groupKey];
    if (!info) return;

    allZones.forEach((z) => {
      const match = z.dataset.muscle === groupKey;
      z.style.opacity = match ? "1" : "0.35";
      z.style.transform = match ? "scale(1.01)" : "";
    });
    allRows.forEach((r) => {
      const match = r.dataset.muscleRow === groupKey;
      r.classList.toggle("ring-2", match);
      r.classList.toggle("ring-orange-400/80", match);
    });

    const tierText = info.tierStyle.labels[lang] || info.tierStyle.labels.en;
    const machinesStr = info.machinesList.length
      ? `${copy.machinesUsed}: ${info.machinesList.slice(0, 4).join(" · ")}`
      : copy.noneYet;

    hud.innerHTML = `
      <div class="flex items-center gap-2">
        <span class="w-3 h-3 rounded-full" style="background:${info.tierStyle.fill}; box-shadow: 0 0 10px ${info.tierStyle.fill}"></span>
        <strong class="text-white text-sm">${escapeHtml(info.label)}</strong>
        <span class="px-2 py-0.5 rounded-md text-[10px] font-extrabold border ${info.tierStyle.pillBg}">${escapeHtml(tierText)}</span>
        <span class="text-stone-300 font-bold tabular-nums">${info.sets} ${escapeHtml(copy.sets)} (${info.pct}%) · ${info.daysCount} ${escapeHtml(copy.days)}</span>
      </div>
      <div class="text-[11px] text-stone-400 truncate max-w-full">${escapeHtml(machinesStr)}</div>
    `;
  };

  const clearHighlight = () => {
    allZones.forEach((z) => {
      z.style.opacity = "1";
      z.style.transform = "";
    });
    allRows.forEach((r) => r.classList.remove("ring-2", "ring-orange-400/80"));
  };

  allZones.forEach((z) => {
    z.addEventListener("mouseenter", () => highlightMuscle(z.dataset.muscle));
    z.addEventListener("click", () => highlightMuscle(z.dataset.muscle));
    z.addEventListener("mouseleave", clearHighlight);
  });

  allRows.forEach((r) => {
    r.addEventListener("mouseenter", () => highlightMuscle(r.dataset.muscleRow));
    r.addEventListener("click", () => highlightMuscle(r.dataset.muscleRow));
    r.addEventListener("mouseleave", clearHighlight);
  });

  // Pre-highlight the top trained muscle if available
  if (data.topTrained) {
    highlightMuscle(data.topTrained.group);
    clearHighlight();
  }
}
