/**
 * Pure score validation (ARCHITECTURE §4 "Score caps"). No Firebase imports so it is
 * unit tested directly. Mirrored in app/.../domain/ScoreRules.kt.
 */
import {
  BOARD_MODES,
  DURATION_SLACK_MS,
  type GameId,
  type Mode,
  SESSION_TTL_MS,
} from "./constants";

interface LinearRule {
  kind: "linear";
  base: number;
  perSecond: number;
  /** Absolute cap. */
  absolute: number;
  /** When true the absolute cap only applies to the fixed-length modes. */
  absoluteFixedModesOnly?: boolean;
  minDurationMs: number;
}

interface RoundRule {
  kind: "rounds";
  pointsPerRound: number;
  minRoundMs: number;
  /** Cap in the fixed-length modes (classic/daily/friend/tournament). */
  fixedModeCap: number;
  minDurationMs: number;
}

export type GameRule = LinearRule | RoundRule;

/** Base allowance added to every linear cap: floor(50 + perSecond × durationMs / 1000). */
export const LINEAR_BASE = 50;

export const SCORE_RULES: Record<GameId, GameRule> = {
  tap_rush: { kind: "linear", base: LINEAR_BASE, perSecond: 60, absolute: 6000, absoluteFixedModesOnly: true, minDurationMs: 3000 },
  dont_touch_red: { kind: "linear", base: LINEAR_BASE, perSecond: 8, absolute: 100_000, minDurationMs: 1500 },
  perfect_drop: { kind: "linear", base: LINEAR_BASE, perSecond: 12, absolute: 100_000, minDurationMs: 1000 },
  prism_hop: { kind: "linear", base: LINEAR_BASE, perSecond: 4, absolute: 100_000, minDurationMs: 1000 },
  reaction_master: { kind: "rounds", pointsPerRound: 1000, minRoundMs: 1400, fixedModeCap: 5000, minDurationMs: 2500 },
  stack_master: { kind: "linear", base: LINEAR_BASE, perSecond: 14, absolute: 100_000, minDurationMs: 1000 },
  ball_escape: { kind: "linear", base: LINEAR_BASE, perSecond: 40, absolute: 1_000_000, minDurationMs: 1000 },
  number_blitz: { kind: "linear", base: LINEAR_BASE, perSecond: 90, absolute: 100_000, minDurationMs: 2000 },
  jump_or_die: { kind: "linear", base: LINEAR_BASE, perSecond: 30, absolute: 1_000_000, minDurationMs: 1000 },
  last_second: { kind: "rounds", pointsPerRound: 1000, minRoundMs: 2000, fixedModeCap: 3000, minDurationMs: 9000 },
  // Trending pack
  chai_pour: { kind: "linear", base: LINEAR_BASE, perSecond: 20, absolute: 100_000, minDurationMs: 1000 },
  hit_six: { kind: "linear", base: LINEAR_BASE, perSecond: 6, absolute: 100_000, minDurationMs: 1500 },
  rickshaw_rush: { kind: "linear", base: LINEAR_BASE, perSecond: 40, absolute: 1_000_000, minDurationMs: 1000 },
  phone_balance: { kind: "linear", base: LINEAR_BASE, perSecond: 15, absolute: 1_000_000, minDurationMs: 500 },
  reel_rush: { kind: "linear", base: LINEAR_BASE, perSecond: 80, absolute: 100_000, minDurationMs: 1500 },
  ladoo_catch: { kind: "linear", base: LINEAR_BASE, perSecond: 30, absolute: 100_000, minDurationMs: 1000 },
  signal_go: { kind: "linear", base: LINEAR_BASE, perSecond: 60, absolute: 100_000, minDurationMs: 1500 },
  rangoli_dots: { kind: "linear", base: LINEAR_BASE, perSecond: 20, absolute: 100_000, minDurationMs: 2000 },
};

/** Modes with a fixed length (Tap Rush 30 s, 5 reaction rounds, 3 last-second rounds). */
export const FIXED_LENGTH_MODES: ReadonlySet<Mode> = new Set<Mode>(["classic", "daily", "friend", "tournament"]);

/** Reaction rounds faster than this are below human reaction time. */
export const MIN_HUMAN_REACTION_MS = 100;

/** Scores above this fraction of the cap are accepted but flagged for review. */
export const FLAG_CAP_FRACTION = 0.9;
export const FLAG_FAST_REACTION_MS = 130;
export const FLAG_FAST_REACTION_AVG_MS = 170;
export const FLAG_LAST_SECOND_AVG_DIFF_MS = 8;

