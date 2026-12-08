// One Finger Challenge — admin dashboard (static, Firebase Web SDK v11 modular).
import { initializeApp } from "https://www.gstatic.com/firebasejs/11.10.0/firebase-app.js";
import {
  getAuth, GoogleAuthProvider, onAuthStateChanged, signInWithPopup, signOut, connectAuthEmulator,
} from "https://www.gstatic.com/firebasejs/11.10.0/firebase-auth.js";
import {
  getFirestore, connectFirestoreEmulator, collection, doc, getDoc, getDocs, query, where, orderBy, limit,
  startAt, endAt, documentId,
} from "https://www.gstatic.com/firebasejs/11.10.0/firebase-firestore.js";
import { getFunctions, httpsCallable, connectFunctionsEmulator } from "https://www.gstatic.com/firebasejs/11.10.0/firebase-functions.js";
import {
  GAMES, GAME_TITLE, BOARD_MODES, TOURNAMENT_MODES, PERIODS, el, select, field, toast, ask, busy, fmt, pct, duration,
  dateTime, toMs, money, periodKey, dayKey, addDaysKey, gameForDay, chart,
} from "./lib.js";

const root = document.getElementById("app");
const C = { primary: "#8B5CF6", secondary: "#22D3EE", accent: "#FBBF24", success: "#22C55E", danger: "#EF4444" };

let db, auth, fns, currentUser;

// ---------------------------------------------------------------- bootstrap
async function boot() {
  let cfg;
  try {
    cfg = await import("./config.js");
    if (!cfg.firebaseConfig?.apiKey || cfg.firebaseConfig.apiKey === "YOUR_API_KEY") throw new Error("placeholder");
  } catch {
    return renderSetup();
  }
  const app = initializeApp(cfg.firebaseConfig);
  auth = getAuth(app);
  db = getFirestore(app);
  fns = getFunctions(app, cfg.functionsRegion ?? "asia-south1");
  if (cfg.useEmulators) {
    connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
    connectFirestoreEmulator(db, "127.0.0.1", 8080);
    connectFunctionsEmulator(fns, "127.0.0.1", 5001);
  }
  onAuthStateChanged(auth, async (user) => {
    currentUser = user;
    if (!user) return renderSignIn();
    const token = await user.getIdTokenResult(true);
    if (token.claims.admin !== true) return renderNotAuthorized(user);
    renderShell();
  });
}

function renderSetup() {
  root.replaceChildren(
    el("div", { class: "center-screen" },
      el("div", { class: "card auth-card" },
        el("div", { class: "brand-mark" }, "☝"),
        el("h1", {}, "Setup needed"),
        el("p", {}, "This dashboard has no Firebase config yet."),
        el("ol", { class: "setup-steps" },
          el("li", {}, "Copy ", el("code", {}, "admin/config.example.js"), " to ", el("code", {}, "admin/config.js"), "."),
          el("li", {}, "Paste your Firebase web app config into it."),
          el("li", {}, "Enable Google sign-in in Firebase Authentication."),
          el("li", {}, "Give your account the admin claim: ", el("code", {}, "npm run set-admin -- you@example.com"), " in ", el("code", {}, "functions/"), "."),
        ),
      ),
    ),
  );
}

function renderSignIn() {
  const btn = el("button", { class: "btn", onclick: () => busy(btn, () => signInWithPopup(auth, new GoogleAuthProvider())) }, "Sign in with Google");
  root.replaceChildren(
    el("div", { class: "center-screen" },
      el("div", { class: "card auth-card" },
        el("div", { class: "brand-mark" }, "☝"),
        el("h1", {}, "One Finger Admin"),
        el("p", {}, "Sign in with an admin Google account."),
        btn,
      ),
    ),
  );
}

