/**
 * Coin ledger: every coin change is a `transactions/{id}` doc plus an increment of
 * `users/{uid}.totalCoins`, written atomically.
 */
import { DocumentReference, FieldValue, Transaction, WriteBatch } from "firebase-admin/firestore";
import { db } from "./common";

export type TransactionType =
  | "daily_reward"
  | "streak"
  | "rewarded_ad"
  | "referral"
  | "achievement"
  | "purchase"
  | "admin_grant"
  | "tournament"
  | "daily_challenge"
  | "weekly_champion";

export function txnRef(id?: string): DocumentReference {
  const col = db().collection("transactions");
  return id ? col.doc(id) : col.doc();
}

/**
 * Writes the ledger row and the balance increment. With a deterministic `ref` and
 * `create` semantics a duplicate grant fails the transaction instead of paying twice.
 */
export function writeGrant(
  w: Transaction | WriteBatch,
  input: { uid: string; amount: number; type: TransactionType; referenceId: string; ref?: DocumentReference },
): DocumentReference {
  const ref = input.ref ?? txnRef();
  const row = {
    transactionId: ref.id,
    uid: input.uid,
    type: input.type,
    amount: input.amount,
    createdAt: FieldValue.serverTimestamp(),
    referenceId: input.referenceId,
  };
  const userRef = db().collection("users").doc(input.uid);
  if (w instanceof Transaction) {
    w.create(ref, row);
    w.set(userRef, { totalCoins: FieldValue.increment(input.amount) }, { merge: true });
  } else {
    w.create(ref, row);
    w.set(userRef, { totalCoins: FieldValue.increment(input.amount) }, { merge: true });
  }
  return ref;
}

/** Grants coins in its own transaction; returns false if `ref` already existed. */
export async function grantOnce(input: {
  uid: string;
  amount: number;
  type: TransactionType;
  referenceId: string;
  id: string;
}): Promise<boolean> {
  const ref = txnRef(input.id);
  return db().runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (snap.exists) return false;
    writeGrant(tx, { ...input, ref });
    return true;
  });
}
