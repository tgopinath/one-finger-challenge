/**
 * Pure daily-challenge rules: deterministic game rotation and default challenge doc.
 */
import { DAILY_ROTATION_EPOCH, GAME_IDS, type GameId, REWARDS } from "./constants";
import { DAY_IN_MS, daysBetween, parseDayKey } from "./periods";
import { seedFor } from "./seeds";

/** index = days since 2026-01-01 mod 10, over the ARCHITECTURE game table order. */
export function gameForDay(day: string): GameId {
  const n = daysBetween(DAILY_ROTATION_EPOCH, day);
  const idx = ((n % GAME_IDS.length) + GAME_IDS.length) % GAME_IDS.length;
  return GAME_IDS[idx];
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