function renderNotAuthorized(user) {
  root.replaceChildren(
    el("div", { class: "center-screen" },
      el("div", { class: "card auth-card" },
        el("div", { class: "brand-mark", style: "background:var(--danger)" }, "!"),
        el("h1", {}, "Not authorized"),
        el("p", {}, `${user.email ?? user.uid} does not have the admin claim. Ask an owner to run set-admin, then sign in again.`),
        el("button", { class: "btn ghost", onclick: () => signOut(auth) }, "Sign out"),
      ),
    ),
  );
}

// ---------------------------------------------------------------- shell + router
const SECTIONS = [
  ["overview", "Overview", renderOverview],
  ["leaderboards", "Leaderboards", renderLeaderboards],
  ["daily", "Daily challenges", renderDaily],
  ["tournaments", "Tournaments", renderTournaments],
  ["games", "Games", renderGames],
  ["users", "Users", renderUsers],
  ["suspicious", "Suspicious scores", renderSuspicious],
  ["notifications", "Notifications", renderNotifications],
  ["monetization", "Monetization", renderMonetization],
];

let mainEl;
function renderShell() {
  const links = () => SECTIONS.map(([id, label]) => el("a", { class: "nav-link", href: `#${id}`, dataset: { id } }, el("span", { class: "dot" }), label));
  const brand = el("div", { class: "brand" }, el("div", { class: "brand-mark" }, "☝"), "One Finger Admin");
  const signOutBtn = el("button", { class: "btn ghost small", onclick: () => signOut(auth) }, "Sign out");
  mainEl = el("main", { id: "main", tabindex: "-1" });
  root.replaceChildren(
    el("div", { class: "shell" },
      el("nav", { class: "sidebar", "aria-label": "Sections" }, brand, links(),
        el("div", { class: "sidebar-foot" }, el("div", { class: "who muted" }, currentUser.email ?? currentUser.uid), signOutBtn)),
      el("div", {},
        el("header", { class: "topbar" },
          el("div", { class: "topbar-row" }, brand.cloneNode(true), el("button", { class: "btn ghost small", onclick: () => signOut(auth) }, "Sign out")),
          el("nav", { class: "tabs", "aria-label": "Sections" }, links())),
        mainEl),
    ),
  );
  window.onhashchange = route;
  route();
}

let routeToken = 0;
async function route() {
  const id = location.hash.slice(1) || "overview";
  const section = SECTIONS.find((s) => s[0] === id) ?? SECTIONS[0];
  document.querySelectorAll(".nav-link").forEach((a) => (a.dataset.id === section[0] ? a.setAttribute("aria-current", "page") : a.removeAttribute("aria-current")));
  document.querySelector(`.tabs .nav-link[data-id="${section[0]}"]`)?.scrollIntoView({ inline: "center", block: "nearest" });
  const token = ++routeToken;
  mainEl.replaceChildren(el("div", { class: "center-screen", style: "min-height:40vh" }, el("div", { class: "spinner" })));
  try {
    const content = await section[2]();
    if (token === routeToken) mainEl.replaceChildren(...[content].flat());
  } catch (err) {
    console.error(err);
    if (token === routeToken) mainEl.replaceChildren(head(section[1]), el("div", { class: "error-box" }, err.message ?? String(err)));
  }
  window.scrollTo({ top: 0 });
}

const head = (title, sub, ...actions) =>
  el("div", { class: "page-head" }, el("div", {}, el("h2", {}, title), sub ? el("p", {}, sub) : null), actions.length ? el("div", { class: "row-actions" }, actions) : null);

const call = (name, data) => httpsCallable(fns, name)(data).then((r) => r.data);
const gameOptions = GAMES.map(([id, t]) => [id, t]);

// ---------------------------------------------------------------- overview
async function loadStats(days = 30) {
  const snap = await getDocs(query(collection(db, "admin_stats"), orderBy(documentId(), "desc"), limit(days)));
  return snap.docs.map((d) => ({ day: d.id, ...d.data() })).reverse();
}

