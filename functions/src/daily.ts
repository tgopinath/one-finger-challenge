/**
 * Daily challenge docs (`daily_challenges/{yyyy-MM-dd}`).
 */
import { Timestamp } from "firebase-admin/firestore";
import { db } from "./common";
import { isGameId, type GameId } from "./constants";
import { defaultDailyChallenge } from "./dailyRules";

export interface DailyChallenge {
  day: string;
  gameId: GameId;
  seed: number;
  rewardCoins: number;
  rules: Record<string, unknown>;
}

function toDoc(day: string, gameId?: GameId) {
  const d = defaultDailyChallenge(day, gameId);
  return {
    challengeId: d.challengeId,
    gameId: d.gameId,
    mode: d.mode,
    challengeDate: d.challengeDate,
    rules: d.rules,
    seed: d.seed,
    startAt: Timestamp.fromMillis(d.startAtMs),
    endAt: Timestamp.fromMillis(d.endAtMs),
    rewardCoins: d.rewardCoins,
  };
}

/** Reads the challenge for `day`, creating the deterministic default if none exists. */
export async function ensureDailyChallenge(day: string): Promise<DailyChallenge> {
  const ref = db().collection("daily_challenges").doc(day);
  const data = await db().runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (snap.exists) return snap.data()!;
    const doc = toDoc(day);
    tx.create(ref, doc);
    return doc;
  });
  const gameId = isGameId(data.gameId) ? data.gameId : defaultDailyChallenge(day).gameId;
  return {
    day,
    gameId,
    seed: Number(data.seed),
    rewardCoins: Number(data.rewardCoins ?? 0),
    rules: (data.rules as Record<string, unknown>) ?? {},
  };
}

export { toDoc as dailyChallengeDoc };
