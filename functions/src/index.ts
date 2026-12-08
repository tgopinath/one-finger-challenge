/**
 * One Finger Challenge — Cloud Functions entry point (region asia-south1).
 */
import { initializeApp } from "firebase-admin/app";
import { setGlobalOptions } from "firebase-functions/v2";
import { REGION } from "./constants";

initializeApp();
setGlobalOptions({ region: REGION, maxInstances: 20, memory: "256MiB" });

export { startSession, submitScore } from "./sessions";
export { createChallenge, acceptChallenge, onFriendChallengeCompleted } from "./challenges";
export { claimDailyReward, grantRewardedCoins, redeemReferral } from "./rewards";
export { verifyPurchase, refreshPremium } from "./billing";
export { deleteAccount, onUserWritten } from "./account";
export {
  adminSetGameActive,
  adminUpsertDailyChallenge,
  adminUpsertTournament,
  adminModerateUser,
  adminReviewScore,
  adminGrantCoins,
  adminSendNotification,
} from "./admin";
export {
  rotateDailyChallenge,
  weeklyChampion,
  aggregateAdminStats,
  pruneOldBoards,
  dailyReminder,
  hourlyMaintenance,
} from "./scheduled";