async function renderOverview() {
  const stats = await loadStats();
  const last = stats[stats.length - 1] ?? {};
  const labels = stats.map((s) => s.day.slice(5));
  const kpi = (label, value, sub, tone = "") => el("div", { class: `card kpi ${tone}` }, el("div", { class: "label" }, label), el("div", { class: "value" }, value), sub ? el("div", { class: "sub" }, sub) : null);
  const chartCard = (title, c) => el("div", { class: "card chart-card" }, el("h3", {}, title), c);
  return [
    head("Overview", last.day ? `UTC day ${last.day} · updated hourly by aggregateAdminStats` : "No stats yet — aggregateAdminStats runs hourly."),
    el("div", { class: "grid kpis" },
      kpi("Total users", fmt(last.users), last.newUsers !== undefined ? `+${fmt(last.newUsers)} today` : null, "primary"),
      kpi("DAU", fmt(last.dau), null, "secondary"),
      kpi("MAU", fmt(last.mau), last.mau ? `DAU/MAU ${pct(last.dau / last.mau)}` : null),
      kpi("Games played", fmt(last.gamesPlayed), "validated today", "accent"),
      kpi("Avg session", duration(last.avgSessionMs)),
      kpi("D1 retention", pct(last.retentionD1), null, "success"),
      kpi("D7 retention", pct(last.retentionD7), null, "success"),
    ),
    el("div", { class: "grid charts" },
      chartCard("Daily & monthly active users", chart({ labels, series: [
        { label: "DAU", color: C.secondary, values: stats.map((s) => s.dau ?? null) },
        { label: "MAU", color: C.primary, values: stats.map((s) => s.mau ?? null) },
      ] })),
      chartCard("Games played", chart({ labels, type: "bar", series: [{ label: "Games", color: C.accent, values: stats.map((s) => s.gamesPlayed ?? null) }] })),
      chartCard("Average session", chart({ labels, format: (v) => duration(v), series: [{ label: "Avg session", color: C.success, values: stats.map((s) => s.avgSessionMs ?? null) }] })),
      chartCard("Retention", chart({ labels, format: (v) => `${v}%`, series: [
        { label: "D1", color: C.success, values: stats.map((s) => (s.retentionD1 == null ? null : Math.round(s.retentionD1 * 100))) },
        { label: "D7", color: C.secondary, values: stats.map((s) => (s.retentionD7 == null ? null : Math.round(s.retentionD7 * 100))) },
      ] })),
    ),
  ];
}

// ---------------------------------------------------------------- leaderboards
async function renderLeaderboards() {
  const game = select("game", gameOptions, "tap_rush");
  const mode = select("mode", BOARD_MODES.map((m) => [m]), "classic");
  const period = select("period", PERIODS.map((p) => [p]), "weekly");
  const key = el("input", { name: "key", value: periodKey("weekly") });
  const country = el("input", { name: "country", placeholder: "All", maxlength: 2, style: "text-transform:uppercase" });
  const out = el("div");
  period.onchange = () => (key.value = periodKey(period.value));
  const load = async () => {
    const id = `${game.value}__${mode.value}__${period.value}__${key.value.trim()}`;
    const entries = collection(db, "leaderboards", id, "entries");
    const cc = country.value.trim().toUpperCase();
    const q = cc
      ? query(entries, where("countryCode", "==", cc), orderBy("score", "desc"), orderBy("achievedAt", "asc"), limit(50))
      : query(entries, orderBy("score", "desc"), orderBy("achievedAt", "asc"), limit(50));
    const [board, snap] = await Promise.all([getDoc(doc(db, "leaderboards", id)), getDocs(q)]);
    const rows = snap.docs.map((d, i) => {
      const e = d.data();
      return el("tr", {},
        el("td", { class: "rank num" }, `#${i + 1}`),
        el("td", {}, el("div", {}, e.username ?? "Player"), el("div", { class: "muted mono" }, e.uid)),
        el("td", { class: "hide-sm" }, e.countryCode || "—"),
        el("td", { class: "num" }, el("strong", {}, fmt(e.score))),
        el("td", { class: "muted hide-sm" }, dateTime(e.achievedAt)));
    });
    out.replaceChildren(
      el("div", { class: "card" },
        el("div", { class: "page-head", style: "margin-bottom:8px" },
          el("div", {}, el("h3", { class: "mono" }, id), el("p", {}, board.exists() ? `${fmt(board.data().entryCount)} players · updated ${dateTime(board.data().updatedAt)}` : "Board does not exist yet"))),
        rows.length
          ? el("div", { class: "table-wrap" }, el("table", {}, el("thead", {}, el("tr", {}, el("th", {}, "Rank"), el("th", {}, "Player"), el("th", { class: "hide-sm" }, "Country"), el("th", {}, "Score"), el("th", { class: "hide-sm" }, "Achieved"))), el("tbody", {}, rows)))
          : el("div", { class: "empty" }, "No entries")),
    );
  };
  const btn = el("button", { class: "btn", onclick: () => busy(btn, load) }, "Load top 50");
  await load();
  return [
    head("Leaderboards", "Top 50 per board, ordered by score then earliest run."),
    el("div", { class: "card" }, el("div", { class: "toolbar", style: "margin:0" },
      field("Game", game), field("Mode", mode), field("Period", period), field("Period key", key), field("Country", country), btn)),
    el("div", { style: "margin-top:16px" }, out),
  ];
}

