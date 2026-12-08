/**
 * Admin callables. Every one requires the `admin: true` custom claim (adminCallable).
 */
import { getAuth } from "firebase-admin/auth";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { adminCallable, bool, DAY_PATTERN, db, ID_PATTERN, int, optStr, str } from "./common";
import { GAME_TITLES, isGameId, isMode } from "./constants";
import { dailyChallengeDoc } from "./daily";
import { removeAllEntriesOf, replaceRejectedEntry } from "./leaderboards";
import { notifyUser, sendToTopic } from "./notify";
import { parseDayKey } from "./periods";
import { seedFor } from "./seeds";
import { writeGrant } from "./wallet";

function audit(adminUid: string, action: string, details: Record<string, unknown>) {
  return db().collection("admin_audit").add({ adminUid, action, details, at: FieldValue.serverTimestamp() });
}

export const adminSetGameActive = adminCallable<
  { gameId: string; isActive?: boolean; featured?: boolean; isNew?: boolean },
  { ok: true }
>(async (data, adminUid) => {
  if (!isGameId(data.gameId)) throw new HttpsError("invalid-argument", "Unknown gameId.");
  const patch: Record<string, unknown> = { gameId: data.gameId, updatedAt: FieldValue.serverTimestamp() };
  if (data.isActive !== undefined) patch.isActive = bool(data.isActive, "isActive");
  if (data.featured !== undefined) patch.featured = bool(data.featured, "featured");
  if (data.isNew !== undefined) patch.isNew = bool(data.isNew, "isNew");
  const ref = db().collection("games").doc(data.gameId);
  const snap = await ref.get();
  if (!snap.exists) {
    Object.assign(patch, { title: GAME_TITLES[data.gameId], isActive: patch.isActive ?? true, featured: patch.featured ?? false, isNew: patch.isNew ?? false, version: 1 });
  }
  await ref.set(patch, { merge: true });
  await audit(adminUid, "setGame", patch);
  return { ok: true };
});

export const adminUpsertDailyChallenge = adminCallable<
  { date: string; gameId: string; rules?: Record<string, unknown>; rewardCoins?: number },
  { ok: true; seed: number }
>(async (data, adminUid) => {
  const date = str(data.date, "date", { pattern: DAY_PATTERN });
  if (parseDayKey(date) === null) throw new HttpsError("invalid-argument", "Invalid date.");
  if (!isGameId(data.gameId)) throw new HttpsError("invalid-argument", "Unknown gameId.");
  const rewardCoins = data.rewardCoins === undefined ? 50 : int(data.rewardCoins, "rewardCoins", { min: 0, max: 10_000 });
  const rules = data.rules && typeof data.rules === "object" && !Array.isArray(data.rules) ? data.rules : {};
  if (JSON.stringify(rules).length > 2000) throw new HttpsError("invalid-argument", "rules too large.");
  const doc = { ...dailyChallengeDoc(date, data.gameId), rules, rewardCoins, updatedBy: adminUid, updatedAt: FieldValue.serverTimestamp() };
  await db().collection("daily_challenges").doc(date).set(doc);
  await audit(adminUid, "upsertDaily", { date, gameId: data.gameId, rewardCoins });
  return { ok: true, seed: doc.seed };
});

interface RewardTier {
  rankFrom: number;
  rankTo: number;
  coins: number;
}

export const adminUpsertTournament = adminCallable<
  {
    id?: string;
    title: string;
    gameId: string;
    mode: string;
    startAtMs: number;
    endAtMs: number;
    entryRule?: string;
    rewards?: RewardTier[];
    status?: string;
  },
  { id: string; seed: number }
>(async (data, adminUid) => {
  const title = str(data.title, "title", { max: 80 });
  if (!isGameId(data.gameId)) throw new HttpsError("invalid-argument", "Unknown gameId.");
  if (!isMode(data.mode) || ["daily", "friend", "tournament"].includes(data.mode)) {
    throw new HttpsError("invalid-argument", "mode must be classic, time_attack_30, time_attack_60 or endless.");
  }
  const startAtMs = int(data.startAtMs, "startAtMs", { min: 0 });
  const endAtMs = int(data.endAtMs, "endAtMs", { min: startAtMs + 60_000 });
  const entryRule = optStr(data.entryRule, "entryRule", { pattern: /^(none|min_games:\d{1,3})$/ }) ?? "min_games:1";
  const rewards = (Array.isArray(data.rewards) ? data.rewards : []).slice(0, 20).map((r, i) => ({
    rankFrom: int(r?.rankFrom, `rewards[${i}].rankFrom`, { min: 1, max: 100_000 }),
    rankTo: int(r?.rankTo, `rewards[${i}].rankTo`, { min: 1, max: 100_000 }),
    coins: int(r?.coins, `rewards[${i}].coins`, { min: 0, max: 100_000 }),
  }));
  if (rewards.some((r) => r.rankTo < r.rankFrom)) throw new HttpsError("invalid-argument", "rankTo must be ≥ rankFrom.");
  const status = data.status ?? (Date.now() >= startAtMs ? "active" : "scheduled");
  if (!["scheduled", "active", "cancelled"].includes(status)) throw new HttpsError("invalid-argument", "Invalid status.");

  const id = optStr(data.id, "id", { pattern: ID_PATTERN }) ?? db().collection("tournaments").doc().id;
  const ref = db().collection("tournaments").doc(id);
  const existing = await ref.get();
  if (existing.exists && existing.get("status") === "completed") {
    throw new HttpsError("failed-precondition", "Completed tournaments cannot be edited.");
  }
  // The seed is fixed once players may have started.
  const seed = existing.exists ? Number(existing.get("seed")) : seedFor(data.gameId, "tournament", id);
  if (existing.exists && (existing.get("gameId") !== data.gameId) && Number(existing.get("entryCount") ?? 0) > 0) {
    throw new HttpsError("failed-precondition", "Game cannot change after entries exist.");
  }
  await ref.set(
    {
      id,
      title,
      gameId: data.gameId,
      mode: data.mode,
      seed,
      startAt: Timestamp.fromMillis(startAtMs),
      endAt: Timestamp.fromMillis(endAtMs),
      entryRule,
      rewards,
      status,
      updatedAt: FieldValue.serverTimestamp(),
      ...(existing.exists ? {} : { createdAt: FieldValue.serverTimestamp(), entryCount: 0 }),
    },
    { merge: true },
  );
  await audit(adminUid, "upsertTournament", { id, title, status });
  return { id, seed };
});

