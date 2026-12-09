/**
 * Friend challenges: createChallenge, acceptChallenge, onFriendChallengeCompleted.
 */
import { DATABASE, REGION } from "./constants";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { onDocumentUpdated } from "firebase-functions/v2/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { db, LINK_HOST, ID_PATTERN, str, userCallable } from "./common";
import { CHALLENGE, GAME_TITLES, isGameId } from "./constants";
import { notifyUser } from "./notify";

export const createChallenge = userCallable<{ gameId: string; sessionId: string }, { challengeId: string; link: string }>(
  async (data, uid) => {
    if (!isGameId(data.gameId)) throw new HttpsError("invalid-argument", "Unknown gameId.");
    const gameId = data.gameId;
    const sessionId = str(data.sessionId, "sessionId", { pattern: ID_PATTERN });

    const session = await db().collection("game_sessions").doc(sessionId).get();
    if (!session.exists || session.get("uid") !== uid) throw new HttpsError("not-found", "Session not found.");
    if (session.get("status") !== "validated") throw new HttpsError("failed-precondition", "Session is not validated.", { reason: "session_not_validated" });
    if (session.get("gameId") !== gameId) throw new HttpsError("invalid-argument", "gameId does not match the session.");
    if (session.get("continued") === true) throw new HttpsError("failed-precondition", "Continued runs cannot be used as a challenge.", { reason: "continued_run" });

    const user = await db().collection("users").doc(uid).get();
    if (user.get("banned") === true) throw new HttpsError("permission-denied", "Account suspended.", { reason: "banned" });

    const openCount = await db()
      .collection("challenges")
      .where("creatorUid", "==", uid)
      .where("status", "in", ["open", "accepted"])
      .count()
      .get();
    if (openCount.data().count >= CHALLENGE.maxOpenPerUser) {
      throw new HttpsError("resource-exhausted", "Too many open challenges.", { reason: "too_many_open_challenges" });
    }

    const ref = db().collection("challenges").doc();
    const nowMs = Date.now();
    const score = Number(session.get("validatedScore") ?? 0);
    // The opponent plays the exact run the creator played (same seed).
    const seed = Number(session.get("seed"));
    const username = String(user.get("username") ?? "Player");
    await ref.set({
      challengeId: ref.id,
      creatorUid: uid,
      creatorName: username,
      opponentUid: null,
      gameId,
      mode: "friend",
      seed,
      sourceSessionId: sessionId,
      targetScore: score,
      creatorScore: score,
      opponentScore: null,
      status: "open",
      createdAt: Timestamp.fromMillis(nowMs),
      expiresAt: Timestamp.fromMillis(nowMs + CHALLENGE.ttlMs),
    });
    const link = `https://${LINK_HOST.value()}/c/${ref.id}?g=${gameId}&s=${seed}&t=${score}&n=${encodeURIComponent(username)}`;
    return { challengeId: ref.id, link };
  },
);

export interface AcceptChallengeResponse {
  gameId: string;
  mode: "friend";
  seed: number;
  targetScore: number;
  creatorName: string;
}

export const acceptChallenge = userCallable<{ challengeId: string }, AcceptChallengeResponse>(async (data, uid) => {
  const challengeId = str(data.challengeId, "challengeId", { pattern: ID_PATTERN });
  const ref = db().collection("challenges").doc(challengeId);
  return db().runTransaction(async (tx) => {
    const ch = await tx.get(ref);
    if (!ch.exists) throw new HttpsError("not-found", "Challenge not found.");
    if (ch.get("creatorUid") === uid) throw new HttpsError("failed-precondition", "You cannot accept your own challenge.", { reason: "own_challenge" });
    if ((ch.get("expiresAt") as Timestamp).toMillis() <= Date.now() || ch.get("status") === "expired") {
      throw new HttpsError("failed-precondition", "Challenge expired.", { reason: "challenge_expired" });
    }
    const status = ch.get("status");
    const opp = ch.get("opponentUid");
    if (status === "completed") throw new HttpsError("failed-precondition", "Challenge already completed.", { reason: "challenge_closed" });
    if (opp && opp !== uid) throw new HttpsError("failed-precondition", "Challenge taken by another player.", { reason: "challenge_taken" });
    if (status === "open") {
      tx.update(ref, { opponentUid: uid, status: "accepted", acceptedAt: FieldValue.serverTimestamp() });
    }
    return {
      gameId: String(ch.get("gameId")),
      mode: "friend" as const,
      seed: Number(ch.get("seed")),
      targetScore: Number(ch.get("targetScore")),
      creatorName: String(ch.get("creatorName") ?? "Player"),
    };
  });
});

/** "Friend beat your score" push when a challenge completes with a higher score. */
export const onFriendChallengeCompleted = onDocumentUpdated({ document: "challenges/{challengeId}", database: DATABASE, region: REGION }, async (event) => {
  const before = event.data?.before.data();
  const after = event.data?.after.data();
  if (!before || !after) return;
  if (before.status === "completed" || after.status !== "completed") return;
  const opponentScore = Number(after.opponentScore ?? 0);
  const creatorScore = Number(after.creatorScore ?? 0);
  const title = GAME_TITLES[after.gameId as keyof typeof GAME_TITLES] ?? "a game";
  const name = String(after.opponentName ?? "Your friend");
  const beat = opponentScore > creatorScore;
  await notifyUser(String(after.creatorUid), {
    title: beat ? "Friend beat your score" : "You defended your score",
    message: beat
      ? `${name} scored ${opponentScore} in ${title} and beat your ${creatorScore}. Win it back!`
      : `${name} scored ${opponentScore} in ${title} but your ${creatorScore} still stands.`,
    type: "friend_beat_score",
    data: { challengeId: event.params.challengeId, gameId: String(after.gameId) },
  });
});
