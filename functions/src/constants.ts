/**
 * Shared constants. Game ids, modes and order are part of the contract in
 * docs/ARCHITECTURE.md and must match the Android app.
 */

/** Every game id, in the order of the ARCHITECTURE.md tables. */
export const GAME_IDS = [
  "tap_rush",
  "dont_touch_red",
  "perfect_drop",
  "prism_hop",
  "reaction_master",
  "stack_master",
  "ball_escape",
  "number_blitz",
  "jump_or_die",
  "last_second",
  // Trending pack (not in the daily rotation)
  "chai_pour",
  "hit_six",
  "rickshaw_rush",
  "phone_balance",
  "reel_rush",
  "ladoo_catch",
  "signal_go",
  "rangoli_dots",
] as const;

export type GameId = (typeof GAME_IDS)[number];

/** The original 10 games used by the daily rotation; packs added later never shift it. */
export const DAILY_GAME_IDS: readonly GameId[] = GAME_IDS.slice(0, 10);

export const GAME_TITLES: Record<GameId, string> = {
  tap_rush: "Tap Rush",
  dont_touch_red: "Don't Touch Red",
  perfect_drop: "Perfect Drop",
  prism_hop: "Prism Hop",
  reaction_master: "Reaction Master",
  stack_master: "Stack Master",
  ball_escape: "Ball Escape",
  number_blitz: "Number Blitz",
  jump_or_die: "Jump or Die",
  last_second: "Last Second",
  chai_pour: "Chai Pour",
  hit_six: "Sixer Time",
  rickshaw_rush: "Rickshaw Rush",
  phone_balance: "Don't Drop the Phone",
  reel_rush: "Reel Rush",
  ladoo_catch: "Ladoo Catch",
  signal_go: "Signal Go",
  rangoli_dots: "Rangoli Dots",
};

export const MODES = [
  "classic",
  "time_attack_30",
  "time_attack_60",
  "endless",
  "daily",
  "friend",
  "tournament",
] as const;

export type Mode = (typeof MODES)[number];

/** Modes that write to the public `leaderboards` boards. */
export const BOARD_MODES: ReadonlySet<Mode> = new Set<Mode>([
  "classic",
  "time_attack_30",
  "time_attack_60",
  "endless",
  "daily",
]);

export const PERIODS = ["daily", "weekly", "monthly", "alltime"] as const;
export type Period = (typeof PERIODS)[number];

export function isGameId(v: unknown): v is GameId {
  return typeof v === "string" && (GAME_IDS as readonly string[]).includes(v);
}

export function isMode(v: unknown): v is Mode {
  return typeof v === "string" && (MODES as readonly string[]).includes(v);
}

export const REGION = "asia-south1";

/** Sessions older than this can no longer be submitted. */
export const SESSION_TTL_MS = 30 * 60 * 1000;
/** Allowed clock slack between client-reported duration and server elapsed time. */
export const DURATION_SLACK_MS = 3000;

export const SESSION_RATE_LIMIT = { limit: 30, windowMs: 10 * 60 * 1000 };

export const REWARDS = {
  /** Daily reward: min(dailyMax, base + perStreakDay × (streakDays − 1)). */
  dailyBase: 20,
  dailyPerStreakDay: 5,
  dailyMax: 60,
  referralCoins: 100,
  referralRequiredSessions: 3,
  referralMaxPerReferrerPerMonth: 20,
  referralMaxAccountAgeMs: 7 * 24 * 60 * 60 * 1000,
  dailyChallengeDefaultCoins: 50,
  weeklyChampionCoins: 200,
} as const;

export const CHALLENGE = {
  maxOpenPerUser: 20,
  ttlMs: 7 * 24 * 60 * 60 * 1000,
} as const;

export const PUSH_MAX_PER_USER_PER_DAY = 3;

export const BOARD_PAGE_SIZE = 50;
export const BOARD_RETENTION_DAYS = 90;

/** Start day for the deterministic daily-game rotation. */
export const DAILY_ROTATION_EPOCH = "2026-01-01";

/** Achievement ids shared with the app. TOP_100 / TOP_10 are awarded by submitScore. */
export const ACHIEVEMENT_IDS = [
  "FIRST_GAME",
  "TEN_GAMES",
  "HUNDRED_GAMES",
  "PERFECT_10",
  "SPEED_DEMON",
  "TOP_100",
  "TOP_10",
  "DAILY_CHAMPION",
  "WINNING_STREAK",
] as const;
export type AchievementId = (typeof ACHIEVEMENT_IDS)[number];
