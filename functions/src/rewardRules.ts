/**
 * Pure reward rules: daily streak, daily reward amount, rewarded-ad cap and referral
 * eligibility. No Firebase imports.
 */
import { REWARDS } from "./constants";
import { daysBetween } from "./periods";

export type StreakOutcome =
  | { ok: false; reason: "already_claimed" | "no_validated_session" }
  | { ok: true; streakDays: number; coins: number; baseCoins: number; streakBonus: number };

/**
 * Streak = consecutive UTC days with a claimed daily reward. Claiming the day after the
 * last claim extends it; any gap restarts it at 1. Coins already earned are never
 * removed.
 */
export function computeDailyClaim(input: {
  todayKey: string;
  lastClaimDay: string | null | undefined;
  previousStreak: number | null | undefined;
  lastPlayedDay: string | null | undefined;
}): StreakOutcome {
  const { todayKey, lastClaimDay, lastPlayedDay } = input;
  const prev = Math.max(0, Math.floor(input.previousStreak ?? 0));
  if (lastClaimDay === todayKey) return { ok: false, reason: "already_claimed" };
  if (lastPlayedDay !== todayKey) return { ok: false, reason: "no_validated_session" };

  let streakDays = 1;
  if (lastClaimDay) {
    const gap = daysBetween(lastClaimDay, todayKey);
    streakDays = gap === 1 ? prev + 1 : 1;
  }
  const coins = dailyRewardCoins(streakDays);
  return { ok: true, streakDays, baseCoins: REWARDS.dailyBase, streakBonus: coins - REWARDS.dailyBase, coins };
}

/** coins = min(60, 20 + 5 × (streakDays − 1)), streakDays = streak after today's claim. */
export function dailyRewardCoins(streakDays: number): number {
  const days = Math.max(1, Math.floor(streakDays));
  return Math.min(REWARDS.dailyMax, REWARDS.dailyBase + REWARDS.dailyPerStreakDay * (days - 1));
}

/** Rewarded-ad counter for one UTC day. */
export function rewardedAdDecision(
  state: { day: string; count: number } | null,
  todayKey: string,
  max: number = REWARDS.rewardedAdDailyMax,
): { allowed: boolean; next: { day: string; count: number } } {
  const count = state && state.day === todayKey ? state.count : 0;
  if (count >= max) return { allowed: false, next: { day: todayKey, count } };
  return { allowed: true, next: { day: todayKey, count: count + 1 } };
}

export type ReferralRedeemReason =
  | "invalid_code"
  | "self_referral"
  | "already_referred"
  | "account_too_old"
  | "circular_referral"
  | "referrer_banned";

/** Can `newUser` attach the referral code of `referrer`? */
export function checkReferralRedeem(input: {
  newUid: string;
  newUserCreatedAtMs: number;
  newUserReferredBy: string | null | undefined;
  referrerUid: string | null | undefined;
  referrerReferredBy: string | null | undefined;
  referrerBanned: boolean;
  nowMs: number;
}): { ok: true } | { ok: false; reason: ReferralRedeemReason } {
  if (!input.referrerUid) return { ok: false, reason: "invalid_code" };
  if (input.referrerUid === input.newUid) return { ok: false, reason: "self_referral" };
  if (input.newUserReferredBy) return { ok: false, reason: "already_referred" };
  if (input.nowMs - input.newUserCreatedAtMs > REWARDS.referralMaxAccountAgeMs) {
    return { ok: false, reason: "account_too_old" };
  }
  if (input.referrerReferredBy === input.newUid) return { ok: false, reason: "circular_referral" };
  if (input.referrerBanned) return { ok: false, reason: "referrer_banned" };
  return { ok: true };
}

/** Should a pending referral pay out now? */
export function referralPayoutDecision(input: {
  status: string;
  validatedSessions: number;
  referrerRewardedThisMonth: number;
  newUserBanned: boolean;
}): "pay" | "wait" | "cap_reached" | "void" {
  if (input.status !== "pending") return "void";
  if (input.newUserBanned) return "void";
  if (input.validatedSessions < REWARDS.referralRequiredSessions) return "wait";
  if (input.referrerRewardedThisMonth >= REWARDS.referralMaxPerReferrerPerMonth) return "cap_reached";
  return "pay";
}

const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I

/** Referral code from random bytes (8 chars, unambiguous alphabet). */
export function referralCodeFromBytes(bytes: Uint8Array): string {
  let out = "";
  for (let i = 0; i < 8; i++) out += CODE_ALPHABET[bytes[i % bytes.length] % CODE_ALPHABET.length];
  return out;
}

export function normalizeReferralCode(code: unknown): string | null {
  if (typeof code !== "string") return null;
  const c = code.trim().toUpperCase();
  return /^[A-Z0-9]{8}$/.test(c) ? c : null;
}
