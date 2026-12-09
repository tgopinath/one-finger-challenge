/**
 * Fixed-window rate limiting stored in `rate_limits/{key}` ({windowStart, count}).
 */
import { getFirestore, Timestamp } from "firebase-admin/firestore";
import { DATABASE } from "./constants";
import { HttpsError } from "firebase-functions/v2/https";

export interface WindowState {
  windowStartMs: number;
  count: number;
}

export interface RateDecision {
  allowed: boolean;
  next: WindowState;
  retryAfterMs: number;
}

/** Pure: decides whether one more hit fits into the current window. */
export function rateLimitDecision(
  state: WindowState | null,
  nowMs: number,
  limit: number,
  windowMs: number,
): RateDecision {
  if (!state || nowMs - state.windowStartMs >= windowMs || nowMs < state.windowStartMs) {
    return { allowed: true, next: { windowStartMs: nowMs, count: 1 }, retryAfterMs: 0 };
  }
  if (state.count >= limit) {
    return { allowed: false, next: state, retryAfterMs: state.windowStartMs + windowMs - nowMs };
  }
  return { allowed: true, next: { windowStartMs: state.windowStartMs, count: state.count + 1 }, retryAfterMs: 0 };
}

/**
 * Consumes one hit for `key` in a transaction. Throws `resource-exhausted` when the
 * limit is reached.
 */
export async function consumeRateLimit(key: string, limit: number, windowMs: number, nowMs = Date.now()): Promise<void> {
  const db = getFirestore(DATABASE);
  const ref = db.collection("rate_limits").doc(key);
  const decision = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const data = snap.data();
    const state: WindowState | null = data
      ? { windowStartMs: (data.windowStart as Timestamp).toMillis(), count: Number(data.count ?? 0) }
      : null;
    const d = rateLimitDecision(state, nowMs, limit, windowMs);
    if (d.allowed) {
      tx.set(ref, { windowStart: Timestamp.fromMillis(d.next.windowStartMs), count: d.next.count });
    }
    return d;
  });
  if (!decision.allowed) {
    throw new HttpsError("resource-exhausted", "Too many requests, try again later.", {
      reason: "rate_limited",
      retryAfterMs: decision.retryAfterMs,
    });
  }
}
