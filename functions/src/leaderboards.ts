/**
 * Leaderboards: best-per-user entries in `leaderboards/{boardId}/entries/{uid}` and
 * tournament entries in `tournaments/{id}/entries/{uid}`. Writes happen inside the
 * submitScore transaction; ranks are computed afterwards with count() aggregations.
 */
import {
  DocumentReference,
  DocumentSnapshot,
  FieldValue,
  Timestamp,
  Transaction,
} from "firebase-admin/firestore";
import { db } from "./common";
import { PERIODS, type Period } from "./constants";
import { allPeriodKeys, boardId, periodBounds } from "./periods";

export interface EntryData {
  uid: string;
  username: string;
  avatarId: number;
  countryCode: string;
  score: number;
  achievedAt: Timestamp;
  scoreId: string;
}

export interface BoardTarget {
  period: Period;
  periodKey: string;
  boardId: string;
  boardRef: DocumentReference;
  entryRef: DocumentReference;
}

export type Ranks = Record<Period, number | null>;

export function emptyRanks(): Ranks {
  return { daily: null, weekly: null, monthly: null, alltime: null };
}

export function boardTargets(gameId: string, mode: string, uid: string, atMs: number): BoardTarget[] {
  const keys = allPeriodKeys(atMs);
  return PERIODS.map((period) => {
    const id = boardId(gameId, mode, period, keys[period]);
    const boardRef = db().collection("leaderboards").doc(id);
    return { period, periodKey: keys[period], boardId: id, boardRef, entryRef: boardRef.collection("entries").doc(uid) };
  });
}

/** True when `score` beats the stored entry (higher score; equal scores keep the earlier run). */
export function isBetter(existing: DocumentSnapshot, score: number): boolean {
  if (!existing.exists) return true;
  return score > Number(existing.get("score") ?? -1);
}

/**
 * Writes a new best entry (transaction write phase). Caller must have read `existing`
 * in the same transaction.
 */
export function writeBoardEntry(
  tx: Transaction,
  target: BoardTarget,
  existing: DocumentSnapshot,
  entry: EntryData,
  meta: { gameId: string; mode: string },
): boolean {
  if (!isBetter(existing, entry.score)) return false;
  tx.set(target.entryRef, entry);
  const { startMs, endMs } = periodBounds(target.period, target.periodKey);
  tx.set(
    target.boardRef,
    {
      leaderboardId: target.boardId,
      gameId: meta.gameId,
      mode: meta.mode,
      period: target.period,
      periodKey: target.periodKey,
      countryCode: "ALL",
      periodStartAt: Timestamp.fromMillis(startMs),
      ...(target.period === "alltime" ? {} : { periodEndAt: Timestamp.fromMillis(endMs) }),
      updatedAt: FieldValue.serverTimestamp(),
      entryCount: FieldValue.increment(existing.exists ? 0 : 1),
    },
    { merge: true },
  );
  return true;
}

/** Rank = count(entries with a higher score) + 1. */
export async function rankIn(boardRef: DocumentReference, score: number): Promise<number> {
  const agg = await boardRef.collection("entries").where("score", ">", score).count().get();
  return agg.data().count + 1;
}

/** Ranks of `uid` on the four boards (null where the user has no entry). */
export async function ranksFor(targets: BoardTarget[]): Promise<Ranks> {
  const ranks = emptyRanks();
  await Promise.all(
    targets.map(async (t) => {
      const snap = await t.entryRef.get();
      if (snap.exists) ranks[t.period] = await rankIn(t.boardRef, Number(snap.get("score")));
    }),
  );
  return ranks;
}

/** Deletes every board / tournament entry of `uid` and decrements entryCount. */
export async function removeAllEntriesOf(uid: string): Promise<number> {
  const snaps = await db().collectionGroup("entries").where("uid", "==", uid).get();
  const writer = db().bulkWriter();
  for (const doc of snaps.docs) {
    void writer.delete(doc.ref);
    const parent = doc.ref.parent.parent;
    if (parent) void writer.set(parent, { entryCount: FieldValue.increment(-1) }, { merge: true });
  }
  await writer.close();
  return snaps.size;
}

/**
 * After a score is rejected by an admin: for each board that holds this score as the
 * user's entry, replace it with the user's next best verified ranked score of that
 * period, or delete it.
 */
export async function replaceRejectedEntry(score: {
  scoreId: string;
  uid: string;
  gameId: string;
  mode: string;
  achievedAtMs: number;
}): Promise<void> {
  const targets = boardTargets(score.gameId, score.mode, score.uid, score.achievedAtMs);
  for (const t of targets) {
    const entry = await t.entryRef.get();
    if (!entry.exists || entry.get("scoreId") !== score.scoreId) continue;
    const { startMs, endMs } = periodBounds(t.period, t.periodKey);
    let q = db()
      .collection("scores")
      .where("uid", "==", score.uid)
      .where("gameId", "==", score.gameId)
      .where("mode", "==", score.mode)
      .where("ranked", "==", true)
      .where("verified", "==", true)
      .where("achievedAt", ">=", Timestamp.fromMillis(startMs));
    if (t.period !== "alltime") q = q.where("achievedAt", "<", Timestamp.fromMillis(endMs));
    const candidates = await q.get();
    const best = candidates.docs
      .filter((d) => d.id !== score.scoreId)
      .sort((a, b) => Number(b.get("score")) - Number(a.get("score")) || a.get("achievedAt").toMillis() - b.get("achievedAt").toMillis())[0];
    if (best) {
      await t.entryRef.set(
        { score: Number(best.get("score")), achievedAt: best.get("achievedAt"), scoreId: best.id },
        { merge: true },
      );
    } else {
      await t.entryRef.delete();
      await t.boardRef.set({ entryCount: FieldValue.increment(-1), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    }
  }
  // Tournament entry holding this score is removed outright.
  const tEntries = await db().collectionGroup("entries").where("uid", "==", score.uid).where("scoreId", "==", score.scoreId).get();
  for (const doc of tEntries.docs) {
    if (doc.ref.parent.parent?.parent.id === "tournaments") await doc.ref.delete();
  }
}
