import { test } from "node:test";
import assert from "node:assert/strict";
import {
  checkReferralRedeem,
  computeDailyClaim,
  dailyRewardCoins,
  normalizeReferralCode,
  referralCodeFromBytes,
  referralPayoutDecision,
  rewardedAdDecision,
} from "../src/rewardRules";
import { gameForDay } from "../src/dailyRules";
import { rankAchievements } from "../src/achievements";
import { assignTournamentRewards, minGamesFromRule } from "../src/tournamentRules";
import { rateLimitDecision } from "../src/rateLimit";
import { pushCapDecision } from "../src/notify";

const claim = (lastClaimDay: string | null, previousStreak: number, todayKey = "2026-12-08", lastPlayedDay = todayKey) =>
  computeDailyClaim({ todayKey, lastClaimDay, previousStreak, lastPlayedDay });

test("daily reward coins: min(60, 20 + 5 × (streak − 1))", () => {
  assert.equal(dailyRewardCoins(1), 20);
  assert.equal(dailyRewardCoins(2), 25);
  assert.equal(dailyRewardCoins(9), 60);
  assert.equal(dailyRewardCoins(30), 60);
});

test("streak: first claim starts at 1", () => {
  assert.deepEqual(claim(null, 0), { ok: true, streakDays: 1, baseCoins: 20, streakBonus: 0, coins: 20 });
});

test("streak: consecutive day extends", () => {
  const r = claim("2026-12-07", 4);
  assert.ok(r.ok && r.streakDays === 5 && r.coins === 40);
});

test("streak: consecutive across a year boundary", () => {
  const r = claim("2026-12-31", 2, "2027-01-01");
  assert.ok(r.ok && r.streakDays === 3);
});

test("streak: missed day restarts at 1 (coins never taken)", () => {
  const r = claim("2026-12-05", 10);
  assert.ok(r.ok && r.streakDays === 1 && r.coins === 20);
});

test("streak: once per day and needs a validated session today", () => {
  assert.deepEqual(claim("2026-12-08", 3), { ok: false, reason: "already_claimed" });
  assert.deepEqual(claim("2026-12-07", 3, "2026-12-08", "2026-12-07"), { ok: false, reason: "no_validated_session" });
});

test("rewarded ads: 10 per UTC day", () => {
  let state: { day: string; count: number } | null = null;
  for (let i = 0; i < 10; i++) {
    const d = rewardedAdDecision(state, "2026-12-08");
    assert.equal(d.allowed, true);
    state = d.next;
  }
  assert.equal(rewardedAdDecision(state, "2026-12-08").allowed, false);
  assert.deepEqual(rewardedAdDecision(state, "2026-12-09"), { allowed: true, next: { day: "2026-12-09", count: 1 } });
});

const NOW = Date.parse("2026-12-08T10:00:00Z");
const redeem = (over: Partial<Parameters<typeof checkReferralRedeem>[0]> = {}) =>
  checkReferralRedeem({
    newUid: "new",
    newUserCreatedAtMs: NOW - 2 * 86_400_000,
    newUserReferredBy: null,
    referrerUid: "ref",
    referrerReferredBy: null,
    referrerBanned: false,
    nowMs: NOW,
    ...over,
  });

test("referral redeem eligibility", () => {
  assert.deepEqual(redeem(), { ok: true });
  assert.deepEqual(redeem({ referrerUid: null }), { ok: false, reason: "invalid_code" });
  assert.deepEqual(redeem({ referrerUid: "new" }), { ok: false, reason: "self_referral" });
  assert.deepEqual(redeem({ newUserReferredBy: "other" }), { ok: false, reason: "already_referred" });
  assert.deepEqual(redeem({ newUserCreatedAtMs: NOW - 7 * 86_400_000 - 1 }), { ok: false, reason: "account_too_old" });
  assert.deepEqual(redeem({ referrerReferredBy: "new" }), { ok: false, reason: "circular_referral" });
  assert.deepEqual(redeem({ referrerBanned: true }), { ok: false, reason: "referrer_banned" });
});