// ---------------------------------------------------------------- daily challenges
async function renderDaily() {
  const today = dayKey(Date.now());
  const days = Array.from({ length: 14 }, (_, i) => addDaysKey(today, i));
  const snap = await getDocs(query(collection(db, "daily_challenges"), where(documentId(), ">=", days[0]), where(documentId(), "<=", days[13])));
  const byDay = Object.fromEntries(snap.docs.map((d) => [d.id, d.data()]));

  const rows = days.map((day) => {
    const dc = byDay[day];
    const gameId = dc?.gameId ?? gameForDay(day);
    const edit = el("button", { class: "btn ghost small" }, "Edit");
    edit.onclick = async () => {
      const v = await ask({
        title: `Daily challenge ${day}`,
        message: "Saving regenerates the seed for the chosen game. Avoid editing today's challenge once players have started.",
        fields: [
          { name: "gameId", label: "Game", options: gameOptions, value: gameId },
          { name: "rewardCoins", label: "Reward coins", type: "number", min: 0, max: 10000, value: dc?.rewardCoins ?? 50 },
          { name: "rules", label: "Rules (JSON)", type: "textarea", value: JSON.stringify(dc?.rules ?? {}, null, 2) },
        ],
        confirm: "Save",
      });
      if (!v) return;
      let rules;
      try { rules = JSON.parse(v.rules || "{}"); } catch { return toast("Rules must be valid JSON", "error"); }
      await busy(edit, async () => {
        await call("adminUpsertDailyChallenge", { date: day, gameId: v.gameId, rewardCoins: Number(v.rewardCoins), rules });
        toast(`Saved ${day}`);
        route();
      });
    };
    return el("div", { class: "row-card" },
      el("div", {},
        el("div", { class: "title" }, `${day} · ${GAME_TITLE[gameId] ?? gameId}`),
        el("div", { class: "meta" },
          day === today ? el("span", { class: "pill accent" }, "Today") : null,
          dc ? el("span", { class: "pill success" }, "Scheduled") : el("span", { class: "pill" }, "Auto rotation"),
          el("span", {}, `Reward ${fmt(dc?.rewardCoins ?? 50)} coins`),
          dc ? el("span", { class: "mono" }, `seed ${dc.seed}`) : null,
          dc?.rules && Object.keys(dc.rules).length ? el("span", { class: "mono" }, JSON.stringify(dc.rules)) : null)),
      el("div", { class: "row-actions" }, edit));
  });
  return [head("Daily challenges", "Next 14 UTC days. Unscheduled days use the automatic rotation."), el("div", { class: "list" }, rows)];
}