export function maxScore(gameId: GameId, mode: Mode, durationMs: number): number {
  const rule = SCORE_RULES[gameId];
  const fixed = FIXED_LENGTH_MODES.has(mode);
  if (rule.kind === "rounds") {
    const rounds = Math.max(1, Math.floor(durationMs / rule.minRoundMs));
    const cap = rule.pointsPerRound * rounds;
    return fixed ? Math.min(cap, rule.fixedModeCap) : cap;
  }
  const linear = Math.floor(rule.base + (rule.perSecond * Math.max(0, durationMs)) / 1000);
  if (rule.absoluteFixedModesOnly && !fixed) return linear;
  return Math.min(linear, rule.absolute);
}

export type SessionStatus = "started" | "validated" | "rejected" | "expired";

export interface SessionForValidation {
  gameId: GameId;
  mode: Mode;
  status: SessionStatus;
  startedAtMs: number;
}

export interface Submission {
  score: number;
  durationMs: number;
  stats: Record<string, unknown>;
  continued: boolean;
}

export type RejectReason =
  | "duplicate"
  | "expired"
  | "invalid_score"
  | "invalid_duration"
  | "too_short"
  | "duration_mismatch"
  | "score_cap"
  | "impossible_reaction";

export interface ValidationResult {
  accepted: boolean;
  rejectReason?: RejectReason;
  validatedScore: number;
  /** Goes to the public leaderboards (board mode and not continued). */
  ranked: boolean;
  /** Counts for a tournament board. */
  tournamentEligible: boolean;
  flagged: boolean;
  flagReasons: string[];
  maxScore: number;
}

function num(stats: Record<string, unknown>, key: string): number | undefined {
  const v = stats[key];
  return typeof v === "number" && Number.isFinite(v) ? v : undefined;
}

function reject(reason: RejectReason, cap = 0): ValidationResult {
  return {
    accepted: false,
    rejectReason: reason,
    validatedScore: 0,
    ranked: false,
    tournamentEligible: false,
    flagged: false,
    flagReasons: [],
    maxScore: cap,
  };
}

export function validateSubmission(
  session: SessionForValidation,
  sub: Submission,
  nowMs: number,
): ValidationResult {
  if (session.status === "validated" || session.status === "rejected") return reject("duplicate");
  if (session.status === "expired" || nowMs - session.startedAtMs > SESSION_TTL_MS) return reject("expired");

  if (!Number.isInteger(sub.score) || sub.score < 0) return reject("invalid_score");
  if (!Number.isInteger(sub.durationMs) || sub.durationMs <= 0) return reject("invalid_duration");

  const rule = SCORE_RULES[session.gameId];
  if (sub.durationMs < rule.minDurationMs) return reject("too_short");

  const elapsed = nowMs - session.startedAtMs;
  if (sub.durationMs > elapsed + DURATION_SLACK_MS) return reject("duration_mismatch");

  const cap = maxScore(session.gameId, session.mode, sub.durationMs);
  if (sub.score > cap) return reject("score_cap", cap);

  const flagReasons: string[] = [];

  if (session.gameId === "reaction_master") {
    const rounds = num(sub.stats, "rounds") ?? 0;
    const bestMs = num(sub.stats, "bestMs");
    const avgMs = num(sub.stats, "avgMs");
    if (rounds > 0 && bestMs !== undefined && bestMs < MIN_HUMAN_REACTION_MS) {
      return reject("impossible_reaction", cap);
    }
    if (rounds > 0 && bestMs !== undefined && bestMs < FLAG_FAST_REACTION_MS) flagReasons.push("fast_reaction");
    if (rounds >= 3 && avgMs !== undefined && avgMs < FLAG_FAST_REACTION_AVG_MS) flagReasons.push("fast_reaction_avg");
  }

  if (session.gameId === "last_second") {
    const rounds = num(sub.stats, "rounds") ?? 0;
    const avgDiffMs = num(sub.stats, "avgDiffMs");
    if (rounds >= 3 && avgDiffMs !== undefined && avgDiffMs < FLAG_LAST_SECOND_AVG_DIFF_MS) {
      flagReasons.push("too_precise");
    }
  }

  if (sub.score > cap * FLAG_CAP_FRACTION) flagReasons.push("near_cap");

  return {
    accepted: true,
    validatedScore: sub.score,
    ranked: BOARD_MODES.has(session.mode) && !sub.continued,
    tournamentEligible: session.mode === "tournament" && !sub.continued,
    flagged: flagReasons.length > 0,
    flagReasons,
    maxScore: cap,
  };
}