export const adminModerateUser = adminCallable<{ uid: string; action: "ban" | "unban"; reason?: string }, { ok: true; removedEntries: number }>(
  async (data, adminUid) => {
    const uid = str(data.uid, "uid", { pattern: ID_PATTERN });
    if (data.action !== "ban" && data.action !== "unban") throw new HttpsError("invalid-argument", "action must be ban or unban.");
    const reason = optStr(data.reason, "reason", { max: 300 }) ?? null;
    const ref = db().collection("users").doc(uid);
    if (!(await ref.get()).exists) throw new HttpsError("not-found", "User not found.");
    let removedEntries = 0;
    if (data.action === "ban") {
      await ref.set({ banned: true, bannedAt: FieldValue.serverTimestamp(), banReason: reason }, { merge: true });
      removedEntries = await removeAllEntriesOf(uid);
      await getAuth().revokeRefreshTokens(uid).catch(() => undefined);
    } else {
      await ref.set({ banned: false, bannedAt: null, banReason: null }, { merge: true });
    }
    await audit(adminUid, data.action, { uid, reason, removedEntries });
    return { ok: true, removedEntries };
  },
);

export const adminReviewScore = adminCallable<{ scoreId: string; decision: "approve" | "reject" }, { ok: true }>(async (data, adminUid) => {
  const scoreId = str(data.scoreId, "scoreId", { pattern: ID_PATTERN });
  if (data.decision !== "approve" && data.decision !== "reject") throw new HttpsError("invalid-argument", "decision must be approve or reject.");
  const ref = db().collection("scores").doc(scoreId);
  const snap = await ref.get();
  if (!snap.exists) throw new HttpsError("not-found", "Score not found.");
  const review = { reviewedBy: adminUid, reviewedAt: FieldValue.serverTimestamp(), flagged: false };
  if (data.decision === "approve") {
    await ref.update({ ...review, verified: true, reviewStatus: "approved" });
  } else {
    await ref.update({ ...review, verified: false, ranked: false, reviewStatus: "rejected" });
    await db().collection("game_sessions").doc(scoreId).set({ status: "rejected", rejectReason: "admin_review" }, { merge: true });
    await replaceRejectedEntry({
      scoreId,
      uid: String(snap.get("uid")),
      gameId: String(snap.get("gameId")),
      mode: String(snap.get("mode")),
      achievedAtMs: (snap.get("achievedAt") as Timestamp).toMillis(),
    });
  }
  await audit(adminUid, "reviewScore", { scoreId, decision: data.decision });
  return { ok: true };
});

export const adminGrantCoins = adminCallable<{ uid: string; amount: number; note?: string }, { ok: true; totalCoins: number }>(
  async (data, adminUid) => {
    const uid = str(data.uid, "uid", { pattern: ID_PATTERN });
    const amount = int(data.amount, "amount", { min: -100_000, max: 100_000 });
    if (amount === 0) throw new HttpsError("invalid-argument", "amount must not be 0.");
    const note = optStr(data.note, "note", { max: 200 }) ?? "";
    const userRef = db().collection("users").doc(uid);
    const totalCoins = await db().runTransaction(async (tx) => {
      const user = await tx.get(userRef);
      if (!user.exists) throw new HttpsError("not-found", "User not found.");
      const balance = Number(user.get("totalCoins") ?? 0);
      if (balance + amount < 0) throw new HttpsError("failed-precondition", "Balance cannot go below 0.");
      writeGrant(tx, { uid, amount, type: "admin_grant", referenceId: note ? `${adminUid}:${note}` : adminUid });
      return balance + amount;
    });
    await audit(adminUid, "grantCoins", { uid, amount, note });
    return { ok: true, totalCoins };
  },
);

export const adminSendNotification = adminCallable<
  { target: "topic" | "user"; topic?: string; uid?: string; title: string; message: string },
  { ok: true; messageId?: string; notificationId?: string; pushed?: boolean }
>(async (data, adminUid) => {
  const title = str(data.title, "title", { max: 80 });
  const message = str(data.message, "message", { max: 300 });
  if (data.target === "topic") {
    const topic = str(data.topic, "topic", { pattern: /^[A-Za-z0-9-_.~%]{1,100}$/ });
    const messageId = await sendToTopic(topic, title, message, { type: "admin" });
    await audit(adminUid, "notifyTopic", { topic, title });
    return { ok: true, messageId };
  }
  if (data.target === "user") {
    const uid = str(data.uid, "uid", { pattern: ID_PATTERN });
    const res = await notifyUser(uid, { title, message, type: "admin" });
    await audit(adminUid, "notifyUser", { uid, title });
    return { ok: true, ...res };
  }
  throw new HttpsError("invalid-argument", "target must be topic or user.");
});
