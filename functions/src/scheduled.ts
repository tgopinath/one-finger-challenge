/**
 * Scheduled jobs (ARCHITECTURE §4 "Scheduled").
 */
import { AggregateField, FieldValue, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions/v2";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { db } from "./common";
import { BOARD_RETENTION_DAYS, GAME_IDS, GAME_TITLES, REWARDS, SESSION_TTL_MS } from "./constants";
import { dailyChallengeDoc, ensureDailyChallenge } from "./daily";
import { gameForDay } from "./dailyRules";
import { notifyUser, sendToTopic } from "./notify";
import { addDays, boardId, DAY_IN_MS, dayKey, startOfUtcDay, weekKey } from "./periods";
import { assignTournamentRewards, minGamesFromRule, RewardTier } from "./tournamentRules";
import { grantOnce } from "./wallet";

/** 00:00 UTC: make sure today's (and tomorrow's) daily challenge exists. Admin overrides are kept. */
export const rotateDailyChallenge = onSchedule({ schedule: "0 0 * * *", timeZone: "UTC" }, async () => {
  const today = dayKey(Date.now());
  const dc = await ensureDailyChallenge(today);
  const tomorrow = addDays(today, 1);
  const ref = db().collection("daily_challenges").doc(tomorrow);
  if (!(await ref.get()).exists) await ref.set(dailyChallengeDoc(tomorrow, gameForDay(tomorrow)));
  logger.info("daily challenge", { today, gameId: dc.gameId });
});

/** Monday 00:05 UTC: crown last ISO week's classic winner of every game. */
export const weeklyChampion = onSchedule({ schedule: "5 0 * * 1", timeZone: "UTC" }, async () => {
  const lastWeek = weekKey(Date.now() - DAY_IN_MS);
  for (const gameId of GAME_IDS) {
    const id = boardId(gameId, "classic", "weekly", lastWeek);
    const boardRef = db().collection("leaderboards").doc(id);
    const top = await boardRef.collection("entries").orderBy("score", "desc").orderBy("achievedAt", "asc").limit(1).get();
    const winner = top.docs[0];
    if (!winner) continue;
    const uid = String(winner.get("uid"));
    const paid = await grantOnce({ uid, amount: REWARDS.weeklyChampionCoins, type: "weekly_champion", referenceId: id, id: `weekly_${id}` });
    await boardRef.set(
      { champion: { uid, username: winner.get("username"), score: winner.get("score") }, championAt: FieldValue.serverTimestamp() },
      { merge: true },
    );
    if (paid) {
      await notifyUser(uid, {
        title: "Weekly champion!",
        message: `You topped ${GAME_TITLES[gameId]} last week and won ${REWARDS.weeklyChampionCoins} coins.`,
        type: "weekly_champion",
        data: { boardId: id, gameId },
      });
    }
  }
});

async function countOf(q: FirebaseFirestore.Query): Promise<number> {
  return (await q.count().get()).data().count;
}

export async function computeAdminStats(nowMs: number) {
  const today = dayKey(nowMs);
  const dayStart = Timestamp.fromMillis(startOfUtcDay(nowMs));
  const users = db().collection("users");

  const cohort = (daysAgo: number) => {
    const from = Timestamp.fromMillis(startOfUtcDay(nowMs) - daysAgo * DAY_IN_MS);
    const to = Timestamp.fromMillis(startOfUtcDay(nowMs) - (daysAgo - 1) * DAY_IN_MS);
    return users.where("createdAt", ">=", from).where("createdAt", "<", to);
  };
  const retention = async (daysAgo: number) => {
    const size = await countOf(cohort(daysAgo));
    if (size === 0) return null;
    const kept = await countOf(cohort(daysAgo).where("lastPlayedDay", "==", today));
    return Math.round((kept / size) * 10000) / 10000;
  };

  const sessionsAgg = await db()
    .collection("game_sessions")
    .where("status", "==", "validated")
    .where("completedAt", ">=", dayStart)
    .aggregate({ count: AggregateField.count(), avg: AggregateField.average("durationMs") })
    .get();
  const revenueAgg = await db()
    .collection("purchases")
    .where("test", "==", false)
    .where("firstVerifiedAt", ">=", dayStart)
    .aggregate({ sum: AggregateField.sum("priceMicros") })
    .get();

  const [total, dau, mau, newUsers, premiumActive, adRewards, retentionD1, retentionD7] = await Promise.all([
    countOf(users),
    countOf(users.where("lastPlayedDay", "==", today)),
    countOf(users.where("lastPlayedDay", ">=", addDays(today, -29))),
    countOf(users.where("createdAt", ">=", dayStart)),
    countOf(users.where("premiumStatus", "in", ["active", "grace"])),
    countOf(db().collection("transactions").where("type", "==", "rewarded_ad").where("createdAt", ">=", dayStart)),
    retention(1),
    retention(7),
  ]);

  return {
    day: today,
    users: total,
    newUsers,
    dau,
    mau,
    gamesPlayed: sessionsAgg.data().count,
    avgSessionMs: Math.round(sessionsAgg.data().avg ?? 0),
    retentionD1,
    retentionD7,
    adRewards,
    premiumActive,
    revenueMicros: revenueAgg.data().sum ?? 0,
  };
}

/** Hourly (minute 55 so the last run of a UTC day lands close to midnight). */
export const aggregateAdminStats = onSchedule({ schedule: "55 * * * *", timeZone: "UTC" }, async () => {
  const stats = await computeAdminStats(Date.now());
  await db().collection("admin_stats").doc(stats.day).set({ ...stats, updatedAt: FieldValue.serverTimestamp() });
});

/** Daily: delete period boards that ended > 90 days ago; expire abandoned sessions. */
export const pruneOldBoards = onSchedule({ schedule: "30 0 * * *", timeZone: "UTC", timeoutSeconds: 540 }, async () => {
  const cutoff = Timestamp.fromMillis(Date.now() - BOARD_RETENTION_DAYS * DAY_IN_MS);
  const old = await db().collection("leaderboards").where("periodEndAt", "<", cutoff).limit(300).get();
  for (const board of old.docs) await db().recursiveDelete(board.ref);

  const staleBefore = Timestamp.fromMillis(Date.now() - SESSION_TTL_MS);
  const stale = await db().collection("game_sessions").where("status", "==", "started").where("startedAt", "<", staleBefore).limit(2000).get();
  const writer = db().bulkWriter();
  stale.docs.forEach((d) => void writer.update(d.ref, { status: "expired" }));
  await writer.close();
  logger.info("prune", { boards: old.size, sessions: stale.size });
});

/** 17:00 IST: reminder to the `daily` topic (users opt out by unsubscribing). */
export const dailyReminder = onSchedule({ schedule: "0 17 * * *", timeZone: "Asia/Kolkata" }, async () => {
  const dc = await ensureDailyChallenge(dayKey(Date.now()));
  await sendToTopic("daily", "Today's challenge is waiting", `Play ${GAME_TITLES[dc.gameId]} and climb the daily board. One finger, one chance!`, {
    gameId: dc.gameId,
    day: dc.day,
  });
});

/** Hourly: start/finish tournaments and expire old friend challenges. */
export const hourlyMaintenance = onSchedule({ schedule: "0 * * * *", timeZone: "UTC", timeoutSeconds: 300 }, async () => {
  const now = Timestamp.now();
  const tournaments = db().collection("tournaments");

  const starting = await tournaments.where("status", "==", "scheduled").where("startAt", "<=", now).get();
  for (const t of starting.docs) await t.ref.update({ status: "active" });

  const ending = await tournaments.where("status", "==", "active").where("endAt", "<=", now).get();
  for (const t of ending.docs) await finalizeTournament(t.id);

  const expired = await db().collection("challenges").where("status", "in", ["open", "accepted"]).where("expiresAt", "<", now).limit(1000).get();
  const writer = db().bulkWriter();
  expired.docs.forEach((d) => void writer.update(d.ref, { status: "expired" }));
  await writer.close();
});

export async function finalizeTournament(id: string): Promise<void> {
  const ref = db().collection("tournaments").doc(id);
  const t = await ref.get();
  if (!t.exists || t.get("status") === "completed") return;
  const tiers = (t.get("rewards") as RewardTier[] | undefined) ?? [];
  const maxRank = Math.max(10, ...tiers.map((r) => r.rankTo));
  const snap = await ref.collection("entries").orderBy("score", "desc").orderBy("achievedAt", "asc").limit(Math.min(maxRank * 3, 3000)).get();
  const results = assignTournamentRewards(
    snap.docs.map((d) => ({
      uid: String(d.get("uid")),
      score: Number(d.get("score")),
      gamesPlayed: Number(d.get("gamesPlayed") ?? 1),
      achievedAtMs: (d.get("achievedAt") as Timestamp).toMillis(),
    })),
    minGamesFromRule(t.get("entryRule")),
    tiers,
  );
  const names = new Map(snap.docs.map((d) => [String(d.get("uid")), String(d.get("username") ?? "Player")]));
  for (const r of results) {
    if (r.coins <= 0) continue;
    const paid = await grantOnce({ uid: r.uid, amount: r.coins, type: "tournament", referenceId: id, id: `tournament_${id}_${r.uid}` });
    if (paid) {
      await notifyUser(r.uid, {
        title: "Tournament results",
        message: `You finished #${r.rank} in ${t.get("title")} and won ${r.coins} coins.`,
        type: "tournament_result",
        data: { tournamentId: id },
      });
    }
  }
  await ref.update({
    status: "completed",
    completedAt: FieldValue.serverTimestamp(),
    results: results.slice(0, 10).map((r) => ({ ...r, username: names.get(r.uid) ?? "Player" })),
  });
}
