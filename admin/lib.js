// Small DOM, formatting, period and chart helpers for the admin dashboard.
// All user-controlled text goes through textContent (el()), never innerHTML.

export const GAMES = [
  ["tap_rush", "Tap Rush"],
  ["dont_touch_red", "Don't Touch Red"],
  ["perfect_drop", "Perfect Drop"],
  ["prism_hop", "Prism Hop"],
  ["reaction_master", "Reaction Master"],
  ["stack_master", "Stack Master"],
  ["ball_escape", "Ball Escape"],
  ["number_blitz", "Number Blitz"],
  ["jump_or_die", "Jump or Die"],
  ["last_second", "Last Second"],
  ["chai_pour", "Chai Pour"],
  ["hit_six", "Sixer Time"],
  ["rickshaw_rush", "Rickshaw Rush"],
  ["phone_balance", "Don't Drop the Phone"],
  ["reel_rush", "Reel Rush"],
  ["ladoo_catch", "Ladoo Catch"],
  ["signal_go", "Signal Go"],
  ["rangoli_dots", "Rangoli Dots"],
];
export const GAME_TITLE = Object.fromEntries(GAMES);
export const BOARD_MODES = ["classic", "time_attack_30", "time_attack_60", "endless", "daily"];
export const TOURNAMENT_MODES = ["classic", "time_attack_30", "time_attack_60", "endless"];
export const PERIODS = ["daily", "weekly", "monthly", "alltime"];

const SVG_NS = "http://www.w3.org/2000/svg";

/** el("div", {class: "x", onclick}, "text", child) */
export function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs ?? {})) {
    if (v === undefined || v === null || v === false) continue;
    if (k.startsWith("on") && typeof v === "function") node.addEventListener(k.slice(2), v);
    else if (k === "class") node.className = v;
    else if (k === "dataset") Object.assign(node.dataset, v);
    else if (k in node && typeof v !== "string") node[k] = v;
    else node.setAttribute(k, v === true ? "" : String(v));
  }
  append(node, children);
  return node;
}

function append(node, children) {
  for (const c of children.flat(Infinity)) {
    if (c === null || c === undefined || c === false) continue;
    node.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

export function svg(tag, attrs = {}, ...children) {
  const node = document.createElementNS(SVG_NS, tag);
  for (const [k, v] of Object.entries(attrs)) if (v !== undefined && v !== null) node.setAttribute(k, String(v));
  for (const c of children.flat()) if (c) node.append(c instanceof Node ? c : document.createTextNode(String(c)));
  return node;
}

export function select(name, options, value) {
  return el(
    "select",
    { name },
    options.map(([v, label]) => el("option", { value: v, selected: v === value }, label ?? v)),
  );
}

export function field(label, control, cls) {
  return el("label", { class: `field ${cls ?? ""}` }, el("span", {}, label), control);
}

let toastTimer;
export function toast(message, kind = "ok") {
  const t = document.getElementById("toast");
  t.textContent = message;
  t.className = `show ${kind}`;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (t.className = ""), 3200);
}

/** Modal form. fields: [{name, label, type, value, options?, required?}] → values or null. */
export function ask({ title, message, fields = [], confirm = "Confirm", danger = false }) {
  const dialog = document.getElementById("dialog");
  return new Promise((resolve) => {
    const inputs = fields.map((f) => {
      const input = f.options
        ? select(f.name, f.options, f.value)
        : f.type === "textarea"
          ? el("textarea", { name: f.name, required: f.required }, f.value ?? "")
          : el("input", { name: f.name, type: f.type ?? "text", value: f.value ?? "", required: f.required, min: f.min, max: f.max, step: f.step });
      return field(f.label, input);
    });
    const form = el(
      "form",
      { method: "dialog" },
      el("h3", {}, title),
      message ? el("p", {}, message) : null,
      el("div", { class: "form-grid" }, inputs),
      el(
        "div",
        { class: "dialog-actions" },
        el("button", { class: "btn ghost", value: "cancel", type: "button", onclick: () => dialog.close("cancel") }, "Cancel"),
        el("button", { class: `btn ${danger ? "danger" : ""}`, value: "ok", type: "submit" }, confirm),
      ),
    );
    dialog.replaceChildren(form);
    dialog.onclose = () => {
      if (dialog.returnValue !== "ok") return resolve(null);
      const data = Object.fromEntries(new FormData(form).entries());
      resolve(data);
    };
    dialog.returnValue = "";
    dialog.showModal();
    form.querySelector("input,select,textarea")?.focus();
  });
}

/** Runs an async action with a disabled button and a toast on error. */
export async function busy(button, fn) {
  if (button) button.disabled = true;
  try {
    return await fn();
  } catch (err) {
    console.error(err);
    toast(errorText(err), "error");
    return undefined;
  } finally {
    if (button) button.disabled = false;
  }
}

export function errorText(err) {
  const reason = err?.details?.reason;
  const msg = err?.message ?? String(err);
  return reason ? `${msg} (${reason})` : msg;
}

// ---------- formatting ----------
const nf = new Intl.NumberFormat("en");
export const fmt = (n) => (n === null || n === undefined || Number.isNaN(n) ? "—" : nf.format(n));
export const pct = (r) => (r === null || r === undefined ? "—" : `${(r * 100).toFixed(1)}%`);
export function duration(ms) {
  if (!ms) return "—";
  const s = Math.round(ms / 1000);
  return s < 60 ? `${s}s` : `${Math.floor(s / 60)}m ${s % 60}s`;
}
export function toMs(ts) {
  if (!ts) return null;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts === "number") return ts;
  return Date.parse(ts);
}
export function dateTime(ts) {
  const ms = toMs(ts);
  return ms ? new Date(ms).toLocaleString(undefined, { dateStyle: "medium", timeStyle: "short" }) : "—";
}
export function money(micros) {
  return micros ? (micros / 1e6).toLocaleString(undefined, { maximumFractionDigits: 2 }) : "0";
}