// ---------------------------------------------------------------- tournaments
const toLocalInput = (ms) => {
  const d = new Date(ms);
  const p = (n) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
};
const rewardsToText = (r = []) => r.map((t) => `${t.rankFrom}-${t.rankTo}:${t.coins}`).join("\n");
function parseRewards(text) {
  return text.split(/\n|,/).map((l) => l.trim()).filter(Boolean).map((l) => {
    const m = /^(\d+)(?:-(\d+))?\s*:\s*(\d+)$/.exec(l);
    if (!m) throw new Error(`Bad reward line "${l}" — use 1-3:500`);
    return { rankFrom: Number(m[1]), rankTo: Number(m[2] ?? m[1]), coins: Number(m[3]) };
  });
}

async function editTournament(t) {
  const now = Date.now();
  const v = await ask({
    title: t ? `Edit ${t.title}` : "New tournament",
    message: "Times are in your local time zone. Rewards: one tier per line, e.g. 1-1:500, 2-10:100.",
    fields: [
      { name: "title", label: "Title", value: t?.title ?? "", required: true },
      { name: "gameId", label: "Game", options: gameOptions, value: t?.gameId ?? "tap_rush" },
      { name: "mode", label: "Mode", options: TOURNAMENT_MODES.map((m) => [m]), value: t?.mode ?? "classic" },
      { name: "startAt", label: "Starts", type: "datetime-local", value: toLocalInput(toMs(t?.startAt) ?? now + 3600_000), required: true },
      { name: "endAt", label: "Ends", type: "datetime-local", value: toLocalInput(toMs(t?.endAt) ?? now + 7 * 86_400_000), required: true },
      { name: "entryRule", label: "Entry rule", value: t?.entryRule ?? "min_games:3" },
      { name: "status", label: "Status", options: [["", "Auto"], ["scheduled"], ["active"], ["cancelled"]], value: "" },
      { name: "rewards", label: "Rewards", type: "textarea", value: rewardsToText(t?.rewards ?? [{ rankFrom: 1, rankTo: 1, coins: 500 }, { rankFrom: 2, rankTo: 3, coins: 250 }, { rankFrom: 4, rankTo: 10, coins: 100 }]) },
    ],
    confirm: t ? "Save" : "Create",
  });
  if (!v) return;
  await busy(null, async () => {
    const res = await call("adminUpsertTournament", {
      ...(t ? { id: t.id } : {}),
      title: v.title.trim(),
      gameId: v.gameId,
      mode: v.mode,
      startAtMs: new Date(v.startAt).getTime(),
      endAtMs: new Date(v.endAt).getTime(),
      entryRule: v.entryRule.trim() || "none",
      rewards: parseRewards(v.rewards),
      ...(v.status ? { status: v.status } : {}),
    });
    toast(`Saved tournament ${res.id}`);
    route();
  });
}

async function renderTournaments() {
  const snap = await getDocs(query(collection(db, "tournaments"), orderBy("startAt", "desc"), limit(50)));
  const tone = { active: "success", scheduled: "secondary", completed: "primary", cancelled: "danger" };
  const rows = snap.docs.map((d) => {
    const t = { id: d.id, ...d.data() };
    return el("div", { class: "row-card" },
      el("div", {},
        el("div", { class: "title" }, t.title),
        el("div", { class: "meta" },
          el("span", { class: `pill ${tone[t.status] ?? ""}` }, t.status),
          el("span", {}, `${GAME_TITLE[t.gameId] ?? t.gameId} · ${t.mode}`),
          el("span", {}, `${dateTime(t.startAt)} → ${dateTime(t.endAt)}`),
          el("span", {}, `${fmt(t.entryCount ?? 0)} players`),
          el("span", {}, t.entryRule),
          el("span", { class: "mono" }, rewardsToText(t.rewards).replace(/\n/g, ", ")))),
      el("div", { class: "row-actions" }, t.status === "completed" ? null : el("button", { class: "btn ghost small", onclick: () => editTournament(t) }, "Edit")));
  });
  return [
    head("Tournaments", "Fixed game, mode and seed; finished hourly by hourlyMaintenance.", el("button", { class: "btn", onclick: () => editTournament(null) }, "New tournament")),
    rows.length ? el("div", { class: "list" }, rows) : el("div", { class: "card empty" }, "No tournaments yet"),
  ];
}

