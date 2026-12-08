/**
 * Server-awarded achievements (TOP_100 / TOP_10 from the all-time rank). The other
 * achievement ids are unlocked client-side for now.
 */
import { FieldValue } from "firebase-admin/firestore";
import { db } from "./common";
import type { AchievementId } from "./constants";
import { txnRef, writeGrant } from "./wallet";

/** Pure: which rank achievements does an all-time rank earn? */
export function rankAchievements(alltimeRank: number | null): AchievementId[] {
  if (alltimeRank === null || alltimeRank < 1) return [];
  const out: AchievementId[] = [];
  if (alltimeRank <= 100) out.push("TOP_100");
  if (alltimeRank <= 10) out.push("TOP_10");
  return out;
}

/** Unlocks each achievement once (`user_achievements/{uid}_{id}`) and pays its reward. */
export async function unlockAchievements(uid: string, ids: AchievementId[], context: Record<string, unknown>): Promise<AchievementId[]> {
  const unlocked: AchievementId[] = [];
  for (const id of ids) {
    const ref = db().collection("user_achievements").doc(`${uid}_${id}`);
    const isNew = await db().runTransaction(async (tx) => {
      const [existing, def] = await Promise.all([tx.get(ref), tx.get(db().collection("achievements").doc(id))]);
      if (existing.exists) return false;
      tx.create(ref, { uid, achievementId: id, unlockedAt: FieldValue.serverTimestamp(), context });
      const reward = Number(def.get("reward") ?? 0);
      if (Number.isInteger(reward) && reward > 0) {
        writeGrant(tx, { uid, amount: reward, type: "achievement", referenceId: id, ref: txnRef(`achievement_${uid}_${id}`) });
      }
      return true;
    });
    if (isNew) unlocked.push(id);
  }
  return unlocked;
}
