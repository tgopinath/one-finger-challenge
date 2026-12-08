/**
 * claimDailyReward, grantRewardedCoins, redeemReferral (+ referral payout).
 */
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { db, str, userCallable } from "./common";
import { REWARDS } from "./constants";
import { dayKey, monthKey } from "./periods";
import { notifyUser } from "./notify";
import {
  checkReferralRedeem,
  computeDailyClaim,
  normalizeReferralCode,
  referralPayoutDecision,
  rewardedAdDecision,
} from "./rewardRules";
import { txnRef, writeGrant } from "./wallet";

export const claimDailyReward = userCallable<Record<string, never>, { coins: number; streakDays: number }>(async (_data, uid) => {
  const userRef = db().collection("users").doc(uid);
  return db().runTransaction(async (tx) => {
    const today = dayKey(Date.now());
    const user = await tx.get(userRef);
    if (user.get("banned") === true) throw new HttpsError("permission-denied", "Account suspended.", { reason: "banned" });
    const outcome = computeDailyClaim({
      todayKey: today,
      lastClaimDay: user.get("lastRewardDay"),
      previousStreak: user.get("streakDays"),
      lastPlayedDay: user.get("lastPlayedDay"),
    });
    if (!outcome.ok) {
      if (outcome.reason === "already_claimed") {
        throw new HttpsError("already-exists", "Daily reward already claimed today.", { reason: "already_claimed" });
      }
      throw new HttpsError("failed-precondition", "Finish one game today first.", { reason: "no_validated_session" });
    }
    writeGrant(tx, { uid, amount: outcome.baseCoins, type: "daily_reward", referenceId: today, ref: txnRef(`daily_reward_${uid}_${today}`) });
    if (outcome.streakBonus > 0) {
      writeGrant(tx, { uid, amount: outcome.streakBonus, type: "streak", referenceId: today, ref: txnRef(`streak_${uid}_${today}`) });
    }
    tx.set(userRef, { streakDays: outcome.streakDays, lastRewardDay: today }, { merge: true });
    return { coins: outcome.coins, streakDays: outcome.streakDays };
  });
});

const NONCE_PATTERN = /^[A-Za-z0-9_-]{8,128}$/;

export const grantRewardedCoins = userCallable<{ adNonce: string }, { coins: number }>(async (data, uid) => {
  const nonce = str(data.adNonce, "adNonce", { pattern: NONCE_PATTERN });
  const counterRef = db().collection("rate_limits").doc(`${uid}_ads`);
  const rowRef = txnRef(`ad_${uid}_${nonce}`);
  return db().runTransaction(async (tx) => {
    const today = dayKey(Date.now());
    const [counter, row] = await Promise.all([tx.get(counterRef), tx.get(rowRef)]);
    if (row.exists) throw new HttpsError("already-exists", "This ad reward was already granted.", { reason: "duplicate_nonce" });
    const d = rewardedAdDecision(counter.exists ? { day: String(counter.get("day")), count: Number(counter.get("count")) } : null, today);
    if (!d.allowed) {
      throw new HttpsError("resource-exhausted", "Daily ad reward limit reached.", { reason: "daily_ad_limit" });
    }
    tx.set(counterRef, d.next);
    writeGrant(tx, { uid, amount: REWARDS.rewardedAdCoins, type: "rewarded_ad", referenceId: nonce, ref: rowRef });
    return { coins: REWARDS.rewardedAdCoins };
  });
});

export const redeemReferral = userCallable<{ code: string }, { ok: boolean }>(async (data, uid) => {
  const code = normalizeReferralCode(data.code);
  if (!code) throw new HttpsError("invalid-argument", "Invalid referral code.", { reason: "invalid_code" });
  const codeRef = db().collection("referral_codes").doc(code);
  const userRef = db().collection("users").doc(uid);
  const referralRef = db().collection("referrals").doc(uid);

  await db().runTransaction(async (tx) => {
    const [codeSnap, user, existing] = await Promise.all([tx.get(codeRef), tx.get(userRef), tx.get(referralRef)]);
    if (!user.exists) throw new HttpsError("failed-precondition", "Create your profile first.", { reason: "no_profile" });
    const referrerUid = codeSnap.exists ? String(codeSnap.get("uid")) : null;
    const referrer = referrerUid ? await tx.get(db().collection("users").doc(referrerUid)) : null;
    const createdAt = user.get("createdAt");
    const decision = checkReferralRedeem({
      newUid: uid,
      newUserCreatedAtMs: createdAt instanceof Timestamp ? createdAt.toMillis() : 0,
      newUserReferredBy: (user.get("referredBy") as string | undefined) ?? (existing.exists ? "x" : undefined),
      referrerUid: referrer?.exists ? referrerUid : null,
      referrerReferredBy: referrer?.get("referredBy"),
      referrerBanned: referrer?.get("banned") === true,
      nowMs: Date.now(),
    });
    if (!decision.ok) {
      throw new HttpsError("failed-precondition", "Referral code cannot be used.", { reason: decision.reason });
    }
    tx.set(userRef, { referredBy: referrerUid }, { merge: true });
    tx.create(referralRef, {
      newUid: uid,
      referrerUid,
      code,
      status: "pending",
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  // Users who already have 3 validated sessions are paid right away.
  await maybePayReferral(uid);
  return { ok: true };
});

/** Pays both sides once the referred user reached the required validated sessions. */
export async function maybePayReferral(newUid: string): Promise<void> {
  const referralRef = db().collection("referrals").doc(newUid);
  const userRef = db().collection("users").doc(newUid);
  const paid = await db().runTransaction(async (tx) => {
    const referral = await tx.get(referralRef);
    if (!referral.exists) return null;
    const referrerUid = String(referral.get("referrerUid"));
    const month = monthKey(Date.now());
    const counterRef = db().collection("referral_counters").doc(`${referrerUid}_${month}`);
    const [user, counter] = await Promise.all([tx.get(userRef), tx.get(counterRef)]);
    const decision = referralPayoutDecision({
      status: String(referral.get("status")),
      validatedSessions: Number(user.get("totalGamesPlayed") ?? 0),
      referrerRewardedThisMonth: Number(counter.get("count") ?? 0),
      newUserBanned: user.get("banned") === true,
    });
    if (decision === "wait") return null;
    if (decision === "void") {
      tx.set(userRef, { referralRewarded: true }, { merge: true });
      if (referral.get("status") === "pending") tx.update(referralRef, { status: "void" });
      return null;
    }
    tx.set(userRef, { referralRewarded: true }, { merge: true });
    if (decision === "cap_reached") {
      tx.update(referralRef, { status: "cap_reached", resolvedAt: FieldValue.serverTimestamp() });
      return null;
    }
    writeGrant(tx, { uid: newUid, amount: REWARDS.referralCoins, type: "referral", referenceId: newUid, ref: txnRef(`referral_new_${newUid}`) });
    writeGrant(tx, { uid: referrerUid, amount: REWARDS.referralCoins, type: "referral", referenceId: newUid, ref: txnRef(`referral_ref_${newUid}`) });
    tx.set(counterRef, { count: FieldValue.increment(1), referrerUid, month }, { merge: true });
    tx.update(referralRef, { status: "rewarded", resolvedAt: FieldValue.serverTimestamp() });
    return referrerUid;
  });
  if (paid) {
    const msg = { title: "Referral reward", message: `You earned ${REWARDS.referralCoins} coins for a referral.`, type: "referral_reward" as const };
    await Promise.all([notifyUser(newUid, msg), notifyUser(paid, msg)]);
  }
}