// ---------------------------------------------------------------- games
async function renderGames() {
  const snap = await getDocs(collection(db, "games"));
  const docs = Object.fromEntries(snap.docs.map((d) => [d.id, d.data()]));
  const toggle = (gameId, key, label, value) => {
    const input = el("input", { type: "checkbox", checked: value });
    input.onchange = () => busy(input, async () => {
      await call("adminSetGameActive", { gameId, [key]: input.checked });
      toast(`${GAME_TITLE[gameId]}: ${label} ${input.checked ? "on" : "off"}`);
    }).then((r) => { if (r === undefined) input.checked = !input.checked; });
    return el("label", { class: "toggle" }, input, el("span", { class: "track" }), label);
  };
  const rows = GAMES.map(([id, title]) => {
    const g = docs[id] ?? {};
    return el("div", { class: "row-card" },
      el("div", {}, el("div", { class: "title" }, g.title ?? title), el("div", { class: "meta" }, el("span", { class: "mono" }, id), g.version ? el("span", {}, `v${g.version}`) : el("span", {}, "not seeded (active by default)"))),
      el("div", { class: "row-actions", style: "gap:16px" },
        toggle(id, "isActive", "Active", g.isActive !== false),
        toggle(id, "featured", "Featured", g.featured === true),
        toggle(id, "isNew", "New", g.isNew === true)));
  });
  return [head("Games", "Disabling a game blocks new sessions (startSession) immediately."), el("div", { class: "list" }, rows)];
}

// ---------------------------------------------------------------- users
function userRow(u) {
  const ban = el("button", { class: `btn small ${u.banned ? "success" : "danger"}` }, u.banned ? "Unban" : "Ban");
  ban.onclick = async () => {
    const v = await ask({
      title: `${u.banned ? "Unban" : "Ban"} ${u.username ?? u.id}?`,
      message: u.banned ? "The user can play and rank again (removed entries are not restored)." : "Banning removes every leaderboard entry of this user and blocks new sessions.",
      fields: u.banned ? [] : [{ name: "reason", label: "Reason", value: "" }],
      confirm: u.banned ? "Unban" : "Ban",
      danger: !u.banned,
    });
    if (!v) return;
    await busy(ban, async () => {
      const r = await call("adminModerateUser", { uid: u.id, action: u.banned ? "unban" : "ban", reason: v.reason || undefined });
      toast(u.banned ? "User unbanned" : `User banned, ${r.removedEntries} entries removed`);
      u.banned = !u.banned;
      row.replaceWith(userRow(u));
    });
  };
  const grant = el("button", { class: "btn ghost small" }, "Coins");
  grant.onclick = async () => {
    const v = await ask({
      title: `Adjust coins for ${u.username ?? u.id}`,
      message: `Current balance ${fmt(u.totalCoins ?? 0)}. Use a negative number to remove coins.`,
      fields: [{ name: "amount", label: "Amount", type: "number", value: 100, required: true }, { name: "note", label: "Note", value: "" }],
      confirm: "Apply",
    });
    if (!v) return;
    await busy(grant, async () => {
      const r = await call("adminGrantCoins", { uid: u.id, amount: Math.trunc(Number(v.amount)), note: v.note || undefined });
      toast(`New balance ${fmt(r.totalCoins)}`);
      u.totalCoins = r.totalCoins;
      row.replaceWith(userRow(u));
    });
  };
  const row = el("div", { class: "row-card" },
    el("div", {},
      el("div", { class: "title" }, u.username ?? "(no username)", " ", u.banned ? el("span", { class: "pill danger" }, "Banned") : null, " ",
        u.premiumStatus === "active" || u.premiumStatus === "grace" ? el("span", { class: "pill accent" }, "Premium") : null),
      el("div", { class: "meta" },
        el("span", { class: "mono" }, u.id),
        u.email ? el("span", {}, u.email) : el("span", {}, "guest"),
        el("span", {}, u.countryCode || "—"),
        el("span", {}, `${fmt(u.totalCoins ?? 0)} coins`),
        el("span", {}, `${fmt(u.totalGamesPlayed ?? 0)} games`),
        el("span", {}, `streak ${fmt(u.streakDays ?? 0)}`),
        el("span", {}, `last played ${u.lastPlayedDay ?? "—"}`))),
    el("div", { class: "row-actions" }, grant, ban));
  return row;
}

