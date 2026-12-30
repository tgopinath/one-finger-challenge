import { test } from "node:test";
import assert from "node:assert/strict";
import { maxScore, SessionForValidation, Submission, validateSubmission } from "../src/scoreRules";

const T0 = Date.parse("2026-12-08T10:00:00Z");
const session = (over: Partial<SessionForValidation> = {}): SessionForValidation => ({
  gameId: "tap_rush",
  mode: "classic",
  status: "started",
  startedAtMs: T0,
  ...over,
});
const sub = (over: Partial<Submission> = {}): Submission => ({ score: 900, durationMs: 30_000, stats: {}, continued: false, ...over });
const now = T0 + 34_000;

test("maxScore linear and absolute caps", () => {
  assert.equal(maxScore("tap_rush", "classic", 30_000), 1850); // 50 + 60*30
  assert.equal(maxScore("tap_rush", "classic", 200_000), 6000); // fixed-mode absolute
  assert.equal(maxScore("tap_rush", "endless", 200_000), 12_050); // no absolute outside fixed modes
  assert.equal(maxScore("perfect_drop", "classic", 1500), 68); // floor(50 + 12*1.5)
  assert.equal(maxScore("dont_touch_red", "endless", 100_000_000), 100_000);
});

test("trending pack games have linear caps", () => {
  assert.equal(maxScore("hit_six", "classic", 60_000), 410); // 50 + 6*60
  assert.equal(maxScore("reel_rush", "endless", 10_000), 850); // 50 + 80*10
  assert.equal(maxScore("rickshaw_rush", "time_attack_30", 30_000), 1250);
  assert.equal(maxScore("phone_balance", "classic", 500), 57); // floor(50 + 15*0.5)
  assert.equal(validateSubmission(session({ gameId: "chai_pour" }), sub({ score: 200, durationMs: 30_000 }), now).accepted, true);
  assert.equal(validateSubmission(session({ gameId: "chai_pour" }), sub({ score: 700, durationMs: 30_000 }), now).rejectReason, "score_cap");
});

test("maxScore round-based games", () => {
  assert.equal(maxScore("reaction_master", "classic", 60_000), 5000);
  assert.equal(maxScore("reaction_master", "time_attack_60", 60_000), 42_000); // floor(60000/1400)=42
  assert.equal(maxScore("reaction_master", "endless", 1000), 1000); // at least one round
  assert.equal(maxScore("last_second", "daily", 60_000), 3000);
  assert.equal(maxScore("last_second", "endless", 60_000), 30_000);
});

test("accepts a normal run and ranks it", () => {
  const r = validateSubmission(session(), sub(), now);
  assert.equal(r.accepted, true);
  assert.equal(r.validatedScore, 900);
  assert.equal(r.ranked, true);
  assert.equal(r.flagged, false);
});

test("rejects scores above the cap", () => {
  const r = validateSubmission(session(), sub({ score: 1851 }), now);
  assert.equal(r.accepted, false);
  assert.equal(r.rejectReason, "score_cap");
});

test("rejects runs under the minimum duration", () => {
  const r = validateSubmission(session(), sub({ durationMs: 2999, score: 10 }), T0 + 5000);
  assert.equal(r.rejectReason, "too_short");
});

test("rejects a second submit as duplicate", () => {
  assert.equal(validateSubmission(session({ status: "validated" }), sub(), now).rejectReason, "duplicate");
  assert.equal(validateSubmission(session({ status: "rejected" }), sub(), now).rejectReason, "duplicate");
});

test("rejects duration longer than server elapsed + 3 s", () => {
  assert.equal(validateSubmission(session(), sub({ durationMs: 30_000 }), T0 + 26_999).rejectReason, "duration_mismatch");
  assert.equal(validateSubmission(session(), sub({ durationMs: 30_000 }), T0 + 27_000).accepted, true);
});

test("rejects sessions older than 30 minutes", () => {
  assert.equal(validateSubmission(session(), sub(), T0 + 30 * 60_000 + 1).rejectReason, "expired");
  assert.equal(validateSubmission(session({ status: "expired" }), sub(), now).rejectReason, "expired");
});

test("rejects negative or fractional scores", () => {
  assert.equal(validateSubmission(session(), sub({ score: -1 }), now).rejectReason, "invalid_score");
  assert.equal(validateSubmission(session(), sub({ score: 1.5 }), now).rejectReason, "invalid_score");
});

test("continued runs are accepted but never ranked", () => {
  const r = validateSubmission(session(), sub({ continued: true }), now);
  assert.equal(r.accepted, true);
  assert.equal(r.ranked, false);
});

test("friend and tournament runs are not on public boards", () => {
  assert.equal(validateSubmission(session({ mode: "friend" }), sub(), now).ranked, false);
  const t = validateSubmission(session({ mode: "tournament" }), sub(), now);
  assert.equal(t.ranked, false);
  assert.equal(t.tournamentEligible, true);
  assert.equal(validateSubmission(session({ mode: "tournament" }), sub({ continued: true }), now).tournamentEligible, false);
});

test("flags scores near the cap", () => {
  const r = validateSubmission(session(), sub({ score: 1700 }), now); // > 0.9 × 1850
  assert.equal(r.accepted, true);
  assert.equal(r.flagged, true);
  assert.deepEqual(r.flagReasons, ["near_cap"]);
  assert.equal(validateSubmission(session(), sub({ score: 1665 }), now).flagged, false); // exactly 0.9 × cap
});

test("reaction master: < 100 ms is rejected, very fast is flagged", () => {
  const rm = session({ gameId: "reaction_master" });
  const base = { score: 4000, durationMs: 12_000 };
  assert.equal(validateSubmission(rm, sub({ ...base, stats: { rounds: 5, bestMs: 99, avgMs: 200 } }), T0 + 13_000).rejectReason, "impossible_reaction");
  const fast = validateSubmission(rm, sub({ ...base, stats: { rounds: 5, bestMs: 120, avgMs: 200 } }), T0 + 13_000);
  assert.equal(fast.accepted, true);
  assert.deepEqual(fast.flagReasons, ["fast_reaction"]);
  const ok = validateSubmission(rm, sub({ ...base, stats: { rounds: 5, bestMs: 180, avgMs: 220 } }), T0 + 13_000);
  assert.equal(ok.flagged, false);
  // bestMs is ignored when no round was played (all false starts).
  assert.equal(validateSubmission(rm, sub({ ...base, score: 0, stats: { rounds: 0, bestMs: 0 } }), T0 + 13_000).accepted, true);
});

test("last second: superhuman precision is flagged", () => {
  const ls = session({ gameId: "last_second" });
  const r = validateSubmission(ls, sub({ score: 2400, durationMs: 15_000, stats: { rounds: 3, bestDiffMs: 1, avgDiffMs: 3 } }), T0 + 16_000);
  assert.equal(r.accepted, true);
  assert.deepEqual(r.flagReasons, ["too_precise"]);
});
