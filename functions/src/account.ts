/**
 * Account lifecycle: server-field init + public profile mirror (trigger) and
 * deleteAccount.
 */
import { DATABASE, REGION } from "./constants";
import { randomBytes } from "node:crypto";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, Query } from "firebase-admin/firestore";
import { logger } from "firebase-functions/v2";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { db, userCallable } from "./common";
import { removeAllEntriesOf } from "./leaderboards";
import { referralCodeFromBytes } from "./rewardRules";

/** Fields copied to the world-readable `profiles/{uid}` mirror. */
export const PUBLIC_PROFILE_FIELDS = ["username", "usernameLower", "avatarId", "avatarUrl", "countryCode"] as const;

async function allocateReferralCode(uid: string): Promise<string> {
  for (let attempt = 0; attempt < 5; attempt++) {
    const code = referralCodeFromBytes(randomBytes(8));
    const ref = db().collection("referral_codes").doc(code);
    try {
      await ref.create({ uid, createdAt: FieldValue.serverTimestamp() });
      return code;
    } catch {
      // collision, retry
    }
  }
  throw new Error("could not allocate referral code");
}

/**
 * users/{uid} written → initialise server-owned fields on first write, keep the
 * public profile mirror in sync, remove the mirror on delete.
 */
export const onUserWritten = onDocumentWritten({ document: "users/{uid}", database: DATABASE, region: REGION }, async (event) => {
  const uid = event.params.uid;
  const after = event.data?.after;
  const profileRef = db().collection("profiles").doc(uid);
  if (!after?.exists) {
    await profileRef.delete();
    return;
  }
  const data = after.data() ?? {};

  if (!data.referralCode) {
    const init: Record<string, unknown> = { referralCode: await allocateReferralCode(uid) };
    const defaults: Record<string, unknown> = {
      totalGamesPlayed: 0,
      totalPlayTimeMs: 0,
      totalCoins: 0,
      premiumStatus: "none",
      premiumUntil: null,
      streakDays: 0,
      lastPlayedDay: null,
      referredBy: null,
      banned: false,
    };
    for (const [k, v] of Object.entries(defaults)) if (data[k] === undefined) init[k] = v;
    await after.ref.set(init, { merge: true });
  }

  const before = event.data?.before?.data() ?? {};
  const changed = !event.data?.before?.exists || PUBLIC_PROFILE_FIELDS.some((f) => before[f] !== data[f]) || before.banned !== data.banned;
  if (!changed) return;
  const profile: Record<string, unknown> = { uid, updatedAt: FieldValue.serverTimestamp(), banned: data.banned === true };
  for (const f of PUBLIC_PROFILE_FIELDS) profile[f] = data[f] ?? null;
  await profileRef.set(profile);
});

async function deleteQuery(q: Query): Promise<number> {
  let total = 0;
  for (;;) {
    const snap = await q.limit(400).get();
    if (snap.empty) return total;
    const batch = db().batch();
    snap.docs.forEach((d) => batch.delete(d.ref));
    await batch.commit();
    total += snap.size;
  }
}

async function updateQuery(q: Query, patch: Record<string, unknown>): Promise<void> {
  const snap = await q.get();
  const writer = db().bulkWriter();
  snap.docs.forEach((d) => void writer.update(d.ref, patch));
  await writer.close();
}

export async function deleteUserData(uid: string): Promise<void> {
  const users = db().collection("users");
  const user = await users.doc(uid).get();

  await removeAllEntriesOf(uid);
  await deleteQuery(db().collection("game_sessions").where("uid", "==", uid));
  await deleteQuery(db().collection("notifications").where("uid", "==", uid));
  await deleteQuery(db().collection("friendships").where("participants", "array-contains", uid));
  await deleteQuery(db().collection("user_achievements").where("uid", "==", uid));
  // Scores and the coin ledger are kept for integrity, without the uid.
  await updateQuery(db().collection("scores").where("uid", "==", uid), { uid: "deleted", stats: {}, countryCode: "ZZ" });
  await updateQuery(db().collection("transactions").where("uid", "==", uid), { uid: "deleted" });
  await updateQuery(db().collection("purchases").where("uid", "==", uid), { uid: "deleted" });
  await updateQuery(db().collection("challenges").where("creatorUid", "==", uid).where("status", "in", ["open", "accepted"]), { status: "expired" });

  const batch = db().batch();
  const code = user.get("referralCode");
  if (typeof code === "string") batch.delete(db().collection("referral_codes").doc(code));
  batch.delete(db().collection("referrals").doc(uid));
  for (const id of [uid, `${uid}_ads`, `${uid}_push`]) batch.delete(db().collection("rate_limits").doc(id));
  batch.delete(db().collection("profiles").doc(uid));
  batch.delete(users.doc(uid));
  await batch.commit();
}

export const deleteAccount = userCallable<Record<string, never>, { ok: boolean }>(async (_data, uid) => {
  await deleteUserData(uid);
  try {
    await getAuth().deleteUser(uid);
  } catch (err) {
    if ((err as { code?: string }).code !== "auth/user-not-found") throw err;
  }
  logger.info("account deleted", { uid });
  return { ok: true };
});