async function renderUsers() {
  const input = el("input", { name: "q", placeholder: "username prefix or exact uid", autocomplete: "off" });
  const out = el("div", { class: "list" });
  const search = async () => {
    const term = input.value.trim();
    const users = collection(db, "users");
    let docs = [];
    if (term) {
      const byUid = await getDoc(doc(db, "users", term)).catch(() => null);
      if (byUid?.exists()) docs.push(byUid);
      const p = term.toLowerCase();
      const snap = await getDocs(query(users, orderBy("usernameLower"), startAt(p), endAt(`${p}`), limit(25)));
      docs.push(...snap.docs.filter((d) => d.id !== byUid?.id));
    } else {
      docs = (await getDocs(query(users, orderBy("createdAt", "desc"), limit(25)))).docs;
    }
    out.replaceChildren(...(docs.length ? docs.map((d) => userRow({ id: d.id, ...d.data() })) : [el("div", { class: "card empty" }, "No users found")]));
  };
  const btn = el("button", { class: "btn", type: "submit" }, "Search");
  const form = el("form", { class: "toolbar", onsubmit: (e) => { e.preventDefault(); busy(btn, search); } }, field("Search", input), btn);
  await search();
  return [head("Users", "Newest 25 users, or search by username prefix / uid."), form, out];
}

// ---------------------------------------------------------------- suspicious scores
async function renderSuspicious() {
  const snap = await getDocs(query(collection(db, "scores"), where("flagged", "==", true), orderBy("achievedAt", "desc"), limit(50)));
  const rows = snap.docs.map((d) => {
    const s = d.data();
    const review = (decision) => async (e) => {
      const ok = await ask({
        title: decision === "approve" ? "Approve score?" : "Reject score?",
        message: decision === "approve" ? "The score stays on the boards and is marked verified." : "The score is removed from the boards and replaced by the player's next best run.",
        confirm: decision === "approve" ? "Approve" : "Reject",
        danger: decision === "reject",
      });
      if (!ok) return;
      await busy(e.target, async () => {
        await call("adminReviewScore", { scoreId: d.id, decision });
        toast(decision === "approve" ? "Score approved" : "Score rejected");
        card.remove();
      });
    };
    const statText = Object.entries(s.stats ?? {}).slice(0, 8).map(([k, v]) => `${k}=${v}`).join(" · ");
    const card = el("div", { class: "row-card" },
      el("div", {},
        el("div", { class: "title" }, `${fmt(s.score)} in ${GAME_TITLE[s.gameId] ?? s.gameId} · ${s.mode}`),
        el("div", { class: "meta" },
          (s.flagReasons ?? []).map((r) => el("span", { class: "pill danger" }, r)),
          el("span", {}, `cap ${fmt(s.maxScore)}`),
          el("span", {}, duration(s.durationMs)),
          el("span", {}, dateTime(s.achievedAt)),
          el("span", { class: "mono" }, `uid ${s.uid}`),
          statText ? el("span", { class: "mono" }, statText) : null)),
      el("div", { class: "row-actions" },
        el("button", { class: "btn success small", onclick: review("approve") }, "Approve"),
        el("button", { class: "btn danger small", onclick: review("reject") }, "Reject")));
    return card;
  });
  return [
    head("Suspicious scores", "Accepted but flagged by scoreRules (near the cap, very fast reactions, superhuman precision)."),
    rows.length ? el("div", { class: "list" }, rows) : el("div", { class: "card empty" }, "Nothing to review"),
  ];
}