test("referral payout after 3 validated sessions, max 20 per referrer per month", () => {
  const base = { status: "pending", validatedSessions: 3, referrerRewardedThisMonth: 0, newUserBanned: false };
  assert.equal(referralPayoutDecision(base), "pay");
  assert.equal(referralPayoutDecision({ ...base, validatedSessions: 2 }), "wait");
  assert.equal(referralPayoutDecision({ ...base, referrerRewardedThisMonth: 19 }), "pay");
  assert.equal(referralPayoutDecision({ ...base, referrerRewardedThisMonth: 20 }), "cap_reached");
  assert.equal(referralPayoutDecision({ ...base, status: "rewarded" }), "void");
  assert.equal(referralPayoutDecision({ ...base, newUserBanned: true }), "void");
});

test("referral codes", () => {
  const code = referralCodeFromBytes(new Uint8Array([0, 1, 2, 3, 4, 5, 6, 255]));
  assert.match(code, /^[A-Z2-9]{8}$/);
  assert.equal(normalizeReferralCode(` ${code.toLowerCase()} `), code);
  assert.equal(normalizeReferralCode("abc"), null);
});

test("daily game rotation follows the table order from 2026-01-01", () => {
  assert.equal(gameForDay("2026-01-01"), "tap_rush");
  assert.equal(gameForDay("2026-01-10"), "last_second");
  assert.equal(gameForDay("2026-01-11"), "tap_rush");
  assert.equal(gameForDay("2026-12-08"), "dont_touch_red"); // 341 % 10 = 1
  assert.equal(gameForDay("2025-12-31"), "last_second"); // negative days wrap
});

test("rank achievements", () => {
  assert.deepEqual(rankAchievements(null), []);
  assert.deepEqual(rankAchievements(101), []);
  assert.deepEqual(rankAchievements(100), ["TOP_100"]);
  assert.deepEqual(rankAchievements(10), ["TOP_100", "TOP_10"]);
});

test("tournament rewards skip ineligible entries", () => {
  assert.equal(minGamesFromRule("min_games:3"), 3);
  assert.equal(minGamesFromRule("none"), 1);
  const res = assignTournamentRewards(
    [
      { uid: "a", score: 500, gamesPlayed: 1, achievedAtMs: 1 },
      { uid: "b", score: 400, gamesPlayed: 3, achievedAtMs: 2 },
      { uid: "c", score: 400, gamesPlayed: 5, achievedAtMs: 1 },
      { uid: "d", score: 100, gamesPlayed: 4, achievedAtMs: 1 },
    ],
    3,
    [{ rankFrom: 1, rankTo: 1, coins: 500 }, { rankFrom: 2, rankTo: 3, coins: 100 }],
  );
  assert.deepEqual(res.map((r) => [r.uid, r.rank, r.coins]), [["c", 1, 500], ["b", 2, 100], ["d", 3, 100]]);
});

test("session rate limit: 30 per 10 minutes", () => {
  const W = 600_000;
  let s = null as ReturnType<typeof rateLimitDecision>["next"] | null;
  for (let i = 0; i < 30; i++) {
    const d = rateLimitDecision(s, 1000 + i, 30, W);
    assert.equal(d.allowed, true);
    s = d.next;
  }
  const blocked = rateLimitDecision(s, 2000, 30, W);
  assert.equal(blocked.allowed, false);
  assert.ok(blocked.retryAfterMs > 0);
  assert.equal(rateLimitDecision(s, 1000 + W, 30, W).allowed, true);
});

test("push cap: 3 per user per day", () => {
  let s: { day: string; count: number } | null = null;
  for (let i = 0; i < 3; i++) {
    const d = pushCapDecision(s, "2026-12-08");
    assert.equal(d.allowed, true);
    s = d.next;
  }
  assert.equal(pushCapDecision(s, "2026-12-08").allowed, false);
  assert.equal(pushCapDecision(s, "2026-12-09").allowed, true);
});
