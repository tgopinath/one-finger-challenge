/**
 * Notifications: every user notification is stored in `notifications/{id}` (in-app
 * inbox); a push is sent only while the user is under the daily push cap.
 */
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { logger } from "firebase-functions/v2";
import { db } from "./common";
import { PUSH_MAX_PER_USER_PER_DAY } from "./constants";
import { dayKey } from "./periods";

export type NotificationType =
  | "friend_beat_score"
  | "challenge_received"
  | "weekly_champion"
  | "tournament_result"
  | "referral_reward"
  | "daily_reminder"
  | "admin";

export interface NotifyInput {
  title: string;
  message: string;
  type: NotificationType;
  data?: Record<string, string>;
  /** Skip the per-day push cap (admin sends). */
  bypassCap?: boolean;
}

/** Pure: may one more push be sent today? */
export function pushCapDecision(
  state: { day: string; count: number } | null,
  todayKey: string,
  max = PUSH_MAX_PER_USER_PER_DAY,
): { allowed: boolean; next: { day: string; count: number } } {
  const count = state && state.day === todayKey ? state.count : 0;
  if (count >= max) return { allowed: false, next: { day: todayKey, count } };
  return { allowed: true, next: { day: todayKey, count: count + 1 } };
}

async function reservePush(uid: string, nowMs: number): Promise<boolean> {
  const ref = db().collection("rate_limits").doc(`${uid}_push`);
  return db().runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const d = pushCapDecision(snap.exists ? { day: String(snap.get("day")), count: Number(snap.get("count")) } : null, dayKey(nowMs));
    if (d.allowed) tx.set(ref, d.next);
    return d.allowed;
  });
}

/** Stores the inbox item and pushes it if allowed. Returns whether a push was sent. */
export async function notifyUser(uid: string, input: NotifyInput, nowMs = Date.now()): Promise<{ notificationId: string; pushed: boolean }> {
  const ref = db().collection("notifications").doc();
  await ref.set({
    notificationId: ref.id,
    uid,
    title: input.title,
    message: input.message,
    type: input.type,
    data: input.data ?? {},
    read: false,
    createdAt: Timestamp.fromMillis(nowMs),
  });

  const user = await db().collection("users").doc(uid).get();
  const token = user.get("fcmToken");
  if (typeof token !== "string" || !token) return { notificationId: ref.id, pushed: false };
  if (!input.bypassCap && !(await reservePush(uid, nowMs))) return { notificationId: ref.id, pushed: false };

  try {
    await getMessaging().send({
      token,
      notification: { title: input.title, body: input.message },
      data: { type: input.type, notificationId: ref.id, ...(input.data ?? {}) },
      android: { priority: "high", notification: { channelId: channelFor(input.type) } },
    });
    return { notificationId: ref.id, pushed: true };
  } catch (err: unknown) {
    const code = (err as { code?: string }).code ?? "";
    if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-registration-token") {
      await user.ref.update({ fcmToken: FieldValue.delete() });
    } else {
      logger.warn("push failed", { uid, code });
    }
    return { notificationId: ref.id, pushed: false };
  }
}

export async function sendToTopic(topic: string, title: string, message: string, data: Record<string, string> = {}): Promise<string> {
  return getMessaging().send({
    topic,
    notification: { title, body: message },
    data: { type: topic, ...data },
    android: { priority: "normal", notification: { channelId: topic === "daily" ? "daily" : "general" } },
  });
}

/** Android notification channel per type (the app creates these channels). */
export function channelFor(type: NotificationType): string {
  switch (type) {
    case "friend_beat_score":
    case "challenge_received":
      return "challenges";
    case "daily_reminder":
      return "daily";
    case "weekly_champion":
    case "tournament_result":
      return "competitions";
    default:
      return "general";
  }
}
