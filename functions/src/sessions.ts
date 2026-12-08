/**
 * startSession / submitScore (ARCHITECTURE §4).
 */
import { randomBytes } from "node:crypto";
import { DocumentSnapshot, FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { bool, db, ID_PATTERN, int, optStr, str, userCallable } from "./common";
import { BOARD_MODES, isGameId, isMode, type GameId, type Mode, REWARDS, SESSION_RATE_LIMIT } from "./constants";
import { rankAchievements, unlockAchievements } from "./achievements";
import { ensureDailyChallenge } from "./daily";
import { boardTargets, emptyRanks, EntryData, isBetter, ranksFor, rankIn, Ranks, writeBoardEntry } from "./leaderboards";
import { allPeriodKeys, dayKey } from "./periods";
import { consumeRateLimit } from "./rateLimit";
import { maybePayReferral } from "./rewards";
import { RejectReason, SessionStatus, validateSubmission } from "./scoreRules";
import { seedFor } from "./seeds";
import { txnRef, writeGrant } from "./wallet";

export interface StartSessionRequest {
  gameId: string;
  mode: string;
  challengeId?: string;
  tournamentId?: string;
}

export interface StartSessionResponse {
  sessionId: string;
  seed: number;
  serverStartMs: number;
}

export const startSession = userCallable<StartSessionRequest, StartSessionResponse>(async (data, uid) => {
  const { gameId, mode } = data;
  if (!isGameId(gameId)) throw new HttpsError("invalid-argument", "Unknown gameId.");
  if (!isMode(mode)) throw new HttpsError("invalid-argument", "Unknown mode.");
  const challengeId = optStr(data.challengeId, "challengeId", { pattern: ID_PATTERN });
  const tournamentId = optStr(data.tournamentId, "tournamentId", { pattern: ID_PATTERN });
  const nowMs = Date.now();

  const [userSnap, gameSnap] = await Promise.all([
    db().collection("users").doc(uid).get(),
    db().collection("games").doc(gameId).get(),
  ]);
  if (userSnap.get("banned") === true) throw new HttpsError("permission-denied", "Account suspended.", { reason: "banned" });
  // A game without a doc is treated as active so a fresh project works before seeding.
  if (gameSnap.exists && gameSnap.get("isActive") === false) {
    throw new HttpsError("failed-precondition", "This game is disabled.", { reason: "game_inactive" });
  }

  await consumeRateLimit(uid, SESSION_RATE_LIMIT.limit, SESSION_RATE_LIMIT.windowMs, nowMs);

  let seed: number;
  const extra: Record<string, unknown> = {};
  switch (mode) {
    case "daily": {
      const day = dayKey(nowMs);
      const dc = await ensureDailyChallenge(day);
      if (dc.gameId !== gameId) {
        throw new HttpsError("failed-precondition", "Not today's daily game.", { reason: "not_todays_game", gameId: dc.gameId });
      }
      seed = dc.seed;
      extra.dailyKey = day;
      break;
    }
    case "friend": {
      if (!challengeId) {
        // Practice run in friend mode (e.g. before creating a challenge): random seed.
        seed = seedFor(gameId, mode, randomBytes(8).toString("hex"));
        break;
      }
      const ch = await db().collection("challenges").doc(challengeId).get();
      if (!ch.exists) throw new HttpsError("not-found", "Challenge not found.");
      if (ch.get("creatorUid") === uid) throw new HttpsError("failed-precondition", "You cannot play your own challenge.", { reason: "own_challenge" });
      const opp = ch.get("opponentUid");
      if (opp && opp !== uid) throw new HttpsError("failed-precondition", "Challenge taken by another player.", { reason: "challenge_taken" });
      if (!["open", "accepted"].includes(ch.get("status")) || (ch.get("expiresAt") as Timestamp).toMillis() <= nowMs) {
        throw new HttpsError("failed-precondition", "Challenge is closed.", { reason: "challenge_closed" });
      }
      if (ch.get("gameId") !== gameId) throw new HttpsError("invalid-argument", "gameId does not match the challenge.");
      seed = Number(ch.get("seed"));
      extra.challengeId = challengeId;
      break;
    }
    case "tournament": {
      if (!tournamentId) throw new HttpsError("invalid-argument", "tournamentId is required for tournament mode.");
      const t = await db().collection("tournaments").doc(tournamentId).get();
      if (!t.exists) throw new HttpsError("not-found", "Tournament not found.");
      const startMs = (t.get("startAt") as Timestamp).toMillis();
      const endMs = (t.get("endAt") as Timestamp).toMillis();
      const status = t.get("status");
      if (status === "cancelled" || status === "completed" || nowMs < startMs || nowMs >= endMs) {
        throw new HttpsError("failed-precondition", "Tournament is not running.", { reason: "tournament_closed" });
      }
      if (t.get("gameId") !== gameId) throw new HttpsError("invalid-argument", "gameId does not match the tournament.");
      seed = Number(t.get("seed"));
      extra.tournamentId = tournamentId;
      extra.tournamentMode = t.get("mode") ?? "classic";
      break;
    }
    default:
      seed = seedFor(gameId, mode, randomBytes(8).toString("hex"));
  }

  const ref = db().collection("game_sessions").doc();
  await ref.set({
    sessionId: ref.id,
    uid,
    gameId,
    mode,
    seed,
    ...extra,
    startedAt: Timestamp.fromMillis(nowMs),
    status: "started" satisfies SessionStatus,
  });
  return { sessionId: ref.id, seed, serverStartMs: nowMs };
});

export interface SubmitScoreRequest {
  sessionId: string;
  score: number;
  durationMs: number;
  stats?: Record<string, unknown>;
  continued?: boolean;
}

export interface SubmitScoreResponse {
  accepted: boolean;
  validatedScore: number;
  personalBest: boolean;
  ranks: Ranks;
  coinsAwarded: number;
  rejectReason?: RejectReason;
  flagged?: boolean;
  tournamentRank?: number | null;
  /** Achievement ids unlocked server-side by this submit (TOP_100 / TOP_10). */
  newAchievements?: string[];
}

/** Keeps only small scalar stats (max 32 keys) so the doc size stays bounded. */
function cleanStats(v: unknown): Record<string, number | string | boolean> {
  const out: Record<string, number | string | boolean> = {};
  if (!v || typeof v !== "object" || Array.isArray(v)) return out;
  for (const [k, val] of Object.entries(v).slice(0, 32)) {
    if (!/^[A-Za-z0-9_]{1,40}$/.test(k)) continue;
    if (typeof val === "number" && Number.isFinite(val)) out[k] = val;
    else if (typeof val === "boolean") out[k] = val;
    else if (typeof val === "string" && val.length <= 100) out[k] = val;
  }
  return out;
}

function rejected(reason: RejectReason): SubmitScoreResponse {
  return { accepted: false, validatedScore: 0, personalBest: false, ranks: emptyRanks(), coinsAwarded: 0, rejectReason: reason };
}

export const submitScore = userCallable<SubmitScoreRequest, SubmitScoreResponse>(async (data, uid) => {
  const sessionId = str(data.sessionId, "sessionId", { pattern: ID_PATTERN });
  const score = int(data.score, "score", { min: -1_000_000, max: 100_000_000 });
  const durationMs = int(data.durationMs, "durationMs", { min: 0, max: 24 * 3600 * 1000 });
  const continued = data.continued === undefined ? false : bool(data.continued, "continued");
  const stats = cleanStats(data.stats);

  const sessionRef = db().collection("game_sessions").doc(sessionId);
  const userRef = db().collection("users").doc(uid);

  const outcome = await db().runTransaction(async (tx) => {
    const nowMs = Date.now();
    // ---- reads ----
    const session = await tx.get(sessionRef);
    if (!session.exists) throw new HttpsError("not-found", "Session not found.");
    if (session.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your session.");

    const gameId = session.get("gameId") as GameId;
    const mode = session.get("mode") as Mode;
    const startedAtMs = (session.get("startedAt") as Timestamp).toMillis();
    const result = validateSubmission(
      { gameId, mode, status: session.get("status") as SessionStatus, startedAtMs },
      { score, durationMs, stats, continued },
      nowMs,
    );

    if (!result.accepted) {
      if (result.rejectReason !== "duplicate") {
        tx.update(sessionRef, {
          status: result.rejectReason === "expired" ? "expired" : "rejected",
          rejectReason: result.rejectReason,
          submittedScore: score,
          durationMs,
          completedAt: Timestamp.fromMillis(nowMs),
        });
      }
      return { kind: "rejected" as const, reason: result.rejectReason! };
    }

    const user = await tx.get(userRef);
    // Daily runs count on the day they were started (the board of the shared seed).
    const atMs = mode === "daily" ? startedAtMs : nowMs;
    const tournamentId = session.get("tournamentId") as string | undefined;
    const pbMode: string = BOARD_MODES.has(mode) ? mode : mode === "tournament" ? String(session.get("tournamentMode") ?? "classic") : "classic";

    const targets = result.ranked ? boardTargets(gameId, mode, uid, atMs) : [];
    const targetSnaps: DocumentSnapshot[] = [];
    for (const t of targets) targetSnaps.push(await tx.get(t.entryRef));
    const pbRef = boardTargets(gameId, pbMode, uid, atMs).find((t) => t.period === "alltime")!.entryRef;
    const pbSnap = result.ranked && pbMode === mode ? targetSnaps[targetSnaps.length - 1] : await tx.get(pbRef);

    let dailyRewardRef = null;
    let dailyRewardSnap: DocumentSnapshot | null = null;
    let dailyChallengeSnap: DocumentSnapshot | null = null;
    const dailyKey = (session.get("dailyKey") as string | undefined) ?? dayKey(startedAtMs);
    if (mode === "daily" && !continued) {
      dailyRewardRef = txnRef(`daily_challenge_${uid}_${dailyKey}`);
      dailyRewardSnap = await tx.get(dailyRewardRef);
      dailyChallengeSnap = await tx.get(db().collection("daily_challenges").doc(dailyKey));
    }

    const challengeId = session.get("challengeId") as string | undefined;
    const challengeRef = mode === "friend" && challengeId ? db().collection("challenges").doc(challengeId) : null;
    const challengeSnap = challengeRef ? await tx.get(challengeRef) : null;

    const tEntryRef = result.tournamentEligible && tournamentId
      ? db().collection("tournaments").doc(tournamentId).collection("entries").doc(uid)
      : null;
    const tEntrySnap = tEntryRef ? await tx.get(tEntryRef) : null;

    // ---- writes ----
    const achievedAt = Timestamp.fromMillis(nowMs);
    const keys = allPeriodKeys(atMs);
    tx.update(sessionRef, {
      status: "validated",
      submittedScore: score,
      validatedScore: result.validatedScore,
      durationMs,
      continued,
      flagged: result.flagged,
      completedAt: achievedAt,
    });

    const countryCode = typeof user.get("countryCode") === "string" ? String(user.get("countryCode")) : "";
    tx.set(db().collection("scores").doc(sessionId), {
      scoreId: sessionId,
      uid,
      gameId,
      mode,
      score: result.validatedScore,
      durationMs,
      achievedAt,
      verified: !result.flagged,
      ranked: result.ranked,
      continued,
      leaderboardPeriod: keys.daily,
      periodKeys: { daily: keys.daily, weekly: keys.weekly, monthly: keys.monthly },
      flagged: result.flagged,
      flagReasons: result.flagReasons,
      maxScore: result.maxScore,
      stats,
      countryCode,
      ...(tournamentId ? { tournamentId } : {}),
      ...(challengeId ? { challengeId } : {}),
    });

    const entry: EntryData = {
      uid,
      username: String(user.get("username") ?? "Player"),
      avatarId: Number.isInteger(user.get("avatarId")) ? Number(user.get("avatarId")) : 0,
      countryCode,
      score: result.validatedScore,
      achievedAt,
      scoreId: sessionId,
    };
    targets.forEach((t, i) => writeBoardEntry(tx, t, targetSnaps[i], entry, { gameId, mode }));
    const personalBest = isBetter(pbSnap, result.validatedScore) && result.validatedScore > 0;

    tx.set(
      userRef,
      {
        totalGamesPlayed: FieldValue.increment(1),
        totalPlayTimeMs: FieldValue.increment(durationMs),
        lastPlayedDay: dayKey(nowMs),
        lastActiveAt: achievedAt,
      },
      { merge: true },
    );

    let coinsAwarded = 0;
    if (dailyRewardRef && dailyRewardSnap && !dailyRewardSnap.exists) {
      coinsAwarded = Number(dailyChallengeSnap?.get("rewardCoins") ?? REWARDS.dailyChallengeDefaultCoins);
      if (coinsAwarded > 0) {
        writeGrant(tx, { uid, amount: coinsAwarded, type: "daily_challenge", referenceId: dailyKey, ref: dailyRewardRef });
      }
    }

    if (challengeRef && challengeSnap?.exists && !continued) {
      const opp = challengeSnap.get("opponentUid");
      const open = ["open", "accepted"].includes(challengeSnap.get("status"));
      const notExpired = (challengeSnap.get("expiresAt") as Timestamp).toMillis() > nowMs;
      if (open && notExpired && challengeSnap.get("creatorUid") !== uid && (!opp || opp === uid)) {
        tx.update(challengeRef, {
          opponentUid: uid,
          opponentName: entry.username,
          opponentScore: result.validatedScore,
          status: "completed",
          completedAt: achievedAt,
        });
      }
    }

    if (tEntryRef && tEntrySnap) {
      if (!tEntrySnap.exists) {
        tx.set(tEntryRef, { ...entry, gamesPlayed: 1 });
        tx.set(db().collection("tournaments").doc(tournamentId!), { entryCount: FieldValue.increment(1) }, { merge: true });
      } else {
        const better = isBetter(tEntrySnap, result.validatedScore);
        tx.update(tEntryRef, {
          gamesPlayed: FieldValue.increment(1),
          ...(better ? { score: entry.score, achievedAt, scoreId: sessionId } : {}),
        });
      }
    }

    return {
      kind: "accepted" as const,
      validatedScore: result.validatedScore,
      flagged: result.flagged,
      personalBest,
      coinsAwarded,
      targets,
      tEntryRef,
      referredBy: user.get("referredBy") as string | undefined,
      referralRewarded: user.get("referralRewarded") === true,
    };
  });

  if (outcome.kind === "rejected") return rejected(outcome.reason);

  const ranks = outcome.targets.length ? await ranksFor(outcome.targets) : emptyRanks();
  let tournamentRank: number | null = null;
  if (outcome.tEntryRef) {
    const e = await outcome.tEntryRef.get();
    tournamentRank = await rankIn(outcome.tEntryRef.parent.parent!, Number(e.get("score")));
  }
  if (outcome.referredBy && !outcome.referralRewarded) await maybePayReferral(uid);
  const newAchievements = await unlockAchievements(uid, rankAchievements(ranks.alltime), { sessionId, alltimeRank: ranks.alltime });

  return {
    accepted: true,
    validatedScore: outcome.validatedScore,
    personalBest: outcome.personalBest,
    ranks,
    coinsAwarded: outcome.coinsAwarded,
    flagged: outcome.flagged,
    newAchievements,
    ...(outcome.tEntryRef ? { tournamentRank } : {}),
  };
});