// ---------------------------------------------------------------- notifications
async function renderNotifications() {
  const target = select("target", [["topic", "Topic"], ["user", "Single user"]], "topic");
  const topic = el("input", { name: "topic", value: "daily" });
  const uid = el("input", { name: "uid", placeholder: "user uid" });
  const title = el("input", { name: "title", maxlength: 80, required: true, placeholder: "Title" });
  const message = el("textarea", { name: "message", maxlength: 300, required: true, placeholder: "Message" });
  const topicField = field("Topic", topic);
  const uidField = field("User uid", uid);
  const sync = () => { topicField.hidden = target.value !== "topic"; uidField.hidden = target.value !== "user"; };
  target.onchange = sync;
  sync();
  const btn = el("button", { class: "btn", type: "submit" }, "Send");
  const form = el("form", {
    class: "card",
    onsubmit: async (e) => {
      e.preventDefault();
      const ok = await ask({ title: "Send notification?", message: target.value === "topic" ? `Everyone subscribed to "${topic.value}" receives it.` : `Sent to ${uid.value}.`, confirm: "Send" });
      if (!ok) return;
      await busy(btn, async () => {
        const r = await call("adminSendNotification", {
          target: target.value,
          ...(target.value === "topic" ? { topic: topic.value.trim() } : { uid: uid.value.trim() }),
          title: title.value.trim(),
          message: message.value.trim(),
        });
        toast(target.value === "topic" ? "Sent to topic" : r.pushed ? "Pushed and saved to inbox" : "Saved to inbox (push skipped: no token or daily cap)");
        form.reset();
        topic.value = "daily";
        sync();
      });
    },
  },
  el("div", { class: "form-grid" }, field("Target", target), topicField, uidField, field("Title", title, "wide"), field("Message", message, "wide")),
  el("div", { class: "row-actions", style: "margin-top:14px" }, btn));
  return [head("Notifications", "Users get at most 3 pushes per day; inbox items are always stored."), form];
}

// ---------------------------------------------------------------- monetization
async function renderMonetization() {
  const stats = await loadStats();
  const last = stats[stats.length - 1] ?? {};
  const labels = stats.map((s) => s.day.slice(5));
  const sum = (k) => stats.reduce((a, s) => a + (s[k] ?? 0), 0);
  const kpi = (label, value, sub, tone) => el("div", { class: `card kpi ${tone ?? ""}` }, el("div", { class: "label" }, label), el("div", { class: "value" }, value), sub ? el("div", { class: "sub" }, sub) : null);
  return [
    head("Monetization", "Premium = ofc_premium subscription. Revenue is the recurring price of new subscriptions verified that day (gross, before Google's fee, mixed currencies)."),
    el("div", { class: "grid kpis" },
      kpi("Premium active", fmt(last.premiumActive), last.users ? `${pct(last.premiumActive / last.users)} of users` : null, "accent"),
      kpi("Rewarded ads today", fmt(last.adRewards), null, "secondary"),
      kpi("Rewarded ads (30 d)", fmt(sum("adRewards"))),
      kpi("Revenue today", money(last.revenueMicros), null, "success"),
      kpi("Revenue (30 d)", money(sum("revenueMicros")), null, "success"),
    ),
    el("div", { class: "grid charts" },
      el("div", { class: "card chart-card" }, el("h3", {}, "Premium subscribers"), chart({ labels, series: [{ label: "Premium", color: C.accent, values: stats.map((s) => s.premiumActive ?? null) }] })),
      el("div", { class: "card chart-card" }, el("h3", {}, "Rewarded ads watched"), chart({ labels, type: "bar", series: [{ label: "Rewarded", color: C.secondary, values: stats.map((s) => s.adRewards ?? null) }] })),
      el("div", { class: "card chart-card" }, el("h3", {}, "Revenue"), chart({ labels, type: "bar", format: (v) => money(v), series: [{ label: "Revenue", color: C.success, values: stats.map((s) => s.revenueMicros ?? null) }] })),
    ),
  ];
}

boot();
