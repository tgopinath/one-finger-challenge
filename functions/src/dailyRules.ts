/**
 * Pure daily-challenge rules: deterministic game rotation and default challenge doc.
 */
import { DAILY_GAME_IDS, DAILY_ROTATION_EPOCH, type GameId, REWARDS } from "./constants";
import { DAY_IN_MS, daysBetween, parseDayKey } from "./periods";
import { seedFor } from "./seeds";

/** index = days since 2026-01-01 mod 10, over the original ten games in ARCHITECTURE table order. */
export function gameForDay(day: string): GameId {
  const n = daysBetween(DAILY_ROTATION_EPOCH, day);
  const len = DAILY_GAME_IDS.length;
  const idx = ((n % len) + len) % len;
  return DAILY_GAME_IDS[idx];
}

export interface DailyChallengeData {
  challengeId: string;
  gameId: GameId;
  mode: "daily";
  challengeDate: string;
  rules: Record<string, unknown>;
  seed: number;
  startAtMs: number;
  endAtMs: number;
  rewardCoins: number;
}

export function defaultDailyChallenge(day: string, gameId: GameId = gameForDay(day)): DailyChallengeData {
  const start = parseDayKey(day);
  if (start === null) throw new Error(`bad day ${day}`);
  return {
    challengeId: day,
    gameId,
    mode: "daily",
    challengeDate: day,
    rules: {},
    seed: seedFor(gameId, "daily", day),
    startAtMs: start,
    endAtMs: start + DAY_IN_MS,
    rewardCoins: REWARDS.dailyChallengeDefaultCoins,
  };
}