// ---------- UTC periods (mirror functions/src/periods.ts) ----------
const DAY = 86_400_000;
const pad = (n) => String(n).padStart(2, "0");
export const dayKey = (ms) => {
  const d = new Date(ms);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`;
};
export const monthKey = (ms) => {
  const d = new Date(ms);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}`;
};
export function weekKey(ms) {
  const start = Math.floor(ms / DAY) * DAY;
  const dow = new Date(start).getUTCDay() || 7;
  const thursday = new Date(start + (4 - dow) * DAY);
  const year = thursday.getUTCFullYear();
  const week = Math.floor((thursday - Date.UTC(year, 0, 1)) / DAY / 7) + 1;
  return `${year}-W${pad(week)}`;
}
export function periodKey(period, ms = Date.now()) {
  return { daily: dayKey, weekly: weekKey, monthly: monthKey }[period]?.(ms) ?? "all";
}
export const addDaysKey = (key, n) => dayKey(Date.parse(`${key}T00:00:00Z`) + n * DAY);
/** Mirrors dailyRules.gameForDay: (days since 2026-01-01) mod 10. */
export function gameForDay(key) {
  const n = Math.round((Date.parse(`${key}T00:00:00Z`) - Date.UTC(2026, 0, 1)) / DAY);
  return GAMES[((n % 10) + 10) % 10][0];
}

// ---------- charts ----------
/**
 * Inline SVG line / bar chart. series: [{label, color, values: number[]}], labels: string[].
 */
export function chart({ labels, series, type = "line", height = 180, format = fmt }) {
  const has = series.some((s) => s.values.some((v) => v !== null && v !== undefined));
  if (!has || labels.length === 0) return el("div", { class: "chart-empty" }, "No data yet");
  const W = 600;
  const H = height;
  const pad = { l: 44, r: 10, t: 10, b: 24 };
  const all = series.flatMap((s) => s.values.filter((v) => v !== null && v !== undefined));
  const max = Math.max(1, ...all);
  const n = labels.length;
  const iw = W - pad.l - pad.r;
  const ih = H - pad.t - pad.b;
  const x = (i) => pad.l + (n === 1 ? iw / 2 : (i * iw) / (n - 1));
  const y = (v) => pad.t + ih - (v / max) * ih;

  const root = svg("svg", { viewBox: `0 0 ${W} ${H}`, role: "img", "aria-label": series.map((s) => s.label).join(", ") });
  for (let g = 0; g <= 3; g++) {
    const v = (max * g) / 3;
    root.append(svg("line", { class: "gridline", x1: pad.l, x2: W - pad.r, y1: y(v), y2: y(v) }));
    root.append(svg("text", { class: "axis", x: pad.l - 6, y: y(v) + 4, "text-anchor": "end" }, format(Math.round(v))));
  }
  const step = Math.max(1, Math.ceil(n / 6));
  labels.forEach((l, i) => {
    if (i % step === 0 || i === n - 1) root.append(svg("text", { class: "axis", x: x(i), y: H - 6, "text-anchor": "middle" }, l));
  });

  series.forEach((s, si) => {
    if (type === "bar") {
      const bw = Math.max(2, (iw / n) * 0.7 / series.length);
      s.values.forEach((v, i) => {
        if (v === null || v === undefined) return;
        const bx = (n === 1 ? pad.l + iw / 2 : pad.l + (i * iw) / (n - 1)) - (bw * series.length) / 2 + si * bw;
        root.append(svg("rect", { x: bx, y: y(v), width: bw, height: pad.t + ih - y(v), rx: 2, fill: s.color }, svg("title", {}, `${labels[i]}: ${format(v)}`)));
      });
    } else {
      const pts = s.values.map((v, i) => (v === null || v === undefined ? null : [x(i), y(v)])).filter(Boolean);
      if (!pts.length) return;
      const d = pts.map((p, i) => `${i ? "L" : "M"}${p[0].toFixed(1)},${p[1].toFixed(1)}`).join(" ");
      const area = `${d} L${pts[pts.length - 1][0].toFixed(1)},${pad.t + ih} L${pts[0][0].toFixed(1)},${pad.t + ih} Z`;
      root.append(svg("path", { d: area, fill: s.color, opacity: 0.12 }));
      root.append(svg("path", { d, fill: "none", stroke: s.color, "stroke-width": 2.5, "stroke-linejoin": "round", "stroke-linecap": "round" }));
      const last = pts[pts.length - 1];
      root.append(svg("circle", { cx: last[0], cy: last[1], r: 4, fill: s.color }));
    }
  });
  const legend = series.length > 1
    ? el("div", { class: "muted", style: "display:flex;gap:14px;font-size:12px;margin-top:6px" },
        series.map((s) => el("span", {}, el("span", { style: `display:inline-block;width:10px;height:10px;border-radius:3px;background:${s.color};margin-right:6px` }), s.label)))
    : null;
  return el("div", { class: "chart" }, root, legend);
}
