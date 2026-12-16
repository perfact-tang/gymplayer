// Chart.js v4 Analytics Renderer (Warm Editorial Athletic Palette)
import {
  fromLb,
  normalizeBodyPartGroup,
  getBodyPartGroupLabel,
  t,
} from "./i18n.js";

const chartInstances = {};

function destroyChart(id) {
  if (chartInstances[id]) {
    chartInstances[id].destroy();
    delete chartInstances[id];
  }
}

const BASE_GRID = { color: "rgba(120, 113, 108, 0.14)", drawBorder: false };
const BASE_TICK = { color: "#78716C", font: { family: "'Plus Jakarta Sans', 'Noto Sans SC', sans-serif", size: 11 } };

/**
 * 1. Volume & Sets Bar+Line Combo Chart (Click bar -> jump to calendar date!)
 */
export function renderVolumeChart({ canvasId, sessions, weightUnit, lang, onSelectDate }) {
  destroyChart(canvasId);
  const canvas = document.getElementById(canvasId);
  if (!canvas || typeof Chart === "undefined") return;

  // Group by date ascending
  const byDate = new Map();
  for (const s of sessions) {
    if (!s.date) continue;
    const prev = byDate.get(s.date) || { volume: 0, sets: 0 };
    const sets = Array.isArray(s.sets) ? s.sets : [];
    for (const set of sets) {
      const w = fromLb(set.weightLb ?? set.weightKg ?? 0, weightUnit);
      const reps = Number(set.reps) || 0;
      prev.volume += w * reps;
      prev.sets += 1;
    }
    byDate.set(s.date, prev);
  }

  const dates = Array.from(byDate.keys()).sort();
  const labels = dates.map((d) => d.slice(5));
  const volumes = dates.map((d) => Math.round(byDate.get(d).volume));
  const setsCounts = dates.map((d) => byDate.get(d).sets);

  chartInstances[canvasId] = new Chart(canvas, {
    type: "bar",
    data: {
      labels,
      datasets: [
        {
          type: "bar",
          label: `${t(lang, "totalVolume")} (${weightUnit})`,
          data: volumes,
          yAxisID: "y",
          backgroundColor: "rgba(234, 88, 12, 0.80)",
          hoverBackgroundColor: "rgba(234, 88, 12, 1)",
          borderRadius: 8,
          borderSkipped: false,
          maxBarThickness: 32,
        },
        {
          type: "line",
          label: t(lang, "setsUnit"),
          data: setsCounts,
          yAxisID: "y1",
          borderColor: "#059669",
          backgroundColor: "#059669",
          borderWidth: 2.5,
          pointRadius: 4,
          pointHoverRadius: 6,
          pointBackgroundColor: "#FFFFFF",
          pointBorderWidth: 2.5,
          tension: 0.32,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      interaction: { mode: "index", intersect: false },
      onClick: (_, elements) => {
        if (elements.length > 0 && onSelectDate) {
          const idx = elements[0].index;
          if (dates[idx]) onSelectDate(dates[idx]);
        }
      },
      plugins: {
        legend: {
          position: "top",
          align: "end",
          labels: { usePointStyle: true, boxWidth: 8, color: "#57534E", font: { size: 11, weight: "600" } },
        },
        tooltip: {
          backgroundColor: "#1C1917",
          titleColor: "#FFFDF9",
          bodyColor: "#F5F2EC",
          padding: 12,
          cornerRadius: 12,
        },
      },
      scales: {
        x: { grid: { display: false }, ticks: BASE_TICK },
        y: {
          position: "left",
          beginAtZero: true,
          grid: BASE_GRID,
          ticks: BASE_TICK,
        },
        y1: {
          position: "right",
          beginAtZero: true,
          grid: { display: false },
          ticks: { ...BASE_TICK, precision: 0 },
        },
      },
    },
  });
}

/**
 * 2. Body Composition Trend Line Chart (Selectable Metric)
 */
export function renderBodyChart({ canvasId, sessions, metricKey, lang }) {
  destroyChart(canvasId);
  const canvas = document.getElementById(canvasId);
  if (!canvas || typeof Chart === "undefined") return;

  const METRIC_META = {
    weightKg: { label: `${t(lang, "weightLabel")} (kg)`, color: "#EA580C", fill: "rgba(234, 88, 12, 0.14)" },
    bodyFatPercent: { label: `${t(lang, "bodyFatLabel")} (%)`, color: "#D97706", fill: "rgba(217, 119, 6, 0.14)" },
    muscleMassKg: { label: `${t(lang, "muscleLabel")} (kg)`, color: "#059669", fill: "rgba(5, 150, 105, 0.15)" },
    bodyWaterPercent: { label: `${t(lang, "waterLabel")} (%)`, color: "#0284C7", fill: "rgba(2, 132, 199, 0.14)" },
    bmi: { label: t(lang, "bmiLabel"), color: "#7C3AED", fill: "rgba(124, 58, 237, 0.14)" },
    basalMetabolism: { label: `${t(lang, "bmrLabel")} (kcal)`, color: "#DC2626", fill: "rgba(220, 38, 38, 0.12)" },
    visceralFat: { label: t(lang, "visceralLabel"), color: "#B45309", fill: "rgba(180, 83, 9, 0.14)" },
  };

  const meta = METRIC_META[metricKey] || METRIC_META.weightKg;
  const points = [...sessions]
    .filter((s) => s.date && s[metricKey] !== null && s[metricKey] !== undefined && !Number.isNaN(Number(s[metricKey])))
    .sort((a, b) => a.date.localeCompare(b.date));

  chartInstances[canvasId] = new Chart(canvas, {
    type: "line",
    data: {
      labels: points.map((p) => p.date.slice(5)),
      datasets: [
        {
          label: meta.label,
          data: points.map((p) => Number(p[metricKey])),
          borderColor: meta.color,
          backgroundColor: meta.fill,
          fill: true,
          borderWidth: 2.5,
          tension: 0.35,
          pointRadius: 4.5,
          pointHoverRadius: 7,
          pointBackgroundColor: "#FFFFFF",
          pointBorderColor: meta.color,
          pointBorderWidth: 2.5,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: {
        legend: { display: false },
        tooltip: {
          backgroundColor: "#1C1917",
          padding: 12,
          cornerRadius: 12,
        },
      },
      scales: {
        x: { grid: { display: false }, ticks: BASE_TICK },
        y: { grid: BASE_GRID, ticks: BASE_TICK },
      },
    },
  });
}

/**
 * 3. Muscle Group Balance Doughnut Chart
 */
export function renderBalanceChart({ canvasId, sessions, machines, lang }) {
  destroyChart(canvasId);
  const canvas = document.getElementById(canvasId);
  if (!canvas || typeof Chart === "undefined") return;

  const machineMap = new Map(machines.map((m) => [m.id, m]));
  const counts = new Map();

  for (const s of sessions) {
    for (const set of s.sets || []) {
      const m = machineMap.get(set.machineId);
      const group = normalizeBodyPartGroup(m?.bodyPart || m?.translations?.ja?.bodyPart || "");
      counts.set(group, (counts.get(group) || 0) + 1);
    }
  }

  const entries = Array.from(counts.entries()).sort((a, b) => b[1] - a[1]);
  const palette = ["#EA580C", "#059669", "#F59E0B", "#0EA5E9", "#8B5CF6", "#E11D48", "#57534E"];

  chartInstances[canvasId] = new Chart(canvas, {
    type: "doughnut",
    data: {
      labels: entries.map(([g]) => getBodyPartGroupLabel(g, lang)),
      datasets: [
        {
          data: entries.map(([, c]) => c),
          backgroundColor: entries.map((_, i) => palette[i % palette.length]),
          borderColor: "#FFFDF9",
          borderWidth: 3,
          hoverOffset: 8,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      cutout: "64%",
      plugins: {
        legend: {
          position: "bottom",
          labels: {
            usePointStyle: true,
            padding: 14,
            color: "#44403C",
            font: { size: 11, weight: "600" },
          },
        },
        tooltip: {
          backgroundColor: "#1C1917",
          padding: 12,
          cornerRadius: 12,
        },
      },
    },
  });

  return entries;
}

/**
 * 4. Pre-Workout Vitals (Systolic / Diastolic / Pulse)
 */
export function renderVitalsChart({ canvasId, sessions, lang }) {
  destroyChart(canvasId);
  const canvas = document.getElementById(canvasId);
  if (!canvas || typeof Chart === "undefined") return;

  const points = [...sessions]
    .filter((s) => s.date && (Number(s.systolic) > 0 || Number(s.pulse) > 0))
    .sort((a, b) => a.date.localeCompare(b.date));

  chartInstances[canvasId] = new Chart(canvas, {
    type: "line",
    data: {
      labels: points.map((p) => p.date.slice(5)),
      datasets: [
        {
          label: `${t(lang, "bpLabel")} (Sys)`,
          data: points.map((p) => Number(p.systolic) || null),
          borderColor: "#E11D48",
          backgroundColor: "#E11D48",
          borderWidth: 2.2,
          tension: 0.3,
          pointRadius: 3.5,
        },
        {
          label: `${t(lang, "bpLabel")} (Dia)`,
          data: points.map((p) => Number(p.diastolic) || null),
          borderColor: "#F97316",
          backgroundColor: "#F97316",
          borderWidth: 2.2,
          tension: 0.3,
          pointRadius: 3.5,
        },
        {
          label: `${t(lang, "pulseLabel")} (bpm)`,
          data: points.map((p) => Number(p.pulse) || null),
          borderColor: "#059669",
          backgroundColor: "#059669",
          borderDash: [5, 4],
          borderWidth: 2.2,
          tension: 0.3,
          pointRadius: 3.5,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      interaction: { mode: "index", intersect: false },
      plugins: {
        legend: {
          position: "top",
          align: "end",
          labels: { usePointStyle: true, boxWidth: 8, color: "#57534E", font: { size: 11, weight: "600" } },
        },
        tooltip: {
          backgroundColor: "#1C1917",
          padding: 12,
          cornerRadius: 12,
        },
      },
      scales: {
        x: { grid: { display: false }, ticks: BASE_TICK },
        y: { grid: BASE_GRID, ticks: BASE_TICK, suggestedMin: 55, suggestedMax: 150 },
      },
    },
  });
}
